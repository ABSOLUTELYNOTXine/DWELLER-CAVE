package io.github.lexlavelock.vorax;

import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/** Optional client integrations. Do not link either mod from a common class. */
final class ClientEffects {
    static int drips, suppressed;
    private static Method handle,remove;
    private static final java.util.WeakHashMap<net.minecraft.world.entity.player.Player,Integer> recoveries=new java.util.WeakHashMap<>();
    private static final class Drops {
        static Method config,enabled,amount,dripping,threshold,frequency,intensity,window;
        static Method entityDrips,environmentalNoBleed,entityIntensity,bloodKind,emit;
        static SimpleParticleType type;
        static {
            if(ModList.get().isLoaded("simpleblood"))try{
                var client=Class.forName("com.simpleblood.SimpleBloodClient");
                config=client.getMethod("getConfig");
                enabled=config.getReturnType().getMethod("globalEnabled");
                amount=config.getReturnType().getMethod("masterAmount");
                dripping=config.getReturnType().getMethod("lowHealthEnabled");
                threshold=config.getReturnType().getMethod("lowHealthThreshold");
                frequency=config.getReturnType().getMethod("dripFrequencyMultiplier");
                intensity=config.getReturnType().getMethod("dripIntensityMultiplier");
                window=config.getReturnType().getMethod("dripWindowMs");
                Class<?> simpleBlood=Class.forName("com.simpleblood.SimpleBlood");
                entityDrips=simpleBlood.getMethod("shouldEntityDripAtLowHealth",LivingEntity.class);
                environmentalNoBleed=simpleBlood.getMethod("isEnvironmentalNoBleed",LivingEntity.class);
                entityIntensity=simpleBlood.getMethod("getDripIntensityMultiplier",LivingEntity.class);
                bloodKind=simpleBlood.getMethod("bloodKindOf",LivingEntity.class);
                emit=Class.forName("com.simpleblood.ClientBloodParticleSpawner").getMethod("emit",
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
    // The supplied matrix already includes the jaw hinge, head pose and
    // clearance corrections. A call at most once per client tick prevents
    // duplicate particles from additional render passes.
    static void lip(Hunter hunter,SkinMotion motion,Matrix4f jaw){
        if(motion.nextDrop>hunter.tickCount)return;
        motion.nextDrop=hunter.tickCount+1;
        SimpleParticleType particle=Drops.type;
        if(particle==null||!hunter.isAlive())return;

        Minecraft game=Minecraft.getInstance();
        if(game.level==null||game.level!=hunter.level()||game.isPaused()||
            game.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL||
            game.gameRenderer.getMainCamera().getPosition().distanceToSqr(motion.pos)>28*28)return;

        try{
            Object config=Drops.config.invoke(null);
            if(config==null||!(boolean)Drops.enabled.invoke(config)||
                !(boolean)Drops.dripping.invoke(config))return;
            float amount=(float)Drops.amount.invoke(config);
            float threshold=(float)Drops.threshold.invoke(config);
            float frequency=(float)Drops.frequency.invoke(config);
            float intensity=(float)Drops.intensity.invoke(config);
            intensity*=((Number)Drops.entityIntensity.invoke(null,hunter)).floatValue();
            Object bloodKind=Drops.bloodKind.invoke(null,hunter);
            long damageWindow=((Number)Drops.window.invoke(config)).longValue();
            float healthPercent=hunter.getHealth()/hunter.getMaxHealth();
            if(amount<=0||threshold<=0||frequency<=0||intensity<=0||healthPercent>threshold||
                "POWDER".equals(String.valueOf(bloodKind))||
                !hunter.hasRecentBloodDamage(damageWindow)||
                !(boolean)Drops.entityDrips.invoke(null,hunter)||
                (boolean)Drops.environmentalNoBleed.invoke(null,hunter))return;

            int baseChance=healthPercent<threshold*.5f?6:10;
            int chance=Math.max(1,Math.round(baseChance/frequency));
            var level=game.level;
            if(level.getRandom().nextInt(chance)!=0)return;

            float velocityScale=hunter.isUnderWater()||hunter.isInWater()?.4f:1f;
            int baseDrips=healthPercent<threshold*.5f?3:2;
            int count=(int)(baseDrips*intensity);
            if(count<=0)return;

            var tip=jaw.transformPosition(motion.look.set(0,-.079f,.451f));
            Vec3 at=motion.pos.add(tip.x,tip.y,tip.z);
            for(int i=0;i<count;i++){
                double vx=(level.getRandom().nextDouble()-.5)*.1;
                double vy=(-1.5-level.getRandom().nextDouble()*.5)*velocityScale;
                double vz=(level.getRandom().nextDouble()-.5)*.1;
                double offsetX=(level.getRandom().nextDouble()-.5)*.035;
                double offsetZ=(level.getRandom().nextDouble()-.5)*.035;
                Drops.emit.invoke(null,level,particle,
                    at.x+offsetX,at.y,at.z+offsetZ,vx,vy,vz);
                drips++;
            }
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){
            Drops.type=null;
            warn("Simple Blood",ex);
        }
    }
}
