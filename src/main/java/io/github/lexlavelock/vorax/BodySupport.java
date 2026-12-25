package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Four short support probes originate at the latest server-solved hand and
 * foot IK pad centers. Actual sturdy-face contacts are retained in the shared
 * support frame so the body solver can distribute load without duplicating
 * posture-specific limb coordinates.
 *
 * Contacts influence pose balance only. They never replace Minecraft's root
 * collider or navigation support graph.
 */
final class BodySupport {
    private BodySupport(){}

    static Vec3 probeCenter(BodyPose pose,int probe){
        if(pose==null)throw new IllegalArgumentException("Missing solved body pose");
        AnatomyRegion region=switch(probe){
            case 0 -> AnatomyRegion.LEFT_FOOT;
            case 1 -> AnatomyRegion.RIGHT_FOOT;
            case 2 -> AnatomyRegion.LEFT_PALM;
            case 3 -> AnatomyRegion.RIGHT_PALM;
            default -> throw new IllegalArgumentException("Invalid body support probe: "+probe);
        };
        BodyPose.MeshPose pad=pose.appendages().get(region);
        if(pad==null)
            throw new IllegalStateException("Solved body pose is missing support pad "+region.key());
        return pad.resolvedLocalCenter();
    }

    record Contact(int probe,Vec3 localPoint,double distance){
        Contact{
            if(probe<0||probe>=4||localPoint==null||
                !Double.isFinite(localPoint.x)||!Double.isFinite(localPoint.y)||!Double.isFinite(localPoint.z)||
                !Double.isFinite(distance)||distance<0)
                throw new IllegalArgumentException("Invalid body support contact");
        }
        boolean hand(){return probe>=2;}
    }

    record Sample(int mask,List<Contact> contacts,Vec3 nominalCenter){
        Sample{
            mask&=15;
            contacts=List.copyOf(contacts);
            if(nominalCenter==null||!Double.isFinite(nominalCenter.x)||
                !Double.isFinite(nominalCenter.y)||!Double.isFinite(nominalCenter.z))
                throw new IllegalArgumentException("Missing or non-finite nominal support center");
            int seen=0;
            for(Contact contact:contacts){
                int bit=1<<contact.probe();
                if((mask&bit)==0||(seen&bit)!=0)
                    throw new IllegalArgumentException("Support contacts must be unique and present in the sample mask");
                seen|=bit;
            }
        }
        static Sample fromMask(int mask){
            return new Sample(mask,List.of(),Vec3.ZERO);
        }
        int count(){return contacts.size();}
    }

    static int sample(Hunter hunter,BodyFrame frame){
        return sampleContacts(hunter,frame).mask();
    }

    static Sample sampleContacts(Hunter hunter,BodyFrame frame){
        int action=hunter.action();
        if(hunter.bracing()||action==Hunter.LEAP||action==Hunter.COIL||
                action==Hunter.LAND||action==Hunter.OBSTACLE_JUMP)
            return Sample.fromMask(0);

        BodyPose solvedPose=hunter.bodyPose();
        int mask=0;
        double nominalX=0,nominalZ=0;
        int nominalCount=0;
        List<Contact> contacts=new ArrayList<>(4);
        for(int index=0;index<4;index++){
            boolean hand=index>=2;
            if(hand&&(hunter.pullMark()!=0||hunter.bounding()||
                    hunter.entryAge()>=0&&hunter.entryAge()<Hunter.lowerTicks(hunter.entry())))
                continue;

            Vec3 expected=probeCenter(solvedPose,index);
            nominalX+=expected.x;
            nominalZ+=expected.z;
            nominalCount++;
            Vec3 start=frame.toWorld(expected).add(frame.up().scale(.38));
            Vec3 end=frame.toWorld(expected).add(frame.up().scale(-.70));
            BlockHitResult hit=hunter.level().clip(new ClipContext(
                start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hunter));
            if(hit.getType()!=HitResult.Type.BLOCK||hit.getDirection()!=hunter.side().getOpposite())continue;

            BlockPos block=hit.getBlockPos();
            if(!hunter.level().getBlockState(block).isFaceSturdy(
                    hunter.level(),block,hit.getDirection()))continue;
            mask|=1<<index;
            contacts.add(new Contact(index,frame.toLocal(hit.getLocation()),
                start.distanceTo(hit.getLocation())));
        }
        if(nominalCount>0){
            nominalX/=nominalCount;
            nominalZ/=nominalCount;
        }
        return new Sample(mask,contacts,new Vec3(nominalX,0,nominalZ));
    }

    /** A bounded lean toward the side carrying more planted limbs. */
    static Vec3 balance(int mask){
        mask&=15;
        int left=Integer.bitCount(mask&0b0101);
        int right=Integer.bitCount(mask&0b1010);
        int rear=Integer.bitCount(mask&0b0011);
        int front=Integer.bitCount(mask&0b1100);
        double x=clamp((right-left)*.028,-.056,.056);
        double z=clamp((front-rear)*.020,-.040,.040);
        return new Vec3(x,0,z);
    }

    /** A bounded translation and angular correction from planted support. */
    record Load(Vec3 translation,Vec3 rotation){
        Load{
            if(translation==null||rotation==null||
                !Double.isFinite(translation.x)||!Double.isFinite(translation.y)||!Double.isFinite(translation.z)||
                !Double.isFinite(rotation.x)||!Double.isFinite(rotation.y)||!Double.isFinite(rotation.z))
                throw new IllegalArgumentException("Invalid body support load");
        }
    }

    /**
     * Estimate centre-of-support displacement and the small body lean needed
     * to keep the torso above that support. Contact distance reduces the
     * contribution of fully extended probes. Both terms are bounded because
     * four ray contacts are a stabilizing input, not a complete rigid-body or
     * soft-tissue constraint solver.
     */
    static Load load(Sample sample){
        if(sample==null||sample.contacts().isEmpty())
            return new Load(balance(sample==null?0:sample.mask()),Vec3.ZERO);

        double weightSum=0,centerX=0,centerZ=0;
        for(Contact contact:sample.contacts()){
            double excess=Math.max(0,contact.distance()-.45);
            double weight=clamp(1.0/(1.0+excess*.45),.5,1.0);
            weightSum+=weight;
            centerX+=contact.localPoint().x*weight;
            centerZ+=contact.localPoint().z*weight;
        }
        if(weightSum<1.0e-9)return new Load(balance(sample.mask()),Vec3.ZERO);
        double lateral=centerX/weightSum-sample.nominalCenter().x;
        double longitudinal=centerZ/weightSum-sample.nominalCenter().z;
        Vec3 translation=new Vec3(
            clamp(lateral*.12,-.056,.056),
            0,
            clamp(longitudinal*.10,-.040,.040));
        // Positive local X tilts the upper body forward; positive local Z
        // rolls the upper body toward negative X in the support frame.
        Vec3 rotation=new Vec3(
            clamp(longitudinal*.055,-.055,.055),
            0,
            clamp(-lateral*.075,-.060,.060));
        return new Load(translation,rotation);
    }

    static Vec3 balance(Sample sample){
        return load(sample).translation();
    }

    private static double clamp(double value,double minimum,double maximum){
        return Math.max(minimum,Math.min(maximum,value));
    }
}
