package io.github.lexlavelock.vorax;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Persists and synchronizes vanilla arrows in the local frame of the hit anatomy region. */
final class AnatomicalArrowAttachments {
    private static final String SAVE_KEY="AnatomicalArrows";
    private static final String SYNC_KEY="arrows";
    private static final int MAX_ATTACHMENTS=24;
    private static final int MAX_MISSING_TICKS=200;

    private static final class Attachment {
        final UUID arrowId;
        final String partId;
        final Vec3 localOffset;
        final Vec3 localDirection;
        int missingTicks;

        Attachment(UUID arrowId,String partId,Vec3 localOffset,Vec3 localDirection){
            this.arrowId=arrowId;
            this.partId=partId;
            this.localOffset=localOffset;
            this.localDirection=localDirection;
        }
    }

    private final LinkedHashMap<UUID,Attachment> attachments=new LinkedHashMap<>();
    private final Set<Integer> clientArrowIds=new HashSet<>();

    boolean attach(Arrow arrow,AnatomyPose.RayHit hit,AnatomyPose pose){
        if(arrow==null||hit==null||pose==null||arrow.isRemoved())return false;
        AnatomyPose.PartTransform part=pose.part(hit.partId()).orElse(null);
        if(part==null)return false;

        Vec3 direction=arrow.getDeltaMovement();
        if(direction.lengthSqr()<1.0e-8)
            direction=arrow.position().subtract(arrow.getPosition(0.0F));
        if(direction.lengthSqr()<1.0e-8)direction=arrow.getViewVector(1.0F);
        if(direction.lengthSqr()<1.0e-8)return false;
        direction=direction.normalize();

        Vec3 arrowCenter=hit.point().subtract(direction.scale(.34));
        Quaternionf inverse=new Quaternionf(part.worldOrientation()).conjugate().normalize();
        Vec3 localOffset=rotate(inverse,arrowCenter.subtract(part.worldCenter()));
        Vec3 localDirection=rotate(inverse,direction).normalize();
        Attachment attachment=new Attachment(arrow.getUUID(),hit.partId(),localOffset,localDirection);
        attachments.put(attachment.arrowId,attachment);

        while(attachments.size()>MAX_ATTACHMENTS){
            UUID oldest=attachments.keySet().iterator().next();
            attachments.remove(oldest);
            release(arrow.level(),oldest);
        }
        apply(arrow,part,attachment);
        return true;
    }

    void tickServer(Hunter owner,ServerLevel level){
        AnatomyPose pose=owner.anatomyPose();
        Iterator<Map.Entry<UUID,Attachment>> iterator=attachments.entrySet().iterator();
        while(iterator.hasNext()){
            Attachment attachment=iterator.next().getValue();
            Entity entity=level.getEntity(attachment.arrowId);
            if(!(entity instanceof Arrow arrow)||arrow.isRemoved()){
                if(++attachment.missingTicks>MAX_MISSING_TICKS)iterator.remove();
                continue;
            }
            attachment.missingTicks=0;
            AnatomyPose.PartTransform part=pose.part(attachment.partId).orElse(null);
            if(part==null){
                release(arrow);
                iterator.remove();
                continue;
            }
            apply(arrow,part,attachment);
        }
    }

    CompoundTag snapshot(ServerLevel level){
        CompoundTag snapshot=new CompoundTag();
        ListTag list=new ListTag();
        for(Attachment attachment:attachments.values()){
            Entity entity=level.getEntity(attachment.arrowId);
            if(!(entity instanceof Arrow arrow)||arrow.isRemoved())continue;
            CompoundTag item=new CompoundTag();
            item.putInt("id",arrow.getId());
            item.putString("part",attachment.partId);
            writeVec(item,"offset",attachment.localOffset);
            writeVec(item,"direction",attachment.localDirection);
            list.add(item);
        }
        snapshot.put(SYNC_KEY,list);
        return snapshot;
    }

    void tickClient(Hunter owner,CompoundTag snapshot){
        Level level=owner.level();
        AnatomyPose pose=owner.anatomyPose();
        Set<Integer> currentIds=new HashSet<>();
        ListTag list=snapshot.getList(SYNC_KEY,Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++){
            CompoundTag item=list.getCompound(i);
            int id=item.getInt("id");
            currentIds.add(id);
            if(!(level.getEntity(id) instanceof Arrow arrow)||arrow.isRemoved())continue;

            String partId=item.contains("part",Tag.TAG_STRING)?item.getString("part"):
                AnatomyRegion.fromKey(item.getString("region"))==null?"":
                    AnatomyRegion.fromKey(item.getString("region")).key();
            if(partId.isEmpty())continue;
            AnatomyPose.PartTransform part=pose.part(partId).orElse(null);
            if(part==null)continue;
            Attachment attachment=new Attachment(arrow.getUUID(),partId,
                readVec(item,"offset"),readVec(item,"direction"));
            apply(arrow,part,attachment);
        }

        for(int previousId:clientArrowIds){
            if(!currentIds.contains(previousId)&&level.getEntity(previousId) instanceof Arrow arrow)
                release(arrow);
        }
        clientArrowIds.clear();
        clientArrowIds.addAll(currentIds);
    }

