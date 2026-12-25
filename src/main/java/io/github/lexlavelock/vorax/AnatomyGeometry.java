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
 * Rendering UVs stay in SkinMeshes.Part; collision and server anatomy share these
 * dimensions without loading any client renderer classes.
 */
final class AnatomyGeometry {
    static final float TEXEL=1.0f/12.0f;

    record Shape(double widthTexels,double heightTexels,double depthTexels) {
        Shape {
            if(!Double.isFinite(widthTexels)||!Double.isFinite(heightTexels)||
                !Double.isFinite(depthTexels)||widthTexels<=0||heightTexels<=0||depthTexels<0)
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
    static final Shape EYE=new Shape(.5,.5,0);
    static final Shape UPPER_FRONT=new Shape(5,1,0);
    static final Shape UPPER_SIDE=new Shape(6,1,0);
    static final Shape LOWER_FRONT=new Shape(5,1,0);
    static final Shape LOWER_SIDE=new Shape(11,2,0);

    private static final List<Shape> ALL=List.of(
        HEAD,MUZZLE,BRIDGE,JAW,MOUTH,FRINGE,TUFT,WAIST,BODY,NECK,
        THIGH,SHIN,ARM,FOREARM,PALM,FOOT,CLAW,SHORT_CLAW,INNER_TOOTH,
        UPPER_FRONT,UPPER_SIDE,LOWER_FRONT,LOWER_SIDE,EYE);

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

    private static final double SAT_EPSILON=1.0e-8;

    /**
     * Exact oriented-box versus world AABB overlap. The world-axis bounds are
     * only a broad-phase rejection; all fifteen separating axes determine the
     * final result so rotated body parts do not collide with empty AABB corners.
     */
    static boolean intersectsAabb(Shape shape,Vec3 center,Quaternionf orientation,AABB other){
        if(other==null||shape.depth()<=0)return false;
        if(!finite(center))throw new IllegalArgumentException("Non-finite anatomy center");
        Quaternionf rotation=normalized(orientation);
        if(!worldBounds(shape,center,rotation).intersects(other))return false;

        Vector3f x=rotation.transform(new Vector3f(1,0,0));
        Vector3f y=rotation.transform(new Vector3f(0,1,0));
        Vector3f z=rotation.transform(new Vector3f(0,0,1));
        double[][] r={
            {x.x,x.y,x.z},
            {y.x,y.y,y.z},
            {z.x,z.y,z.z}
        };
        double[][] absR=new double[3][3];
        for(int i=0;i<3;i++)
            for(int j=0;j<3;j++)absR[i][j]=Math.abs(r[i][j])+SAT_EPSILON;

        double[] a={shape.width()*.5,shape.height()*.5,shape.depth()*.5};
        double[] b={other.getXsize()*.5,other.getYsize()*.5,other.getZsize()*.5};
        Vec3 boxCenter=other.getCenter();
        double dx=boxCenter.x-center.x,dy=boxCenter.y-center.y,dz=boxCenter.z-center.z;
        double[] t={
            dx*r[0][0]+dy*r[0][1]+dz*r[0][2],
            dx*r[1][0]+dy*r[1][1]+dz*r[1][2],
            dx*r[2][0]+dy*r[2][1]+dz*r[2][2]
        };

        for(int i=0;i<3;i++){
            double radiusB=b[0]*absR[i][0]+b[1]*absR[i][1]+b[2]*absR[i][2];
            if(Math.abs(t[i])>a[i]+radiusB+SAT_EPSILON)return false;
        }

        for(int j=0;j<3;j++){
            double projection=Math.abs(t[0]*r[0][j]+t[1]*r[1][j]+t[2]*r[2][j]);
            double radiusA=a[0]*absR[0][j]+a[1]*absR[1][j]+a[2]*absR[2][j];
            if(projection>radiusA+b[j]+SAT_EPSILON)return false;
        }

        for(int i=0;i<3;i++){
            int i1=(i+1)%3,i2=(i+2)%3;
            for(int j=0;j<3;j++){
                int j1=(j+1)%3,j2=(j+2)%3;
                double radiusA=a[i1]*absR[i2][j]+a[i2]*absR[i1][j];
                double radiusB=b[j1]*absR[i][j2]+b[j2]*absR[i][j1];
                double projection=Math.abs(t[i2]*r[i1][j]-t[i1]*r[i2][j]);
                if(projection>radiusA+radiusB+SAT_EPSILON)return false;
            }
        }
        return true;
    }

    /**
     * Continuous translational sweep of a fixed-orientation OBB against a
     * world AABB. The fifteen SAT axes are projected through the entire
     * translation interval, so a thin obstacle cannot be skipped between
     * the start and end poses. Rotation is intentionally fixed for this
     * primitive; callers with changing orientation must subdivide/rebase it.
     */
    static boolean sweptIntersectsAabb(Shape shape,Vec3 start,Vec3 end,
                                       Quaternionf orientation,AABB other){
        return sweepFixedOrientation(shape,start,end,orientation,other,0);
    }

    /**
     * Continuous sweep while both the center and orientation move. Quaternion
     * interpolation follows the shortest arc. Each sub-interval is expanded
     * by the maximum vertex displacement from its midpoint orientation, making
     * the piece conservative rather than sampling a potentially missed hit.
     */
    static boolean sweptIntersectsAabb(Shape shape,Vec3 start,Vec3 end,
                                       Quaternionf startOrientation,Quaternionf endOrientation,
                                       AABB other){
        if(other==null||shape.depth()<=0)return false;
        if(!finite(start)||!finite(end))
            throw new IllegalArgumentException("Non-finite swept anatomy center");
        Quaternionf from=normalized(startOrientation),to=normalized(endOrientation);
        double cosine=Math.min(1.0,Math.abs(from.dot(to)));
        double totalAngle=2*Math.acos(cosine);
        int segments=Math.max(1,(int)Math.ceil(totalAngle/.08));
        double boundingRadius=Math.sqrt(
            square(shape.width()*.5)+square(shape.height()*.5)+square(shape.depth()*.5));
        double segmentAngle=totalAngle/segments;
        double rotationalAllowance=2*boundingRadius*Math.sin(segmentAngle*.25);
        for(int i=0;i<segments;i++){
            double first=(double)i/segments,second=(double)(i+1)/segments;
            double middle=(first+second)*.5;
            Quaternionf rotation=new Quaternionf(from).slerp(to,(float)middle).normalize();
            if(sweepFixedOrientation(shape,start.lerp(end,first),start.lerp(end,second),
                    rotation,other,rotationalAllowance))return true;
        }
        return false;
    }

    private static boolean sweepFixedOrientation(Shape shape,Vec3 start,Vec3 end,
                                                  Quaternionf orientation,AABB other,
                                                  double extraRadius){
        if(other==null||shape.depth()<=0)return false;
        if(!finite(start)||!finite(end)||!Double.isFinite(extraRadius)||extraRadius<0)
            throw new IllegalArgumentException("Invalid swept anatomy query");
        Quaternionf rotation=normalized(orientation);
        AABB broad=worldBounds(shape,start,rotation).minmax(worldBounds(shape,end,rotation));
        if(!broad.inflate(extraRadius).intersects(other))return false;

        Vector3f localX=rotation.transform(new Vector3f(1,0,0));
        Vector3f localY=rotation.transform(new Vector3f(0,1,0));
        Vector3f localZ=rotation.transform(new Vector3f(0,0,1));
        Vec3[] boxAxes={
            new Vec3(localX.x,localX.y,localX.z),
            new Vec3(localY.x,localY.y,localY.z),
            new Vec3(localZ.x,localZ.y,localZ.z)
        };
        Vec3[] worldAxes={new Vec3(1,0,0),new Vec3(0,1,0),new Vec3(0,0,1)};
        Vec3[] axes=new Vec3[15];
        int count=0;
        for(Vec3 axis:boxAxes)axes[count++]=axis;
        for(Vec3 axis:worldAxes)axes[count++]=axis;
        for(Vec3 boxAxis:boxAxes){
            for(Vec3 worldAxis:worldAxes){
                Vec3 cross=boxAxis.cross(worldAxis);
                double lengthSquared=cross.lengthSqr();
                if(lengthSquared>1.0e-12)axes[count++]=cross.scale(1.0/Math.sqrt(lengthSquared));
            }
        }

        double[] halfBox={
            shape.width()*.5,shape.height()*.5,shape.depth()*.5
        };
        double[] halfWorld={
            other.getXsize()*.5,other.getYsize()*.5,other.getZsize()*.5
        };
        Vec3 otherCenter=other.getCenter();
        Vec3 displacement=end.subtract(start);
        Vec3 offset=otherCenter.subtract(start);
        double enter=0,exit=1;

        for(int i=0;i<count;i++){
            Vec3 axis=axes[i];
            double radius=halfBox[0]*Math.abs(axis.dot(boxAxes[0]))+
                halfBox[1]*Math.abs(axis.dot(boxAxes[1]))+
                halfBox[2]*Math.abs(axis.dot(boxAxes[2]))+
                halfWorld[0]*Math.abs(axis.x)+
                halfWorld[1]*Math.abs(axis.y)+
                halfWorld[2]*Math.abs(axis.z)+extraRadius;
            double separation=offset.dot(axis);
            double velocity=displacement.dot(axis);
            if(Math.abs(velocity)<1.0e-10){
                if(Math.abs(separation)>radius+SAT_EPSILON)return false;
                continue;
            }
            double first=(separation-radius)/velocity;
            double second=(separation+radius)/velocity;
            if(first>second){double swap=first;first=second;second=swap;}
            enter=Math.max(enter,first);
            exit=Math.min(exit,second);
            if(enter>exit+SAT_EPSILON)return false;
            if(exit<0||enter>1)return false;
        }
        return enter<=1+SAT_EPSILON&&exit>=-SAT_EPSILON;
    }

    private static double square(double value){return value*value;}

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
