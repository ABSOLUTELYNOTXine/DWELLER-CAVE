package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Authoritative block-query adapter for the solved head assembly used by
 * Hunter.travel. It clips the logical root translation against SKULL, MUZZLE
 * and BRIDGE only, then moves the root through the longest safe prefix.
 *
 * The posture-sized root AABB still serves as a clearance envelope in posture
 * fitting and some liquid / engine queries. This class does not claim that all
 * non-travel root-AABB consumers have been replaced.
 */
final class AnatomyCollision {
    private AnatomyCollision(){}

    /**
     * Clip one proposed root translation against the solved head assembly.
     * World block shapes are collected once for the full swept broad phase;
     * a bounded binary search then finds the longest safe prefix.
     */
    static Vec3 clipTranslation(Level level,Entity entity,AnatomyPose pose,Vec3 proposed){
        if(level==null||entity==null||pose==null||proposed==null||
            !Double.isFinite(proposed.x)||!Double.isFinite(proposed.y)||!Double.isFinite(proposed.z))
            throw new IllegalArgumentException("Head movement clipping requires finite inputs");
        if(proposed.lengthSqr()<1.0e-12)return Vec3.ZERO;

        Optional<AABB> optionalBounds=pose.sweptHeadBounds(proposed);
        if(optionalBounds.isEmpty())return proposed;
        AABB sweptBounds=optionalBounds.get();
        if(!level.getWorldBorder().isWithinBounds(sweptBounds))return Vec3.ZERO;
        if(!loaded(level,sweptBounds))return Vec3.ZERO;

        List<AABB> obstacles=new ArrayList<>();
        for(VoxelShape shape:level.getBlockCollisions(entity,sweptBounds)){
            if(shape.isEmpty())continue;
            shape.forAllBoxes((minX,minY,minZ,maxX,maxY,maxZ)->{
                AABB obstacle=new AABB(minX,minY,minZ,maxX,maxY,maxZ);
                if(sweptBounds.intersects(obstacle))obstacles.add(obstacle);
            });
        }

        if(pose.headPathClear(proposed,obstacles))return proposed;
        if(!pose.headPathClear(Vec3.ZERO,obstacles))return Vec3.ZERO;

        double low=0,high=1;
        for(int i=0;i<12;i++){
            double middle=(low+high)*.5;
            Vec3 candidate=proposed.scale(middle);
            if(pose.headPathClear(candidate,obstacles))low=middle;
            else high=middle;
        }
        double length=proposed.length();
        double safeFraction=Math.max(0,low-Math.min(low,.001/length));
        return proposed.scale(safeFraction);
    }

    /** Clip translation while the support frame changes between solved head poses. */
    static Vec3 clipTranslation(Level level,Entity entity,AnatomyPose startPose,
                                AnatomyPose endPose,Vec3 proposed){
        return clipTranslationDetailed(level,entity,startPose,endPose,proposed).allowed();
    }

    private static ClipResult clipTranslationDetailed(Level level,Entity entity,
                                                        AnatomyPose startPose,AnatomyPose endPose,
                                                        Vec3 proposed){
        if(level==null||entity==null||startPose==null||endPose==null||proposed==null||
            !Double.isFinite(proposed.x)||!Double.isFinite(proposed.y)||!Double.isFinite(proposed.z))
            throw new IllegalArgumentException("Rotating head movement clipping requires finite poses and translation");
        if(proposed.lengthSqr()<1.0e-12)return new ClipResult(Vec3.ZERO,null);
        Optional<AABB> broad=startPose.sweptHeadBounds(endPose.translated(proposed));
        if(broad.isEmpty())return new ClipResult(proposed,null);
        AABB sweptBounds=broad.get();
        if(!level.getWorldBorder().isWithinBounds(sweptBounds)||!loaded(level,sweptBounds))return new ClipResult(Vec3.ZERO,null);

        List<AABB> obstacles=blockShapes(level,entity,sweptBounds);
        if(startPose.headPathClear(endPose.translated(proposed),obstacles))return new ClipResult(proposed,null);
        if(!startPose.headPathClear(endPose,obstacles))
            return new ClipResult(Vec3.ZERO,firstContact(startPose,endPose,obstacles));

        double low=0,high=1;
        for(int i=0;i<12;i++){
            double middle=(low+high)*.5;
            AnatomyPose candidate=endPose.translated(proposed.scale(middle));
            if(startPose.headPathClear(candidate,obstacles))low=middle;
            else high=middle;
        }
        double length=proposed.length();
        double safeFraction=Math.max(0,low-Math.min(low,.001/length));
        Vec3 allowed=proposed.scale(safeFraction);
        AnatomyPose blockedEnd=endPose.translated(proposed);
        return new ClipResult(allowed,firstContact(startPose,blockedEnd,obstacles));
    }

