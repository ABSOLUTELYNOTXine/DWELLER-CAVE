package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Deterministic geometry and trigger-boundary checks for corner ambushes. */
public final class CornerCheck {
    private CornerCheck() {}

    public static void main(String[] args) {
        int tested = 0;
        for (Direction forward : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            for (int sign : new int[]{-1, 1}) {
                Corner corner = new Corner(new BlockPos(4, 64, -7), forward, sign);
                Vec3 center = Vec3.atBottomCenterOf(corner.feet()).add(0, 2.44, 0);
                Direction out = corner.openSide();
                Vec3 focus = center.relative(forward, 14).relative(out, .28).add(0, -.9, 0);
                Vec3 eye = corner.peekEyes(center, focus, false);
                double lean = corner.lean(center, focus, false);
                require(Double.isFinite(lean) && lean >= .23 && lean <= .73,
                    "Peek lean must stay inside its physical socket range.");
                require(eye.distanceTo(center) < 1.4,
                    "The solved eye position must remain attached to the skull pivot.");

                Vec3 clue = center.relative(forward, 15).relative(out, .3).add(0, .4, 0);
                Vec3 shadow = corner.shadowLine(center.relative(forward.getOpposite(), .12), clue);
                require(Double.isFinite(shadow.x) && Double.isFinite(shadow.z),
                    "The shadow-line target must remain finite.");
                double depth = shadow.subtract(Vec3.atBottomCenterOf(corner.feet()))
                    .dot(Vec3.atLowerCornerOf(forward.getNormal()));
                double lateral = shadow.subtract(Vec3.atBottomCenterOf(corner.feet()))
                    .dot(Vec3.atLowerCornerOf(out.getNormal()));
                require(depth >= -.13 && depth <= .25 && lateral >= -.13 && lateral <= 1.27,
                    "The shadow-line waypoint must stay alongside the return wall.");

                Vec3 turn = corner.turn(shadow);
                double forwardProgress = turn.subtract(shadow)
                    .dot(Vec3.atLowerCornerOf(forward.getNormal()));
                require(Double.isFinite(turn.x) && Double.isFinite(turn.z) && forwardProgress >= -.001,
                    "The turn waypoint must not send the body backwards through the jamb.");

                require(!Corner.approachedMouth(8, 7),
                    "A one-block change alone must not trigger the ambush.");
                require(Corner.approachedMouth(8, 6.8),
                    "A new approach beyond the retreat threshold must trigger.");
                require(Corner.approachedMouth(8, 1.49),
                    "Being inside the immediate mouth threshold must trigger.");
                require(!Corner.approachedMouth(8, 8),
                    "An unchanged stale position must not trigger.");
                tested++;
            }
        }
        System.out.println("PASS corner geometry and trigger boundaries in " + tested + " orientations");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
