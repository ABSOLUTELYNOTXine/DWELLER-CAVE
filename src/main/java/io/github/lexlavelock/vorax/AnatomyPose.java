package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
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

        boolean intersectsSegment(Vec3 worldStart,Vec3 worldEnd){
            return AnatomyGeometry.intersectsSegment(
                geometry,worldCenter,worldOrientation,worldStart,worldEnd);
        }
    }

    private final BodyFrame frame;
    private final Map<AnatomyRegion,PartPose> regions;

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions){
        this.frame=frame;
        this.regions=Map.copyOf(regions);
    }

    static AnatomyPose fromBodyPose(BodyPose pose){
        BodyFrame frame=pose.frame();
        Quaternionf supportRotation=frame.rotation();
        EnumMap<AnatomyRegion,PartPose> regions=new EnumMap<>(AnatomyRegion.class);
        add(regions,frame,supportRotation,AnatomyRegion.TORSO,
            pose.torso(),pose.torso().localCenter());
        add(regions,frame,supportRotation,AnatomyRegion.NECK,
            pose.neck(),pose.neckAnchorLocal());
        add(regions,frame,supportRotation,AnatomyRegion.SKULL,
            pose.head(),pose.headAnchorLocal());
        return new AnatomyPose(frame,regions);
    }

    private static void add(EnumMap<AnatomyRegion,PartPose> regions,BodyFrame frame,
                            Quaternionf supportRotation,AnatomyRegion region,
                            BodyPose.Segment segment,Vec3 resolvedLocalCenter){
        Quaternionf local=segment.localOrientation();
        Quaternionf world=BodyPose.combineOrientation(supportRotation,local);
        regions.put(region,new PartPose(region,segment.localCenter(),resolvedLocalCenter,
            frame.toWorld(resolvedLocalCenter),local,world,region.geometry()));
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

    int regionCount(){return regions.size();}
}
