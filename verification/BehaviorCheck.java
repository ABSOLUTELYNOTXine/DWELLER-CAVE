package io.github.lexlavelock.vorax;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Deterministic checks for the three profiles and their persistent social records. */
public final class BehaviorCheck {
    private BehaviorCheck(){}

    public static void main(String[] args){
        checkSkinMotionCurves();
        checkSkinKinematics();
        checkStunModifierId();
        checkSurfaceAttachmentStates();
        checkAnatomyGeometry();
        checkAnatomyKinematics();
        checkAnatomyRegions();
        checkAnatomyModelCatalog();
        checkAnatomyMeshCatalog();
        checkAnatomyShapeQueries();
        checkAnatomyPoseSnapshot();
        checkUnifiedAnatomyPartGraph();
        checkBodyFrames();
        checkBodyFrameRebasing();
        checkBodyPoseRestAnchors();
        checkBodyPoseArticulatedTransforms();
        checkBodyPoseRendererOffsets();
        checkGapFootfallKinematics();
        checkDynamicAnatomyRegistry();
        checkBodyPoseSimulation();
        checkHeadSearchMemory();
        checkVisionModel();
        checkHeadLedTurningPolicy();
        checkHunterPerceptionExposure();
        checkNoiseProfile();
        checkWildlifePreyKinds();
        checkPreyCommitment();
        checkAggressiveFlankScoring();
        checkAggressiveFlankRouteBudget();
        checkAggressiveFlankDeadline();
        checkIdleWanderRouteExhaustion();
        checkIdleWanderPauseActions();
        checkBodySupportBalance();
        checkBodySupportUsesSolvedAppendages();
        checkBodyPoseSnapshots();
        checkBodyPoseCodec();
        checkBlockInteractionGeometry();
        checkShelterDoorMemory();
        checkProfiles();
        checkProfilePolicies();
        checkCornerPeekPolicies();
        checkMemoryThresholdsAndRoundTrip();
        checkMemoryBound();
        System.out.println("Checked common texel-grid anatomy dimensions, 19-region parent hierarchy, oriented mesh bounds / point / segment queries, shared immutable AnatomyPose anchors, nearest-region ray ordering and fail-closed unresolved regions, axis-permuted palm / protected jaw extents, six-way body frames, hierarchical torso/neck/head pivots, root-local renderer offsets without double parent rotation, posture anchor transitions, gait phase, turn inertia, remembered head search after target loss, impact compression, oriented pad-surface support probes, support-balance masks, six-pass inverse-mass torso/neck/head joint-distance and radial-velocity projection, spring recovery, surface route states, targetless listening/sniffing pause policy, door geometry, glass depth, shelter-door memory and behavior profiles.");
    }

    private static void checkSkinKinematics(){
        SkinMeshes.Part upper=SkinMeshes.ARM;
        SkinMeshes.Part lower=SkinMeshes.FOREARM;
        double a=SkinKinematics.length(upper);
        double b=SkinKinematics.length(lower);
        require(Math.abs(a-(upper.h-.065))<1.0e-12&&
                Math.abs(b-(lower.h-.065))<1.0e-12,
            "Extracted segment lengths must retain the original texel-derived dimensions.");
        require(Math.abs(SkinKinematics.length(AnatomyGeometry.ARM)-
                (AnatomyGeometry.ARM.height()-.065))<1.0e-12,
            "Shared anatomy shapes must retain the same authored segment length.");

        Vec3 root=Vec3.ZERO;
        Vec3 target=new Vec3(3,4,0);
        Vec3 limited=SkinKinematics.within(root,target,2);
        require(Math.abs(limited.length()-2)<1.0e-9&&
                Math.abs(limited.x-1.2)<1.0e-9&&Math.abs(limited.y-1.6)<1.0e-9,
            "Reach limiting must preserve direction while clamping to the requested link range.");
        require(SkinKinematics.within(root,new Vec3(.2,.3,.4),2)
                .distanceTo(new Vec3(.2,.3,.4))<1.0e-12,
            "Reach limiting must not change a target already inside the allowed radius.");

        double span=(a+b)*.70;
        Vec3 base=new Vec3(.12,0,0);
        Vec3 end=new Vec3(.12,0,span);
        Vec3 elbow=SkinKinematics.planar(base,end,.12,upper,lower,true);
        require(Math.abs(elbow.distanceTo(base)-a)<1.0e-9&&
                Math.abs(elbow.distanceTo(end)-b)<1.0e-9,
            "Planar two-link IK must preserve both authored segment lengths.");

        Matrix4f bone=new Matrix4f();
        Matrix4f centeredPad=new Matrix4f();
        require(SkinKinematics.wristDistance(bone,centeredPad)==0,
            "A palm center inside the forearm's oriented box must have zero separation.");
        Matrix4f offsetPad=new Matrix4f().translation(
            (float)(SkinMeshes.FOREARM.w*.5+.125),0,0);
        require(Math.abs(SkinKinematics.wristDistance(bone,offsetPad)-.125)<1.0e-6,
            "Wrist-to-forearm distance must use the same oriented box half extents.");
    }

    private static void checkSkinMotionCurves(){
        require(SkinMotionCurves.pulse(0,20)==0&&
                SkinMotionCurves.pulse(20,20)==0&&
                SkinMotionCurves.pulse(10,20)==1,
            "The extracted pulse curve must preserve its zero endpoints and unit midpoint.");
        require(SkinMotionCurves.flinch(0)==0&&SkinMotionCurves.flinch(7)==0&&
                SkinMotionCurves.flinch(-1)==0&&SkinMotionCurves.flinch(8)==0,
            "The extracted flinch curve must remain zero outside its authored seven-tick window.");

        for(int i=0;i<=1000;i++){
            float phase=i/1000.0f;
            float support=SkinMotionCurves.support(phase);
            float contact=SkinMotionCurves.contact(phase);
            require(Float.isFinite(support)&&support>=0&&support<=1,
                "Support curve must remain finite and normalized at phase "+phase);
            require(Float.isFinite(contact)&&contact>=0&&contact<=1,
                "Contact curve must remain finite and normalized at phase "+phase);
        }

        for(int column=0;column<4;column++){
            for(float phase=-2.0f;phase<=2.0f;phase+=.037f){
                require(Math.abs(SkinMotionCurves.walk(column,phase)-
                        SkinMotionCurves.walk(column,phase+1))<1.0e-4f,
                    "Walking Catmull-Rom curve must repeat every cycle.");
                require(Math.abs(SkinMotionCurves.chase(column,phase)-
                        SkinMotionCurves.chase(column,phase+1))<1.0e-4f,
                    "Chase Catmull-Rom curve must repeat every cycle.");
                require(Math.abs(SkinMotionCurves.knuckle(column,phase)-
                        SkinMotionCurves.knuckle(column,phase+1))<1.0e-4f,
                    "Knuckle Catmull-Rom curve must repeat every cycle.");
            }
            require(Math.abs(SkinMotionCurves.walk(column,0)-
                    SkinMotionCurves.walk(column,1))<1.0e-6f,
                "Walking arc must close at its cycle seam.");
            require(Math.abs(SkinMotionCurves.chase(column,0)-
                    SkinMotionCurves.chase(column,1))<1.0e-6f,
                "Chase arc must close at its cycle seam.");
            require(Math.abs(SkinMotionCurves.knuckle(column,0)-
                    SkinMotionCurves.knuckle(column,1))<1.0e-6f,
                "Knuckle arc must close at its cycle seam.");
        }
        require(Math.abs(SkinMotionCurves.knuckle(1,0)-Hunter.PAD_LIFT)<1.0e-7f,
            "The knuckle stance endpoint must retain the exact authored pad lift.");
    }

    private static void checkStunModifierId(){
        UUID modifierId=UUID.fromString(Vorax.STUN_MODIFIER_UUID);
        require(modifierId.version()==4&&modifierId.variant()==2,
            "stun attribute modifier must use a stable RFC 4122 version-4 UUID");
    }

    private static void checkSurfaceAttachmentStates(){
        net.minecraft.core.BlockPos position=new net.minecraft.core.BlockPos(-17,63,2048);
        Surface.StateCosts costs=new Surface.StateCosts();
        for(net.minecraft.core.Direction face:net.minecraft.core.Direction.values()){
            costs.put(position,face,face.ordinal()+1.0);
        }
        for(net.minecraft.core.Direction face:net.minecraft.core.Direction.values()){
            require(costs.get(position,face)==face.ordinal()+1.0,
                "same block must retain independent "+face+" attachment cost");
        }
        net.minecraft.core.BlockPos other=position.above();
        require(Double.isInfinite(costs.get(other,net.minecraft.core.Direction.DOWN)),
            "different block position must have an independent cost array");
        costs.put(position,net.minecraft.core.Direction.DOWN,.25);
        require(costs.get(position,net.minecraft.core.Direction.DOWN)==.25,
            "face cost update");
        require(costs.get(position,net.minecraft.core.Direction.UP)==net.minecraft.core.Direction.UP.ordinal()+1.0,
            "up attachment cost must survive down update");
    }

    private static void checkAnatomyShapeQueries(){
        AnatomyGeometry.Shape muzzle=AnatomyGeometry.MUZZLE;
        net.minecraft.world.phys.Vec3 center=new net.minecraft.world.phys.Vec3(4.0,5.0,6.0);
        org.joml.Quaternionf quarterTurn=new org.joml.Quaternionf().rotationY((float)(Math.PI/2));
        net.minecraft.world.phys.AABB quarterBounds=AnatomyGeometry.worldBounds(muzzle,center,quarterTurn);
        require(Math.abs(quarterBounds.getXsize()-muzzle.depth())<1.0e-6&&
                Math.abs(quarterBounds.getYsize()-muzzle.height())<1.0e-6&&
                Math.abs(quarterBounds.getZsize()-muzzle.width())<1.0e-6,
            "a quarter-turn must swap the muzzle's world X/Z AABB dimensions");

        // An oblique rotation and near-edge asymmetric points catch using
        // the forward quaternion where the inverse is required.
        org.joml.Quaternionf rotation=new org.joml.Quaternionf().rotationY((float)Math.toRadians(37));
        org.joml.Vector3f insideLocal=new org.joml.Vector3f(
            (float)(muzzle.width()*.455),0,(float)(muzzle.depth()*.48));
        org.joml.Vector3f insideOffset=rotation.transform(new org.joml.Vector3f(insideLocal));
        net.minecraft.world.phys.Vec3 inside=center.add(insideOffset.x,insideOffset.y,insideOffset.z);
        net.minecraft.world.phys.AABB bounds=AnatomyGeometry.worldBounds(muzzle,center,rotation);
        require(bounds.contains(inside)&&AnatomyGeometry.contains(muzzle,center,rotation,inside),
            "an obliquely rotated near-edge point must pass exact inverse-transform containment");

        org.joml.Vector3f outsideLocal=new org.joml.Vector3f(
            (float)(muzzle.width()*.5+.035),0,0);
        org.joml.Vector3f outsideOffset=rotation.transform(new org.joml.Vector3f(outsideLocal));
        net.minecraft.world.phys.Vec3 outside=center.add(outsideOffset.x,outsideOffset.y,outsideOffset.z);
        require(bounds.contains(outside)&&!AnatomyGeometry.contains(muzzle,center,rotation,outside),
            "a point inside the broad AABB but beyond the rotated mesh face must fail narrow phase");

        org.joml.Vector3f startOffset=rotation.transform(new org.joml.Vector3f(0,0,-1));
        org.joml.Vector3f endOffset=rotation.transform(new org.joml.Vector3f(0,0,1));
        net.minecraft.world.phys.Vec3 start=center.add(startOffset.x,startOffset.y,startOffset.z);
        net.minecraft.world.phys.Vec3 end=center.add(endOffset.x,endOffset.y,endOffset.z);
        require(AnatomyGeometry.intersectsSegment(muzzle,center,rotation,start,end),
            "a segment crossing an oriented mesh along local Z must intersect");

        org.joml.Vector3f missStart=rotation.transform(new org.joml.Vector3f(
            (float)(muzzle.width()*.5+.04),0,-1));
        org.joml.Vector3f missEnd=rotation.transform(new org.joml.Vector3f(
            (float)(muzzle.width()*.5+.04),0,1));
        require(!AnatomyGeometry.intersectsSegment(muzzle,center,rotation,
                center.add(missStart.x,missStart.y,missStart.z),
                center.add(missEnd.x,missEnd.y,missEnd.z)),
            "a segment parallel to an oriented mesh face but outside its extents must miss");

        require(AnatomyGeometry.contains(muzzle,center,new org.joml.Quaternionf(),center),
            "identity orientation must retain center containment");
    }

    private static void checkAnatomyRegions(){
        require(AnatomyRegion.all().size()==19,
            "the anatomy region catalogue must cover all 19 primary body regions");
        java.util.HashSet<String> keys=new java.util.HashSet<>();
        for(AnatomyRegion region:AnatomyRegion.all()){
            require(region.key()!=null&&!region.key().isBlank()&&keys.add(region.key()),
                "every anatomy region must have a unique stable key");
            require(AnatomyRegion.fromKey(region.key())==region,
                "stable anatomy keys must round-trip to their exact logical region");
            require(region.geometry()!=null,
                "every logical anatomy region must reference shared mesh geometry");

            java.util.EnumSet<AnatomyRegion> chain=java.util.EnumSet.noneOf(AnatomyRegion.class);
            AnatomyRegion current=region;
            while(current!=null){
                require(chain.add(current),"anatomy parent hierarchy must not contain cycles");
                current=current.parent();
            }
            require(chain.contains(AnatomyRegion.TORSO),
                "every anatomical region must connect to the stable torso root");
            require(region.depth()<AnatomyRegion.all().size(),
                "anatomy hierarchy depth must remain bounded");
        }

        require(AnatomyRegion.TORSO.parent()==null&&
                AnatomyRegion.WAIST.parent()==AnatomyRegion.TORSO&&
                AnatomyRegion.NECK.parent()==AnatomyRegion.TORSO&&
                AnatomyRegion.SKULL.parent()==AnatomyRegion.NECK,
            "trunk, waist, neck and skull must follow the intended proximal hierarchy");
        require(AnatomyRegion.MUZZLE.parent()==AnatomyRegion.SKULL&&
                AnatomyRegion.BRIDGE.parent()==AnatomyRegion.SKULL&&
                AnatomyRegion.JAW.parent()==AnatomyRegion.SKULL,
            "muzzle, bridge and jaw must retain independent child identities under the skull");

        require(AnatomyRegion.LEFT_FOREARM.parent()==AnatomyRegion.LEFT_UPPER_ARM&&
                AnatomyRegion.LEFT_PALM.parent()==AnatomyRegion.LEFT_FOREARM&&
                AnatomyRegion.RIGHT_FOREARM.parent()==AnatomyRegion.RIGHT_UPPER_ARM&&
                AnatomyRegion.RIGHT_PALM.parent()==AnatomyRegion.RIGHT_FOREARM,
            "left and right arm chains must retain separate parent identities");
        require(AnatomyRegion.LEFT_SHIN.parent()==AnatomyRegion.LEFT_THIGH&&
                AnatomyRegion.LEFT_FOOT.parent()==AnatomyRegion.LEFT_SHIN&&
                AnatomyRegion.RIGHT_SHIN.parent()==AnatomyRegion.RIGHT_THIGH&&
                AnatomyRegion.RIGHT_FOOT.parent()==AnatomyRegion.RIGHT_SHIN,
            "left and right leg chains must retain separate parent identities");

        require(AnatomyRegion.LEFT_UPPER_ARM.geometry()==AnatomyRegion.RIGHT_UPPER_ARM.geometry()&&
                AnatomyRegion.LEFT_FOREARM.geometry()==AnatomyRegion.RIGHT_FOREARM.geometry()&&
                AnatomyRegion.LEFT_PALM.geometry()==AnatomyRegion.RIGHT_PALM.geometry()&&
                AnatomyRegion.LEFT_THIGH.geometry()==AnatomyRegion.RIGHT_THIGH.geometry()&&
                AnatomyRegion.LEFT_SHIN.geometry()==AnatomyRegion.RIGHT_SHIN.geometry()&&
                AnatomyRegion.LEFT_FOOT.geometry()==AnatomyRegion.RIGHT_FOOT.geometry(),
            "bilateral regions may share mesh dimensions but must remain distinct pose identities");
        require(AnatomyRegion.LEFT_PALM!=AnatomyRegion.RIGHT_PALM&&
                AnatomyRegion.LEFT_FOOT!=AnatomyRegion.RIGHT_FOOT,
            "left and right appendages must never collapse to one logical region");
        require(AnatomyRegion.fromKey("unknown")==null&&AnatomyRegion.fromKey(null)==null,
            "unknown persisted region keys must not resolve to an arbitrary body part");
    }

    private static void checkAnatomyModelCatalog(){
        java.util.List<AnatomyModelCatalog.Definition> all=AnatomyModelCatalog.definitions();
        java.util.List<AnatomyModelCatalog.Definition> primary=AnatomyModelCatalog.primaryDefinitions();
        require(primary.size()==19,
            "The canonical model catalogue must expose all nineteen primary model parts.");
        require(all.size()==46,
            "The canonical model catalogue must cover nineteen primary parts, fifteen face details and twelve claws.");
        java.util.Set<String> solidIds=all.stream()
            .filter(AnatomyModelCatalog.Definition::worldCollidable)
            .map(AnatomyModelCatalog.Definition::id)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
        require(solidIds.equals(java.util.Set.of("skull","muzzle","bridge","jaw")),
            "The canonical model catalogue must own exactly four built-in head colliders.");
        java.util.HashSet<String> ids=new java.util.HashSet<>();
        for(AnatomyModelCatalog.Definition definition:all){
            require(definition.hittable(),
                "Every visible built-in anatomy component remains an independently hittable part: "+definition.id());
            require(!definition.worldCollidable()||definition.primaryRegion(),
                "Only primary head-region definitions can be built-in hard world colliders: "+definition.id());
            require(ids.add(definition.id()),
                "Every rendered part must have one canonical stable ID: "+definition.id());
            require(AnatomyModelCatalog.mesh(definition.id())==definition,
                "Every model-part ID must round-trip to its canonical definition: "+definition.id());
            if(definition.renderKind()==AnatomyModelCatalog.RenderKind.CUBOID){
                SkinMeshes.Part mesh=SkinMeshes.mesh(definition.id());
                require(mesh.id.equals(definition.id())&&
                        mesh.textureU==definition.textureU()&&mesh.textureV==definition.textureV(),
                    "Client mesh UVs and identity must come directly from the shared model definition: "+definition.id());
                require(Math.abs(mesh.w-definition.geometry().width())<1.0e-12&&
                        Math.abs(mesh.h-definition.geometry().height())<1.0e-12&&
                        Math.abs(mesh.d-definition.geometry().depth())<1.0e-12,
                    "Client mesh dimensions must match the shared server hit geometry: "+definition.id());
                AnatomyModelCatalog.Definition byShape=AnatomyModelCatalog.meshForGeometry(definition.geometry());
                require(byShape.geometry()==definition.geometry()&&
                        byShape.textureU()==definition.textureU()&&byShape.textureV()==definition.textureV(),
                    "Shared geometry lookup must preserve one unambiguous UV definition: "+definition.id());
            }else{
                require(definition.renderKind()==AnatomyModelCatalog.RenderKind.EYE_QUAD&&
                        definition.geometry()==AnatomyGeometry.EYE,
                    "Only the two planar eye parts may bypass cuboid mesh compilation.");
                require(Math.abs(definition.textureU()-37.5f)<1.0e-6f&&
                        Math.abs(definition.textureV()-49.5f)<1.0e-6f,
                    "Eye quads must use the authored half-texel UV centre from the shared definition.");
            }
        }
        for(AnatomyRegion anatomyRegion:AnatomyRegion.all()){
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.primary(anatomyRegion.key());
            String parent=anatomyRegion.parent()==null?"root":anatomyRegion.parent().key();
            require(definition.geometry()==anatomyRegion.geometry()&&definition.parentId().equals(parent),
                "The logical anatomy enum must be a view of the same geometry and parent definition: "+anatomyRegion.key());
        }
    }

