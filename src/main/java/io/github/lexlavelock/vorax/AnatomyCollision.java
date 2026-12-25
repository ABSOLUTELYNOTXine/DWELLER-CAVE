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
 * Authoritative world collision for the four independent head regions.
 * All nineteen anatomical OBBs remain available for exact hit detection,
 * while the neck, torso and appendages do not block locomotion.
 */
final class AnatomyCollision {
    private AnatomyCollision(){}

    static Vec3 clipTranslation(Level level,Entity entity,AnatomyPose pose,Vec3 proposed){
        return clipTranslation(level,entity,pose,pose,proposed);
    }

    static Vec3 clipTranslation(Level level,Entity entity,AnatomyPose startPose,
                                AnatomyPose endPose,Vec3 proposed){
        return clipTranslationDetailed(level,entity,startPose,endPose,proposed).allowed();
    }

    private static ClipResult clipTranslationDetailed(Level level,Entity entity,
                                                        AnatomyPose startPose,AnatomyPose endPose,
                                                        Vec3 proposed){
        if(level==null||entity==null||startPose==null||endPose==null||proposed==null||
            !Double.isFinite(proposed.x)||!Double.isFinite(proposed.y)||!Double.isFinite(proposed.z))
            throw new IllegalArgumentException("Head movement clipping requires finite poses and translation");
        if(proposed.lengthSqr()<1.0e-12)return new ClipResult(Vec3.ZERO,null);

        AnatomyPose requestedEnd=endPose.translated(proposed);
        Optional<AABB> broad=startPose.sweptHeadBounds(requestedEnd);
        if(broad.isEmpty())return new ClipResult(proposed,null);
        AABB sweptBounds=broad.get();
        if(!level.getWorldBorder().isWithinBounds(sweptBounds)||!loaded(level,sweptBounds))
            return new ClipResult(Vec3.ZERO,null);

        List<AABB> obstacles=blockShapes(level,entity,sweptBounds);
        if(startPose.headPathClear(requestedEnd,obstacles))
            return new ClipResult(proposed,null);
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
        return new ClipResult(proposed.scale(safeFraction),
            firstContact(startPose,requestedEnd,obstacles));
    }

    static Contact firstHeadContact(Level level,Entity entity,AnatomyPose startPose,
                                     AnatomyPose endPose){
        if(level==null||entity==null||startPose==null||endPose==null)
            throw new IllegalArgumentException("Head contact query requires complete poses and world");
        Optional<AABB> broad=startPose.sweptHeadBounds(endPose);
        if(broad.isEmpty())return null;
        AABB bounds=broad.get();
        if(!level.getWorldBorder().isWithinBounds(bounds)||!loaded(level,bounds))
            return new Contact(null,null,bounds);
        return firstContact(startPose,endPose,blockShapes(level,entity,bounds));
    }

    private static Contact firstContact(AnatomyPose startPose,AnatomyPose endPose,
                                        List<AABB> obstacles){
        for(AnatomyPose.PartTransform start:startPose.parts()){
            if(!start.worldCollidable())continue;
            AnatomyPose.PartTransform end=endPose.part(start.id()).orElse(null);
            if(end==null||!end.worldCollidable())continue;
            for(AABB obstacle:obstacles)
                if(start.sweptIntersects(end,obstacle))
                    return new Contact(AnatomyRegion.fromKey(start.id()),start.id(),obstacle);
        }
        for(AnatomyPose.PartTransform end:endPose.parts()){
            if(!end.worldCollidable()||startPose.part(end.id()).isPresent())continue;
            for(AABB obstacle:obstacles)
                if(end.sweptIntersects(end,obstacle))
                    return new Contact(AnatomyRegion.fromKey(end.id()),end.id(),obstacle);
        }
        return null;
    }

    record Contact(AnatomyRegion region,String partId,AABB obstacle){}
    record Movement(Vec3 requested,Vec3 allowed,Vec3 actual,Contact contact){}
    private record ClipResult(Vec3 allowed,Contact contact){}

