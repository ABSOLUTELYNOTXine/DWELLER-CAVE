package io.github.lexlavelock.vorax;

import net.minecraft.util.Mth;

/** Small deterministic geometry helpers shared by client and server solvers. */
final class AnatomyMath {
    private AnatomyMath(){}

    static float ease(float value){
        float t=Mth.clamp(value,0.0f,1.0f);
        return t*t*(3.0f-2.0f*t);
    }
}
