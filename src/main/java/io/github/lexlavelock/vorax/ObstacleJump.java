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

/**
 * Ballistic launch solution for crossing one low obstacle.
 * The estimated flight time validates the arc only; runtime state ends on block contact.
 */
record ObstacleJump(Vec3 start,Vec3 end,BlockPos obstacle,Vec3 launchVelocity,double apex) {
    static final double GRAVITY=.08;

    double flightTime(){
        double vertical=launchVelocity.y;
        double deltaY=end.y-start.y;
        double discriminant=vertical*vertical-2.0*GRAVITY*deltaY;
        if(discriminant<0)return Double.NaN;
        return (vertical+Math.sqrt(discriminant))/GRAVITY;
    }

    Vec3 at(double ticks){
        double time=Math.max(0,ticks);
        return start.add(
            launchVelocity.x*time,
            launchVelocity.y*time-.5*GRAVITY*time*time,
            launchVelocity.z*time);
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

        Vec3 start=hunter.position();
        Vec3 destination=Vec3.atCenterOf(target);
        Vec3 direction=destination.subtract(start).multiply(1,0,1);
        double routeDistance=direction.horizontalDistance();
        if(routeDistance<2.2||routeDistance>40)
            return new Result(null,"route-distance: "+routeDistance);
        direction=direction.normalize();
        if(!hunter.headAlignedForJump(destination))
            return new Result(null,"head-not-aligned-with-jump-direction");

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
        if(entryDistance<2.0)return new Result(null,"obstacle-closer-than-two-blocks: "+entryDistance);
        if(entryDistance>9.0)return new Result(null,"obstacle-farther-than-nine-blocks: "+entryDistance);
        if(exitDistance<=entryDistance)return new Result(null,"invalid-obstacle-depth");
        if(hitDistance<1.8)return new Result(null,"ray-hit-too-close: "+hitDistance);

        Surface support=new Surface(hunter.level());
        boolean foundLanding=false,blockedArc=false;
        double firstLanding=exitDistance+.88;
        for(double travel=firstLanding;travel<=exitDistance+1.65;travel+=.25){
            Vec3 approximate=start.add(direction.scale(travel));
            BlockPos landingCell=support.nearFloor(BlockPos.containing(approximate),1);
            if(landingCell==null)continue;
            Vec3 finish=Vec3.atBottomCenterOf(landingCell);
            Vec3 displacement=finish.subtract(start);
            double forward=displacement.dot(direction);
            double lateral=displacement.subtract(direction.scale(forward)).horizontalDistance();
            if(forward<exitDistance+.82||forward>exitDistance+1.8||lateral>.42||
                finish.y<start.y-.25||finish.y>start.y+.58)continue;

            double bodyHalf=.38;
            if(entryDistance-bodyHalf<1.35||exitDistance+bodyHalf+.30>forward)continue;
            double requiredApex=obstacle.getY()+height-start.y+.14;
            if(requiredApex<.30||requiredApex>1.60)continue;

            foundLanding=true;
            double horizontalDistance=displacement.horizontalDistance();
            double minimumApexForReach=GRAVITY*Math.pow(horizontalDistance/.90,2)/8.0;
            double apex=Math.max(requiredApex,minimumApexForReach);
            if(apex>1.60)continue;

            double verticalVelocity=Math.sqrt(2.0*GRAVITY*apex);
            double discriminant=verticalVelocity*verticalVelocity-
                2.0*GRAVITY*(finish.y-start.y);
            if(discriminant<0)continue;
            double flightTime=(verticalVelocity+Math.sqrt(discriminant))/GRAVITY;
            if(!Double.isFinite(flightTime)||flightTime<3||flightTime>24)continue;
            Vec3 horizontalVelocity=displacement.multiply(1,0,1).scale(1.0/flightTime);
            if(horizontalVelocity.horizontalDistance()>.90)continue;
            Vec3 launchVelocity=horizontalVelocity.add(0,verticalVelocity,0);
            ObstacleJump plan=new ObstacleJump(start,finish,obstacle.immutable(),launchVelocity,apex);

            boolean clear=true;
            double priorTime=0;
            Vec3 prior=plan.at(priorTime);
            for(double time=.5;time<flightTime;time+=.5){
                Vec3 next=plan.at(time);
                if(!clear(hunter,prior,next)){
                    clear=false;blockedArc=true;break;
                }
                prior=next;
                priorTime=time;
            }
            if(clear&&!clear(hunter,prior,plan.end())){
                clear=false;
                blockedArc=true;
            }
            if(clear)return new Result(plan,"accepted");
        }
        if(blockedArc)return new Result(null,"all-ballistic-landings-blocked-by-swept-collision");
        if(foundLanding)return new Result(null,"no-ballistic-landing-within-speed-and-apex-bounds");
        return new Result(null,"no-landing-cell-within-bounds");
    }

    static boolean clear(Hunter hunter,Vec3 from,Vec3 to){
        if(hunter==null||from==null||to==null)return false;
        AnatomyPose startPose=hunter.bodyPose().anatomy()
            .translated(from.subtract(hunter.position()));
        return AnatomyCollision.anatomyPathClearForMovement(
            hunter.level(),hunter,startPose,to.subtract(from));
    }
}
