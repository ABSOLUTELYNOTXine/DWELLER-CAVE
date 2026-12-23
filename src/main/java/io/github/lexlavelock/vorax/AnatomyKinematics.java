package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/**
 * Shared, deterministic joint geometry used by the visible rig and the
 * server-authored anatomy solver. Collision clearance is deliberately not
 * handled here; callers apply their own world-contact constraints afterward.
 */
final class AnatomyKinematics {
    record TwoBoneJoint(Vec3 joint,Vec3 axis,Vec3 bend){
        TwoBoneJoint {
            if(!finite(joint)||!finite(axis)||!finite(bend))
                throw new IllegalArgumentException("Non-finite two-bone solution");
        }

        Vec3 pivot(){return joint.subtract(bend);}
    }

    private static final double MIN_SPAN=.005;
    private static final double POLE_EPSILON_SQUARED=1.0e-6;

    private AnatomyKinematics(){}

    /**
     * Projects the proximal joint of a two-link chain onto the circle implied
     * by the root, tip and preferred pole. The requested end point is retained;
     * callers separately decide how to handle targets outside total reach.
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
            axis=new Vec3(0,1,0);
            span=MIN_SPAN;
        }else{
            axis=delta.scale(1.0/span);
        }

        double along=MthClamp(
            (upperLength*upperLength-lowerLength*lowerLength+span*span)/(2.0*span),
            -upperLength,upperLength);
        double radius=Math.sqrt(Math.max(.001,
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
        return new TwoBoneJoint(pivot.add(bend),axis,bend);
    }

    private static double MthClamp(double value,double min,double max){
        return Math.max(min,Math.min(max,value));
    }

    private static boolean finite(Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&
            Double.isFinite(value.y)&&Double.isFinite(value.z);
    }
}