    private static Contact firstContact(AnatomyPose startPose,AnatomyPose endPose,
                                        List<AABB> obstacles){
        for(AnatomyRegion region:AnatomyPose.worldCollisionRegions()){
            AnatomyPose.PartPose start=startPose.require(region);
            AnatomyPose.PartPose end=endPose.require(region);
            for(AABB obstacle:obstacles){
                if(AnatomyGeometry.sweptIntersectsAabb(start.geometry(),
                    start.worldCenter(),end.worldCenter(),start.worldOrientation(),
                    end.worldOrientation(),obstacle))return new Contact(region,obstacle);
            }
        }
        return null;
    }

    record Contact(AnatomyRegion region,AABB obstacle){}
    record Movement(Vec3 requested,Vec3 allowed,Vec3 actual,Contact contact){}

    private record ClipResult(Vec3 allowed,Contact contact){}

    static Vec3 moveHeadLimited(Level level,Entity entity,AnatomyPose startPose,
                                AnatomyPose endPose,Vec3 proposed){
        return moveHeadLimitedDetailed(level,entity,startPose,endPose,proposed).actual();
    }

    static Movement moveHeadLimitedDetailed(Level level,Entity entity,AnatomyPose startPose,
                                             AnatomyPose endPose,Vec3 proposed){
        ClipResult result=clipTranslationDetailed(level,entity,startPose,endPose,proposed);
        Vec3 safe=result.allowed();
        if(safe.lengthSqr()<1.0e-12)
            return new Movement(proposed,safe,Vec3.ZERO,result.contact());
        Vec3 origin=entity.position();
        boolean previousNoPhysics=entity.noPhysics;
        entity.noPhysics=true;
        try{
            entity.move(net.minecraft.world.entity.MoverType.SELF,safe);
        }finally{
            entity.noPhysics=previousNoPhysics;
        }
        return new Movement(proposed,safe,entity.position().subtract(origin),result.contact());
    }

    private static List<AABB> blockShapes(Level level,Entity entity,AABB bounds){
        List<AABB> obstacles=new ArrayList<>();
        for(VoxelShape shape:level.getBlockCollisions(entity,bounds)){
            if(shape.isEmpty())continue;
            shape.forAllBoxes((minX,minY,minZ,maxX,maxY,maxZ)->{
                AABB obstacle=new AABB(minX,minY,minZ,maxX,maxY,maxZ);
                if(bounds.intersects(obstacle))obstacles.add(obstacle);
            });
        }
        return obstacles;
    }

    private static boolean loaded(Level level,AABB bounds){
        int minChunkX=Mth.floor(bounds.minX)>>4;
        int maxChunkX=Mth.floor(bounds.maxX)>>4;
        int minChunkZ=Mth.floor(bounds.minZ)>>4;
        int maxChunkZ=Mth.floor(bounds.maxZ)>>4;
        int sampleY=Mth.floor(bounds.minY);
        for(int chunkX=minChunkX;chunkX<=maxChunkX;chunkX++){
            for(int chunkZ=minChunkZ;chunkZ<=maxChunkZ;chunkZ++){
                if(!level.hasChunkAt(new BlockPos(chunkX<<4,sampleY,chunkZ<<4)))return false;
            }
        }
        return true;
    }

