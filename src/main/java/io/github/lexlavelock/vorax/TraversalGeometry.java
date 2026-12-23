package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Pure geometry helpers shared by runtime interactions and deterministic tests. */
final class TraversalGeometry {
    private TraversalGeometry(){}

    static BlockPos doorBottom(BlockPos pos,boolean upperHalf){
        return upperHalf?pos.below():pos;
    }

    static int glassDepthLayers(AABB body,Direction.Axis normal){
        double extent=switch(normal){
            case X -> body.getXsize();
            case Y -> body.getYsize();
            case Z -> body.getZsize();
        };
        return Math.max(1,Math.min(8,(int)Math.ceil(extent)+1));
    }
}
