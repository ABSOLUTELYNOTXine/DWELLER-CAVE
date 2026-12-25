package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Immutable snapshot of the solved anatomical pose used by rendering and physical collision.
 * Every tracked anatomical region owns an independent oriented box.
 */
final class AnatomyPose {
    interface PartTransform{
        String id();
        Vec3 resolvedLocalCenter();
        Quaternionf localOrientation();
        Vec3 worldCenter();
        Quaternionf worldOrientation();
        AnatomyGeometry.Shape geometry();

        default String parentId(){
            AnatomyRegion region=AnatomyRegion.fromKey(id());
            if(region==null||region.parent()==null)return AnatomyPartRegistry.ROOT;
            return region.parent().key();
        }

        default boolean hittable(){
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.find(id());
            return definition!=null&&definition.hittable();
        }

        default boolean worldCollidable(){
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.find(id());
            return definition!=null&&definition.worldCollidable();
        }

        default AABB worldBounds(){
            return AnatomyGeometry.worldBounds(geometry(),worldCenter(),worldOrientation());
        }

        default OptionalDouble intersectionFraction(Vec3 start,Vec3 end){
            return AnatomyGeometry.intersectionFraction(
                geometry(),worldCenter(),worldOrientation(),start,end);
        }

        default AABB sweptBounds(PartTransform end){
            if(end==null)throw new IllegalArgumentException("Missing end pose for "+id());
            double radius=Math.sqrt(
                Math.pow(geometry().width()*.5,2)+
                Math.pow(geometry().height()*.5,2)+
                Math.pow(geometry().depth()*.5,2));
            Vec3 first=worldCenter(),second=end.worldCenter();
            return new AABB(
                Math.min(first.x,second.x)-radius,Math.min(first.y,second.y)-radius,
                Math.min(first.z,second.z)-radius,
                Math.max(first.x,second.x)+radius,Math.max(first.y,second.y)+radius,
                Math.max(first.z,second.z)+radius);
        }

        default boolean sweptIntersects(PartTransform end,AABB obstacle){
            return end!=null&&obstacle!=null&&AnatomyGeometry.sweptIntersectsAabb(
                geometry(),worldCenter(),end.worldCenter(),
                worldOrientation(),end.worldOrientation(),obstacle);
        }
    }

    record PartPose(
        AnatomyRegion region,
        Vec3 anchorLocalCenter,
        Vec3 resolvedLocalCenter,
        Vec3 worldCenter,
        Quaternionf localOrientation,
        Quaternionf worldOrientation,
        AnatomyGeometry.Shape geometry
    ) implements PartTransform {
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

        @Override public String id(){return region.key();}

        @Override public AABB worldBounds(){
            return AnatomyGeometry.worldBounds(geometry,worldCenter,worldOrientation);
        }

        boolean contains(Vec3 worldPoint){
            return AnatomyGeometry.contains(geometry,worldCenter,worldOrientation,worldPoint);
        }

        @Override public OptionalDouble intersectionFraction(Vec3 worldStart,Vec3 worldEnd){
            return AnatomyGeometry.intersectionFraction(
                geometry,worldCenter,worldOrientation,worldStart,worldEnd);
        }

        boolean intersectsSegment(Vec3 worldStart,Vec3 worldEnd){
            return intersectionFraction(worldStart,worldEnd).isPresent();
        }

        AABB sweptBounds(PartPose end){
            if(end==null)throw new IllegalArgumentException("Missing end pose for "+region.key());
            double radius=Math.sqrt(
                Math.pow(geometry.width()*.5,2)+
                Math.pow(geometry.height()*.5,2)+
                Math.pow(geometry.depth()*.5,2));
            Vec3 first=worldCenter,second=end.worldCenter();
            return new AABB(
                Math.min(first.x,second.x)-radius,Math.min(first.y,second.y)-radius,
                Math.min(first.z,second.z)-radius,
                Math.max(first.x,second.x)+radius,Math.max(first.y,second.y)+radius,
                Math.max(first.z,second.z)+radius);
        }

        boolean sweptIntersects(PartPose end,AABB obstacle){
            return end!=null&&obstacle!=null&&AnatomyGeometry.sweptIntersectsAabb(
                geometry,worldCenter,end.worldCenter,worldOrientation,end.worldOrientation,obstacle);
        }

        PartPose translated(Vec3 displacement){
            return new PartPose(region,anchorLocalCenter,resolvedLocalCenter,
                worldCenter.add(displacement),localOrientation,worldOrientation,geometry);
        }
    }