    void save(CompoundTag parent){
        ListTag list=new ListTag();
        for(Attachment attachment:attachments.values()){
            CompoundTag item=new CompoundTag();
            item.putUUID("arrow",attachment.arrowId);
            item.putString("part",attachment.partId);
            writeVec(item,"offset",attachment.localOffset);
            writeVec(item,"direction",attachment.localDirection);
            list.add(item);
        }
        parent.put(SAVE_KEY,list);
    }

    void load(CompoundTag parent){
        attachments.clear();
        if(!parent.contains(SAVE_KEY,Tag.TAG_LIST))return;
        ListTag list=parent.getList(SAVE_KEY,Tag.TAG_COMPOUND);
        for(int i=0;i<list.size()&&attachments.size()<MAX_ATTACHMENTS;i++){
            CompoundTag item=list.getCompound(i);
            if(!item.hasUUID("arrow"))continue;
            String partId=item.contains("part",Tag.TAG_STRING)?item.getString("part"):
                AnatomyRegion.fromKey(item.getString("region"))==null?"":
                    AnatomyRegion.fromKey(item.getString("region")).key();
            if(partId.isEmpty())continue;
            Vec3 offset=readVec(item,"offset");
            Vec3 direction=readVec(item,"direction");
            if(!finite(offset)||!finite(direction)||direction.lengthSqr()<1.0e-8)continue;
            Attachment attachment=new Attachment(item.getUUID("arrow"),partId,offset,direction.normalize());
            attachments.put(attachment.arrowId,attachment);
        }
    }

    void release(ServerLevel level){
        for(UUID arrowId:attachments.keySet())release(level,arrowId);
        attachments.clear();
    }

    void releaseClient(Level level){
        for(int arrowId:clientArrowIds){
            if(level.getEntity(arrowId) instanceof Arrow arrow)release(arrow);
        }
        clientArrowIds.clear();
    }

    int size(){return attachments.size();}

    private static void apply(Arrow arrow,AnatomyPose.PartTransform part,Attachment attachment){
        Vec3 worldPosition=part.worldCenter().add(
            rotate(part.worldOrientation(),attachment.localOffset));
        Vec3 direction=rotate(part.worldOrientation(),attachment.localDirection).normalize();
        if(direction.lengthSqr()<1.0e-8)return;
        float yaw=(float)(Math.atan2(direction.z,direction.x)*180.0/Math.PI)-90.0F;
        float pitch=(float)(-Math.atan2(direction.y,direction.horizontalDistance())*180.0/Math.PI);
        arrow.setNoPhysics(true);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(Vec3.ZERO);
        arrow.setPos(worldPosition.x,worldPosition.y,worldPosition.z);
        arrow.setYRot(yaw);
        arrow.setXRot(pitch);
    }

    private static void release(Level level,UUID arrowId){
        if(level instanceof ServerLevel serverLevel&&serverLevel.getEntity(arrowId) instanceof Arrow arrow)
            release(arrow);
    }

    private static void release(Arrow arrow){
        arrow.setNoPhysics(false);
        arrow.setNoGravity(false);
        arrow.setDeltaMovement(Vec3.ZERO);
    }

    private static void writeVec(CompoundTag tag,String key,Vec3 value){
        tag.putDouble(key+"X",value.x);
        tag.putDouble(key+"Y",value.y);
        tag.putDouble(key+"Z",value.z);
    }

    private static Vec3 readVec(CompoundTag tag,String key){
        return new Vec3(tag.getDouble(key+"X"),tag.getDouble(key+"Y"),tag.getDouble(key+"Z"));
    }

    private static boolean finite(Vec3 value){
        return Double.isFinite(value.x)&&Double.isFinite(value.y)&&Double.isFinite(value.z);
    }

    private static Vec3 rotate(Quaternionf rotation,Vec3 value){
        Vector3f result=rotation.transform(new Vector3f((float)value.x,(float)value.y,(float)value.z));
        return new Vec3(result.x,result.y,result.z);
    }
}
