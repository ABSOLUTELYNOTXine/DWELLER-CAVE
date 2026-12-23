package io.github.lexlavelock.vorax;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/**
 * Isolated Forge multipart test entity.
 * This probe is deliberately separate from Hunter until part ID routing and damage
 * delegation have been exercised in a real server/client world.
 */
public final class MultipartProbe extends Pig {
    enum Region {
        HEAD,
        NECK,
        TORSO
    }

    static final String DATA_LAST_HIT="LastPartHit";
    static final String DATA_HIT_COUNT="PartHitCount";

    private final ProbePart head;
    private final ProbePart neck;
    private final ProbePart torso;
    private final PartEntity<?>[] parts;

    public MultipartProbe(net.minecraft.world.entity.EntityType<? extends Pig> type,Level level){
        super(type,level);
        head=new ProbePart(this,Region.HEAD,.72f,.68f);
        neck=new ProbePart(this,Region.NECK,.48f,.54f);
        torso=new ProbePart(this,Region.TORSO,.92f,.62f);
        parts=new PartEntity<?>[]{head,neck,torso};
        updateParts();
    }

    @Override
    public boolean isMultipartEntity(){
        return true;
    }

    @Override
    public PartEntity<?>[] getParts(){
        return parts;
    }

    @Override
    public void tick(){
        super.tick();
        updateParts();
    }

    private void updateParts(){
        float yaw=getYRot();
        double radians=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(radians),0,Math.cos(radians));
        Vec3 root=position();

        // The three volumes are deliberately separated and easy to inspect with F3+B.
        torso.placeAtCenter(root.add(forward.scale(-.04)).add(0,.45,0));
        neck.placeAtCenter(root.add(forward.scale(.34)).add(0,.91,0));
        head.placeAtCenter(root.add(forward.scale(.70)).add(0,1.43,0));
        if(!level().isClientSide){
            CompoundTag data=getPersistentData();
            data.putInt("MultipartParentId",getId());
            data.putInt("MultipartHeadId",head.getId());
            data.putInt("MultipartNeckId",neck.getId());
            data.putInt("MultipartTorsoId",torso.getId());
        }
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet){
        super.recreateFromPacket(packet);
        // Match the standard Forge PartEntityTest child-ID assignment order.
        for(int i=0;i<parts.length;i++){
            parts[i].setId(i+packet.getId());
        }
        updateParts();
    }

    private boolean hurtFromPart(Region region,DamageSource source,float amount){
        boolean accepted=super.hurt(source,amount);
        if(accepted&&!level().isClientSide){
            CompoundTag data=getPersistentData();
            data.putString(DATA_LAST_HIT,region.name());
            data.putInt(DATA_HIT_COUNT,data.getInt(DATA_HIT_COUNT)+1);
        }
        return accepted;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        CompoundTag debug=getPersistentData();
        tag.putString(DATA_LAST_HIT,debug.getString(DATA_LAST_HIT));
        tag.putInt(DATA_HIT_COUNT,debug.getInt(DATA_HIT_COUNT));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        CompoundTag debug=getPersistentData();
        if(tag.contains(DATA_LAST_HIT))debug.putString(DATA_LAST_HIT,tag.getString(DATA_LAST_HIT));
        if(tag.contains(DATA_HIT_COUNT))debug.putInt(DATA_HIT_COUNT,tag.getInt(DATA_HIT_COUNT));
    }

    private static final class ProbePart extends PartEntity<MultipartProbe> {
        private final Region region;
        private final EntityDimensions size;

        ProbePart(MultipartProbe parent,Region region,float width,float height){
            super(parent);
            this.region=region;
            size=EntityDimensions.scalable(width,height);
            refreshDimensions();
        }

        void placeAtCenter(Vec3 center){
            xo=getX();yo=getY();zo=getZ();
            xOld=xo;yOld=yo;zOld=zo;
            setPos(center.x,center.y-size.height*.5,center.z);
        }

        @Override
        protected void defineSynchedData(){}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag){}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag){}

        @Override
        public boolean isPickable(){
            return true;
        }

        @Override
        public boolean hurt(DamageSource source,float amount){
            return !isInvulnerableTo(source)&&getParent().hurtFromPart(region,source,amount);
        }

        @Override
        public boolean is(Entity entity){
            return this==entity||getParent()==entity;
        }

        @Override
        public Packet<ClientGamePacketListener> getAddEntityPacket(){
            throw new UnsupportedOperationException("Multipart probe parts are tracked by their parent.");
        }

        @Override
        public EntityDimensions getDimensions(Pose pose){
            return size;
        }

        @Override
        public boolean shouldBeSaved(){
            return false;
        }
    }
}