    record DynamicPartPose(
        String id,
        String parentId,
        AnatomyGeometry.Shape geometry,
        Vec3 resolvedLocalCenter,
        Vec3 worldCenter,
        Quaternionf localOrientation,
        Quaternionf worldOrientation,
        boolean hittable,
        boolean worldCollidable,
        int textureU,
        int textureV
    ) implements PartTransform{
        DynamicPartPose{
            if(id==null||parentId==null||geometry==null||resolvedLocalCenter==null||worldCenter==null)
                throw new IllegalArgumentException("Incomplete procedural anatomy pose");
            localOrientation=copyNormalized(localOrientation);
            worldOrientation=copyNormalized(worldOrientation);
        }
        @Override public Quaternionf localOrientation(){return new Quaternionf(localOrientation);}
        @Override public Quaternionf worldOrientation(){return new Quaternionf(worldOrientation);}
        @Override public AABB worldBounds(){return AnatomyGeometry.worldBounds(geometry,worldCenter,worldOrientation);}
        @Override public OptionalDouble intersectionFraction(Vec3 start,Vec3 end){
            return AnatomyGeometry.intersectionFraction(geometry,worldCenter,worldOrientation,start,end);
        }
        AABB sweptBounds(DynamicPartPose end){
            if(end==null)throw new IllegalArgumentException("Missing end pose for "+id);
            double radius=Math.sqrt(
                Math.pow(geometry.width()*.5,2)+Math.pow(geometry.height()*.5,2)+
                Math.pow(geometry.depth()*.5,2));
            Vec3 first=worldCenter,second=end.worldCenter;
            return new AABB(Math.min(first.x,second.x)-radius,
                Math.min(first.y,second.y)-radius,Math.min(first.z,second.z)-radius,
                Math.max(first.x,second.x)+radius,
                Math.max(first.y,second.y)+radius,Math.max(first.z,second.z)+radius);
        }
        boolean sweptIntersects(DynamicPartPose end,AABB obstacle){
            return end!=null&&obstacle!=null&&AnatomyGeometry.sweptIntersectsAabb(
                geometry,worldCenter,end.worldCenter,worldOrientation,end.worldOrientation,obstacle);
        }
        DynamicPartPose translated(Vec3 displacement){
            return new DynamicPartPose(id,parentId,geometry,resolvedLocalCenter,
                worldCenter.add(displacement),localOrientation,worldOrientation,
                hittable,worldCollidable,textureU,textureV);
        }
    }

    record RayHit(AnatomyRegion region,String partId,double fraction,Vec3 point){
        RayHit(AnatomyRegion region,double fraction,Vec3 point){
            this(region,region==null?null:region.key(),fraction,point);
        }
        RayHit{
            if(partId==null||partId.isBlank()||point==null||
                !Double.isFinite(fraction)||fraction<0||fraction>1)
                throw new IllegalArgumentException("Invalid anatomy ray hit");
        }
    }

