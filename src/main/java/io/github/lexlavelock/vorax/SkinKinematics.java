package io.github.lexlavelock.vorax;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Segment-length and two-link kinematics shared by the procedural renderer. */
final class SkinKinematics {
    private SkinKinematics(){}

    static double length(SkinMeshes.Part part){
        return part.h-.065;
    }

    static double length(AnatomyGeometry.Shape shape){
        return shape.height()-.065;
    }

    static Vec3 within(Vec3 root,Vec3 goal,double reach){
        Vec3 delta=goal.subtract(root);
        return delta.lengthSqr()>reach*reach?
            root.add(delta.normalize().scale(reach)):goal;
    }

    /**
     * Two rigid links meet on a circle. The preferred bend is tested against
     * the shared visual clearance volume, then swivelled along the same arc.
     */
    static Vec3 joint(Clearance clearance,Vec3 root,Vec3 tip,Vec3 pole,
                      SkinMeshes.Part upper,SkinMeshes.Part lower){
        double upperLength=length(upper),lowerLength=length(lower);
        Vec3 axis=tip.subtract(root);
        double span=Math.max(.005,axis.length());
        Vec3 along=axis.scale(1/span);
        double reach=Mth.clamp(
            (upperLength*upperLength-lowerLength*lowerLength+span*span)/(2*span),
            -upperLength,upperLength);
        Vec3 pivot=root.add(along.scale(reach));
        double radius=Math.sqrt(Math.max(.001,upperLength*upperLength-reach*reach));
        Vec3 bend=pole.subtract(along.scale(pole.dot(along))).normalize().scale(radius);
        Vec3 desired=pivot.add(bend);
        Vec3 best=clearance.joint(desired,.19);
        double error=best.distanceToSqr(desired);
        if(error<.001)return best;
        Vec3 other=along.cross(bend);
        for(int i=1;i<=4;i++)for(int side:Skin.SIDES){
            double angle=i*side*.53;
            Vec3 candidate=pivot.add(bend.scale(Skin.cos(angle)))
                .add(other.scale(Skin.sin(angle)));
            Vec3 fit=clearance.joint(candidate,.19);
            double score=fit.distanceToSqr(candidate)+i*.005;
            if(score<error){error=score;best=fit;}
        }
        return best;
    }

    /** Two-link solution in a vertical plane with an authored bend direction. */
    static Vec3 planar(Vec3 base,Vec3 end,double x,
                       SkinMeshes.Part upper,SkinMeshes.Part lower,boolean forward){
        double dz=end.z-base.z,dy=end.y-base.y;
        double span=Math.max(.01,Math.hypot(dz,dy));
        double a=length(upper),b=length(lower);
        double u=Mth.clamp((a*a-b*b+span*span)/(2*span),-a,a);
        double offset=Math.sqrt(Math.max(0,a*a-u*u))*(forward?1:-1);
        return Skin.v(x,base.y+(dy*u-dz*offset)/span,
            base.z+(dz*u+dy*offset)/span);
    }

    /** Closest distance from a fitted palm centre to the oriented forearm box. */
    static double wristDistance(Matrix4f bone,Matrix4f pad){
        SkinMeshes.Part forearm=SkinMeshes.FOREARM;
        double x=pad.m30()-bone.m30();
        double y=pad.m31()-bone.m31();
        double z=pad.m32()-bone.m32();
        double dx=Math.max(0,Math.abs(x*bone.m00()+y*bone.m01()+z*bone.m02())-forearm.w*.5);
        double dy=Math.max(0,Math.abs(x*bone.m10()+y*bone.m11()+z*bone.m12())-forearm.h*.5);
        double dz=Math.max(0,Math.abs(x*bone.m20()+y*bone.m21()+z*bone.m22())-forearm.d*.5);
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }
}
