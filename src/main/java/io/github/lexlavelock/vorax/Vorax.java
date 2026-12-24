package io.github.lexlavelock.vorax;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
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
    static final DeferredRegister<ParticleType<?>> PARTICLES=DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES,ID);
    static final RegistryObject<SimpleParticleType> BLOOD_DRIP=PARTICLES.register("blood_drip",()->new SimpleParticleType(false));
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
    static final ForgeConfigSpec.BooleanValue BLOOD_DRIPS=CFG.define("bloodDrips",true);
    static final ForgeConfigSpec.DoubleValue BLOOD_DRIP_HEALTH=CFG.defineInRange("bloodDripHealthThreshold",.5,.05,1.0);
    static final ForgeConfigSpec.IntValue BLOOD_DRIP_DAMAGE_WINDOW=CFG.defineInRange("bloodDripDamageWindowSeconds",5,1,60);
    static final ForgeConfigSpec.IntValue BLOOD_DRIP_CHANCE=CFG.defineInRange("bloodDripChanceDenominator",10,1,100);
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
        ENTITIES.register(bus); SOUNDS.register(bus); EFFECTS.register(bus); PARTICLES.register(bus);
        bus.addListener(Vorax::attributes);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,SPEC,ID+"-server.toml");
        var game=MinecraftForge.EVENT_BUS;
        game.addListener(Encounter::tick); game.addListener(Encounter::place);
        game.addListener(Encounter::dig);
        game.addListener(Encounter::join);game.addListener(Encounter::leave);
        game.addListener(Encounter::commands);game.addListener(Encounter::stop);
        game.addListener(Impact::tick);game.addListener(Impact::fall);
        game.addListener(Impact::exit);game.addListener(Impact::death);
        game.addListener(Impact::attack);game.addListener(Impact::use);
        DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,()->VoraxClient::init);
    }
    static void attributes(EntityAttributeCreationEvent event){
        event.put(TYPE.get(),Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH,450).add(Attributes.ATTACK_DAMAGE,DAMAGE)
            .add(Attributes.FOLLOW_RANGE,60).add(Attributes.MOVEMENT_SPEED,.34)
            .add(Attributes.KNOCKBACK_RESISTANCE,.85).add(ForgeMod.STEP_HEIGHT_ADDITION.get(),.6).build());
    }
}
