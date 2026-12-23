package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Full 3D directional sight in the same six-face support frame as locomotion. */
final class VisionModel {
    enum Zone { OUTSIDE, PERIPHERAL, PRIMARY }
    private static final double PRIMARY_DOT=Math.cos(Math.toRadians(65));
    private static final double PERIPHERAL_DOT=Math.cos(Math.toRadians(110));

    private VisionModel(){}

    /**
     * Resolve the head's forward vector in world space. Head yaw is relative
     * to the body, while BodyFrame supplies the current floor / wall / ceiling
     * basis and the discrete vertical traversal direction.
     */
    static Vec3 forward(BodyFrame frame,float relativeHeadYaw){
        double yaw=Math.toRadians(Float.isFinite(relativeHeadYaw)?relativeHeadYaw:0);
        Vec3 local=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        return frame.vectorToWorld(local).normalize();
    }

    static Zone zone(Vec3 observer,Vec3 forward,Vec3 target){
        Vec3 delta=target.subtract(observer);
        double distance=delta.length();
        if(!Double.isFinite(distance))return Zone.OUTSIDE;
        if(distance<1.0e-7)return Zone.PRIMARY;
        double forwardLength=forward.length();
        if(!Double.isFinite(forwardLength)||forwardLength<1.0e-7)return Zone.OUTSIDE;
        double dot=forward.dot(delta)/(forwardLength*distance);
        dot=Math.max(-1,Math.min(1,dot));
        if(dot>=PRIMARY_DOT)return Zone.PRIMARY;
        if(dot>=PERIPHERAL_DOT)return Zone.PERIPHERAL;
        return Zone.OUTSIDE;
    }

    /** Compatibility helper for horizontal-only geometry checks. */
    static Zone zone(Vec3 observer,float headYaw,Vec3 target){
        double yaw=Math.toRadians(headYaw);
        Vec3 forward=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        return zone(observer,forward,target);
    }
}
