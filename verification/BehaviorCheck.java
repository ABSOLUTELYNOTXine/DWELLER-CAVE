package io.github.lexlavelock.vorax;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

/** Deterministic checks for the three profiles and their persistent social records. */
public final class BehaviorCheck {
    private BehaviorCheck(){}

    public static void main(String[] args){
        checkStunModifierId();
        checkSurfaceAttachmentStates();
        checkAnatomyGeometry();
        checkAnatomyKinematics();
        checkAnatomyRegions();
        checkAnatomyShapeQueries();
        checkAnatomyPoseSnapshot();
        checkHeadPoseRotationalSweep();
        checkBodyFrames();
        checkBodyFrameRebasing();
        checkBodyPoseRestAnchors();
        checkBodyPoseArticulatedTransforms();
        checkBodyPoseSimulation();
        checkHeadSearchMemory();
        checkVisionModel();
        checkAggressiveFlankPolicy();
        checkNoiseProfile();
        checkWildlifePreyKinds();
        checkAmbientEvidence();
        checkPreyCommitment();
        checkIdleWanderRouteExhaustion();
        checkBodySupportBalance();
        checkBodyPoseCodec();
        checkBodyPoseSnapshots();
        checkObstacleJumpTimeline();
        checkBlockInteractionGeometry();
        checkShelterDoorMemory();
        checkProfiles();
        checkMemoryThresholdsAndRoundTrip();
        checkMemoryBound();
        System.out.println("Checked six-way body frames, hierarchical torso/neck/head pivots, posture anchor transitions, gait phase, turn inertia, remembered head search after target loss, impact compression, support-balance masks, spring recovery, surface route states, door geometry, glass depth, shelter-door memory and behavior profiles.");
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

    private static void checkAnatomyGeometry(){
        require(AnatomyGeometry.all().size()==23,
            "the common anatomy catalog must retain every major mesh and decorative plane");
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

        org.joml.Quaternionf diagonal=new org.joml.Quaternionf().rotationY((float)(Math.PI*.25));
        net.minecraft.world.phys.AABB broadPhaseOnly=
            new net.minecraft.world.phys.AABB(.32,-.03,-.38,.38,.03,-.32);
        require(AnatomyGeometry.worldBounds(AnatomyGeometry.JAW,net.minecraft.world.phys.Vec3.ZERO,diagonal)
                .intersects(broadPhaseOnly),
            "the rotated jaw broad phase must include its world-axis projection");
        require(!AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,
                net.minecraft.world.phys.Vec3.ZERO,diagonal,broadPhaseOnly),
            "the OBB narrow phase must reject a block inside only the empty broad-phase corner");

        net.minecraft.world.phys.AABB alongJaw=
            new net.minecraft.world.phys.AABB(.07,-.03,-.13,.13,.03,-.07);
        require(AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,
                net.minecraft.world.phys.Vec3.ZERO,diagonal,alongJaw),
            "the OBB narrow phase must retain a block that intersects the rotated jaw itself");
        require(!AnatomyGeometry.intersectsAabb(AnatomyGeometry.FRINGE,
                net.minecraft.world.phys.Vec3.ZERO,diagonal,alongJaw),
            "zero-depth decorative planes must not become solid world colliders");

