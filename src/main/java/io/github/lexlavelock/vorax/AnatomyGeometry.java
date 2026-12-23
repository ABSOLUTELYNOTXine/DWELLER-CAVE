package io.github.lexlavelock.vorax;

import java.util.List;
import java.util.OptionalDouble;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Client-independent dimensions for every authored anatomical mesh.
 * Sizes are stored on the same 12-pixel-per-block grid used by the skin atlas.
 * Rendering UVs stay in Skin.Part; collision and server anatomy share these
 * dimensions without loading any client renderer classes.
 */
final class AnatomyGeometry {
    static final float TEXEL=1.0f/12.0f;

    record Shape(int widthTexels,int heightTexels,int depthTexels) {
        Shape {
            if(widthTexels<=0||heightTexels<=0||depthTexels<0)
                throw new IllegalArgumentException("Invalid anatomical mesh dimensions");
        }
        double width(){return widthTexels/12.0;}
        double height(){return heightTexels/12.0;}
        double depth(){return depthTexels/12.0;}
    }

    static final Shape HEAD=new Shape(8,6,8);
    static final Shape MUZZLE=new Shape(5,2,6);
    static final Shape BRIDGE=new Shape(3,2,7);
    static final Shape JAW=new Shape(5,2,11);
    static final Shape MOUTH=new Shape(4,4,2);
    static final Shape FRINGE=new Shape(5,4,0);
    static final Shape TUFT=new Shape(3,4,0);
    static final Shape WAIST=new Shape(6,6,4);
    static final Shape BODY=new Shape(10,9,5);
    static final Shape NECK=new Shape(4,5,4);
    static final Shape THIGH=new Shape(4,13,4);
    static final Shape SHIN=new Shape(3,14,3);
    static final Shape ARM=new Shape(4,14,4);
    static final Shape FOREARM=new Shape(3,16,3);
    static final Shape PALM=new Shape(4,4,3);
    static final Shape FOOT=new Shape(3,3,5);
    static final Shape CLAW=new Shape(1,3,0);
    static final Shape SHORT_CLAW=new Shape(1,2,0);
    static final Shape INNER_TOOTH=new Shape(1,1,0);
    static final Shape UPPER_FRONT=new Shape(5,1,0);
    static final Shape UPPER_SIDE=new Shape(6,1,0);
    static final Shape LOWER_FRONT=new Shape(5,1,0);
    static final Shape LOWER_SIDE=new Shape(11,2,0);

    private static final List<Shape> ALL=List.of(
        HEAD,MUZZLE,BRIDGE,JAW,MOUTH,FRINGE,TUFT,WAIST,BODY,NECK,
        THIGH,SHIN,ARM,FOREARM,PALM,FOOT,CLAW,SHORT_CLAW,INNER_TOOTH,
        UPPER_FRONT,UPPER_SIDE,LOWER_FRONT,LOWER_SIDE);

    private AnatomyGeometry(){}


    private static final double QUERY_EPSILON=1.0e-7;

    /** Conservative world-axis bounds of an oriented mesh box. */
    static AABB worldBounds(Shape shape,Vec3 center,Quaternionf orientation){
        if(!finite(center))throw new IllegalArgumentException("Non-finite anatomy center");
        Quaternionf rotation=normalized(orientation);
        Vector3f x=rotation.transform(new Vector3f(1,0,0));
        Vector3f y=rotation.transform(new Vector3f(0,1,0));
        Vector3f z=rotation.transform(new Vector3f(0,0,1));
        double hx=shape.width()*.5,hy=shape.height()*.5,hz=shape.depth()*.5;
        double ex=Math.abs(x.x)*hx+Math.abs(y.x)*hy+Math.abs(z.x)*hz+QUERY_EPSILON;
        double ey=Math.abs(x.y)*hx+Math.abs(y.y)*hy+Math.abs(z.y)*hz+QUERY_EPSILON;
        double ez=Math.abs(x.z)*hx+Math.abs(y.z)*hy+Math.abs(z.z)*hz+QUERY_EPSILON;
        return new AABB(center.x-ex,center.y-ey,center.z-ez,
            center.x+ex,center.y+ey,center.z+ez);
    }

    /** Exact point containment in the oriented local box, not its broad AABB. */
    static boolean contains(Shape shape,Vec3 center,Quaternionf orientation,Vec3 worldPoint){
        if(!finite(center)||!finite(worldPoint))return false;
        Vector3f local=toLocal(center,normalized(orientation).conjugate(),worldPoint);
        return Math.abs(local.x)<=shape.width()*.5+QUERY_EPSILON&&
            Math.abs(local.y)<=shape.height()*.5+QUERY_EPSILON&&
            Math.abs(local.z)<=shape.depth()*.5+QUERY_EPSILON;
    }

    /** Exact segment-vs-oriented-box slab test in the mesh's local frame. */
    static boolean intersectsSegment(Shape shape,Vec3 center,Quaternionf orientation,
                                     Vec3 worldStart,Vec3 worldEnd){
        return intersectionFraction(shape,center,orientation,worldStart,worldEnd).isPresent();
    }

    /** Earliest normalized segment parameter in [0,1], including a start-inside hit. */
    static OptionalDouble intersectionFraction(Shape shape,Vec3 center,Quaternionf orientation,
                                               Vec3 worldStart,Vec3 worldEnd){
        if(!finite(center)||!finite(worldStart)||!finite(worldEnd))return OptionalDouble.empty();
        Quaternionf inverse=normalized(orientation).conjugate();
        Vector3f start=toLocal(center,inverse,worldStart);
        Vector3f end=toLocal(center,inverse,worldEnd);
        double dx=end.x-start.x,dy=end.y-start.y,dz=end.z-start.z;
        double[] interval={0,1};
        if(!clipAxis(start.x,dx,shape.width()*.5,interval)||
            !clipAxis(start.y,dy,shape.height()*.5,interval)||
            !clipAxis(start.z,dz,shape.depth()*.5,interval))
            return OptionalDouble.empty();
        return OptionalDouble.of(Math.max(0,Math.min(1,interval[0])));
    }

    private static Vector3f toLocal(Vec3 center,Quaternionf inverse,Vec3 world){
        Vector3f offset=new Vector3f(
            (float)(world.x-center.x),(float)(world.y-center.y),(float)(world.z-center.z));
        return inverse.transform(offset);
    }

    private static boolean clipAxis(double start,double delta,double half,double[] interval){
        if(Math.abs(delta)<1.0e-10)
            return start>=-half-QUERY_EPSILON&&start<=half+QUERY_EPSILON;
        double first=(-half-start)/delta,second=(half-start)/delta;
        if(first>second){double swap=first;first=second;second=swap;}
        interval[0]=Math.max(interval[0],first);
        interval[1]=Math.min(interval[1],second);
        return interval[0]<=interval[1]+QUERY_EPSILON;
    }

    private static Quaternionf normalized(Quaternionf value){
        if(value==null||!Float.isFinite(value.x)||!Float.isFinite(value.y)||
            !Float.isFinite(value.z)||!Float.isFinite(value.w))
            throw new IllegalArgumentException("Non-finite anatomy orientation");
        float length=value.lengthSquared();
        if(!Float.isFinite(length)||length<1.0e-12f)
            throw new IllegalArgumentException("Degenerate anatomy orientation");
        return new Quaternionf(value).normalize();
    }

    private static boolean finite(Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&Double.isFinite(value.y)&&Double.isFinite(value.z);
    }

    static List<Shape> all(){return ALL;}
}
