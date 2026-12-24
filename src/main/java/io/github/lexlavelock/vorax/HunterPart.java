package io.github.lexlavelock.vorax;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Non-physical Forge broad-phase child that delegates region damage to its Hunter. */
final class HunterPart extends PartEntity<Hunter> {
    private final Hunter.HitRegion region;
    private EntityDimensions size=EntityDimensions.scalable(.002f,.002f);
    private boolean pickable=true;

    HunterPart(Hunter parent,Hunter.HitRegion region){
        super(parent);
        this.region=region;
        setNoGravity(true);
        refreshDimensions();
    }

    void moveToBounds(AABB exact){
        Vec3 center=exact.getCenter();
        float width=(float)Math.max(exact.maxX-exact.minX,exact.maxZ-exact.minZ);
        float height=(float)(exact.maxY-exact.minY);
        size=EntityDimensions.scalable(Math.max(.002f,width),Math.max(.002f,height));
        xo=getX();yo=getY();zo=getZ();
        xOld=xo;yOld=yo;zOld=zo;
        refreshDimensions();
        setPos(center.x,center.y-size.height*.5,center.z);
    }

    void setPickable(boolean value){pickable=value;}

    @Override protected void defineSynchedData(){}
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public boolean isPickable(){return pickable;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}

    @Override
    public boolean hurt(DamageSource source,float amount){
        return !isInvulnerableTo(source)&&getParent().hurtFromPart(region,source,amount);
    }

    @Override public boolean is(Entity entity){return this==entity||getParent()==entity;}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(){
        throw new UnsupportedOperationException("Hunter parts are tracked through their parent.");
    }

    @Override public EntityDimensions getDimensions(Pose pose){return size;}
    @Override public boolean shouldBeSaved(){return false;}
}
