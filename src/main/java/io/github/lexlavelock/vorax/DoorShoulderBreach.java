package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerLevel;

/**
 * Geometric planning and contact validation for the first, running impact on
 * a route-blocking wooden door. This class never destroys blocks: the impact
 * only hands the obstruction to Hunter's existing staged mining sequence.
 */
final class DoorShoulderBreach {
    static final int MAX_RUN_TICKS=12;
    static final double MIN_RUN_UP=1.8;
    static final double MAX_RUN_UP=4.4;
    static final double MAX_LATERAL=.34;
    static final double SPEED_LIMIT=.555;
    private static final double ALIGNMENT=Math.cos(Math.toRadians(17));
    private static final double BOUNDS_EPSILON=1.0e-4;

    record Plan(BlockPos door,BlockPos collisionBlock,Direction face,
                Vec3 direction,Vec3 point,double runUp){
        Plan{
            if(door==null||collisionBlock==null||face==null||direction==null||point==null||
                    !Double.isFinite(runUp)||runUp<0)
                throw new IllegalArgumentException("Incomplete shoulder-breach plan");
            door=door.immutable();
            collisionBlock=collisionBlock.immutable();
            direction=direction.normalize();
        }
    }

    private DoorShoulderBreach(){}

    static Plan find(ServerLevel level,Entity entity,BlockPos target){
        if(level==null||entity==null||target==null||!level.hasChunkAt(target))return null;
        if(!(entity instanceof Hunter hunter))return null;
        AnatomyPose pose=hunter.anatomyPose();
        Vec3 from=pose.require(AnatomyRegion.MUZZLE).worldCenter();
        Vec3 to=aimPoint(target);
        if(from.distanceToSqr(to)<.04)return null;
        BlockHitResult hit=level.clip(new ClipContext(
            from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,entity));
        if(hit.getType()!=HitResult.Type.BLOCK||
            !hit.getDirection().getAxis().isHorizontal()||
            !level.hasChunkAt(hit.getBlockPos()))return null;

        BlockState struckState=level.getBlockState(hit.getBlockPos());
        if(!(struckState.getBlock() instanceof DoorBlock)||
            !struckState.is(BlockTags.WOODEN_DOORS)||
            struckState.getValue(DoorBlock.OPEN))return null;
        BlockPos door=TraversalGeometry.doorBottom(hit.getBlockPos(),
            struckState.getValue(DoorBlock.HALF)==
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        BlockState lower=level.getBlockState(door);
        if(!(lower.getBlock() instanceof DoorBlock)||!lower.is(BlockTags.WOODEN_DOORS)||
            lower.getValue(DoorBlock.OPEN))return null;

        Direction direction=hit.getDirection().getOpposite();
        Vec3 forward=Vec3.atLowerCornerOf(direction.getNormal());
        // Run-up length is measured from the root, but lateral alignment
        // is measured from the actual head/muzzle ray origin. The authored
        // muzzle is intentionally offset from the root; counting that offset
        // as a sideways approach falsely rejects a straight head-first charge.
        Vec3 rootDisplacement=hit.getLocation().subtract(entity.position()).multiply(1,0,1);
        double runUp=rootDisplacement.dot(forward);
        Vec3 headDisplacement=hit.getLocation().subtract(from).multiply(1,0,1);
        double headForward=headDisplacement.dot(forward);
        double lateral=headDisplacement.subtract(forward.scale(headForward)).horizontalDistance();
        if(!runUpValid(runUp,lateral))return null;
        return new Plan(door,hit.getBlockPos(),hit.getDirection(),forward,hit.getLocation(),runUp);
    }

    static Vec3 aimPoint(BlockPos target){
        if(target==null)throw new IllegalArgumentException("Missing door-breach destination");
        // Aim just below the destination floor plane. The head starts above a
        // two-block doorway; aiming at the target's torso would let the ray
        // pass over the lintel and miss the actual obstruction.
        return Vec3.atBottomCenterOf(target).add(0,-.6,0);
    }

    static boolean runUpValid(double distance,double lateral){
        return Double.isFinite(distance)&&Double.isFinite(lateral)&&
            distance>=MIN_RUN_UP&&distance<=MAX_RUN_UP&&
            lateral>=0&&lateral<=MAX_LATERAL;
    }

    static double speed(int elapsedTicks){
        int age=Math.max(0,Math.min(MAX_RUN_TICKS,elapsedTicks));
        double phase=Math.min(1,(age+1.0)/9.0);
        double eased=phase*phase*(3-2*phase);
        return .085+(SPEED_LIMIT-.085)*eased;
    }

    static boolean facing(float yaw,Plan plan){
        if(plan==null||!Float.isFinite(yaw))return false;
        double radians=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(radians),0,Math.cos(radians));
        return forward.dot(plan.direction())>=ALIGNMENT;
    }

    static boolean matchesContact(ServerLevel level,Entity entity,Plan plan,
                                  AnatomyCollision.Contact contact){
        if(level==null||entity==null||plan==null||contact==null||
            contact.region()==null||!contact.region().worldCollidable()||
            contact.obstacle()==null)return false;
        BlockState state=level.getBlockState(plan.collisionBlock());
        if(!(state.getBlock() instanceof DoorBlock)||state.getValue(DoorBlock.OPEN))return false;
        VoxelShape shape=state.getCollisionShape(level,plan.collisionBlock(),
            CollisionContext.of(entity));
        if(shape.isEmpty())return false;
        final boolean[] matches={false};
        shape.forAllBoxes((minX,minY,minZ,maxX,maxY,maxZ)->{
            AABB bounds=new AABB(minX,minY,minZ,maxX,maxY,maxZ).move(plan.collisionBlock());
            if(sameBounds(bounds,contact.obstacle()))matches[0]=true;
        });
        return matches[0];
    }

    private static boolean sameBounds(AABB first,AABB second){
        return Math.abs(first.minX-second.minX)<=BOUNDS_EPSILON&&
            Math.abs(first.minY-second.minY)<=BOUNDS_EPSILON&&
            Math.abs(first.minZ-second.minZ)<=BOUNDS_EPSILON&&
            Math.abs(first.maxX-second.maxX)<=BOUNDS_EPSILON&&
            Math.abs(first.maxY-second.maxY)<=BOUNDS_EPSILON&&
            Math.abs(first.maxZ-second.maxZ)<=BOUNDS_EPSILON;
    }
}