    private final BodyFrame frame;
    private final Map<AnatomyRegion,PartPose> regions;
    private final Map<String,DynamicPartPose> modelParts;
    private final Map<String,DynamicPartPose> proceduralParts;
    private final List<PartTransform> parts;
    private final Map<String,PartTransform> partIndex;

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions){
        this(frame,regions,Map.of(),Map.of());
    }

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions,
                        Map<String,DynamicPartPose> proceduralParts){
        this(frame,regions,Map.of(),proceduralParts);
    }

    private AnatomyPose(BodyFrame frame,EnumMap<AnatomyRegion,PartPose> regions,
                        Map<String,DynamicPartPose> modelParts,
                        Map<String,DynamicPartPose> proceduralParts){
        this.frame=frame;
        this.regions=Map.copyOf(regions);
        this.modelParts=Map.copyOf(modelParts);
        this.proceduralParts=Map.copyOf(proceduralParts);
        ArrayList<PartTransform> resolved=new ArrayList<>(
            this.regions.size()+this.modelParts.size()+this.proceduralParts.size());
        resolved.addAll(this.regions.values());
        resolved.addAll(this.modelParts.values());
        resolved.addAll(this.proceduralParts.values());
        LinkedHashMap<String,PartTransform> indexed=new LinkedHashMap<>();
        for(PartTransform part:resolved){
            if(indexed.putIfAbsent(part.id(),part)!=null)
                throw new IllegalStateException("Duplicate anatomical model-part ID: "+part.id());
        }
        for(PartTransform part:resolved){
            String parent=part.parentId();
            if(parent==null||parent.isBlank()||
                    !AnatomyPartRegistry.ROOT.equals(parent)&&!indexed.containsKey(parent))
                throw new IllegalStateException(
                    "Anatomical model part has an unresolved parent: "+part.id()+" -> "+parent);
        }
        this.parts=List.copyOf(resolved);
        this.partIndex=Map.copyOf(indexed);
    }

    AnatomyPose withProceduralParts(AnatomyPartRegistry registry){
        if(registry==null||registry.size()==0)return this;
        Map<String,DynamicPartPose> resolved=new LinkedHashMap<>();
        Quaternionf supportRotation=frame.rotation();
        for(AnatomyPartRegistry.Definition definition:registry.ordered()){
            Vec3 parentCenter;
            Quaternionf parentOrientation;
            if(AnatomyPartRegistry.ROOT.equals(definition.parentId())){
                parentCenter=Vec3.ZERO;
                parentOrientation=new Quaternionf();
            }else{
                AnatomyRegion staticParent=AnatomyRegion.fromKey(definition.parentId());
                if(staticParent!=null){
                    PartPose parent=regions.get(staticParent);
                    if(parent==null)throw new IllegalStateException(
                        "Procedural anatomy parent has no solved pose: "+definition.parentId());
                    parentCenter=parent.resolvedLocalCenter();
                    parentOrientation=parent.localOrientation();
                }else{
                    DynamicPartPose builtInParent=modelParts.get(definition.parentId());
                    DynamicPartPose runtimeParent=resolved.get(definition.parentId());
                    DynamicPartPose parent=builtInParent!=null?builtInParent:runtimeParent;
                    if(parent==null)throw new IllegalStateException(
                        "Procedural anatomy parent was not resolved: "+definition.parentId());
                    parentCenter=parent.resolvedLocalCenter();
                    parentOrientation=parent.localOrientation();
                }
            }
            Vec3 localCenter=parentCenter.add(rotate(parentOrientation,definition.localOffset()));
            Quaternionf localOrientation=new Quaternionf(parentOrientation)
                .mul(definition.localOrientation()).normalize();
            Quaternionf worldOrientation=BodyPose.combineOrientation(supportRotation,localOrientation);
            resolved.put(definition.id(),new DynamicPartPose(
                definition.id(),definition.parentId(),definition.geometry(),localCenter,
                frame.toWorld(localCenter),localOrientation,worldOrientation,
                definition.hittable(),definition.worldCollidable(),
                definition.textureU(),definition.textureV()));
        }
        return new AnatomyPose(frame,new EnumMap<>(regions),modelParts,resolved);
    }

    static AnatomyPose fromBodyPose(BodyPose pose){
        BodyFrame frame=pose.frame();
        Quaternionf supportRotation=frame.rotation();

        // BodyPose's torso anchor is the pelvis joint, not the centre of the
        // rendered BODY mesh. Skin.pose places WAIST from hip -> spine and
        // BODY from spine -> neck, then builds the neck from that pivot to
        // the corrected skull centre. Keep those same segment endpoints.
        BodyPose.ArticulatedAnchors anchors=pose.articulatedAnchors();
        Vec3 hip=anchors.torso();
        Vec3 neckPivot=anchors.neck();
        Vec3 headPivot=anchors.head();
        Vec3 spine=anchors.spine();

        Quaternionf torsoLocal=pose.torso().localOrientation();
        Quaternionf neckLocal=pose.neck().localOrientation();
        Quaternionf headLocal=pose.head().localOrientation();
        Quaternionf neckJointLocal=new Quaternionf(torsoLocal).mul(neckLocal).normalize();
        Quaternionf skullLocal=BodyPose.composeHeadOrientation(
            torsoLocal,neckLocal,headLocal);

        EnumMap<AnatomyRegion,PartPose> regions=new EnumMap<>(AnatomyRegion.class);
        addLink(regions,frame,supportRotation,AnatomyRegion.WAIST,hip,hip,spine,torsoLocal);
        addLink(regions,frame,supportRotation,AnatomyRegion.TORSO,spine,spine,neckPivot,torsoLocal);
        addLink(regions,frame,supportRotation,AnatomyRegion.NECK,neckPivot,neckPivot,headPivot,neckJointLocal);
        Vec3 skullCenter=headPivot;
        addPoint(regions,frame,supportRotation,AnatomyRegion.SKULL,
            skullCenter,headPivot,skullLocal);

        // Fixed facial meshes use the renderer's authored offsets relative to
        // the skull transform. The lower jaw is a separate damage mesh, but is
        // not a hard world blocker because its open hinge volume overlaps the
        // soft torso envelope during normal articulation.
        AnatomyMeshCatalog.Component muzzleMesh=AnatomyMeshCatalog.muzzle();
        addPoint(regions,frame,supportRotation,AnatomyRegion.MUZZLE,headPivot,
            headPivot.add(rotate(skullLocal,muzzleMesh.offsetFromSkull())),
            new Quaternionf(skullLocal).mul(muzzleMesh.orientationFromSkull()).normalize());

        AnatomyMeshCatalog.Component bridgeMesh=AnatomyMeshCatalog.bridge();
        addPoint(regions,frame,supportRotation,AnatomyRegion.BRIDGE,headPivot,
            headPivot.add(rotate(skullLocal,bridgeMesh.offsetFromSkull())),
            new Quaternionf(skullLocal).mul(bridgeMesh.orientationFromSkull()).normalize());

        AnatomyMeshCatalog.Component jawMesh=AnatomyMeshCatalog.jaw(pose.jawHinge());
        addPoint(regions,frame,supportRotation,AnatomyRegion.JAW,headPivot,
            headPivot.add(rotate(skullLocal,jawMesh.offsetFromSkull())),
            new Quaternionf(skullLocal).mul(jawMesh.orientationFromSkull()).normalize());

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
        AnatomyPose base=new AnatomyPose(frame,regions);
        Map<String,DynamicPartPose> modelParts=new LinkedHashMap<>();
        for(AnatomyMeshCatalog.Component component:AnatomyMeshCatalog.face(
                pose.jawHinge(),pose.fringeAngle())){
            Vec3 localCenter=headPivot.add(rotate(skullLocal,component.offsetFromSkull()));
            Quaternionf localOrientation=new Quaternionf(skullLocal)
                .mul(component.orientationFromSkull()).normalize();
            Quaternionf worldOrientation=BodyPose.combineOrientation(
                supportRotation,localOrientation);
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.mesh(component.id());
            if(!definition.parentId().equals(component.parentId())||
                definition.geometry()!=component.geometry())
                throw new IllegalStateException("Model-part pose differs from its canonical definition: "+component.id());
            DynamicPartPose part=new DynamicPartPose(
                component.id(),component.parentId(),definition.geometry(),localCenter,
                frame.toWorld(localCenter),localOrientation,worldOrientation,
                definition.hittable(),definition.worldCollidable(),0,0);
            if(modelParts.putIfAbsent(component.id(),part)!=null)
                throw new IllegalStateException("Duplicate built-in anatomy mesh id: "+component.id());
        }
        for(AnatomyMeshCatalog.AppendageComponent component:
                AnatomyMeshCatalog.appendageNails()){
            AnatomyRegion parentRegion=AnatomyRegion.fromKey(component.parentId());
            PartPose parent=parentRegion==null?null:regions.get(parentRegion);
            if(parent==null)continue;
            Vec3 localCenter=parent.resolvedLocalCenter().add(
                rotate(parent.localOrientation(),component.offsetFromPad()));
            Quaternionf localOrientation=new Quaternionf(parent.localOrientation())
                .mul(component.orientationFromPad()).normalize();
            Quaternionf worldOrientation=BodyPose.combineOrientation(
                supportRotation,localOrientation);
            DynamicPartPose part=new DynamicPartPose(
                component.id(),component.parentId(),component.geometry(),localCenter,
                frame.toWorld(localCenter),localOrientation,worldOrientation,
                true,false,0,0);
            if(modelParts.putIfAbsent(component.id(),part)!=null)
                throw new IllegalStateException("Duplicate appendage mesh id: "+component.id());
        }
        return new AnatomyPose(frame,regions,modelParts,Map.of());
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

    List<PartTransform> parts(){return parts;}

    List<PartPose> collisionParts(){
        List<PartPose> result=new ArrayList<>(regions.size());
        for(AnatomyRegion region:AnatomyRegion.all()){
            PartPose part=regions.get(region);
            if(part!=null&&part.geometry().depth()>0)result.add(part);
        }
        return List.copyOf(result);
    }

    List<DynamicPartPose> modelParts(){
        return List.copyOf(modelParts.values());
    }

    int modelPartCount(){return modelParts.size();}
    java.util.Set<String> modelPartIds(){return modelParts.keySet();}
    Optional<DynamicPartPose> modelPart(String id){
        return Optional.ofNullable(modelParts.get(id));
    }

    List<DynamicPartPose> proceduralParts(){
        return List.copyOf(proceduralParts.values());
    }

    AABB worldBounds(){
        AABB result=null;
        for(PartTransform part:parts()){
            AABB bounds=part.worldBounds();
            result=result==null?bounds:result.minmax(bounds);
        }
        if(result==null)throw new IllegalStateException("The solved anatomy has no physical regions");
        return result;
    }

    int collisionPartCount(){return collisionParts().size()+modelParts.size()+proceduralParts.size();}
    int proceduralPartCount(){return proceduralParts.size();}
    java.util.Set<String> proceduralPartIds(){return proceduralParts.keySet();}
    Optional<DynamicPartPose> proceduralPart(String id){
        return Optional.ofNullable(proceduralParts.get(id));
    }

    Optional<PartTransform> part(String id){
        return id==null?Optional.empty():Optional.ofNullable(partIndex.get(id));
    }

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
        Map<String,DynamicPartPose> movedModel=new LinkedHashMap<>();
        for(DynamicPartPose part:modelParts.values())
            movedModel.put(part.id(),part.translated(displacement));
        Map<String,DynamicPartPose> moved=new LinkedHashMap<>();
        for(DynamicPartPose part:proceduralParts.values())
            moved.put(part.id(),part.translated(displacement));
        return new AnatomyPose(frame.translated(displacement),translated,movedModel,moved);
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
        Map<String,DynamicPartPose> moved=new LinkedHashMap<>();
        for(DynamicPartPose part:proceduralParts.values()){
            Vec3 offset=part.worldCenter().subtract(frame.origin());
            Vec3 center=nextFrame.origin().add(rotate(delta,offset));
            Quaternionf orientation=new Quaternionf(delta).mul(part.worldOrientation()).normalize();
            moved.put(part.id(),new DynamicPartPose(part.id(),part.parentId(),part.geometry(),
                part.resolvedLocalCenter(),center,part.localOrientation(),orientation,
                part.hittable(),part.worldCollidable(),part.textureU(),part.textureV()));
        }
        Map<String,DynamicPartPose> rebasedModel=new LinkedHashMap<>();
        for(DynamicPartPose part:modelParts.values()){
            Vec3 offset=part.worldCenter().subtract(frame.origin());
            Vec3 center=nextFrame.origin().add(rotate(delta,offset));
            Quaternionf orientation=new Quaternionf(delta).mul(part.worldOrientation()).normalize();
            rebasedModel.put(part.id(),new DynamicPartPose(part.id(),part.parentId(),part.geometry(),
                part.resolvedLocalCenter(),center,part.localOrientation(),orientation,
                part.hittable(),part.worldCollidable(),part.textureU(),part.textureV()));
        }
        return new AnatomyPose(nextFrame,rebased,rebasedModel,moved);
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

    Optional<AABB> sweptBounds(Vec3 translation){
        if(translation==null||!Double.isFinite(translation.x)||
            !Double.isFinite(translation.y)||!Double.isFinite(translation.z))
            throw new IllegalArgumentException("Non-finite anatomy sweep translation");
        return sweptBounds(translated(translation));
    }

    Optional<AABB> sweptBounds(AnatomyPose endPose){
        if(endPose==null)throw new IllegalArgumentException("Missing end anatomy pose");
        AABB result=null;
        for(PartTransform start:parts()){
            PartTransform end=endPose.part(start.id()).orElse(null);
            AABB swept=end==null?start.worldBounds():start.sweptBounds(end);
            result=result==null?swept:result.minmax(swept);
        }
        for(PartTransform end:endPose.parts()){
            if(part(end.id()).isPresent())continue;
            AABB bounds=end.worldBounds();
            result=result==null?bounds:result.minmax(bounds);
        }
        return Optional.ofNullable(result);
    }

    boolean sweptIntersects(AnatomyPose endPose,AABB obstacle){
        if(endPose==null||obstacle==null)return false;
        for(PartTransform start:parts){
            PartTransform end=endPose.part(start.id()).orElse(null);
            if(end!=null&&start.sweptIntersects(end,obstacle))return true;
        }
        for(PartTransform end:endPose.parts){
            if(partIndex.containsKey(end.id()))continue;
            if(end.sweptIntersects(end,obstacle))return true;
        }
        return false;
    }

    boolean anatomyPathClear(AnatomyPose endPose,Iterable<AABB> obstacles){
        Optional<AABB> broad=sweptBounds(endPose);
        if(broad.isEmpty())return true;
        for(AABB obstacle:obstacles)
            if(obstacle!=null&&broad.get().intersects(obstacle)&&sweptIntersects(endPose,obstacle))return false;
        return true;
    }

    boolean sweptIntersects(Vec3 translation,AABB obstacle){
        return obstacle!=null&&sweptIntersects(translated(translation),obstacle);
    }

    boolean anatomyPathClear(Vec3 translation,Iterable<AABB> obstacles){
        return anatomyPathClear(translated(translation),obstacles);
    }

    Optional<AABB> sweptHeadBounds(Vec3 translation){
        if(translation==null||!Double.isFinite(translation.x)||
            !Double.isFinite(translation.y)||!Double.isFinite(translation.z))
            throw new IllegalArgumentException("Non-finite head sweep translation");
        return sweptHeadBounds(translated(translation));
    }

    Optional<AABB> sweptHeadBounds(AnatomyPose endPose){
        if(endPose==null)throw new IllegalArgumentException("Missing end anatomy pose");
        AABB result=null;
        for(PartTransform start:parts()){
            if(!start.worldCollidable())continue;
            PartTransform end=endPose.part(start.id()).orElse(null);
            AABB swept=end==null?start.worldBounds():start.sweptBounds(end);
            result=result==null?swept:result.minmax(swept);
        }
        for(PartTransform end:endPose.parts()){
            if(!end.worldCollidable()||part(end.id()).isPresent())continue;
            AABB bounds=end.worldBounds();
            result=result==null?bounds:result.minmax(bounds);
        }
        return Optional.ofNullable(result);
    }

    boolean sweptHeadIntersects(AnatomyPose endPose,AABB obstacle){
        if(endPose==null||obstacle==null)return false;
        for(PartTransform start:parts()){
            if(!start.worldCollidable())continue;
            PartTransform end=endPose.part(start.id()).orElse(null);
            if(end!=null&&end.worldCollidable()&&start.sweptIntersects(end,obstacle))return true;
        }
        for(PartTransform end:endPose.parts()){
            if(!end.worldCollidable()||part(end.id()).isPresent())continue;
            if(end.sweptIntersects(end,obstacle))return true;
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

    boolean headPathClear(Vec3 translation,Iterable<AABB> obstacles){
        return headPathClear(translated(translation),obstacles);
    }

    boolean sweptHeadIntersects(Vec3 translation,AABB obstacle){
        return obstacle!=null&&sweptHeadIntersects(translated(translation),obstacle);
    }

    private static final double RAY_TIE_EPSILON=1.0e-6;

    private boolean isPartDescendant(String childId,String ancestorId){
        if(childId==null||ancestorId==null||childId.equals(ancestorId))return false;
        PartTransform child=part(childId).orElse(null);
        if(child==null)return false;
        String parentId=child.parentId();
        int remaining=parts().size()+1;
        while(parentId!=null&&remaining-->0){
            if(parentId.equals(ancestorId))return true;
            PartTransform parent=part(parentId).orElse(null);
            if(parent==null)return false;
            parentId=parent.parentId();
        }
        return false;
    }

    private boolean isHeadAssemblyPart(String id){
        return id!=null&&(id.equals(AnatomyRegion.SKULL.key())||
            isPartDescendant(id,AnatomyRegion.SKULL.key()));
    }

    private boolean overlayCandidateWins(String candidateId,String currentId){
        return isHeadAssemblyPart(candidateId)&&isHeadAssemblyPart(currentId)&&
            AnatomyMeshCatalog.isOverlay(candidateId)&&
            !AnatomyMeshCatalog.isOverlay(currentId);
    }

    private boolean preferRayCandidate(String candidateId,String currentId){
        if(isPartDescendant(candidateId,currentId))return true;
        if(isPartDescendant(currentId,candidateId))return false;
        PartTransform candidate=part(candidateId).orElse(null);
        PartTransform current=part(currentId).orElse(null);
        if(candidate==null)return false;
        if(current==null)return true;
        AnatomyGeometry.Shape first=candidate.geometry(),second=current.geometry();
        double firstMeasure=first.depth()<=1.0e-7?
            first.width()*first.height():first.width()*first.height()*first.depth();
        double secondMeasure=second.depth()<=1.0e-7?
            second.width()*second.height():second.width()*second.height()*second.depth();
        if(Math.abs(firstMeasure-secondMeasure)>1.0e-12)
            return firstMeasure<secondMeasure;
        return candidateId.compareTo(currentId)<0;
    }

    /** Return the nearest independently tracked anatomical hitbox. */
    Optional<RayHit> rayPick(Vec3 worldStart,Vec3 worldEnd){
        if(worldStart==null||worldEnd==null)return Optional.empty();
        double nearest=Double.POSITIVE_INFINITY;
        String selectedId=null;
        for(PartTransform candidatePart:parts()){
            if(!candidatePart.hittable())continue;
            OptionalDouble fraction=candidatePart.intersectionFraction(worldStart,worldEnd);
            if(fraction.isEmpty())continue;
            double candidate=fraction.getAsDouble();
            boolean wins=selectedId==null||overlayCandidateWins(candidatePart.id(),selectedId)||
                !overlayCandidateWins(selectedId,candidatePart.id())&&
                    (candidate<nearest-RAY_TIE_EPSILON||
                        Math.abs(candidate-nearest)<=RAY_TIE_EPSILON&&
                            preferRayCandidate(candidatePart.id(),selectedId));
            if(wins){
                nearest=candidate;
                selectedId=candidatePart.id();
            }
        }
        if(selectedId==null)return Optional.empty();
        AnatomyRegion selectedRegion=AnatomyRegion.fromKey(selectedId);
        Vec3 point=worldStart.add(worldEnd.subtract(worldStart).scale(nearest));
        return Optional.of(new RayHit(selectedRegion,selectedId,nearest,point));
    }

    int regionCount(){return regions.size();}
}
