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
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side integration coverage for the isolated Forge multipart probe and
 * production Hunter anatomy regions, OBB queries, projectile damage and native
 * Player.attack critical handling. Live client tracking and network dispatch remain
 * separate acceptance tests.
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
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 500)
    public static void hunterPartsFollowBodyPoseAndRouteDamage(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(1,2,1));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);

        helper.runAtTickTime(1,()->{
            PartEntity<?>[] parts=hunter.getParts();
            Hunter.HitRegion[] hitRegions=Hunter.HitRegion.values();
            AnatomyRegion[] anatomyRegions={
                AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,AnatomyRegion.BRIDGE,
                AnatomyRegion.NECK,AnatomyRegion.TORSO,AnatomyRegion.WAIST,
                AnatomyRegion.LEFT_UPPER_ARM,AnatomyRegion.LEFT_FOREARM,AnatomyRegion.LEFT_PALM,
                AnatomyRegion.RIGHT_UPPER_ARM,AnatomyRegion.RIGHT_FOREARM,AnatomyRegion.RIGHT_PALM,
                AnatomyRegion.LEFT_THIGH,AnatomyRegion.LEFT_SHIN,AnatomyRegion.LEFT_FOOT,
                AnatomyRegion.RIGHT_THIGH,AnatomyRegion.RIGHT_SHIN,AnatomyRegion.RIGHT_FOOT
            };
            require(parts.length==18&&hitRegions.length==parts.length&&anatomyRegions.length==parts.length,
                "Hunter must expose one registered child for every solved anatomical damage region.");
            require(!hunter.isPickable(),
                "The broad root AABB must not compete with the individual anatomical parts.");

            AnatomyPose anatomy=hunter.anatomyPose();
            Set<Integer> ids=new HashSet<>();
            ServerLevel level=helper.getLevel();
            for(int i=0;i<parts.length;i++){
                PartEntity<?> part=parts[i];
                AnatomyPose.PartPose solved=anatomy.require(anatomyRegions[i]);
                AABB broad=part.getBoundingBox(),exact=solved.worldBounds();
                double epsilon=1.0e-5;
                require(part.isPickable(),
                    "Every solved anatomical child must be pickable.");
                require(ids.add(part.getId())&&part.getId()!=hunter.getId(),
                    "All eighteen child IDs must be unique and distinct from the parent ID.");
                require(level.getPartEntities().contains(part)&&
                        level.getEntityOrPart(part.getId())==part,
                    "Every anatomical child ID must resolve to the exact registered PartEntity.");
                require(broad.minX<=exact.minX+epsilon&&broad.minY<=exact.minY+epsilon&&
                        broad.minZ<=exact.minZ+epsilon&&broad.maxX>=exact.maxX-epsilon&&
                        broad.maxY>=exact.maxY-epsilon&&broad.maxZ>=exact.maxZ-epsilon,
                    "Each child AABB must conservatively contain its exact oriented mesh bounds.");
                require(Math.abs(broad.getCenter().distanceTo(solved.worldCenter()))<1.0e-5,
                    "Each broad-phase child must be centred on the same server-authored mesh transform.");
                assertPacketTarget(level,part,"HUNTER "+hitRegions[i].name());
            }

            AABB culling=hunter.getBoundingBoxForCulling();
            for(AnatomyRegion region:anatomyRegions){
                require(culling.contains(anatomy.require(region).worldCenter()),
                    "Renderer culling must include every independently solved anatomical mesh.");
            }

            AnatomyPose.PartPose skull=anatomy.require(AnatomyRegion.SKULL);
            AnatomyPose.PartPose muzzle=anatomy.require(AnatomyRegion.MUZZLE);
            AnatomyPose.PartPose bridge=anatomy.require(AnatomyRegion.BRIDGE);
            require(muzzle.contains(muzzle.worldCenter())&&bridge.contains(bridge.worldCenter()),
                "Facial child regions must use their exact oriented mesh geometry.");
            org.joml.Vector3f forward=skull.worldOrientation().transform(new org.joml.Vector3f(0,0,1));
            Vec3 rayStart=skull.worldCenter().subtract(forward.x*2,forward.y*2,forward.z*2);
            Vec3 rayEnd=skull.worldCenter().add(forward.x*2,forward.y*2,forward.z*2);
            AnatomyPose.RayHit nearest=hunter.pickAnatomyRegion(rayStart,rayEnd).orElseThrow(
                ()->new IllegalStateException("A ray through the skull must intersect a solved anatomical mesh."));
            Hunter.HitRegion selected=Hunter.hitRegion(nearest.region());
            require(selected!=null&&hunter.resolvesAnatomicalRay(selected,rayStart,rayEnd),
                "The server narrow phase must return the nearest solved region, including limbs.");
            Hunter.HitRegion wrong=selected==Hunter.HitRegion.HEAD?Hunter.HitRegion.WAIST:Hunter.HitRegion.HEAD;
            require(!hunter.resolvesAnatomicalRay(wrong,rayStart,rayEnd),
                "The server narrow phase must reject a child that is not the nearest actual mesh intersection.");

            require(level.getEntities(hunter,parts[0].getBoundingBox().inflate(.01),
                    entity->entity==parts[0]).contains(parts[0]),
                "AABB queries must find the HEAD child independently of the parent root bounds.");
            require(parts[0].hurt(level.damageSources().generic(),1.0F),
                "HEAD must delegate damage to the parent.");
            require(hunter.lastHitRegion()==hitRegions[0]&&hunter.hitSequence()==1,
                "The first anatomical hit must record its exact requested region once.");
        });

        // Space accepted generic hits beyond vanilla's hurt-resistance window.
        // This verifies every region's independent parent-damage route and enum mapping.
        for(int i=1;i<18;i++){
            final int index=i;
            helper.runAtTickTime(1+23*i,()->{
                require(hunter.lastHitRegion()==Hunter.HitRegion.values()[index-1]&&
                        hunter.hitSequence()==index,
                    "The previous anatomical hit marker must remain stable until the next region is hit.");
                require(hunter.getParts()[index].hurt(helper.getLevel().damageSources().generic(),1.0F),
                    "Every anatomical PartEntity must delegate accepted damage to the parent.");
                require(hunter.lastHitRegion()==Hunter.HitRegion.values()[index]&&
                        hunter.hitSequence()==index+1,
                    "Every accepted child hit must record the correct anatomical region exactly once.");
            });
        }

        helper.runAtTickTime(1+23*18,()->{
            PartEntity<?>[] parts=hunter.getParts();
            require(hunter.hitSequence()==18&&hunter.lastHitRegion()==Hunter.HitRegion.RIGHT_FOOT,
                "All eighteen anatomical regions must route one accepted hit to the parent.");
            for(PartEntity<?> part:parts){
                require(helper.getLevel().getPartEntities().contains(part),
                    "Every anatomical child must remain registered while its parent exists.");
            }

            ServerLevel level=helper.getLevel();
            var shooter=FakePlayerFactory.getMinecraft(level);
            AnatomyPose.PartPose muzzlePose=hunter.anatomyPose().require(AnatomyRegion.MUZZLE);
            org.joml.Vector3f muzzleForward=muzzlePose.worldOrientation().transform(
                new org.joml.Vector3f(0,0,1));
            Vec3 muzzleDirection=new Vec3(muzzleForward.x,muzzleForward.y,muzzleForward.z).normalize();
            Vec3 arrowStart=muzzlePose.worldCenter().add(muzzleDirection.scale(.4));
            Arrow arrow=new Arrow(level,shooter);
            arrow.setPos(arrowStart.x,arrowStart.y,arrowStart.z);
            arrow.setDeltaMovement(muzzleDirection.scale(-.8));
            AABB arrowSweep=arrow.getBoundingBox()
                .expandTowards(arrow.getDeltaMovement()).inflate(.01);
            require(level.getEntities(arrow,arrowSweep,candidate->candidate==parts[1]).contains(parts[1]),
                "The standard swept entity query must discover the muzzle PartEntity along the arrow path.");
            require(parts[1].hurt(level.damageSources().arrow(arrow,shooter),4.0F),
                "An arrow's swept segment must reach the transformed muzzle mesh.");
            require(hunter.lastHitRegion()==Hunter.HitRegion.MUZZLE&&hunter.hitSequence()==19,
                "Arrow damage must be assigned to the actual nearest anatomical region.");
        });

        helper.runAtTickTime(1+23*19,()->{
            AnatomyPose.PartPose neckPose=hunter.anatomyPose().require(AnatomyRegion.NECK);
            org.joml.Vector3f neckForward=neckPose.worldOrientation().transform(
                new org.joml.Vector3f(0,0,1));
            Vec3 neckDirection=new Vec3(neckForward.x,neckForward.y,neckForward.z).normalize();
            Vec3 snowballStart=neckPose.worldCenter().add(neckDirection.scale(.4));
            ServerLevel level=helper.getLevel();
            var shooter=FakePlayerFactory.getMinecraft(level);
            Snowball snowball=new Snowball(level,shooter);
            snowball.setPos(snowballStart.x,snowballStart.y,snowballStart.z);
            snowball.setDeltaMovement(neckDirection.scale(-.8));
            AABB snowballSweep=snowball.getBoundingBox()
                .expandTowards(snowball.getDeltaMovement()).inflate(.01);
            require(level.getEntities(snowball,snowballSweep,candidate->candidate==hunter.getParts()[3])
                    .contains(hunter.getParts()[3]),
                "The standard swept entity query must discover the neck PartEntity along a thrown projectile path.");
            AnatomyPose.RayHit expectedSnowballHit=hunter.pickAnatomyRegion(
                snowball.position(),snowball.position().add(snowball.getDeltaMovement())).orElseThrow(
                    ()->new IllegalStateException("The thrown-projectile sweep must intersect the solved anatomy."));
            require(hunter.getParts()[3].hurt(level.damageSources().thrown(snowball,shooter),2.0F),
                "A non-arrow projectile must use the same transformed-mesh hit selection.");
            require(hunter.lastHitRegion()==Hunter.hitRegion(expectedSnowballHit.region())&&
                    hunter.hitSequence()==20,
                "Non-arrow projectile routing must record the nearest OBB selected from its swept path; expected="+
                    expectedSnowballHit.region()+" actual="+hunter.lastHitRegion());
        });

        helper.runAtTickTime(1+23*20,()->{
            require(hunter.hitSequence()==20,"Both projectile types must delegate exactly one hit.");
            PartEntity<?>[] parts=hunter.getParts();
            hunter.discard();
            for(PartEntity<?> part:parts){
                require(!helper.getLevel().getPartEntities().contains(part),
                    "Removing the parent must unregister all eighteen anatomical children.");
            }
            LOGGER.info("VORAX_GAMETEST_PASS: hunterPartsFollowBodyPoseAndRouteDamage");
            helper.succeed();
        });
    }

    private static void aimAt(Player player,AnatomyPose.PartPose target){
        Vec3 eye=target.worldCenter().add(0,0,-2);
        player.setPos(eye.x,eye.y-player.getEyeHeight(),eye.z);
        Vec3 direction=target.worldCenter().subtract(player.getEyePosition()).normalize();
        player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        player.setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
    }

    private static void chargeAttack(Player player){
        // A FakePlayer is not level-ticked like a connected player. Use a short
        // test-only cooldown so Player.attack sees a fully charged vanilla hit.
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(40.0D);
        player.resetAttackStrengthTicker();
        require(player.getAttackStrengthScale(.5F)>.9F,
            "The test player must have a fully charged attack before striking a multipart child.");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterMultipartCriticalHits(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(1,2,1));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        var attacker=FakePlayerFactory.getMinecraft(helper.getLevel());
        attacker.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(10.0D);
        attacker.setNoGravity(true);
        float[] ordinaryDamage={0.0F};

        helper.runAtTickTime(1,()->{
            chargeAttack(attacker);
            aimAt(attacker,hunter.anatomyPose().require(AnatomyRegion.SKULL));
            attacker.setSprinting(false);
            attacker.setOnGround(true);
            attacker.fallDistance=0.0F;
            float before=hunter.getHealth();
            attacker.attack(hunter.getParts()[0]);
            ordinaryDamage[0]=before-hunter.getHealth();
            require(Math.abs(ordinaryDamage[0]-10.0F)<.05F,
                "Forge Player.attack must deliver one ordinary fully charged strike through the skull PartEntity.");
        });

        helper.runAtTickTime(24,()->{
            hunter.setHealth(hunter.getMaxHealth());
            chargeAttack(attacker);
            aimAt(attacker,hunter.anatomyPose().require(AnatomyRegion.SKULL));
            attacker.setSprinting(false);
            attacker.setOnGround(false);
            attacker.fallDistance=1.0F;
            float before=hunter.getHealth();
            attacker.attack(hunter.getParts()[0]);
            float criticalDamage=before-hunter.getHealth();
            require(criticalDamage>ordinaryDamage[0]*1.45F&&criticalDamage<ordinaryDamage[0]*1.55F,
                "Forge Player.attack must apply its native 1.5x CriticalHitEvent modifier exactly once through PartEntity.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterMultipartCriticalHits");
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
        if(prey instanceof AgeableMob ageable)ageable.setAge(0);
        float initialHealth=prey.getHealth();

        // Keep the deterministic test cone aligned while still exercising the server's
        // normal acquisition, route, wind-up, and LivingEntity damage path.
        helper.runAtTickTime(38,()->{
            hunter.setYRot(0);
            hunter.setYHeadRot(0);
        });
        int acquisitionCheckTick=preyType==EntityType.VILLAGER?72:42;
        helper.runAtTickTime(acquisitionCheckTick,()->{
            ServerLevel preyLevel=helper.getLevel();
            boolean baby=prey instanceof AgeableMob ageable&&ageable.isBaby();
            String eligibilityState="type="+prey.getType()+" pos="+prey.blockPosition()+
                " alive="+prey.isAlive()+" removed="+prey.isRemoved()+
                " invulnerable="+prey.isInvulnerable()+" invisible="+prey.isInvisible()+
                " onFire="+prey.isOnFire()+" inWater="+prey.isInWater()+
                " passenger="+prey.isPassenger()+" vehicle="+prey.isVehicle()+
                " named="+prey.hasCustomName()+" baby="+baby+
                " blockLight="+preyLevel.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,prey.blockPosition())+
                " skyLight="+preyLevel.getBrightness(net.minecraft.world.level.LightLayer.SKY,prey.blockPosition())+
                " canSeeSky="+preyLevel.canSeeSky(prey.blockPosition())+
                " chunkLoaded="+preyLevel.hasChunkAt(prey.blockPosition());
            require(WildlifePrey.eligible(hunter,prey),
                "The requested adult wildlife type must pass cave-prey eligibility: "+eligibilityState);
            BodyFrame viewFrame=BodyFrame.of(hunter.position(),hunter.side(),hunter.getYRot(),0);
            VisionModel.Zone viewZone=VisionModel.zone(hunter.getEyePosition(),viewFrame,
                hunter.getYHeadRot()-hunter.getYRot(),prey.position());
            boolean eyeRay=Encounter.clear(helper.getLevel(),hunter.getEyePosition(),prey.getEyePosition(),hunter);
            boolean lowerRay=Encounter.clear(helper.getLevel(),hunter.getEyePosition(),prey.position().add(0,.28,0),hunter);
            String acquisitionState=hunter.report()+" action="+hunter.action()+
                " yaw="+hunter.getYRot()+" headYaw="+hunter.getYHeadRot()+
                " pos="+hunter.position()+" target="+prey.position()+" gaze="+hunter.gazeId()+
                " viewZone="+viewZone+" eyeRay="+eyeRay+" lowerRay="+lowerRay+
                " distance="+hunter.distanceToSqr(prey);
            require(hunter.wildlifeTarget()==prey,
                "An ordinary Hunter must select and commit to the visible cave wildlife target; "+acquisitionState);
            require(hunter.getTarget()==null,
                "Wildlife pursuit must not be routed through the player-only Mob target field.");
            net.minecraft.world.entity.Entity gazeEntity=hunter.gazeId()<0?null:
                helper.getLevel().getEntity(hunter.gazeId());
            String gazeState="gaze="+hunter.gazeId()+" expected="+prey.getId()+
                " gazeEntity="+(gazeEntity==null?"null":gazeEntity.getType()+"/"+gazeEntity.getId())+
                " wildlifeTargetId="+(hunter.wildlifeTarget()==null?-1:hunter.wildlifeTarget().getId())+
                " wildlifeTargetType="+(hunter.wildlifeTarget()==null?"null":hunter.wildlifeTarget().getType())+
                " playerTarget="+hunter.getTarget()+" phase="+hunter.phase()+
                " action="+hunter.action()+" report="+hunter.report();
            require(hunter.gazeId()==prey.getId(),
                "The synchronized gaze must track the selected wildlife entity; "+gazeState+
                " perception={"+acquisitionState+"}");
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
            for (int x = 1; x < 12; x++) {
                for (int z = 1; z < 12; z++) {
                    // The shared GameTest ServerLevel is not void; its
                    // generated ocean can occupy an otherwise "empty" cell.
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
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
            double displacementSqr=hunter.position().distanceToSqr(start);
            LOGGER.info("IDLE WANDER DEBUG: {} pos={} displacementSqr={} searches={} visited={} start={} locomotion={} head={}",
                hunter.report(),hunter.position(),displacementSqr,hunter.searches,hunter.visited,start,
                hunter.locomotionDebug(),hunter.headMovementDebug());
            require(hunter.isAlive(), "A targetless Hunter must remain alive while wandering.");
            require(hunter.wildlifeTarget()==null&&hunter.getTarget()==null&&hunter.gazeId()==-1,
                "Targetless wandering must not manufacture a prey or player target.");
            require(hunter.searches>0&&hunter.visited>0,
                "A targetless Hunter must actually expand reachable Surface routes before moving.");
            require(displacementSqr>.25,
                "A targetless Hunter must make at least half a block of real movement instead of freezing.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterWandersWithoutPrey");
            helper.succeed();
        });
    }
}
