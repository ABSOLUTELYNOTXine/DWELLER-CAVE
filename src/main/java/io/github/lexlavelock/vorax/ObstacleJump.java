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

    /**
     * Surface encodes a one-block obstruction as a supported rise followed
     * by a level step across its top. That route is a take-off opportunity,
     * not a command to crawl up the vertical face one graph node at a time.
     */
    static boolean isOneBlockRise(Surface.Step first,Surface.Step following){
        return first!=null&&following!=null&&
            first.face()==Direction.DOWN&&first.grade()==1&&
            following.face()==Direction.DOWN&&following.grade()==0&&
            first.pos().getY()==following.pos().getY()&&
            first.pos().distManhattan(following.pos())==1;
    }

    static ObstacleJump find(Hunter hunter,BlockPos target){
        if(target==null||hunter.side()!=Direction.DOWN||!hunter.onGround()||
            hunter.action()!=Hunter.IDLE||hunter.entry()!=0||hunter.bracing()||
            hunter.grade()!=0||hunter.body()==Hunter.LOW||hunter.body()==Hunter.BENT)return null;

        Vec3 start=hunter.position();
        Vec3 destination=Vec3.atCenterOf(target);
        Vec3 direction=destination.subtract(start).multiply(1,0,1);
        double routeDistance=direction.horizontalDistance();
        if(routeDistance<2.2||routeDistance>40)return null;
        direction=direction.normalize();

        Vec3 rayStart=start.add(0,.42,0);
        Vec3 rayEnd=destination.add(0,.42,0);
        BlockHitResult hit=hunter.level().clip(new ClipContext(rayStart,rayEnd,
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hunter));
        if(hit.getType()!=HitResult.Type.BLOCK)return null;

        BlockPos obstacle=hit.getBlockPos();
        BlockState state=hunter.level().getBlockState(obstacle);
        if(state.isAir()||excluded(state)||state.hasBlockEntity()||
            !state.getFluidState().isEmpty())return null;

        var shape=state.getCollisionShape(hunter.level(),obstacle);
        if(shape.isEmpty())return null;
        AABB local=shape.bounds();
        Direction.Axis travelAxis=hit.getDirection().getAxis();
        if(!travelAxis.isHorizontal())return null;
        double axisDirection=travelAxis==Direction.Axis.X?direction.x:direction.z;
        if(Math.abs(axisDirection)<.05)return null;
        double height=local.maxY;
        double depth=travelAxis==Direction.Axis.X?local.getXsize():local.getZsize();
        double width=travelAxis==Direction.Axis.X?local.getZsize():local.getXsize();
        if(height<.18||height>1.35||depth<.1||depth>1.01||width>1.0)return null;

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
        if(entryDistance<.35||exitDistance<=entryDistance||hitDistance<.35)return null;

        Surface support=new Surface(hunter.level());
        for(double travel=Math.max(2.35,exitDistance+.88);travel<=4.3;travel+=.35){
            Vec3 approximate=start.add(direction.scale(travel));
            BlockPos landingCell=support.nearFloor(BlockPos.containing(approximate),1);
            if(landingCell==null)continue;
            Vec3 end=Vec3.atBottomCenterOf(landingCell);
            Vec3 displacement=end.subtract(start);
            double forward=displacement.dot(direction);
            double lateral=displacement.subtract(direction.scale(forward)).horizontalDistance();
            if(forward<exitDistance+.82||forward>4.6||lateral>.42||
                end.y<start.y-.25||end.y>start.y+.58)continue;

            double bodyHalf=.38;
            // The tucked body must still have a little room before the
            // front face. The first part of the arc is a vertical takeoff;
            // horizontal travel begins only after the body clears the lip.
            if(entryDistance-bodyHalf<.06||exitDistance+bodyHalf+.30>forward)continue;
            double apex=obstacle.getY()+height-start.y+.14;
            if(apex<.30||apex>1.60)continue;

            int ticks=Math.max(12,Math.min(16,(int)Math.ceil(forward/.27)+4));
            ObstacleJump plan=new ObstacleJump(start,end,obstacle.immutable(),ticks,apex);
            boolean clear=true;
            for(int i=1;i<=ticks;i++){
                if(!clear(hunter,plan.at(i-1),plan.at(i))){
                    clear=false;break;
                }
            }
            if(clear)return plan;
        }
        return null;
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
