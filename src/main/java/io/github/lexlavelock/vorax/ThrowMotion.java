package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Pure wall-throw launch vector shared by server physics and regression checks. */
public final class ThrowMotion {
    private ThrowMotion(){}

    public static Vec3 wallVelocity(Vec3 direction){
        Vec3 horizontal=direction.multiply(1,0,1).normalize();
        return horizontal.scale(1.56).add(0,.12,0);
    }
}