    static Vec3 moveHeadLimited(Level level,Entity entity,AnatomyPose pose,Vec3 proposed){
        return moveHeadLimited(level,entity,pose,pose,proposed);
    }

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
        for(int chunkX=minChunkX;chunkX<=maxChunkX;chunkX++)
            for(int chunkZ=minChunkZ;chunkZ<=maxChunkZ;chunkZ++)
                if(!level.hasChunkAt(new BlockPos(chunkX<<4,sampleY,chunkZ<<4)))return false;
        return true;
    }

    record FluidContact(BlockPos position,AABB bounds,String partId){}

    static FluidContact firstHeadFluidContact(Level level,Entity entity,
                                               AnatomyPose pose,Vec3 translation){
        if(level==null||entity==null||pose==null||translation==null)
            throw new IllegalArgumentException("Head fluid query requires a level, anatomy pose and translation");
        Optional<AABB> bounds=pose.sweptHeadBounds(translation);
        if(bounds.isEmpty())return null;
        AABB swept=bounds.get();
        if(!level.getWorldBorder().isWithinBounds(swept)||!loaded(level,swept))return null;
        AnatomyPose endPose=pose.translated(translation);

        int minX=Mth.floor(swept.minX),maxX=Mth.floor(swept.maxX);
        int minY=Mth.floor(swept.minY),maxY=Mth.floor(swept.maxY);
        int minZ=Mth.floor(swept.minZ),maxZ=Mth.floor(swept.maxZ);
        for(int x=minX;x<=maxX;x++)
            for(int y=minY;y<=maxY;y++)
                for(int z=minZ;z<=maxZ;z++){
                    BlockPos pos=new BlockPos(x,y,z);
                    var fluid=level.getFluidState(pos);
                    if(fluid.isEmpty())continue;
                    VoxelShape shape=fluid.getShape(level,pos);
                    if(shape.isEmpty())continue;
                    final FluidContact[] contact={null};
                    shape.forAllBoxes((minBoxX,minBoxY,minBoxZ,maxBoxX,maxBoxY,maxBoxZ)->{
                        if(contact[0]!=null)return;
                        AABB fluidBounds=new AABB(
                            minBoxX+pos.getX(),minBoxY+pos.getY(),minBoxZ+pos.getZ(),
                            maxBoxX+pos.getX(),maxBoxY+pos.getY(),maxBoxZ+pos.getZ());
                        if(!swept.intersects(fluidBounds))return;
                        for(AnatomyPose.PartTransform start:pose.parts()){
                            if(!start.worldCollidable())continue;
                            AnatomyPose.PartTransform end=endPose.part(start.id()).orElse(null);
                            if(end!=null&&end.worldCollidable()&&start.sweptIntersects(end,fluidBounds)){
                                contact[0]=new FluidContact(pos.immutable(),fluidBounds,start.id());
                                return;
                            }
                        }
                        for(AnatomyPose.PartTransform end:endPose.parts()){
                            if(!end.worldCollidable()||pose.part(end.id()).isPresent())continue;
                            if(end.sweptIntersects(end,fluidBounds)){
                                contact[0]=new FluidContact(pos.immutable(),fluidBounds,end.id());
                                return;
                            }
                        }
                    });
                    if(contact[0]!=null)return contact[0];
                }
        return null;
    }

    static boolean headPathIntersectsLiquid(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        if(level==null||entity==null||pose==null||translation==null)
            throw new IllegalArgumentException("Head fluid query requires a level, anatomy pose and translation");
        Optional<AABB> bounds=pose.sweptHeadBounds(translation);
        if(bounds.isEmpty())return false;
        AABB swept=bounds.get();
        if(!level.getWorldBorder().isWithinBounds(swept)||!loaded(level,swept))return true;
        return firstHeadFluidContact(level,entity,pose,translation)!=null;
    }

    static boolean headPathClearForMovement(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        return headPathClear(level,entity,pose,translation)&&
            !headPathIntersectsLiquid(level,entity,pose,translation);
    }

    static boolean headPathClear(Level level,Entity entity,AnatomyPose pose,Vec3 translation){
        if(pose==null)throw new IllegalArgumentException("Head collision query requires a solved pose");
        return headPathClear(level,entity,pose.sweptHeadBounds(translation),
            obstacle->pose.sweptHeadIntersects(translation,obstacle));
    }

    static boolean headPathClear(Level level,Entity entity,AnatomyPose startPose,AnatomyPose endPose){
        if(startPose==null||endPose==null)
            throw new IllegalArgumentException("Head collision query requires both solved poses");
        return headPathClear(level,entity,startPose.sweptHeadBounds(endPose),
            obstacle->startPose.sweptHeadIntersects(endPose,obstacle));
    }

    private static boolean headPathClear(Level level,Entity entity,Optional<AABB> optionalBounds,
                                         Predicate<AABB> intersects){
        if(level==null||entity==null)
            throw new IllegalArgumentException("Head collision query requires a level and entity");
        if(optionalBounds.isEmpty())return true;
        AABB sweptBounds=optionalBounds.get();
        if(!level.getWorldBorder().isWithinBounds(sweptBounds)||!loaded(level,sweptBounds))return false;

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
