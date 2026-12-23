package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side interpolation buffer for server-authored appendage poses.
 *
 * Entity-data packets can arrive after the client has already rendered the
 * corresponding tick. Compare the authoritative snapshot itself as well as
 * the tick number so those same-tick updates are not held back for a full tick.
 */
final class BodyPoseSnapshots {
    private EnumMap<AnatomyRegion,BodyPose.MeshPose> previous=
        new EnumMap<>(AnatomyRegion.class);
    private EnumMap<AnatomyRegion,BodyPose.MeshPose> current=
        new EnumMap<>(AnatomyRegion.class);
    private int tick=Integer.MIN_VALUE;
    private boolean initialized;

    void update(Map<AnatomyRegion,BodyPose.MeshPose> incoming,int currentTick){
        if(incoming==null)throw new IllegalArgumentException("Missing appendage snapshot");
        EnumMap<AnatomyRegion,BodyPose.MeshPose> snapshot=
            new EnumMap<>(AnatomyRegion.class);
        snapshot.putAll(incoming);
        if(!initialized){
            previous=new EnumMap<>(snapshot);
            current=snapshot;
            tick=currentTick;
            initialized=true;
            return;
        }
        if(tick!=currentTick||!current.equals(snapshot)){
            previous=new EnumMap<>(current);
            current=snapshot;
            tick=currentTick;
        }
    }

    Map<AnatomyRegion,BodyPose.MeshPose> interpolate(double partialTick){
        if(!initialized||current.isEmpty())return Map.of();
        double amount=Double.isFinite(partialTick)?Math.max(0,Math.min(1,partialTick)):0;
        EnumMap<AnatomyRegion,BodyPose.MeshPose> result=
            new EnumMap<>(AnatomyRegion.class);
        for(Map.Entry<AnatomyRegion,BodyPose.MeshPose> entry:current.entrySet()){
            AnatomyRegion region=entry.getKey();
            BodyPose.MeshPose next=entry.getValue();
            BodyPose.MeshPose prior=previous.getOrDefault(region,next);
            result.put(region,interpolate(prior,next,amount));
        }
        return Map.copyOf(result);
    }

    private static BodyPose.MeshPose interpolate(
            BodyPose.MeshPose previous,BodyPose.MeshPose current,double amount){
        boolean previousPoint=point(previous);
        boolean currentPoint=point(current);
        if(previousPoint!=currentPoint)return current;
        if(currentPoint){
            org.joml.Quaternionf orientation=BodyPose.interpolateOrientation(
                previous.localOrientation(),current.localOrientation(),amount);
            Vec3 center=previous.resolvedLocalCenter().lerp(
                current.resolvedLocalCenter(),amount);
            return BodyPose.MeshPose.point(center,orientation);
        }
        Vec3 proximal=previous.proximalLocal().lerp(current.proximalLocal(),amount);
        Vec3 distal=previous.distalLocal().lerp(current.distalLocal(),amount);
        return BodyPose.MeshPose.link(proximal,distal);
    }

    private static boolean point(BodyPose.MeshPose pose){
        return pose.proximalLocal().distanceToSqr(pose.distalLocal())<1.0e-12;
    }
}
