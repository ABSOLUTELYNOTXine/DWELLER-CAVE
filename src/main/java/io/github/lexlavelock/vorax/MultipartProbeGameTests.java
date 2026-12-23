package io.github.lexlavelock.vorax;

import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side integration coverage for Forge multipart registration, packet target
 * resolution, AABB queries, and exactly-once damage delegation.
 *
 * This intentionally tests the isolated probe. It does not claim that Hunter itself
 * has production multipart hit regions or that a live client connection is covered.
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
        // GameTest structures may begin near a chunk edge. Explicitly load the
        // entire artificial cave before testing a sound path that must not
        // force-load chunks in normal gameplay.
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++)
            testLevel.getChunkAt(helper.absolutePos(new BlockPos(x,3,z+32)));
        // The GameTest template is placed in natural terrain. Carve the
        // interior first so the only acoustic route is the deliberate gap.
        for(int x=1;x<12;x++)for(int y=2;y<=5;y++)for(int z=1;z<12;z++)
            helper.setBlock(new BlockPos(x,y,z+32),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(new BlockPos(x,1,z+32),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,6,z+32),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=5;y++)for(int i=0;i<=12;i++){
            helper.setBlock(new BlockPos(0,y,i+32),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(12,y,i+32),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,32),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,44),Blocks.STONE.defaultBlockState());
        }
        // The divider blocks direct travel but has one opening around the corner.
        for(int y=2;y<=5;y++)for(int z=1;z<=11;z++)if(z!=10)
            helper.setBlock(new BlockPos(6,y,z+32),Blocks.STONE.defaultBlockState());

        helper.runAtTickTime(1,()->{
            ServerLevel level=helper.getLevel();
            Vec3 source=helper.absolutePos(new BlockPos(2,3,37)).getCenter();
            BlockPos listener=helper.absolutePos(new BlockPos(10,3,37));
            var openField=CaveAcoustics.flood(level,source,24,8192);
            BlockPos opening=helper.absolutePos(new BlockPos(6,3,42));
            BlockPos direct=helper.absolutePos(new BlockPos(6,3,37));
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

            for(int y=2;y<=5;y++)
                helper.setBlock(new BlockPos(6,y,42),Blocks.STONE.defaultBlockState());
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
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 120)
    public static void hunterPartsFollowBodyPoseAndRouteDamage(GameTestHelper helper) {
        Hunter hunter = helper.spawn(Vorax.TYPE.get(), new BlockPos(1, 2, 1));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);

        helper.runAtTickTime(1, () -> {
            PartEntity<?>[] parts = hunter.getParts();
            require(hunter.isMultipartEntity() && parts.length == 4,
                "Hunter must expose independent HEAD, NECK, TORSO and WAIST parts.");
            require(!hunter.isPickable(),
                "The broad parent AABB must not compete with anatomical hit regions.");
            Set<Integer> ids = new HashSet<>();
            for (PartEntity<?> part : parts) {
                require(part.isPickable(), "Every Hunter region must be pickable.");
                require(ids.add(part.getId()), "Multipart child IDs must be unique.");
                require(part.getId() != hunter.getId(), "A child ID must not collide with the parent.");
                require(helper.getLevel().getPartEntities().contains(part),
                    "Every Hunter child must be registered in the server level.");
                require(helper.getLevel().getEntityOrPart(part.getId()) == part,
                    "The server must resolve every child ID to the exact part.");
            }

            BodyPose pose=hunter.bodyPose();
            AnatomyPose anatomy=hunter.anatomyPose();
            AnatomyRegion[] regions={
                AnatomyRegion.SKULL,AnatomyRegion.NECK,
                AnatomyRegion.TORSO,AnatomyRegion.WAIST
            };
            Vec3 hip=pose.torso().localCenter();
            Vec3 neckPivot=pose.neckAnchorLocal();
            Vec3 headPivot=pose.headAnchorLocal();
            Vec3 spine=hip.lerp(neckPivot,.36);
            Vec3[] expectedCenters={
                pose.frame().toWorld(headPivot),
                pose.frame().toWorld(neckPivot.lerp(headPivot,.5)),
                pose.frame().toWorld(spine.lerp(neckPivot,.5)),
                pose.frame().toWorld(hip.lerp(spine,.5))
            };

            for(int i=0;i<parts.length;i++){
                AnatomyPose.PartPose solved=anatomy.require(regions[i]);
                AABB broad=parts[i].getBoundingBox(),exact=solved.worldBounds();
                double epsilon=1.0e-5;
                require(solved.worldCenter().distanceTo(expectedCenters[i])<1.0e-5,
                    "Each hit region must be centred on its rendered rig mesh, not on a generic root anchor.");
                require(broad.minX<=exact.minX+epsilon&&broad.minY<=exact.minY+epsilon&&
                        broad.minZ<=exact.minZ+epsilon&&broad.maxX>=exact.maxX-epsilon&&
                        broad.maxY>=exact.maxY-epsilon&&broad.maxZ>=exact.maxZ-epsilon,
                    "Each multipart broad-phase box must conservatively contain the exact oriented mesh bounds.");
                require(broad.contains(solved.worldCenter()),
                    "Each anatomical broad-phase region must contain its authoritative mesh centre.");
                require(Math.abs(broad.getCenter().distanceTo(solved.worldCenter()))<1.0e-5,
                    "The conservative query box must stay centred on the anatomical transform.");
            }

            AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
            org.joml.Vector3f forward=skull.worldOrientation().transform(new org.joml.Vector3f(0,0,1));
            Vec3 rayStart=skull.worldCenter().subtract(forward.x*2,forward.y*2,forward.z*2);
            Vec3 rayEnd=skull.worldCenter().add(forward.x*2,forward.y*2,forward.z*2);
            AnatomyPose.RayHit nearest=hunter.pickAnatomyRegion(rayStart,rayEnd).orElseThrow(
                ()->new IllegalStateException("A ray through the skull centre must resolve a precise region."));
            Hunter.HitRegion selected=switch(nearest.region()){
                case SKULL -> Hunter.HitRegion.HEAD;
                case NECK -> Hunter.HitRegion.NECK;
                case TORSO -> Hunter.HitRegion.TORSO;
                case WAIST -> Hunter.HitRegion.WAIST;
                default -> throw new IllegalStateException("An unresolved region entered the narrow-phase picker.");
            };
            require(hunter.resolvesAnatomicalRay(selected,rayStart,rayEnd),
                "Server narrow phase must accept the nearest selected region on the authoritative ray.");
            Hunter.HitRegion wrong=selected==Hunter.HitRegion.HEAD?Hunter.HitRegion.WAIST:Hunter.HitRegion.HEAD;
            require(!hunter.resolvesAnatomicalRay(wrong,rayStart,rayEnd),
                "Server narrow phase must reject a broad-phase child that is not the nearest actual mesh hit.");

            AABB culling=hunter.getBoundingBoxForCulling();
            for(AnatomyRegion region:regions){
                require(culling.contains(anatomy.require(region).worldCenter()),
                    "Renderer culling bounds must include every independently articulated central region.");
            }

            ServerLevel level=helper.getLevel();
            assertPacketTarget(level,parts[0],"HUNTER HEAD");
            assertPacketTarget(level,parts[1],"HUNTER NECK");
            assertPacketTarget(level,parts[2],"HUNTER TORSO");
            assertPacketTarget(level,parts[3],"HUNTER WAIST");

            AABB headBounds=parts[0].getBoundingBox();
            require(level.getEntities(hunter,headBounds.inflate(.01),entity->entity==parts[0]).contains(parts[0]),
                "AABB queries must find the Hunter head independently of its parent.");
            require(parts[0].hurt(level.damageSources().generic(),1.0F),
                "Hunter HEAD must delegate damage to its parent.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.HEAD&&hunter.hitSequence()==1,
                "Hunter must record the HEAD region exactly once.");
        });

        helper.runAtTickTime(24,()->{
            require(hunter.lastHitRegion()==Hunter.HitRegion.HEAD&&hunter.hitSequence()==1,
                "The accepted HEAD hit record must remain stable until another hit is accepted.");
            require(hunter.getParts()[1].hurt(helper.getLevel().damageSources().generic(),1.0F),
                "Hunter NECK must delegate damage to its parent.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.NECK&&hunter.hitSequence()==2,
                "Hunter must record the NECK region exactly once.");
        });

        helper.runAtTickTime(47,()->{
            require(hunter.lastHitRegion()==Hunter.HitRegion.NECK&&hunter.hitSequence()==2,
                "The accepted NECK hit record must remain stable until another hit is accepted.");
            require(hunter.getParts()[2].hurt(helper.getLevel().damageSources().generic(),1.0F),
                "Hunter TORSO must delegate damage to its parent.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.TORSO&&hunter.hitSequence()==3,
                "Hunter must record the TORSO region exactly once.");
        });

        helper.runAtTickTime(70,()->{
            require(hunter.lastHitRegion()==Hunter.HitRegion.TORSO&&hunter.hitSequence()==3,
                "The accepted TORSO hit record must remain stable until another hit is accepted.");
            require(hunter.getParts()[3].hurt(helper.getLevel().damageSources().generic(),1.0F),
                "Hunter WAIST must delegate damage to its parent.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.WAIST&&hunter.hitSequence()==4,
                "Hunter must record the WAIST region exactly once.");
        });

        helper.runAtTickTime(93,()->{
            PartEntity<?>[] parts=hunter.getParts();
            for(PartEntity<?> part:parts){
                require(helper.getLevel().getPartEntities().contains(part),
                    "All four Hunter parts must remain registered while the parent exists.");
            }
            hunter.discard();
            for(PartEntity<?> part:parts){
                require(!helper.getLevel().getPartEntities().contains(part),
                    "Removing Hunter must unregister every anatomical child part.");
            }
            LOGGER.info("VORAX_GAMETEST_PASS: hunterPartsFollowBodyPoseAndRouteDamage");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 280)
    public static void hunterTracksAndBitesCaveWildlife(GameTestHelper helper) {
        assertWildlifeHunt(helper,EntityType.COW,"hunterTracksAndBitesCaveWildlife");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 280)
    public static void hunterTracksAndBitesCaveSheep(GameTestHelper helper) {
        assertWildlifeHunt(helper,EntityType.SHEEP,"hunterTracksAndBitesCaveSheep");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 280)
    public static void hunterTracksAndBitesCaveVillager(GameTestHelper helper) {
        assertWildlifeHunt(helper,EntityType.VILLAGER,"hunterTracksAndBitesCaveVillager");
    }

    private static void assertWildlifeHunt(GameTestHelper helper,EntityType<? extends Mob> preyType,String marker) {
        // The empty template is embedded in natural terrain. Carve the cave volume
        // first; otherwise both sight rays and the support-surface planner see stone.
        for(int x=33;x<44;x++)for(int y=2;y<7;y++)for(int z=1;z<12;z++)
            helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(new BlockPos(x+32,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x+32,7,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<7;y++)for(int edge=0;edge<=12;edge++){
            helper.setBlock(new BlockPos(32,y,edge),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(44,y,edge),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(edge+32,y,0),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(edge+32,y,12),Blocks.STONE.defaultBlockState());
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(38,2,4));
        hunter.setYRot(0);
        hunter.setYHeadRot(0);
        require(hunter.temperament()==BehaviorProfile.ORDINARY,
            "A summoned Hunter must default to the ordinary wildlife profile.");
        Mob prey=helper.spawn(preyType,new BlockPos(38,2,10));
        prey.setNoAi(true);
        prey.setPersistenceRequired();
        float initialHealth=prey.getHealth();

        // Keep the deterministic test cone aligned while still exercising the server's
        // normal acquisition, route, wind-up, and LivingEntity damage path.
        helper.runAtTickTime(38,()->{
            hunter.setYRot(0);
            hunter.setYHeadRot(0);
        });
        helper.runAtTickTime(42,()->{
            require(WildlifePrey.eligible(hunter,prey),
                "The requested adult wildlife type must pass cave-prey eligibility.");
            require(hunter.wildlifeTarget()==prey,
                "An ordinary Hunter must select and commit to the visible cave wildlife target.");
            require(hunter.getTarget()==null,
                "Wildlife pursuit must not be routed through the player-only Mob target field.");
            require(hunter.gazeId()==prey.getId(),
                "The synchronized gaze must track the selected wildlife entity.");
        });

        helper.runAtTickTime(245,()->{
            require(!prey.isAlive()||prey.getHealth()<initialHealth,
                "A committed wildlife hunt must land ordinary mob damage through the LivingEntity damage pipeline.");
            require(hunter.getTarget()==null,
                "Biting wildlife must never enter player capture or execution state.");
            LOGGER.info("VORAX_GAMETEST_PASS: {}",marker);
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 280)
    public static void hunterWandersWithoutPrey(GameTestHelper helper) {
        // Give the surface planner a bounded, dark cave floor with head clearance.
        // All GameTests share one ServerLevel. Put this no-prey room above the
        // wildlife arenas so it stays inside the ticking GameTest chunk.
        for (int x = 0; x <= 12; x++) {
            for (int z = 0; z <= 12; z++) {
                helper.setBlock(new BlockPos(x, 120, z), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x, 126, z), Blocks.STONE.defaultBlockState());
            }
        }
        for (int y = 121; y < 126; y++) {
            for (int edge = 0; edge <= 12; edge++) {
                helper.setBlock(new BlockPos(0, y, edge), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(12, y, edge), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(edge, y, 0), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(edge, y, 12), Blocks.STONE.defaultBlockState());
            }
        }
        Hunter hunter = helper.spawn(Vorax.TYPE.get(), new BlockPos(6, 121, 6));
        Vec3 start = hunter.position();

        // Prove that this isolated arena starts on a valid open floor cell,
        // then prove the same support graph can reach a fixed nearby waypoint.
        Surface probe=new Surface(helper.getLevel());
        BlockPos origin=hunter.blockPosition();
        BlockPos east=origin.east(3);
        Surface.Route direct=probe.find(origin,east,false,96);
        LOGGER.info("IDLE WANDER ROUTE DEBUG: origin={} state={} open={} support={} floor={} target={} state={} open={} support={} floor={} reached={} steps={} expanded={} cost={}",
            origin,helper.getLevel().getBlockState(origin),probe.open(origin),probe.support(origin),probe.floor(origin),
            east,helper.getLevel().getBlockState(east),probe.open(east),probe.support(east),probe.floor(east),
            direct.reached(),direct.steps().size(),direct.expanded(),direct.cost());
        require(probe.open(origin)&&probe.floor(origin),
            "The targetless wander test must spawn in an open cell over a solid floor.");
        require(direct.reached()&&!direct.steps().isEmpty(),
            "The isolated targetless wander arena must admit a direct three-block surface route.");

        helper.runAtTickTime(30, () -> {
            require(hunter.wildlifeTarget()==null,
                "The vertically isolated targetless test must not acquire wildlife from another GameTest arena.");
            require(hunter.action()==Hunter.LISTEN||hunter.action()==Hunter.SNIFF,
                "A targetless Hunter must pause for an ambient listen or sniff before wandering.");
            require(hunter.getTarget()==null&&hunter.gazeId()==-1,
                "Ambient investigation must not manufacture a player target or gaze lock.");
        });

        helper.runAtTickTime(220, () -> {
            LOGGER.info("IDLE WANDER DEBUG: {} pos={} searches={} visited={} start={}",
                hunter.report(),hunter.position(),hunter.searches,hunter.visited,start);
            require(hunter.isAlive(), "A targetless Hunter must remain alive while wandering.");
            require(hunter.position().distanceToSqr(start) > 1.0,
                "A targetless Hunter must choose and walk a cave route instead of freezing.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterWandersWithoutPrey");
            helper.succeed();
        });
    }
}
