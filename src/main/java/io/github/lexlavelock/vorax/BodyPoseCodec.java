package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Bounded network codec for the server-authored articulated appendage pose.
 *
 * The packed layout intentionally remains compatible with the previous
 * Hunter entity-data representation: two bitmasks followed by seven integers
 * per AnatomyRegion. Invalid individual parts are dropped instead of allowing
 * malformed coordinates or rotations to contaminate the client render pose.
 */
final class BodyPoseCodec {
    private static final String KEY="parts";
    private static final int STRIDE=7;
    private static final double POSITION_SCALE=4096.0;
    private static final double ROTATION_SCALE=16384.0;
    private static final double MAX_LOCAL_COORDINATE=16.0;
    private static final double MIN_QUATERNION_LENGTH_SQUARED=.5;
    private static final double MAX_QUATERNION_LENGTH_SQUARED=1.5;

    private BodyPoseCodec(){}

    /**
     * Reuse decoded immutable mesh poses between render frames. Keep an owned
     * NBT copy so equality checks also detect changes to a caller's mutable tag.
     */
    static final class Cache {
        private CompoundTag previous;
        private Map<AnatomyRegion,BodyPose.MeshPose> decoded=Map.of();

        Map<AnatomyRegion,BodyPose.MeshPose> get(CompoundTag packed){
            if(previous==null||!previous.equals(packed)){
                previous=packed==null?new CompoundTag():packed.copy();
                decoded=decode(previous);
            }
            return decoded;
        }
    }

    static CompoundTag encode(Map<AnatomyRegion,BodyPose.MeshPose> poses){
        if(poses==null)throw new IllegalArgumentException("Missing appendage pose map");
        int regionCount=AnatomyRegion.all().size();
        int[] data=new int[2+regionCount*STRIDE];
        int present=0,points=0;
        for(int i=0;i<regionCount;i++){
            AnatomyRegion region=AnatomyRegion.all().get(i);
            BodyPose.MeshPose mesh=poses.get(region);
            if(mesh==null)continue;
            int bit=1<<i,offset=2+i*STRIDE;
            present|=bit;
            boolean point=mesh.proximalLocal().distanceToSqr(mesh.distalLocal())<1.0e-12;
            if(point){
                points|=bit;
                Vec3 center=checkedPosition(mesh.resolvedLocalCenter());
                Quaternionf orientation=checkedOrientation(mesh.localOrientation());
                data[offset]=quantize(center.x,POSITION_SCALE);
                data[offset+1]=quantize(center.y,POSITION_SCALE);
                data[offset+2]=quantize(center.z,POSITION_SCALE);
                data[offset+3]=quantize(orientation.x,ROTATION_SCALE);
                data[offset+4]=quantize(orientation.y,ROTATION_SCALE);
                data[offset+5]=quantize(orientation.z,ROTATION_SCALE);
                data[offset+6]=quantize(orientation.w,ROTATION_SCALE);
            }else{
                Vec3 start=checkedPosition(mesh.proximalLocal());
                Vec3 end=checkedPosition(mesh.distalLocal());
                if(start.distanceToSqr(end)<1.0e-12)
                    throw new IllegalArgumentException("Degenerate appendage link: "+region.key());
                data[offset]=quantize(start.x,POSITION_SCALE);
                data[offset+1]=quantize(start.y,POSITION_SCALE);
                data[offset+2]=quantize(start.z,POSITION_SCALE);
                data[offset+3]=quantize(end.x,POSITION_SCALE);
                data[offset+4]=quantize(end.y,POSITION_SCALE);
                data[offset+5]=quantize(end.z,POSITION_SCALE);
            }
        }
        data[0]=present;
        data[1]=points;
        CompoundTag packed=new CompoundTag();
        packed.putIntArray(KEY,data);
        return packed;
    }

    static Map<AnatomyRegion,BodyPose.MeshPose> decode(CompoundTag packed){
        if(packed==null||!packed.contains(KEY,Tag.TAG_INT_ARRAY))return Map.of();
        int[] data=packed.getIntArray(KEY);
        int regionCount=AnatomyRegion.all().size();
        int required=2+regionCount*STRIDE;
        if(data.length<required)return Map.of();

        int validMask=(1<<regionCount)-1;
        int present=data[0],points=data[1];
        if((present&~validMask)!=0||(points&~present)!=0)return Map.of();

        EnumMap<AnatomyRegion,BodyPose.MeshPose> result=new EnumMap<>(AnatomyRegion.class);
        for(int i=0;i<regionCount;i++){
            int bit=1<<i;
            if((present&bit)==0)continue;
            AnatomyRegion region=AnatomyRegion.all().get(i);
            int offset=2+i*STRIDE;
            if((points&bit)!=0){
                Vec3 center=position(data[offset],data[offset+1],data[offset+2]);
                if(!withinBounds(center))continue;
                Quaternionf orientation=new Quaternionf(
                    data[offset+3]/(float)ROTATION_SCALE,
                    data[offset+4]/(float)ROTATION_SCALE,
                    data[offset+5]/(float)ROTATION_SCALE,
                    data[offset+6]/(float)ROTATION_SCALE);
                if(!validOrientation(orientation))continue;
                result.put(region,BodyPose.MeshPose.point(center,orientation.normalize()));
            }else{
                Vec3 start=position(data[offset],data[offset+1],data[offset+2]);
                Vec3 end=position(data[offset+3],data[offset+4],data[offset+5]);
                if(!withinBounds(start)||!withinBounds(end)||
                    start.distanceToSqr(end)<1.0e-12)continue;
                result.put(region,BodyPose.MeshPose.link(start,end));
            }
        }
        return Map.copyOf(result);
    }

    private static Vec3 checkedPosition(Vec3 value){
        if(!withinBounds(value))
            throw new IllegalArgumentException("Appendage position is non-finite or outside the local pose bounds");
        return value;
    }

    private static boolean withinBounds(Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&Double.isFinite(value.y)&&
            Double.isFinite(value.z)&&Math.abs(value.x)<=MAX_LOCAL_COORDINATE&&
            Math.abs(value.y)<=MAX_LOCAL_COORDINATE&&Math.abs(value.z)<=MAX_LOCAL_COORDINATE;
    }

    private static Quaternionf checkedOrientation(Quaternionf value){
        if(!validOrientation(value))
            throw new IllegalArgumentException("Appendage orientation is not a finite unit quaternion");
        return new Quaternionf(value).normalize();
    }

    private static boolean validOrientation(Quaternionf value){
        if(value==null||!Float.isFinite(value.x)||!Float.isFinite(value.y)||
            !Float.isFinite(value.z)||!Float.isFinite(value.w))return false;
        float lengthSquared=value.lengthSquared();
        return Float.isFinite(lengthSquared)&&
            lengthSquared>=MIN_QUATERNION_LENGTH_SQUARED&&
            lengthSquared<=MAX_QUATERNION_LENGTH_SQUARED;
    }

    private static int quantize(double value,double scale){
        if(!Double.isFinite(value))
            throw new IllegalArgumentException("Non-finite appendage pose component");
        double scaled=Math.rint(value*scale);
        if(scaled<Integer.MIN_VALUE||scaled>Integer.MAX_VALUE)
            throw new IllegalArgumentException("Appendage pose component exceeds packed integer range");
        return (int)scaled;
    }

    private static Vec3 position(int x,int y,int z){
        return new Vec3(x/POSITION_SCALE,y/POSITION_SCALE,z/POSITION_SCALE);
    }
}