    private static void checkAnatomyMeshCatalog(){
        java.util.List<AnatomyMeshCatalog.Component> closed=AnatomyMeshCatalog.face(.065,.16);
        java.util.List<AnatomyMeshCatalog.Component> articulated=AnatomyMeshCatalog.face(.92,1.08);
        require(closed.size()==15&&articulated.size()==closed.size(),
            "The rendered face must contain fifteen independently identified mesh components.");
        java.util.HashSet<String> ids=new java.util.HashSet<>();
        for(AnatomyMeshCatalog.Component part:closed){
            require(ids.add(part.id()),"Every face mesh must have its own stable hitbox identifier.");
            require(part.parentId()!=null&&!part.parentId().isBlank(),
                "Every face mesh must declare its parent articulation.");
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.mesh(part.id());
            require(definition.parentId().equals(part.parentId())&&definition.geometry()==part.geometry(),
                "Face transforms must use the canonical parent and geometry definition: "+part.id());
            require(definition.renderKind()==(part.eye()?AnatomyModelCatalog.RenderKind.EYE_QUAD:
                    AnatomyModelCatalog.RenderKind.CUBOID),
                "Face render kind must match the canonical mesh definition: "+part.id());
            require(part.geometry()!=null&&part.geometry().width()>0&&part.geometry().height()>0,
                "Every facial mesh must have explicit geometry.");
            require(AnatomyMeshCatalog.isReserved(part.id()),
                "Built-in facial mesh identifiers must be reserved against runtime shadowing.");
            require(!part.eye()||part.geometry().equals(AnatomyGeometry.EYE),
                "Eye quad hitboxes must use the exact sub-texel eye shape.");
        }
        AnatomyMeshCatalog.Component leftEye=closed.stream()
            .filter(part->part.id().equals("left_eye")).findFirst().orElseThrow();
        AnatomyMeshCatalog.Component rightEye=closed.stream()
            .filter(part->part.id().equals("right_eye")).findFirst().orElseThrow();
        require(leftEye.geometry().widthTexels()==.5&&leftEye.geometry().heightTexels()==.5&&
                leftEye.geometry().depthTexels()==0&&rightEye.geometry().equals(leftEye.geometry()),
            "Each eye radius must map to an exact half-texel planar hitbox.");
        AnatomyMeshCatalog.Component closedMouth=closed.stream()
            .filter(part->part.id().equals("mouth")).findFirst().orElseThrow();
        AnatomyMeshCatalog.Component openMouth=articulated.stream()
            .filter(part->part.id().equals("mouth")).findFirst().orElseThrow();
        AnatomyMeshCatalog.Component closedFringe=closed.stream()
            .filter(part->part.id().equals("fringe")).findFirst().orElseThrow();
        AnatomyMeshCatalog.Component openFringe=articulated.stream()
            .filter(part->part.id().equals("fringe")).findFirst().orElseThrow();
        require(closedMouth.offsetFromSkull().distanceTo(openMouth.offsetFromSkull())>.02&&
                closedFringe.offsetFromSkull().distanceTo(openFringe.offsetFromSkull())>.01&&
                Math.abs(closedFringe.orientationFromSkull().dot(
                    openFringe.orientationFromSkull()))<.999,
            "Jaw and fringe hitbox transforms must follow their articulation angles.");
        require(!AnatomyMeshCatalog.isReserved("runtime_sensor"),
            "Runtime anatomy must allow ids outside the fixed model catalogue.");
        java.util.List<AnatomyMeshCatalog.AppendageComponent> nails=
            AnatomyMeshCatalog.appendageNails();
        require(nails.size()==12,
            "The four rendered pads must expose twelve independently identified claw meshes.");
        java.util.HashSet<String> nailIds=new java.util.HashSet<>();
        int[] nailsPerPad=new int[4];
        for(AnatomyMeshCatalog.AppendageComponent nail:nails){
            require(nailIds.add(nail.id()),"Each nail must have a unique anatomical ID.");
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.mesh(nail.id());
            require(definition.parentId().equals(nail.parentId())&&definition.geometry()==nail.geometry(),
                "Claw transforms must use the canonical parent and geometry definition: "+nail.id());
            require(AnatomyRegion.fromKey(nail.parentId())!=null,
                "Every claw hitbox must be parented to a solved hand or foot mesh.");
            require(nail.geometry().equals(
                    nail.id().endsWith("_claw_center")?AnatomyGeometry.CLAW:AnatomyGeometry.SHORT_CLAW),
                "Nail geometry must retain the exact authored center and side nail sizes.");
            nailsPerPad[nail.padIndex()]++;
        }
        for(int count:nailsPerPad)require(count==3,
            "Every foot and palm must have three independently tracked claws.");
    }

    private static void checkProceduralPartsFollowSolvedPose(){
        BodyFrame frame=BodyFrame.of(new Vec3(7,68,-11),net.minecraft.core.Direction.DOWN,19,0);
        AnatomyPartRegistry registry=new AnatomyPartRegistry();
        Vec3 localOffset=new Vec3(.25,.10,.20);
        org.joml.Quaternionf localRotation=new org.joml.Quaternionf().rotationY(.22f);
        registry.register(new AnatomyPartRegistry.Definition(
            "follow_head_pose","skull",new AnatomyGeometry.Shape(2,2,2),
            localOffset,localRotation,true,true,116,56));

        BodyPose tall=BodyPose.rest(frame,Hunter.TALL);
        BodyPose low=BodyPose.rest(frame,Hunter.LOW);
        AnatomyPose tallPose=tall.anatomy().withProceduralParts(registry);
        AnatomyPose lowPose=low.anatomy().withProceduralParts(registry);
        AnatomyPose.DynamicPartPose tallPart=tallPose.proceduralPart("follow_head_pose").orElseThrow();
        AnatomyPose.DynamicPartPose lowPart=lowPose.proceduralPart("follow_head_pose").orElseThrow();
        AnatomyPose.PartTransform tallParent=tallPose.part("skull").orElseThrow();
        AnatomyPose.PartTransform lowParent=lowPose.part("skull").orElseThrow();

        Vec3 tallOffset=tallPart.resolvedLocalCenter().subtract(tallParent.resolvedLocalCenter());
        org.joml.Vector3f tallLocal=new org.joml.Vector3f(
            (float)tallOffset.x,(float)tallOffset.y,(float)tallOffset.z);
        tallParent.localOrientation().invert().transform(tallLocal);
        Vec3 lowOffset=lowPart.resolvedLocalCenter().subtract(lowParent.resolvedLocalCenter());
        org.joml.Vector3f lowLocal=new org.joml.Vector3f(
            (float)lowOffset.x,(float)lowOffset.y,(float)lowOffset.z);
        lowParent.localOrientation().invert().transform(lowLocal);

        require(new Vec3(tallLocal.x,tallLocal.y,tallLocal.z).distanceTo(localOffset)<1.0e-7&&
                new Vec3(lowLocal.x,lowLocal.y,lowLocal.z).distanceTo(localOffset)<1.0e-7,
            "A runtime mesh must retain its exact parent-local transform in every supplied solved pose.");
        require(tallPart.worldCenter().distanceTo(lowPart.worldCenter())>.1,
            "A runtime mesh must follow its parent when the supplied solved posture changes.");

        org.joml.Quaternionf expectedTallLocal=new org.joml.Quaternionf(tallParent.localOrientation())
            .mul(localRotation).normalize();
        org.joml.Quaternionf expectedLowLocal=new org.joml.Quaternionf(lowParent.localOrientation())
            .mul(localRotation).normalize();
        org.joml.Quaternionf expectedTallWorld=BodyPose.combineOrientation(frame.rotation(),expectedTallLocal);
        org.joml.Quaternionf expectedLowWorld=BodyPose.combineOrientation(frame.rotation(),expectedLowLocal);
        require(Math.abs(Math.abs(tallPart.worldOrientation().dot(expectedTallWorld))-1)<1.0e-5&&
                Math.abs(Math.abs(lowPart.worldOrientation().dot(expectedLowWorld))-1)<1.0e-5,
            "A runtime mesh orientation must be composed from the current parent orientation.");
    }
    private static void checkPostureRemapping(){
        BodyFrame frame=BodyFrame.of(new Vec3(12,64,-8),net.minecraft.core.Direction.DOWN,37,0);
        BodyPose rest=BodyPose.rest(frame,Hunter.TALL);
        BodyPose displaced=BodyPose.fromLocal(frame,
            rest.torso().localCenter().add(.04,-.03,.02),
            rest.neck().localCenter().add(-.02,.05,.03),
            rest.head().localCenter().add(.01,-.04,.06),
            new Vec3(.01,.02,-.01),new Vec3(-.02,.01,.03),new Vec3(.04,-.03,.02),
            rest.appendages(),rest.jawHinge()).withFringeAngle(rest.fringeAngle());
        BodyPose lowRest=BodyPose.rest(frame,Hunter.LOW);
        BodyPose candidate=displaced.withPosture(Hunter.TALL,Hunter.LOW);
        require(candidate.torso().localCenter().distanceTo(
                lowRest.torso().localCenter().add(displaced.torso().localCenter()
                    .subtract(rest.torso().localCenter())))<1.0e-8&&
                candidate.neck().localCenter().distanceTo(
                lowRest.neck().localCenter().add(displaced.neck().localCenter()
                    .subtract(rest.neck().localCenter())))<1.0e-8&&
                candidate.head().localCenter().distanceTo(
                lowRest.head().localCenter().add(displaced.head().localCenter()
                    .subtract(rest.head().localCenter())))<1.0e-8,
            "Posture fit must translate the current spring displacement onto candidate rest anchors.");
        require(candidate.torso().localRotation().distanceTo(displaced.torso().localRotation())<1.0e-8&&
                candidate.neck().localRotation().distanceTo(displaced.neck().localRotation())<1.0e-8&&
                candidate.head().localRotation().distanceTo(displaced.head().localRotation())<1.0e-8,
            "Posture fit must retain current segment orientation and inertia.");
    }

    private static void checkSolvedModelMeshes(BodyPose body,AnatomyPose anatomy){
        AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
        List<AnatomyMeshCatalog.Component> face=AnatomyMeshCatalog.face(
            body.jawHinge(),body.fringeAngle());
        require(face.size()==15,
            "The solved renderer graph must carry all fifteen authored face components.");
        for(AnatomyMeshCatalog.Component component:face){
            AnatomyPose.DynamicPartPose part=anatomy.modelPart(component.id()).orElse(null);
            require(part!=null&&component.parentId().equals(part.parentId())&&
                    component.geometry().equals(part.geometry()),
                "Every rendered face component must resolve through its canonical graph identity: "+
                    component.id());
            Vec3 expectedCenter=body.articulatedAnchors().head().add(
                AnatomyMeshCatalog.rotate(skull.localOrientation(),component.offsetFromSkull()));
            org.joml.Quaternionf expectedOrientation=new org.joml.Quaternionf(
                skull.localOrientation()).mul(component.orientationFromSkull()).normalize();
            require(part.resolvedLocalCenter().distanceTo(expectedCenter)<1.0e-8&&
                    Math.abs(Math.abs(part.localOrientation().dot(expectedOrientation))-1.0)<1.0e-5,
                "The authoritative face hit shape must use the exact renderer articulation transform: "+
                    component.id());
        }

        List<AnatomyMeshCatalog.AppendageComponent> claws=AnatomyMeshCatalog.appendageNails();
        require(claws.size()==12,
            "The solved renderer graph must carry all twelve appendage claw components.");
        for(String padId:List.of("left_foot","right_foot","left_palm","right_palm")){
            List<String> indexedChildren=AnatomyModelCatalog.children(padId).stream()
                .map(AnatomyModelCatalog.Definition::id).sorted().toList();
            List<String> expectedChildren=claws.stream()
                .filter(claw->padId.equals(claw.parentId()))
                .map(AnatomyMeshCatalog.AppendageComponent::id).sorted().toList();
            require(expectedChildren.size()==3&&indexedChildren.equals(expectedChildren),
                "The canonical parent index must expose exactly the three claw mesh children of "+padId);
        }
        for(AnatomyMeshCatalog.AppendageComponent claw:claws){
            AnatomyRegion parentRegion=AnatomyRegion.fromKey(claw.parentId());
            require(parentRegion!=null,
                "Every claw must attach to a canonical foot or palm region: "+claw.id());
            AnatomyPose.PartPose parent=anatomy.require(parentRegion);
            AnatomyPose.DynamicPartPose part=anatomy.modelPart(claw.id()).orElse(null);
            require(part!=null&&claw.parentId().equals(part.parentId())&&
                    claw.geometry().equals(part.geometry()),
                "Every rendered claw must resolve through its canonical graph identity: "+claw.id());
            Vec3 expectedCenter=parent.resolvedLocalCenter().add(
                AnatomyMeshCatalog.rotate(parent.localOrientation(),claw.offsetFromPad()));
            org.joml.Quaternionf expectedOrientation=new org.joml.Quaternionf(
                parent.localOrientation()).mul(claw.orientationFromPad()).normalize();
            require(part.resolvedLocalCenter().distanceTo(expectedCenter)<1.0e-8&&
                    Math.abs(Math.abs(part.localOrientation().dot(expectedOrientation))-1.0)<1.0e-5,
                "The authoritative claw hit shape must use the exact parent-pad transform: "+claw.id());
        }
    }