        net.minecraft.world.phys.AABB thinBarrier=
            new net.minecraft.world.phys.AABB(-.02,-.08,-.05,.02,.08,.05);
        net.minecraft.world.phys.Vec3 sweepStart=new net.minecraft.world.phys.Vec3(-1,0,0);
        net.minecraft.world.phys.Vec3 sweepEnd=new net.minecraft.world.phys.Vec3(1,0,0);
        require(!AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,sweepStart,
                new org.joml.Quaternionf(),thinBarrier)&&
                !AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,sweepEnd,
                    new org.joml.Quaternionf(),thinBarrier),
            "the thin barrier must be clear of both endpoint poses");
        require(AnatomyGeometry.sweptIntersectsAabb(AnatomyGeometry.JAW,
                sweepStart,sweepEnd,new org.joml.Quaternionf(),thinBarrier),
            "the continuous OBB sweep must detect a thin barrier between endpoint poses");

        net.minecraft.world.phys.AABB offsetBarrier=
            new net.minecraft.world.phys.AABB(-.02,-.08,.70,.02,.08,.75);
        require(!AnatomyGeometry.sweptIntersectsAabb(AnatomyGeometry.JAW,
                sweepStart,sweepEnd,new org.joml.Quaternionf(),offsetBarrier),
            "the continuous OBB sweep must preserve separation on the perpendicular axis");
        require(!AnatomyGeometry.sweptIntersectsAabb(AnatomyGeometry.FRINGE,
                sweepStart,sweepEnd,new org.joml.Quaternionf(),thinBarrier),
            "zero-depth decorative planes must not participate in swept world collision");

        org.joml.Quaternionf quarterTurn=
            new org.joml.Quaternionf().rotationY((float)(Math.PI*.5));
        net.minecraft.world.phys.AABB rotationalBarrier=
            new net.minecraft.world.phys.AABB(.28,-.04,.28,.32,.04,.32);
        require(!AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,
                net.minecraft.world.phys.Vec3.ZERO,new org.joml.Quaternionf(),rotationalBarrier)&&
                !AnatomyGeometry.intersectsAabb(AnatomyGeometry.JAW,
                    net.minecraft.world.phys.Vec3.ZERO,quarterTurn,rotationalBarrier),
            "the rotational barrier must be clear at both endpoint orientations");
        require(AnatomyGeometry.sweptIntersectsAabb(AnatomyGeometry.JAW,
                net.minecraft.world.phys.Vec3.ZERO,net.minecraft.world.phys.Vec3.ZERO,
                new org.joml.Quaternionf(),quarterTurn,rotationalBarrier),
            "the conservative rotational sweep must detect the intermediate head orientation");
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

    private static void checkAnatomyPoseSnapshot(){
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
                require(anatomy.regionCount()==18,
                    "the server pose must expose six central meshes and twelve separately solved appendage meshes");

                net.minecraft.world.phys.Vec3 hip=body.torso().localCenter();
                net.minecraft.world.phys.Vec3 neckPivot=body.neckAnchorLocal();
                net.minecraft.world.phys.Vec3 headPivot=body.headAnchorLocal();
                net.minecraft.world.phys.Vec3 spine=hip.lerp(neckPivot,.36);

                require(AnatomyPose.worldCollisionRegions().equals(
                        java.util.List.of(AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE)),
                    "only skull and fixed facial meshes may collide with the world");
                require(!AnatomyPose.worldCollisionRegions().contains(AnatomyRegion.NECK)&&
                        !AnatomyPose.worldCollisionRegions().contains(AnatomyRegion.TORSO)&&
                        !AnatomyPose.worldCollisionRegions().contains(AnatomyRegion.WAIST),
                    "neck and torso must remain non-colliding articulated links");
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
                require(!anatomy.headPathClear(sweepDelta,java.util.List.of(thinHeadObstacle)),
                    "a swept head obstruction must reject the proposed translation");
                require(anatomy.headPathClear(sweepDelta,java.util.List.of()),
                    "an empty block-shape set must preserve an unobstructed head translation");

                AnatomyPose.PartPose waist=anatomy.require(AnatomyRegion.WAIST);
                AnatomyPose.PartPose torso=anatomy.require(AnatomyRegion.TORSO);
                AnatomyPose.PartPose neck=anatomy.require(AnatomyRegion.NECK);
                AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
                AnatomyPose.PartPose muzzle=anatomy.require(AnatomyRegion.MUZZLE);
                AnatomyPose.PartPose bridge=anatomy.require(AnatomyRegion.BRIDGE);
                net.minecraft.world.phys.Vec3 waistCenter=hip.lerp(spine,.5);
                net.minecraft.world.phys.Vec3 torsoCenter=spine.lerp(neckPivot,.5);
                net.minecraft.world.phys.Vec3 neckCenter=neckPivot.lerp(headPivot,.5);

                require(waist.anchorLocalCenter().equals(hip)&&
                        torso.anchorLocalCenter().distanceTo(spine)<1.0e-8&&
                        neck.anchorLocalCenter().distanceTo(neckPivot)<1.0e-8&&
                        skull.anchorLocalCenter().equals(body.head().localCenter()),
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

                net.minecraft.world.phys.Vec3 muzzleOffset=new net.minecraft.world.phys.Vec3(0,-2/12.0,7/12.0);
                org.joml.Vector3f muzzleLocalOffset=new org.joml.Vector3f(
                    (float)muzzleOffset.x,(float)muzzleOffset.y,(float)muzzleOffset.z);
                skull.localOrientation().transform(muzzleLocalOffset);
                net.minecraft.world.phys.Vec3 expectedMuzzle=body.head().localCenter().add(
                    muzzleLocalOffset.x,muzzleLocalOffset.y,muzzleLocalOffset.z);
                require(muzzle.anchorLocalCenter().equals(headPivot)&&
                        muzzle.resolvedLocalCenter().distanceTo(expectedMuzzle)<1.0e-8,
                    "the muzzle region must use the renderer's exact skull-relative translation");

                float bridgeSlope=(float)Math.atan2(2.0,6.0);
                org.joml.Quaternionf bridgeJoint=new org.joml.Quaternionf().rotationX(bridgeSlope);
                org.joml.Quaternionf expectedBridgeLocal=new org.joml.Quaternionf(
                    skull.localOrientation()).mul(bridgeJoint).normalize();
                net.minecraft.world.phys.Vec3 bridgeOffset=new net.minecraft.world.phys.Vec3(
                    0,-1/12.0,10/12.0);
                org.joml.Vector3f bridgeBase=new org.joml.Vector3f(
                    (float)bridgeOffset.x,(float)bridgeOffset.y,(float)bridgeOffset.z);
                org.joml.Vector3f bridgeJointOffset=bridgeJoint.transform(
                    new org.joml.Vector3f(0f,-1f/12f,-3.5f/12f));
                bridgeBase.add(bridgeJointOffset);
                skull.localOrientation().transform(bridgeBase);
                net.minecraft.world.phys.Vec3 expectedBridge=body.head().localCenter().add(
                    bridgeBase.x,bridgeBase.y,bridgeBase.z);
                org.joml.Vector3f actualBridgeForward=bridge.localOrientation().transform(
                    new org.joml.Vector3f(0,0,1));
                org.joml.Vector3f expectedBridgeForward=expectedBridgeLocal.transform(
                    new org.joml.Vector3f(0,0,1));
                double bridgeCenterError=bridge.resolvedLocalCenter().distanceTo(expectedBridge);
                double bridgeOrientationError=new net.minecraft.world.phys.Vec3(
                    actualBridgeForward.x,actualBridgeForward.y,actualBridgeForward.z).distanceTo(
                    new net.minecraft.world.phys.Vec3(
                        expectedBridgeForward.x,expectedBridgeForward.y,expectedBridgeForward.z));
                require(bridge.anchorLocalCenter().equals(headPivot),
                    "the bridge anchor must be the authoritative skull pivot");
                require(bridgeCenterError<1.0e-6,
                    "bridge centre must match the renderer's two-stage translation; error="+bridgeCenterError+
                        ", expected="+expectedBridge+", actual="+bridge.resolvedLocalCenter());
                require(bridgeOrientationError<1.0e-5,
                    "bridge axis must match the renderer's slope composed with skull orientation; error="+
                        bridgeOrientationError+", expected="+expectedBridgeForward+", actual="+actualBridgeForward);

                AnatomyPose.PartPose[] central={waist,torso,neck,skull,muzzle,bridge};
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
                        anatomy.region(AnatomyRegion.JAW).isEmpty(),
                    "fixed muzzle and bridge meshes must have authoritative regions while the animated jaw stays unresolved");
                require(anatomy.worldBounds(AnatomyRegion.LEFT_PALM).isPresent()&&
                        anatomy.worldBounds(AnatomyRegion.MUZZLE).isPresent()&&
                        anatomy.worldBounds(AnatomyRegion.JAW).isEmpty(),
                    "only solved regions may publish world bounds, including fixed facial meshes");
                require(!anatomy.contains(AnatomyRegion.MUZZLE,skull.worldCenter())&&
                        !anatomy.intersectsSegment(AnatomyRegion.JAW,
                            skull.worldCenter(),torso.worldCenter()),
                    "unresolved facial queries must fail closed");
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
    }

    private static void checkHeadPoseRotationalSweep(){
        BodyFrame frame=BodyFrame.of(net.minecraft.world.phys.Vec3.ZERO,
            net.minecraft.core.Direction.DOWN,0,0);
        BodyPose startBody=BodyPose.rest(frame,Hunter.TALL);
        net.minecraft.world.phys.Vec3 torso=startBody.torso().localCenter();
        net.minecraft.world.phys.Vec3 neck=startBody.neckAnchorLocal();
        net.minecraft.world.phys.Vec3 head=startBody.headAnchorLocal();
        BodyPose endBody=BodyPose.fromLocal(frame,torso,neck,head,
            net.minecraft.world.phys.Vec3.ZERO,net.minecraft.world.phys.Vec3.ZERO,
            new net.minecraft.world.phys.Vec3(0,1.57079632679,0));
        BodyPose midBody=BodyPose.fromLocal(frame,torso,neck,head,
            net.minecraft.world.phys.Vec3.ZERO,net.minecraft.world.phys.Vec3.ZERO,
            new net.minecraft.world.phys.Vec3(0,.78539816339,0));
        AnatomyPose start=startBody.anatomy(),end=endBody.anatomy(),middle=midBody.anatomy();
        AnatomyPose.PartPose middleBridge=middle.require(AnatomyRegion.BRIDGE);
        net.minecraft.world.phys.Vec3 center=middleBridge.worldCenter();
        net.minecraft.world.phys.AABB obstacle=new net.minecraft.world.phys.AABB(
            center.x-.008,center.y-.008,center.z-.008,
            center.x+.008,center.y+.008,center.z+.008);
        AnatomyPose.PartPose startBridge=start.require(AnatomyRegion.BRIDGE);
        AnatomyPose.PartPose endBridge=end.require(AnatomyRegion.BRIDGE);
        require(!AnatomyGeometry.intersectsAabb(startBridge.geometry(),startBridge.worldCenter(),
                startBridge.worldOrientation(),obstacle)&&
                !AnatomyGeometry.intersectsAabb(endBridge.geometry(),endBridge.worldCenter(),
                    endBridge.worldOrientation(),obstacle),
            "the rotational obstacle must clear both endpoint head poses");
        require(start.sweptHeadIntersects(end,obstacle),
            "the rotational head sweep must detect a block between clear endpoint orientations");
        require(start.sweptHeadBounds(end).orElseThrow().intersects(obstacle),
            "the rotational head broad phase must include the intermediate swept volume");
        require(!start.headPathClear(end,java.util.List.of(obstacle)),
            "the anatomy-pose path query must reject intermediate rotational head collision");
        require(start.headPathClear(end,java.util.List.of()),
            "the rotational head path must remain clear without block obstacles");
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
                require(new net.minecraft.world.phys.Vec3(x.x,x.y,x.z).distanceToSqr(right)<1.0e-8,
                    "body-frame quaternion must map local X to lateral axis");
                require(new net.minecraft.world.phys.Vec3(y.x,y.y,y.z).distanceToSqr(up)<1.0e-8,
                    "body-frame quaternion must map local Y to support normal");
                require(new net.minecraft.world.phys.Vec3(z.x,z.y,z.z).distanceToSqr(forward)<1.0e-8,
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
        net.minecraft.world.phys.Vec3 parentHead=BodyPose.rotateAround(
            torso,head,BodyPose.orientation(torsoRotation));
        net.minecraft.world.phys.Vec3 expectedHead=BodyPose.rotateAround(
            expectedNeck,parentHead,BodyPose.orientation(neckRotation));
        require(pose.neckAnchorLocal().distanceTo(expectedNeck)<1.0e-8,
            "authoritative neck anchor must rotate around the torso pivot first");
        require(pose.headAnchorLocal().distanceTo(expectedHead)<1.0e-8,
            "authoritative head anchor must rotate around the transformed neck pivot");
        require(pose.neckWorld().distanceTo(frame.toWorld(expectedNeck))<1.0e-8&&
                pose.headWorld().distanceTo(frame.toWorld(expectedHead))<1.0e-8,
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

    private static void checkAggressiveFlankPolicy(){
        net.minecraft.world.phys.Vec3 look=new net.minecraft.world.phys.Vec3(0,0,1);
        net.minecraft.world.phys.Vec3 movement=new net.minecraft.world.phys.Vec3(.2,0,1);
        net.minecraft.world.phys.Vec3 fallback=new net.minecraft.world.phys.Vec3(1,0,0);
        net.minecraft.world.phys.Vec3 heading=AggressiveFlank.heading(look,movement,fallback);
        require(heading.z>.95&&heading.x>0&&Math.abs(heading.length()-1)<1.0e-6,
            "flank heading must blend forward movement without losing the player's facing direction");

        net.minecraft.world.phys.Vec3 player=net.minecraft.world.phys.Vec3.ZERO;
        net.minecraft.world.phys.Vec3 behind=new net.minecraft.world.phys.Vec3(0,0,-9);
        net.minecraft.world.phys.Vec3 front=new net.minecraft.world.phys.Vec3(0,0,9);
        net.minecraft.world.phys.Vec3 side=new net.minecraft.world.phys.Vec3(9,0,0);
        require(AggressiveFlank.viable(player,look,behind,12),
            "a reachable point in the player's rear hemisphere must be a valid flank candidate");
        require(!AggressiveFlank.viable(player,look,front,12)&&
                !AggressiveFlank.viable(player,look,side,12),
            "front-facing and purely lateral destinations must not be accepted as rear cut-offs");
        require(!AggressiveFlank.viable(player,look,new net.minecraft.world.phys.Vec3(0,0,-4),12)&&
                !AggressiveFlank.viable(player,look,new net.minecraft.world.phys.Vec3(0,0,-16),12),
            "flank destinations must stay inside the bounded cut-off distance band");
        require(!AggressiveFlank.viable(player,look,behind,Double.POSITIVE_INFINITY),
            "unbounded route costs must be rejected rather than selected");

        double shortHidden=AggressiveFlank.score(player,look,behind,10,2,true);
        double longOpen=AggressiveFlank.score(player,look,behind,18,12,false);
        require(Double.isFinite(shortHidden)&&shortHidden>longOpen,
            "the planner must prefer a shorter, darker, occluded connected route");
        require(AggressiveFlank.score(player,look,front,10,0,false)==Double.NEGATIVE_INFINITY,
            "the score must reject a destination in front of the player's view");
        net.minecraft.world.phys.Vec3 verticalView=AggressiveFlank.heading(
            new net.minecraft.world.phys.Vec3(0,1,0),
            new net.minecraft.world.phys.Vec3(0,0,.5),
            new net.minecraft.world.phys.Vec3(0,0,1));
        require(verticalView.z>.99&&Math.abs(verticalView.length()-1)<1.0e-6,
            "a vertical camera pitch must fall back to horizontal travel direction for ground cut-offs");
    }

    private static void checkVisionModel(){
        net.minecraft.world.phys.Vec3 origin=net.minecraft.world.phys.Vec3.ZERO;
        BodyFrame floor=BodyFrame.of(origin,net.minecraft.core.Direction.DOWN,0,0);
        net.minecraft.world.phys.Vec3 forward=VisionModel.forward(floor,0);
        require(VisionModel.zone(origin,floor,0,origin.add(forward.scale(12)))==VisionModel.Zone.PRIMARY,
            "the centre of the forward view must be in the primary cone");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(10,0,6))==VisionModel.Zone.PRIMARY,
            "a target near the primary cone boundary must remain visible");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(12,0,0))==VisionModel.Zone.PERIPHERAL,
            "a side target must enter the delayed peripheral cone");
        require(VisionModel.zone(origin,forward,floor.up(),origin.add(0,0,-12))==VisionModel.Zone.OUTSIDE,
            "a target directly behind must not be detected by vision");
        require(VisionModel.zone(origin,floor,90,origin.add(-12,0,0))==VisionModel.Zone.PRIMARY,
            "the view cone must follow relative head yaw rather than fixed world axes");
        require(VisionModel.zone(origin,floor,0,origin.add(0,12,0))==VisionModel.Zone.OUTSIDE&&
                VisionModel.zone(origin,floor,0,origin.add(0,-12,0))==VisionModel.Zone.OUTSIDE,
            "a vertically aligned target must not enter the horizontal head's elevation band");

        BodyFrame wall=BodyFrame.of(origin,net.minecraft.core.Direction.EAST,0,1);
        net.minecraft.world.phys.Vec3 wallForward=VisionModel.forward(wall,0);
        require(wallForward.dot(new net.minecraft.world.phys.Vec3(0,1,0))>.999,
            "a wall-climbing head must look along the vertical direction selected by the support frame");
        require(VisionModel.zone(origin,wall,0,origin.add(0,12,0))==VisionModel.Zone.PRIMARY,
            "a wall-climbing Hunter must recognize a target in front of its support-frame view");
        require(VisionModel.zone(origin,wall,0,origin.add(0,-12,0))==VisionModel.Zone.OUTSIDE,
            "a wall-climbing Hunter must not recognize a target directly behind its view vector");
        require(VisionModel.zone(origin,wall,0,origin.add(12,0,0))==VisionModel.Zone.OUTSIDE,
            "the wall's support-normal direction must remain outside the elevation band");

        BodyFrame ceiling=BodyFrame.of(origin,net.minecraft.core.Direction.UP,90,0);
        net.minecraft.world.phys.Vec3 ceilingForward=VisionModel.forward(ceiling,0);
        require(VisionModel.zone(origin,ceiling,0,origin.add(ceilingForward.scale(8)))==VisionModel.Zone.PRIMARY,
            "the same support-plane field must remain valid when attached to a ceiling");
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
            "wildlife bites must use the dedicated non-lethal-to-large-prey damage scale");
        require(WildlifePrey.biteDamage(0.0f)==3.0f,
            "wildlife damage must retain a safe minimum");
    }

    private static void checkAmbientEvidence(){
        require(BehaviorRules.freshEvidence(15,14,20,160),
            "a new, recent scent or sound record must be available");
        require(!BehaviorRules.freshEvidence(14,14,20,160),
            "an already-consumed sensory record must not be replayed");
        require(!BehaviorRules.freshEvidence(1,0,200,160),
            "expired sensory evidence must not trigger an investigation");
        require(!BehaviorRules.freshEvidence(21,0,20,160),
            "future-dated sensory evidence must be rejected");
    }

    private static void checkPreyCommitment(){
        require(!BehaviorRules.mayScanForReplacement(true,false,false,true),
            "retreat must keep its valid prey instead of switching on a routine scan");
        require(!BehaviorRules.mayScanForReplacement(false,true,false,true),
            "a committed stare-down must not silently switch prey");
        require(!BehaviorRules.mayScanForReplacement(false,false,true,true),
            "a hunter in a hiding corner must not replace a valid prey during its cover/listen sequence");
        require(BehaviorRules.mayScanForReplacement(true,false,false,false),
            "an invalid prey must allow reacquisition during retreat");
        require(BehaviorRules.mayScanForReplacement(false,true,false,false),
            "an invalid prey must allow reacquisition during a stare-down");
        require(!BehaviorRules.mayScanForReplacement(false,false,false,true),
            "open stalking must keep its chosen prey until that prey becomes invalid");

        require(BehaviorRules.nearbyCueWithinRememberedRange(8.99)&&
                BehaviorRules.nearbyCueWithinRememberedRange(9.0),
            "nearby vocal cues may use the remembered point at or inside their nine-block range");
        require(!BehaviorRules.nearbyCueWithinRememberedRange(9.01)&&
                !BehaviorRules.nearbyCueWithinRememberedRange(Double.NaN)&&
                !BehaviorRules.nearbyCueWithinRememberedRange(Double.POSITIVE_INFINITY),
            "nearby vocal cues must reject expired, non-finite or out-of-range evidence");

        require(BehaviorRules.mayInvestigateRememberedDoor(true,true,12,40),
            "a familiar wooden door may be investigated from fresh remembered evidence");
        require(!BehaviorRules.mayInvestigateRememberedDoor(true,false,12,40)&&
                !BehaviorRules.mayInvestigateRememberedDoor(false,true,12,40)&&
                !BehaviorRules.mayInvestigateRememberedDoor(true,true,41,40),
            "familiar-door investigation must require a known player, a known door and fresh evidence");
        net.minecraft.world.phys.Vec3 hiddenLive=new net.minecraft.world.phys.Vec3(100,64,0);
        net.minecraft.world.phys.Vec3 remembered=new net.minecraft.world.phys.Vec3(4,64,0);
        net.minecraft.world.phys.Vec3 soundPoint=new net.minecraft.world.phys.Vec3(6,64,0);
        require(BehaviorRules.perceivedEvidencePoint(false,hiddenLive,remembered,soundPoint)
                .equals(soundPoint),
            "a hidden player with fresh sound must be ranked at the sound source, not live coordinates");
        require(BehaviorRules.perceivedEvidencePoint(false,hiddenLive,remembered,null)
                .equals(remembered),
            "a hidden player without new sound must fall back to the last confirmed position");
        require(BehaviorRules.perceivedEvidencePoint(true,hiddenLive,remembered,soundPoint)
                .equals(hiddenLive),
            "a visible player may be ranked at the current observed position");
        require(BehaviorRules.perceivedEvidencePoint(false,hiddenLive,null,null)==null&&
                BehaviorRules.perceivedEvidencePoint(false,new net.minecraft.world.phys.Vec3(
                    Double.NaN,0,0),null,null)==null,
            "unseen targets without valid evidence must not be given fabricated route coordinates");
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

    private static void checkObstacleJumpTimeline(){
        net.minecraft.world.phys.Vec3 start=new net.minecraft.world.phys.Vec3(1,64,2);
        net.minecraft.world.phys.Vec3 end=new net.minecraft.world.phys.Vec3(5,64,2);
        ObstacleJump jump=new ObstacleJump(start,end,
            new net.minecraft.core.BlockPos(3,64,2),15,.8);
        require(jump.at(0).distanceToSqr(start)<1.0e-10,
            "Obstacle jump must begin at its actual takeoff point.");
        require(jump.at(15).distanceToSqr(end)<1.0e-10,
            "Obstacle jump must finish at the validated landing point.");
        require(jump.at(-2).distanceToSqr(start)<1.0e-10&&
                jump.at(20).distanceToSqr(end)<1.0e-10,
            "Sampling outside the jump duration must clamp to its endpoints.");
        require(Math.abs(jump.at(3).y-(start.y+.8))<1.0e-9&&
                Math.abs(jump.at(12).y-(start.y+.8))<1.0e-9&&
                jump.at(13).y<jump.at(12).y,
            "Takeoff, cruise and eased landing must preserve the staged vertical profile.");
        double previousX=start.x;
        for(int tick=1;tick<=15;tick++){
            net.minecraft.world.phys.Vec3 point=jump.at(tick);
            require(point.x>=previousX-1.0e-9,
                "Obstacle-jump interpolation must never reverse horizontal progress.");
            previousX=point.x;
        }
        boolean rejected=false;
        try{
            new ObstacleJump(start,end,new net.minecraft.core.BlockPos(3,64,2),2,.8);
        }catch(IllegalArgumentException expected){
            rejected=true;
        }
        require(rejected,"Obstacle jump must reject a trajectory with too few ticks.");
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
        require(BehaviorProfile.CURIOUS.displayName().equals("calm"),"legacy profile zero must display as calm");
        require(BehaviorProfile.ORDINARY.displayName().equals("ordinary"),"ordinary profile display name");
        require(BehaviorProfile.AGGRESSIVE.displayName().equals("aggressive"),"aggressive profile display name");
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
}
