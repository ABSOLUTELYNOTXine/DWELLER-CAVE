package io.github.lexlavelock.vorax;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class VoraxClient {
    public static void init(){new VoraxClient();}
    private VoraxClient(){
        var bus=FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(VoraxClient::register);
        bus.addListener(VoraxClient::registerParticles);
        ClientEffects.init();
        Hunter.debris=Tremor::hit;
        MinecraftForge.EVENT_BUS.addListener(VoraxClient::camera);
        MinecraftForge.EVENT_BUS.addListener(VoraxClient::anatomicalAttack);
        MinecraftForge.EVENT_BUS.addListener(GripView::fieldOfView);
        MinecraftForge.EVENT_BUS.addListener(Stride::tick);
    }
    static void camera(ViewportEvent.ComputeCameraAngles event){
        GripView.camera(event);
        Tremor.apply(event);
    }

    private static void anatomicalAttack(InputEvent.InteractionKeyMappingTriggered event){
        if(!event.isAttack()||event.getHand()!=InteractionHand.MAIN_HAND)return;
        Minecraft minecraft=Minecraft.getInstance();
        Player player=minecraft.player;
        if(player==null||minecraft.level==null||minecraft.gameMode==null||
            minecraft.screen!=null||player.isSpectator())return;

        Vec3 start=player.getEyePosition(1.0F);
        Vec3 direction=player.getViewVector(1.0F);
        if(direction.lengthSqr()<1.0e-12)return;
        double reach=player.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        if(player.getAbilities().instabuild)reach+=3.0;
        Vec3 end=start.add(direction.normalize().scale(reach));
        AABB rayBounds=new AABB(start,end);

        Hunter selected=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(net.minecraft.world.entity.Entity entity:minecraft.level.entitiesForRendering()){
            if(!(entity instanceof Hunter candidate)||!candidate.isAlive()||
                !candidate.getBoundingBoxForCulling().intersects(rayBounds))continue;
            AnatomyPose.RayHit hit=candidate.pickAnatomicalHitbox(start,end).orElse(null);
            if(hit==null||hit.fraction()>=nearest)continue;

            BlockHitResult obstruction=minecraft.level.clip(new ClipContext(
                start,hit.point(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if(obstruction.getType()!=HitResult.Type.MISS&&
                obstruction.getLocation().distanceToSqr(start)+1.0e-6<
                    hit.point().distanceToSqr(start))continue;

            nearest=hit.fraction();
            selected=candidate;
        }

        boolean vanillaRootTarget=minecraft.hitResult instanceof EntityHitResult result&&
            result.getEntity() instanceof Hunter;
        if(minecraft.hitResult instanceof EntityHitResult result&&
            !(result.getEntity() instanceof Hunter))return;
        if(selected==null&&!vanillaRootTarget)return;

        event.setCanceled(true);
        if(selected!=null)minecraft.gameMode.attack(player,selected);
    }

    static void registerParticles(RegisterParticleProvidersEvent event){
        event.registerSpriteSet(Vorax.BLOOD_DRIP.get(),BloodDripParticle.Provider::new);
    }
    static void register(EntityRenderersEvent.RegisterRenderers event){
        event.registerEntityRenderer(Vorax.TYPE.get(),Skin::new);
        event.registerEntityRenderer(Vorax.REMAINS.get(),RemainsRenderer::new);
    }
}
