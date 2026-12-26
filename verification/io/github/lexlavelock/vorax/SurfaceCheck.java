package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Deterministic checks for the position-and-support-face identity of route states. */
public final class SurfaceCheck {
    private SurfaceCheck() {}

    public static void main(String[] args) {
        Surface.StateCosts costs = new Surface.StateCosts();
        BlockPos shared = new BlockPos(12, 64, -7);

        for (Direction face : Direction.values()) {
            require(costs.get(shared, face) == Double.POSITIVE_INFINITY,
                "An unseen route state must start at positive infinity: " + face);
            costs.put(shared, face, 100.0 + face.ordinal());
        }

        for (Direction face : Direction.values()) {
            require(Double.compare(costs.get(shared, face), 100.0 + face.ordinal()) == 0,
                "Each support face must retain its own cost at the same block position: " + face);
        }

        costs.put(shared, Direction.NORTH, 7.25);
        require(Double.compare(costs.get(shared, Direction.NORTH), 7.25) == 0,
            "Updating one support face must replace only that face's cost.");
        for (Direction face : Direction.values()) {
            if (face == Direction.NORTH) continue;
            require(Double.compare(costs.get(shared, face), 100.0 + face.ordinal()) == 0,
                "Updating one face must not overwrite another face: " + face);
        }

        BlockPos second = shared.offset(2, -1, 3);
        costs.put(second, Direction.UP, 3.5);
        require(Double.compare(costs.get(second, Direction.UP), 3.5) == 0,
            "A second block position must own an independent route state.");
        require(Double.compare(costs.get(shared, Direction.UP), 100.0 + Direction.UP.ordinal()) == 0,
            "A second position must not overwrite the first position's face costs.");

        costs.clear();
        for (BlockPos position : new BlockPos[]{shared, second}) {
            for (Direction face : Direction.values()) {
                require(costs.get(position, face) == Double.POSITIVE_INFINITY,
                    "Clearing the search must discard every position/face state.");
            }
        }

        System.out.println("PASS independent route costs for all six support faces and multiple block positions");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
