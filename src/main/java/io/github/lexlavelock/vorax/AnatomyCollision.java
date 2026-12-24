package io.github.lexlavelock.vorax;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * World-query adapter for the solved head-only anatomy collider.
 *
 * The root entity AABB is still used by vanilla movement today. This adapter
 * is the exact block-shape query needed by the future head-led movement solver;
 * it deliberately does not turn the neck, torso, or limbs into solid colliders.
 */
final class AnatomyCollision {
    private AnatomyCollision(){}

    static boolean headPathClear(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        if(level==null||entity==null||pose==null)
            throw new IllegalArgumentException("Head collision query requires a level, entity and pose");

        Optional<AABB> optionalBounds=pose.sweptHeadBounds(translation);
        if(optionalBounds.isEmpty())return true;
        AABB sweptBounds=optionalBounds.get();
        if(!level.getWorldBorder().isWithinBounds(sweptBounds))return false;

        int minChunkX=Mth.floor(sweptBounds.minX)>>4;
        int maxChunkX=Mth.floor(sweptBounds.maxX)>>4;
        int minChunkZ=Mth.floor(sweptBounds.minZ)>>4;
        int maxChunkZ=Mth.floor(sweptBounds.maxZ)>>4;
        int sampleY=Mth.floor(sweptBounds.minY);
        for(int chunkX=minChunkX;chunkX<=maxChunkX;chunkX++){
            for(int chunkZ=minChunkZ;chunkZ<=maxChunkZ;chunkZ++){
                BlockPos sample=new BlockPos(chunkX<<4,sampleY,chunkZ<<4);
                if(!level.hasChunkAt(sample))return false;
            }
        }

        for(VoxelShape shape:level.getBlockCollisions(entity,sweptBounds)){
            if(shape.isEmpty())continue;
            boolean[] blocked={false};
            shape.forAllBoxes((minX,minY,minZ,maxX,maxY,maxZ)->{
                if(blocked[0])return;
                AABB obstacle=new AABB(minX,minY,minZ,maxX,maxY,maxZ);
                if(sweptBounds.intersects(obstacle)&&
                    pose.sweptHeadIntersects(translation,obstacle))blocked[0]=true;
            });
            if(blocked[0])return false;
        }
        return true;
    }
}
