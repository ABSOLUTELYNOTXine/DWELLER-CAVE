package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Four short support probes following the same anatomical endpoints as the
 * procedural gait. These contacts influence pose balance only; they never
 * replace Minecraft's root collider or navigation support graph.
 */
final class BodySupport {
    private BodySupport(){}

    static int sample(Hunter hunter,BodyFrame frame){
        int action=hunter.action();
        if(hunter.bracing()||action==Hunter.LEAP||action==Hunter.COIL||
                action==Hunter.LAND||action==Hunter.OBSTACLE_JUMP)return 0;

        int posture=hunter.body();
        boolean low=posture==Hunter.LOW;
        boolean crouch=posture==Hunter.BENT;
        boolean tunnel=low&&hunter.hands()==3&&hunter.side()==Direction.DOWN;
        int mask=0;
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
            Vec3 start=frame.toWorld(new Vec3(x,startHeight,z));
            Vec3 end=frame.toWorld(new Vec3(x,endHeight,z));
            BlockHitResult hit=hunter.level().clip(new ClipContext(
                start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hunter));
            if(hit.getType()!=HitResult.Type.BLOCK||hit.getDirection()!=hunter.side().getOpposite())continue;

            BlockPos block=hit.getBlockPos();
            if(hunter.level().getBlockState(block).isFaceSturdy(
                    hunter.level(),block,hit.getDirection()))mask|=1<<index;
        }
        return mask;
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

    private static double clamp(double value,double minimum,double maximum){
        return Math.max(minimum,Math.min(maximum,value));
    }
}
