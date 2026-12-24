package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Immutable server-authored snapshot of the anatomical anchors that currently
 * have authoritative transforms. Client interpolation and multipart placement
 * consume these same anchors; unimplemented regions remain absent.
 */
final class AnatomyPose {
    record PartPose(
        AnatomyRegion region,
        Vec3 anchorLocalCenter,
        Vec3 resolvedLocalCenter,
        Vec3 worldCenter,
        Quaternionf localOrientation,
        Quaternionf worldOrientation,
        AnatomyGeometry.Shape geometry
    ){
        PartPose {
            if(region==null||anchorLocalCenter==null||resolvedLocalCenter==null||
                worldCenter==null||geometry==null)
                throw new IllegalArgumentException("Incomplete anatomy region pose");
            localOrientation=copyNormalized(localOrientation);
            worldOrientation=copyNormalized(worldOrientation);
        }

        @Override public Quaternionf localOrientation(){
            return new Quaternionf(localOrientation);
        }

        @Override public Quaternionf worldOrientation(){
            return new Quaternionf(worldOrientation);
        }

        AABB worldBounds(){
            return AnatomyGeometry.worldBounds(geometry,worldCenter,worldOrientation);
        }

        boolean contains(Vec3 worldPoint){
            return AnatomyGeometry.contains(geometry,worldCenter,worldOrientation,worldPoint);
        }

        OptionalDouble intersectionFraction(Vec3 worldStart,Vec3 worldEnd){
            return AnatomyGeometry.intersectionFraction(
                geometry,worldCenter,worldOrientation,worldStart,worldEnd);
        }

        boolean intersectsSegment(Vec3 worldStart,Vec3 worldEnd){
            return intersectionFraction(worldStart,worldEnd).isPresent();
        }
    }

    record RayHit(AnatomyRegion region,double fraction,Vec3 point){
        RayHit {
            if(region==null||point==null||!Double.isFinite(fraction)||fraction<0||fraction>1)
                throw new IllegalArgumentException("Invalid anatomy ray hit");
        }
    }

    private static final java.util.List<AnatomyRegion> WORLD_COLLISION_HEAD=java.util.List.of(
        AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE);

