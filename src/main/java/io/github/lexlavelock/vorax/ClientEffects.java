package io.github.lexlavelock.vorax;

import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/** Optional client integrations. Do not link either mod from a common class. */
final class ClientEffects {
    private static final DustParticleOptions BUILT_IN_BLOOD_DRIP =
        new DustParticleOptions(new org.joml.Vector3f(.48f,.012f,.025f),.42f);
    static int drips, suppressed;
    private static Method handle,remove;
    private static final java.util.WeakHashMap<net.minecraft.world.entity.player.Player,Integer> recoveries=new java.util.WeakHashMap<>();
    private static final class Drops {
        static Method config,enabled,amount,dripping,emit;
        static SimpleParticleType type;
        static {
            if(ModList.get().isLoaded("simpleblood"))try{
                var client=Class.forName("com.simpleblood.SimpleBloodClient");
                config=client.getMethod("getConfig");
                enabled=config.getReturnType().getMethod("globalEnabled");
                amount=config.getReturnType().getMethod("masterAmount");
                dripping=config.getReturnType().getMethod("lowHealthEnabled");
                emit=Class.forName("com.simpleblood.ClientBloodParticleSpawner").getMethod("emitPlain",
                    ClientLevel.class,SimpleParticleType.class,double.class,double.class,double.class,double.class,double.class,double.class);
                var key=new ResourceLocation("simpleblood","blood_drip");
                if(BuiltInRegistries.PARTICLE_TYPE.get(key) instanceof SimpleParticleType blood)type=blood;
            }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){warn("Simple Blood",ex);}
        }
    }
    static void init(){
        if(ModList.get().isLoaded("ragdollified"))try{
            handle=Class.forName("com.raiiiden.ragdollified.api.RagdollifiedApi").getMethod("getHandle",int.class);
            remove=handle.getDeclaringClass().getMethod("remove",int.class);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(ClientEffects::renderPlayer);
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){warn("Ragdollified",ex);}
    }
    // An optional client death ragdoll could otherwise leave a second, intact
    // zombie on top of the evidence. Only the just-consumed entity ID qualifies.
    static void meal(Remains r){
        if(!r.level().isClientSide||remove==null||
            r.source()<0||r.age()>20||r.tickCount>12||r.level().getEntity(r.source())!=null)return;
        try{
            if(((Optional<?>)handle.invoke(null,r.source())).isPresent())remove.invoke(null,r.source());
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){remove=null;warn("Ragdollified",ex);}
    }
    private static void warn(String mod,Throwable ex){
        System.getLogger("Vorax").log(System.Logger.Level.WARNING,"Optional client effect unavailable for "+mod,ex);
    }
    // stopRagdoll ends the server stream. Release the corresponding
    // transient client body too, including when the local camera is first-person.
    static void recover(net.minecraft.world.entity.player.Player p){
        if(!p.level().isClientSide||remove==null)return;
        var stun=p.getEffect(Vorax.STUN.get());
        if(stun==null||!stun.isAmbient()||!p.isAlive()){recoveries.remove(p);return;}
        int left=stun.getDuration();
        if(left>4||recoveries.containsKey(p))return;
        recoveries.put(p,p.tickCount);
        try{
            if(!Impact.downedClient(p.getUUID()))remove.invoke(null,p.getId());
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){remove=null;warn("Ragdollified",ex);}
    }
    private static void renderPlayer(RenderPlayerEvent.Pre event){
        var player=event.getEntity();
        if(handle==null||!player.isAlive())return;
        var stun=player.getEffect(Vorax.STUN.get());
        if(stun==null||!stun.isAmbient())return;
        try{
            if(((Optional<?>)handle.invoke(null,player.getId())).isPresent()){
                event.setCanceled(true);suppressed++;
            }
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){handle=null;warn("Ragdollified",ex);}
    }
    // The supplied matrix already includes the hinge and all block-clearance
    // corrections. Tick gating prevents duplicate spawns in extra render passes.
    static void lip(Hunter h,Skin.Motion motion,Matrix4f jaw){
        if(h.tickCount<motion.nextDrop)return;
        int seed=h.getId()*373+h.tickCount*73;
        motion.nextDrop=h.tickCount+(h.action()==Hunter.ROARING?6:14)+Math.floorMod(seed,11);
        var game=Minecraft.getInstance();
        if(!h.isAlive()||game.isPaused()||game.level!=h.level()||
           game.gameRenderer.getMainCamera().getPosition().distanceToSqr(motion.pos)>28*28||
           game.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL)return;
        var tip=jaw.transformPosition(motion.look.set((seed%2==0?1:-1)*.137f,-.079f,.451f));
        Vec3 at=motion.pos.add(tip.x,tip.y,tip.z);
        if(Drops.type==null){
            // A sparse, low-volume red particle keeps the lower-muzzle drip
            // readable when Simple Blood is not installed on Forge.
            game.level.addParticle(BUILT_IN_BLOOD_DRIP,at.x,at.y,at.z,0,-.035,0);
            drips++;
            return;
        }
        try{
            Object cfg=Drops.config.invoke(null);
            if(cfg==null||!(boolean)Drops.enabled.invoke(cfg)||!(boolean)Drops.dripping.invoke(cfg))return;
            float amount=(float)Drops.amount.invoke(cfg);
            if(amount<=0)return;
            if(amount<1)motion.nextDrop+=Math.round(16*(1/Math.max(.08f,amount)-1));
            Drops.emit.invoke(null,game.level,Drops.type,at.x,at.y,at.z,0.,-.026,0.);
            drips++;
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){
            Drops.type=null;
            warn("Simple Blood",ex);
            game.level.addParticle(BUILT_IN_BLOOD_DRIP,at.x,at.y,at.z,0,-.035,0);
            drips++;
        }
    }
}
