package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A finite observation post on a real cave lip or beneath a supported roof.
 * The feet cell and the eye socket are separate: ground posts use a forward
 * lean, while hanging posts put the socket below the roof plane.
 */
record WatchPost(BlockPos feet, Vec3 base, Vec3 toward, double eye, boolean hanging) {
    static final int LOOK=1,DUCK=2,HANG=3;
    static final double DIP=.43;

    static double eyeHeight(int body){
        return switch(body){
            case Hunter.LOW -> .49;
            case Hunter.BENT -> 1.48;
            case Hunter.LOOM -> 3.42;
            default -> 2.44;
        };
    }

    static int clearanceCells(double eye){
        return eye>=3?4:eye>=2?3:eye>=1?2:1;
    }

    Vec3 eyes(Vec3 feetNow,double drop){
        return feetNow.add(toward.scale(hanging?.87:.63)).add(0,eye-drop,0);
    }

    boolean intact(Hunter hunter){
        Surface map=new Surface(hunter.level());
        if(!hunter.level().hasChunkAt(feet)||!map.open(feet))return false;
        int cells=clearanceCells(eye);
        if(hanging){
            if((map.support(feet)&Surface.ROOF)==0)return false;
            for(int i=1;i<cells;i++)if(!map.open(feet.below(i)))return false;
            return true;
        }
        if(!map.floor(feet))return false;
        for(int i=1;i<cells;i++)if(!map.open(feet.above(i)))return false;
        return true;
    }

    private static boolean blocked(Hunter hunter,Vec3 from,Vec3 to){
        return hunter.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,hunter)).getType()==HitResult.Type.BLOCK;
    }

    boolean conceals(Hunter hunter,Vec3 target){
        Vec3 low=eyes(base,DIP);
        Vec3 middle=base.add(toward.scale(.43)).add(0,Math.max(.58,eye*.62),0);
        Vec3 high=base.add(toward.scale(.25)).add(0,Math.max(.95,eye-.22),0);
        return blocked(hunter,low,target)&&blocked(hunter,middle,target)&&blocked(hunter,high,target);
    }

    private static boolean suitable(Hunter hunter,WatchPost post,Vec3 focus){
        Vec3 socket=post.eyes(post.base,0);
        Vec3 approach=post.base.add(0,Math.max(.35,post.eye-.12),0);
        if(!Encounter.clear(hunter.level(),approach,socket,hunter)
            ||!Encounter.clear(hunter.level(),socket,focus,hunter))return false;
        return post.hanging||post.conceals(hunter,focus);
    }

    static WatchPost find(Hunter hunter,Surface map,Vec3 focus,BlockPos previous,int orbit){
        BlockPos origin=map.nearFloor(hunter.blockPosition(),1);
        if(origin==null)return null;
        Vec3 originFeet=Vec3.atBottomCenterOf(origin);
        Vec3 axis=focus.subtract(originFeet).multiply(1,0,1);
        if(axis.lengthSqr()<.001)return null;
        axis=axis.normalize();
        Vec3 side=new Vec3(-axis.z,0,axis.x);
        WatchPost best=null;
        double bestScore=Double.NEGATIVE_INFINITY;
        int tested=0;
        for(int forward=2;forward<=6;forward++){
            for(int lateral=-3;lateral<=3;lateral++){
                BlockPos sample=BlockPos.containing(originFeet.add(axis.scale(forward*2))
                    .add(side.scale(lateral*2.35*orbit)));
                BlockPos floor=map.nearFloor(sample,2);
                if(floor==null||previous!=null&&floor.distManhattan(previous)<3
                    ||hunter.level().canSeeSky(floor))continue;
                if(!map.open(floor.above()))continue;
                double height=eyeHeight(hunter.body());
                int cells=clearanceCells(height);
                boolean clear=true;
                for(int i=1;i<cells;i++)if(!map.open(floor.above(i))){clear=false;break;}
                if(!clear)continue;
                Vec3 base=Vec3.atBottomCenterOf(floor);
                Vec3 delta=focus.subtract(base).multiply(1,0,1);
                double distance=delta.length();
                if(distance<11.4||distance>22.5)continue;
                if(hunter.level().getBrightness(LightLayer.BLOCK,floor)>5)continue;
                WatchPost candidate=new WatchPost(floor,base,delta.normalize(),height,false);
                if(!candidate.conceals(hunter,focus))continue;
                if(++tested>20)return best;
                if(!suitable(hunter,candidate,focus))continue;
                double score=12-Math.abs(distance-15)*.46
                    -hunter.level().getBrightness(LightLayer.BLOCK,floor)*.8
                    -(three?0:two?.5:1.2)-Math.abs(lateral)*.12;
                if(score>bestScore){bestScore=score;best=candidate;}
            }
        }
        return best;
    }

    static WatchPost underLip(Hunter hunter,Surface map,Vec3 focus,int orbit){
        BlockPos origin=map.nearFloor(hunter.blockPosition(),1);
        if(origin==null)return null;
        Vec3 from=Vec3.atBottomCenterOf(origin);
        Vec3 toward=focus.subtract(from).multiply(1,0,1);
        if(toward.lengthSqr()<.001)return null;
        Direction front=Direction.getNearest(toward.x,0,toward.z);
        Direction side=front.getClockWise();
        WatchPost best=null;
        double bestScore=Double.NEGATIVE_INFINITY;
        int tested=0;
        int[] offsets={0,2,-2,4,-4};
        for(int offset:offsets){
            for(int forward=0;forward<=5;forward++){
                for(int rise=-2;rise<=5;rise++){
                    BlockPos q=origin.relative(front,forward).relative(side,offset*orbit).above(rise);
                    int cells=clearanceCells(eyeHeight(hunter.body()));
                    if(!hunter.level().hasChunkAt(q)||hunter.level().canSeeSky(q)
                        ||(map.support(q)&Surface.ROOF)==0
                        ||!map.open(q.relative(front))||!map.open(q.relative(front).above())
                        ||!map.open(q.relative(front.getOpposite())))continue;
                    boolean volume=true;
                    for(int i=1;i<cells;i++)if(!map.open(q.below(i))){volume=false;break;}
                    if(!volume)continue;
                    Vec3 base=Vec3.atBottomCenterOf(q);
                    double distance=base.distanceTo(focus);
                    if(base.y<focus.y+.58||distance<11||distance>22
                        ||hunter.level().getBrightness(LightLayer.BLOCK,q)>5)continue;
                    Vec3 bearing=focus.subtract(base).multiply(1,0,1);
                    if(bearing.lengthSqr()<.001)continue;
                    WatchPost candidate=new WatchPost(q,base,bearing.normalize(),.47,true);
                    if(!suitable(hunter,candidate,focus))continue;
                    double score=10-Math.abs(distance-15)*.42
                        -hunter.level().getBrightness(LightLayer.BLOCK,q)*.8
                        -Math.abs(offset)*.1;
                    if(score>bestScore){bestScore=score;best=candidate;}
                    if(++tested>=24)return best;
                }
            }
        }
        return best;
    }
}