    private final BodyFrame frame;
    private final Map<AnatomyRegion,PartPose> regions;

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions){
        this.frame=frame;
        this.regions=Map.copyOf(regions);
    }

    static AnatomyPose fromBodyPose(BodyPose pose){
        BodyFrame frame=pose.frame();
        Quaternionf supportRotation=frame.rotation();

        // BodyPose's torso anchor is the pelvis joint, not the centre of the
        // rendered BODY mesh. Skin.pose places WAIST from hip -> spine and
        // BODY from spine -> neck, then builds the neck from that pivot to
        // the corrected skull centre. Keep those same segment endpoints.
        Vec3 hip=pose.torso().localCenter();
        Vec3 neckPivot=pose.neckAnchorLocal();
        Vec3 headPivot=pose.headAnchorLocal();
        Vec3 spine=hip.lerp(neckPivot,.36);

        Quaternionf torsoLocal=pose.torso().localOrientation();
        Quaternionf neckJointLocal=new Quaternionf(torsoLocal)
            .mul(pose.neck().localOrientation()).normalize();
        Quaternionf skullLocal=new Quaternionf(neckJointLocal)
            .mul(pose.head().localOrientation()).normalize();

        EnumMap<AnatomyRegion,PartPose> regions=new EnumMap<>(AnatomyRegion.class);
        addLink(regions,frame,supportRotation,AnatomyRegion.WAIST,hip,hip,spine,torsoLocal);
        addLink(regions,frame,supportRotation,AnatomyRegion.TORSO,spine,spine,neckPivot,torsoLocal);
        addLink(regions,frame,supportRotation,AnatomyRegion.NECK,neckPivot,neckPivot,headPivot,neckJointLocal);
        Vec3 skullCenter=pose.head().localCenter();
        addPoint(regions,frame,supportRotation,AnatomyRegion.SKULL,
            skullCenter,headPivot,skullLocal);

        // Fixed facial meshes use the renderer's authored offsets relative to
        // the skull transform. The lower jaw is a separate damage mesh, but is
        // not a hard world blocker because its open hinge volume overlaps the
        // soft torso envelope during normal articulation.
        Vec3 muzzleOffset=new Vec3(0,-2/12.0,7/12.0);
        addPoint(regions,frame,supportRotation,AnatomyRegion.MUZZLE,headPivot,
            headPivot.add(rotate(skullLocal,muzzleOffset)),skullLocal);

        Quaternionf bridgeJoint=new Quaternionf().rotationX((float)Math.atan2(2.0,6.0));
        Quaternionf bridgeLocal=new Quaternionf(skullLocal).mul(bridgeJoint).normalize();
        Vec3 bridgeOffset=new Vec3(0,-1/12.0,10/12.0).add(
            rotate(bridgeJoint,new Vec3(0,-1/12.0,-3.5/12.0)));
        addPoint(regions,frame,supportRotation,AnatomyRegion.BRIDGE,headPivot,
            headPivot.add(rotate(skullLocal,bridgeOffset)),bridgeLocal);

        float jawHalfAngle=(float)(pose.jawHinge()*.5);
        Quaternionf jawJoint=new Quaternionf().rotationX(jawHalfAngle);
        Quaternionf jawLocal=new Quaternionf(skullLocal).mul(jawJoint).mul(jawJoint).normalize();
        Vec3 jawPivotOffset=new Vec3(0,-3/12.0,-2/12.0);
        Vec3 jawOffset=new Vec3(0,-1/12.0,5.5/12.0);
        Vec3 jawCenter=headPivot.add(rotate(skullLocal,
            jawPivotOffset.add(rotate(jawJoint,jawOffset))));
        addPoint(regions,frame,supportRotation,AnatomyRegion.JAW,headPivot,jawCenter,jawLocal);

        // Appendage transforms are authored by the same server-side
        // two-bone kinematics that the procedural renderer uses.
        for(Map.Entry<AnatomyRegion,BodyPose.MeshPose> entry:pose.appendages().entrySet()){
            AnatomyRegion region=entry.getKey();
            BodyPose.MeshPose mesh=entry.getValue();
            Quaternionf meshOrientation=mesh.localOrientation();
            if(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM)
                meshOrientation.rotateX((float)(Math.PI*.5));
            addPoint(regions,frame,supportRotation,region,
                mesh.anchorLocalCenter(),mesh.resolvedLocalCenter(),meshOrientation);
        }
        return new AnatomyPose(frame,regions);
    }

    private static void addLink(EnumMap<AnatomyRegion,PartPose> regions,BodyFrame frame,
                                Quaternionf supportRotation,AnatomyRegion region,
                                Vec3 anchorLocal,Vec3 startLocal,Vec3 endLocal,
                                Quaternionf fallbackOrientation){
        Vec3 delta=endLocal.subtract(startLocal);
        Quaternionf local=directionOrientation(startLocal,endLocal,fallbackOrientation);
        Vec3 center=startLocal.add(endLocal).scale(.5);
        Quaternionf world=BodyPose.combineOrientation(supportRotation,local);
        regions.put(region,new PartPose(region,anchorLocal,center,
            frame.toWorld(center),local,world,region.geometry()));
    }

    private static void addPoint(EnumMap<AnatomyRegion,PartPose> regions,BodyFrame frame,
                                 Quaternionf supportRotation,AnatomyRegion region,
                                 Vec3 anchorLocal,Vec3 resolvedLocal,Quaternionf localOrientation){
        Quaternionf local=copyNormalized(localOrientation);
        Quaternionf world=BodyPose.combineOrientation(supportRotation,local);
        regions.put(region,new PartPose(region,anchorLocal,resolvedLocal,
            frame.toWorld(resolvedLocal),local,world,region.geometry()));
    }

    private static Vec3 rotate(Quaternionf rotation,Vec3 value){
        org.joml.Vector3f transformed=rotation.transform(new org.joml.Vector3f(
            (float)value.x,(float)value.y,(float)value.z));
        return new Vec3(transformed.x,transformed.y,transformed.z);
    }

    private static Quaternionf directionOrientation(Vec3 start,Vec3 end,Quaternionf fallback){
        return AnatomyKinematics.orientationAlongY(start,end,fallback);
    }

    private static Quaternionf copyNormalized(Quaternionf value){
        if(value==null||!Float.isFinite(value.x)||!Float.isFinite(value.y)||
            !Float.isFinite(value.z)||!Float.isFinite(value.w))
            throw new IllegalArgumentException("Non-finite anatomy orientation");
        float length=value.lengthSquared();
        if(!Float.isFinite(length)||length<1.0e-12f)
            throw new IllegalArgumentException("Degenerate anatomy orientation");
        return new Quaternionf(value).normalize();
    }

    BodyFrame frame(){return frame;}

    AnatomyPose translated(Vec3 displacement){
        if(displacement==null||!Double.isFinite(displacement.x)||
            !Double.isFinite(displacement.y)||!Double.isFinite(displacement.z))
            throw new IllegalArgumentException("Non-finite anatomy translation");
        EnumMap<AnatomyRegion,PartPose> translated=new EnumMap<>(AnatomyRegion.class);
        for(PartPose part:regions.values()){
            translated.put(part.region(),new PartPose(part.region(),part.anchorLocalCenter(),
                part.resolvedLocalCenter(),part.worldCenter().add(displacement),
                part.localOrientation(),part.worldOrientation(),part.geometry()));
        }
        return new AnatomyPose(frame.translated(displacement),translated);
    }

    AnatomyPose rebasedTo(BodyFrame nextFrame){
        if(nextFrame==null)throw new IllegalArgumentException("Missing anatomy support frame");
        Quaternionf delta=new Quaternionf(nextFrame.rotation())
            .mul(new Quaternionf(frame.rotation()).invert()).normalize();
        EnumMap<AnatomyRegion,PartPose> rebased=new EnumMap<>(AnatomyRegion.class);
        for(PartPose part:regions.values()){
            Vec3 localWorldOffset=part.worldCenter().subtract(frame.origin());
            Vec3 center=nextFrame.origin().add(rotate(delta,localWorldOffset));
            Quaternionf orientation=new Quaternionf(delta).mul(part.worldOrientation()).normalize();
            rebased.put(part.region(),new PartPose(part.region(),part.anchorLocalCenter(),
                part.resolvedLocalCenter(),center,part.localOrientation(),orientation,part.geometry()));
        }
        return new AnatomyPose(nextFrame,rebased);
    }

    Optional<PartPose> region(AnatomyRegion region){
        return Optional.ofNullable(regions.get(region));
    }

    PartPose require(AnatomyRegion region){
        PartPose pose=regions.get(region);
        if(pose==null)throw new IllegalStateException(
            "No authoritative transform is available for anatomy region "+
                (region==null?"<null>":region.key()));
        return pose;
    }

    boolean contains(AnatomyRegion region,Vec3 point){
        PartPose pose=regions.get(region);
        return pose!=null&&pose.contains(point);
    }

    boolean intersectsSegment(AnatomyRegion region,Vec3 start,Vec3 end){
        PartPose pose=regions.get(region);
        return pose!=null&&pose.intersectsSegment(start,end);
    }

    Optional<AABB> worldBounds(AnatomyRegion region){
        PartPose pose=regions.get(region);
        return pose==null?Optional.empty():Optional.of(pose.worldBounds());
    }

    /**
     * Hard block collision is limited to SKULL, MUZZLE and BRIDGE. The moving
     * JAW keeps its own damage OBB, but its open hinge volume overlaps the soft
     * torso envelope and must not become a rigid world blocker. NECK, TORSO,
     * WAIST and appendages likewise remain articulated, non-blocking geometry.
     */
    static java.util.List<AnatomyRegion> worldCollisionRegions(){
        return WORLD_COLLISION_HEAD;
    }

    Optional<AABB> sweptHeadBounds(Vec3 translation){
        if(translation==null||!Double.isFinite(translation.x)||
            !Double.isFinite(translation.y)||!Double.isFinite(translation.z))
            throw new IllegalArgumentException("Non-finite head sweep translation");
        AABB bounds=null;
        for(AnatomyRegion region:WORLD_COLLISION_HEAD){
            PartPose part=regions.get(region);
            if(part==null)continue;
            AABB start=part.worldBounds();
            AABB end=AnatomyGeometry.worldBounds(part.geometry(),
                part.worldCenter().add(translation),part.worldOrientation());
            AABB swept=start.minmax(end);
            bounds=bounds==null?swept:bounds.minmax(swept);
        }
        return Optional.ofNullable(bounds);
    }

    Optional<AABB> sweptHeadBounds(AnatomyPose endPose){
        if(endPose==null)throw new IllegalArgumentException("Missing end anatomy pose");
        AABB bounds=null;
        for(AnatomyRegion region:WORLD_COLLISION_HEAD){
            PartPose startPart=regions.get(region),endPart=endPose.regions.get(region);
            if(startPart==null&&endPart==null)continue;
            if(startPart==null||endPart==null)
                throw new IllegalStateException("Head collider region changed during a movement sweep: "+region.key());
            AnatomyGeometry.Shape shape=startPart.geometry();
            double radius=Math.sqrt(shape.width()*shape.width()+
                shape.height()*shape.height()+shape.depth()*shape.depth())*.5+1.0e-7;
            Vec3 start=startPart.worldCenter(),end=endPart.worldCenter();
            AABB swept=new AABB(
                Math.min(start.x,end.x)-radius,Math.min(start.y,end.y)-radius,
                Math.min(start.z,end.z)-radius,Math.max(start.x,end.x)+radius,
                Math.max(start.y,end.y)+radius,Math.max(start.z,end.z)+radius);
            bounds=bounds==null?swept:bounds.minmax(swept);
        }
        return Optional.ofNullable(bounds);
    }

    boolean sweptHeadIntersects(AnatomyPose endPose,AABB obstacle){
        if(obstacle==null)return false;
        if(endPose==null)throw new IllegalArgumentException("Missing end anatomy pose");
        for(AnatomyRegion region:WORLD_COLLISION_HEAD){
            PartPose startPart=regions.get(region),endPart=endPose.regions.get(region);
            if(startPart==null&&endPart==null)continue;
            if(startPart==null||endPart==null)
                throw new IllegalStateException("Head collider region changed during a movement sweep: "+region.key());
            if(AnatomyGeometry.sweptIntersectsAabb(startPart.geometry(),
                startPart.worldCenter(),endPart.worldCenter(),
                startPart.worldOrientation(),endPart.worldOrientation(),obstacle))return true;
        }
        return false;
    }

    boolean headPathClear(AnatomyPose endPose,Iterable<AABB> obstacles){
        Optional<AABB> broad=sweptHeadBounds(endPose);
        if(broad.isEmpty())return true;
        for(AABB obstacle:obstacles){
            if(obstacle!=null&&broad.get().intersects(obstacle)&&
                sweptHeadIntersects(endPose,obstacle))return false;
        }
        return true;
    }

    boolean sweptHeadIntersects(Vec3 translation,AABB obstacle){
        if(obstacle==null)return false;
        if(translation==null||!Double.isFinite(translation.x)||
            !Double.isFinite(translation.y)||!Double.isFinite(translation.z))
            throw new IllegalArgumentException("Non-finite head sweep translation");
        for(AnatomyRegion region:WORLD_COLLISION_HEAD){
            PartPose part=regions.get(region);
            if(part!=null&&AnatomyGeometry.sweptIntersectsAabb(
                part.geometry(),part.worldCenter(),part.worldCenter().add(translation),
                part.worldOrientation(),obstacle))return true;
        }
        return false;
    }

    boolean headPathClear(Vec3 translation,Iterable<AABB> obstacles){
        Optional<AABB> broad=sweptHeadBounds(translation);
        if(broad.isEmpty())return true;
        for(AABB obstacle:obstacles){
            if(obstacle!=null&&broad.get().intersects(obstacle)&&
                sweptHeadIntersects(translation,obstacle))return false;
        }
        return true;
    }

    /** Return the nearest currently solved region along a finite world-space segment. */
    Optional<RayHit> rayPick(Vec3 worldStart,Vec3 worldEnd){
        if(worldStart==null||worldEnd==null)return Optional.empty();
        double nearest=Double.POSITIVE_INFINITY;
        AnatomyRegion selected=null;
        for(AnatomyRegion region:AnatomyRegion.all()){
            PartPose part=regions.get(region);
            if(part==null)continue;
            OptionalDouble fraction=part.intersectionFraction(worldStart,worldEnd);
            if(fraction.isPresent()&&fraction.getAsDouble()<nearest){
                nearest=fraction.getAsDouble();
                selected=region;
            }
        }
        if(selected==null)return Optional.empty();
        Vec3 point=worldStart.add(worldEnd.subtract(worldStart).scale(nearest));
        return Optional.of(new RayHit(selected,nearest,point));
    }

    int regionCount(){return regions.size();}
}
