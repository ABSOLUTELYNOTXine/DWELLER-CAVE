package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A grounded locomotion jump. It has no attack target and never deals damage. */
record ObstacleJump(Vec3 start,Vec3 end,BlockPos obstacle,int ticks,double apex) {
    Vec3 at(int tick){
        double f=Math.min(1.0,(double)tick/ticks);
        double launch=.20,landing=.84;
        if(f<launch){
            double p=f/launch;
            double eased=p*p*(3-2*p);
            return start.add(0,apex*eased,0);
        }
        if(f<landing){
            double p=(f-launch)/(landing-launch);
            return start.lerp(end,p).add(0,apex,0);
        }
        double p=(f-landing)/(1-landing);
        double eased=p*p*(3-2*p);
        return end.add(0,apex*(1-eased),0);
    }

    private static boolean excluded(BlockState state){
        return state.is(Blocks.COBWEB)||state.getBlock() instanceof DoorBlock||
            state.getBlock() instanceof TrapDoorBlock||state.getBlock() instanceof FenceGateBlock||
            state.is(GlassBreaching.BREACHABLE_GLASS);
    }

    record Result(ObstacleJump plan,String rejection){}

    static ObstacleJump find(Hunter hunter,BlockPos target){
        return findDetailed(hunter,target).plan();
    }

    static Result findDetailed(Hunter hunter,BlockPos target){
        if(target==null)return new Result(null,"target-null");
        if(hunter.side()!=Direction.DOWN)return new Result(null,"not-floor-supported: "+hunter.side());
        if(!hunter.onGround())return new Result(null,"not-on-ground");
        if(hunter.action()!=Hunter.IDLE)return new Result(null,"not-idle: "+hunter.action());
        if(hunter.entry()!=0)return new Result(null,"inside-opening: "+hunter.entry());
        if(hunter.bracing())return new Result(null,"bracing");
        if(hunter.grade()!=0)return new Result(null,"on-slope: "+hunter.grade());
        if(hunter.body()==Hunter.LOW||hunter.body()==Hunter.BENT)return new Result(null,"low-posture: "+hunter.body());

        Vec3 start=hunter.position();
        Vec3 destination=Vec3.atCenterOf(target);
        Vec3 direction=destination.subtract(start).multiply(1,0,1);
        double routeDistance=direction.horizontalDistance();
        if(routeDistance<2.2||routeDistance>40)return new Result(null,"route-distance: "+routeDistance);
        direction=direction.normalize();

        Vec3 rayStart=start.add(0,.42,0);
        Vec3 rayEnd=destination.add(0,.42,0);
        BlockHitResult hit=hunter.level().clip(new ClipContext(rayStart,rayEnd,
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hunter));
        if(hit.getType()!=HitResult.Type.BLOCK)return new Result(null,"no-block-on-forward-ray");

        BlockPos obstacle=hit.getBlockPos();
        BlockState state=hunter.level().getBlockState(obstacle);
        if(state.isAir())return new Result(null,"ray-hit-air");
        if(excluded(state))return new Result(null,"excluded-obstacle: "+state);
        if(state.hasBlockEntity())return new Result(null,"obstacle-has-block-entity");
        if(!state.getFluidState().isEmpty())return new Result(null,"obstacle-is-fluid");

        var shape=state.getCollisionShape(hunter.level(),obstacle);
        if(shape.isEmpty())return new Result(null,"empty-obstacle-shape");
        AABB local=shape.bounds();
        Direction.Axis travelAxis=hit.getDirection().getAxis();
        if(!travelAxis.isHorizontal())return new Result(null,"vertical-hit-face: "+hit.getDirection());
        double axisDirection=travelAxis==Direction.Axis.X?direction.x:direction.z;
        if(Math.abs(axisDirection)<.05)return new Result(null,"ray-not-aligned-with-hit-axis");

        double height=local.maxY;
        double depth=travelAxis==Direction.Axis.X?local.getXsize():local.getZsize();
        double width=travelAxis==Direction.Axis.X?local.getZsize():local.getXsize();
        if(height<.18||height>1.35)return new Result(null,"obstacle-height: "+height);
        if(depth<.1||depth>1.01)return new Result(null,"obstacle-depth: "+depth);
        if(width>1.0)return new Result(null,"obstacle-width: "+width);

        double entryPlane=travelAxis==Direction.Axis.X
            ?obstacle.getX()+(axisDirection>0?local.minX:local.maxX)
            :obstacle.getZ()+(axisDirection>0?local.minZ:local.maxZ);
        double exitPlane=travelAxis==Direction.Axis.X
            ?obstacle.getX()+(axisDirection>0?local.maxX:local.minX)
            :obstacle.getZ()+(axisDirection>0?local.maxZ:local.minZ);
        double startAxis=travelAxis==Direction.Axis.X?start.x:start.z;
        double entryDistance=TraversalGeometry.projectedAxisDistance(entryPlane,startAxis,axisDirection);
        double exitDistance=TraversalGeometry.projectedAxisDistance(exitPlane,startAxis,axisDirection);
        double hitDistance=hit.getLocation().subtract(start).dot(direction);
        if(entryDistance<.35)return new Result(null,"obstacle-too-close: "+entryDistance);
        if(exitDistance<=entryDistance)return new Result(null,"invalid-obstacle-depth");
        if(hitDistance<.35)return new Result(null,"ray-hit-too-close: "+hitDistance);

        Surface support=new Surface(hunter.level());
        boolean foundLanding=false,blockedArc=false;
        for(double travel=Math.max(2.35,exitDistance+.88);travel<=4.3;travel+=.35){
            Vec3 approximate=start.add(direction.scale(travel));
            BlockPos landingCell=support.nearFloor(BlockPos.containing(approximate),1);
            if(landingCell==null)continue;
            Vec3 finish=Vec3.atBottomCenterOf(landingCell);
            Vec3 displacement=finish.subtract(start);
            double forward=displacement.dot(direction);
            double lateral=displacement.subtract(direction.scale(forward)).horizontalDistance();
            if(forward<exitDistance+.82||forward>4.6||lateral>.42||
                finish.y<start.y-.25||finish.y>start.y+.58)continue;

            double bodyHalf=.38;
            if(entryDistance-bodyHalf<.06||exitDistance+bodyHalf+.30>forward)continue;
            double apex=obstacle.getY()+height-start.y+.14;
            if(apex<.30||apex>1.60)continue;

            foundLanding=true;
            int ticks=Math.max(12,Math.min(16,(int)Math.ceil(forward/.27)+4));
            ObstacleJump plan=new ObstacleJump(start,finish,obstacle.immutable(),ticks,apex);
            boolean clear=true;
            for(int i=1;i<=ticks;i++){
                if(!clear(hunter,plan.at(i-1),plan.at(i))){
                    clear=false;blockedArc=true;break;
                }
            }
            if(clear)return new Result(plan,"accepted");
        }
        if(blockedArc)return new Result(null,"all-geometric-landings-blocked-by-swept-collision");
        if(foundLanding)return new Result(null,"no-clear-landing-arc");
        return new Result(null,"no-landing-cell-within-bounds");
    }

    static boolean clear(Hunter hunter,Vec3 from,Vec3 to){
        AABB startBox=hunter.obstacleBounds(from);
        AABB sweep=startBox.expandTowards(to.subtract(from)).deflate(.0004);
        BlockPos min=BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ);
        BlockPos max=BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ);
        return hunter.level().hasChunksAt(min,max)&&
            WorldCollision.noBlockCollision(hunter.level(),hunter,sweep)&&
            !hunter.level().containsAnyLiquid(sweep);
    }
}
