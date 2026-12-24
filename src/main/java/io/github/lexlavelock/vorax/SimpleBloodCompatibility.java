package io.github.lexlavelock.vorax;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/**
 * Optional client-only bridge to Simple Blood's registered drip particle.
 * The mod is queried at runtime, so no Simple Blood classes or assets are loaded
 * when that mod is absent.
 */
final class SimpleBloodCompatibility {
    private static final ResourceLocation BLOOD_DRIP_ID=
        new ResourceLocation("simpleblood","blood_drip");
    private static boolean resolved;
    private static SimpleParticleType bloodDrip;

    private SimpleBloodCompatibility(){}

    static void clientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event){
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END)return;
        SimpleParticleType particle=bloodDrip();
        if(particle==null)return;

        Minecraft client=Minecraft.getInstance();
        var level=client.level;
        if(level==null||client.isPaused())return;

        for(Entity entity:level.entitiesForRendering()){
            if(!(entity instanceof Hunter hunter)||!hunter.isAlive()||
                hunter.getHealth()>=hunter.getMaxHealth())continue;
            if(Math.floorMod(hunter.tickCount+hunter.getId(),9)!=0)continue;

            AnatomyPose.PartPose jaw=hunter.anatomyPose()
                .region(AnatomyRegion.JAW).orElse(null);
            if(jaw==null)continue;

            Vec3 localDrop=new Vec3(0,-jaw.geometry().height()*.5,
                jaw.geometry().depth()*.34);
            Vector3f offset=jaw.worldOrientation().transform(new Vector3f(
                (float)localDrop.x,(float)localDrop.y,(float)localDrop.z));
            Vec3 point=jaw.worldCenter().add(offset.x,offset.y,offset.z);
            level.addParticle(particle,point.x,point.y,point.z,0,-.018,0);
        }
    }

    private static SimpleParticleType bloodDrip(){
        if(resolved)return bloodDrip;
        resolved=true;
        if(!ModList.get().isLoaded("simpleblood"))return null;
        ParticleType<?> registered=ForgeRegistries.PARTICLE_TYPES.getValue(BLOOD_DRIP_ID);
        if(registered instanceof SimpleParticleType simple)bloodDrip=simple;
        return bloodDrip;
    }
}