    private static void checkAnatomyPoseSnapshot(){
        checkPostureRemapping();
        checkProceduralPartsFollowSolvedPose();
        AnatomyRegion[] appendageRegions={
            AnatomyRegion.LEFT_UPPER_ARM,AnatomyRegion.LEFT_FOREARM,AnatomyRegion.LEFT_PALM,
            AnatomyRegion.RIGHT_UPPER_ARM,AnatomyRegion.RIGHT_FOREARM,AnatomyRegion.RIGHT_PALM,
            AnatomyRegion.LEFT_THIGH,AnatomyRegion.LEFT_SHIN,AnatomyRegion.LEFT_FOOT,
            AnatomyRegion.RIGHT_THIGH,AnatomyRegion.RIGHT_SHIN,AnatomyRegion.RIGHT_FOOT
        };

        for(net.minecraft.core.Direction support:net.minecraft.core.Direction.values()){
            BodyFrame frame=BodyFrame.of(
                new net.minecraft.world.phys.Vec3(12,64,-8),support,37,0);
            for(int posture=Hunter.TALL;posture<=Hunter.LOOM;posture++){
                BodyPose body=BodyPose.rest(frame,posture);
                AnatomyPose anatomy=body.anatomy();
                checkSolvedModelMeshes(body,anatomy);
                require(anatomy.regionCount()==19,
                    "the server pose must expose six central meshes, twelve appendages and the articulated jaw");

                net.minecraft.world.phys.Vec3 hip=body.torso().localCenter();
                net.minecraft.world.phys.Vec3 neckPivot=body.neckAnchorLocal();
                net.minecraft.world.phys.Vec3 headPivot=body.headAnchorLocal();
                net.minecraft.world.phys.Vec3 spine=hip.lerp(neckPivot,.36);

                require(anatomy.collisionPartCount()==AnatomyRegion.all().size()+anatomy.modelPartCount(),
                    "every solved anatomical region and each individual fixed mesh must own an independent hitbox");
                for(AnatomyRegion region:AnatomyRegion.all()){
                    AnatomyPose.PartPose part=anatomy.require(region);
                    require(part.geometry().width()>0&&part.geometry().height()>0&&part.geometry().depth()>0,
                        "every articulated region must have a three-dimensional collision volume: "+region.key());
                    require(part.worldBounds().contains(part.worldCenter())&&part.contains(part.worldCenter()),
                        "every articulated region must track its own center: "+region.key());
                }
                AnatomyPose.PartPose skullForSweep=anatomy.require(AnatomyRegion.SKULL);
                net.minecraft.world.phys.Vec3 sweepDelta=frame.forward().scale(.8);
                net.minecraft.world.phys.Vec3 sweepMid=skullForSweep.worldCenter().add(sweepDelta.scale(.5));
                net.minecraft.world.phys.AABB thinHeadObstacle=new net.minecraft.world.phys.AABB(
                    sweepMid.x-.025,sweepMid.y-.025,sweepMid.z-.025,
                    sweepMid.x+.025,sweepMid.y+.025,sweepMid.z+.025);
                require(anatomy.sweptHeadIntersects(sweepDelta,thinHeadObstacle),
                    "the head assembly must continuously detect a thin obstacle across a tick translation");
                require(anatomy.sweptHeadBounds(sweepDelta).orElseThrow().intersects(thinHeadObstacle),
                    "the head sweep broad phase must contain every swept head obstruction");
                require(!anatomy.anatomyPathClear(sweepDelta,java.util.List.of(thinHeadObstacle)),
                    "the full nineteen-region diagnostic sweep must detect an obstruction on the moving anatomy");
                require(!anatomy.headPathClear(sweepDelta,java.util.List.of(thinHeadObstacle)),
                    "the independently solved head-part OBBs must reject an obstruction through the head");
                require(anatomy.headPathClear(sweepDelta,java.util.List.of()),
                    "an empty block-shape set must preserve an unobstructed head translation");

                AnatomyPose.PartPose waist=anatomy.require(AnatomyRegion.WAIST);
                AnatomyPose.PartPose torso=anatomy.require(AnatomyRegion.TORSO);
                AnatomyPose.PartPose neck=anatomy.require(AnatomyRegion.NECK);
                AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
                AnatomyPose.PartPose muzzle=anatomy.require(AnatomyRegion.MUZZLE);
                AnatomyPose.PartPose bridge=anatomy.require(AnatomyRegion.BRIDGE);
                AnatomyPose.PartPose jaw=anatomy.require(AnatomyRegion.JAW);
                net.minecraft.world.phys.Vec3 waistCenter=hip.lerp(spine,.5);
                net.minecraft.world.phys.Vec3 torsoCenter=spine.lerp(neckPivot,.5);
                net.minecraft.world.phys.Vec3 neckCenter=neckPivot.lerp(headPivot,.5);

                require(waist.anchorLocalCenter().equals(hip)&&
                        torso.anchorLocalCenter().distanceTo(spine)<1.0e-8&&
                        neck.anchorLocalCenter().distanceTo(neckPivot)<1.0e-8&&
                        skull.anchorLocalCenter().distanceTo(headPivot)<1.0e-9,
                    "each central mesh must retain the proximal anchor used by the model rig");
                require(waist.resolvedLocalCenter().distanceTo(waistCenter)<1.0e-8&&
                        torso.resolvedLocalCenter().distanceTo(torsoCenter)<1.0e-8&&
                        neck.resolvedLocalCenter().distanceTo(neckCenter)<1.0e-8&&
                        skull.resolvedLocalCenter().distanceTo(headPivot)<1.0e-8,
                    "WAIST, BODY and NECK centres must match their actual rig link midpoints");
                require(waist.worldCenter().distanceTo(frame.toWorld(waistCenter))<1.0e-8&&
                        torso.worldCenter().distanceTo(frame.toWorld(torsoCenter))<1.0e-8&&
                        neck.worldCenter().distanceTo(frame.toWorld(neckCenter))<1.0e-8&&
                        skull.worldCenter().distanceTo(body.headWorld())<1.0e-8,
                    "all central mesh world centres must match the support-frame transforms");

                AnatomyMeshCatalog.Component muzzleMesh=AnatomyMeshCatalog.muzzle();
                Vec3 expectedMuzzle=headPivot.add(AnatomyMeshCatalog.rotate(
                    skull.localOrientation(),muzzleMesh.offsetFromSkull()));
                org.joml.Quaternionf expectedMuzzleOrientation=new org.joml.Quaternionf(
                    skull.localOrientation()).mul(muzzleMesh.orientationFromSkull()).normalize();
                require(muzzle.anchorLocalCenter().equals(headPivot)&&
                        muzzle.resolvedLocalCenter().distanceTo(expectedMuzzle)<1.0e-8&&
                        Math.abs(Math.abs(muzzle.localOrientation().dot(expectedMuzzleOrientation))-1)<1.0e-5,
                    "the muzzle hitbox must use the same shared skull-relative mesh transform as rendering");

                AnatomyMeshCatalog.Component bridgeMesh=AnatomyMeshCatalog.bridge();
                Vec3 expectedBridge=headPivot.add(AnatomyMeshCatalog.rotate(
                    skull.localOrientation(),bridgeMesh.offsetFromSkull()));
                org.joml.Quaternionf expectedBridgeOrientation=new org.joml.Quaternionf(
                    skull.localOrientation()).mul(bridgeMesh.orientationFromSkull()).normalize();
                require(bridge.anchorLocalCenter().equals(headPivot)&&
                        bridge.resolvedLocalCenter().distanceTo(expectedBridge)<1.0e-8&&
                        Math.abs(Math.abs(bridge.localOrientation().dot(expectedBridgeOrientation))-1)<1.0e-5,
                    "the bridge hitbox must use the same shared slope and translation as rendering");

                for(double gape:new double[]{0,.25,.65,1.12}){
                    BodyPose articulatedJaw=body.withJawHinge(gape);
                    AnatomyPose articulatedAnatomy=articulatedJaw.anatomy();
                    AnatomyPose.PartPose articulatedSkull=articulatedAnatomy.require(AnatomyRegion.SKULL);
                    AnatomyPose.PartPose articulatedJawPart=articulatedAnatomy.require(AnatomyRegion.JAW);
                    AnatomyMeshCatalog.Component jawMesh=AnatomyMeshCatalog.jaw(gape);
                    Vec3 expectedJaw=articulatedJaw.headAnchorLocal().add(
                        AnatomyMeshCatalog.rotate(articulatedSkull.localOrientation(),
                            jawMesh.offsetFromSkull()));
                    org.joml.Quaternionf expectedJawOrientation=new org.joml.Quaternionf(
                        articulatedSkull.localOrientation()).mul(jawMesh.orientationFromSkull()).normalize();
                    require(articulatedJawPart.resolvedLocalCenter().distanceTo(expectedJaw)<1.0e-8,
                        "jaw center must follow the complete two-stage hinge rotation at gape "+gape);
                    require(Math.abs(Math.abs(articulatedJawPart.localOrientation()
                            .dot(expectedJawOrientation))-1)<1.0e-5,
                        "jaw orientation must match its shared rendered mesh transform at gape "+gape);
                }

                AnatomyPose.PartPose[] central={waist,torso,neck,skull,muzzle,bridge,jaw};
                for(AnatomyPose.PartPose part:central){
                    require(part.worldBounds().contains(part.worldCenter()),
                        "each central mesh centre must lie inside its oriented bounds");
                    require(part.contains(part.worldCenter()),
                        "each central mesh centre must pass its oriented narrow-phase query");
                    require(Math.abs(part.worldOrientation().lengthSquared()-1)<1.0e-5,
                        "each central world orientation must be normalized");
                    org.joml.Vector3f forward=part.worldOrientation().transform(
                        new org.joml.Vector3f(0,0,1));
                    net.minecraft.world.phys.Vec3 rayStart=part.worldCenter().subtract(
                        forward.x*1.5,forward.y*1.5,forward.z*1.5);
                    net.minecraft.world.phys.Vec3 rayEnd=part.worldCenter().add(
                        forward.x*1.5,forward.y*1.5,forward.z*1.5);
                    require(part.intersectsSegment(rayStart,rayEnd),
                        "a world segment through each central mesh centre must intersect its OBB");
                }

                for(AnatomyRegion region:appendageRegions){
                    AnatomyPose.PartPose part=anatomy.require(region);
                    BodyPose.MeshPose sourcePose=body.appendages().get(region);
                    require(sourcePose!=null,
                        "every limb hit region must have a server-authored mesh transform");
                    require(part.worldBounds().contains(part.worldCenter())&&part.contains(part.worldCenter()),
                        "every limb mesh centre must pass its own OBB broad and narrow queries");
                    require(part.worldCenter().distanceTo(frame.toWorld(sourcePose.resolvedLocalCenter()))<1.0e-8,
                        "limb hitbox centres must use the exact synchronized server mesh centre");
                    require(Math.abs(part.worldOrientation().lengthSquared()-1)<1.0e-5,
                        "every limb OBB orientation must be normalized");

                    boolean point=sourcePose.proximalLocal().distanceToSqr(sourcePose.distalLocal())<1.0e-12;
                    if(!point){
                        double expectedLength=region.geometry().height()-.065;
                        require(Math.abs(sourcePose.proximalLocal().distanceTo(sourcePose.distalLocal())
                                -expectedLength)<1.0e-5,
                            "each server IK bone must preserve its authored mesh length");
                        org.joml.Vector3f up=part.localOrientation().transform(
                            new org.joml.Vector3f(0,1,0));
                        net.minecraft.world.phys.Vec3 expected=sourcePose.distalLocal()
                            .subtract(sourcePose.proximalLocal()).normalize();
                        require(new net.minecraft.world.phys.Vec3(up.x,up.y,up.z).distanceTo(expected)<1.0e-5,
                            "each limb OBB local-Y axis must follow its solved bone segment");
                    }else{
                        require(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM||
                                region==AnatomyRegion.LEFT_FOOT||region==AnatomyRegion.RIGHT_FOOT,
                            "only palms and feet may use point-centred appendage transforms");
                        if(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM){
                            org.joml.Quaternionf wristFrame=sourcePose.localOrientation()
                                .rotateX((float)(Math.PI*.5));
                            require(Math.abs(Math.abs(part.localOrientation().dot(wristFrame))-1)<1.0e-5,
                                "palm anatomy orientation must include the renderer's wrist-frame quarter turn");
                        }else{
                            require(Math.abs(Math.abs(part.localOrientation()
                                .dot(sourcePose.localOrientation()))-1)<1.0e-5,
                                "foot anatomy orientation must match its rendered point transform");
                        }
                    }
                }

                double leftPalmX=frame.toLocal(anatomy.require(AnatomyRegion.LEFT_PALM).worldCenter()).x;
                double rightPalmX=frame.toLocal(anatomy.require(AnatomyRegion.RIGHT_PALM).worldCenter()).x;
                double leftFootX=frame.toLocal(anatomy.require(AnatomyRegion.LEFT_FOOT).worldCenter()).x;
                double rightFootX=frame.toLocal(anatomy.require(AnatomyRegion.RIGHT_FOOT).worldCenter()).x;
                require(leftPalmX*rightPalmX<0,
                    "left and right palms must remain on opposite sides of the body-local sagittal plane");
                require(leftFootX*rightFootX<0,
                    "left and right feet must remain on opposite sides of the body-local sagittal plane");

                org.joml.Vector3f skullForward=skull.worldOrientation().transform(
                    new org.joml.Vector3f(0,0,1));
                org.joml.Vector3f skullRight=skull.worldOrientation().transform(
                    new org.joml.Vector3f(1,0,0));
                net.minecraft.world.phys.Vec3 rayStart=skull.worldCenter().subtract(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                net.minecraft.world.phys.Vec3 rayEnd=skull.worldCenter().add(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                AnatomyRegion expectedRegion=null;
                double expectedFraction=Double.POSITIVE_INFINITY;
                for(AnatomyRegion candidateRegion:AnatomyRegion.all()){
                    AnatomyPose.PartPose candidate=anatomy.region(candidateRegion).orElse(null);
                    if(candidate==null)continue;
                    java.util.OptionalDouble fraction=candidate.intersectionFraction(rayStart,rayEnd);
                    if(fraction.isPresent()&&fraction.getAsDouble()<expectedFraction){
                        expectedFraction=fraction.getAsDouble();
                        expectedRegion=candidateRegion;
                    }
                }
                require(expectedRegion!=null,
                    "a ray through the skull anchor must intersect at least one solved anatomy mesh");
                AnatomyPose.RayHit rayHit=anatomy.rayPick(rayStart,rayEnd).orElseThrow(
                    ()->new AssertionError("ray through the skull anchor must hit a solved anatomy region"));
                require(rayHit.region()==expectedRegion&&
                        Math.abs(rayHit.fraction()-expectedFraction)<1.0e-8,
                    "ray selection must return the nearest intersected mesh for every posture and support face");
                net.minecraft.world.phys.Vec3 expectedPoint=rayStart.add(
                    rayEnd.subtract(rayStart).scale(rayHit.fraction()));
                require(rayHit.point().distanceTo(expectedPoint)<1.0e-8,
                    "ray hit point must match the earliest normalized segment parameter");

                // Keep the negative ray outside the whole articulated body,
                // not merely outside the skull: the expanded pose now includes
                // arms and legs that can legitimately occupy the old offset.
                double outside=AnatomyGeometry.HEAD.width()*.5+2.5;
                net.minecraft.world.phys.Vec3 missCenter=skull.worldCenter().add(
                    skullRight.x*outside,skullRight.y*outside,skullRight.z*outside);
                net.minecraft.world.phys.Vec3 missStart=missCenter.subtract(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                net.minecraft.world.phys.Vec3 missEnd=missCenter.add(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                require(anatomy.rayPick(missStart,missEnd).isEmpty(),
                    "a parallel ray outside every solved anatomy region must not select a hitbox");
                require(anatomy.region(AnatomyRegion.MUZZLE).isPresent()&&
                        anatomy.region(AnatomyRegion.BRIDGE).isPresent()&&
                        anatomy.region(AnatomyRegion.JAW).isPresent(),
                    "muzzle, bridge and articulated jaw must all have authoritative regions");
                require(anatomy.worldBounds(AnatomyRegion.LEFT_PALM).isPresent()&&
                        anatomy.worldBounds(AnatomyRegion.MUZZLE).isPresent()&&
                        anatomy.worldBounds(AnatomyRegion.JAW).isPresent(),
                    "every solved mesh must publish its own oriented world bounds");
                require(!anatomy.contains(AnatomyRegion.MUZZLE,skull.worldCenter())&&
                        !anatomy.contains(AnatomyRegion.JAW,torso.worldCenter()),
                    "facial narrow-phase queries must reject points outside their own mesh volumes");
            }
        }

        for(net.minecraft.core.Direction support:net.minecraft.core.Direction.values()){
            BodyFrame articulatedFrame=BodyFrame.of(
                new net.minecraft.world.phys.Vec3(-9,28,41),support,-23,0);
            net.minecraft.world.phys.Vec3 torsoRotation=new net.minecraft.world.phys.Vec3(.23,-.17,.12);
            net.minecraft.world.phys.Vec3 neckRotation=new net.minecraft.world.phys.Vec3(-.11,.27,.09);
            net.minecraft.world.phys.Vec3 headRotation=new net.minecraft.world.phys.Vec3(.07,-.19,.12);
            BodyPose articulated=BodyPose.fromLocal(articulatedFrame,
                new net.minecraft.world.phys.Vec3(0,1.4,-.2),
                new net.minecraft.world.phys.Vec3(0,2.1,.2),
                new net.minecraft.world.phys.Vec3(0,2.4,.5),
                torsoRotation,neckRotation,headRotation);
            AnatomyPose solved=articulated.anatomy();
            net.minecraft.world.phys.Vec3 hip=articulated.torso().localCenter();
            net.minecraft.world.phys.Vec3 neckPivot=articulated.neckAnchorLocal();
            net.minecraft.world.phys.Vec3 spine=hip.lerp(neckPivot,.36);
            net.minecraft.world.phys.Vec3 head=articulated.headAnchorLocal();

            for(var check:new Object[][]{
                {AnatomyRegion.WAIST,hip,spine},
                {AnatomyRegion.TORSO,spine,neckPivot},
                {AnatomyRegion.NECK,neckPivot,head}
            }){
                AnatomyRegion region=(AnatomyRegion)check[0];
                net.minecraft.world.phys.Vec3 from=(net.minecraft.world.phys.Vec3)check[1];
                net.minecraft.world.phys.Vec3 to=(net.minecraft.world.phys.Vec3)check[2];
                net.minecraft.world.phys.Vec3 delta=to.subtract(from).normalize();
                org.joml.Vector3f axis=solved.require(region).localOrientation()
                    .transform(new org.joml.Vector3f(0,1,0));
                require(new net.minecraft.world.phys.Vec3(axis.x,axis.y,axis.z)
                        .distanceTo(delta)<1.0e-5,
                    "each rigid central mesh orientation must follow its actual rig segment endpoints");
            }

            org.joml.Quaternionf expectedSkull=new org.joml.Quaternionf(BodyPose.orientation(torsoRotation))
                .mul(BodyPose.orientation(neckRotation))
                .mul(BodyPose.orientation(headRotation)).normalize();
            org.joml.Quaternionf expectedWorld=BodyPose.combineOrientation(
                articulatedFrame.rotation(),expectedSkull);
            require(Math.abs(Math.abs(solved.require(AnatomyRegion.SKULL).localOrientation()
                    .dot(expectedSkull))-1)<1.0e-5&&
                    Math.abs(Math.abs(solved.require(AnatomyRegion.SKULL).worldOrientation()
                    .dot(expectedWorld))-1)<1.0e-5,
                "the skull must retain the torso -> neck -> head parent rotation chain");
        }

        BodyFrame frame=BodyFrame.of(net.minecraft.world.phys.Vec3.ZERO,
            net.minecraft.core.Direction.DOWN,0,0);
        BodyPose.Simulation simulation=new BodyPose.Simulation();
        simulation.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose dynamic=simulation.advance(frame,Hunter.TALL,
            new net.minecraft.world.phys.Vec3(.12,0,.2),48,15,Hunter.IDLE);
        AnatomyPose snapshot=dynamic.anatomy();
        require(snapshot.require(AnatomyRegion.SKULL).resolvedLocalCenter()
                .distanceTo(dynamic.headAnchorLocal())<1.0e-8,
            "dynamic server pose must publish its post-spring head anchor through AnatomyPose");

        BodyPose.Simulation jawSimulation=new BodyPose.Simulation();
        BodyPose jawRest=jawSimulation.advance(frame,Hunter.TALL,
            net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose jawOpen=jawRest;
        for(int i=0;i<20;i++){
            jawOpen=jawSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.ROARING);
        }
        require(jawOpen.jawHinge()>jawRest.jawHinge()&&jawOpen.jawHinge()<=1.12,
            "the server jaw spring must open for a roar while remaining within hinge limits");
        require(jawOpen.anatomy().region(AnatomyRegion.JAW).isPresent(),
            "the dynamic jaw spring must feed the shared anatomical snapshot");
    }

    private static void checkBodyFrames(){
        net.minecraft.world.phys.Vec3 origin=new net.minecraft.world.phys.Vec3(12.25,-18.5,7.75);
        double[] yaws={-180,-90,0,90,180,37.5};
        int[] aims={-1,0,1};
        for(net.minecraft.core.Direction side:net.minecraft.core.Direction.values()){
            for(double yaw:yaws)for(int aim:aims){
                BodyFrame frame=BodyFrame.of(origin,side,(float)yaw,aim);
                net.minecraft.world.phys.Vec3 right=frame.right();
                net.minecraft.world.phys.Vec3 up=frame.up();
                net.minecraft.world.phys.Vec3 forward=frame.forward();
                require(Math.abs(right.lengthSqr()-1)<1.0e-9,"body-frame right axis must be unit");
                require(Math.abs(up.lengthSqr()-1)<1.0e-9,"body-frame up axis must be unit");
                require(Math.abs(forward.lengthSqr()-1)<1.0e-9,"body-frame forward axis must be unit");
                require(Math.abs(right.dot(up))<1.0e-9,"body-frame right/up orthogonality");
                require(Math.abs(right.dot(forward))<1.0e-9,"body-frame right/forward orthogonality");
                require(Math.abs(up.dot(forward))<1.0e-9,"body-frame up/forward orthogonality");

                net.minecraft.world.phys.Vec3 local=new net.minecraft.world.phys.Vec3(.37,-1.125,2.4);
                net.minecraft.world.phys.Vec3 roundTrip=frame.toLocal(frame.toWorld(local));
                require(roundTrip.distanceToSqr(local)<1.0e-18,"body-frame local/world round trip");

                org.joml.Quaternionf rotation=frame.rotation();
                org.joml.Vector3f x=rotation.transform(new org.joml.Vector3f(1,0,0));
                org.joml.Vector3f y=rotation.transform(new org.joml.Vector3f(0,1,0));
                org.joml.Vector3f z=rotation.transform(new org.joml.Vector3f(0,0,1));
                require(new net.minecraft.world.phys.Vec3(x.x,x.y,x.z).distanceToSqr(right)<1.0e-6,
                    "body-frame quaternion must map local X to lateral axis");
                require(new net.minecraft.world.phys.Vec3(y.x,y.y,y.z).distanceToSqr(up)<1.0e-6,
                    "body-frame quaternion must map local Y to support normal");
                require(new net.minecraft.world.phys.Vec3(z.x,z.y,z.z).distanceToSqr(forward)<1.0e-6,
                    "body-frame quaternion must map local Z to forward axis");
            }
        }
    }

    private static void checkBodyFrameRebasing(){
        net.minecraft.world.phys.Vec3 origin=new net.minecraft.world.phys.Vec3(4,28,-11);
        net.minecraft.core.Direction[] sides={
            net.minecraft.core.Direction.DOWN,
            net.minecraft.core.Direction.NORTH,
            net.minecraft.core.Direction.UP
        };
        net.minecraft.world.phys.Vec3[] vectors={
            new net.minecraft.world.phys.Vec3(.21,-.13,.17),
            new net.minecraft.world.phys.Vec3(-.08,.24,-.11),
            new net.minecraft.world.phys.Vec3(.04,.03,.19)
        };
        for(net.minecraft.core.Direction from:sides){
            BodyFrame previous=BodyFrame.of(origin,from,31,0);
            for(net.minecraft.core.Direction to:sides){
                BodyFrame next=BodyFrame.of(origin,to,-17,0);
                for(net.minecraft.world.phys.Vec3 local:vectors){
                    net.minecraft.world.phys.Vec3 worldBefore=previous.vectorToWorld(local);
                    net.minecraft.world.phys.Vec3 rebased=previous.rebaseVectorTo(next,local);
                    net.minecraft.world.phys.Vec3 worldAfter=next.vectorToWorld(rebased);
                    require(worldAfter.distanceToSqr(worldBefore)<1.0e-18,
                        "support-frame rebase must preserve world-space displacement");
                    require(Math.abs(rebased.lengthSqr()-local.lengthSqr())<1.0e-12,
                        "support-frame rebase must preserve spring vector magnitude");
                }
            }
        }

        BodyFrame floor=BodyFrame.of(origin,net.minecraft.core.Direction.DOWN,0,0);
        BodyFrame wall=BodyFrame.of(origin,net.minecraft.core.Direction.EAST,0,0);
        BodyPose.Simulation simulation=new BodyPose.Simulation();
        BodyPose floorPose=BodyPose.rest(floor,Hunter.TALL);
        for(int tick=0;tick<20;tick++){
            floorPose=simulation.advance(floor,Hunter.TALL,
                new net.minecraft.world.phys.Vec3(.12,0,.18),0,0,Hunter.IDLE);
        }
        BodyPose wallPose=simulation.advance(wall,Hunter.TALL,
            net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose wallRest=BodyPose.rest(wall,Hunter.TALL);
        net.minecraft.world.phys.Vec3 floorOffset=floorPose.head().localCenter()
            .subtract(BodyPose.rest(floor,Hunter.TALL).head().localCenter());
        net.minecraft.world.phys.Vec3 wallOffset=wallPose.head().localCenter()
            .subtract(wallRest.head().localCenter());
        net.minecraft.world.phys.Vec3 floorWorld=floor.vectorToWorld(floorOffset);
        net.minecraft.world.phys.Vec3 wallWorld=wall.vectorToWorld(wallOffset);
        require(floorWorld.distanceToSqr(wallWorld)<.08,
            "head spring must remain continuous through floor-to-wall support transition");
        require(Double.isFinite(wallPose.head().localCenter().x)&&
            Double.isFinite(wallPose.head().localCenter().y)&&
            Double.isFinite(wallPose.head().localCenter().z),
            "support-frame transition must keep articulated pose finite");
    }

    private static void checkAnatomyGeometry(){
        require(AnatomyGeometry.all().size()==24,
            "the common anatomy catalogue must retain every major mesh, decorative plane and exact eye quad");
        require(AnatomyGeometry.EYE.widthTexels()==.5&&
                AnatomyGeometry.EYE.heightTexels()==.5&&AnatomyGeometry.EYE.depthTexels()==0,
            "the exact eye quad must preserve its sub-texel dimensions without rounding");
        for(AnatomyGeometry.Shape shape:AnatomyGeometry.all()){
            require(shape.widthTexels()>0&&shape.heightTexels()>0&&shape.depthTexels()>=0,
                "anatomy mesh dimensions must remain non-negative on the 12-pixel grid");
            require(Math.abs(shape.width()-shape.widthTexels()/12.0)<1.0e-8&&
                    Math.abs(shape.height()-shape.heightTexels()/12.0)<1.0e-8&&
                    Math.abs(shape.depth()-shape.depthTexels()/12.0)<1.0e-8,
                "shared anatomy dimensions must preserve exact texel-to-block conversion");
        }
        require(AnatomyGeometry.HEAD.widthTexels()==8&&AnatomyGeometry.HEAD.heightTexels()==6&&
                AnatomyGeometry.HEAD.depthTexels()==8,
            "head geometry must retain its authored 8x6x8 texel dimensions");
        require(AnatomyGeometry.THIGH.heightTexels()==13&&AnatomyGeometry.SHIN.heightTexels()==14,
            "thigh and shin mesh lengths must remain distinct");
        require(AnatomyGeometry.PALM.widthTexels()==4&&AnatomyGeometry.FOOT.depthTexels()==5,
            "hand and foot geometry must retain their own mesh footprints");
        require(AnatomyGeometry.FRINGE.depthTexels()==0&&AnatomyGeometry.CLAW.depthTexels()==0,
            "decorative planes must remain zero-depth instead of gaining fake volume");
        Rig.Box palmBox=new Rig.Box(AnatomyGeometry.PALM,new org.joml.Matrix4f(),
            AnatomyGeometry.PALM.width(),AnatomyGeometry.PALM.depth(),AnatomyGeometry.PALM.height());
        require(Math.abs(palmBox.width()-AnatomyGeometry.PALM.width())<1.0e-6&&
                Math.abs(palmBox.height()-AnatomyGeometry.PALM.depth())<1.0e-6&&
                Math.abs(palmBox.depth()-AnatomyGeometry.PALM.height())<1.0e-6,
            "the palm's wrist-frame axis permutation must survive Rig.Box clearance sizing");
        Rig.Box jawBox=new Rig.Box(AnatomyGeometry.JAW,new org.joml.Matrix4f(),
            AnatomyGeometry.JAW.width()+.004,AnatomyGeometry.JAW.height()+2*AnatomyGeometry.TEXEL,
            AnatomyGeometry.JAW.depth()+.004);
        require(jawBox.width()>AnatomyGeometry.JAW.width()&&
                jawBox.height()>AnatomyGeometry.JAW.height()&&
                jawBox.depth()>AnatomyGeometry.JAW.depth(),
            "custom protected jaw extents must survive the shared box / clearance hand-off");
    }

    private static void checkBodyPoseRestAnchors(){
        net.minecraft.world.phys.Vec3 origin=new net.minecraft.world.phys.Vec3(-32,18,71);
        for(net.minecraft.core.Direction side:net.minecraft.core.Direction.values()){
            BodyFrame frame=BodyFrame.of(origin,side,37.5f,0);
            for(int posture=Hunter.TALL;posture<=Hunter.LOOM;posture++){
                BodyPose pose=BodyPose.rest(frame,posture);
                net.minecraft.world.phys.Vec3 torso=pose.torsoWorld();
                net.minecraft.world.phys.Vec3 neck=pose.neckWorld();
                net.minecraft.world.phys.Vec3 head=pose.headWorld();
                double torsoToNeck=torso.distanceTo(neck);
                double neckToHead=neck.distanceTo(head);
                require(torsoToNeck>.1&&torsoToNeck<1.5,"body-pose torso/neck anchor distance");
                require(neckToHead>.1&&neckToHead<1.0,"body-pose neck/head anchor distance");
                require(pose.torsoBounds().contains(torso),"torso bounds contain their anchor");
                require(pose.neckBounds().contains(neck),"neck bounds contain their anchor");
                require(pose.headBounds().contains(head),"head bounds contain their anchor");
                require(pose.torso().localRotation().lengthSqr()==0&&
                    pose.neck().localRotation().lengthSqr()==0&&pose.head().localRotation().lengthSqr()==0,
                    "rest segment orientations must be neutral");
                require(Math.abs(pose.headBounds().getXsize()-.78)<1.0e-9,"head broad-phase width");
            }
        }
    }

    private static void checkBodyPoseArticulatedTransforms(){
        BodyFrame frame=BodyFrame.of(
            net.minecraft.world.phys.Vec3.ZERO,net.minecraft.core.Direction.DOWN,0,0);
        net.minecraft.world.phys.Vec3 torso=new net.minecraft.world.phys.Vec3(0,1.49,-.22);
        net.minecraft.world.phys.Vec3 neck=new net.minecraft.world.phys.Vec3(0,2.18,.178);
        net.minecraft.world.phys.Vec3 head=new net.minecraft.world.phys.Vec3(0,2.447,.532);
        net.minecraft.world.phys.Vec3 torsoRotation=new net.minecraft.world.phys.Vec3(.35,.18,.11);
        net.minecraft.world.phys.Vec3 neckRotation=new net.minecraft.world.phys.Vec3(.08,.42,-.07);
        BodyPose pose=BodyPose.fromLocal(frame,torso,neck,head,
            torsoRotation,neckRotation,net.minecraft.world.phys.Vec3.ZERO);

        net.minecraft.world.phys.Vec3 expectedNeck=BodyPose.rotateAround(
            torso,neck,BodyPose.orientation(torsoRotation));
        net.minecraft.world.phys.Vec3 headAfterTorso=BodyPose.rotateAround(
            torso,head,BodyPose.orientation(torsoRotation));
        net.minecraft.world.phys.Vec3 expectedHead=BodyPose.rotateAround(
            expectedNeck,headAfterTorso,BodyPose.orientation(neckRotation));
        require(pose.neckAnchorLocal().distanceTo(expectedNeck)<1.0e-6,
            "authoritative neck anchor must rotate around the torso pivot first");
        require(pose.headAnchorLocal().distanceTo(expectedHead)<1.0e-6,
            "authoritative head anchor must rotate around the transformed neck pivot");
        AnatomyPose articulatedAnatomy=pose.anatomy();
        AnatomyPose.PartPose articulatedSkull=articulatedAnatomy.require(AnatomyRegion.SKULL);
        require(articulatedSkull.resolvedLocalCenter().distanceTo(expectedHead)<1.0e-9&&
                articulatedSkull.worldCenter().distanceTo(frame.toWorld(expectedHead))<1.0e-9,
            "the skull hitbox centre must use the exact composed parent-joint anchor of the rendered skull");
        require(pose.neckWorld().distanceTo(frame.toWorld(expectedNeck))<1.0e-6&&
                pose.headWorld().distanceTo(frame.toWorld(expectedHead))<1.0e-6,
            "multipart world centers must use the composed root-relative joint transforms");

        require(Math.abs(pose.torsoWorld().distanceTo(pose.neckWorld())-
                torso.distanceTo(neck))<1.0e-6,
            "torso-to-neck rotation must preserve the joint-to-anchor distance");
        require(Math.abs(pose.neckWorld().distanceTo(pose.headWorld())-
                neck.distanceTo(head))<1.0e-6,
            "neck-to-head rotation must preserve the joint-to-anchor distance");
        require(pose.neckBounds().contains(pose.neckWorld())&&
                pose.headBounds().contains(pose.headWorld()),
            "articulated hit-region bounds must contain their transformed centers");
        require(pose.neckWorld().distanceTo(frame.toWorld(neck))>.05&&
                pose.headWorld().distanceTo(frame.toWorld(head))>.05,
            "non-neutral parent rotations must move the multipart region centers");
    }

    private static void checkBodyPoseRendererOffsets(){
        BodyFrame frame=BodyFrame.of(net.minecraft.world.phys.Vec3.ZERO,
            net.minecraft.core.Direction.DOWN,0,0);
        BodyPose rest=BodyPose.rest(frame,Hunter.TALL);
        net.minecraft.world.phys.Vec3 torso=rest.torso().localCenter()
            .add(.11,-.06,.09);
        net.minecraft.world.phys.Vec3 neck=rest.neck().localCenter()
            .add(-.08,.12,.14);
        net.minecraft.world.phys.Vec3 head=rest.head().localCenter()
            .add(.04,-.09,.20);
        BodyPose tracked=BodyPose.fromLocal(frame,torso,neck,head,
            new net.minecraft.world.phys.Vec3(.35,.18,.11),
            new net.minecraft.world.phys.Vec3(.08,.42,-.07),
            new net.minecraft.world.phys.Vec3(-.03,.06,.02));
        BodyPose.LocalDisplacement offset=tracked.localDisplacementFrom(rest);
        require(offset.torso().distanceTo(torso.subtract(rest.torso().localCenter()))<1.0e-9,
            "renderer torso translation must remain in the root-local joint frame");
        require(offset.neck().distanceTo(neck.subtract(rest.neck().localCenter()))<1.0e-9,
            "renderer neck translation must not include the parent's already-solved rotation");
        require(offset.head().distanceTo(head.subtract(rest.head().localCenter()))<1.0e-9,
            "renderer head translation must remain local until the parent chain is applied");
        net.minecraft.world.phys.Vec3 transformedNeckDelta=tracked.neckAnchorLocal()
            .subtract(rest.neckAnchorLocal());
        require(transformedNeckDelta.distanceTo(offset.neck())>.01,
            "parent-rotated anchor deltas must not be reused as pre-rotation renderer offsets");

        org.joml.Quaternionf torsoOrientation=tracked.torso().localOrientation();
        org.joml.Quaternionf neckOrientation=tracked.neck().localOrientation();
        net.minecraft.world.phys.Vec3 renderedNeck=BodyPose.rotateAround(
            torso,neck,torsoOrientation);
        net.minecraft.world.phys.Vec3 parentRotatedHead=BodyPose.rotateOffsetFrom(
            renderedNeck,renderedNeck.add(head.subtract(neck)),torsoOrientation);
        net.minecraft.world.phys.Vec3 expectedHead=BodyPose.rotateAround(
            renderedNeck,parentRotatedHead,neckOrientation);
        net.minecraft.world.phys.Vec3 legacyDoubleApplied=BodyPose.rotateAround(
            torso,renderedNeck.add(head.subtract(neck)),torsoOrientation);
        require(parentRotatedHead.distanceTo(renderedNeck)>.05&&
                expectedHead.distanceTo(legacyDoubleApplied)>.005,
            "The regression pose must distinguish a single parent rotation from rotating the already-transformed neck twice");
        org.joml.Quaternionf expectedOrientation=BodyPose.composeHeadOrientation(
            tracked.torso().localOrientation(),tracked.neck().localOrientation(),
            tracked.head().localOrientation());
        org.joml.Quaternionf anatomyOrientation=tracked.anatomy()
            .require(AnatomyRegion.SKULL).localOrientation();
        require(Math.abs(Math.abs(expectedOrientation.dot(anatomyOrientation))-1)<1.0e-5,
            "The rendered head and skull hitbox must share the same torso-neck-head orientation chain");

        double aimYaw=.73,aimPitch=-.31,aimRoll=.12;
        BodyPose aimed=tracked.withHeadAim(aimYaw,aimPitch,aimRoll);
        org.joml.Quaternionf expectedAim=new org.joml.Quaternionf(torsoOrientation)
            .mul(neckOrientation).mul(tracked.head().localOrientation())
            .rotateY((float)aimYaw).rotateX((float)aimPitch).rotateZ((float)aimRoll).normalize();
        org.joml.Quaternionf aimedAnatomy=aimed.anatomy()
            .require(AnatomyRegion.SKULL).localOrientation();
        require(Math.abs(Math.abs(expectedAim.dot(aimedAnatomy))-1)<1.0e-5,
            "Server head yaw, pitch and roll must be part of the same orientation used by the skull hitbox.");
        AnatomyPose.PartPose aimedSkull=aimed.anatomy().require(AnatomyRegion.SKULL);
        require(aimedSkull.resolvedLocalCenter().distanceTo(aimed.headAnchorLocal())<1.0e-9&&
                aimedSkull.worldCenter().distanceTo(frame.toWorld(aimed.headAnchorLocal()))<1.0e-9,
            "the aimed skull hitbox must remain at the exact rendered skull anchor after parent rotations");

        Vec3 suspension=new Vec3(.04,.13,-.08);
        BodyPose suspended=aimed.withHeadCenter(aimed.head().localCenter().add(suspension));
        Vec3 expectedHeadAnchorShift=suspended.headAnchorLocal()
            .subtract(aimed.headAnchorLocal());
        require(suspended.head().localCenter().distanceTo(
                aimed.head().localCenter().add(suspension))<1.0e-9&&
                suspended.anatomy().require(AnatomyRegion.SKULL).worldCenter().distanceTo(
                    aimed.anatomy().require(AnatomyRegion.SKULL).worldCenter().add(
                        frame.vectorToWorld(expectedHeadAnchorShift)))<1.0e-6,
            "Server head suspension must move the rendered skull and its hitbox through the same parent-joint transforms");
        BodyPose.ArticulatedAnchors anchors=suspended.articulatedAnchors();
        AnatomyPose resolved=suspended.anatomy();
        require(resolved.require(AnatomyRegion.WAIST).resolvedLocalCenter().distanceTo(
                    anchors.torso().lerp(anchors.spine(),.5))<1.0e-9&&
                resolved.require(AnatomyRegion.TORSO).resolvedLocalCenter().distanceTo(
                    anchors.spine().lerp(anchors.neck(),.5))<1.0e-9&&
                resolved.require(AnatomyRegion.NECK).resolvedLocalCenter().distanceTo(
                    anchors.neck().lerp(anchors.head(),.5))<1.0e-9,
            "Waist, torso and neck render links must use the same resolved endpoints as their hitboxes");
    }

    private static void checkGapFootfallKinematics(){
        BodyFrame frame=BodyFrame.of(Vec3.ZERO,net.minecraft.core.Direction.DOWN,0,0);
        BodyPose normal=new BodyPose.Simulation().advance(frame,Hunter.TALL,Vec3.ZERO,
            0,0,Hunter.IDLE,BodySupport.Sample.fromMask(0),1);
        BodyPose stepping=new BodyPose.Simulation().advance(frame,Hunter.TALL,Vec3.ZERO,
            0,0,Hunter.IDLE,BodySupport.Sample.fromMask(0),1,-1,
            new Vec3(0,0,1),1.0);
        Vec3 normalLeft=normal.appendages().get(AnatomyRegion.LEFT_FOOT).resolvedLocalCenter();
        Vec3 steppingLeft=stepping.appendages().get(AnatomyRegion.LEFT_FOOT).resolvedLocalCenter();
        Vec3 normalRight=normal.appendages().get(AnatomyRegion.RIGHT_FOOT).resolvedLocalCenter();
        Vec3 steppingRight=stepping.appendages().get(AnatomyRegion.RIGHT_FOOT).resolvedLocalCenter();
        require(steppingLeft.z>normalLeft.z+.25&&steppingLeft.y>normalLeft.y+.08,
            "A one-block gap must lift and advance the trailing leg toward the landing support.");
        require(steppingRight.distanceTo(normalRight)<.02,
            "A one-block gap must move one leg while the other remains the supporting leg.");
    }

    private static void checkDynamicAnatomyRegistry(){
        BodyFrame frame=BodyFrame.of(Vec3.ZERO,net.minecraft.core.Direction.DOWN,0,0);
        AnatomyPose base=BodyPose.rest(frame,Hunter.TALL).anatomy();
        AnatomyPartRegistry registry=new AnatomyPartRegistry();
        AnatomyGeometry.Shape shape=new AnatomyGeometry.Shape(2,2,2);
        registry.register(new AnatomyPartRegistry.Definition("addon_root","skull",shape,
            new Vec3(4,0,0),new org.joml.Quaternionf(),true,true,0,0));
        registry.register(new AnatomyPartRegistry.Definition("addon_child","addon_root",shape,
            new Vec3(0,1,0),new org.joml.Quaternionf(),true,false,8,0));
        registry.register(new AnatomyPartRegistry.Definition("addon_mouth_detail","mouth",shape,
            new Vec3(.25,0,0),new org.joml.Quaternionf(),true,true,16,0));
        boolean reservedIdRejected=false;
        try{
            new AnatomyPartRegistry.Definition("mouth","skull",shape,Vec3.ZERO,
                new org.joml.Quaternionf(),true,false,24,0);
        }catch(IllegalArgumentException expected){
            reservedIdRejected=true;
        }
        require(reservedIdRejected,
            "Runtime anatomy must not reuse an ID owned by the canonical model catalogue.");
        boolean softLimbColliderRejected=false;
        try{
            registry.register(new AnatomyPartRegistry.Definition("illegal_foot_collider","left_foot",shape,
                Vec3.ZERO,new org.joml.Quaternionf(),true,true,24,0));
        }catch(IllegalArgumentException expected){
            softLimbColliderRejected=true;
        }
        require(softLimbColliderRejected,
            "A world-collidable runtime detail must not be attached beneath a soft limb.");
        AnatomyPose extended=base.withProceduralParts(registry);
        AnatomyPose.DynamicPartPose root=extended.proceduralPart("addon_root").orElseThrow();
        AnatomyPose.DynamicPartPose child=extended.proceduralPart("addon_child").orElseThrow();
        AnatomyPose.DynamicPartPose mouthDetail=extended.proceduralPart("addon_mouth_detail").orElseThrow();
        AnatomyPose.DynamicPartPose mouth=extended.modelPart("mouth").orElseThrow();
        require(extended.proceduralPartCount()==3,
            "Each procedural mesh component must receive an independent pose and hitbox.");
        Vec3 expectedMouthChild=mouth.resolvedLocalCenter().add(
            AnatomyMeshCatalog.rotate(mouth.localOrientation(),new Vec3(.25,0,0)));
        require(mouthDetail.resolvedLocalCenter().distanceTo(expectedMouthChild)<1.0e-6,
            "A runtime detail parented to built-in mouth geometry must inherit its solved transform.");
        require(mouthDetail.worldCollidable(),
            "A runtime child of built-in face geometry may opt into head collision beneath the skull.");
        require(!extended.headPathClear(Vec3.ZERO,java.util.List.of(root.worldBounds())),
            "A world-collidable procedural head component must participate in exact head world collision.");
        boolean rejectedBodyCollision=false;
        try{
            registry.register(new AnatomyPartRegistry.Definition("illegal_body_collider","torso",shape,
                Vec3.ZERO,new org.joml.Quaternionf(),true,true,16,0));
        }catch(IllegalArgumentException expected){
            rejectedBodyCollision=true;
        }
        require(rejectedBodyCollision&&registry.get("illegal_body_collider")==null,
            "A procedural torso collider must be rejected instead of obstructing locomotion.");
        require(child.worldCenter().distanceTo(root.worldCenter().add(0,1,0))<1.0e-6,
            "Nested procedural components must compose their parent transform and local offset.");
        Vec3 direction=frame.right();
        AnatomyPose.RayHit hit=extended.rayPick(
            child.worldCenter().subtract(direction),child.worldCenter().add(direction)).orElseThrow();
        require("addon_child".equals(hit.partId()),
            "Anatomical ray-picking must return the stable ID of a dynamically registered part.");
        AnatomyPartRegistry restored=AnatomyPartRegistry.decode(registry.encode());
        require(restored.size()==3&&restored.get("addon_child")!=null&&
                restored.get("addon_mouth_detail")!=null,
            "The procedural registry must retain runtime IDs and canonical parent references after save/load.");
        require(registry.remove("addon_root")&&registry.size()==1,
            "Removing a procedural parent must remove its runtime descendants without deleting canonical parents.");
        require(registry.remove("addon_mouth_detail")&&registry.size()==0,
            "A runtime child of a canonical part must be independently removable.");
        require(base.withProceduralParts(registry).proceduralPartCount()==0,
            "A removed part must not remain in the next solved anatomy snapshot.");
    }

    private static void checkUnifiedAnatomyPartGraph(){
        BodyFrame frame=BodyFrame.of(Vec3.ZERO,net.minecraft.core.Direction.DOWN,0,0);
        AnatomyPose base=BodyPose.rest(frame,Hunter.TALL).anatomy();
        AnatomyPartRegistry registry=new AnatomyPartRegistry();
        AnatomyGeometry.Shape shape=new AnatomyGeometry.Shape(2,2,2);
        registry.register(new AnatomyPartRegistry.Definition("graph_head_detail","skull",shape,
            new Vec3(3,0,0),new org.joml.Quaternionf(),true,true,0,0));
        registry.register(new AnatomyPartRegistry.Definition("graph_nested_detail","graph_head_detail",shape,
            new Vec3(0,1,0),new org.joml.Quaternionf(),true,false,8,0));
        AnatomyPose graph=base.withProceduralParts(registry);
        java.util.Map<String,AnatomyPose.PartTransform> indexed=new java.util.LinkedHashMap<>();
        for(AnatomyPose.PartTransform part:graph.parts()){
            require(part.geometry()!=null&&part.worldCenter()!=null&&part.worldOrientation()!=null,
                "Every rendered model part must enter the unified pose graph with geometry and transform: "+part.id());
            require(indexed.putIfAbsent(part.id(),part)==null,
                "A model-part ID must be unique across primary, built-in, and runtime anatomy: "+part.id());
            require(part.parentId()!=null&&!part.parentId().isBlank(),
                "Every model part must expose its parent in the unified graph: "+part.id());
        }
        for(AnatomyPose.PartTransform part:graph.parts()){
            if(!AnatomyPartRegistry.ROOT.equals(part.parentId()))
                require(indexed.containsKey(part.parentId()),
                    "Every parent reference must resolve in the same solved graph: "+part.id()+" -> "+part.parentId());
        }
        require(graph.parts().size()==48,
            "The solved graph must merge 19 primary regions, 15 face meshes, 12 claws, and two runtime details.");
        java.util.Set<String> canonicalIds=new java.util.LinkedHashSet<>();
        for(AnatomyModelCatalog.Definition definition:AnatomyModelCatalog.definitions()){
            require(canonicalIds.add(definition.id()),
                "The canonical model catalogue must not publish duplicate identities: "+definition.id());
            AnatomyPose.PartTransform resolved=graph.part(definition.id()).orElse(null);
            require(resolved!=null,
                "Every canonical rendered model part must appear in the authoritative pose graph: "+definition.id());
            require(definition.parentId().equals(resolved.parentId())&&
                    definition.geometry().equals(resolved.geometry())&&
                    definition.hittable()==resolved.hittable()&&
                    definition.worldCollidable()==resolved.worldCollidable(),
                "The solved graph must preserve the canonical parent, exact geometry and hit/collision policy: "+
                    definition.id());
        }
        require(canonicalIds.size()==46,
            "The canonical graph must contain nineteen primary regions, fifteen face meshes and twelve claws.");
        for(AnatomyPartRegistry.Definition definition:registry.definitions().values()){
            AnatomyPose.PartTransform resolved=graph.part(definition.id()).orElse(null);
            require(resolved!=null&&definition.parentId().equals(resolved.parentId())&&
                    definition.geometry().equals(resolved.geometry())&&
                    definition.hittable()==resolved.hittable()&&
                    definition.worldCollidable()==resolved.worldCollidable(),
                "Runtime geometry and collision policy must survive insertion into the unified pose graph: "+
                    definition.id());
        }
        require(graph.collisionPartCount()==graph.parts().size(),
            "All graph nodes must use the common broad-phase anatomy bounds.");

        long solidCount=graph.parts().stream().filter(AnatomyPose.PartTransform::worldCollidable).count();
        require(solidCount==5,
            "Only the four head regions and the registered skull descendant may block world movement.");
        require(!graph.part("torso").orElseThrow().worldCollidable()&&
                !graph.part("left_foot").orElseThrow().worldCollidable()&&
                !graph.part("left_foot_claw_center").orElseThrow().worldCollidable(),
            "Torso, feet, and claw meshes must remain soft despite being valid anatomical parts.");

        AnatomyPose moved=base.translated(new Vec3(.5,0,.25));
        require(base.sweptBounds(moved).isPresent()&&base.sweptHeadBounds(moved).isPresent(),
            "General and head-only sweeps must query the same model-part graph.");
        require(base.sweptHeadBounds(moved).orElseThrow().getXsize()<=
                base.sweptBounds(moved).orElseThrow().getXsize()+1.0e-9,
            "Head-only broad-phase bounds must remain contained by full-anatomy bounds.");
        require(graph.parts()==graph.parts()&&
                graph.part("graph_head_detail").orElseThrow()==graph.part("graph_head_detail").orElseThrow(),
            "The immutable model-part graph and ID index must be cached once per pose snapshot.");
        AnatomyPose.PartTransform firstPoseHead=graph.part("graph_head_detail").orElseThrow();
        require(base.sweptHeadIntersects(graph,firstPoseHead.worldBounds()),
            "A new hard head part must be checked at its first authoritative pose.");
        require(base.sweptIntersects(graph,graph.part("graph_nested_detail").orElseThrow().worldBounds()),
            "The general anatomy sweep must include parts added only in the destination pose.");
        Vec3 nestedCenter=graph.part("graph_nested_detail").orElseThrow().worldCenter();
        AnatomyPose.RayHit hit=graph.rayPick(nestedCenter.add(-1,0,0),nestedCenter.add(1,0,0)).orElseThrow();
        require("graph_nested_detail".equals(hit.partId()),
            "Unified ray selection must resolve the nearest nested runtime model part.");
    }

    private static void checkBodyPoseSimulation(){
        net.minecraft.world.phys.Vec3 origin=new net.minecraft.world.phys.Vec3(0,64,0);
        BodyFrame frame=BodyFrame.of(origin,net.minecraft.core.Direction.DOWN,0,0);
        BodyPose base=BodyPose.rest(frame,Hunter.TALL);
        BodyPose.Simulation simulation=new BodyPose.Simulation();
        BodyPose moving=simulation.advance(frame,Hunter.TALL,
            new net.minecraft.world.phys.Vec3(.12,0,.28),42,0,Hunter.LEAP);
        require(moving.head().localCenter().distanceTo(base.head().localCenter())>.001,
            "head pose must respond to server movement / look input");
        require(moving.neck().localCenter().distanceTo(base.neck().localCenter())>.001,
            "neck pose must follow head motion");
        require(moving.torso().localCenter().distanceTo(base.torso().localCenter())>.001,
            "torso pose must respond to locomotion");

        BodyPose recovered=moving;
        for(int tick=0;tick<100;tick++){
            recovered=simulation.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
            require(Double.isFinite(recovered.head().localCenter().x)&&
                Double.isFinite(recovered.head().localCenter().y)&&
                Double.isFinite(recovered.head().localCenter().z),
                "body-pose spring must remain finite");
        }
        require(recovered.head().localCenter().distanceTo(base.head().localCenter())<.02,
            "head pose must return close to its rest anchor");
        require(recovered.neck().localCenter().distanceTo(base.neck().localCenter())<.02,
            "neck pose must return close to its rest anchor");
        require(recovered.torso().localCenter().distanceTo(base.torso().localCenter())<.02,
            "torso pose must return close to its rest anchor");

        BodyPose.Simulation gaitSimulation=new BodyPose.Simulation();
        double minimumGaitZ=Double.POSITIVE_INFINITY,maximumGaitZ=Double.NEGATIVE_INFINITY;
        for(int tick=0;tick<24;tick++){
            BodyPose gait=gaitSimulation.advance(frame,Hunter.TALL,
                new net.minecraft.world.phys.Vec3(0,0,.24),0,0,Hunter.IDLE);
            double offset=gait.torso().localCenter().z-base.torso().localCenter().z;
            minimumGaitZ=Math.min(minimumGaitZ,offset);
            maximumGaitZ=Math.max(maximumGaitZ,offset);
        }
        require(maximumGaitZ-minimumGaitZ>.012,
            "server body pose must carry a continuous gait phase during repeated movement");

        BodyPose.Simulation turnSimulation=new BodyPose.Simulation();
        turnSimulation.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose turned=base;
        for(int tick=0;tick<4;tick++){
            turned=turnSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,15,70,Hunter.IDLE);
        }
        require(Math.abs(turned.neck().localCenter().x-base.neck().localCenter().x)>.005,
            "neck pose must respond to body turning inertia");
        require(Math.abs(turned.head().localCenter().x-base.head().localCenter().x)>.02,
            "head pose must respond to independent head and body turning");

        BodyPose.Simulation headChainSimulation=new BodyPose.Simulation();
        headChainSimulation.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose headChain=base;
        double maxHeadAngle=0,maxNeckAngle=0,maxTorsoAngle=0;
        for(int tick=0;tick<18;tick++){
            headChain=headChainSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,55,0,Hunter.IDLE);
            maxHeadAngle=Math.max(maxHeadAngle,headChain.head().localRotation().length());
            maxNeckAngle=Math.max(maxNeckAngle,headChain.neck().localRotation().length());
            maxTorsoAngle=Math.max(maxTorsoAngle,headChain.torso().localRotation().length());
        }
        double headChainHead=Math.abs(headChain.head().localCenter().x-base.head().localCenter().x);
        double headChainNeck=Math.abs(headChain.neck().localCenter().x-base.neck().localCenter().x);
        double headChainTorso=Math.abs(headChain.torso().localCenter().x-base.torso().localCenter().x);
        require(headChainHead>headChainNeck&&headChainNeck>headChainTorso,
            "head translation inertia must propagate through the neck into the torso");
        require(headChainTorso>.001,
            "a sustained independent head turn must eventually load the torso");
        require(maxHeadAngle>maxNeckAngle&&maxNeckAngle>maxTorsoAngle&&maxTorsoAngle>.0001,
            "peak segment angular inertia must diminish from head to neck to heavier torso");
        require(Math.abs(headChain.head().localOrientation().lengthSquared()-1)<1.0e-5,
            "head orientation quaternion must remain normalized");
        require(Math.abs(headChain.neck().localOrientation().lengthSquared()-1)<1.0e-5,
            "neck orientation quaternion must remain normalized");
        require(Math.abs(headChain.torso().localOrientation().lengthSquared()-1)<1.0e-5,
            "torso orientation quaternion must remain normalized");

        org.joml.Quaternionf quarterTurn=BodyPose.orientation(
            new net.minecraft.world.phys.Vec3(0,Math.PI/2,0));
        net.minecraft.world.phys.Vec3 rotated=BodyPose.rotateAround(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,0,1),quarterTurn);
        require(rotated.distanceTo(new net.minecraft.world.phys.Vec3(1,0,0))<1.0e-5,
            "segment orientation must rotate a local forward offset around its joint");
        require(Math.abs(rotated.length()-1)<1.0e-5,
            "segment orientation must preserve the joint-to-anchor length");

        org.joml.Quaternionf supportRotation=new org.joml.Quaternionf().rotationX(.63f);
        org.joml.Quaternionf relativeRotation=new org.joml.Quaternionf().rotationY(-.41f);
        org.joml.Vector3f sample=new org.joml.Vector3f(.2f,.7f,-.3f);
        org.joml.Vector3f sequential=new org.joml.Vector3f(sample);
        relativeRotation.transform(sequential);
        supportRotation.transform(sequential);
        org.joml.Vector3f composed=BodyPose.combineOrientation(supportRotation,relativeRotation)
            .transform(new org.joml.Vector3f(sample));
        require(composed.distance(sequential)<1.0e-5f,
            "root-relative segment orientation must be composed before local gaze rotation");
        org.joml.Quaternionf halfTurn=BodyPose.interpolateOrientation(
            new org.joml.Quaternionf(),quarterTurn,.5);
        require(Math.abs(halfTurn.lengthSquared()-1)<1.0e-5,
            "interpolated segment orientation must remain normalized");
        org.joml.Vector3f halfForward=halfTurn.transform(new org.joml.Vector3f(0,0,1));
        require(Math.abs(halfForward.x-.7071068f)<1.0e-4&&Math.abs(halfForward.z-.7071068f)<1.0e-4,
            "segment orientation interpolation must follow the shortest quaternion arc");

        BodyPose.Simulation impactSimulation=new BodyPose.Simulation();
        impactSimulation.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose impactPose=base;
        for(int tick=0;tick<8;tick++){
            impactPose=impactSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.LAND);
        }
        require(impactPose.torso().localCenter().y<base.torso().localCenter().y-.01,
            "landing impact must compress the server-authoritative torso pose");

        BodyPose.Simulation postureSimulation=new BodyPose.Simulation();
        BodyPose tallPose=postureSimulation.advance(frame,Hunter.TALL,
            net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose lowFirstTick=postureSimulation.advance(frame,Hunter.LOW,
            net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        double largestPostureStep=Math.max(
            tallPose.torso().localCenter().distanceTo(lowFirstTick.torso().localCenter()),
            Math.max(
                tallPose.neck().localCenter().distanceTo(lowFirstTick.neck().localCenter()),
                tallPose.head().localCenter().distanceTo(lowFirstTick.head().localCenter())));
        require(largestPostureStep<=.15,
            "a posture change must not teleport any server-authoritative body anchor");

        BodyPose lowSettled=lowFirstTick;
        BodyPose lowRest=BodyPose.rest(frame,Hunter.LOW);
        for(int tick=0;tick<24;tick++){
            lowSettled=postureSimulation.advance(frame,Hunter.LOW,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        }
        require(lowSettled.torso().localCenter().distanceTo(lowRest.torso().localCenter())<.03,
            "torso posture anchor must settle into the low rest pose");
        require(lowSettled.neck().localCenter().distanceTo(lowRest.neck().localCenter())<.03,
            "neck posture anchor must settle into the low rest pose");
        require(lowSettled.head().localCenter().distanceTo(lowRest.head().localCenter())<.03,
            "head posture anchor must settle into the low rest pose");

        BodyPose.Simulation shoulderSimulation=new BodyPose.Simulation();
        BodyPose shoulderNeutral=shoulderSimulation.advance(frame,Hunter.TALL,
            net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        BodyPose shoulderPose=shoulderNeutral;
        for(int tick=0;tick<7;tick++){
            shoulderPose=shoulderSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.SHOULDER);
        }
        BodyPose.ArticulatedAnchors neutralAnchors=shoulderNeutral.articulatedAnchors();
        BodyPose.ArticulatedAnchors shoulderAnchors=shoulderPose.articulatedAnchors();
        require(BodyPose.shoulderBraceBlend(0)==0&&
                BodyPose.shoulderBraceBlend(5)>.9&&
                BodyPose.shoulderBraceBlend(10)==0,
            "The shoulder guard must have a bounded approach, full contact window, and release.");
        require(shoulderAnchors.neck().z>neutralAnchors.neck().z+.02&&
                shoulderAnchors.head().z>neutralAnchors.head().z+.035,
            "The server-authoritative shoulder action must pitch the connected neck and head forward.");
        require(shoulderPose.torso().localRotation().x>
                shoulderNeutral.torso().localRotation().x+.025,
            "The heavier torso must receive the attenuated shoulder-drive rotation.");
        require(shoulderPose.appendages().size()==12,
            "The shoulder action must continue publishing every articulated appendage.");
        for(AnatomyRegion palmRegion:new AnatomyRegion[]{
                AnatomyRegion.LEFT_PALM,AnatomyRegion.RIGHT_PALM}){
            BodyPose.MeshPose neutralPalm=shoulderNeutral.appendages().get(palmRegion);
            BodyPose.MeshPose guardedPalm=shoulderPose.appendages().get(palmRegion);
            require(neutralPalm!=null&&guardedPalm!=null&&
                    guardedPalm.resolvedLocalCenter().distanceTo(neutralPalm.resolvedLocalCenter())>.08,
                "Both hands must move into the server-authored shoulder guard: "+palmRegion.key());
        }
        double shoulderTorsoNeck=shoulderPose.torso().localCenter()
            .distanceTo(shoulderPose.neck().localCenter());
        double shoulderNeckHead=shoulderPose.neck().localCenter()
            .distanceTo(shoulderPose.head().localCenter());
        require(Math.abs(shoulderTorsoNeck-shoulderNeutral.torso().localCenter()
                    .distanceTo(shoulderNeutral.neck().localCenter()))<1.0e-6&&
                Math.abs(shoulderNeckHead-shoulderNeutral.neck().localCenter()
                    .distanceTo(shoulderNeutral.head().localCenter()))<1.0e-6,
            "The shoulder lean must preserve the authored neck and torso joint lengths.");

        BodyPose shoulderRecovered=shoulderPose;
        for(int tick=0;tick<90;tick++){
            shoulderRecovered=shoulderSimulation.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE);
        }
        BodyPose.ArticulatedAnchors recoveredAnchors=shoulderRecovered.articulatedAnchors();
        require(recoveredAnchors.neck().distanceTo(neutralAnchors.neck())<.045&&
                recoveredAnchors.head().distanceTo(neutralAnchors.head())<.06,
            "The shoulder body pose must return to its idle anchors after the impact window.");

        BodyPose.Simulation coupledSimulation=new BodyPose.Simulation();
        net.minecraft.core.Direction[] supportFaces={
            net.minecraft.core.Direction.DOWN,
            net.minecraft.core.Direction.WEST,
            net.minecraft.core.Direction.UP,
            net.minecraft.core.Direction.SOUTH
        };
        for(int tick=0;tick<96;tick++){
            net.minecraft.core.Direction supportFace=supportFaces[(tick/24)%supportFaces.length];
            BodyFrame supportFrame=BodyFrame.of(origin,supportFace,
                (tick*17)%360,tick%2==0?1:-1);
            int action=tick<24?Hunter.HAMMER:
                tick<48?Hunter.OBSTACLE_JUMP:tick<72?Hunter.LAND:Hunter.IDLE;
            net.minecraft.world.phys.Vec3 movement=new net.minecraft.world.phys.Vec3(
                Math.sin(tick*.31)*.52,0,tick<48?.34:Math.cos(tick*.23)*.28);
            int supportMask=tick%4==0?0b0011:tick%4==2?0b1100:0;
            BodyPose coupled=coupledSimulation.advance(supportFrame,Hunter.TALL,movement,
                (float)Math.sin(tick*.17)*62,(float)((tick*13)%360),action,supportMask);
            BodyPose neutral=BodyPose.rest(supportFrame,Hunter.TALL);
            double expectedTorsoNeck=neutral.torso().localCenter()
                .distanceTo(neutral.neck().localCenter());
            double expectedNeckHead=neutral.neck().localCenter()
                .distanceTo(neutral.head().localCenter());
            double actualTorsoNeck=coupled.torso().localCenter()
                .distanceTo(coupled.neck().localCenter());
            double actualNeckHead=coupled.neck().localCenter()
                .distanceTo(coupled.head().localCenter());
            require(Math.abs(actualTorsoNeck-expectedTorsoNeck)<1.0e-6&&
                    Math.abs(actualNeckHead-expectedNeckHead)<1.0e-6,
                "The coupled solver must preserve both authored joint lengths through movement, impacts and support-face changes; tick="+
                    tick+" support="+supportFace+" torsoNeck="+actualTorsoNeck+"/"+expectedTorsoNeck+
                    " neckHead="+actualNeckHead+"/"+expectedNeckHead);
            require(Math.abs(coupled.torso().localOrientation().lengthSquared()-1)<1.0e-5&&
                    Math.abs(coupled.neck().localOrientation().lengthSquared()-1)<1.0e-5&&
                    Math.abs(coupled.head().localOrientation().lengthSquared()-1)<1.0e-5,
                "Coupled positional projection must not corrupt the independently solved joint orientations.");
        }
        BodyPose.Simulation boundedSimulation=new BodyPose.Simulation();
        for(int tick=0;tick<80;tick++){
            BodyPose stressed=boundedSimulation.advance(frame,Hunter.TALL,
                new net.minecraft.world.phys.Vec3(.75,0,.75),85,170,Hunter.MAUL);
            BodyPose rest=BodyPose.rest(frame,Hunter.TALL);
            require(stressed.head().localCenter().distanceTo(rest.head().localCenter())<.33,
                "head spring displacement must remain bounded");
            require(stressed.neck().localCenter().distanceTo(rest.neck().localCenter())<.23,
                "neck spring displacement must remain bounded");
            require(stressed.torso().localCenter().distanceTo(rest.torso().localCenter())<.15,
                "torso spring displacement must remain bounded");
            require(stressed.head().localRotation().length()<.31,
                "head segment orientation must remain bounded");
            require(stressed.neck().localRotation().length()<.22,
                "neck segment orientation must remain bounded");
            require(stressed.torso().localRotation().length()<.14,
                "torso segment orientation must remain bounded");
        }
    }


    private static void checkHeadSearchMemory(){
        HeadSearch search=new HeadSearch();
        require(Math.abs(search.yaw(0))<1.0e-9,
            "head search without a perceived target starts from a neutral bearing");
        search.remember(1.25f,.30f);
        double heldYaw=search.yaw(0);
        double heldPitch=search.pitch(0);
        require(heldYaw>1.10&&heldPitch>.24,
            "losing a target must retain most of the last head bearing instead of resetting it");
        require(search.yaw(-.55f)<heldYaw&&search.yaw(.55f)>heldYaw,
            "independent head search must sweep around the remembered bearing");
        require(search.pitch(-.4f)<heldPitch&&search.pitch(.4f)>heldPitch,
            "vertical search must also remain centred on the remembered look direction");
        require(Math.abs(search.yaw(20))<=2.0943952+1.0e-6&&
                Math.abs(search.pitch(-20))<=.72+1.0e-6,
            "remembered head search must remain within anatomical rotation limits");
        search.remember(-.8f,-.2f);
        require(search.yaw(0)<-.70&&search.pitch(0)<-.16,
            "a newly perceived target must replace the previous remembered bearing");
    }

    private static void checkVisionModel(){
        net.minecraft.world.phys.Vec3 origin=net.minecraft.world.phys.Vec3.ZERO;
        net.minecraft.core.Direction down=net.minecraft.core.Direction.DOWN;
        BodyFrame floor=BodyFrame.of(origin,down,0,0);
        net.minecraft.world.phys.Vec3 forward=VisionModel.forward(floor,0);
        require(VisionModel.zone(origin,floor,0,origin.add(forward.scale(12)))==VisionModel.Zone.PRIMARY,
            "the centre of the floor-facing view must be in the primary cone");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(10,0,6))==VisionModel.Zone.PRIMARY,
            "a target at the edge of the primary cone must remain visible");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(12,0,0))==VisionModel.Zone.PERIPHERAL,
            "a side target must enter the delayed peripheral cone");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(0,0,-12))==VisionModel.Zone.OUTSIDE,
            "a target directly behind must not be detected by vision");
        require(VisionModel.zone(origin,VisionModel.forward(floor,90),floor.up(),origin.add(-12,0,0))==VisionModel.Zone.PRIMARY,
            "the view cone must follow relative head yaw rather than fixed world axes");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(0,12,0))==VisionModel.Zone.OUTSIDE&&
                VisionModel.zone(origin,forward,floor.up(),origin.add(0,-12,0))==VisionModel.Zone.OUTSIDE,
            "a floor-facing head must not see directly above or below its support plane");

        BodyFrame wall=BodyFrame.of(origin,net.minecraft.core.Direction.EAST,0,1);
        net.minecraft.world.phys.Vec3 wallForward=VisionModel.forward(wall,0);
        require(wallForward.dot(new net.minecraft.world.phys.Vec3(0,1,0))>.999,
            "a wall-climbing head must orient its view along the support-frame forward axis");
        require(VisionModel.zone(origin,wall,0,origin.add(0,12,0))==VisionModel.Zone.PRIMARY,
            "a wall-climbing Hunter must recognize a target in front of its support-frame view");
        require(VisionModel.zone(origin,wall,0,origin.add(0,-12,0))==VisionModel.Zone.OUTSIDE,
            "a wall-climbing Hunter must not recognize a target behind its support-frame view");

        BodyFrame ceiling=BodyFrame.of(origin,net.minecraft.core.Direction.UP,90,0);
        net.minecraft.world.phys.Vec3 ceilingForward=VisionModel.forward(ceiling,0);
        require(VisionModel.zone(origin,ceiling,0,origin.add(ceilingForward.scale(8)))==VisionModel.Zone.PRIMARY,
            "the same three-dimensional view cone must remain valid while attached to a ceiling");
        require(VisionModel.zone(origin,ceiling,0,origin.add(0,12,0))==VisionModel.Zone.OUTSIDE,
            "a ceiling-facing head must reject targets outside its support-plane elevation");
    }

    private static void checkHeadLedTurningPolicy(){
        require(Math.abs(BehaviorRules.rootTurnYaw(0,90,true)-13)<1.0e-6,
            "The stalking body must follow a large head-led turn at a 13-degree-per-tick cap.");
        require(Math.abs(BehaviorRules.rootTurnYaw(0,90,false)-26)<1.0e-6,
            "The non-stalking body must follow a large head-led turn at a 26-degree-per-tick cap.");
        require(Math.abs(BehaviorRules.rootTurnYaw(0,10,true)-5.2f)<1.0e-5,
            "Root yaw must preserve the 52-percent critically damped heading response below its cap.");
        require(Math.abs(BehaviorRules.rootTurnYaw(0,-10,true)+5.2f)<1.0e-5,
            "The head-led root response must remain symmetric for left and right turns.");
        require(Math.abs(net.minecraft.util.Mth.wrapDegrees(
                BehaviorRules.headTurnYaw(0,90)-0)-33)<1.0e-5,
            "The independent head yaw must lead the root and track a new bearing by up to 33 degrees per tick.");
        float seam=BehaviorRules.headTurnYaw(179,-179);
        require(Math.abs(net.minecraft.util.Mth.wrapDegrees(seam-179)-2)<1.0e-5,
            "Head yaw must take the two-degree shortest path across the wrap boundary.");
    }
    private static void checkHunterPerceptionExposure(){
        HunterPerception perception=new HunterPerception();
        require(!perception.exposureReached(7004,0,15,2),
            "A visual exposure beginning on entity tick zero must not recognize immediately.");
        require(!perception.exposureReached(7004,1,15,2),
            "A zero-tick exposure must preserve its original start on the next tick.");
        require(perception.exposureReached(7004,2,15,2),
            "A zero-tick exposure must recognize at its exact elapsed-tick boundary.");
        require(!perception.exposureReached(7005,10,15,2),
            "An independent exposure must begin at its own first observation.");
        require(perception.exposureReached(7005,25,15,2),
            "A sight gap exactly equal to the reset threshold must remain continuous.");

        require(!perception.exposureReached(7001,100,15,12),
            "A new visual exposure must begin at zero elapsed ticks.");
        require(!perception.exposureReached(7001,110,15,12),
            "A player must not be recognized before the full exposure duration.");
        require(perception.exposureReached(7001,112,15,12),
            "A continuous player exposure must satisfy the exact recognition duration.");
        require(!perception.exposureReached(7001,128,15,12),
            "A sight break longer than the player exposure window must restart recognition.");

        require(!perception.exposureReached(7002,10,12,8),
            "Wildlife exposure must begin without immediate delayed recognition.");
        require(perception.exposureReached(7002,18,12,8),
            "Continuous wildlife exposure must satisfy its shorter recognition window.");
        require(perception.hasExposure(7002),
            "An active exposure must remain available to the pursuit evidence policy.");
        perception.forget(7002);
        require(!perception.hasExposure(7002),
            "Invalidated entity evidence must be removable without affecting other observers.");

        require(!perception.exposureReached(7003,10,15,2),
            "Exposure state for an unrelated entity must be independent.");
        perception.expire(146);
        require(!perception.hasExposure(7001)&&!perception.hasExposure(7003),
            "Stale exposure records must expire after the common retention window.");
    }
    private static void checkNoiseProfile(){
        require(Encounter.movementNoiseRange(true,false,false)==0,
            "crouch movement must not emit footsteps");
        require(Encounter.movementNoiseRange(false,false,false)==22,
            "ordinary walking must use a short cave-noise range");
        require(Encounter.movementNoiseRange(false,true,false)==44,
            "sprinting must emit a louder and farther sound");
        require(Encounter.movementNoiseRange(false,false,true)==28,
            "swimming movement must have its own acoustic range");
    }

    private static void checkWildlifePreyKinds(){
        require(WildlifePrey.supportsId("minecraft:villager"),
            "villagers must be valid wildlife candidates");
        require(WildlifePrey.supportsId("minecraft:cow"),
            "cows must be valid wildlife candidates");
        require(WildlifePrey.supportsId("minecraft:sheep"),
            "sheep must be valid wildlife candidates");
        require(!WildlifePrey.supportsId("minecraft:pig"),
            "unapproved livestock must not be silently added as prey");
        require(!WildlifePrey.supportsId("minecraft:zombie"),
            "the dedicated zombie feeding detour must remain separate");
        require(BehaviorRules.mayAcquireWildlife(false),
            "wildlife can be acquired when no player target exists");
        require(!BehaviorRules.mayAcquireWildlife(true),
            "a player target must always take priority over wildlife");
        require(Math.abs(WildlifePrey.biteDamage(18.0f)-8.1f)<1.0e-5f,
            "wildlife bites must use the dedicated damage scale");
        require(WildlifePrey.biteDamage(0.0f)==3.0f,
            "wildlife damage must retain a safe minimum");
    }


    private static void checkPreyCommitment(){
        require(!BehaviorRules.mayAcquireReplacement(true),
            "a valid current prey must never be replaced by a routine scan");
        require(BehaviorRules.mayAcquireReplacement(false),
            "an invalid current prey must allow reacquisition in any behavior phase");
    }

    private static void checkAggressiveFlankScoring(){
        double yaw=.73;
        require(Math.abs(BehaviorRules.aggressiveFlankBonus(yaw+Math.PI,yaw)-7.0)<1.0e-9,
            "the directly rearward waypoint must receive the maximum aggressive flank bias");
        require(BehaviorRules.aggressiveFlankBonus(yaw,yaw)==0,
            "a waypoint in the player's forward view must receive no rearward bonus");
        require(BehaviorRules.aggressiveFlankBonus(yaw+Math.PI*.5,yaw)<1.0e-9,
            "a perpendicular waypoint must not receive a rearward-only bonus");
        require(BehaviorRules.aggressiveFlankBonus(yaw-Math.PI,yaw)>6.99,
            "rearward scoring must remain stable across wrapped angles");
        require(Math.abs(BehaviorRules.horizontalLookAngle(0,0,0)-Math.PI*.5)<1.0e-9&&
                Math.abs(BehaviorRules.horizontalLookAngle(0,0,90)-Math.PI)<1.0e-9&&
                Math.abs(BehaviorRules.horizontalLookAngle(0,0,-90))<1.0e-9&&
                Math.abs(BehaviorRules.horizontalLookAngle(0,0,180)+Math.PI*.5)<1.0e-9,
            "vertical-look fallback must use the same Minecraft yaw handedness for all cardinal directions");
        require(Math.abs(BehaviorRules.horizontalLookAngle(-1,0,90)-Math.PI)<1.0e-9&&
                Math.abs(BehaviorRules.horizontalLookAngle(0,1,0)-Math.PI*.5)<1.0e-9,
            "a valid horizontal look vector must override yaw fallback");
        require(BehaviorRules.isBehindPlayer(yaw+Math.PI,yaw)&&
                !BehaviorRules.isBehindPlayer(yaw,yaw)&&
                !BehaviorRules.isBehindPlayer(yaw+Math.PI*.5,yaw)&&
                !BehaviorRules.isBehindPlayer(yaw-Math.PI*.5,yaw),
            "the behind-player gate must accept only the rear hemisphere and reject forward / side bearings");
        require(BehaviorRules.isBehindPlayer(yaw+Math.toRadians(120),yaw)&&
                !BehaviorRules.isBehindPlayer(yaw+Math.toRadians(119),yaw)&&
                !BehaviorRules.isBehindPlayer(Double.NaN,yaw),
            "behind-player threshold must be exactly 120 degrees and reject invalid bearings");
        require(BehaviorRules.horizontalLookAngle(Double.NaN,Double.POSITIVE_INFINITY,Double.NaN)==0,
            "invalid look vectors and yaw must fail to a finite neutral angle");
        require(BehaviorRules.aggressiveFlankBonus(Double.NaN,yaw)==0&&
                BehaviorRules.aggressiveFlankBonus(yaw,Double.POSITIVE_INFINITY)==0,
            "invalid look angles must not poison aggressive waypoint scoring");
        for(int i=0;i<360;i++){
            double angle=-Math.PI+i*Math.PI/180.0;
            double bonus=BehaviorRules.aggressiveFlankBonus(angle,yaw);
            require(bonus>=0&&bonus<=7.0,
                "aggressive flank scoring must remain bounded for every candidate direction");
        }
        double[] samples={0,.25,.5,.75,.999999,1,-1,Double.NaN};
        double[] expected={-Math.PI,-Math.PI*.5,0,Math.PI*.5,
            (.999999-.5)*Math.PI*2.0,(Math.nextDown(1.0)-.5)*Math.PI*2.0,-Math.PI,0};
        for(int i=0;i<samples.length;i++)
            require(Math.abs(BehaviorRules.aggressiveFlankOffset(samples[i])-expected[i])<1.0e-9,
                "aggressive flank sampling must map the random unit interval uniformly over a full circle");
        double previous=Double.NEGATIVE_INFINITY;
        for(int i=0;i<360;i++){
            double offset=BehaviorRules.aggressiveFlankOffset(i/360.0);
            require(offset>previous&&offset>=-Math.PI&&offset<Math.PI,
                "full-circle aggressive sampling must be monotonic, bounded and non-biased by sector");
            previous=offset;
        }
    }

    private static void checkAggressiveFlankRouteBudget(){
        require(BehaviorRules.aggressiveFlankRouteChecks(0)==0&&
                BehaviorRules.aggressiveFlankRouteChecks(1)==1&&
                BehaviorRules.aggressiveFlankRouteChecks(3)==3&&
                BehaviorRules.aggressiveFlankRouteChecks(26)==3,
            "aggressive flank must cap expensive connected-route checks at three candidates");
    }

    private static void checkAggressiveFlankDeadline(){
        require(BehaviorRules.aggressiveFlankDeadlineTicks(-10)==160&&
                BehaviorRules.aggressiveFlankDeadlineTicks(0)==160&&
                BehaviorRules.aggressiveFlankDeadlineTicks(10)==160,
            "short aggressive flank routes must retain the 160-tick minimum window");
        require(BehaviorRules.aggressiveFlankDeadlineTicks(20)==180&&
                BehaviorRules.aggressiveFlankDeadlineTicks(30)==240,
            "longer cave routes must receive time proportional to their connected step count");
        require(BehaviorRules.aggressiveFlankDeadlineTicks(44)==320&&
                BehaviorRules.aggressiveFlankDeadlineTicks(1000)==320,
            "aggressive flank travel must never exceed its hard 320-tick deadline");
    }

    private static void checkIdleWanderRouteExhaustion(){
        net.minecraft.core.BlockPos goal=new net.minecraft.core.BlockPos(12,20,-4);
        require(BehaviorRules.idleWanderRouteExhausted(goal,goal,false,false,false),
            "a failed route with no remaining steps must be abandoned by idle wandering");
        require(!BehaviorRules.idleWanderRouteExhausted(goal,goal,true,false,false),
            "a reached route must not be abandoned");
        require(!BehaviorRules.idleWanderRouteExhausted(goal,goal,false,true,false),
            "a route with a current edge must be allowed to finish");
        require(!BehaviorRules.idleWanderRouteExhausted(goal,goal,false,false,true),
            "a route with remaining steps must be allowed to finish");
        require(!BehaviorRules.idleWanderRouteExhausted(goal,goal.above(),false,false,false),
            "a failed stale plan must not clear a newly selected goal");
        require(!BehaviorRules.idleWanderRouteExhausted(null,null,false,false,false),
            "an absent goal is not a failed route");
    }

    private static void checkIdleWanderPauseActions(){
        require(BehaviorRules.idleWanderPauseAction(0)==Hunter.SNIFF,
            "the rarest targetless waypoint pause must be a sniff");
        for(int roll=1;roll<=4;roll++)
            require(BehaviorRules.idleWanderPauseAction(roll)==Hunter.LISTEN,
                "four of twelve waypoint pauses must listen");
        for(int roll=5;roll<12;roll++)
            require(BehaviorRules.idleWanderPauseAction(roll)==Hunter.IDLE,
                "most waypoint pauses must remain silent and still");
        require(BehaviorRules.idleWanderPauseAction(12)==Hunter.SNIFF&&
                BehaviorRules.idleWanderPauseAction(-12)==Hunter.SNIFF,
            "idle pause selection must remain stable for wrapped random values");
        require(BehaviorRules.nextListeningSide(1)==-1&&
                BehaviorRules.nextListeningSide(-1)==1,
            "successive targetless listening pauses must alternate the listening side");
    }

    private static void checkBodySupportBalance(){
        net.minecraft.world.phys.Vec3 none=BodySupport.balance(0);
        net.minecraft.world.phys.Vec3 all=BodySupport.balance(0b1111);
        require(none.lengthSqr()==0,"no support contacts must not invent a balance correction");
        require(all.lengthSqr()==0,"symmetric support contacts must remain balanced");

        net.minecraft.world.phys.Vec3 right=BodySupport.balance(0b1010);
        net.minecraft.world.phys.Vec3 left=BodySupport.balance(0b0101);
        net.minecraft.world.phys.Vec3 front=BodySupport.balance(0b1100);
        net.minecraft.world.phys.Vec3 rear=BodySupport.balance(0b0011);
        require(right.x>0&&left.x<0,"lateral support imbalance must lean toward planted limbs");
        require(front.z>0&&rear.z<0,"front/rear support imbalance must lean toward planted limbs");
        require(right.length()<.07&&front.length()<.07,"support balance correction must remain bounded");

        net.minecraft.world.phys.Vec3 origin=new net.minecraft.world.phys.Vec3(0,64,0);
        BodyFrame frame=BodyFrame.of(origin,net.minecraft.core.Direction.DOWN,0,0);
        BodyPose.Simulation supported=new BodyPose.Simulation();
        BodyPose balanced=BodyPose.rest(frame,Hunter.TALL);
        BodyPose result=balanced;
        for(int tick=0;tick<12;tick++){
            result=supported.advance(frame,Hunter.TALL,net.minecraft.world.phys.Vec3.ZERO,
                0,0,Hunter.IDLE,0b1010);
        }
        require(result.torso().localCenter().x>balanced.torso().localCenter().x+.002,
            "server body pose must respond to an asymmetric planted-limb support mask");

        BodySupport.Sample asymmetricContact=new BodySupport.Sample(1<<3,
            java.util.List.of(new BodySupport.Contact(3,
                new net.minecraft.world.phys.Vec3(.9,.0,2.2),
                new net.minecraft.world.phys.Vec3(.5,.3,1.4),.3)),
            net.minecraft.world.phys.Vec3.ZERO);
        BodySupport.Load supportLoad=BodySupport.load(asymmetricContact);
        require(supportLoad.rotation().lengthSqr()>0.001&&supportLoad.rotation().length()<.09,
            "measured planted contacts must produce a bounded angular support load");

        BodyPose.Simulation noAngularLoad=new BodyPose.Simulation();
        BodyPose.Simulation withAngularLoad=new BodyPose.Simulation();
        BodyPose unsupported=BodyPose.rest(frame,Hunter.TALL);
        BodyPose supportedPose=unsupported;
        for(int tick=0;tick<24;tick++){
            unsupported=noAngularLoad.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE,
                BodySupport.Sample.fromMask(0));
            supportedPose=withAngularLoad.advance(frame,Hunter.TALL,
                net.minecraft.world.phys.Vec3.ZERO,0,0,Hunter.IDLE,asymmetricContact);
        }
        double angularResponse=supportedPose.torso().localRotation()
            .distanceTo(unsupported.torso().localRotation());
        require(angularResponse>.002,
            "measured support imbalance must reach the torso through the articulated angular spring chain");
        require(supportedPose.head().localRotation().length()<.31&&
                supportedPose.neck().localRotation().length()<.22&&
                supportedPose.torso().localRotation().length()<.14,
            "support-driven angular spring responses must respect each segment's displacement bounds");
    }

    private static void checkBlockInteractionGeometry(){
        net.minecraft.core.BlockPos upper=new net.minecraft.core.BlockPos(4,72,-2);
        require(TraversalGeometry.doorBottom(upper,true).equals(upper.below()),
            "upper door half must resolve to the shared lower-half record");
        require(TraversalGeometry.doorBottom(upper,false).equals(upper),
            "lower door half must retain its own block position");

        net.minecraft.world.phys.AABB tallBody=new net.minecraft.world.phys.AABB(0,0,0,.98,3.95,.98);
        net.minecraft.world.phys.AABB lowBody=new net.minecraft.world.phys.AABB(0,0,0,.76,.82,.76);
        require(TraversalGeometry.glassDepthLayers(lowBody,net.minecraft.core.Direction.Axis.X)==2,
            "low posture glass depth must cover the complete body length");
        require(TraversalGeometry.glassDepthLayers(tallBody,net.minecraft.core.Direction.Axis.Y)==5,
            "loom posture glass depth must scale with its full body length");

        double diagonal=Math.sqrt(.5);
        double positive=TraversalGeometry.projectedAxisDistance(10,4,diagonal);
        double negative=TraversalGeometry.projectedAxisDistance(3,9,-diagonal);
        require(Math.abs(positive-8.485281374)<1.0e-6,
            "positive diagonal obstacle distance must use axis projection");
        require(Math.abs(negative-8.485281374)<1.0e-6,
            "negative diagonal obstacle distance must use axis projection");
    }

    private static void checkShelterDoorMemory(){
        UUID player=UUID.fromString("00000000-0000-0000-0000-000000000123");
        SocialMemory memory=new SocialMemory();
        net.minecraft.core.BlockPos door=new net.minecraft.core.BlockPos(12,68,-4);
        memory.rememberDoor(player,door,500);
        require(memory.knowsDoor(player,door),"remembered shelter door");
        require(memory.doorCount(player)==1,"one remembered door");

        CompoundTag saved=new CompoundTag();
        memory.save(saved);
        SocialMemory loaded=new SocialMemory();
        loaded.load(saved);
        require(loaded.knowsDoor(player,door),"shelter door must survive NBT round-trip");
        loaded.forgetDoor(door);
        require(!loaded.knowsDoor(player,door),"removed door must not remain familiar");

        for(int i=0;i<10;i++){
            memory.rememberDoor(player,new net.minecraft.core.BlockPos(i,70,0),501+i);
        }
        require(memory.doorCount(player)==8,"per-player door memory must be bounded");
        require(!memory.knowsDoor(player,new net.minecraft.core.BlockPos(0,70,0)),
            "oldest remembered door must be evicted");
        require(memory.knowsDoor(player,new net.minecraft.core.BlockPos(9,70,0)),
            "newest remembered door must be retained");
    }

    private static void checkProfiles(){
        require(BehaviorProfile.fromId(0)==BehaviorProfile.CURIOUS,"curious profile id");
        require(BehaviorProfile.fromId(1)==BehaviorProfile.ORDINARY,"ordinary profile id");
        require(BehaviorProfile.fromId(2)==BehaviorProfile.AGGRESSIVE,"aggressive profile id");
        require(BehaviorProfile.fromId(-1)==BehaviorProfile.ORDINARY,"legacy profile fallback");
        require("calm".equals(BehaviorProfile.CURIOUS.displayName()),
            "legacy curious ID 0 must use the approved player-facing calm name");
        require("ordinary".equals(BehaviorProfile.ORDINARY.displayName())&&
                "aggressive".equals(BehaviorProfile.AGGRESSIVE.displayName()),
            "ordinary and aggressive player-facing profile names must remain stable");
        require(BehaviorProfile.roll(RandomSource.create(17),0,0,0)==BehaviorProfile.ORDINARY,
            "zero-weight fallback");

        RandomSource random=RandomSource.create(0x5241594dL);
        int[] counts=new int[3];
        int samples=20000;
        for(int i=0;i<samples;i++){
            BehaviorProfile profile=BehaviorProfile.roll(random,25,50,25);
            counts[profile.id()]++;
        }
        require(counts[0]>4400&&counts[0]<5600,"curious weight distribution: "+counts[0]);
        require(counts[1]>9000&&counts[1]<11000,"ordinary weight distribution: "+counts[1]);
        require(counts[2]>4400&&counts[2]<5600,"aggressive weight distribution: "+counts[2]);
        require(BehaviorProfile.roll(random,10,0,0)==BehaviorProfile.CURIOUS,"single positive weight");
    }

    private static void checkProfilePolicies(){
        BehaviorProfile calm=BehaviorProfile.CURIOUS;
        BehaviorProfile ordinary=BehaviorProfile.ORDINARY;
        BehaviorProfile aggressive=BehaviorProfile.AGGRESSIVE;

        require(BehaviorRules.watchMultiplier(calm)==1.6&&
                BehaviorRules.watchMultiplier(ordinary)==1.0&&
                BehaviorRules.watchMultiplier(aggressive)==.52,
            "profile watch multipliers must preserve calm / ordinary / aggressive ordering");
        require(BehaviorRules.recognitionSensitivity(calm)==1.0&&
                BehaviorRules.recognitionSensitivity(ordinary)==1.0&&
                BehaviorRules.recognitionSensitivity(aggressive)==.72,
            "only aggressive uses the lower visual alert threshold");
        require(BehaviorRules.exposureTicks(calm,33)==33&&
                BehaviorRules.exposureTicks(ordinary,33)==33&&
                BehaviorRules.exposureTicks(aggressive,33)==22&&
                BehaviorRules.exposureTicks(aggressive,4)==5,
            "aggressive peripheral recognition is faster with a five-tick floor");

        require(BehaviorRules.evidenceMemoryTicks(calm,100,false)==150&&
                BehaviorRules.evidenceMemoryTicks(calm,100,true)==200&&
                BehaviorRules.evidenceMemoryTicks(ordinary,100,true)==100&&
                BehaviorRules.evidenceMemoryTicks(aggressive,100,false)==150,
            "profile evidence memory preserves calm familiarity and aggressive persistence");
        require(BehaviorRules.startleRetreatChance(calm,false)==72&&
                BehaviorRules.startleRetreatChance(calm,true)==88&&
                BehaviorRules.startleRetreatChance(ordinary,true)==0&&
                BehaviorRules.startleRetreatChance(aggressive,true)==0,
            "startle retreat belongs to calm, with a stronger familiar-player bias");

        require(BehaviorRules.calmRequiresProvocation(calm)&&
                !BehaviorRules.calmRequiresProvocation(ordinary)&&
                !BehaviorRules.calmRequiresProvocation(aggressive),
            "calm hunt readiness remains provocation-gated");
        require(!BehaviorRules.aggressiveEarlyHunt(calm,true,20,20)&&
                !BehaviorRules.aggressiveEarlyHunt(aggressive,false,20,20)&&
                !BehaviorRules.aggressiveEarlyHunt(aggressive,true,28,20)&&
                !BehaviorRules.aggressiveEarlyHunt(aggressive,true,20,9)&&
                BehaviorRules.aggressiveEarlyHunt(aggressive,true,27.99,10),
            "aggressive early hunt retains visibility / 28-block / ten-tick gates");
        require(!BehaviorRules.aggressiveCloseChallenge(ordinary,true,20,20)&&
                !BehaviorRules.aggressiveCloseChallenge(aggressive,false,20,20)&&
                !BehaviorRules.aggressiveCloseChallenge(aggressive,true,25,20)&&
                BehaviorRules.aggressiveCloseChallenge(aggressive,true,24.99,10),
            "aggressive direct challenge retains visibility / 25-block / ten-tick gates");
        require(BehaviorRules.returnToStalkAfterStandoff(calm,false)&&
                !BehaviorRules.returnToStalkAfterStandoff(calm,true)&&
                !BehaviorRules.returnToStalkAfterStandoff(ordinary,false)&&
                !BehaviorRules.returnToStalkAfterStandoff(aggressive,false),
            "only unprovoked calm de-escalates a standoff");

        require(BehaviorRules.mayRetreatFromCombat(calm,.9)&&
                BehaviorRules.mayRetreatFromCombat(ordinary,.9)&&
                !BehaviorRules.mayRetreatFromCombat(aggressive,.251)&&
                BehaviorRules.mayRetreatFromCombat(aggressive,.25),
            "aggressive holds ground while above one-quarter health");
        require(!BehaviorRules.mayAttack(calm,false)&&BehaviorRules.mayAttack(calm,true)&&
                BehaviorRules.mayAttack(ordinary,false)&&BehaviorRules.mayAttack(aggressive,false),
            "calm does not initiate an attack before provocation");

        require(BehaviorRules.grabChance(calm,30)==4&&
                BehaviorRules.grabChance(ordinary,30)==30&&
                BehaviorRules.grabChance(aggressive,30)==60&&
                BehaviorRules.grabChance(calm,0)==3&&
                BehaviorRules.grabChance(aggressive,100)==90,
            "profile grab multipliers and clamp are stable");
        require(BehaviorRules.grabCooldown(calm)==260&&
                BehaviorRules.grabCooldown(ordinary)==190&&
                BehaviorRules.grabCooldown(aggressive)==125,
            "profile grab cooldowns remain distinct");
    }

    private static void checkCornerPeekPolicies(){
        BehaviorProfile calm=BehaviorProfile.CURIOUS;
        BehaviorProfile ordinary=BehaviorProfile.ORDINARY;
        BehaviorProfile aggressive=BehaviorProfile.AGGRESSIVE;
        for(int roll=-90;roll<=90;roll++){
            int calmDelay=BehaviorRules.cornerPeekDelay(calm,roll);
            int ordinaryDelay=BehaviorRules.cornerPeekDelay(ordinary,roll);
            int aggressiveDelay=BehaviorRules.cornerPeekDelay(aggressive,roll);
            require(calmDelay>=17&&calmDelay<=26&&ordinaryDelay==calmDelay,
                "calm and ordinary corner peeks must retain the original 17-26 tick delay");
            require(aggressiveDelay>=6&&aggressiveDelay<=9&&aggressiveDelay<calmDelay,
                "aggressive micro peeks must start sooner without changing other profiles");

            int calmDuration=BehaviorRules.cornerPeekDuration(calm,roll);
            int ordinaryDuration=BehaviorRules.cornerPeekDuration(ordinary,roll);
            int aggressiveDuration=BehaviorRules.cornerPeekDuration(aggressive,roll);
            require(calmDuration>=72&&calmDuration<=116&&ordinaryDuration==calmDuration,
                "calm and ordinary corner exposure must retain the original 72-116 tick duration");
            require(aggressiveDuration>=22&&aggressiveDuration<=30&&aggressiveDuration<calmDuration,
                "aggressive micro appearances must use a bounded 22-30 tick exposure");
        }
        require(BehaviorRules.cornerPeekPlantLead(calm)==10&&
                BehaviorRules.cornerPeekPlantLead(ordinary)==10&&
                BehaviorRules.cornerPeekPlantLead(aggressive)==2,
            "aggressive peek preparation must be short while full observation retains the old lead");
        require(BehaviorRules.cornerPeekNoticeTicks(calm)==12&&
                BehaviorRules.cornerPeekNoticeTicks(ordinary)==12&&
                BehaviorRules.cornerPeekNoticeTicks(aggressive)==3,
            "aggressive micro appearances must react quickly to mutual eye contact");
        require(BehaviorRules.cornerPeekFreezeTicks()==6&&
                BehaviorRules.cornerPeekNoticeTicks(aggressive)+
                    BehaviorRules.cornerPeekFreezeTicks()<=24-13,
            "the short mutual-gaze freeze must fit within the minimum visible micro-peek window");
        require(!BehaviorRules.shouldFreezeMicroPeek(aggressive,false,3,0)&&
                !BehaviorRules.shouldFreezeMicroPeek(aggressive,true,2,0)&&
                BehaviorRules.shouldFreezeMicroPeek(aggressive,true,3,0)&&
                !BehaviorRules.shouldFreezeMicroPeek(aggressive,true,3,1)&&
                !BehaviorRules.shouldFreezeMicroPeek(ordinary,true,12,0)&&
                !BehaviorRules.shouldFreezeMicroPeek(calm,true,12,0),
            "only an active aggressive micro-peek may start one freeze after mutual eye contact");
        require(BehaviorRules.aggressiveMicroPeekRetryDelay()==28,
            "an unseen micro peek must allow the 24-tick withdrawal to finish before another flank attempt");
    }

    private static void checkMemoryThresholdsAndRoundTrip(){
        SocialMemory memory=new SocialMemory();
        UUID player=UUID.fromString("00000000-0000-0000-0000-000000000001");
        for(int tick=1;tick<=130;tick++)memory.observe(player,tick,true);
        require(memory.familiarity(player)==100,"familiarity cap");
        require(memory.familiar(player),"familiar threshold");
        require(memory.bonded(player),"bond threshold");

        memory.observe(player,131,false);
        require(memory.familiarity(player)==100,"non-calm observation must not increase familiarity");
        memory.threatened(player,132);
        require(memory.familiarity(player)==72,"threat reduction");
        require(memory.familiar(player)&&!memory.bonded(player),"threatened bond threshold");

        CompoundTag saved=new CompoundTag();
        memory.save(saved);
        SocialMemory loaded=new SocialMemory();
        loaded.load(saved);
        require(loaded.familiarity(player)==72,"saved familiarity");
        require(loaded.familiar(player)&&!loaded.bonded(player),"saved thresholds");

        CompoundTag legacy=new CompoundTag();
        loaded.load(legacy);
        require(loaded.familiarity(player)==0,"legacy save with no memory");
    }

    private static void checkMemoryBound(){
        SocialMemory memory=new SocialMemory();
        UUID oldest=null;
        for(int i=0;i<9;i++){
            UUID player=UUID.nameUUIDFromBytes(("raymond-player-"+i).getBytes(StandardCharsets.UTF_8));
            if(i==0)oldest=player;
            for(int tick=0;tick<40;tick++)memory.observe(player,(long)i*100+tick,true);
        }
        require(oldest!=null&&memory.familiarity(oldest)==0,"oldest record evicted");
        require(memory.familiar(UUID.nameUUIDFromBytes("raymond-player-8".getBytes(StandardCharsets.UTF_8))),
            "newest record retained");
        CompoundTag saved=new CompoundTag();
        memory.save(saved);
        require(saved.getList("RaymondSocialMemory",Tag.TAG_COMPOUND).size()==8,"memory record limit");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static void checkAnatomyKinematics(){
        net.minecraft.world.phys.Vec3 root=new net.minecraft.world.phys.Vec3(-1.2,2.4,.7);
        net.minecraft.world.phys.Vec3 tip=new net.minecraft.world.phys.Vec3(-.1,2.1,1.85);
        net.minecraft.world.phys.Vec3 pole=new net.minecraft.world.phys.Vec3(-1.8,1.9,1.1);
        double upper=1.05,lower=1.22;

        AnatomyKinematics.TwoBoneJoint solved=
            AnatomyKinematics.projectTwoBoneJoint(root,tip,pole,upper,lower);
        require(Math.abs(solved.joint().distanceTo(root)-upper)<1.0e-6,
            "the shared IK joint must remain exactly one upper-link length from its root");
        require(solved.axis().distanceTo(tip.subtract(root).normalize())<1.0e-6,
            "the shared IK chain axis must follow the requested root-to-tip direction");
        require(Math.abs(solved.axis().dot(solved.bend()))<1.0e-6,
            "the shared IK bend vector must remain perpendicular to the chain axis");
        require(solved.bend().length()>.01&&finite(solved.joint()),
            "the shared IK solver must produce a finite non-collapsed bend");

        net.minecraft.world.phys.Vec3 leftPole=new net.minecraft.world.phys.Vec3(-1,0,1);
        net.minecraft.world.phys.Vec3 rightPole=new net.minecraft.world.phys.Vec3(1,0,1);
        var left=AnatomyKinematics.projectTwoBoneJoint(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,0,1.4),
            leftPole,.9,.9);
        var right=AnatomyKinematics.projectTwoBoneJoint(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,0,1.4),
            rightPole,.9,.9);
        require(left.joint().x*right.joint().x<0,
            "mirrored pole vectors must produce mirrored elbows or knees, not the same joint");

        net.minecraft.world.phys.Vec3 collinearRoot=net.minecraft.world.phys.Vec3.ZERO;
        net.minecraft.world.phys.Vec3 collinearTip=new net.minecraft.world.phys.Vec3(0,0,1.4);
        net.minecraft.world.phys.Vec3 collinearPole=new net.minecraft.world.phys.Vec3(0,0,3);
        var collinearA=AnatomyKinematics.projectTwoBoneJoint(
            collinearRoot,collinearTip,collinearPole,.9,.9);
        var collinearB=AnatomyKinematics.projectTwoBoneJoint(
            collinearRoot,collinearTip,collinearPole,.9,.9);
        require(finite(collinearA.joint())&&collinearA.joint().distanceTo(collinearB.joint())<1.0e-9,
            "a pole parallel to the bone axis must use a stable deterministic perpendicular");
        require(collinearA.bend().length()>.01&&Math.abs(collinearA.axis().dot(collinearA.bend()))<1.0e-6,
            "the parallel-pole fallback must retain a nonzero orthogonal bend plane");

        var zeroSpan=AnatomyKinematics.projectTwoBoneJoint(
            net.minecraft.world.phys.Vec3.ZERO,net.minecraft.world.phys.Vec3.ZERO,
            net.minecraft.world.phys.Vec3.ZERO,.9,.9);
        require(finite(zeroSpan.joint())&&Math.abs(zeroSpan.axis().length()-1)<1.0e-6,
            "a coincident root and tip must resolve to a finite deterministic fallback axis");
        require(Math.abs(zeroSpan.joint().distanceTo(net.minecraft.world.phys.Vec3.ZERO)-.9)<1.0e-6&&
                Math.abs(zeroSpan.target().distanceTo(zeroSpan.joint())-.9)<1.0e-6,
            "a coincident endpoint must still produce two links at their authored lengths");

        var overReach=AnatomyKinematics.projectTwoBoneJoint(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,0,10),
            new net.minecraft.world.phys.Vec3(1,0,0),.8,.9);
        require(Math.abs(overReach.joint().distanceTo(net.minecraft.world.phys.Vec3.ZERO)-.8)<1.0e-6&&
                Math.abs(overReach.target().distanceTo(overReach.joint())-.9)<1.0e-6,
            "an unreachable endpoint must clamp to the sum of both authored link lengths");
        require(Math.abs(overReach.target().length()-(.8+.9-.005))<1.0e-6,
            "the maximum extension must retain a small stable bend reserve");

        var folded=AnatomyKinematics.projectTwoBoneJoint(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,0,.001),
            new net.minecraft.world.phys.Vec3(0,0,1),.8,1.1);
        require(Math.abs(folded.joint().length()-.8)<1.0e-6&&
                Math.abs(folded.target().distanceTo(folded.joint())-1.1)<1.0e-6,
            "a target inside the chain's minimum span must clamp to the valid folded annulus");

        net.minecraft.world.phys.Vec3 nearDownStart=
            new net.minecraft.world.phys.Vec3(.23095703125,1.253173828125,-.104248046875);
        net.minecraft.world.phys.Vec3 nearDownEnd=
            new net.minecraft.world.phys.Vec3(.22509765625,.1513671875,-.102294921875);
        org.joml.Quaternionf nearDownRotation=
            AnatomyKinematics.orientationAlongY(nearDownStart,nearDownEnd,null);
        org.joml.Vector3f nearDownAxis=nearDownRotation.transform(
            new org.joml.Vector3f(0,1,0));
        net.minecraft.world.phys.Vec3 expectedNearDown=
            nearDownEnd.subtract(nearDownStart).normalize();
        require(new net.minecraft.world.phys.Vec3(
                nearDownAxis.x,nearDownAxis.y,nearDownAxis.z)
                .distanceTo(expectedNearDown)<1.0e-6,
            "near-antiparallel IK links must preserve their exact decoded longitudinal axis");

        org.joml.Quaternionf invertedRotation=AnatomyKinematics.orientationAlongY(
            net.minecraft.world.phys.Vec3.ZERO,new net.minecraft.world.phys.Vec3(0,-1,0),null);
        org.joml.Vector3f invertedAxis=invertedRotation.transform(new org.joml.Vector3f(0,1,0));
        require(new net.minecraft.world.phys.Vec3(invertedAxis.x,invertedAxis.y,invertedAxis.z)
                .distanceTo(new net.minecraft.world.phys.Vec3(0,-1,0))<1.0e-6,
            "an exactly downward link must use a deterministic 180-degree orientation");

        boolean rejected=false;
        try{
            AnatomyKinematics.projectTwoBoneJoint(root,tip,pole,Double.NaN,lower);
        }catch(IllegalArgumentException expected){
            rejected=true;
        }
        require(rejected,
            "the shared IK solver must reject non-finite link dimensions instead of propagating NaNs");
    }

    private static boolean finite(net.minecraft.world.phys.Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&
            Double.isFinite(value.y)&&Double.isFinite(value.z);
    }


    private static void checkBodyPoseCodec(){
        java.util.EnumMap<AnatomyRegion,BodyPose.MeshPose> source=
            new java.util.EnumMap<>(AnatomyRegion.class);
        for(int i=0;i<AnatomyRegion.all().size();i++){
            AnatomyRegion region=AnatomyRegion.all().get(i);
            double x=-.75+i*.065,y=.35+i*.025,z=-1.2+i*.09;
            net.minecraft.world.phys.Vec3 start=new net.minecraft.world.phys.Vec3(x,y,z);
            if(i%3==0){
                org.joml.Quaternionf rotation=new org.joml.Quaternionf()
                    .rotationXYZ(.07f*i,-.035f*i,.022f*i);
                source.put(region,BodyPose.MeshPose.point(start,rotation));
            }else{
                net.minecraft.world.phys.Vec3 end=start.add(.11,.28,.17);
                source.put(region,BodyPose.MeshPose.link(start,end));
            }
        }

        net.minecraft.nbt.CompoundTag encoded=BodyPoseCodec.encode(source);
        java.util.Map<AnatomyRegion,BodyPose.MeshPose> decoded=BodyPoseCodec.decode(encoded);
        require(decoded.size()==source.size(),
            "Every supported articulated region must survive a packed pose round trip.");
        for(var entry:source.entrySet()){
            BodyPose.MeshPose original=entry.getValue(),actual=decoded.get(entry.getKey());
            require(actual!=null,"Missing decoded appendage: "+entry.getKey().key());
            require(actual.proximalLocal().distanceTo(original.proximalLocal())<.0003&&
                    actual.distalLocal().distanceTo(original.distalLocal())<.0003,
                "Appendage endpoints must survive 1/4096-block quantization: "+entry.getKey().key());
            if(original.proximalLocal().distanceToSqr(original.distalLocal())<1.0e-12){
                require(actual.resolvedLocalCenter().distanceTo(original.resolvedLocalCenter())<.0003,
                    "Point-part centers must survive pose quantization.");
                float dot=Math.abs(actual.localOrientation().dot(original.localOrientation()));
                require(dot>.9999f,"Point-part quaternion must retain its orientation.");
            }
        }

        net.minecraft.nbt.CompoundTag missing=new net.minecraft.nbt.CompoundTag();
        require(BodyPoseCodec.decode(missing).isEmpty(),
            "A missing packed field must produce an empty pose rather than a stale pose.");
        net.minecraft.nbt.CompoundTag truncated=new net.minecraft.nbt.CompoundTag();
        truncated.putIntArray("parts",new int[]{1});
        require(BodyPoseCodec.decode(truncated).isEmpty(),
            "A truncated pose packet must be rejected without indexing past its data.");

        int regionCount=AnatomyRegion.all().size();
        int required=2+regionCount*7;
        net.minecraft.nbt.CompoundTag zeroQuaternion=new net.minecraft.nbt.CompoundTag();
        int[] zeroData=new int[required];
        zeroData[0]=1;zeroData[1]=1;
        zeroQuaternion.putIntArray("parts",zeroData);
        require(BodyPoseCodec.decode(zeroQuaternion).isEmpty(),
            "A zero quaternion must not normalize into NaN mesh transforms.");

        net.minecraft.nbt.CompoundTag outOfBounds=new net.minecraft.nbt.CompoundTag();
        int[] farData=new int[required];
        farData[0]=1;
        farData[2]=17*4096;
        farData[5]=4096;
        outOfBounds.putIntArray("parts",farData);
        require(BodyPoseCodec.decode(outOfBounds).isEmpty(),
            "An out-of-bounds appendage must be dropped before it can move the rendered model.");

        BodyPoseCodec.Cache cache=new BodyPoseCodec.Cache();
        java.util.Map<AnatomyRegion,BodyPose.MeshPose> cached=cache.get(encoded);
        require(cache.get(encoded)==cached,
            "Unchanged synchronized pose data must reuse its decoded immutable map between client frames.");
        net.minecraft.nbt.CompoundTag changedPacket=encoded.copy();
        int[] changedData=changedPacket.getIntArray("parts");
        changedData[2]+=4096;
        changedPacket.putIntArray("parts",changedData);
        java.util.Map<AnatomyRegion,BodyPose.MeshPose> changed=cache.get(changedPacket);
        require(changed!=cached&&Math.abs(changed.get(AnatomyRegion.all().get(0))
                .proximalLocal().x-cached.get(AnatomyRegion.all().get(0)).proximalLocal().x-1)<.0003,
            "A changed entity-data packet must invalidate and rebuild the cached appendage map.");
        int[] mutatedAfterRead=changedPacket.getIntArray("parts");
        mutatedAfterRead[2]+=4096;
        changedPacket.putIntArray("parts",mutatedAfterRead);
        java.util.Map<AnatomyRegion,BodyPose.MeshPose> mutated=cache.get(changedPacket);
        require(mutated!=changed&&Math.abs(mutated.get(AnatomyRegion.all().get(0))
                .proximalLocal().x-changed.get(AnatomyRegion.all().get(0)).proximalLocal().x-1)<.0003,
            "Cache invalidation must compare against an owned tag copy, not a mutable NBT reference.");

        net.minecraft.nbt.CompoundTag invalidMask=new net.minecraft.nbt.CompoundTag();
        int[] maskData=new int[required];
        maskData[0]=1;maskData[1]=2;
        invalidMask.putIntArray("parts",maskData);
        require(BodyPoseCodec.decode(invalidMask).isEmpty(),
            "Point flags that refer to absent regions must invalidate the packed pose.");

        boolean rejected=false;
        try{
            BodyPoseCodec.encode(java.util.Map.of(AnatomyRegion.SKULL,
                BodyPose.MeshPose.point(new net.minecraft.world.phys.Vec3(17,0,0),
                    new org.joml.Quaternionf())));
        }catch(IllegalArgumentException expected){
            rejected=true;
        }
        require(rejected,"The encoder must reject local coordinates outside the documented pose bounds.");
    }

    private static void checkBodySupportUsesSolvedAppendages(){
        Vec3 origin=new Vec3(0,64,0);
        BodyFrame frame=BodyFrame.of(origin,net.minecraft.core.Direction.DOWN,0,0);
        BodyPose rest=BodyPose.rest(frame,Hunter.TALL);
        AnatomyRegion[] expected={
            AnatomyRegion.LEFT_FOOT,AnatomyRegion.RIGHT_FOOT,
            AnatomyRegion.LEFT_PALM,AnatomyRegion.RIGHT_PALM
        };
        AnatomyPose restAnatomy=rest.anatomy();
        for(int probe=0;probe<expected.length;probe++){
            AnatomyPose.PartPose pad=restAnatomy.require(expected[probe]);
            Vec3 surface=BodySupport.probeSurfacePoint(restAnatomy,probe);
            Vec3 delta=surface.subtract(pad.resolvedLocalCenter());
            org.joml.Quaternionf orientation=pad.localOrientation();
            org.joml.Vector3f axisX=orientation.transform(new org.joml.Vector3f(1,0,0));
            org.joml.Vector3f axisY=orientation.transform(new org.joml.Vector3f(0,1,0));
            org.joml.Vector3f axisZ=orientation.transform(new org.joml.Vector3f(0,0,1));
            AnatomyGeometry.Shape shape=pad.geometry();
            double supportRadius=Math.abs(axisX.y)*shape.width()*.5+
                Math.abs(axisY.y)*shape.height()*.5+Math.abs(axisZ.y)*shape.depth()*.5;
            require(Math.abs(delta.y+supportRadius)<1.0e-6,
                "Each support probe must start on the exact lowest face of its oriented IK pad: "+expected[probe]);
            require(AnatomyGeometry.contains(shape,pad.resolvedLocalCenter(),orientation,surface),
                "The support point must remain inside the solved pad geometry: "+expected[probe]);
        }

        BodyPose.Simulation simulation=new BodyPose.Simulation();
        BodyPose moving=rest;
        for(int tick=0;tick<8;tick++)
            moving=simulation.advance(frame,Hunter.TALL,new Vec3(0,0,.24),
                0,0,Hunter.IDLE,BodySupport.Sample.fromMask(0),1);
        AnatomyPose movingAnatomy=moving.anatomy();
        double footMotion=Math.max(
            BodySupport.probeSurfacePoint(movingAnatomy,0).distanceTo(BodySupport.probeSurfacePoint(restAnatomy,0)),
            BodySupport.probeSurfacePoint(movingAnatomy,1).distanceTo(BodySupport.probeSurfacePoint(restAnatomy,1)));
        require(footMotion>.04,
            "Support probe origins must follow gait-resolved foot movement instead of fixed posture coordinates.");

        for(int probe:new int[]{0,2}){
            AnatomyRegion region=expected[probe];
            AnatomyPose.PartPose pad=restAnatomy.require(region);
            Vec3 contactPoint=BodySupport.probeSurfacePoint(restAnatomy,probe);
            BodySupport.Sample planted=new BodySupport.Sample(1<<probe,
                java.util.List.of(new BodySupport.Contact(probe,contactPoint,
                    pad.resolvedLocalCenter(),.18)),contactPoint);
            BodyPose anchored=new BodyPose.Simulation().advance(frame,Hunter.TALL,
                Vec3.ZERO,0,0,Hunter.IDLE,planted);
            Vec3 solvedCenter=anchored.anatomy().require(region).resolvedLocalCenter();
            require(solvedCenter.distanceTo(pad.resolvedLocalCenter())<1.0e-6,
                "A measured floor contact must constrain its solved "+
                    (probe<2?"foot":"palm")+" endpoint to the exact support-derived pad center.");
        }

        BodyPose.Simulation strideSimulation=new BodyPose.Simulation();
        BodyPose stride=rest;
        for(int tick=0;tick<12;tick++){
            AnatomyPose current=stride.anatomy();
            java.util.List<BodySupport.Contact> contacts=new java.util.ArrayList<>(2);
            double centerX=0,centerZ=0;
            for(int probe=0;probe<2;probe++){
                AnatomyPose.PartPose pad=current.require(expected[probe]);
                Vec3 contactPoint=BodySupport.probeSurfacePoint(current,probe);
                contacts.add(new BodySupport.Contact(probe,contactPoint,
                    pad.resolvedLocalCenter(),.18));
                centerX+=contactPoint.x*.5;
                centerZ+=contactPoint.z*.5;
            }
            BodySupport.Sample gaitContacts=new BodySupport.Sample(0b0011,contacts,
                new Vec3(centerX,0,centerZ));
            stride=strideSimulation.advance(frame,Hunter.TALL,new Vec3(0,0,.24),
                0,0,Hunter.IDLE,gaitContacts);
        }
        double supportedFootMotion=Math.max(
            stride.anatomy().require(AnatomyRegion.LEFT_FOOT).resolvedLocalCenter()
                .distanceTo(restAnatomy.require(AnatomyRegion.LEFT_FOOT).resolvedLocalCenter()),
            stride.anatomy().require(AnatomyRegion.RIGHT_FOOT).resolvedLocalCenter()
                .distanceTo(restAnatomy.require(AnatomyRegion.RIGHT_FOOT).resolvedLocalCenter()));
        require(supportedFootMotion>.04,
            "A sampled contact must release a foot during swing instead of pinning both feet throughout gait.");
    }

    private static void checkBodyPoseSnapshots(){
        AnatomyRegion region=AnatomyRegion.SKULL;
        BodyPose.MeshPose first=BodyPose.MeshPose.point(
            net.minecraft.world.phys.Vec3.ZERO,new org.joml.Quaternionf());
        BodyPose.MeshPose second=BodyPose.MeshPose.point(
            new net.minecraft.world.phys.Vec3(2,0,0),
            new org.joml.Quaternionf().rotationZ(1.2f));
        BodyPoseSnapshots snapshots=new BodyPoseSnapshots();
        snapshots.update(java.util.Map.of(region,first),40);
        snapshots.update(java.util.Map.of(region,second),40);
        BodyPose.MeshPose middle=snapshots.interpolate(.5).get(region);
        require(Math.abs(middle.resolvedLocalCenter().x-1)<1.0e-9,
            "A pose packet arriving after the render tick must update the current-tick snapshot.");
        require(Math.abs(middle.localOrientation().dot(
                new org.joml.Quaternionf().rotationZ(.6f)))>.9999,
            "Same-tick snapshot interpolation must blend orientation as well as position.");

        BodyPose.MeshPose equivalentSecond=BodyPose.MeshPose.point(
            new net.minecraft.world.phys.Vec3(2,0,0),
            new org.joml.Quaternionf().rotationZ(1.2f));
        snapshots.update(java.util.Map.of(region,equivalentSecond),40);
        BodyPose.MeshPose stable=snapshots.interpolate(.5).get(region);
        require(Math.abs(stable.resolvedLocalCenter().x-1)<1.0e-9,
            "Repeated identical network data must not reset the interpolation history each render.");

        BodyPose.MeshPose third=BodyPose.MeshPose.point(
            new net.minecraft.world.phys.Vec3(4,0,0),
            new org.joml.Quaternionf().rotationZ(1.6f));
        snapshots.update(java.util.Map.of(region,third),40);
        BodyPose.MeshPose rapid=snapshots.interpolate(.5).get(region);
        require(Math.abs(rapid.resolvedLocalCenter().x-3)<1.0e-9,
            "Multiple pose changes in one client tick must advance from the last accepted snapshot.");

        snapshots.update(java.util.Map.of(region,third),41);
        BodyPose.MeshPose nextTick=snapshots.interpolate(.25).get(region);
        require(nextTick.resolvedLocalCenter().distanceTo(third.resolvedLocalCenter())<1.0e-9,
            "A new tick with unchanged authoritative data must not create artificial motion.");

        BodyPose.MeshPose linkA=BodyPose.MeshPose.link(
            new net.minecraft.world.phys.Vec3(0,0,0),new net.minecraft.world.phys.Vec3(0,1,0));
        BodyPose.MeshPose linkB=BodyPose.MeshPose.link(
            new net.minecraft.world.phys.Vec3(2,0,0),new net.minecraft.world.phys.Vec3(2,2,0));
        BodyPoseSnapshots links=new BodyPoseSnapshots();
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,linkA),7);
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,linkB),7);
        BodyPose.MeshPose halfway=links.interpolate(.5).get(AnatomyRegion.LEFT_FOREARM);
        require(halfway.proximalLocal().distanceTo(new net.minecraft.world.phys.Vec3(1,0,0))<1.0e-9&&
                halfway.distalLocal().distanceTo(new net.minecraft.world.phys.Vec3(1,1.5,0))<1.0e-9,
            "Link endpoints must interpolate independently without breaking the articulated span.");

        java.util.Map<AnatomyRegion,BodyPose.MeshPose> empty=links.interpolate(1.0);
        require(empty.size()==1,"Snapshot interpolation must retain every current solved region.");
        require(links.interpolate(Double.NaN).get(AnatomyRegion.LEFT_FOREARM)
                .proximalLocal().distanceTo(linkA.proximalLocal())<1.0e-9,
            "A non-finite partial tick must resolve deterministically to the previous snapshot.");

        BodyPose.MeshPose point=BodyPose.MeshPose.point(
            new net.minecraft.world.phys.Vec3(3,0,0),new org.joml.Quaternionf());
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,point),7);
        BodyPose.MeshPose topology=links.interpolate(.5).get(AnatomyRegion.LEFT_FOREARM);
        require(topology.resolvedLocalCenter().distanceTo(point.resolvedLocalCenter())<1.0e-9,
            "A link-to-point topology change must snap to the valid new geometry, not collapse through the origin.");
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,linkA),8);
        require(links.interpolate(.5).get(AnatomyRegion.LEFT_FOREARM)
                .proximalLocal().distanceTo(linkA.proximalLocal())<1.0e-9,
            "A point-to-link topology change must likewise avoid an invalid interpolated span.");

        BodyPose.MeshPose another=BodyPose.MeshPose.point(
            new net.minecraft.world.phys.Vec3(-2,0,0),new org.joml.Quaternionf());
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,linkA,
            AnatomyRegion.RIGHT_PALM,another),9);
        require(links.interpolate(.5).containsKey(AnatomyRegion.RIGHT_PALM),
            "Newly appearing anatomical regions must be immediately available without a false origin interpolation.");
        links.update(java.util.Map.of(AnatomyRegion.LEFT_FOREARM,linkA),10);
        require(!links.interpolate(.5).containsKey(AnatomyRegion.RIGHT_PALM),
            "Regions removed from the authoritative snapshot must not persist as stale client geometry.");

        java.util.EnumMap<AnatomyRegion,BodyPose.MeshPose> mutable=
            new java.util.EnumMap<>(AnatomyRegion.class);
        mutable.put(region,first);
        BodyPoseSnapshots defensive=new BodyPoseSnapshots();
        defensive.update(mutable,1);
        mutable.put(region,third);
        require(defensive.interpolate(1).get(region).resolvedLocalCenter()
                .distanceTo(first.resolvedLocalCenter())<1.0e-9,
            "The interpolation buffer must own its snapshot rather than retaining a mutable caller map.");
    }

}
