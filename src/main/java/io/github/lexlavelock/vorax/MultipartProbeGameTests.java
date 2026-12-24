package io.github.lexlavelock.vorax;

import net.minecraft.nbt.CompoundTag;

import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side integration coverage for Forge multipart registration, packet target
 * resolution, Hunter's articulated OBB damage regions, and exactly-once delegation.
 * Live client rendering and a real connected player session remain separate checks.
 */
@GameTestHolder(Vorax.ID)
public final class MultipartProbeGameTests {
    private static final org.slf4j.Logger LOGGER =
        org.slf4j.LoggerFactory.getLogger(MultipartProbeGameTests.class);

    private MultipartProbeGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void multipartProbeRegistersAndRoutesDamage(GameTestHelper helper) {
        MultipartProbe probe = helper.spawn(Vorax.MULTIPART_PROBE.get(), new BlockPos(1, 2, 1));
        probe.setNoGravity(true);

        helper.runAtTickTime(1, () -> {
            PartEntity<?>[] parts = probe.getParts();
            require(parts.length == 3, "Probe must expose HEAD, NECK and TORSO parts.");

            Set<Integer> ids = new HashSet<>();
            for (PartEntity<?> part : parts) {
                require(ids.add(part.getId()), "Multipart child IDs must be unique.");
                require(part.getId() != probe.getId(), "A child ID must not collide with its parent ID.");
                require(helper.getLevel().getPartEntities().contains(part),
                    "Every child part must be registered in the server level.");
                require(helper.getLevel().getEntityOrPart(part.getId()) == part,
                    "The server must resolve each child ID back to its part.");
            }

            ServerLevel level = helper.getLevel();
            assertPacketTarget(level, parts[0], "HEAD");
            assertPacketTarget(level, parts[1], "NECK");
            assertPacketTarget(level, parts[2], "TORSO");

            PartEntity<?> head = parts[0];
            var headBounds = head.getBoundingBox();
            require(!probe.getBoundingBox().intersects(headBounds),
                "The head query region must not overlap the root pig AABB.");
            require(level.getEntities(probe, headBounds.inflate(0.01), entity -> entity == head)
                    .contains(head),
                "AABB queries must find a part even when the parent AABB is outside the query.");

            DamageSource damage = level.damageSources().generic();
            require(head.hurt(damage, 1.0F), "HEAD part must delegate damage to its parent.");
            assertHit(probe, "HEAD", 1);
        });

        helper.runAtTickTime(24, () -> {
            assertHit(probe, "HEAD", 1);
            require(probe.getParts()[1].hurt(helper.getLevel().damageSources().generic(), 1.0F),
                "NECK part must delegate damage to its parent.");
            assertHit(probe, "NECK", 2);
        });

        helper.runAtTickTime(47, () -> {
            assertHit(probe, "NECK", 2);
            require(probe.getParts()[2].hurt(helper.getLevel().damageSources().generic(), 1.0F),
                "TORSO part must delegate damage to its parent.");
            assertHit(probe, "TORSO", 3);
        });

        helper.runAtTickTime(70, () -> {
            assertHit(probe, "TORSO", 3);
            PartEntity<?>[] parts = probe.getParts();
            probe.discard();
            for (PartEntity<?> part : parts) {
                require(!helper.getLevel().getPartEntities().contains(part),
                    "Removing the parent must unregister all child parts.");
            }
            require(probe.isRemoved(), "The probe parent must be removed.");
            LOGGER.info("VORAX_GAMETEST_PASS: multipartProbeRegistersAndRoutesDamage");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void obstacleJumpPlansOneBlockRise(GameTestHelper helper) {
        // A full-width one-block wall forces Surface to describe an ascending
        // lip. The jump planner must produce a clear arc that lands beyond it.
        for (int x = 0; x <= 12; x++) {
            for (int z = 0; z <= 12; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
            }
        }
        for (int z = 0; z <= 12; z++) {
            helper.setBlock(new BlockPos(4, 2, z), Blocks.STONE.defaultBlockState());
        }

        Hunter hunter = helper.spawn(Vorax.TYPE.get(), new BlockPos(2, 2, 6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        hunter.setNoGravity(true);

        helper.runAtTickTime(1, () -> {
            hunter.setOnGround(true);
            BlockPos destination = helper.absolutePos(new BlockPos(8, 2, 6));
            ObstacleJump.Result attempt = ObstacleJump.findDetailed(hunter, destination);
            ObstacleJump plan = attempt.plan();
            require(plan != null, "One-block jump planner rejected the clear wall: " + attempt.rejection());
            require(plan.apex() >= 1.0 && plan.apex() <= 1.6,
                "The one-block jump must clear the obstacle without exceeding the bounded apex.");
            require(plan.end().x > 5.0,
                "The jump landing must be beyond the far side of the obstacle.");

            Vec3 prior = plan.at(0);
            for (int tick = 1; tick <= plan.ticks(); tick++) {
                Vec3 next = plan.at(tick);
                require(ObstacleJump.clear(hunter, prior, next),
                    "Every swept section of the one-block jump must clear blocks and fluids.");
                prior = next;
            }

            LOGGER.info("VORAX_GAMETEST_PASS: obstacleJumpPlansOneBlockRise");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 110)
    public static void hunterExecutesObstacleJumpOverOneBlockRise(GameTestHelper helper) {
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        for(int z=0;z<=12;z++)
            helper.setBlock(new BlockPos(4,2,z),Blocks.STONE.defaultBlockState());

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,6));
        hunter.setNoGravity(true);
        BlockPos destination=helper.absolutePos(new BlockPos(8,2,6));
        boolean[] started={false},sawJump={false},sawLanding={false};
        double startY=hunter.getY();
        double farWallX=helper.absolutePos(new BlockPos(5,2,6)).getX();
        double[] highestY={startY},furthestX={hunter.getX()};
        StringBuilder trace=new StringBuilder();

        helper.onEachTick(()->{
            if(!started[0])return;
            highestY[0]=Math.max(highestY[0],hunter.getY());
            furthestX[0]=Math.max(furthestX[0],hunter.getX());
            if(hunter.action()==Hunter.OBSTACLE_JUMP)sawJump[0]=true;
            if(hunter.action()==Hunter.LAND)sawLanding[0]=true;
            if(trace.length()<6000&&hunter.tickCount%4==0)
                trace.append(" t=").append(hunter.tickCount)
                    .append(" pos=").append(hunter.position())
                    .append(" action=").append(hunter.action())
                    .append(" state=").append(hunter.locomotionDebug());
        });

        helper.runAtTickTime(2,()->{
            hunter.stage(Hunter.Phase.HUNT);
            hunter.setOnGround(true);
            ObstacleJump.Result plan=ObstacleJump.findDetailed(hunter,destination);
            require(plan.plan()!=null,
                "The one-block obstacle must admit a jump plan: "+plan.rejection());
            require(hunter.startObstacleJump(destination),
                "The live locomotion controller rejected its validated jump: "+hunter.locomotionDebug());
            started[0]=true;
        });

        helper.runAtTickTime(48,()->{
            String state="position="+hunter.position()+" highestY="+highestY[0]+
                " furthestX="+furthestX[0]+" sawJump="+sawJump[0]+
                " sawLanding="+sawLanding[0]+" action="+hunter.action()+
                " trace="+trace;
            require(sawJump[0],"The controller never entered OBSTACLE_JUMP: "+state);
            require(highestY[0]>startY+.75,
                "The Hunter did not gain enough height relative to its actual world-space start: "+state);
            require(furthestX[0]>farWallX+.5,
                "The Hunter did not move its head collider beyond the far wall face at "+farWallX+": "+state);
            require(sawLanding[0],
                "The jump arc did not finish on its planned landing surface: "+state);
            require(Math.abs(hunter.getY()-startY)<.22,
                "The Hunter did not settle back onto its original landing floor at "+startY+": "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterExecutesObstacleJumpOverOneBlockRise");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 50)
    public static void glassBreachingRemovesOneBlockPerImpact(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)
            .set(true,level.getServer());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(1,2,1));
        BlockPos first=helper.absolutePos(new BlockPos(4,2,2));
        BlockPos second=helper.absolutePos(new BlockPos(4,2,3));
        helper.setBlock(new BlockPos(4,2,2),Blocks.GLASS.defaultBlockState());
        helper.setBlock(new BlockPos(4,2,3),Blocks.GLASS.defaultBlockState());
        hunter.setNoGravity(true);
        helper.runAtTickTime(1,()->{
            var state=level.getBlockState(first);
            require(state.is(GlassBreaching.BREACHABLE_GLASS),
                "Placed glass must be tagged as breachable: " + state);
            require(!state.hasBlockEntity()&&state.getFluidState().isEmpty()&&
                    state.getDestroySpeed(level,first)>=0,
                "Placed glass must have a valid non-special collision state.");
            require(state.canEntityDestroy(level,first,hunter),
                "Forge block state must permit this Hunter to break the glass.");
            require(net.minecraftforge.event.ForgeEventFactory.onEntityDestroyBlock(hunter,first,state),
                "Forge entity-destroy event must permit the test impact.");
            require(GlassBreaching.destroyOne(hunter,level,first),
                "The first valid glass impact must destroy its target block.");
            require(level.getBlockState(first).isAir(),
                "The struck glass block must be removed.");
            require(level.getBlockState(second).is(Blocks.GLASS),
                "A single impact must not remove the next block in the opening.");
            require(GlassBreaching.destroyOne(hunter,level,second),
                "The next impact must be able to destroy the next validated block.");
            require(level.getBlockState(second).isAir(),
                "The second glass block must only disappear on its own impact.");
            LOGGER.info("VORAX_GAMETEST_PASS: glassBreachingRemovesOneBlockPerImpact");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void surfaceFlankRouteUsesOnlyCaveOpening(GameTestHelper helper) {
        for(int x=1;x<=5;x++)for(int z=1;z<=9;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=5;y++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(1,y,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(3,y,z),Blocks.STONE.defaultBlockState());
            }
            for(int x=2;x<=4;x++){
                helper.setBlock(new BlockPos(x,y,1),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,y,9),Blocks.STONE.defaultBlockState());
            }
        }
        // One deliberate side opening is the only connection between rooms.
        for(int y=2;y<=6;y++)
            helper.setBlock(new BlockPos(3,y,5),Blocks.AIR.defaultBlockState());

        helper.runAtTickTime(1,()->{
            BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
            BlockPos target=helper.absolutePos(new BlockPos(4,2,5));
            Surface openCave=new Surface(helper.getLevel());
            Surface.Route openRoute=openCave.find(start,target,false,512);
            require(openRoute.reached(),
                "a rear flank waypoint behind a cave divider must be reachable through its only opening");
            boolean usedOpening=false;
            for(Surface.Step step:openRoute.steps()){
                require(openCave.open(step.pos()),
                    "a flank route may not enter a solid divider cell");
                usedOpening|=step.pos().getX()==helper.absolutePos(new BlockPos(3,2,5)).getX()&&
                    step.pos().getZ()==helper.absolutePos(new BlockPos(3,2,5)).getZ();
            }
            require(usedOpening,
                "the connected flank route must cross the deliberate cave opening rather than cut through the divider");

            for(int y=2;y<=6;y++)
                helper.setBlock(new BlockPos(3,y,5),Blocks.STONE.defaultBlockState());
            Surface sealedCave=new Surface(helper.getLevel());
            Surface.Route sealedRoute=sealedCave.find(start,target,false,512);
            require(!sealedRoute.reached(),
                "a fully sealed cave divider must reject the flank route instead of routing through solid blocks");
            LOGGER.info("VORAX_GAMETEST_PASS: surfaceFlankRouteUsesOnlyCaveOpening");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void cornerPeekRejectsBrokenOcclusionAndBlockedEyeGap(GameTestHelper helper) {
        helper.runAtTickTime(1,()->{
            BlockPos localFeet=new BlockPos(2,2,2);
            BlockPos feet=helper.absolutePos(localFeet);
            net.minecraft.core.Direction front=net.minecraft.core.Direction.SOUTH;
            Corner corner=new Corner(feet,front,1);
            BlockPos localWall=localFeet.relative(front,2);

            helper.setBlock(localFeet.below(),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.above(),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.above(2),Blocks.STONE.defaultBlockState());

            Surface intactSurface=new Surface(helper.getLevel());
            require(corner.intact(intactSurface),
                "a continuous two-block return wall with an open eye pocket must qualify as a hidden corner");

            helper.setBlock(localWall.above(2),Blocks.AIR.defaultBlockState());
            Surface brokenWall=new Surface(helper.getLevel());
            require(!corner.intact(brokenWall),
                "a missing upper return-wall block must invalidate the hiding corner");

            helper.setBlock(localWall.above(2),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.relative(corner.openSide()).above(),Blocks.STONE.defaultBlockState());
            Surface blockedEyes=new Surface(helper.getLevel());
            require(!corner.intact(blockedEyes),
                "a blocked eye pocket must invalidate the hiding corner even when the torso wall remains intact");

            LOGGER.info("VORAX_GAMETEST_PASS: cornerPeekRejectsBrokenOcclusionAndBlockedEyeGap");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void surfaceRouteTransitionsFloorWallCeiling(GameTestHelper helper) {
        for(int x=1;x<=5;x++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());
            }
        }

        helper.runAtTickTime(1,()->{
            Surface surface=new Surface(helper.getLevel());
            BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
            BlockPos end=helper.absolutePos(new BlockPos(3,5,5));
            Surface.Route route=surface.find(start,end,false,512);
            require(route.reached(),
                "A supported floor-to-wall-to-ceiling route must reach its target.");
            boolean floor=false,wall=false,ceiling=false;
            for(Surface.Step step:route.steps()){
                int support=surface.support(step.pos());
                require((support&(1<<step.face().ordinal()))!=0,
                    "Every route node must retain its declared support face: "+step);
                floor|=step.face()==net.minecraft.core.Direction.DOWN;
                wall|=step.face()==net.minecraft.core.Direction.EAST;
                ceiling|=step.face()==net.minecraft.core.Direction.UP;
            }
            require(floor&&wall&&ceiling,
                "The route must contain floor, east-wall and ceiling contacts.");
            LOGGER.info("VORAX_GAMETEST_PASS: surfaceRouteTransitionsFloorWallCeiling");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void caveEchoTravelsAroundCornerButNotThroughWall(GameTestHelper helper) {
        ServerLevel testLevel=helper.getLevel();
        BlockPos chamberOffset=new BlockPos(64,0,64);
        // GameTest structures may begin near a chunk edge. Explicitly load the
        // entire artificial cave before testing a sound path that must not
        // force-load chunks in normal gameplay.
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++)
            testLevel.getChunkAt(helper.absolutePos(chamberOffset.offset(x,3,z)));
        // The GameTest template is placed in natural terrain. Carve the
        // interior first so the only acoustic route is the deliberate gap.
        for(int x=1;x<12;x++)for(int y=2;y<=5;y++)for(int z=1;z<12;z++)
            helper.setBlock(chamberOffset.offset(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(chamberOffset.offset(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(x,6,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=5;y++)for(int i=0;i<=12;i++){
            helper.setBlock(chamberOffset.offset(0,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(12,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(i,y,0),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(i,y,12),Blocks.STONE.defaultBlockState());
        }
        // The divider blocks direct travel but has one opening around the corner.
        for(int y=2;y<=5;y++)for(int z=1;z<=11;z++)if(z!=10)
            helper.setBlock(chamberOffset.offset(6,y,z),Blocks.STONE.defaultBlockState());

        helper.runAtTickTime(1,()->{
            ServerLevel level=helper.getLevel();
            Vec3 source=helper.absolutePos(chamberOffset.offset(2,3,5)).getCenter();
            BlockPos listener=helper.absolutePos(chamberOffset.offset(10,3,5));
            var openField=CaveAcoustics.flood(level,source,24,8192);
            BlockPos opening=helper.absolutePos(chamberOffset.offset(6,3,10));
            BlockPos direct=helper.absolutePos(chamberOffset.offset(6,3,5));
            BlockPos sourceBlock=BlockPos.containing(source);
            require(level.getBlockState(sourceBlock).isAir()&&level.getBlockState(listener).isAir(),
                "The source and listener cells must be carved out as air.");
            require(level.getBlockState(opening).isAir(),
                "The only opening through the divider must be air.");
            require(!level.getBlockState(direct).getCollisionShape(level,direct).isEmpty(),
                "The direct source-to-listener divider cell must remain solid.");
            require(openField.contains(opening)&&openField.contains(listener),
                "A loud cave echo must route through the deliberate connected-corner opening within its range.");
            require(!openField.contains(direct),
                "The direct blocked divider cell must not become acoustically passable.");

            for(int y=2;y<=5;y++){
                BlockPos seal=chamberOffset.offset(6,y,10);
                helper.setBlock(seal,Blocks.STONE.defaultBlockState());
                BlockPos absoluteSeal=helper.absolutePos(seal);
                require(!level.getBlockState(absoluteSeal)
                        .getCollisionShape(level,absoluteSeal).isEmpty(),
                    "Every cell in the acoustic divider must be solid after sealing: "+absoluteSeal);
            }
            var sealedField=CaveAcoustics.flood(level,source,80,8192);
            require(!sealedField.contains(listener),
                "A sealed divider must stop the acoustic path instead of transmitting through solid blocks.");

            LOGGER.info("VORAX_GAMETEST_PASS: caveEchoTravelsAroundCornerButNotThroughWall");
            helper.succeed();
        });
    }

    private static void assertPacketTarget(ServerLevel level, PartEntity<?> part, String region) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ServerboundInteractPacket.createAttackPacket(part, false).write(buffer);
            ServerboundInteractPacket decoded = new ServerboundInteractPacket(buffer);
            Entity target = decoded.getTarget(level);
            require(target == part,
                "Decoded ServerboundInteractPacket must resolve the " + region + " child ID to the exact part.");
        } finally {
            buffer.release();
        }
    }

    private static void assertHit(MultipartProbe probe, String region, int count) {
        require(probe.getPersistentData().getInt(MultipartProbe.DATA_HIT_COUNT) == count,
            "Expected exactly " + count + " parent damage delegation(s).");
        require(region.equals(probe.getPersistentData().getString(MultipartProbe.DATA_LAST_HIT)),
            "Expected last hit region " + region + ".");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void hunterPartsFollowBodyPoseAndRouteDamage(GameTestHelper helper) {
        Hunter hunter = helper.spawn(Vorax.TYPE.get(), new BlockPos(1, 2, 1));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);

        helper.runAtTickTime(1, () -> {
            PartEntity<?>[] parts = hunter.getParts();
            require(hunter.isMultipartEntity()&&parts.length==19&&
                    parts.length==Hunter.HitRegion.values().length,
                "Hunter must expose one independently registered broad-phase part for every solved anatomy region.");
            require(!hunter.isPickable(),
                "The broad parent AABB must not compete with anatomical hit regions.");
            require(!hunter.isPushable()&&!hunter.isPushedByFluid(),
                "The broad parent anchor must not push other entities or receive independent fluid impulses.");
            Set<Integer> ids = new HashSet<>();
            for (PartEntity<?> part : parts) {
                require(part.isPickable(), "Every Hunter region must be pickable.");
                require(!part.isPushable(),
                    "Anatomical damage regions must not push players or other entities.");
                require(!part.isPushedByFluid(),
                    "Anatomical damage regions must not receive independent fluid pushes.");
                require(!part.shouldBeSaved(),
                    "Anatomical damage regions must not be saved independently of their Hunter.");
                require(ids.add(part.getId()), "Hunter child IDs must be unique.");
                require(part.getId() != hunter.getId(), "A child ID must not collide with the parent.");
                require(helper.getLevel().getPartEntities().contains(part),
                    "Every Hunter child must be registered in the server level.");
                require(helper.getLevel().getEntityOrPart(part.getId()) == part,
                    "The server must resolve every Hunter child ID to the exact part.");
            }

            require(AnatomyRegion.all().size()==19,
                "The anatomical hierarchy must expose all 19 stable primary regions.");
            for(Direction support:Direction.values()){
                int aim=support.getAxis().isHorizontal()?1:0;
                BodyFrame frame=BodyFrame.of(new Vec3(8.5,8.5,8.5),support,43.0f,aim);
                for(int posture=Hunter.TALL;posture<=Hunter.LOOM;posture++){
                    AnatomyPose transformed=BodyPose.rest(frame,posture).anatomy();
                    for(AnatomyRegion region:AnatomyRegion.all()){
                        AnatomyPose.PartPose part=transformed.region(region).orElse(null);
                        require(part!=null,
                            "Every region must have an authoritative transform for "+support+" posture "+posture+": "+region.key());
                        Vec3 center=part.worldCenter();
                        var orientation=part.worldOrientation();
                        require(Double.isFinite(center.x)&&Double.isFinite(center.y)&&Double.isFinite(center.z),
                            "Region centers must remain finite for "+support+" posture "+posture+": "+region.key());
                        require(Math.abs(orientation.lengthSquared()-1.0f)<1.0e-4f,
                            "World region orientation must remain normalized for "+support+" posture "+posture+": "+region.key());
                        require(part.worldBounds().contains(center)&&transformed.contains(region,center),
                            "The exact oriented region and its broad bounds must contain their solved center for "+
                                support+" posture "+posture+": "+region.key());
                    }
                }
            }
            require(AnatomyPose.worldCollisionRegions().equals(java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE)),
                "Only the skull, muzzle and bridge may participate in the hard head assembly sweep.");

            AnatomyPose pose=hunter.anatomyPose();
            for(int i=0;i<parts.length;i++){
                Hunter.HitRegion hitRegion=Hunter.HitRegion.values()[i];
                AnatomyRegion region=Hunter.anatomyRegion(hitRegion);
                AnatomyPose.PartPose solved=pose.require(region);
                require(parts[i].getBoundingBox().contains(solved.worldCenter()),
                    "Each broad-phase part must contain its current solved anatomy center: "+region.key());
                require(pose.contains(region,solved.worldCenter()),
                    "Every independently selected region must pass its oriented narrow phase: "+region.key());
            }

            Vec3 head=pose.require(AnatomyRegion.SKULL).worldCenter();
            Vec3 neck=pose.require(AnatomyRegion.NECK).worldCenter();
            Vec3 torso=pose.require(AnatomyRegion.TORSO).worldCenter();
            require(parts[0].getBoundingBox().contains(head),
                "HEAD must remain the first stable child ID for existing packet integrations.");
            require(parts[1].getBoundingBox().contains(neck),
                "NECK must remain the second stable child ID for existing packet integrations.");
            require(parts[2].getBoundingBox().contains(torso),
                "TORSO must remain the third stable child ID for existing packet integrations.");

            Vec3 rayStart=head.add(0,0,-2),rayEnd=head.add(0,0,2);
            var expected=pose.rayPick(rayStart,rayEnd);
            var selected=hunter.pickAnatomyRegion(rayStart,rayEnd);
            require(selected.isPresent()&&selected.equals(expected),
                "production Hunter ray selection must delegate to the same nearest-region AnatomyPose result.");
            Hunter.HitRegion selectedRegion=Hunter.hitRegion(selected.orElseThrow().region());
            require(selectedRegion!=null&&hunter.resolvesAnatomicalRay(selectedRegion,rayStart,rayEnd),
                "the server narrow phase must accept the actual nearest OBB region on a valid ray.");
            Hunter.HitRegion wrongRegion=selectedRegion==Hunter.HitRegion.HEAD?
                Hunter.HitRegion.NECK:Hunter.HitRegion.HEAD;
            require(!hunter.resolvesAnatomicalRay(wrongRegion,rayStart,rayEnd),
                "a broad-phase child that is not the nearest OBB region must fail the server narrow phase.");

            AABB culling=hunter.getBoundingBoxForCulling();
            for(int i=0;i<parts.length;i++){
                AnatomyRegion region=Hunter.anatomyRegion(Hunter.HitRegion.values()[i]);
                require(culling.contains(pose.require(region).worldCenter()),
                    "Renderer culling bounds must include every anatomical region: "+region.key());
            }

            ServerLevel level = helper.getLevel();
            assertPacketTarget(level, parts[0], "HUNTER HEAD");
            assertPacketTarget(level, parts[1], "HUNTER NECK");
            assertPacketTarget(level, parts[2], "HUNTER TORSO");

            AABB headBounds = parts[0].getBoundingBox();
            require(level.getEntities(hunter, headBounds.inflate(0.01), entity -> entity == parts[0])
                    .contains(parts[0]),
                "AABB queries must find the Hunter head independently of its parent.");
            require(parts[0].hurt(level.damageSources().generic(), 1.0F),
                "Hunter HEAD must delegate damage to its parent.");
            require(hunter.lastHitRegion() == Hunter.HitRegion.HEAD && hunter.hitSequence() == 1,
                "Hunter must record the HEAD region exactly once.");
        });

        helper.runAtTickTime(24, () -> {
            require(hunter.lastHitRegion() == Hunter.HitRegion.HEAD && hunter.hitSequence() == 1,
                "The accepted HEAD hit record must remain stable until another hit is accepted.");
            require(hunter.getParts()[1].hurt(helper.getLevel().damageSources().generic(), 1.0F),
                "Hunter NECK must delegate damage to its parent.");
            require(hunter.lastHitRegion() == Hunter.HitRegion.NECK && hunter.hitSequence() == 2,
                "Hunter must record the NECK region exactly once.");
        });

        helper.runAtTickTime(47, () -> {
            require(hunter.lastHitRegion() == Hunter.HitRegion.NECK && hunter.hitSequence() == 2,
                "The accepted NECK hit record must remain stable until another hit is accepted.");
            require(hunter.getParts()[2].hurt(helper.getLevel().damageSources().generic(), 1.0F),
                "Hunter TORSO must delegate damage to its parent.");
            require(hunter.lastHitRegion() == Hunter.HitRegion.TORSO && hunter.hitSequence() == 3,
                "Hunter must record the TORSO region exactly once.");
        });

        helper.runAtTickTime(60,()->{
            AnatomyPose pose=hunter.anatomyPose();
            Vec3 skull=pose.require(AnatomyRegion.SKULL).worldCenter();
            Vec3 rayStart=skull.add(0,0,-2);
            Vec3 direction=new Vec3(0,0,1);
            Vec3 rayEnd=rayStart.add(direction.scale(5));
            AnatomyPose.RayHit expected=pose.rayPick(rayStart,rayEnd).orElse(null);
            require(expected!=null,
                "The server melee view ray must intersect a solved anatomical OBB.");
            Hunter.HitRegion expectedRegion=Hunter.hitRegion(expected.region());
            require(expectedRegion!=null&&hunter.resolveMeleeRegion(
                    rayStart,direction,5,false,hunter)==expectedRegion,
                "The production melee resolver must use the nearest reachable OBB and clear block line-of-sight.");

            require(hunter.resolveMeleeRegion(rayStart,new Vec3(0,0,-1),5,false,hunter)==null,
                "A view ray facing away from the Hunter must resolve no damage region.");

            Vec3 blockedPoint=rayStart.lerp(expected.point(),.5);
            BlockPos blocker=BlockPos.containing(blockedPoint);
            helper.getLevel().setBlock(blocker,Blocks.STONE.defaultBlockState(),3);
            require(hunter.resolveMeleeRegion(rayStart,direction,5,false,hunter)==null,
                "A block between the attacker eye and the selected OBB must reject the melee region.");
            helper.getLevel().setBlock(blocker,Blocks.AIR.defaultBlockState(),3);

            Vec3 missStart=skull.add(5,0,-2);
            Vec3 missEnd=skull.add(5,0,2);
            require(pose.rayPick(missStart,missEnd).isEmpty(),
                "A ray outside every anatomical OBB must not select a damage region.");
            for(Hunter.HitRegion region:Hunter.HitRegion.values()){
                if(region!=expectedRegion){
                    require(!hunter.resolvesAnatomicalRay(region,rayStart,rayEnd),
                        "A non-nearest broad phase region must fail the server narrow phase: "+region);
                }
            }
            require(hunter.hitSequence()==3&&hunter.lastHitRegion()==Hunter.HitRegion.TORSO,
                "Read-only ray validation must not damage the parent or mutate its damage record.");

            Vec3 projectileStart=rayStart;
            Vec3 projectileMotion=direction.scale(5.0);
            var expectedProjectileRegion=pose.rayPick(projectileStart,
                projectileStart.add(projectileMotion)).orElseThrow(
                    ()->new AssertionError("The projectile test ray must hit a solved anatomy OBB."));
            var projectile=new net.minecraft.world.entity.projectile.Arrow(
                net.minecraft.world.entity.EntityType.ARROW,helper.getLevel());
            projectile.setNoGravity(true);
            projectile.setPos(projectileStart.x,projectileStart.y,projectileStart.z);
            projectile.setDeltaMovement(projectileMotion);
            require(hunter.resolveProjectileRegion(projectile)==
                    Hunter.hitRegion(expectedProjectileRegion.region()),
                "The production projectile resolver must preserve the nearest swept OBB region.");

            Vec3 projectileBlockPoint=projectileStart.lerp(expectedProjectileRegion.point(),.5);
            BlockPos projectileBlock=BlockPos.containing(projectileBlockPoint);
            helper.getLevel().setBlock(projectileBlock,Blocks.STONE.defaultBlockState(),3);
            require(hunter.resolveProjectileRegion(projectile)==null,
                "The projectile resolver must reject an anatomical hit hidden behind a block.");
            helper.getLevel().setBlock(projectileBlock,Blocks.AIR.defaultBlockState(),3);

            projectile.setDeltaMovement(direction.scale(-5.0));
            require(hunter.resolveProjectileRegion(projectile)==null,
                "A projectile moving away from the Hunter must not select a damage region.");
        });

        helper.runAtTickTime(64,()->{
            PartEntity<?> jawPart=hunter.getParts()[Hunter.HitRegion.JAW.ordinal()];
            require(jawPart.isPickable()&&hunter.anatomyPose().region(AnatomyRegion.JAW).isPresent(),
                "The independently tracked jaw child must expose its solved hinge OBB.");
            require(jawPart.hurt(helper.getLevel().damageSources().generic(),1.0F),
                "The articulated jaw region must delegate damage to the Hunter parent.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.JAW&&hunter.hitSequence()==4,
                "The articulated jaw hit must retain its own damage identity exactly once.");
            assertPacketTarget(helper.getLevel(),jawPart,"HUNTER JAW");
        });

        helper.runAtTickTime(70, () -> {
            PartEntity<?>[] parts = hunter.getParts();
            for (PartEntity<?> part : parts) {
                require(helper.getLevel().getPartEntities().contains(part),
                    "Hunter child parts must remain registered while the parent exists.");
            }
            hunter.discard();
            for (PartEntity<?> part : parts) {
                require(!helper.getLevel().getPartEntities().contains(part),
                    "Removing Hunter must unregister every child part.");
            }
            LOGGER.info("VORAX_GAMETEST_PASS: hunterPartsFollowBodyPoseAndRouteDamage");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.embedded_arrows", timeoutTicks = 100)
    public static void hunterArrowFollowsStruckAnatomy(GameTestHelper helper){
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(6,2,6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        net.minecraft.world.entity.projectile.Arrow[] attached={null};
        Vec3[] initial={null};
        String[] attachedRegion={null};
        Vec3[] localOffset={null},localDirection={null};

        helper.runAtTickTime(3,()->{
            AnatomyPose pose=hunter.anatomyPose();
            Vec3 skull=pose.require(AnatomyRegion.SKULL).worldCenter();
            Vec3 rayStart=skull.add(0,0,-2);
            Vec3 rayEnd=skull.add(0,0,2);
            AnatomyPose.RayHit hit=pose.rayPick(rayStart,rayEnd).orElse(null);
            require(hit!=null,"The test ray must intersect a solved anatomical region.");

            var arrow=new net.minecraft.world.entity.projectile.Arrow(
                net.minecraft.world.entity.EntityType.ARROW,helper.getLevel());
            arrow.setNoGravity(true);
            arrow.setPos(rayStart.x,rayStart.y,rayStart.z);
            arrow.setDeltaMovement(rayEnd.subtract(rayStart));
            require(helper.getLevel().addFreshEntity(arrow),
                "The test arrow must be registered before damage routing.");

            Hunter.HitRegion region=Hunter.hitRegion(hit.region());
            require(region!=null,"The ray-selected anatomy region must map to a production child.");
            require(hunter.getParts()[region.ordinal()].hurt(
                    helper.getLevel().damageSources().arrow(arrow,null),1.0F),
                "The selected anatomical child must accept the arrow damage event.");
            require(hunter.embeddedArrowCount()==1,
                "An accepted vanilla Arrow must be stored against the selected anatomy region.");
            require(arrow.isNoPhysics()&&arrow.isNoGravity(),
                "The attached Arrow must stop independent world movement.");

            CompoundTag saved=new CompoundTag();
            hunter.addAdditionalSaveData(saved);
            var records=saved.getList("AnatomicalArrows",net.minecraft.nbt.Tag.TAG_COMPOUND);
            require(records.size()==1,
                "The selected region and local arrow transform must be persisted with Hunter.");
            CompoundTag record=records.getCompound(0);
            attachedRegion[0]=record.getString("region");
            localOffset[0]=new Vec3(record.getDouble("offsetX"),record.getDouble("offsetY"),record.getDouble("offsetZ"));
            localDirection[0]=new Vec3(record.getDouble("directionX"),record.getDouble("directionY"),record.getDouble("directionZ"));
            AnatomicalArrowAttachments restored=new AnatomicalArrowAttachments();
            restored.load(saved);
            require(restored.size()==1,
                "The saved local arrow attachment must survive NBT reconstruction.");

            attached[0]=arrow;
            initial[0]=arrow.position();
        });

        helper.runAtTickTime(6,()->hunter.setPos(hunter.getX()+1.0,hunter.getY(),hunter.getZ()));

        helper.runAtTickTime(9,()->{
            require(attached[0]!=null&&attached[0].isAlive(),
                "The attached Arrow entity must remain present.");
            Vec3 delta=attached[0].position().subtract(initial[0]);
            AnatomyRegion region=AnatomyRegion.fromKey(attachedRegion[0]);
            AnatomyPose.PartPose part=hunter.anatomyPose().region(region).orElse(null);
            require(part!=null,"The saved anatomical region must remain available after parent movement.");
            org.joml.Vector3f offset=part.worldOrientation().transform(new org.joml.Vector3f(
                (float)localOffset[0].x,(float)localOffset[0].y,(float)localOffset[0].z));
            Vec3 expected=part.worldCenter().add(offset.x,offset.y,offset.z);
            require(attached[0].position().distanceTo(expected)<.025,
                "The Arrow must resolve to the saved local offset on the current region transform; actual "+
                    attached[0].position()+" expected "+expected+" delta "+delta);
            org.joml.Vector3f expectedDirection=part.worldOrientation().transform(new org.joml.Vector3f(
                (float)localDirection[0].x,(float)localDirection[0].y,(float)localDirection[0].z)).normalize();
            Vec3 actualDirection=attached[0].getViewVector(1.0F);
            require(actualDirection.dot(new Vec3(expectedDirection.x,expectedDirection.y,expectedDirection.z))>.995,
                "The embedded Arrow must preserve its local direction as the struck region rotates.");
            require(delta.x>.8,
                "The attached Arrow must move with the translated Hunter instead of remaining at its old world position.");
            require(attached[0].isNoPhysics()&&attached[0].isNoGravity(),
                "The Arrow must remain visual-only while attached.");
            hunter.discard();
            require(!attached[0].isNoPhysics()&&!attached[0].isNoGravity(),
                "Removing Hunter must release the Arrow back to normal world physics.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterArrowFollowsStruckAnatomy");
            helper.succeed();
        });
    }

    private static <T extends Mob> void verifyWildlifeHunt(GameTestHelper helper,
                                                               EntityType<T> preyType,
                                                               String species){
        // The empty GameTest template only clears its own footprint. This room
        // is larger than that template and may overlap natural underground stone.
        // Carve the whole interior so the LOS assertions exercise the cave,
        // not terrain left behind outside the template bounds.
        for(int x=1;x<12;x++)for(int y=2;y<=6;y++)for(int z=1;z<12;z++)
            helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());

        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,7,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=6;y++){
            for(int p=0;p<=12;p++){
                helper.setBlock(new BlockPos(0,y,p),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(12,y,p),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(p,y,0),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(p,y,12),Blocks.STONE.defaultBlockState());
            }
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(6,2,3));
        hunter.setYRot(0);
        hunter.setYHeadRot(0);
        T target=helper.spawn(preyType,new BlockPos(6,2,8));
        target.setNoAi(true);
        target.setPersistenceRequired();
        float initialHealth=target.getHealth();

        helper.runAtTickTime(1,()->{
            require(WildlifePrey.eligible(hunter,target),
                "The cave "+species+" must spawn alive and eligible: alive="+target.isAlive()+
                ", removed="+target.isRemoved()+", baby="+(target instanceof net.minecraft.world.entity.AgeableMob ageable&&ageable.isBaby())+
                ", blockLight="+helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.BLOCK,target.blockPosition())+
                ", skyLight="+helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.SKY,target.blockPosition())+
                ", canSeeSky="+helper.getLevel().canSeeSky(target.blockPosition())+
                ", position="+target.position()+", box="+target.getBoundingBox());
            BodyFrame frame=BodyFrame.of(hunter.position(),hunter.side(),hunter.getYRot(),hunter.aim());
            float relativeHeadYaw=net.minecraft.util.Mth.wrapDegrees(hunter.getYHeadRot()-hunter.getYRot());
            require(VisionModel.zone(hunter.getEyePosition(),frame,relativeHeadYaw,target.position())!=VisionModel.Zone.OUTSIDE,
                "The spawned "+species+" must be inside the support-frame vision cone.");
            var eyeRay=helper.getLevel().clip(new net.minecraft.world.level.ClipContext(
                hunter.getEyePosition(),target.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            var bodyRay=helper.getLevel().clip(new net.minecraft.world.level.ClipContext(
                hunter.getEyePosition(),target.position().add(0,.28,0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            require(eyeRay.getType()==net.minecraft.world.phys.HitResult.Type.MISS||
                    bodyRay.getType()==net.minecraft.world.phys.HitResult.Type.MISS,
                "The spawned "+species+" must have an unobstructed voxel sight ray: hunterPos="+hunter.position()+
                ", eye="+hunter.getEyePosition()+", targetPos="+target.position()+
                ", targetEye="+target.getEyePosition()+", eyeHit="+eyeRay.getType()+
                " at "+eyeRay.getLocation()+" block="+eyeRay.getType().toString()+
                ", bodyHit="+bodyRay.getType()+" at "+bodyRay.getLocation()+", targetBlock="+target.blockPosition());
        });

        helper.runAtTickTime(42,()->{
            require(hunter.wildlifeTarget()==target,
                "An ordinary Hunter must select the visible adult cave "+species+" as its committed wildlife target.");
            require(hunter.getTarget()==null,
                "Wildlife pursuit must not be routed through the player-only Mob target field.");
            require(hunter.gazeId()==target.getId(),
                "The client gaze must track the selected wildlife entity.");
        });

        helper.runAtTickTime(165,()->{
            require(!target.isAlive()||target.getHealth()<initialHealth,
                "A committed wildlife hunt must land ordinary mob damage through the LivingEntity damage pipeline.");
            require(hunter.getTarget()==null,
                "Biting wildlife must never enter player capture or execution state.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTracksAndBitesCave"+species.substring(0,1).toUpperCase()+species.substring(1));
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.cow", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveCow(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.COW,"cow");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.sheep", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveSheep(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.SHEEP,"sheep");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.villager", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveVillager(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.VILLAGER,"villager");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 320)
    public static void hunterTraversesFloorWallAndCeilingInWorld(GameTestHelper helper) {
        for(int x=1;x<=10;x++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++)for(int z=1;z<=9;z++)
            helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());

        BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
        BlockPos end=helper.absolutePos(new BlockPos(3,5,5));
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,5));

        Set<Direction> plannedFaces=new HashSet<>();
        Set<Direction> observedFaces=new HashSet<>();
        double[] maxDisplacement={0};
        int[] sampleTicks={0};
        boolean[] active={false};
        boolean[] wallSeen={false};
        boolean[] wallPitchSeen={false};
        boolean[] compactRootOnWall={false};
        boolean[] ceilingSeen={false};
        boolean[] reachedCeiling={false};
        String[] routeSummary={"[]"};
        StringBuilder trace=new StringBuilder();

        helper.onEachTick(()->{
            if(!active[0])return;
            sampleTicks[0]++;
            Direction currentSide=hunter.side();
            observedFaces.add(currentSide);
            if(currentSide==Direction.EAST){
                wallSeen[0]=true;
                if(hunter.aim()==1)wallPitchSeen[0]=true;
                if(hunter.body()==Hunter.LOW&&hunter.getBbHeight()<=.9f)
                    compactRootOnWall[0]=true;
            }
            if(currentSide==Direction.UP){
                ceilingSeen[0]=true;
                double targetDistance=hunter.position().distanceTo(Vec3.atBottomCenterOf(end));
                if(hunter.body()==Hunter.LOW&&hunter.getBbHeight()<=.9f&&targetDistance<1.5)
                    reachedCeiling[0]=true;
            }
            maxDisplacement[0]=Math.max(maxDisplacement[0],hunter.position().distanceToSqr(
                new Vec3(start.getX()+.5,start.getY(),start.getZ()+.5)));
            if(sampleTicks[0]%10==0&&trace.length()<9000){
                trace.append(" t=").append(hunter.tickCount)
                    .append(" pos=").append(hunter.position())
                    .append(" side=").append(hunter.side())
                    .append(" body=").append(hunter.body())
                    .append(" action=").append(hunter.action())
                    .append(" {").append(hunter.locomotionDebug()).append("}");
            }
        });

        // Let the ordinary no-target AI initialize before replacing its next
        // idle-wander destination with the deterministic surface route.
        helper.runAtTickTime(20,()->{
            Surface.Route route=new Surface(helper.getLevel()).find(start,end,false,512);
            require(route.reached()&&!route.steps().isEmpty(),
                "The integration route must reach the ceiling destination.");
            for(Surface.Step step:route.steps())plannedFaces.add(step.face());
            require(plannedFaces.contains(Direction.DOWN)&&plannedFaces.contains(Direction.EAST)&&
                    plannedFaces.contains(Direction.UP),
                "The integration route must include floor, east-wall and ceiling support faces: "+route.steps());

            hunter.approach(route);
            require(hunter.isAlive(),"The Hunter must remain active before route execution.");
            require(hunter.hasLocomotionGoal(end),
                "The Hunter must retain the requested route after no-target initialization: "+hunter.locomotionDebug());
            routeSummary[0]=route.steps().toString();
            require(hunter.side()==Direction.DOWN,
                "The traversal must begin on the floor before it records route progress.");
            observedFaces.add(hunter.side());
            active[0]=true;
        });

        helper.runAtTickTime(130,()->{
            String state="planned="+plannedFaces+" observed="+observedFaces+
                " wallSeen="+wallSeen[0]+" wallPitchSeen="+wallPitchSeen[0]+
                " compactRootOnWall="+compactRootOnWall[0]+" ceilingSeen="+ceilingSeen[0]+
                " reachedCeiling="+reachedCeiling[0]+
                " position="+hunter.position()+" side="+hunter.side()+
                " distanceSquared="+maxDisplacement[0]+" samples="+sampleTicks[0]+
                " report="+hunter.report()+" trace="+trace+" route="+routeSummary[0];
            require(sampleTicks[0]>=100,"The live traversal test did not collect enough server ticks: "+state);
            require(hunter.isAlive(),"The Hunter died during surface traversal: "+state);
            require(maxDisplacement[0]>4.0,
                "The live Hunter controller did not make sustained progress: "+state);
            require(observedFaces.contains(Direction.DOWN)&&wallSeen[0]&&ceilingSeen[0],
                "The live Hunter did not traverse floor, wall and ceiling support: "+state);
            require(wallPitchSeen[0],
                "The wall support frame must align its forward axis with the upcoming vertical route: "+state);
            require(compactRootOnWall[0],
                "The Hunter's posture changed without a compact server collision box: "+state);
            require(reachedCeiling[0],
                "The Hunter did not reach the requested ceiling destination with compact dimensions: "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTraversesFloorWallAndCeilingInWorld");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterHeadCollisionUsesSolvedAnatomy(GameTestHelper helper) {
        for(int x=0;x<=8;x++)for(int z=0;z<=8;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=7;y++)
                helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        helper.runAtTickTime(2,()->{
            AnatomyPose anatomy=hunter.bodyPose().anatomy();
            Vec3 translation=anatomy.frame().forward().scale(2.0);
            Vec3 midpoint=anatomy.require(AnatomyRegion.SKULL).worldCenter()
                .add(translation.scale(.5));
            BlockPos obstacle=BlockPos.containing(midpoint);
            helper.getLevel().setBlock(obstacle,Blocks.STONE.defaultBlockState(),3);
            require(helper.getLevel().getBlockState(obstacle).is(Blocks.STONE),
                "The collision obstacle must exist at the swept-head coordinates: "+obstacle);

            AABB obstacleBounds=new AABB(obstacle);
            require(anatomy.sweptHeadIntersects(translation,obstacleBounds),
                "The oriented skull sweep must intersect the obstacle placed across its path.");
            require(!AnatomyCollision.headPathClear(helper.getLevel(),hunter,anatomy,translation),
                "The world query must reject a block crossed by the solved head assembly.");

            Vec3 clipped=AnatomyCollision.clipTranslation(helper.getLevel(),hunter,anatomy,translation);
            require(clipped.lengthSqr()<translation.lengthSqr()&&clipped.dot(translation)>0,
                "The head collider must preserve the safe forward prefix of a blocked translation.");

            Vec3 startPosition=hunter.position();
            Vec3 blockedMovement=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,anatomy,translation);
            require(blockedMovement.lengthSqr()<translation.lengthSqr()&&blockedMovement.dot(translation)>0,
                "The logical root must stop at the clipped head path instead of the full-body AABB.");
            require(!hunter.noPhysics,
                "The root must leave its temporary no-physics movement window immediately.");
            require(Math.abs(hunter.getBoundingBox().getYsize()-hunter.getBbHeight())<1.0e-6&&
                    Math.abs(hunter.getBoundingBox().getXsize()-hunter.getBbWidth())<1.0e-6,
                "The entity dimensions must remain coherent after the root move.");

            helper.getLevel().setBlock(obstacle,Blocks.AIR.defaultBlockState(),3);
            require(AnatomyCollision.headPathClear(helper.getLevel(),hunter,anatomy,translation),
                "The same head translation must be clear after removing the obstacle.");
            hunter.setPos(startPosition.x,startPosition.y,startPosition.z);
            AnatomyPose clearPose=hunter.bodyPose().anatomy();
            Vec3 unobstructed=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,clearPose,translation);
            require(unobstructed.distanceTo(translation)<1.0e-8,
                "An unobstructed head translation must retain its full displacement.");

            AnatomyPose.PartPose torso=anatomy.require(AnatomyRegion.TORSO);
            Vec3 torsoTranslation=anatomy.frame().forward().scale(.8);
            Vec3 torsoMidpoint=torso.worldCenter().add(torsoTranslation.scale(.5));
            AABB torsoObstacle=new AABB(torsoMidpoint.x-.025,torsoMidpoint.y-.025,torsoMidpoint.z-.025,
                torsoMidpoint.x+.025,torsoMidpoint.y+.025,torsoMidpoint.z+.025);
            require(AnatomyGeometry.sweptIntersectsAabb(torso.geometry(),torso.worldCenter(),
                    torso.worldCenter().add(torsoTranslation),torso.worldOrientation(),torsoObstacle),
                "The articulated torso may geometrically cross the test obstacle.");
            require(!anatomy.sweptHeadIntersects(torsoTranslation,torsoObstacle)&&
                    anatomy.headPathClear(torsoTranslation,java.util.List.of(torsoObstacle)),
                "The torso and the jaw's overlapping soft volume must not be included in the hard head collider.");
            require(AnatomyCollision.clipTranslation(helper.getLevel(),hunter,anatomy,torsoTranslation)
                    .distanceTo(torsoTranslation)<1.0e-8,
                "Torso-only geometry must not shorten root movement.");
            require(AnatomyPose.worldCollisionRegions().stream().noneMatch(region->
                    region==AnatomyRegion.NECK||region==AnatomyRegion.TORSO||region==AnatomyRegion.WAIST),
                "The world query must not add neck, torso or waist to the solid head assembly.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterHeadCollisionUsesSolvedAnatomy");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 70)
    public static void hunterWorldColliderIgnoresSoftTorso(GameTestHelper helper) {
        for(int x=0;x<=8;x++)for(int z=0;z<=8;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));

        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.bodyPose().anatomy();
            BlockPos[] softBlock={null};
            AnatomyRegion[] softRegion={null};
            for(AnatomyRegion region:AnatomyRegion.all()){
                if(AnatomyPose.worldCollisionRegions().contains(region))continue;
                AnatomyPose.PartPose part=pose.require(region);
                BlockPos candidate=BlockPos.containing(part.worldCenter());
                AABB candidateBounds=new AABB(candidate);
                if(!hunter.getBoundingBox().intersects(candidateBounds))continue;
                boolean overlapsHead=false;
                for(AnatomyRegion hardRegion:AnatomyPose.worldCollisionRegions()){
                    AnatomyPose.PartPose hard=pose.require(hardRegion);
                    if(AnatomyGeometry.intersectsAabb(
                        hard.geometry(),hard.worldCenter(),hard.worldOrientation(),candidateBounds)){
                        overlapsHead=true;
                        break;
                    }
                }
                if(!overlapsHead){softBlock[0]=candidate;softRegion[0]=region;break;}
            }
            require(softBlock[0]!=null,
                "No soft anatomical region could be isolated from the head collider inside the root AABB.");

            AABB blockBounds=new AABB(softBlock[0]);
            helper.setBlock(softBlock[0],Blocks.STONE.defaultBlockState());
            Vec3 translation=pose.frame().forward().scale(.22);
            require(AnatomyCollision.headPathClearForMovement(
                helper.getLevel(),hunter,pose,translation),
                "A block overlapping only soft region "+softRegion[0]+
                    " must not obstruct the head collider: "+blockBounds);
            Vec3 actual=AnatomyCollision.moveHeadLimited(
                helper.getLevel(),hunter,pose,translation);
            require(actual.distanceTo(translation)<.002,
                "The root must move through soft region "+softRegion[0]+
                    " when the solved head path is clear.");
            require(!hunter.noPhysics,
                "The head-only movement must restore normal entity physics immediately.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterWorldColliderIgnoresSoftTorso");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void hunterPublishesTwelveLinkedAppendagePoses(GameTestHelper helper) {
        for(int x=0;x<=10;x++)for(int z=0;z<=10;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(5,2,5));

        helper.runAtTickTime(8,()->{
            BodyPose body=hunter.bodyPose();
            AnatomyPose anatomy=body.anatomy();
            AnatomyRegion[] appendages={
                AnatomyRegion.LEFT_UPPER_ARM,AnatomyRegion.LEFT_FOREARM,AnatomyRegion.LEFT_PALM,
                AnatomyRegion.RIGHT_UPPER_ARM,AnatomyRegion.RIGHT_FOREARM,AnatomyRegion.RIGHT_PALM,
                AnatomyRegion.LEFT_THIGH,AnatomyRegion.LEFT_SHIN,AnatomyRegion.LEFT_FOOT,
                AnatomyRegion.RIGHT_THIGH,AnatomyRegion.RIGHT_SHIN,AnatomyRegion.RIGHT_FOOT
            };
            require(body.appendages().size()==12,
                "The server-authoritative Hunter pose must publish all twelve limb meshes.");
            require(anatomy.regionCount()==19,
                "The shared AnatomyPose must expose six central meshes, twelve appendages and the jaw.");
            AnatomyPose.PartPose jaw=anatomy.require(AnatomyRegion.JAW);
            require(jaw.worldBounds().contains(jaw.worldCenter())&&jaw.contains(jaw.worldCenter()),
                "The synchronized jaw hinge must publish its own oriented damage volume.");
            require(body.jawHinge()>=0&&body.jawHinge()<=1.12,
                "The synchronized jaw hinge must remain within its authored limits.");
            for(AnatomyRegion region:appendages){
                BodyPose.MeshPose mesh=body.appendages().get(region);
                require(mesh!=null,
                    "A limb mesh must survive server entity-data synchronization: "+region.key());
                AnatomyPose.PartPose part=anatomy.require(region);
                require(part.worldBounds().contains(part.worldCenter())&&part.contains(part.worldCenter()),
                    "Every synchronized appendage must retain its oriented mesh bounds: "+region.key());
                require(Math.abs(part.worldOrientation().lengthSquared()-1)<1.0e-5,
                    "Every synchronized appendage orientation must be normalized: "+region.key());

                boolean point=mesh.proximalLocal().distanceToSqr(mesh.distalLocal())<1.0e-12;
                if(point){
                    require(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM||
                            region==AnatomyRegion.LEFT_FOOT||region==AnatomyRegion.RIGHT_FOOT,
                        "Only palm and foot meshes may use point-centred transforms: "+region.key());
                    if(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM){
                        org.joml.Quaternionf wristFrame=mesh.localOrientation()
                            .rotateX((float)(Math.PI*.5));
                        require(Math.abs(Math.abs(part.localOrientation().dot(wristFrame))-1)<1.0e-5,
                            "The palm OBB must use the same wrist-frame quarter turn as the renderer.");
                    }else{
                        require(Math.abs(Math.abs(part.localOrientation()
                            .dot(mesh.localOrientation()))-1)<1.0e-5,
                            "The foot OBB must retain the renderer's authored point orientation.");
                    }
                }else{
                    double expectedLength=region.geometry().height()-.065;
                    double actualLength=mesh.proximalLocal().distanceTo(mesh.distalLocal());
                    require(Math.abs(actualLength-expectedLength)<5.0e-4,
                        "The synchronized IK link must preserve its authored length within 1/4096-block codec precision: "+
                            region.key()+" expected="+expectedLength+" actual="+actualLength);
                    org.joml.Vector3f localY=part.localOrientation().transform(
                        new org.joml.Vector3f(0,1,0));
                    Vec3 expected=mesh.distalLocal().subtract(mesh.proximalLocal()).normalize();
                    require(new Vec3(localY.x,localY.y,localY.z).distanceTo(expected)<1.0e-5,
                        "The anatomical OBB axis must follow the solved IK link: "+region.key());
                }
            }

            double leftPalm=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.LEFT_PALM).worldCenter()).x;
            double rightPalm=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.RIGHT_PALM).worldCenter()).x;
            double leftFoot=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.LEFT_FOOT).worldCenter()).x;
            double rightFoot=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.RIGHT_FOOT).worldCenter()).x;
            require(leftPalm*rightPalm<0&&leftFoot*rightFoot<0,
                "Mirrored hands and feet must remain on opposite body-local sides.");

            require(AnatomyPose.worldCollisionRegions().equals(java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE))&&
                    !AnatomyPose.worldCollisionRegions().contains(AnatomyRegion.JAW),
                "The skull, muzzle and bridge block movement; the overlapping articulated jaw stays damage-only.");
            require(anatomy.region(AnatomyRegion.JAW).isPresent(),
                "The animated jaw must publish its server-shared hinge transform.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterPublishesTwelveLinkedAppendagePoses");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wander", timeoutTicks = 360)
    public static void hunterWandersWithoutPrey(GameTestHelper helper) {
        // Keep every possible radius-3..8 candidate inside the sealed room so
        // the random candidate sampler is testing route choice, not missing floor.
        for(int x=1;x<24;x++)for(int y=2;y<=6;y++)for(int z=1;z<24;z++)
            helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=24;x++)for(int z=0;z<=24;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,7,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=6;y++)for(int i=0;i<=24;i++){
            helper.setBlock(new BlockPos(0,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(24,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,0),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,24),Blocks.STONE.defaultBlockState());
        }

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(12,2,12));
        Vec3 start=hunter.position();

        helper.runAtTickTime(300,()->{
            require(hunter.isAlive(),"A targetless Hunter must remain alive while wandering.");
            require(hunter.getTarget()==null,
                "Targetless cave wandering must not invent a combat target.");
            require(hunter.position().distanceToSqr(start)>1.0,
                "A targetless Hunter must choose and walk a cave route instead of freezing; searches="+
                    hunter.searches+", visited="+hunter.visited+", position="+hunter.position()+
                    ", start="+start);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterWandersWithoutPrey");
            helper.succeed();
        });
    }
}
