package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Ground support, not the presence of a splash, distinguishes a ford from a pool. */
final class Wading {
    private Wading(){}

    static boolean supportedDepth(double fluidHeight,double tread){
        return tread>0&&fluidHeight<=tread+.001;
    }

    static boolean allowed(Level level,BlockPos at,BlockState state){
        var fluid=state.getFluidState();
        if(fluid.isEmpty())return true;
        if(!fluid.is(FluidTags.WATER)||state.is(Blocks.BUBBLE_COLUMN))return false;
        BlockPos above=at.above();
        if(!level.getFluidState(above).isEmpty())return false;
        if(!state.getCollisionShape(level,at).isEmpty())return Surface.tread(level,at)>0;
        BlockPos support=at.below();
        var floor=level.getBlockState(support);
        if(floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CACTUS)||floor.is(Blocks.CAMPFIRE)
            ||floor.is(Blocks.SOUL_CAMPFIRE)||floor.is(Blocks.POWDER_SNOW))return false;
        double tread=Surface.tread(level,support);
        return supportedDepth(fluid.getHeight(level,at),tread)
            &&level.getBlockState(above).getCollisionShape(level,above).isEmpty();
    }

    static boolean swimming(Entity target){
        if(!target.isInWater())return false;
        Level level=target.level();
        BlockPos at=target.blockPosition();
        var state=level.getBlockState(at);
        if(!state.getFluidState().isEmpty())return !allowed(level,at,state);
        BlockPos below=at.below();
        return !target.onGround()&&!allowed(level,below,level.getBlockState(below));
    }

    // Only inspect columns when the swept hull actually meets liquid.
    // Never change a fluid block or load an unloaded chunk.
    static boolean blocked(Level level,AABB box){
        if(!level.containsAnyLiquid(box))return false;
        for(BlockPos pos:BlockPos.betweenClosed(
            BlockPos.containing(box.minX,box.minY,box.minZ),
            BlockPos.containing(box.maxX-1e-7,box.maxY-1e-7,box.maxZ-1e-7))){
            if(!level.hasChunkAt(pos))return true;
            var state=level.getBlockState(pos);
            var fluid=state.getFluidState();
            if(!fluid.isEmpty()&&pos.getY()+fluid.getHeight(level,pos)>box.minY+.0001
                &&!allowed(level,pos,state))return true;
        }
        return false;
    }
}
