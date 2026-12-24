package io.github.lexlavelock.vorax;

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
        MinecraftForge.EVENT_BUS.addListener(GripView::fieldOfView);
        MinecraftForge.EVENT_BUS.addListener(Stride::tick);
    }
    static void camera(ViewportEvent.ComputeCameraAngles event){
        GripView.camera(event);
        Tremor.apply(event);
    }
    static void registerParticles(RegisterParticleProvidersEvent event){
        event.registerSpriteSet(Vorax.BLOOD_DRIP.get(),BloodDripParticle.Provider::new);
    }
    static void register(EntityRenderersEvent.RegisterRenderers event){
        event.registerEntityRenderer(Vorax.TYPE.get(),Skin::new);
        event.registerEntityRenderer(Vorax.REMAINS.get(),RemainsRenderer::new);
    }
}
