package io.github.lexlavelock.vorax;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Deterministic checks for the three profiles and their persistent social records. */
public final class BehaviorCheck {
    private BehaviorCheck(){}

    public static void main(String[] args){
        checkStunModifierId();
        checkSurfaceAttachmentStates();
        checkAnatomyGeometry();
        checkAnatomyRegions();
        checkAnatomyShapeQueries();
        checkAnatomyPoseSnapshot();
        checkBodyFrames();
        checkBodyFrameRebasing();
        checkBodyPoseRestAnchors();
        checkBodyPoseArticulatedTransforms();
        checkBodyPoseSimulation();
        checkHeadSearchMemory();
        checkVisionModel();
        checkNoiseProfile();
        checkPreyCommitment();
        checkAggressiveFlankScoring();
        checkAggressiveFlankRouteBudget();
        checkAggressiveFlankDeadline();
        checkIdleWanderRouteExhaustion();
        checkIdleWanderPauseActions();
        checkBodySupportBalance();
        checkBlockInteractionGeometry();
        checkShelterDoorMemory();
        checkProfiles();
        checkProfilePolicies();
        checkCornerPeekPolicies();
        checkMemoryThresholdsAndRoundTrip();
        checkMemoryBound();
        System.out.println("Checked common texel-grid anatomy dimensions, 19-region parent hierarchy, oriented mesh bounds / point / segment queries, shared immutable AnatomyPose anchors, nearest-region ray ordering and fail-closed unresolved regions, axis-permuted palm / protected jaw extents, six-way body frames, hierarchical torso/neck/head pivots, posture anchor transitions, gait phase, turn inertia, remembered head search after target loss, impact compression, support-balance masks, spring recovery, surface route states, targetless listening/sniffing pause policy, door geometry, glass depth, shelter-door memory and behavior profiles.");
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

    private static void checkAnatomyPoseSnapshot(){
        for(net.minecraft.core.Direction support:net.minecraft.core.Direction.values()){
            BodyFrame frame=BodyFrame.of(
                new net.minecraft.world.phys.Vec3(12,64,-8),support,37,0);
            for(int posture=Hunter.TALL;posture<=Hunter.LOOM;posture++){
                BodyPose body=BodyPose.rest(frame,posture);
                AnatomyPose anatomy=body.anatomy();
                require(anatomy.regionCount()==5,
                    "the authoritative snapshot must expose torso, neck, skull, muzzle and bridge transforms");
                require(AnatomyPose.worldCollisionRegions().equals(java.util.List.of(
                        AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE)),
                    "only skull, muzzle and bridge may participate in the hard world collider");
                AnatomyPose.PartPose torso=anatomy.require(AnatomyRegion.TORSO);
                AnatomyPose.PartPose neck=anatomy.require(AnatomyRegion.NECK);
                AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
                AnatomyPose.PartPose muzzle=anatomy.require(AnatomyRegion.MUZZLE);
                AnatomyPose.PartPose bridge=anatomy.require(AnatomyRegion.BRIDGE);

                require(torso.anchorLocalCenter().equals(body.torso().localCenter())&&
                        neck.anchorLocalCenter().equals(body.neck().localCenter())&&
                        skull.anchorLocalCenter().equals(body.head().localCenter()),
                    "anatomy snapshot must retain the exact synchronized local anchors");
                require(torso.resolvedLocalCenter().distanceTo(body.torso().localCenter())<1.0e-8&&
                        neck.resolvedLocalCenter().distanceTo(body.neckAnchorLocal())<1.0e-8&&
                        skull.resolvedLocalCenter().distanceTo(body.headAnchorLocal())<1.0e-8,
                    "anatomy snapshot must retain the same resolved parent-pivot centers as BodyPose");
                require(torso.worldCenter().distanceTo(body.torsoWorld())<1.0e-8&&
                        neck.worldCenter().distanceTo(body.neckWorld())<1.0e-8&&
                        skull.worldCenter().distanceTo(body.headWorld())<1.0e-8,
                    "anatomy snapshot world centers must equal the synchronized support-frame centers");

                require(muzzle.anchorLocalCenter().distanceTo(body.headAnchorLocal())<1.0e-8&&
                        bridge.anchorLocalCenter().distanceTo(body.headAnchorLocal())<1.0e-8,
                    "facial collision regions must remain anchored to the resolved head pivot");
                for(AnatomyPose.PartPose part:new AnatomyPose.PartPose[]{torso,neck,skull,muzzle,bridge}){
                    require(part.worldBounds().contains(part.worldCenter()),
                        "each authoritative anchor must lie inside its oriented geometry bounds");
                    require(part.contains(part.worldCenter()),
                        "each authoritative anchor must pass its own oriented narrow-phase point query");
                    require(Math.abs(part.worldOrientation().lengthSquared()-1)<1.0e-5,
                        "each authoritative world orientation must be normalized");
                    org.joml.Vector3f forward=part.worldOrientation().transform(
                        new org.joml.Vector3f(0,0,1));
                    net.minecraft.world.phys.Vec3 start=part.worldCenter().subtract(
                        forward.x*1.5,forward.y*1.5,forward.z*1.5);
                    net.minecraft.world.phys.Vec3 end=part.worldCenter().add(
                        forward.x*1.5,forward.y*1.5,forward.z*1.5);
                    require(part.intersectsSegment(start,end),
                        "a world segment through an authoritative region center must intersect its mesh");
                }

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
                for(AnatomyPose.PartPose candidate:new AnatomyPose.PartPose[]{
                        torso,neck,skull,muzzle,bridge}){
                    java.util.OptionalDouble fraction=candidate.intersectionFraction(rayStart,rayEnd);
                    if(fraction.isPresent()&&fraction.getAsDouble()<expectedFraction){
                        expectedFraction=fraction.getAsDouble();
                        expectedRegion=candidate.region();
                    }
                }
                require(expectedRegion!=null,
                    "a ray through the skull anchor must intersect at least one solved body region");
                AnatomyPose.RayHit rayHit=anatomy.rayPick(rayStart,rayEnd).orElseThrow(
                    ()->new AssertionError("ray through the skull anchor must hit a solved anatomy region"));
                require(rayHit.region()==expectedRegion&&
                        Math.abs(rayHit.fraction()-expectedFraction)<1.0e-8,
                    "ray selection must return the nearest intersected region for every posture");
                net.minecraft.world.phys.Vec3 expectedPoint=rayStart.add(
                    rayEnd.subtract(rayStart).scale(rayHit.fraction()));
                require(rayHit.point().distanceTo(expectedPoint)<1.0e-8,
                    "ray hit point must match the earliest normalized segment parameter");
                double outside=AnatomyGeometry.BODY.width()*.5+.12;
                net.minecraft.world.phys.Vec3 missCenter=skull.worldCenter().add(
                    skullRight.x*outside,skullRight.y*outside,skullRight.z*outside);
                net.minecraft.world.phys.Vec3 missStart=missCenter.subtract(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                net.minecraft.world.phys.Vec3 missEnd=missCenter.add(
                    skullForward.x*2,skullForward.y*2,skullForward.z*2);
                require(anatomy.rayPick(missStart,missEnd).isEmpty(),
                    "a parallel ray outside all solved part extents must not select a region");
        require(anatomy.region(AnatomyRegion.LEFT_PALM).isEmpty()&&
                        anatomy.region(AnatomyRegion.RIGHT_FOOT).isEmpty(),
                    "unsolved limb regions must remain absent rather than inventing transform data");
                require(anatomy.worldBounds(AnatomyRegion.SKULL).isPresent()&&
                        anatomy.worldBounds(AnatomyRegion.LEFT_PALM).isEmpty(),
                    "only regions with authoritative transforms may publish world bounds");
                require(!anatomy.contains(AnatomyRegion.LEFT_PALM,skull.worldCenter())&&
                        !anatomy.intersectsSegment(AnatomyRegion.RIGHT_FOOT,
                            skull.worldCenter(),torso.worldCenter()),
                    "unresolved limb queries must fail closed");
            }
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

        Vec3 torsoRotation=new Vec3(.21,-.15,.12);
        Vec3 neckRotation=new Vec3(-.18,.11,.24);
        Vec3 headRotation=new Vec3(.13,-.22,.09);
        BodyPose animated=BodyPose.fromLocal(frame,
            new Vec3(0,2.23,-.22),new Vec3(0,3.13,.178),new Vec3(0,3.217,.532),
            torsoRotation,neckRotation,headRotation);
        AnatomyPose animatedSnapshot=animated.anatomy();
        Quaternionf skullOrientation=new Quaternionf(BodyPose.orientation(torsoRotation))
            .mul(BodyPose.orientation(neckRotation))
            .mul(BodyPose.orientation(headRotation)).normalize();
        Vec3 headPivot=animated.headAnchorLocal();
        require(headPivot.distanceTo(animated.head().localCenter())>.01,
            "facial attachment test must exercise a transformed rather than neutral skull pivot");

        Vector3f muzzleOffset=new Vector3f(0,-2/12f,7/12f);
        skullOrientation.transform(muzzleOffset);
        Vec3 expectedMuzzle=headPivot.add(muzzleOffset.x,muzzleOffset.y,muzzleOffset.z);
        AnatomyPose.PartPose animatedMuzzle=animatedSnapshot.require(AnatomyRegion.MUZZLE);
        require(animatedMuzzle.resolvedLocalCenter().distanceTo(expectedMuzzle)<1.0e-8&&
                animatedMuzzle.worldCenter().distanceTo(frame.toWorld(expectedMuzzle))<1.0e-8,
            "muzzle collision geometry must follow the transformed skull pivot and its authored renderer offset");

        Quaternionf bridgeJoint=new Quaternionf().rotationX((float)Math.atan2(2.0,6.0));
        Vector3f bridgeOffset=new Vector3f(0,-1/12f,10/12f);
        Vector3f bridgeTail=new Vector3f(0,-1/12f,-3.5f/12f);
        bridgeJoint.transform(bridgeTail);
        bridgeOffset.add(bridgeTail);
        skullOrientation.transform(bridgeOffset);
        Vec3 expectedBridge=headPivot.add(bridgeOffset.x,bridgeOffset.y,bridgeOffset.z);
        AnatomyPose.PartPose animatedBridge=animatedSnapshot.require(AnatomyRegion.BRIDGE);
        require(animatedBridge.resolvedLocalCenter().distanceTo(expectedBridge)<1.0e-8&&
                animatedBridge.worldCenter().distanceTo(frame.toWorld(expectedBridge))<1.0e-8,
            "bridge collision geometry must follow the transformed skull pivot and authored hinge offset");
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

    private static void checkVisionModel(){
        net.minecraft.world.phys.Vec3 origin=net.minecraft.world.phys.Vec3.ZERO;
        require(VisionModel.zone(origin,0,new net.minecraft.world.phys.Vec3(0,0,12))==VisionModel.Zone.PRIMARY,
            "the centre of the forward view must be in the primary cone");
        require(VisionModel.zone(origin,0,new net.minecraft.world.phys.Vec3(10,0,6))==VisionModel.Zone.PRIMARY,
            "a target at the edge of the primary cone must remain visible");
        require(VisionModel.zone(origin,0,new net.minecraft.world.phys.Vec3(12,0,0))==VisionModel.Zone.PERIPHERAL,
            "a side target must enter the delayed peripheral cone");
        require(VisionModel.zone(origin,0,new net.minecraft.world.phys.Vec3(0,0,-12))==VisionModel.Zone.OUTSIDE,
            "a target directly behind must not be detected by vision");
        require(VisionModel.zone(origin,90,new net.minecraft.world.phys.Vec3(-12,0,0))==VisionModel.Zone.PRIMARY,
            "the view cone must follow head yaw rather than fixed world axes");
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
                new net.minecraft.world.phys.Vec3(.9,.0,2.2),.3)),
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
}
