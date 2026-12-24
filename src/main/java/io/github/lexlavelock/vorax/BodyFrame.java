package io.github.lexlavelock.vorax;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/**
 * Orthonormal coordinate frame attached to one of the creature's six support faces.
 * Local X is lateral, local Y follows the support normal, and local Z faces forward.
 */
final class BodyFrame {
    private final Vec3 origin;
    private final Vec3 right;
    private final Vec3 up;
    private final Vec3 forward;

    private BodyFrame(Vec3 origin,Vec3 right,Vec3 up,Vec3 forward){
        this.origin=origin;
        this.right=right;
        this.up=up;
        this.forward=forward;
    }

    static BodyFrame of(Vec3 origin,Direction supportSide,float yawDegrees,int aim){
        Vec3 up=Vec3.atLowerCornerOf(supportSide.getOpposite().getNormal());
        double angle=Math.toRadians(yawDegrees);
        Vec3 direction=new Vec3(-Math.sin(angle),0,Math.cos(angle));
        if(supportSide.getAxis().isHorizontal()&&aim!=0)
            direction=new Vec3(0,Math.signum(aim),0);
        if(Math.abs(up.dot(direction))>.94)
            direction=new Vec3(0,1,0);
        Vec3 right=up.cross(direction).normalize();
        Vec3 forward=right.cross(up).normalize();
        return new BodyFrame(origin,right,up,forward);
    }

    Vec3 origin(){return origin;}
    Vec3 right(){return right;}
    Vec3 up(){return up;}
    Vec3 forward(){return forward;}

    Vec3 toWorld(Vec3 local){
        return origin.add(right.scale(local.x))
            .add(up.scale(local.y))
            .add(forward.scale(local.z));
    }

    Vec3 toLocal(Vec3 world){
        return vectorToLocal(world.subtract(origin));
    }

    Vec3 vectorToLocal(Vec3 worldVector){
        return new Vec3(worldVector.dot(right),worldVector.dot(up),worldVector.dot(forward));
    }

    Vec3 vectorToWorld(Vec3 localVector){
        return right.scale(localVector.x)
            .add(up.scale(localVector.y))
            .add(forward.scale(localVector.z));
    }

    Vec3 rebaseVectorTo(BodyFrame nextFrame,Vec3 localVector){
        return nextFrame.vectorToLocal(vectorToWorld(localVector));
    }

    BodyFrame translated(Vec3 displacement){
        return new BodyFrame(origin.add(displacement),right,up,forward);
    }

    Quaternionf rotation(){
        return new Quaternionf().setFromNormalized(new Matrix3f(
            (float)right.x,(float)right.y,(float)right.z,
            (float)up.x,(float)up.y,(float)up.z,
            (float)forward.x,(float)forward.y,(float)forward.z));
    }
}
