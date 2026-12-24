package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Immutable snapshot of the solved anatomical pose used by the procedural renderer.
 * Physical collision is represented separately by one composite oriented head box.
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

    private final BodyFrame frame;
    private final Map<AnatomyRegion,PartPose> regions;
    private final HeadCollider headCollider;

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions){
        this.frame=frame;
        this.regions=Map.copyOf(regions);
        this.headCollider=HeadCollider.fromRegions(this.regions);
    }

    record HeadCollider(AnatomyGeometry.Shape geometry,Vec3 worldCenter,
                         Quaternionf worldOrientation){
        HeadCollider{
            if(geometry==null||worldCenter==null||worldOrientation==null||
                !Double.isFinite(worldCenter.x)||!Double.isFinite(worldCenter.y)||
                !Double.isFinite(worldCenter.z)||geometry.depth()<=0)
                throw new IllegalArgumentException("Invalid single head collider");
            worldOrientation=copyNormalized(worldOrientation);
        }

        @Override public Quaternionf worldOrientation(){
            return new Quaternionf(worldOrientation);
        }

        AABB worldBounds(){
            return AnatomyGeometry.worldBounds(geometry,worldCenter,worldOrientation);
        }

        OptionalDouble intersectionFraction(Vec3 start,Vec3 end){
            return AnatomyGeometry.intersectionFraction(geometry,worldCenter,worldOrientation,start,end);
        }

        HeadCollider translated(Vec3 translation){
            return new HeadCollider(geometry,worldCenter.add(translation),worldOrientation);
        }

        boolean sweptIntersects(HeadCollider end,AABB obstacle){
            return end!=null&&obstacle!=null&&AnatomyGeometry.sweptIntersectsAabb(
                geometry,worldCenter,end.worldCenter,worldOrientation,end.worldOrientation,obstacle);
        }

        static HeadCollider fromRegions(Map<AnatomyRegion,PartPose> regions){
            PartPose skull=regions.get(AnatomyRegion.SKULL);
            if(skull==null)throw new IllegalStateException("The solved skull is missing");
            Quaternionf skullRotation=skull.worldOrientation();
            Quaternionf inverse=new Quaternionf(skullRotation).conjugate().normalize();
            double minX=Double.POSITIVE_INFINITY,minY=minX,minZ=minX;
            double maxX=Double.NEGATIVE_INFINITY,maxY=maxX,maxZ=maxX;
            for(AnatomyRegion region:java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,
                    AnatomyRegion.BRIDGE,AnatomyRegion.JAW)){
                PartPose part=regions.get(region);
                if(part==null)continue;
                AnatomyGeometry.Shape shape=part.geometry();
                double halfX=shape.width()*.5,halfY=shape.height()*.5,halfZ=shape.depth()*.5;
                Quaternionf rotation=part.worldOrientation();
                for(int xSign:new int[]{-1,1})for(int ySign:new int[]{-1,1})for(int zSign:new int[]{-1,1}){
                    Vector3f offset=rotation.transform(new Vector3f(
                        (float)(xSign*halfX),(float)(ySign*halfY),(float)(zSign*halfZ)));
                    Vec3 world=part.worldCenter().add(offset.x,offset.y,offset.z);
                    Vector3f local=inverse.transform(new Vector3f(
                        (float)(world.x-skull.worldCenter().x),
                        (float)(world.y-skull.worldCenter().y),
                        (float)(world.z-skull.worldCenter().z)));
                    minX=Math.min(minX,local.x);minY=Math.min(minY,local.y);minZ=Math.min(minZ,local.z);
                    maxX=Math.max(maxX,local.x);maxY=Math.max(maxY,local.y);maxZ=Math.max(maxZ,local.z);
                }
            }
            int width=Math.max(1,(int)Math.ceil((maxX-minX)*12.0-1.0e-6));
            int height=Math.max(1,(int)Math.ceil((maxY-minY)*12.0-1.0e-6));
            int depth=Math.max(1,(int)Math.ceil((maxZ-minZ)*12.0-1.0e-6));
            Vec3 localCenter=new Vec3((minX+maxX)*.5,(minY+maxY)*.5,(minZ+maxZ)*.5);
            Vector3f worldOffset=skullRotation.transform(new Vector3f(
                (float)localCenter.x,(float)localCenter.y,(float)localCenter.z));
            Vec3 center=skull.worldCenter().add(worldOffset.x,worldOffset.y,worldOffset.z);
            return new HeadCollider(new AnatomyGeometry.Shape(width,height,depth),center,skullRotation);
        }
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
    HeadCollider headCollider(){return headCollider;}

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

    Optional<AABB> sweptHeadBounds(Vec3 translation){
        if(translation==null||!Double.isFinite(translation.x)||
            !Double.isFinite(translation.y)||!Double.isFinite(translation.z))
            throw new IllegalArgumentException("Non-finite head sweep translation");
        return Optional.of(headCollider.worldBounds().minmax(headCollider.translated(translation).worldBounds()));
    }

    Optional<AABB> sweptHeadBounds(AnatomyPose endPose){
        if(endPose==null)throw new IllegalArgumentException("Missing end anatomy pose");
        double radius=Math.sqrt(
            Math.pow(headCollider.geometry().width()*.5,2)+
            Math.pow(headCollider.geometry().height()*.5,2)+
            Math.pow(headCollider.geometry().depth()*.5,2));
        Vec3 start=headCollider.worldCenter(),end=endPose.headCollider.worldCenter();
        return Optional.of(new AABB(
            Math.min(start.x,end.x)-radius,Math.min(start.y,end.y)-radius,Math.min(start.z,end.z)-radius,
            Math.max(start.x,end.x)+radius,Math.max(start.y,end.y)+radius,Math.max(start.z,end.z)+radius));
    }

    boolean sweptHeadIntersects(AnatomyPose endPose,AABB obstacle){
        return headCollider.sweptIntersects(endPose==null?null:endPose.headCollider,obstacle);
    }

    boolean headPathClear(AnatomyPose endPose,Iterable<AABB> obstacles){
        Optional<AABB> broad=sweptHeadBounds(endPose);
        if(broad.isEmpty())return true;
        for(AABB obstacle:obstacles){
            if(obstacle!=null&&broad.get().intersects(obstacle)&&sweptHeadIntersects(endPose,obstacle))return false;
        }
        return true;
    }

    boolean sweptHeadIntersects(Vec3 translation,AABB obstacle){
        return obstacle!=null&&AnatomyGeometry.sweptIntersectsAabb(
            headCollider.geometry(),headCollider.worldCenter(),
            headCollider.worldCenter().add(translation),headCollider.worldOrientation(),obstacle);
    }

    boolean headPathClear(Vec3 translation,Iterable<AABB> obstacles){
        Optional<AABB> broad=sweptHeadBounds(translation);
        if(broad.isEmpty())return true;
        for(AABB obstacle:obstacles){
            if(obstacle!=null&&broad.get().intersects(obstacle)&&sweptHeadIntersects(translation,obstacle))return false;
        }
        return true;
    }

    /** Intersect the single composite head collider with a world-space segment. */
    Optional<RayHit> rayPickHead(Vec3 worldStart,Vec3 worldEnd){
        if(worldStart==null||worldEnd==null)return Optional.empty();
        OptionalDouble fraction=headCollider.intersectionFraction(worldStart,worldEnd);
        if(fraction.isEmpty())return Optional.empty();
        double distance=fraction.getAsDouble();
        return Optional.of(new RayHit(AnatomyRegion.SKULL,distance,
            worldStart.add(worldEnd.subtract(worldStart).scale(distance))));
    }

    /** Return the nearest rendered anatomy region; never used for physics. */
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
