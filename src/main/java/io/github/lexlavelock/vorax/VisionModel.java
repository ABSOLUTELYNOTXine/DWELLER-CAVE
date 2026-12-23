package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Directional sight geometry. Hearing is deliberately implemented separately. */
final class VisionModel {
    enum Zone { OUTSIDE, PERIPHERAL, PRIMARY }
    private static final double PRIMARY_DOT=Math.cos(Math.toRadians(65));
    private static final double PERIPHERAL_DOT=Math.cos(Math.toRadians(110));

    private VisionModel(){}

    static Zone zone(Vec3 observer,float headYaw,Vec3 target){
        double dx=target.x-observer.x,dz=target.z-observer.z;
        double length=Math.hypot(dx,dz);
        if(length<1.0e-7)return Zone.PRIMARY;
        double yaw=Math.toRadians(headYaw);
        double forwardX=-Math.sin(yaw),forwardZ=Math.cos(yaw);
        double dot=(forwardX*dx+forwardZ*dz)/length;
        if(dot>=PRIMARY_DOT)return Zone.PRIMARY;
        if(dot>=PERIPHERAL_DOT)return Zone.PERIPHERAL;
        return Zone.OUTSIDE;
    }
}