    /**
     * Move the entity's logical anchor by the longest safe head-only translation.
     * The entity's ordinary block collider is disabled only for Entity.move;
     * the solved head assembly has already performed the authoritative block test.
     */
    static Vec3 moveHeadLimited(Level level,Entity entity,AnatomyPose pose,Vec3 proposed){
        Vec3 safe=clipTranslation(level,entity,pose,proposed);
        if(safe.lengthSqr()<1.0e-12)return Vec3.ZERO;
        Vec3 origin=entity.position();
        boolean previousNoPhysics=entity.noPhysics;
        entity.noPhysics=true;
        try{
            entity.move(net.minecraft.world.entity.MoverType.SELF,safe);
        }finally{
            entity.noPhysics=previousNoPhysics;
        }
        return entity.position().subtract(origin);
    }

    static boolean headPathIntersectsLiquid(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        if(level==null||entity==null||pose==null||translation==null)
            throw new IllegalArgumentException("Head fluid query requires a level, entity, pose and translation");
        Optional<AABB> bounds=pose.sweptHeadBounds(translation);
        if(bounds.isEmpty())return false;
        AABB swept=bounds.get();
        if(!level.getWorldBorder().isWithinBounds(swept)||!loaded(level,swept))return true;

        int minX=Mth.floor(swept.minX),maxX=Mth.floor(swept.maxX);
        int minY=Mth.floor(swept.minY),maxY=Mth.floor(swept.maxY);
        int minZ=Mth.floor(swept.minZ),maxZ=Mth.floor(swept.maxZ);
        for(int x=minX;x<=maxX;x++){
            for(int y=minY;y<=maxY;y++){
                for(int z=minZ;z<=maxZ;z++){
                    BlockPos pos=new BlockPos(x,y,z);
                    var fluid=level.getFluidState(pos);
                    if(fluid.isEmpty())continue;
                    VoxelShape shape=fluid.getShape(level,pos);
                    if(shape.isEmpty())continue;
                    boolean[] intersects={false};
                    shape.forAllBoxes((minBoxX,minBoxY,minBoxZ,maxBoxX,maxBoxY,maxBoxZ)->{
                        if(intersects[0])return;
                        AABB fluidBounds=new AABB(
                            minBoxX+pos.getX(),minBoxY+pos.getY(),minBoxZ+pos.getZ(),
                            maxBoxX+pos.getX(),maxBoxY+pos.getY(),maxBoxZ+pos.getZ());
                        if(swept.intersects(fluidBounds)&&
                            pose.sweptHeadIntersects(translation,fluidBounds))intersects[0]=true;
                    });
                    if(intersects[0])return true;
                }
            }
        }
        return false;
    }

    static boolean headPathClearForMovement(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        return headPathClear(level,entity,pose,translation)&&
            !headPathIntersectsLiquid(level,entity,pose,translation);
    }

    static boolean headPathClear(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        if(pose==null)throw new IllegalArgumentException("Head collision query requires an anatomy pose");
        return headPathClear(level,entity,pose.sweptHeadBounds(translation),
            obstacle->pose.sweptHeadIntersects(translation,obstacle));
    }

    static boolean headPathClear(Level level,Entity entity,AnatomyPose startPose,AnatomyPose endPose){
        if(startPose==null||endPose==null)
            throw new IllegalArgumentException("Rotational head collision query requires both poses");
        return headPathClear(level,entity,startPose.sweptHeadBounds(endPose),
            obstacle->startPose.sweptHeadIntersects(endPose,obstacle));
    }

    private static boolean headPathClear(Level level,Entity entity,Optional<AABB> optionalBounds,
                                         Predicate<AABB> intersects){
        if(level==null||entity==null)
            throw new IllegalArgumentException("Head collision query requires a level and entity");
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
                if(sweptBounds.intersects(obstacle)&&intersects.test(obstacle))blocked[0]=true;
            });
            if(blocked[0])return false;
        }
        return true;
    }
}
