package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/**
 * Directional sight in a six-face support frame. The horizontal field is
 * deliberately broad, while elevation remains constrained to the creature's
 * support plane so a floor-facing head does not see directly through itself.
 */
final class VisionModel {
    enum Zone { OUTSIDE, PERIPHERAL, PRIMARY }
    private static final double PRIMARY_DOT=Math.cos(Math.toRadians(65));
    private static final double PERIPHERAL_DOT=Math.cos(Math.toRadians(110));
    private static final double MAX_ELEVATION_DOT=Math.sin(Math.toRadians(70));

    private VisionModel(){}

    static Vec3 forward(BodyFrame frame,float relativeHeadYaw){
        double yaw=Math.toRadians(Float.isFinite(relativeHeadYaw)?relativeHeadYaw:0);
        Vec3 local=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        return frame.vectorToWorld(local).normalize();
    }

    static Zone zone(Vec3 observer,BodyFrame frame,float relativeHeadYaw,Vec3 target){
        return zone(observer,forward(frame,relativeHeadYaw),frame.up(),target);
    }

    static Zone zone(Vec3 observer,Vec3 forward,Vec3 supportUp,Vec3 target){
        Vec3 delta=target.subtract(observer);
        double distance=delta.length();
        if(!Double.isFinite(distance))return Zone.OUTSIDE;
        if(distance<1.0e-7)return Zone.PRIMARY;
        double forwardLength=forward.length(),upLength=supportUp.length();
        if(!Double.isFinite(forwardLength)||forwardLength<1.0e-7||
            !Double.isFinite(upLength)||upLength<1.0e-7)return Zone.OUTSIDE;

        Vec3 direction=delta.scale(1.0/distance);
        double elevation=Math.abs(direction.dot(supportUp)/upLength);
        if(elevation>MAX_ELEVATION_DOT)return Zone.OUTSIDE;

        double dot=forward.dot(direction)/forwardLength;
        dot=Math.max(-1,Math.min(1,dot));
        if(dot>=PRIMARY_DOT)return Zone.PRIMARY;
        if(dot>=PERIPHERAL_DOT)return Zone.PERIPHERAL;
        return Zone.OUTSIDE;
    }

    /** Compatibility helper for horizontal-only geometry checks. */
    static Zone zone(Vec3 observer,float headYaw,Vec3 target){
        double yaw=Math.toRadians(headYaw);
        Vec3 forward=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        return zone(observer,forward,new Vec3(0,1,0),target);
    }
}
