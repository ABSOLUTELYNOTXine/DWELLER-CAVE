package io.github.lexlavelock.vorax;

import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/** Optional client integrations. Do not link either mod from a common class. */
final class ClientEffects {
    static int drips, suppressed;
    private static Method handle,remove;
    private static final java.util.WeakHashMap<net.minecraft.world.entity.player.Player,Integer> recoveries=new java.util.WeakHashMap<>();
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
    static void lip(Hunter hunter,SkinMotion motion,Matrix4f jaw){
        if(motion.nextDrop>hunter.tickCount)return;
        motion.nextDrop=hunter.tickCount+1;
        if(!hunter.isAlive()||!Vorax.BLOOD_DRIPS.get())return;

        Minecraft game=Minecraft.getInstance();
        if(game.level==null||game.level!=hunter.level()||game.isPaused()||
            game.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL||
            game.gameRenderer.getMainCamera().getPosition().distanceToSqr(motion.pos)>28*28)return;

        float healthPercent=hunter.getHealth()/hunter.getMaxHealth();
        if(healthPercent>Vorax.BLOOD_DRIP_HEALTH.get()||
            !hunter.hasRecentBloodDamage(Vorax.BLOOD_DRIP_DAMAGE_WINDOW.get()*1000L))return;

        boolean critical=healthPercent<Math.min(.25f,Vorax.BLOOD_DRIP_HEALTH.get()*.5f);
        int chance=Vorax.BLOOD_DRIP_CHANCE.get();
        if(critical)chance=Math.max(1,Math.round(chance*.6f));
        var level=game.level;
        if(level.getRandom().nextInt(chance)!=0)return;

        float velocityScale=hunter.isUnderWater()||hunter.isInWater()?.4f:1f;
        int count=critical?3:2;
        var tip=jaw.transformPosition(motion.look.set(0,-.079f,.451f));
        Vec3 at=motion.pos.add(tip.x,tip.y,tip.z);
        for(int i=0;i<count;i++){
            double vx=(level.getRandom().nextDouble()-.5)*.1;
            double vy=(-1.5-level.getRandom().nextDouble()*.5)*velocityScale;
            double vz=(level.getRandom().nextDouble()-.5)*.1;
            double offsetX=(level.getRandom().nextDouble()-.5)*.035;
            double offsetZ=(level.getRandom().nextDouble()-.5)*.035;
            level.addParticle(Vorax.BLOOD_DRIP.get(),
                at.x+offsetX,at.y,at.z+offsetZ,vx,vy,vz);
            drips++;
        }
    }
}
