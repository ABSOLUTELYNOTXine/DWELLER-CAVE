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
 * Four short support probes following the same anatomical endpoints as the
 * procedural gait. The returned sample keeps actual world contact positions
 * in the shared support frame so the body solver can distribute load instead
 * of reducing every contact pattern to a binary left/right count.
 *
 * Contacts influence pose balance only. They never replace Minecraft's root
 * collider or navigation support graph.
 */
final class BodySupport {
    private BodySupport(){}

    record Contact(int probe,Vec3 localPoint,double distance){
        Contact{
            if(probe<0||probe>=4||localPoint==null||!Double.isFinite(distance)||distance<0)
                throw new IllegalArgumentException("Invalid body support contact");
        }
        boolean hand(){return probe>=2;}
    }

    record Sample(int mask,List<Contact> contacts,Vec3 nominalCenter){
        Sample{
            mask&=15;
            contacts=List.copyOf(contacts);
            if(nominalCenter==null)throw new IllegalArgumentException("Missing nominal support center");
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

        int posture=hunter.body();
        boolean low=posture==Hunter.LOW;
        boolean crouch=posture==Hunter.BENT;
        boolean tunnel=low&&hunter.hands()==3&&hunter.side()==Direction.DOWN;
        int mask=0;
        double nominalX=0,nominalZ=0;
        int nominalCount=0;
        List<Contact> contacts=new ArrayList<>(4);
        for(int index=0;index<4;index++){
            boolean hand=index>=2;
            int sign=index%2==0?-1:1;
            double x=sign*(tunnel?(hand?.278:.222):
                hand?(crouch?.266:.59):low?.43:.245);
            double z=hand?(crouch?2.01:tunnel?2.14:low?1.69:1.19):
                tunnel?-2.49:crouch?-1.27:low?-.96:posture==Hunter.LOOM?.73:.53;

            if(hand&&hunter.pullMark()!=0)continue;
            if(hand&&hunter.entryAge()>=0&&hunter.entryAge()<Hunter.lowerTicks(hunter.entry())){
                x=sign*.28;
                z=(hunter.entry()==Hunter.LOW?1.79:1.54)+(sign==hunter.firstHand()?.19:-.19);
            }else if(hunter.bounding()&&posture!=Hunter.LOW&&posture!=Hunter.BENT){
                x=sign*(hand?.685:.288);
                z=hand?1.48:.37;
            }

            double startHeight=hunter.grade()!=0?(hand?1.32:.58):.46;
            double endHeight=hunter.grade()!=0?-2.85:-.38;
            Vec3 expected=new Vec3(x,startHeight,z);
            nominalX+=x;
            nominalZ+=z;
            nominalCount++;
            Vec3 start=frame.toWorld(expected);
            Vec3 end=frame.toWorld(new Vec3(x,endHeight,z));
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

    /**
     * Continuous centre-of-support correction from the actual planted probes.
     * The nominal centre is the mean of all four probe locations for the
     * current gait/posture. Missing or weak contacts therefore shift the
     * body toward the surviving support group without a discontinuous count
     * threshold. The correction remains deliberately small and bounded.
     */
    static Vec3 balance(Sample sample){
        if(sample==null||sample.contacts().isEmpty())
            return balance(sample==null?0:sample.mask());

        double weightSum=0,centerX=0,centerZ=0;
        for(Contact contact:sample.contacts()){
            double excess=Math.max(0,contact.distance()-.45);
            double weight=clamp(1.0/(1.0+excess*.45),.5,1.0);
            weightSum+=weight;
            centerX+=contact.localPoint().x*weight;
            centerZ+=contact.localPoint().z*weight;
        }
        if(weightSum<1.0e-9)return balance(sample.mask());
        centerX=centerX/weightSum-sample.nominalCenter().x;
        centerZ=centerZ/weightSum-sample.nominalCenter().z;
        return new Vec3(
            clamp(centerX*.12,-.056,.056),
            0,
            clamp(centerZ*.10,-.040,.040));
    }

    private static double clamp(double value,double minimum,double maximum){
        return Math.max(minimum,Math.min(maximum,value));
    }
}
