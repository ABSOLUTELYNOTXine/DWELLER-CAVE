package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/**
 * Shared, deterministic joint geometry used by the visible rig and the
 * server-authored anatomy solver. Collision clearance is deliberately not
 * handled here; callers apply their own world-contact constraints afterward.
 */
final class AnatomyKinematics {
    record TwoBoneJoint(Vec3 joint,Vec3 target,Vec3 axis,Vec3 bend){
        TwoBoneJoint {
            if(!finite(joint)||!finite(target)||!finite(axis)||!finite(bend))
                throw new IllegalArgumentException("Non-finite two-bone solution");
        }

        Vec3 pivot(){return joint.subtract(bend);}
    }

    private static final double MIN_SPAN=.005;
    private static final double POLE_EPSILON_SQUARED=1.0e-6;

    private AnatomyKinematics(){}

    /**
     * Projects the proximal joint of a two-link chain onto the circle implied
     * by the root, reachable tip and preferred pole. The returned target is
     * clamped to the annulus between the two link lengths, so neither segment
     * can stretch past its authored mesh length or collapse through the root.
     *
     * A pole parallel to the chain is not a valid bend plane. In that case a
     * stable axis-dependent perpendicular is selected instead of normalizing
     * a zero vector, which used to collapse knees and elbows unpredictably.
     */
    static TwoBoneJoint projectTwoBoneJoint(Vec3 root,Vec3 tip,Vec3 pole,
                                            double upperLength,double lowerLength){
        if(!finite(root)||!finite(tip)||!finite(pole)||
            !Double.isFinite(upperLength)||!Double.isFinite(lowerLength)||
            upperLength<=0||lowerLength<=0)
            throw new IllegalArgumentException("Invalid two-bone joint input");

        Vec3 delta=tip.subtract(root);
        double span=delta.length();
        Vec3 axis;
        if(!Double.isFinite(span))throw new IllegalArgumentException("Non-finite two-bone span");
        if(span<MIN_SPAN){
            // Choose only a stable reference direction here. The requested
            // span is then clamped to the true minimum reach of both links.
            axis=new Vec3(0,1,0);
            span=0.0;
        }else{
            axis=delta.scale(1.0/span);
        }

        double minimumSpan=Math.abs(upperLength-lowerLength)+MIN_SPAN;
        double maximumSpan=upperLength+lowerLength-MIN_SPAN;
        if(maximumSpan<minimumSpan)
            throw new IllegalArgumentException("Two-bone links are too short to form a stable chain");
        double solvedSpan=clamp(span,minimumSpan,maximumSpan);
        Vec3 solvedTarget=root.add(axis.scale(solvedSpan));

        double along=(upperLength*upperLength-lowerLength*lowerLength+
            solvedSpan*solvedSpan)/(2.0*solvedSpan);
        double radius=Math.sqrt(Math.max(0,
            upperLength*upperLength-along*along));
        Vec3 pivot=root.add(axis.scale(along));

        Vec3 poleOffset=pole.subtract(root);
        Vec3 bend=poleOffset.subtract(axis.scale(poleOffset.dot(axis)));
        if(bend.lengthSqr()<POLE_EPSILON_SQUARED){
            Vec3 reference=Math.abs(axis.y)<.9
                ?new Vec3(0,1,0)
                :new Vec3(1,0,0);
            bend=reference.subtract(axis.scale(reference.dot(axis)));
        }
        double bendLength=bend.length();
        if(!Double.isFinite(bendLength)||bendLength<1.0e-9)
            throw new IllegalStateException("Could not construct a perpendicular joint pole");
        bend=bend.scale(radius/bendLength);
        return new TwoBoneJoint(pivot.add(bend),solvedTarget,axis,bend);
    }

    static org.joml.Quaternionf orientationAlongY(Vec3 start,Vec3 end,
                                                      org.joml.Quaternionf fallback){
        if(!finite(start)||!finite(end))
            throw new IllegalArgumentException("Non-finite segment endpoints");
        Vec3 delta=end.subtract(start);
        double length=delta.length();
        if(!Double.isFinite(length))
            throw new IllegalArgumentException("Non-finite segment length");
        if(length<1.0e-8){
            if(fallback==null)return new org.joml.Quaternionf();
            return new org.joml.Quaternionf(fallback).normalize();
        }
        // Compute the shortest rotation from local +Y in double precision.
        // Float dot products lose meaningful low bits when a link points almost
        // straight down (dot ~= -1), which makes the resulting OBB axis drift
        // away from the exact decoded IK endpoints.
        double dx=delta.x/length,dy=delta.y/length,dz=delta.z/length;
        double qx=dz,qz=-dx,qw=1.0+dy;
        double quaternionLengthSquared=qx*qx+qz*qz+qw*qw;
        if(quaternionLengthSquared<1.0e-24){
            // The exact antiparallel case has no unique shortest-turn axis.
            // Pick a deterministic half-turn around X, which maps +Y to -Y.
            return new org.joml.Quaternionf(1,0,0,0);
        }
        double inverseLength=1.0/Math.sqrt(quaternionLengthSquared);
        return new org.joml.Quaternionf(
            (float)(qx*inverseLength),0,(float)(qz*inverseLength),
            (float)(qw*inverseLength)).normalize();
    }

    private static double clamp(double value,double min,double max){
        return Math.max(min,Math.min(max,value));
    }

    private static boolean finite(Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&
            Double.isFinite(value.y)&&Double.isFinite(value.z);
    }
}
