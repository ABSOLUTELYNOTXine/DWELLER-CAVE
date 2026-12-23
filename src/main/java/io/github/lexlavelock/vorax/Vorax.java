package io.github.lexlavelock.vorax;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;
import java.util.function.Supplier;

@Mod(Vorax.ID)
public final class Vorax {
    public static final String ID="vorax";
    static final String STUN_MODIFIER_UUID="7e2b3d10-6f54-4a21-9c87-1c02b43d6a55";
    static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,ID);
    static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,ID);
    static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(ForgeRegistries.MOB_EFFECTS,ID);
    static final RegistryObject<MobEffect> STUN=EFFECTS.register("stunned",()->{
        String modifierId=STUN_MODIFIER_UUID;
        MobEffect effect=new MobEffect(MobEffectCategory.HARMFUL,0x521321){};
        for(var key:java.util.List.of(Attributes.MOVEMENT_SPEED,Attributes.JUMP_STRENGTH,Attributes.ATTACK_SPEED))
            effect.addAttributeModifier(key,modifierId,-1,AttributeModifier.Operation.MULTIPLY_TOTAL);
        return effect;
    });
    public static final Supplier<EntityType<Hunter>> TYPE=ENTITIES.register(ID,()->
        EntityType.Builder.of(Hunter::new,MobCategory.MONSTER).sized(.90f,2.94f)
        .clientTrackingRange(7).updateInterval(2).build(ID+":"+ID));
    /** Summonable probe for validating Forge multipart selection and parent damage routing. */
    static final Supplier<EntityType<MultipartProbe>> MULTIPART_PROBE=ENTITIES.register("multipart_probe",()->
        EntityType.Builder.of(MultipartProbe::new,MobCategory.MISC).sized(.9f,.9f)
        .clientTrackingRange(8).updateInterval(1).build(ID+":multipart_probe"));
    static final Supplier<EntityType<Remains>> REMAINS=ENTITIES.register("remains",()->
        EntityType.Builder.of(Remains::new,MobCategory.MISC).sized(.55f,.31f)
        .noSummon().clientTrackingRange(4).updateInterval(40).build(ID+":remains"));
    private static Supplier<SoundEvent> sound(String name){
        return SOUNDS.register(name,()->SoundEvent.createVariableRangeEvent(new ResourceLocation(ID,name)));
    }
    static final Supplier<SoundEvent> RUMBLE=sound("rumble"),SNARL=sound("snarl"),LURKING=sound("lurking"),
        SCREAM=sound("scream"),GROWLING=sound("growling"),MUTTER=sound("mutter"),WARNING=sound("warning"),NEARBY=sound("nearby");
    static final Supplier<SoundEvent> SCRAPE=sound("scrape"),BREATH=sound("breath"),CRY=sound("cry"),HUNT=sound("hunt"),SNIFF=sound("sniff"),
        RAGE=sound("rage"),CRACK=sound("blow"),POUNCE=sound("pounce"),GRIP=sound("grip"),
        ECHO=sound("echo"),RATTLE=sound("rattle"),SNAP=sound("snap"),CAST=sound("cast"),BITE=sound("bite"),DEATH=sound("death");
    private static final ForgeConfigSpec.Builder CFG=new ForgeConfigSpec.Builder();
    static final ForgeConfigSpec.IntValue DELAY=CFG.comment("Minimum accumulated seconds underground before the first warning. Adds up to the same amount at random.").defineInRange("firstWarning",300,5,86400);
    static final ForgeConfigSpec.IntValue HEIGHT=CFG.defineInRange("maximumSpawnY",40,-64,320);
    static final ForgeConfigSpec.IntValue MAX=CFG.defineInRange("maximumHunters",3,0,16);
    static final ForgeConfigSpec.IntValue DARK=CFG.defineInRange("maximumBlockLight",7,0,15);
    static final ForgeConfigSpec.IntValue WATCH=CFG.comment("Minimum stalking time. A random 0-12 seconds is added.").defineInRange("stalkSeconds",18,3,180);
    static final ForgeConfigSpec.IntValue SHORE=CFG.defineInRange("shorePatienceSeconds",18,4,120);
    static final ForgeConfigSpec.IntValue MEMORY=CFG.defineInRange("lostTrailSeconds",14,4,90);
    static final ForgeConfigSpec.IntValue BUDGET=CFG.comment("Maximum expanded cells per primary route search.").defineInRange("searchBudget",256,64,768);
    static final ForgeConfigSpec.BooleanValue BREAK=CFG.comment("Four strikes on recent player barricades and closed doors. Also respects mobGriefing and destruction events.").define("breakBarricades",true);
    static final int DAMAGE=18;
    static final ForgeConfigSpec.IntValue FOCUS=CFG.comment("Chance of turning the captive's first-person view toward Vorax during a throw. Set to zero to disable view turns, including executions.").defineInRange("grabLookPercent",60,0,100);
    static final ForgeConfigSpec.IntValue GRABS=CFG.defineInRange("grabPercent",27,0,100);
    static final ForgeConfigSpec.BooleanValue DOLL=CFG.define("impactRagdoll",true);
    static final ForgeConfigSpec.BooleanValue FEED=CFG.comment("Vorax can stalk an ordinary adult zombie in darkness and leave temporary remains.").define("feedOnZombies",true);
    static final ForgeConfigSpec.IntValue CURIOUS_WEIGHT=CFG.comment("Natural encounter weight for curious individuals.").defineInRange("curiousWeight",25,0,1000);
    static final ForgeConfigSpec.IntValue ORDINARY_WEIGHT=CFG.comment("Natural encounter weight for ordinary individuals.").defineInRange("ordinaryWeight",50,0,1000);
    static final ForgeConfigSpec.IntValue AGGRESSIVE_WEIGHT=CFG.comment("Natural encounter weight for aggressive individuals.").defineInRange("aggressiveWeight",25,0,1000);
    static final ForgeConfigSpec SPEC=CFG.build();
    public Vorax(){
        IEventBus bus=FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus); SOUNDS.register(bus); EFFECTS.register(bus);
        bus.addListener(Vorax::attributes);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,SPEC,ID+"-server.toml");
        var game=MinecraftForge.EVENT_BUS;
        game.addListener(Vorax::multipartCriticalHit);
        game.addListener(Encounter::tick); game.addListener(Encounter::place);
        game.addListener(Encounter::dig);
        game.addListener(Encounter::join);game.addListener(Encounter::leave);
        game.addListener(Encounter::commands);game.addListener(Encounter::stop);
        game.addListener(Impact::tick);game.addListener(Impact::fall);
        game.addListener(Impact::exit);game.addListener(Impact::death);
        game.addListener(Impact::attack);game.addListener(Impact::use);
        DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,()->VoraxClient::init);
    }
    private static void multipartCriticalHit(CriticalHitEvent event){
        if(!Hunter.isDamagePart(event.getTarget()))return;
        if(event.getResult()!=Event.Result.DEFAULT||event.isVanillaCritical())return;

        Player player=event.getEntity();
        boolean vanillaEligible=player.getAttackStrengthScale(.5F)>.9F&&
            player.fallDistance>0.0F&&!player.onGround()&&
            !player.onClimbable()&&!player.isInWater()&&
            !player.hasEffect(MobEffects.BLINDNESS)&&!player.isPassenger()&&
            !player.isSprinting();
        if(!vanillaEligible)return;

        // PartEntity is not a LivingEntity, so vanilla's target-type gate
        // declines the default critical. Re-enable the same hit here, on the
        // one CriticalHitEvent already fired by Player.attack. Preserve a
        // multiplier supplied by another mod and respect explicit DENY/ALLOW.
        if(Float.compare(event.getDamageModifier(),event.getOldDamageModifier())==0)
            event.setDamageModifier(1.5F);
        event.setResult(Event.Result.ALLOW);
    }

    static void attributes(EntityAttributeCreationEvent event){
        event.put(MULTIPART_PROBE.get(),net.minecraft.world.entity.animal.Pig.createAttributes().build());
        event.put(TYPE.get(),Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH,450).add(Attributes.ATTACK_DAMAGE,DAMAGE)
            .add(Attributes.FOLLOW_RANGE,60).add(Attributes.MOVEMENT_SPEED,.34)
            .add(Attributes.KNOCKBACK_RESISTANCE,.85).add(ForgeMod.STEP_HEIGHT_ADDITION.get(),.6).build());
    }
}
