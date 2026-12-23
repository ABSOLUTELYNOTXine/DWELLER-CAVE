package io.github.lexlavelock.vorax;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

final class WorldCollision {
    private WorldCollision(){}

    static boolean noBlockCollision(Level level,Entity entity,AABB bounds){
        return level.getWorldBorder().isWithinBounds(bounds)
            &&!level.getBlockCollisions(entity,bounds).iterator().hasNext();
    }
}
