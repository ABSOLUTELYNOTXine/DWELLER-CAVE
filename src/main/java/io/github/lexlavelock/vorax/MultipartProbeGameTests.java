package io.github.lexlavelock.vorax;

import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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
    @GameTest(templateNamespace = "minecraft", template = "empty", timeoutTicks = 90)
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
}
