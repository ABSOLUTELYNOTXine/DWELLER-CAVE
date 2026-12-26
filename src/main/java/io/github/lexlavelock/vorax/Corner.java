package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** Stand back from a return wall. The torso stays screened while the eyes clear the edge. */
record Corner(BlockPos feet, Direction forward, int side) {
    Direction openSide(){return side>0?forward.getCounterClockWise():forward.getClockWise();}
    BlockPos mouth(){return feet.relative(forward,2).relative(openSide());}
    private static final double SOCKET_DEPTH=.74, OUTER_EYE=.16;

    // Project the return-wall silhouette into the eye plane. The amount of
    // lean is solved from the actual target bearing, not a fixed peek offset.
    double lean(Vec3 base,Vec3 focus,boolean wrapped){
        Vec3 center=Vec3.atBottomCenterOf(feet);
        Direction out=openSide();
        double dx=focus.x-center.x,dz=focus.z-center.z;
        double across=dx*out.getStepX()+dz*out.getStepZ();
        double along=dx*forward.getStepX()+dz*forward.getStepZ();
        double plane=across>.5?1.5:wrapped?2.5:3.5;
        double offsetX=center.x-base.x,offsetZ=center.z-base.z;
        double depth=SOCKET_DEPTH-offsetX*forward.getStepX()-offsetZ*forward.getStepZ();
        double edge=.5+offsetX*out.getStepX()+offsetZ*out.getStepZ();
        double slope=(.5-across)/Math.max(1,along-plane);
        return Math.clamp(edge+slope*(plane-depth+.33)+.138-OUTER_EYE,.23,.73);
    }

    Vec3 eyes(Vec3 center,double lean){
        return center.relative(openSide(),lean+OUTER_EYE)
            .relative(forward,SOCKET_DEPTH).add(0,-.12,0);
    }

    Vec3 peekEyes(Vec3 center,Vec3 focus,boolean wrapped){
        return eyes(center,lean(center,focus,wrapped));
    }

    // Stay tangent to the return wall while moving the feet under the
    // leading eye. The jaw remains behind the wall until the last turn.
    Vec3 shadowLine(Vec3 base,Vec3 clue){
        Vec3 center=Vec3.atBottomCenterOf(feet);
        Direction out=openSide();
        Vec3 target=clue.subtract(center),now=base.subtract(center);
        double across=target.x*out.getStepX()+target.z*out.getStepZ();
        double ahead=target.x*forward.getStepX()+target.z*forward.getStepZ();
        double depth=now.x*forward.getStepX()+now.z*forward.getStepZ();
        double next=Math.min(.22,depth+.032);
        double plane=across>.5?1.5:2.5;
        double tangent=.5+(.5-across)*(plane-next)/Math.max(1,ahead-plane);
        double offset=Math.clamp(tangent+.08,-.12,1.26);
        return center.relative(out,offset).relative(forward,next);
    }

    // Finish the turn only after the snout has cleared the inside corner.
    Vec3 turn(Vec3 base){
        Vec3 exit=Vec3.atBottomCenterOf(mouth()),delta=exit.subtract(base);
        Direction out=openSide();
        double across=delta.x*out.getStepX()+delta.z*out.getStepZ();
        double ahead=delta.x*forward.getStepX()+delta.z*forward.getStepZ();
        double back=Math.min(ahead-.16,1.58+across);
        return across<=.055||back<=0?exit:exit.relative(forward.getOpposite(),back);
    }

    static boolean approachedMouth(double previous,double current){
        return Double.isFinite(previous)&&Double.isFinite(current)&&
            (current<previous-1.15||current<1.5);
    }
    boolean intact(Surface s){
        var wall=feet.relative(forward,2);
        var open=wall.relative(openSide());
        return s.floor(feet)&&s.open(feet.above())&&s.open(feet.above(2))
            && s.cell(wall.above())==Surface.SOLID&&s.cell(wall.above(2))==Surface.SOLID
            && s.level.getBlockState(wall.above()).isFaceSturdy(s.level,wall.above(),openSide())
            && s.level.getBlockState(wall.above(2)).isFaceSturdy(s.level,wall.above(2),openSide())
            && s.open(open.above())&&s.open(open.above(2))
            && s.open(open.relative(forward).above())&&s.open(open.relative(forward).above(2));
    }

    // Called only on a change of stalking destination. The 13 x 13 neighborhood
    // uses cached block masks. Ray-check at most ten plausible edges.
    static Corner find(Hunter h,Surface s,Vec3 anchor,BlockPos previous,int orbit,boolean uncertain){
        BlockPos origin=h.blockPosition();
        Corner pick=null;
        double best=-Double.MAX_VALUE;
        int rays=0;
        Vec3 focus=anchor.add(0,1.54,0);
        for(int r=0;r<=6;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            BlockPos base=origin.offset(i,0,j);
            double dx=focus.x-base.getX()-.5,dz=focus.z-base.getZ()-.5;
            double distance=Math.sqrt(dx*dx+dz*dz);
            // When already screened, an approximate clue can be three cells short.
            if(distance<(uncertain&&r==0?10.8:12.4)||distance>20.25||previous!=null&&previous.distManhattan(base)<4)continue;
            Direction front=Direction.getNearest(dx,0,dz);
            BlockPos wall=base.relative(front,2);
            if(s.open(wall.above(2))&&s.open(wall.above()))continue;
            BlockPos q=s.nearFloor(base,2);
            if(q==null||h.level().canSeeSky(q)||!s.open(q.above(2))||!s.open(q.above()))continue;
            boolean tall=s.open(q.above(3));
            Vec3 center=Vec3.atBottomCenterOf(q).add(0,tall?3.42:2.44,0);
            for(int sign=-1;sign<=1;sign+=2){
                var candidate=new Corner(q,front,sign);
                if(!candidate.intact(s))continue;
                var side=candidate.openSide();
                BlockPos outside=q.relative(side),lip=outside.relative(front);
                if(!s.open(outside.above())||!s.open(outside.above(2))||
                    !s.open(lip.above(2))||!s.open(q.relative(front).above(2))||
                    tall&&(!s.open(outside.above(3))||!s.open(lip.above(3))||!s.open(q.relative(front).above(3))))continue;
                if(++rays>10)return pick;
                if(Encounter.clear(h.level(),center,focus,h))continue;
                boolean thin=s.open(q.relative(front,3).above(tall?2:1));
                Vec3 eye=candidate.peekEyes(center,focus,thin);
                if(!Encounter.clear(h.level(),eye,focus,h)){
                    // A rough clue may be a few blocks off. Permit the nearby
                    // opening only for an uncertain encounter; the final live
                    // recognition still requires its own unobstructed eye ray.
                    if(!uncertain||!Encounter.clear(h.level(),eye,focus.relative(side,3),h))continue;
                }
                double score=-r*.66-1.15*h.level().getBrightness(LightLayer.BLOCK,q)
                    -.32*Math.abs(distance-15)+(sign==orbit?.36:0);
                if(score>best){best=score;pick=candidate;}
            }
        }
        return pick;
    }
}
