package io.github.lexlavelock.vorax;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.entity.PartEntity;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class Hunter extends Monster {
    public enum Phase { STALK, ROAR, HUNT, BANK, FLEE, STANDOFF, RETREAT }
    enum HitRegion {
        HEAD, MUZZLE, BRIDGE, NECK, TORSO, WAIST,
        LEFT_UPPER_ARM, LEFT_FOREARM, LEFT_PALM,
        RIGHT_UPPER_ARM, RIGHT_FOREARM, RIGHT_PALM,
        LEFT_THIGH, LEFT_SHIN, LEFT_FOOT,
        RIGHT_THIGH, RIGHT_SHIN, RIGHT_FOOT
    }
    public static final int TALL=0,BENT=1,LOW=2,LOOM=3;
    public static final int IDLE=0,SWIPE=1,POUND=2,HOLD=3,RELEASE=4,SNIFF=5,LISTEN=6,ROARING=7;
    public static final int COIL=8,LEAP=9,LAND=10,BITE=11,SNAP=12,FEED=13;
    public static final int HAMMER=14,REEL=15,MAUL=16,SHOULDER=17,OBSTACLE_JUMP=18;
    static boolean isStrike(int move){return move==SWIPE||move==HAMMER||move==REEL||move==MAUL;}
    static int windup(int move){
        return switch(move){case HAMMER->18;case REEL->10;case MAUL->14;default->STRIKE;};
    }
    static int recovery(int move){
        return switch(move){case HAMMER->20;case REEL->12;case MAUL->16;default->SWING-STRIKE;};
    }
    static final int TAKE=39, CHEW=22, RELEASE_MEAL=69;
    private Forage roaming;
    void beginRoam(){roaming=new Forage(this);lookAtPrey(false);}
    private boolean closing,detourConsidered;

    // Reuse the route checked at spawn. Its endpoint is the patch of
    // cave that triggered the warnings, never a live hidden player.
    void approach(Surface.Route route){
        if(visible||route.steps().isEmpty())return;
        path=route.steps();
        lastKnown=Vec3.atBottomCenterOf(path.getLast().pos());
        goal=planned=path.getLast().pos();connected=true;closing=true;
        nextPlan=tickCount+16;
        face(lastKnown);
    }
    public static final int CLOSE_TICKS=52,CLASP=12,HOIST=16,APEX=48,CHOMP=60;
    static final int CRUSH=CHOMP-7;
    private Vec3 lastGrip;
    private double biteHeight;
    static double smooth(double t){
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    static double hoist(double t){
        // A slow break from the floor, a check at the waist, then the final pull.
        return .38*smooth((t-HOIST)/16)+.62*smooth((t-HOIST-12)/(APEX-HOIST-12));
    }
    private int closeTicks,biteStart,nextBite;
    private ServerPlayer biteTarget;
    private boolean clamped;
    public float biteAge(float partial){
        return action()==BITE?(int)level().getGameTime()-strikeTick()+CHOMP+partial:-1;
    }
    static final EntityDataAccessor<Integer> BODY=data(), SIDE=data(), MOOD=data(), ACT=data(), HANDS=data(), AIM=data(), EAR=data(), GAZE=data(), GRADE=data(), CAPTIVE=data(), ARM=data(),ENTRY=data(),ENTRY_TIME=data(),TEMPERAMENT=data();
    // Relative coordinates preserve the hit plane even far from world spawn.
    static final EntityDataAccessor<org.joml.Vector3f> CONTACT=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_TORSO=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_NECK=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_HEAD=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_TORSO_ROT=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_NECK_ROT=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> POSE_HEAD_ROT=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<CompoundTag> POSE_APPENDAGES=
        SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> POSE_READY=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> HIT_REGION=data(), HIT_SEQUENCE=data();
    static final EntityDataAccessor<Integer> STRIKE_TICK=data(), RIM_TIME=data(), RIM_INFO=data(), PULL_MARK=data();
    int pullMark(){return entityData.get(PULL_MARK);}
    private int nextPullMark;
    static final EntityDataAccessor<BlockPos> RIM=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.BLOCK_POS);
    static final int CATCH=6, STAGGER=5, PULL=12, LET_GO=18, RECOVERED=34;
    public int rimAge(){return (int)level().getGameTime()-entityData.get(RIM_TIME);}
    public int rimLead(){return (entityData.get(RIM_INFO)&4)==0?-1:1;}
    public int rimHeight(){return 1+((entityData.get(RIM_INFO)>>3)&1);}
    public Direction rimDirection(){return Direction.from2DDataValue(entityData.get(RIM_INFO)&3);}
    public BlockPos rimBlock(int side){
        Direction f=rimDirection();
        BlockPos edge=entityData.get(RIM).relative(side<0?f.getClockWise():f.getCounterClockWise());
        return side==rimLead()?edge.above(rimHeight()-1):edge.relative(f).below();
    }
    public boolean bracing(){
        return entityData.get(RIM_INFO)>=0&&rimAge()>=0&&rimAge()<RECOVERED&&side()==Direction.DOWN&&action()==IDLE;
    }
    // Both pads are three texels thick. Leave a small clearance on stone.
    static final float PAD_LIFT=1.5f/12f+.007f;
    Vec3 rimPoint(int sign){
        boolean high=sign==rimLead();
        return Vec3.atBottomCenterOf(rimBlock(sign)).relative(rimDirection(),high?.5+PAD_LIFT:.24)
            .relative(sign<0?rimDirection().getCounterClockWise():rimDirection().getClockWise(),high?.16:.184)
            .add(0,high?(rimHeight()==1?.642:.36):1+PAD_LIFT,0);
    }
    private boolean sturdy(BlockPos pos,Direction out){
        BlockState b=level().getBlockState(pos);
        return b.isFaceSturdy(level(),pos,out)&&b.getFluidState().isEmpty();
    }
    private boolean supports(BlockPos last,Direction forward,Direction side,int row){
        BlockPos jamb=last.relative(side).above(row);
        BlockPos step=last.relative(forward).relative(side.getOpposite());
        return sturdy(jamb,forward)&&sturdy(step.below(),Direction.UP)
            &&space(new AABB(jamb.relative(forward)))&&space(new AABB(step));
    }
    private void findRim(int under,Vec3 delta){
        if(under==0||action()!=IDLE||phase()!=Phase.HUNT||hands()!=3||block!=null||bracing())return;
        Direction forward=Direction.getNearest(delta.x,0,delta.z);
        BlockPos last=edge.pos(),outside=last.relative(forward);
        if(roof(last)!=under||roof(outside)!=0||(!path.isEmpty()&&!path.getFirst().pos().equals(outside)))return;
        int row=under==LOW?0:1;
        // The two loads are different. Pull on an exposed upright, push
        // down on dry ground on the other side. Try the mirror before giving up.
        Direction side=random.nextBoolean()?forward.getClockWise():forward.getCounterClockWise();
        if(!supports(last,forward,side,row)){
            side=side.getOpposite();
            if(!supports(last,forward,side,row))return;
        }
        entityData.set(RIM,last.immutable());
        entityData.set(RIM_INFO,forward.get2DDataValue()|(side==forward.getClockWise()?0:4)|(row<<3));
        entityData.set(RIM_TIME,(int)level().getGameTime());
        cling=false;
        styleUntil=tickCount+RECOVERED+4;
    }
    // Occupied only on the physical client. One entity event per blow,
    // sent before the block removal packet so the original material is known.
    interface Debris {void emit(Hunter h,BlockPos at,Direction out,int blow);}
    static Debris debris;
    private static final int CHIP=-40;
    private static final EntityDataAccessor<BlockPos> PLUG=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.BLOCK_POS);
    public org.joml.Vector3f workPoint(){return entityData.get(CONTACT);}
    public int strikeTick(){return entityData.get(STRIKE_TICK);}
    private int nextLeap,launchAt,landAt,slopeUntil;
    private Pounce jump;
    private int airTick;
    int leaps;
    // Negative entity events are transient. Joining a chunk never replays an old scream.
    static final int GROWL=1,INHALE=2,SNIFF_CUE=3,ROAR_CUE=4,ANGER=5,MOAN=6,SHRIEK=7,SNATCH=8,THROW=9;
    static final int CHASE=10,SCREAM=11,NEARBY=12,MUTTER=13,GROWLING=14,SNARL=15;
    private int lastWhisper,nearAt,voiceBusy;
    private void murmur(int cue,int duration){
        if(tickCount<voiceBusy||action()!=IDLE)return;
        lastWhisper=cue;
        vocal(cue);
        voiceBusy=tickCount+duration;
        noiseAt=voiceBusy+51+random.nextInt(106);
        if(cue==NEARBY)nearAt=voiceBusy+160;
    }
    private void stalkVoice(double gap){
        if(tickCount<voiceBusy||action()!=IDLE||phaseAge<=25)return;
        if(BehaviorRules.nearbyCueWithinRememberedRange(gap)&&tickCount>=nearAt&&lastWhisper!=NEARBY){
            murmur(NEARBY,162);
        }else if(tickCount>=noiseAt){
            int roll=random.nextInt(12);
            int cue=roll==0?MUTTER:roll<4?INHALE:roll<7?MOAN:GROWLING;
            if(cue==lastWhisper)cue=cue==GROWLING?MOAN:GROWLING;
            murmur(cue,switch(cue){case INHALE->33;case MOAN->62;case MUTTER->106;default->114;});
        }
    }
    static final int BREATH_TICKS=16, STRIKE=11, SWING=24, LIFT=25, SLAM_LIFT=39;
    static final int BLOWS=4, BEAT=21, DRAW=12, COIL_TIME=10;
    static final EntityDataAccessor<org.joml.Vector3f> CAST=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.VECTOR3);
    private Impact.Cast choice;
    private int nextCry,shoutingUntil,lowerUntil,entryDepth,heldFor;
    // A single timestamp drives the stationary wind-down, both hand contacts
    // and the final collider change, even for clients rendering at different rates.
    static int lowerTicks(int depth){return depth==LOW?22:18;}
    public int entryAge(){return entry()==0?-1:Math.max(0,(int)level().getGameTime()-entityData.get(ENTRY_TIME));}
    int firstHand(){return ((getUUID().getLeastSignificantBits()^entityData.get(ENTRY_TIME))&1)==0?-1:1;}
    int catchTick(int sign){return sign==firstHand()?9:13;}
    public int entry(){return entityData.get(ENTRY);}
    public org.joml.Vector3f cast(){return entityData.get(CAST);}
    private void cast(Vec3 velocity){entityData.set(CAST,velocity.toVector3f());}
    private ServerPlayer strikeTarget;
    private Vec3 anchor,commitment;
    private int stationary,lastStrike;
    int captive(){return entityData.get(CAPTIVE);}
    private int hitAt,lastWalk=-20;
    private double momentum;
    int cue,sequence;
    private void vocal(int sound){
        // Stride plays one vocal track per hunter. An incidental hit grunt
        // must not cut the pursuit scream off halfway through its first breath.
        if(tickCount<breachVoiceUntil&&(sound==GROWL||sound==CHASE))return;
        if(tickCount<shoutingUntil&&(sound==GROWL||sound==CHASE||sound==SNIFF_CUE))return;
        int length=switch(sound){
            case CHASE->140;
            case ROAR_CUE->76;
            case SCREAM->91;
            case BREACH_CUE->128;
            case SHRIEK->57;
            default->0;
        };
        if(length>0){
            shoutingUntil=tickCount+length;
            nextCry=shoutingUntil+3+random.nextInt(8);
        }
        if(sound==BREACH_CUE)voiceBusy=breachVoiceUntil=tickCount+128;
        else if(sound==CHASE||sound==SCREAM||sound==ROAR_CUE||sound==SHRIEK||sound==ANGER)
            voiceBusy=tickCount+110;
        else voiceBusy=tickCount+36;
        voiceBusy=Math.max(voiceBusy,shoutingUntil);
        if(!isSilent())level().broadcastEntityEvent(this,(byte)(-90-sound));
    }
    @Override public void handleEntityEvent(byte event){
        if(event<=-91&&event>=-90-BREACH_CUE){cue=-90-event;sequence++;return;}
        int chip=CHIP-event;
        if(chip>=0&&chip<6*BLOWS){
            if(debris!=null)debris.emit(this,entityData.get(PLUG),Direction.from3DDataValue(chip%6),1+chip/6);
            return;
        }
        super.handleEntityEvent(event);
    }
    private int nextSense,nextRage,blockedUntil,frustrations;
    private int nextLock,checkExit,breachUntil;
    private BlockPos exit;
    private static final EntityDataAccessor<Integer> PEEK=data();
    private static final EntityDataAccessor<BlockPos> GRIP_BLOCK=SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.BLOCK_POS);
    private Corner corner;
    private BlockPos lastCorner;
    private int nextCover,exposeAt,coverUntil,withdrawUntil,uprightAfter;
    public static final int BITE_CONTACT=12, SNAP_TIME=25;
    public int peekSide(){return Integer.signum(entityData.get(PEEK));}
    private static final int WRAP=8;
    public boolean wrapsCorner(){return (Math.abs(entityData.get(PEEK))&WRAP)!=0;}
    public Direction gripFront(){return Surface.DIR[(Math.abs(entityData.get(PEEK))&7)-1];}
    public Vec3 wallGrip(){
        int side=peekSide();
        if(side==0)return null;
        Direction front=gripFront();
        Direction out=side>0?front.getCounterClockWise():front.getClockWise();
        Vec3 center=Vec3.atCenterOf(entityData.get(GRIP_BLOCK));
        double pad=.5+PAD_LIFT;
        return wrapsCorner()?center.relative(front,pad).relative(out,.530):
            center.relative(out,pad).relative(front,.19);
    }
    private void plantAtCorner(){
        BlockPos lip=corner.feet().relative(corner.forward(),2).above(body()==LOOM?2:1);
        Direction front=corner.forward();
        // The fingers need a whole dry pocket on the player-facing side.
        // A thicker return wall still supports a palm along its exposed edge.
        boolean wrap=level().getBlockState(lip).isFaceSturdy(level(),lip,front)
            && space(new AABB(lip.relative(front))) && space(new AABB(lip.relative(front).relative(corner.openSide())));
        entityData.set(GRIP_BLOCK,lip);
        entityData.set(PEEK,corner.side()*((1+front.ordinal())|(wrap?WRAP:0)));
    }
    private boolean waitingForSight;
    // Watch time counts down only while stalking. A stare cannot restart it.
    private int eyeTicks,lookAway,stareFor,nextStare,stares,creepUntil,orbit;
    // Radii of the tall hunter and player total .79. Reserve the next
    // block for a visible wind-up and the full length of the extended arm.
    static final EntityDataAccessor<Integer> FANG_TIME=data(),BOUND=data();
    static final int BREACH_CUE=16,BREACH_HOLD=64;
    static final double STARE_RANGE=6.0, RUN_SPEED=.433, BOUND_SPEED=.555;
    private int nextBound, untilBound, breachVoiceUntil;
    private Vec3 springEye;
    int springHits;
    public boolean bounding(){return entityData.get(BOUND)!=0;}
    public int fangTime(){return entityData.get(FANG_TIME);}
    static final double BUFFER=1.80,REACH=1.91,GRASP=2.17;
    private boolean spring;
    private int openedUntil,breachCries,breachSettle;
    private Direction breachOut;
    private boolean opening(){
        return openedUntil!=0&&tickCount<=openedUntil&&breachOut!=null;
    }
    // Measure from the player-facing plane, not from first sight through
    // the hole. In a crawl the eye line is about .72 ahead of the body.
    private double lipDistance(){
        BlockPos plug=entityData.get(PLUG);
        return (getX()-plug.getX()-.5)*breachOut.getStepX()
            +(getZ()-plug.getZ()-.5)*breachOut.getStepZ()-.5;
    }
    private boolean atOpening(){
        if(!opening()||action()!=IDLE||block!=null||prey.isInWater()||phase()!=Phase.HUNT)return false;
        double lip=lipDistance();
        BlockPos plug=entityData.get(PLUG);
        if(lip>1.05){openedUntil=0;return false;}
        if(lip<-.38||Math.abs(getY()-plug.getY())>.94||
            Math.abs((getX()-plug.getX()-.5)*breachOut.getStepZ()-
                     (getZ()-plug.getZ()-.5)*breachOut.getStepX())>.59)return false;
        Vec3 eye=getEyePosition().relative(breachOut,body()==LOW?.69:.56);
        if(prey.position().subtract(eye).dot(Vec3.atLowerCornerOf(breachOut.getNormal()))<=0||
           !Encounter.clear(level(),getEyePosition(),eye,this)||
           !Encounter.clear(level(),eye,prey.getEyePosition(),this))return false;
        // Let the rendered body catch up to the last pull. Recheck both
        // sight and the opening on each tick before committing the voice.
        face(prey.getEyePosition());lookAtPrey(true);
        if(++breachSettle<4)return true;
        clearPath();ambush=null;cling=false;
        openedUntil=0;breachCries++;blockedUntil=tickCount+BREACH_HOLD;
        nextCry=blockedUntil+85;attackAt=Math.max(attackAt,blockedUntil+4);
        waitingForSight=false;
        act(ROARING,BREACH_HOLD);vocal(BREACH_CUE);
        return true;
    }
    private int hits,hitUntil,listenUntil;
    private boolean provoked,feinted,bluff;
    private int openingTicks,observing,attackerUntil;
    private boolean retreatFromCombat;
    private Vec3 retreatStart;
    private double hideGap;
    private long checkedNoise;
    private long heardAt=-1,scentAt=-1;
    private Vec3 attention;
    static EntityDataAccessor<Integer> data(){return SynchedEntityData.defineId(Hunter.class,EntityDataSerializers.INT);}
    private static final EntityDimensions[] SIZE={
        EntityDimensions.scalable(.90f,2.94f),
        EntityDimensions.scalable(.76f,1.79f),
        EntityDimensions.scalable(.76f,.82f),
        EntityDimensions.scalable(.98f,3.95f)};
    private static final Phase[] PHASES=Phase.values();
    private int phaseAge,watchFor,attackAt,nextGrab,nextScan,nextPlan,nextChoice,lost,noPrey,patience,dryTicks;
    private int styleUntil,actionUntil,hesitate,heldTicks,stalls,noiseAt,unreachable;
    private final SocialMemory socialMemory=new SocialMemory();
    private int nextStartle,nextCuriosityChoice,nextCuriosityVoice,nextGlassBreach;
    private boolean aggressiveFlanking;
    private int aggressiveFlankDeadline,aggressiveFlankCooldown,aggressiveFreezeUntil;
    private boolean gentleRelease,gentleEscape,doorGentle;
    private int doorInspectUntil;
    private GlassBreaching.Plan glassPlan;
    private int glassIndex,glassNextHit;
    private ObstacleJump obstacleJump;
    private int obstacleJumpAge,nextObstacleJump,blockedRouteTicks;
    private boolean cling,visible,connected,hasSeen,encounterSpawn;
    private int hiddenTicks,lastEvidence,quietUntil;
    private static final class Exposure { int first,last; }
    private final Map<Integer,Exposure> exposure=new HashMap<>();
    private Vec3 lastKnown,drift=Vec3.ZERO,intent=Vec3.ZERO,gripStart,gripEnd,forward;
    private ServerPlayer prey,held;
    private BlockPos goal,planned,ambush,block;
    private BlockState barricade;
    private int strikes,nextHit;
    private ArrayDeque<Surface.Step> path=new ArrayDeque<>();
    private Surface.Step edge;
    private double falling;
    public int searches,visited;
    private double networkTargetX,networkTargetY,networkTargetZ;
    private boolean hasNetworkTarget;
    private final BodyPose.Simulation bodyPoseSimulation=new BodyPose.Simulation();
    private final Clearance anatomyClearance=new Clearance();
    private int nextIdleWander,nextIdleSense,idleClueUntil;
    private BlockPos lastWanderGoal;
    private Vec3 idleClue;
    private LivingEntity wildlifeTarget,wildlifeStrikeTarget;
    private Vec3 wildlifeLastKnown,wildlifeCommitment;
    private int nextWildlifeScan,wildlifeLost,wildlifeHitAt,wildlifeNextAttack,wildlifeObserveUntil;
    private Vec3 previousPosePosition;
    private final HunterPart[] anatomyParts;
    private final PartEntity<?>[] multipartParts;
    private DamageSource lastMultipartDamageSource;
    private long lastMultipartDamageGameTime=Long.MIN_VALUE;

    public Hunter(EntityType<? extends Hunter> type,Level level){
        super(type,level);
        xpReward=35;
        HitRegion[] regions=HitRegion.values();
        anatomyParts=new HunterPart[regions.length];
        multipartParts=new PartEntity<?>[regions.length];
        for(int i=0;i<regions.length;i++){
            HunterPart part=new HunterPart(this,regions[i]);
            anatomyParts[i]=part;
            multipartParts[i]=part;
        }
        level.increaseMaxEntityRadius(4.0);
        updateMultipartParts();
    }

    @Override public boolean isMultipartEntity(){return true;}
    @Override public PartEntity<?>[] getParts(){return multipartParts;}

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet){
        super.recreateFromPacket(packet);
        for(int i=0;i<multipartParts.length;i++)multipartParts[i].setId(i+packet.getId());
        updateMultipartParts();
    }

    AnatomyPose anatomyPose(){return bodyPose().anatomy();}
    java.util.Optional<AnatomyPose.RayHit> pickAnatomyRegion(Vec3 worldStart,Vec3 worldEnd){
        return anatomyPose().rayPick(worldStart,worldEnd);
    }

    private void updateMultipartParts(){
        if(multipartParts==null)return;
        AnatomyPose pose=anatomyPose();
        HitRegion[] regions=HitRegion.values();
        for(int i=0;i<anatomyParts.length;i++){
            AnatomyRegion region=anatomyRegion(regions[i]);
            AnatomyPose.PartPose solved=pose.region(region).orElse(null);
            if(solved==null){
                // A child must never retain a stale broad-phase volume when
                // its pose is unresolved or absent from the current snapshot.
                anatomyParts[i].moveToBounds(new AABB(position(),position().add(.002,.002,.002)));
                anatomyParts[i].setPickable(false);
            }else{
                anatomyParts[i].setPickable(true);
                anatomyParts[i].moveToBounds(solved.worldBounds());
            }
        }
    }

    HitRegion lastHitRegion(){
        int value=entityData.get(HIT_REGION);
        HitRegion[] regions=HitRegion.values();
        return value>=0&&value<regions.length?regions[value]:null;
    }

    int hitSequence(){return entityData.get(HIT_SEQUENCE);}

    static AnatomyRegion anatomyRegion(HitRegion region){
        return switch(region){
            case HEAD -> AnatomyRegion.SKULL;
            case MUZZLE -> AnatomyRegion.MUZZLE;
            case BRIDGE -> AnatomyRegion.BRIDGE;
            case NECK -> AnatomyRegion.NECK;
            case TORSO -> AnatomyRegion.TORSO;
            case WAIST -> AnatomyRegion.WAIST;
            case LEFT_UPPER_ARM -> AnatomyRegion.LEFT_UPPER_ARM;
            case LEFT_FOREARM -> AnatomyRegion.LEFT_FOREARM;
            case LEFT_PALM -> AnatomyRegion.LEFT_PALM;
            case RIGHT_UPPER_ARM -> AnatomyRegion.RIGHT_UPPER_ARM;
            case RIGHT_FOREARM -> AnatomyRegion.RIGHT_FOREARM;
            case RIGHT_PALM -> AnatomyRegion.RIGHT_PALM;
            case LEFT_THIGH -> AnatomyRegion.LEFT_THIGH;
            case LEFT_SHIN -> AnatomyRegion.LEFT_SHIN;
            case LEFT_FOOT -> AnatomyRegion.LEFT_FOOT;
            case RIGHT_THIGH -> AnatomyRegion.RIGHT_THIGH;
            case RIGHT_SHIN -> AnatomyRegion.RIGHT_SHIN;
            case RIGHT_FOOT -> AnatomyRegion.RIGHT_FOOT;
        };
    }

    static HitRegion hitRegion(AnatomyRegion region){
        return switch(region){
            case SKULL -> HitRegion.HEAD;
            case MUZZLE -> HitRegion.MUZZLE;
            case BRIDGE -> HitRegion.BRIDGE;
            case NECK -> HitRegion.NECK;
            case TORSO -> HitRegion.TORSO;
            case WAIST -> HitRegion.WAIST;
            case LEFT_UPPER_ARM -> HitRegion.LEFT_UPPER_ARM;
            case LEFT_FOREARM -> HitRegion.LEFT_FOREARM;
            case LEFT_PALM -> HitRegion.LEFT_PALM;
            case RIGHT_UPPER_ARM -> HitRegion.RIGHT_UPPER_ARM;
            case RIGHT_FOREARM -> HitRegion.RIGHT_FOREARM;
            case RIGHT_PALM -> HitRegion.RIGHT_PALM;
            case LEFT_THIGH -> HitRegion.LEFT_THIGH;
            case LEFT_SHIN -> HitRegion.LEFT_SHIN;
            case LEFT_FOOT -> HitRegion.LEFT_FOOT;
            case RIGHT_THIGH -> HitRegion.RIGHT_THIGH;
            case RIGHT_SHIN -> HitRegion.RIGHT_SHIN;
            case RIGHT_FOOT -> HitRegion.RIGHT_FOOT;
            default -> null;
        };
    }

    boolean resolvesAnatomicalRay(HitRegion region,Vec3 worldStart,Vec3 worldEnd){
        if(region==null||worldStart==null||worldEnd==null)return false;
        AnatomyPose.RayHit hit=pickAnatomyRegion(worldStart,worldEnd).orElse(null);
        return hit!=null&&hit.region()==anatomyRegion(region);
    }

    private AnatomyPose.RayHit clearAnatomicalProjectileHit(Projectile projectile,
                                                              Vec3 start,Vec3 end){
        AnatomyPose.RayHit hit=pickAnatomyRegion(start,end).orElse(null);
        if(hit==null||!Encounter.clear(level(),start,hit.point(),projectile))return null;
        return hit;
    }

    private AnatomyPose.RayHit projectileHit(Projectile projectile){
        Vec3 current=projectile.position();
        Vec3 next=current.add(projectile.getDeltaMovement());
        AnatomyPose.RayHit hit=clearAnatomicalProjectileHit(projectile,current,next);
        if(hit!=null)return hit;

        Vec3 previous=projectile.getPosition(0.0F);
        if(previous.distanceToSqr(current)>1.0e-10){
            hit=clearAnatomicalProjectileHit(projectile,previous,current);
            if(hit!=null)return hit;
        }
        return clearAnatomicalProjectileHit(projectile,current,current);
    }

    static float playerCriticalDamageModifier(Player attacker,Entity selectedPart){
        boolean vanillaCritical=attacker.getAttackStrengthScale(.5F)>.9F&&
            attacker.fallDistance>0.0F&&!attacker.onGround()&&
            !attacker.onClimbable()&&!attacker.isInWater()&&
            !attacker.hasEffect(MobEffects.BLINDNESS)&&!attacker.isPassenger()&&
            !attacker.isSprinting();
        var critical=ForgeHooks.getCriticalHit(attacker,selectedPart,
            vanillaCritical,vanillaCritical?1.5F:1.0F);
        float modifier=critical==null?1.0F:critical.getDamageModifier();
        return Float.isFinite(modifier)&&modifier>=0.0F?modifier:1.0F;
    }

    private boolean hurtFromPart(HitRegion requestedRegion,DamageSource source,float amount){
        if(requestedRegion==null||source==null||!Float.isFinite(amount)||amount<=0.0F)return false;
        HitRegion resolvedRegion=requestedRegion;
        Vec3 impactPoint=null;
        float criticalModifier=1.0F;
        boolean playerMelee=source.getEntity() instanceof Player&&
            source.getDirectEntity()==source.getEntity();
        Entity direct=source.getDirectEntity();

        if(direct instanceof Projectile projectile){
            AnatomyPose.RayHit hit=projectileHit(projectile);
            if(hit==null)return false;
            resolvedRegion=hitRegion(hit.region());
            impactPoint=hit.point();
            if(resolvedRegion==null)return false;
        }else if(playerMelee){
            Player attacker=(Player)source.getEntity();
            Vec3 start=attacker.getEyePosition();
            double reach=attacker.getAttributeValue(ForgeMod.ENTITY_REACH.get());
            if(reach<=0.0)return false;
            if(attacker.getAbilities().instabuild)reach+=3.0;
            Vec3 end=start.add(attacker.getViewVector(1.0F).scale(reach));
            AnatomyPose.RayHit hit=pickAnatomyRegion(start,end).orElse(null);
            if(hit==null||!Encounter.clear(level(),start,hit.point(),attacker))return false;
            resolvedRegion=hitRegion(hit.region());
            impactPoint=hit.point();
            if(resolvedRegion==null)return false;

            // Forge's normal Player.attack critical branch requires a
            // LivingEntity target. Multipart children are PartEntity, so
            // reproduce the Forge CriticalHitEvent against the selected child.
            amount+=EnchantmentHelper.getDamageBonus(attacker.getMainHandItem(),getMobType())*
                attacker.getAttackStrengthScale(.5F);
            criticalModifier=playerCriticalDamageModifier(attacker,anatomyParts[resolvedRegion.ordinal()]);
            amount*=criticalModifier;
        }else{
            // Explosions and area damage can query several overlapping child
            // bounds. A shared DamageSource is delegated only once per server
            // tick so anatomical broad-phase overlap cannot multiply damage.
            long now=level().getGameTime();
            if(source==lastMultipartDamageSource&&now==lastMultipartDamageGameTime)return false;
        }

        if(!Float.isFinite(amount)||amount<=0.0F)return false;
        boolean accepted=hurt(source,amount);
        if(accepted&&!level().isClientSide){
            entityData.set(HIT_REGION,resolvedRegion.ordinal());
            entityData.set(HIT_SEQUENCE,entityData.get(HIT_SEQUENCE)+1);
            if(!playerMelee&&!(direct instanceof Projectile)){
                lastMultipartDamageSource=source;
                lastMultipartDamageGameTime=level().getGameTime();
            }
            if(playerMelee&&impactPoint!=null&&criticalModifier>1.0F){
                ServerLevel serverLevel=(ServerLevel)level();
                serverLevel.sendParticles(ParticleTypes.CRIT,impactPoint.x,impactPoint.y,
                    impactPoint.z,6,.14,.14,.14,.025);
                level().playSound(null,impactPoint.x,impactPoint.y,impactPoint.z,
                    net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT,
                    net.minecraft.sounds.SoundSource.PLAYERS,.85F,1.0F);
            }
        }
        return accepted;
    }
    @Override
    protected void defineSynchedData(){
        super.defineSynchedData();
        entityData.define(FANG_TIME,0);entityData.define(BOUND,0);entityData.define(PULL_MARK,0);
        entityData.define(GRIP_BLOCK,BlockPos.ZERO);entityData.define(PEEK,0);entityData.define(RIM_TIME,0);entityData.define(RIM_INFO,-1);entityData.define(RIM,BlockPos.ZERO);
        entityData.define(PLUG,BlockPos.ZERO);entityData.define(CONTACT,new org.joml.Vector3f());entityData.define(STRIKE_TICK,0);entityData.define(ENTRY,0);entityData.define(ENTRY_TIME,0);entityData.define(CAST,new org.joml.Vector3f());
        entityData.define(BODY,TALL);entityData.define(SIDE,0);entityData.define(MOOD,0);entityData.define(ACT,0);entityData.define(HANDS,0);entityData.define(AIM,0);
        entityData.define(TEMPERAMENT,BehaviorProfile.ORDINARY.id());
        entityData.define(POSE_TORSO,new org.joml.Vector3f());
        entityData.define(POSE_NECK,new org.joml.Vector3f());
        entityData.define(POSE_HEAD,new org.joml.Vector3f());
        entityData.define(POSE_TORSO_ROT,new org.joml.Vector3f());
        entityData.define(POSE_NECK_ROT,new org.joml.Vector3f());
        entityData.define(POSE_HEAD_ROT,new org.joml.Vector3f());
        entityData.define(POSE_APPENDAGES,new CompoundTag());
        entityData.define(POSE_READY,false);entityData.define(HIT_REGION,-1);entityData.define(HIT_SEQUENCE,0);
        entityData.define(EAR,1);entityData.define(GAZE,-1);entityData.define(GRADE,0);entityData.define(CAPTIVE,-1);entityData.define(ARM,-1);
    }
    public int body(){int posture=entityData.get(BODY);return posture==4?LOOM:posture;}
    public int action(){return entityData.get(ACT);}
    public int hands(){return entityData.get(HANDS);}
    public int aim(){return entityData.get(AIM);}
    public int listenSide(){return entityData.get(EAR);}
    public int gazeId(){return entityData.get(GAZE);}
    public int grade(){return entityData.get(GRADE);}
    public int swingSide(){return entityData.get(ARM);}
    private void lookAtPrey(boolean seen){
        entityData.set(GAZE,seen&&prey!=null?prey.getId():-1);
    }
    public Direction side(){return Surface.DIR[entityData.get(SIDE)];}
    public Phase phase(){return PHASES[entityData.get(MOOD)];}
    public BehaviorProfile temperament(){return BehaviorProfile.fromId(entityData.get(TEMPERAMENT));}
    private boolean curious(){return temperament()==BehaviorProfile.CURIOUS;}
    private boolean aggressive(){return temperament()==BehaviorProfile.AGGRESSIVE;}
    /** Latest server-authored segment centers and rotation vectors in the current support frame. */
    BodyPose bodyPose(){
        BodyFrame frame=BodyFrame.of(position(),side(),getYRot(),aim());
        if(!entityData.get(POSE_READY))return BodyPose.rest(frame,body());
        return BodyPose.fromLocal(frame,
            readPose(POSE_TORSO),readPose(POSE_NECK),readPose(POSE_HEAD),
            readPose(POSE_TORSO_ROT),readPose(POSE_NECK_ROT),readPose(POSE_HEAD_ROT),
            readAppendagePoses());
    }

    private Map<AnatomyRegion,BodyPose.MeshPose> readAppendagePoses(){
        CompoundTag tag=entityData.get(POSE_APPENDAGES);
        if(!tag.contains("parts",Tag.TAG_INT_ARRAY))return Map.of();
        int[] data=tag.getIntArray("parts");
        int stride=7,required=2+AnatomyRegion.all().size()*stride;
        if(data.length<required)return Map.of();
        int present=data[0],points=data[1];
        EnumMap<AnatomyRegion,BodyPose.MeshPose> result=new EnumMap<>(AnatomyRegion.class);
        for(int i=0;i<AnatomyRegion.all().size();i++){
            int bit=1<<i;
            if((present&bit)==0)continue;
            AnatomyRegion region=AnatomyRegion.all().get(i);
            int offset=2+i*stride;
            if((points&bit)!=0){
                Vec3 center=new Vec3(data[offset]/4096.0,data[offset+1]/4096.0,data[offset+2]/4096.0);
                org.joml.Quaternionf orientation=new org.joml.Quaternionf(
                    data[offset+3]/16384.0f,data[offset+4]/16384.0f,
                    data[offset+5]/16384.0f,data[offset+6]/16384.0f).normalize();
                result.put(region,BodyPose.MeshPose.point(center,orientation));
            }else{
                Vec3 start=new Vec3(data[offset]/4096.0,data[offset+1]/4096.0,data[offset+2]/4096.0);
                Vec3 end=new Vec3(data[offset+3]/4096.0,data[offset+4]/4096.0,data[offset+5]/4096.0);
                result.put(region,BodyPose.MeshPose.link(start,end));
            }
        }
        return result;
    }

    private void writeAppendagePoses(Map<AnatomyRegion,BodyPose.MeshPose> poses){
        int stride=7;
        int[] data=new int[2+AnatomyRegion.all().size()*stride];
        int present=0,points=0;
        for(int i=0;i<AnatomyRegion.all().size();i++){
            AnatomyRegion region=AnatomyRegion.all().get(i);
            BodyPose.MeshPose mesh=poses.get(region);
            if(mesh==null)continue;
            int bit=1<<i,offset=2+i*stride;
            present|=bit;
            boolean point=mesh.proximalLocal().distanceToSqr(mesh.distalLocal())<1.0e-12;
            if(point){
                points|=bit;
                Vec3 center=mesh.resolvedLocalCenter();
                data[offset]=quantizePose(center.x,4096);
                data[offset+1]=quantizePose(center.y,4096);
                data[offset+2]=quantizePose(center.z,4096);
                org.joml.Quaternionf q=mesh.localOrientation();
                data[offset+3]=quantizePose(q.x,16384);
                data[offset+4]=quantizePose(q.y,16384);
                data[offset+5]=quantizePose(q.z,16384);
                data[offset+6]=quantizePose(q.w,16384);
            }else{
                Vec3 start=mesh.proximalLocal(),end=mesh.distalLocal();
                data[offset]=quantizePose(start.x,4096);
                data[offset+1]=quantizePose(start.y,4096);
                data[offset+2]=quantizePose(start.z,4096);
                data[offset+3]=quantizePose(end.x,4096);
                data[offset+4]=quantizePose(end.y,4096);
                data[offset+5]=quantizePose(end.z,4096);
            }
        }
        data[0]=present;data[1]=points;
        CompoundTag packed=new CompoundTag();
        packed.putIntArray("parts",data);
        if(!packed.equals(entityData.get(POSE_APPENDAGES)))entityData.set(POSE_APPENDAGES,packed);
    }

    private static int quantizePose(double value,double scale){
        if(!Double.isFinite(value))throw new IllegalArgumentException("Non-finite synchronized pose value");
        double scaled=Math.rint(value*scale);
        return (int)Math.max(Integer.MIN_VALUE,Math.min(Integer.MAX_VALUE,scaled));
    }

    private Vec3 readPose(EntityDataAccessor<org.joml.Vector3f> accessor){
        org.joml.Vector3f value=entityData.get(accessor);
        return new Vec3(value.x,value.y,value.z);
    }
    private void writePose(EntityDataAccessor<org.joml.Vector3f> accessor,Vec3 local){
        org.joml.Vector3f old=entityData.get(accessor);
        if(Math.abs(old.x-local.x)>.001||Math.abs(old.y-local.y)>.001||Math.abs(old.z-local.z)>.001)
            entityData.set(accessor,new org.joml.Vector3f((float)local.x,(float)local.y,(float)local.z));
    }
    private BodyPose fitAppendageClearance(BodyPose pose,BodyFrame frame){
        anatomyClearance.prepareFixedRoot(this,position(),frame.rotation());
        EnumMap<AnatomyRegion,BodyPose.MeshPose> fitted=new EnumMap<>(AnatomyRegion.class);
        Quaternionf inverseFrame=new Quaternionf(frame.rotation()).conjugate();

        // Fit each articulated limb as one rigid assembly. Independent bone
        // corrections can move a forearm away from its elbow or a shin away
        // from its knee. A shared translation preserves every solved joint,
        // bone length and distal pad attachment.
        fitAppendageChain(pose,frame,inverseFrame,fitted,
            AnatomyRegion.LEFT_THIGH,AnatomyRegion.LEFT_SHIN,AnatomyRegion.LEFT_FOOT,false);
        fitAppendageChain(pose,frame,inverseFrame,fitted,
            AnatomyRegion.RIGHT_THIGH,AnatomyRegion.RIGHT_SHIN,AnatomyRegion.RIGHT_FOOT,false);
        fitAppendageChain(pose,frame,inverseFrame,fitted,
            AnatomyRegion.LEFT_UPPER_ARM,AnatomyRegion.LEFT_FOREARM,AnatomyRegion.LEFT_PALM,true);
        fitAppendageChain(pose,frame,inverseFrame,fitted,
            AnatomyRegion.RIGHT_UPPER_ARM,AnatomyRegion.RIGHT_FOREARM,AnatomyRegion.RIGHT_PALM,true);
        return pose.withAppendages(fitted);
    }

    private void fitAppendageChain(BodyPose pose,BodyFrame frame,Quaternionf inverseFrame,
                                   EnumMap<AnatomyRegion,BodyPose.MeshPose> fitted,
                                   AnatomyRegion proximalRegion,AnatomyRegion middleRegion,
                                   AnatomyRegion distalRegion,boolean wristFrame){
        BodyPose.MeshPose proximal=pose.appendages().get(proximalRegion);
        BodyPose.MeshPose middle=pose.appendages().get(middleRegion);
        BodyPose.MeshPose distal=pose.appendages().get(distalRegion);
        if(proximal==null||middle==null||distal==null)return;

        Matrix4f proximalMatrix=appendageModelMatrix(proximal,frame,false);
        Matrix4f middleMatrix=appendageModelMatrix(middle,frame,false);
        Matrix4f distalMatrix=appendageModelMatrix(distal,frame,wristFrame);
        AnatomyGeometry.Shape proximalShape=proximalRegion.geometry();
        AnatomyGeometry.Shape middleShape=middleRegion.geometry();
        AnatomyGeometry.Shape distalShape=distalRegion.geometry();

        anatomyClearance.beginRigid();
        anatomyClearance.include(proximalMatrix,
            proximalShape.width(),proximalShape.height(),proximalShape.depth());
        anatomyClearance.include(middleMatrix,
            middleShape.width(),middleShape.height(),middleShape.depth());
        if(wristFrame){
            // Rig stores the palm in its wrist frame: width, depth, height.
            anatomyClearance.include(distalMatrix,
                distalShape.width(),distalShape.depth(),distalShape.height());
        }else{
            anatomyClearance.include(distalMatrix,
                distalShape.width(),distalShape.height(),distalShape.depth());
        }

        // fitRigid receives a carrier for the union bounds. It moves only the
        // carrier; applying its support-frame delta to all three mesh poses
        // keeps the elbow/knee and wrist/ankle exactly connected.
        Matrix4f carrier=new Matrix4f();
        if(anatomyClearance.fitRigid(carrier)){
            org.joml.Vector3f modelShift=new org.joml.Vector3f(
                carrier.m30(),carrier.m31(),carrier.m32());
            inverseFrame.transform(modelShift);
            Vec3 localShift=new Vec3(modelShift.x,modelShift.y,modelShift.z);
            proximal=translateMeshPose(proximal,localShift);
            middle=translateMeshPose(middle,localShift);
            distal=translateMeshPose(distal,localShift);
        }

        fitted.put(proximalRegion,proximal);
        fitted.put(middleRegion,middle);
        fitted.put(distalRegion,distal);
    }

    private static Matrix4f appendageModelMatrix(BodyPose.MeshPose pose,
                                                  BodyFrame frame,boolean wristFrame){
        Vec3 pivot=new Vec3(0,.5,0);
        Vec3 center=BodyPose.rotateAround(pivot,pose.resolvedLocalCenter(),frame.rotation());
        Quaternionf local=pose.localOrientation();
        if(wristFrame)local.rotateX(Mth.HALF_PI);
        Quaternionf model=BodyPose.combineOrientation(frame.rotation(),local);
        return new Matrix4f().rotation(model)
            .setTranslation((float)center.x,(float)center.y,(float)center.z);
    }

    private static BodyPose.MeshPose translateMeshPose(BodyPose.MeshPose pose,Vec3 shift){
        return new BodyPose.MeshPose(
            pose.anchorLocalCenter().add(shift),
            pose.proximalLocal().add(shift),
            pose.distalLocal().add(shift),
            pose.resolvedLocalCenter().add(shift),
            pose.localOrientation());
    }


    private void updateBodyPose(){
        Vec3 current=position();
        Vec3 movement=previousPosePosition==null||current.distanceToSqr(previousPosePosition)>64
            ?Vec3.ZERO:current.subtract(previousPosePosition);
        previousPosePosition=current;
        BodyFrame frame=BodyFrame.of(current,side(),getYRot(),aim());
        Vec3 localMovement=frame.vectorToLocal(movement);
        float relativeHeadYaw=Mth.wrapDegrees(getYHeadRot()-getYRot());
        int supportMask=BodySupport.sample(this,frame);
        BodyPose pose=bodyPoseSimulation.advance(frame,body(),localMovement,
            relativeHeadYaw,getYRot(),action(),supportMask,swingSide());
        pose=fitAppendageClearance(pose,frame);
        writePose(POSE_TORSO,pose.torso().localCenter());
        writePose(POSE_NECK,pose.neck().localCenter());
        writePose(POSE_HEAD,pose.head().localCenter());
        writePose(POSE_TORSO_ROT,pose.torso().localRotation());
        writePose(POSE_NECK_ROT,pose.neck().localRotation());
        writePose(POSE_HEAD_ROT,pose.head().localRotation());
        writeAppendagePoses(pose.appendages());
        if(!entityData.get(POSE_READY))entityData.set(POSE_READY,true);
    }
    public int familiarity(UUID player){return socialMemory.familiarity(player);}
    void rememberPlayerDoor(UUID player,BlockPos pos,long gameTime){
        if(curious())socialMemory.rememberDoor(player,pos,gameTime);
    }
    public String report(){String target=prey!=null?prey.getScoreboardName():wildlifeTarget!=null?wildlifeTarget.getName().getString():"-";return temperament().displayName()+" | "+phase()+(roaming==null?"":action()==FEED?" feeding":" roaming")+" | "+side()+" | height "+getBbHeight()+" | "+target+" | sight lost "+lost+"t | "+searches+" routes | "+visited+" cells";}
    protected EntityDimensions getDefaultDimensions(Pose pose){return SIZE[body()];}
    @Override public float getEyeHeight(Pose pose){return switch(body()){case BENT->1.48f;case LOW->.49f;case LOOM->3.42f;default->2.44f;};}
    Vec3 interpolationTarget(){return hasNetworkTarget?new Vec3(networkTargetX,networkTargetY,networkTargetZ):position();}
    public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key.equals(BODY))refreshDimensions();
    }
    public boolean fudgePositionAfterSizeChange(EntityDimensions old){return false;}
    public boolean isPushable(){return false;}
    public boolean isPushedByFluid(){return false;}
    public boolean causeFallDamage(float distance,float mult,DamageSource source){return false;}
    @Override public AABB getBoundingBoxForCulling(){
        AABB bounds=getBoundingBox().inflate(1.5);
        if(multipartParts!=null)for(PartEntity<?> part:multipartParts)
            bounds=bounds.minmax(part.getBoundingBox());
        return bounds;
    }
    @Override public boolean isPickable(){return false;}
    protected SoundEvent getHurtSound(DamageSource s){
        if(!level().isClientSide&&jump==null&&phase()!=Phase.ROAR)vocal(GROWL);
        return null;
    }
    @Override public boolean hurt(DamageSource source,float amount){
        float before=getHealth();
        boolean accepted=super.hurt(source,amount);
        if(accepted&&!level().isClientSide&&isAlive()&&getHealth()<before&&
            source.getEntity() instanceof ServerPlayer attacker&&valid(attacker)){
            if(curious())socialMemory.threatened(attacker.getUUID(),level().getGameTime());
            if(phase()==Phase.HUNT&&attacker==prey){
                hits=tickCount>hitUntil?1:hits+1;
                hitUntil=tickCount+130;
            }else if(phase()==Phase.STALK||phase()==Phase.STANDOFF||phase()==Phase.RETREAT){
                // A hit identifies the assailant even before the first scan.
                // Only a visible attacker supplies a position to aim at.
                if(attacker!=prey){
                    Vec3 clue=position();
                    Vec3 from=source.getSourcePosition();
                    if(from!=null)clue=clue.add(from.subtract(clue).normalize().scale(3));
                    target(attacker);
                    if(!visible)lastKnown=clue;
                }
                provoked=true;quietUntil=0;
                nextScan=attackerUntil=tickCount+36;
            }
        }
        return accepted;
    }
    protected SoundEvent getDeathSound(){return Vorax.DEATH.get();}
    protected void playStepSound(BlockPos p,BlockState b){}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.EVENTS;}
    public void checkDespawn(){if(level().getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL)discard();}
    public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putBoolean("EncounterSpawn",encounterSpawn);tag.putInt("MawAge",tickCount);tag.putInt("MawPhase",phase().ordinal());
        tag.putInt("MawTemperament",temperament().id());socialMemory.save(tag);
        tag.putInt("MawTime",phaseAge);tag.putInt("Watch",watchFor);
        tag.putBoolean("Feinted",feinted);tag.putInt("Stares",stares);
        if(lastKnown!=null)tag.putLong("Trail",BlockPos.containing(lastKnown).asLong());
    }
    public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        entityData.set(TEMPERAMENT,BehaviorProfile.fromId(tag.contains("MawTemperament")?tag.getInt("MawTemperament"):BehaviorProfile.ORDINARY.id()).id());
        socialMemory.load(tag);
        encounterSpawn=tag.contains("EncounterSpawn")?tag.getBoolean("EncounterSpawn"):tag.contains("Trail");
        var power=getAttribute(Attributes.ATTACK_DAMAGE);
        if(power!=null&&power.getBaseValue()==6)power.setBaseValue(Vorax.DAMAGE);
        tickCount=Mth.clamp(tag.getInt("MawAge"),0,6000);
        // A reload invalidates the mutual gaze and the pre-checked escape path.
        int saved=tag.getInt("MawPhase");
        boolean stare=saved==Phase.STANDOFF.ordinal(),retreat=saved==Phase.RETREAT.ordinal();
        entityData.set(MOOD,stare?Phase.STALK.ordinal():retreat?Phase.FLEE.ordinal():Mth.clamp(saved,0,4));
        phaseAge=stare||retreat?0:tag.getInt("MawTime");watchFor=tag.getInt("Watch");
        feinted=tag.getBoolean("Feinted");stares=tag.getInt("Stares");
        if(tag.contains("Trail"))lastKnown=Vec3.atBottomCenterOf(BlockPos.of(tag.getLong("Trail")));
        if(!level().isClientSide)fit(Vec3.ZERO,Direction.DOWN);
    }
    void prepare(ServerPlayer p){
        encounterSpawn=true;
        entityData.set(TEMPERAMENT,BehaviorProfile.roll(random,Vorax.CURIOUS_WEIGHT.get(),
            Vorax.ORDINARY_WEIGHT.get(),Vorax.AGGRESSIVE_WEIGHT.get()).id());
        target(p);
        double wait=Vorax.WATCH.get()+random.nextInt(13);
        if(curious())wait*=1.6;
        else if(aggressive())wait*=.52;
        watchFor=Math.max(40,(int)(wait*20));
        fit(Vec3.ZERO,Direction.DOWN);face(lastKnown);
    }
    private void target(ServerPlayer p){
        clearWildlifeTarget();
        if(roaming!=null)endRoam();
        if(phase()==Phase.STANDOFF||phase()==Phase.RETREAT)stage(Phase.STALK);
        tuckAway();lastCorner=null;nextCover=0;
        openingTicks=observing=attackerUntil=0;
        eyeTicks=lookAway=creepUntil=hits=0;provoked=false;orbit=random.nextBoolean()?1:-1;
        aggressiveFlanking=false;aggressiveFlankDeadline=aggressiveFreezeUntil=0;
        aggressiveFlankCooldown=0;
        closeTicks=stationary=lastStrike=0;anchor=null;prey=p;
        // Stalking is private. Register aggression with other mods only on pursuit.
        visible=see(p);lookAtPrey(visible);
        if(phase()==Phase.HUNT||phase()==Phase.BANK)setTarget(visible&&!waitingForSight?p:null);
        // The encounter points us at a patch of cave, not the hidden player's position.
        lastKnown=visible?p.position():Vec3.atBottomCenterOf(p.blockPosition().offset(random.nextInt(7)-3,0,random.nextInt(7)-3));
        drift=Vec3.ZERO;lost=0;noPrey=0;exit=null;nextLock=checkExit=breachUntil=openedUntil=0;
        nextChoice=nextPlan=unreachable=patience=dryTicks=0;goal=ambush=null;
        hasSeen=visible;closing=detourConsidered=false;lastEvidence=tickCount;clearPath();stopMining();
        heardAt=scentAt=-1;attention=null;nextSense=tickCount+26;
        if(action()==SNIFF||action()==LISTEN)act(IDLE,0);
    }
    private void stage(Phase phase){
        if(phase()==phase)return;
        if(phase!=Phase.STALK){
            aggressiveFlanking=false;
            aggressiveFlankDeadline=0;
            aggressiveFreezeUntil=0;
        }
        if(phase!=Phase.FLEE)gentleEscape=false;
        if(phase!=Phase.HUNT)openedUntil=0;
        closing=false;
        if(roaming!=null)endRoam();
        if(phase!=Phase.STANDOFF)tuckAway();
        entityData.set(MOOD,phase.ordinal());phaseAge=0;nextChoice=nextPlan=styleUntil=0;
        goal=ambush=null;clearPath();stopMining();cling=false;
        eyeTicks=lookAway=creepUntil=openingTicks=0;
        provoked=false;
        if(phase!=Phase.HUNT&&phase!=Phase.BANK&&getTarget()!=null)setTarget(null);
        if(phase==Phase.RETREAT)lookAtPrey(false);
        if(phase==Phase.ROAR||phase==Phase.FLEE&&!gentleEscape)act(ROARING,21);
        else if(phase==Phase.FLEE)act(IDLE,0);
        else if(action()==SNIFF||action()==LISTEN)act(IDLE,0);
        if(phase==Phase.ROAR){
            waitingForSight=false;
            // Most charges start on the long, ragged hunting call. Short
            // challenges hand off to it as soon as that recording finishes.
            vocal(switch(random.nextInt(5)){case 0->SCREAM;case 1->ROAR_CUE;default->CHASE;});
        }
        if(phase==Phase.FLEE){hiddenTicks=0;lookAtPrey(false);if(!gentleEscape)vocal(ANGER);held=null;setTarget(null);}
        if(phase==Phase.HUNT){
            if(prey!=null&&getTarget()!=prey&&see(prey)&&!waitingForSight)setTarget(prey);
            attackAt=Math.max(attackAt,tickCount+5);lost=0;
        }
    }
    private void act(int id,int length){
        if(id!=COIL&&id!=LEAP&&id!=LAND&&fangTime()!=0)entityData.set(FANG_TIME,0);
        if(id!=HOLD&&id!=BITE&&captive()!=-1)entityData.set(CAPTIVE,-1);
        entityData.set(ACT,id);actionUntil=tickCount+length;
    }
    private void face(Vec3 point){
        Vec3 d=point.subtract(position());
        if(d.horizontalDistanceSqr()<.001)return;
        float a=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        float delta=Mth.wrapDegrees(a-getYRot());
        float speed=phase()==Phase.STALK?13f:26f;
        setYRot(getYRot()+Mth.clamp(delta*.52f,-speed,speed));
        setYHeadRot(Mth.approachDegrees(getYHeadRot(),a,33f));
        yBodyRot=Mth.approachDegrees(yBodyRot,getYRot(),14f);
    }
    private VisionModel.Zone visionZone(Vec3 target){
        BodyFrame frame=BodyFrame.of(position(),side(),getYRot(),aim());
        return VisionModel.zone(getEyePosition(),frame,
            Mth.wrapDegrees(getYHeadRot()-getYRot()),target);
    }

    private boolean see(ServerPlayer p){
        return recognizes(p,Awareness.alert(this,p));
    }
    private boolean recognizes(ServerPlayer p,double alert){
        double d=distanceToSqr(p);
        VisionModel.Zone zone=visionZone(p.position());
        double visualLimit=zone==VisionModel.Zone.PRIMARY?32*32:18*18;
        int id=p.getId();
        // Visual recognition always needs a clear voxel ray. Hearing never
        // enters this method and therefore cannot grant wall-penetrating sight.
        if(zone==VisionModel.Zone.OUTSIDE||d>visualLimit||!sightLine(p)){
            exposure.remove(id);
            return false;
        }
        boolean primary=zone==VisionModel.Zone.PRIMARY;
        boolean following=p==prey&&hasSeen&&phase()==Phase.HUNT&&lost<60;
        double sensitivity=aggressive()?.72:1.0;
        boolean immediate=primary&&((p==prey&&tickCount<attackerUntil)||(p.isInvisible()?d<=4:
            p.isCrouching()?d<=9||alert>=(following?45:75)*sensitivity:
            alert>=(following?16:p.isSprinting()?32:75)*sensitivity||
            d<=(following?32*32:p.isSprinting()?22*22:3.5*3.5)/sensitivity));
        // Peripheral recognition is slower than direct forward vision.
        boolean exposed=!p.isInvisible()&&!p.isCrouching()&&d<=visualLimit;
        if(!(immediate||exposed))return false;
        if(immediate)return true;
        Exposure e=exposure.computeIfAbsent(id,k->new Exposure());
        if(e.last==0||tickCount-e.last>15)e.first=tickCount;
        e.last=tickCount;
        int required=d<=8*8?12:d<=16*16?20:32;
        if(!primary)required+=24;
        if(aggressive())required=Math.max(5,required*2/3);
        return tickCount-e.first>=required;
    }
    private boolean sightLine(ServerPlayer p){
        if(corner!=null&&exposeAt>0)return Encounter.clear(level(),watchEyes(),p.getEyePosition(),this);
        return Encounter.clear(level(),getEyePosition(),p.getEyePosition(),this)||
            Encounter.clear(level(),getEyePosition(),p.position().add(0,.28,0),this)||
            getEyeHeight()>1.5&&Encounter.clear(level(),position().add(0,1.32,0),p.position().add(0,p.getEyeHeight()*.65,0),this);
    }
    private boolean audible(Encounter.Noise sound){
        if(sound==null||level().getGameTime()-sound.time()>24)return false;
        double d=position().distanceToSqr(sound.point()),r=sound.range();
        return d<=r*r&&(Encounter.clear(level(),getEyePosition(),sound.point(),this)||
            sound.reaches((ServerLevel)level(),BlockPos.containing(getEyePosition())));
    }
    private boolean listenFor(Encounter.Noise sound){
        if(sound==null||sound.time()<=heardAt||!audible(sound))return false;
        heardAt=sound.time();
        Vec3 delta=sound.point().subtract(position());
        double yaw=Math.toRadians(getYRot());
        entityData.set(EAR,delta.x*Math.cos(yaw)+delta.z*Math.sin(yaw)<0?-1:1);
        // Follow the actual contact cell. Rounding a footfall into the wall
        // beside it is enough to lose a whole one-wide bend.
        attention=sound.point();
        if(!visible){
            lastKnown=attention;drift=Vec3.ZERO;exit=null;checkExit=tickCount+38;
            lastEvidence=tickCount;
            if(phase()==Phase.HUNT){
                if(action()==LISTEN||action()==SNIFF)act(IDLE,0);
                nextSense=tickCount+38;
                return true;
            }
        }
        act(LISTEN,26);nextSense=tickCount+74+random.nextInt(44);
        return true;
    }
    @Override public void tick(){
        super.tick();
        if(isAlive()){
            if(!level().isClientSide)updateBodyPose();
            updateMultipartParts();
        }
        if(!level().isClientSide&&isAlive()&&action()==SNIFF){
            int remaining=actionUntil-tickCount;
            if(remaining==BREATH_TICKS||remaining==2*BREATH_TICKS)vocal(SNIFF_CUE);
        }
    }
    private void updateSocialMemory(ServerLevel level){
        if(!curious()||tickCount%20!=0)return;
        for(ServerPlayer player:level.players()){
            if(!player.isAlive()||player.isSpectator()||distanceToSqr(player)>14*14)continue;
            boolean clear=Encounter.clear(level,getEyePosition(),player.getEyePosition(),this)||
                Encounter.clear(level,getEyePosition(),player.position().add(0,.28,0),this);
            if(!clear)continue;
            boolean calm=!player.isSprinting()&&player.getDeltaMovement().horizontalDistanceSqr()<.055&&!player.isBlocking();
            socialMemory.observe(player,level.getGameTime(),calm);
        }
    }
    private int memoryTicks(){
        int base=20*Vorax.MEMORY.get();
        if(aggressive())return base+base/2;
        if(curious())return prey!=null&&socialMemory.familiar(prey.getUUID())?base*2:base+base/2;
        return base;
    }
    private boolean startledByApproach(double gap){
        if(tickCount<nextStartle||prey==null||gap>8.5||!prey.isSprinting())return false;
        Vec3 toward=position().subtract(prey.position()).multiply(1,0,1).normalize();
        Vec3 movement=prey.getDeltaMovement().multiply(1,0,1);
        return movement.horizontalDistanceSqr()>.04&&movement.dot(toward)>.12;
    }
    private boolean investigateFamiliarDoor(ServerLevel level){
        if(!mobGriefing(level)||prey==null||lastKnown==null||
            !BehaviorRules.mayInvestigateRememberedDoor(socialMemory.familiar(prey.getUUID()),
                lastEvidence>0,tickCount-lastEvidence,memoryTicks()))return false;
        // A remembered wooden door may be investigated from the last confirmed
        // footprint. Do not raycast toward a currently hidden player's live position.
        Vec3 target=visible?prey.position():lastKnown;
        Vec3 from=position().add(0,.43,0);
        Vec3 to=target.add(0,Math.min(.95,visible?prey.getBbHeight()*.55:.9),0);
        if(from.distanceToSqr(to)<.04)return false;
        BlockHitResult hit=level.clip(new ClipContext(from,to,
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        if(hit.getType()!=HitResult.Type.BLOCK||hit.getLocation().distanceTo(from)>1.65)return false;
        BlockPos pos=doorBase(level,hit.getBlockPos());
        BlockState state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof DoorBlock)||!state.is(BlockTags.WOODEN_DOORS)||
            state.getValue(DoorBlock.OPEN)||!socialMemory.knowsDoor(prey.getUUID(),pos))return false;

        // Commit only to the remembered door directly between the creature and its familiar player.
        goal=BlockPos.containing(target);
        clearPath();connected=false;
        return mine(level);
    }
    private boolean investigatePlayer(ServerLevel level,double gap){
        if(!curious()||!visible||prey==null||provoked||gap>(socialMemory.bonded(prey.getUUID())?22:14.5))return false;
        if(gap<=3.2){
            clearPath();goal=null;face(prey.getEyePosition());lookAtPrey(true);
            if(action()==LISTEN||action()==SNIFF)act(IDLE,0);
            if(tickCount>=nextCuriosityVoice&&tickCount>=voiceBusy){
                nextCuriosityVoice=tickCount+95+random.nextInt(95);
                murmur(MUTTER,92);
            }
            return true;
        }
        if(tickCount>=nextCuriosityChoice||goal==null||
            Vec3.atBottomCenterOf(goal).distanceTo(prey.position())>8.5){
            Surface graph=new Surface(level);
            BlockPos pick=null;Surface.Route pickedRoute=null;
            double best=Double.POSITIVE_INFINITY;
            int known=socialMemory.familiarity(prey.getUUID());
            double preferred=socialMemory.bonded(prey.getUUID())?2.8:known>=35?3.7:4.4;
            for(int i=0;i<10;i++){
                double angle=i*2.399963+random.nextDouble()*.16;
                double radius=preferred+(i%3-1)*.55;
                BlockPos candidate=graph.nearFloor(BlockPos.containing(prey.position().add(
                    Math.cos(angle)*radius,0,Math.sin(angle)*radius)),2);
                if(candidate==null||level.canSeeSky(candidate))continue;
                Vec3 eye=Vec3.atBottomCenterOf(candidate).add(0,1.35,0);
                if(!Encounter.clear(level,eye,prey.getEyePosition(),this))continue;
                Surface.Route route=graph.find(blockPosition(),candidate,false,Math.min(128,Vorax.BUDGET.get()));
                searches++;visited+=route.expanded();
                if(!route.reached()||route.steps().size()>18)continue;
                double distance=Vec3.atBottomCenterOf(candidate).distanceTo(prey.position());
                double score=route.steps().size()+Math.abs(distance-preferred)*2.0+
                    (known>=75?-.8:0)+random.nextDouble()*.35;
                if(score<best){best=score;pick=candidate;pickedRoute=route;}
            }
            if(pick!=null&&pickedRoute!=null){
                clearPath();goal=planned=pick;path=pickedRoute.steps();connected=true;unreachable=0;
                nextPlan=tickCount+12;nextCuriosityChoice=tickCount+52+random.nextInt(30);
            }else nextCuriosityChoice=tickCount+30;
        }
        if(goal!=null&&position().distanceToSqr(Vec3.atBottomCenterOf(goal))>.13){
            walk(.145);
            if(intent.lengthSqr()<.0001)face(prey.getEyePosition());
        }else{
            goal=null;clearPath();face(prey.getEyePosition());
        }
        lookAtPrey(true);
        return true;
    }
    private boolean glassBreach(ServerLevel level){
        if(glassPlan!=null){
            if(!mobGriefing(level)||glassIndex<0||glassIndex>=glassPlan.blocks().size()){
                stopMining();nextGlassBreach=tickCount+20;return false;
            }
            BlockPos current=glassPlan.blocks().get(glassIndex);
            BlockState state=level.getBlockState(current);
            if(!state.is(GlassBreaching.BREACHABLE_GLASS)||state.hasBlockEntity()||
                !state.getFluidState().isEmpty()||state.getDestroySpeed(level,current)<0||
                !state.canEntityDestroy(level,current,this)){
                stopMining();nextGlassBreach=tickCount+20;return false;
            }
            block=current.immutable();barricade=state;
            Direction face=glassPlan.direction().getOpposite();
            Vec3 contact=Vec3.atCenterOf(current).relative(face,.5);
            entityData.set(PLUG,current);
            entityData.set(CONTACT,contact.subtract(position()).toVector3f());
            face(Vec3.atCenterOf(current));

            if(tickCount>=glassNextHit){
                if(!GlassBreaching.destroyOne(this,level,current)){
                    stopMining();nextGlassBreach=tickCount+20;return false;
                }
                glassIndex++;
                if(glassIndex>=glassPlan.blocks().size()){
                    GlassBreaching.Plan completed=glassPlan;
                    if(!GlassBreaching.exitClear(this,level,completed)){
                        stopMining();nextGlassBreach=tickCount+20;
                        clearPath();nextPlan=tickCount;
                        return true;
                    }
                    stopMining();clearPath();nextGlassBreach=tickCount+18;
                    breachUntil=tickCount+20;
                    if(completed.direction().getAxis().isHorizontal()){
                        breachOut=completed.direction();openedUntil=tickCount+140;
                    }else{
                        breachOut=null;openedUntil=0;
                    }
                    breachSettle=0;ambush=null;cling=false;
                    nextCry=Math.max(nextCry,tickCount+28);
                    act(POUND,8);vocal(SNARL);
                    return true;
                }
                block=null;barricade=null;
                glassNextHit=tickCount+BEAT;
                act(IDLE,0);
                return true;
            }
            if(glassNextHit-tickCount==DRAW){
                entityData.set(STRIKE_TICK,(int)level.getGameTime()+DRAW);
                act(POUND,20);
            }
            return true;
        }
        if(!mobGriefing(level)||goal==null||block!=null||tickCount<nextGlassBreach)return false;
        GlassBreaching.Plan plan=GlassBreaching.plan(this,level,goal);
        if(plan==null||plan.blocks().isEmpty())return false;
        glassPlan=plan;glassIndex=0;block=plan.blocks().get(0).immutable();
        clearPath();connected=false;
        barricade=level.getBlockState(block);glassNextHit=tickCount+DRAW;
        Direction face=plan.direction().getOpposite();
        Vec3 contact=Vec3.atCenterOf(block).relative(face,.5);
        entityData.set(PLUG,block);
        entityData.set(CONTACT,contact.subtract(position()).toVector3f());
        entityData.set(STRIKE_TICK,(int)level.getGameTime()+DRAW);
        face(Vec3.atCenterOf(block));act(POUND,20);
        return true;
    }

    private boolean followPrint(Encounter.Trail trail){
        var it=trail.marks.descendingIterator();
        while(it.hasNext()){
            var mark=it.next();
            if(mark.time()<=Math.max(scentAt,heardAt)||level().getGameTime()-mark.time()>160)break;
            if(position().distanceToSqr(mark.point())>36||
                !Encounter.clear(level(),position().add(0,.26,0),mark.point().add(0,.26,0),this))continue;
            attention=lastKnown=mark.point();drift=Vec3.ZERO;scentAt=mark.time();
            lastEvidence=tickCount;exit=null;checkExit=tickCount+18;clearPath();
            return true;
        }
        return false;
    }
    private void sniff(Encounter.Trail trail){
        attention=null;
        if(trail!=null&&!visible)followPrint(trail);
        vocal(SNIFF_CUE);
        act(SNIFF,3*BREATH_TICKS);nextSense=tickCount+95+random.nextInt(56);
    }
    private boolean sense(ServerLevel l){
        if(tickCount>=nextSense&&action()==IDLE){
            var trails=Encounter.of(l).trails;
            var trail=trails.get(prey.getUUID());
            if(!listenFor(trail==null?null:trail.sound)){
                if(!visible){
                    for(var entry:trails.entrySet()){
                        if(entry.getValue()==trail)continue;
                        if(listenFor(entry.getValue().sound))return true;
                    }
                }
                if(tickCount>=voiceBusy)sniff(trail);
                else nextSense=Math.min(voiceBusy,tickCount+6);
            }
        }
        if(action()!=LISTEN&&action()!=SNIFF)return false;
        if(attention!=null)face(attention);
        else face(lastKnown);
        return true;
    }
    private boolean valid(ServerPlayer p){
        return p!=null&&p.level()==level()&&Encounter.eligible(p)&&distanceToSqr(p)<82*82;
    }
    private void scan(ServerLevel l){
        nextScan=tickCount+14;
        if(!exposure.isEmpty())exposure.values().removeIf(e->tickCount-e.last>15);
        choose(l,l.players());
    }
    private void choose(ServerLevel l,List<ServerPlayer> candidates){
        var shortlist=new ArrayList<ServerPlayer>();
        var sounds=new HashMap<ServerPlayer,Encounter.Noise>();
        var evidencePoints=new HashMap<ServerPlayer,Vec3>();
        var visibleEvidence=new HashMap<ServerPlayer,Boolean>();
        Encounter encounter=Encounter.of(l);

        for(ServerPlayer player:candidates)if(valid(player)){
            // Recognition is stateful because peripheral exposure accumulates.
            // Evaluate it once per candidate and reuse the exact result below.
            boolean sight=see(player);
            Encounter.Noise sound=null;
            if(!sight){
                Encounter.Trail trail=encounter.trails.get(player.getUUID());
                if(trail!=null&&audible(trail.sound))sound=trail.sound;
                if(player!=prey&&sound==null)continue;
            }

            Vec3 remembered=player==prey?lastKnown:null;
            Vec3 point=BehaviorRules.perceivedEvidencePoint(
                sight,player.position(),remembered,sound==null?null:sound.point());
            if(point==null)continue;
            shortlist.add(player);
            evidencePoints.put(player,point);
            visibleEvidence.put(player,sight);
            if(sound!=null)sounds.put(player,sound);
        }

        // Rank by what was actually perceived. A noisy target behind a wall
        // is scored at its sound source, never at its hidden current position.
        shortlist.sort(Comparator.comparingDouble(
            player->position().distanceToSqr(evidencePoints.get(player))));
        if(shortlist.size()>3)shortlist.subList(3,shortlist.size()).clear();

        if(valid(prey)&&!shortlist.contains(prey)&&lastKnown!=null){
            shortlist.add(prey);
            evidencePoints.put(prey,lastKnown);
            visibleEvidence.put(prey,false);
        }
        if(shortlist.size()==1&&shortlist.get(0)==prey)return;

        ServerPlayer pick=null;
        double best=Double.POSITIVE_INFINITY;
        Surface surface=new Surface(l);
        for(ServerPlayer player:shortlist){
            boolean sight=visibleEvidence.getOrDefault(player,false);
            Vec3 evidence=evidencePoints.get(player);
            if(evidence==null)continue;
            double range=position().distanceTo(evidence);
            boolean wet=sight&&player.isInWater();
            double score=range+(sight?0:9)+(wet?19:0)-(player==prey?4:0);
            if(shortlist.size()>1&&!wet){
                Surface.Route route=surface.find(
                    blockPosition(),BlockPos.containing(evidence),false,64);
                score+=route.reached()?Math.max(0,route.cost()-range):13;
                visited+=route.expanded();
                searches++;
            }
            if(player==prey)score+=Math.min(12,unreachable*2);
            if(score<best){best=score;pick=player;}
        }
        if(pick!=null&&pick!=prey){
            target(pick);
            if(!visibleEvidence.getOrDefault(pick,false))listenFor(sounds.get(pick));
        }
    }
    private boolean natural(){return encounterSpawn&&!isPersistenceRequired()&&!hasCustomName();}
    private boolean observed(ServerLevel level){
        for(ServerPlayer p:level.players()){
            if(!p.isAlive()||p.isSpectator()||distanceToSqr(p)>96*96)continue;
            if(distanceToSqr(p)<16||Encounter.clear(level,p.getEyePosition(),getEyePosition(),p)||
                Encounter.clear(level,p.getEyePosition(),getBoundingBox().getCenter(),p)||
                Encounter.clear(level,p.getEyePosition(),position().add(0,.22,0),p))return true;
        }
        return false;
    }
    private void waitForPrey(){
        clearWildlifeTarget();
        stage(Phase.STALK);clearPath();stopMining();cancelEntry();setTarget(null);
        prey=null;lastKnown=null;goal=ambush=null;hasSeen=visible=waitingForSight=false;
        aggressiveFlanking=false;aggressiveFlankDeadline=aggressiveFlankCooldown=aggressiveFreezeUntil=0;
        act(IDLE,0);phaseAge=noPrey=lost=watchFor=0;
        nextIdleWander=tickCount+20;
        nextIdleSense=tickCount+25+random.nextInt(35);
        idleClue=null;
    }

    /**
     * Listen to recent cave events without assigning their source as a combat target.
     * The next waypoint is biased toward the approximate clue, never the source entity.
     */
    private boolean idleSense(ServerLevel level){
        if(tickCount<nextIdleSense||action()!=IDLE)return false;
        Encounter state=Encounter.of(level);
        long now=level.getGameTime();
        List<Encounter.Noise> sounds=new ArrayList<>();
        for(Encounter.Trail trail:state.trails.values()){
            Encounter.Noise sound=trail.sound;
            if(sound==null||!BehaviorRules.freshEvidence(sound.time(),heardAt,now,24))continue;
            double range=sound.range();
            if(position().distanceToSqr(sound.point())<=range*range&&sounds.size()<64)sounds.add(sound);
        }
        sounds.sort((a,b)->Long.compare(b.time(),a.time()));
        for(int i=0;i<Math.min(4,sounds.size());i++){
            if(!listenFor(sounds.get(i)))continue;
            idleClue=attention;
            idleClueUntil=tickCount+130;
            if(attention!=null)face(attention);
            nextIdleWander=Math.max(nextIdleWander,tickCount+27);
            nextIdleSense=tickCount+62+random.nextInt(44);
            return true;
        }

        if(sniffAmbientScent(level,state,now))return true;

        // With no recent clue, perform a short sensory pause before choosing another route.
        double angle=random.nextDouble()*Math.PI*2;
        Vec3 focus=position().add(Math.sin(angle)*3,.12,Math.cos(angle)*3);
        attention=focus;
        entityData.set(EAR,random.nextBoolean()?-1:1);
        face(focus);
        if(random.nextInt(3)==0)sniff(null);
        else act(LISTEN,26);
        nextIdleSense=tickCount+68+random.nextInt(59);
        nextIdleWander=Math.max(nextIdleWander,tickCount+22);
        return true;
    }

    /**
     * Follow only fresh scent records connected to the Hunter by a traversable cave route.
     * This yields an approximate investigation point; it never resolves a player entity.
     */
    private boolean sniffAmbientScent(ServerLevel level,Encounter state,long now){
        long consumed=Math.max(scentAt,heardAt);
        Surface graph=null;
        Encounter.Scent newest=null;
        int routeChecks=0,examined=0;
        for(Encounter.Trail trail:state.trails.values()){
            var marks=trail.marks.descendingIterator();
            while(marks.hasNext()&&routeChecks<6&&examined<12){
                Encounter.Scent mark=marks.next();
                examined++;
                if(!BehaviorRules.freshEvidence(mark.time(),consumed,now,160))break;
                if(position().distanceToSqr(mark.point())>8*8)continue;
                if(graph==null)graph=new Surface(level);
                BlockPos destination=graph.nearFloor(BlockPos.containing(mark.point()),1);
                if(destination==null)continue;
                Surface.Route route=graph.find(blockPosition(),destination,false,Math.min(64,Vorax.BUDGET.get()));
                routeChecks++;searches++;visited+=route.expanded();
                if(!route.reached()||route.cost()>10)continue;
                if(newest==null||mark.time()>newest.time())newest=mark;
                break;
            }
        }
        if(newest==null)return false;
        scentAt=newest.time();
        attention=lastKnown=newest.point();
        drift=Vec3.ZERO;lastEvidence=tickCount;exit=null;checkExit=tickCount+32;
        idleClue=newest.point();idleClueUntil=tickCount+140;
        Vec3 delta=attention.subtract(position());
        double yaw=Math.toRadians(getYRot());
        entityData.set(EAR,delta.x*Math.cos(yaw)+delta.z*Math.sin(yaw)<0?-1:1);
        face(attention);
        sniff(null);
        nextIdleSense=tickCount+100+random.nextInt(55);
        nextIdleWander=Math.max(nextIdleWander,tickCount+48);
        return true;
    }

    private void clearWildlifeTarget(){
        if(wildlifeTarget!=null&&entityData.get(GAZE)==wildlifeTarget.getId())entityData.set(GAZE,-1);
        if(wildlifeStrikeTarget!=null&&action()==SNAP)act(IDLE,0);
        wildlifeTarget=wildlifeStrikeTarget=null;
        wildlifeLastKnown=wildlifeCommitment=null;
        wildlifeLost=wildlifeHitAt=wildlifeObserveUntil=0;
        wildlifeNextAttack=tickCount+18;
        if(prey==null){goal=null;clearPath();}
    }

    private boolean seesWildlife(LivingEntity candidate){
        double distance=distanceToSqr(candidate);
        VisionModel.Zone zone=visionZone(candidate.position());
        double limit=zone==VisionModel.Zone.PRIMARY?28*28:16*16;
        boolean clear=Encounter.clear(level(),getEyePosition(),candidate.getEyePosition(),this)||
            Encounter.clear(level(),getEyePosition(),candidate.position().add(0,.28,0),this);
        if(zone==VisionModel.Zone.OUTSIDE||distance>limit||!clear){
            exposure.remove(candidate.getId());
            return false;
        }
        boolean primary=zone==VisionModel.Zone.PRIMARY;
        if(primary&&(distance<=9*9||candidate.getDeltaMovement().horizontalDistanceSqr()>.012))
            return true;
        Exposure seen=exposure.computeIfAbsent(candidate.getId(),key->new Exposure());
        if(seen.last==0||tickCount-seen.last>12)seen.first=tickCount;
        seen.last=tickCount;
        int required=distance<=14*14?8:distance<=22*22?14:22;
        if(!primary)required+=16;
        if(aggressive())required=Math.max(5,required*2/3);
        if(curious())required+=4;
        return tickCount-seen.first>=required;
    }

    private boolean acquireWildlife(ServerLevel level){
        if(tickCount<nextWildlifeScan||(action()!=IDLE&&action()!=LISTEN&&action()!=SNIFF))return false;
        nextWildlifeScan=tickCount+8;
        List<LivingEntity> candidates=level.getEntitiesOfClass(LivingEntity.class,
            getBoundingBox().inflate(28,8,28),candidate->WildlifePrey.eligible(this,candidate));
        candidates.sort(Comparator.comparingDouble(this::distanceToSqr));
        if(candidates.size()>6)candidates.subList(6,candidates.size()).clear();
        if(candidates.isEmpty())return false;

        Surface graph=new Surface(level);
        LivingEntity selected=null;
        BlockPos selectedFloor=null;
        double best=Double.POSITIVE_INFINITY;
        int routeChecks=0;
        for(LivingEntity candidate:candidates){
            if(!seesWildlife(candidate))continue;
            BlockPos floor=graph.nearFloor(BlockPos.containing(candidate.position()),2);
            if(floor==null)continue;
            Surface.Route route=graph.find(blockPosition(),floor,false,Math.min(96,Vorax.BUDGET.get()));
            routeChecks++;searches++;visited+=route.expanded();
            if(!route.reached()||route.steps().size()>30)continue;
            double distance=Math.sqrt(distanceToSqr(candidate));
            double score=route.cost()+distance*.42+
                level.getBrightness(LightLayer.BLOCK,candidate.blockPosition())*.24;
            if(candidate instanceof Villager)score-=.35;
            if(candidate instanceof Cow||candidate instanceof Sheep)score-=.15;
            if(score<best){best=score;selected=candidate;selectedFloor=floor;}
            if(routeChecks>=4)break;
        }
        if(selected==null)return false;

        if(action()==LISTEN||action()==SNIFF)act(IDLE,0);
        wildlifeTarget=selected;
        wildlifeLastKnown=selected.position();
        wildlifeLost=0;
        wildlifeObserveUntil=curious()?tickCount+105+random.nextInt(56):0;
        entityData.set(GAZE,selected.getId());
        goal=selectedFloor.immutable();
        ambush=null;cling=false;clearPath();nextPlan=0;
        return true;
    }

    private boolean wildlifeInBiteReach(LivingEntity target){
        Vec3 delta=target.position().subtract(position());
        double height=Math.max(1.2,target.getBbHeight()*.5+.45);
        return delta.horizontalDistanceSqr()<=2.05*2.05&&Math.abs(delta.y)<=height&&
            Encounter.clear(level(),getEyePosition(),target.getEyePosition(),this);
    }

    private boolean approachWildlife(ServerLevel level,double speed,double stopDistance){
        if(wildlifeLastKnown==null)return false;
        if(position().subtract(wildlifeLastKnown).horizontalDistance()<=stopDistance){
            goal=null;clearPath();face(wildlifeLastKnown);
            return true;
        }
        Surface graph=new Surface(level);
        BlockPos destination=graph.nearFloor(BlockPos.containing(wildlifeLastKnown),2);
        if(destination==null)return false;
        if(goal==null||!goal.equals(destination)){
            clearPath();goal=destination.immutable();nextPlan=0;
        }
        face(wildlifeLastKnown);
        walk(speed);
        return true;
    }

    private boolean wildlifeStep(ServerLevel level){
        if(wildlifeStrikeTarget!=null)return true;
        if(wildlifeTarget==null){
            if(!BehaviorRules.mayAcquireWildlife(prey!=null)||!acquireWildlife(level))return false;
        }
        LivingEntity target=wildlifeTarget;
        if(!WildlifePrey.eligible(this,target)){
            clearWildlifeTarget();
            nextWildlifeScan=tickCount+28;
            return false;
        }

        boolean seen=seesWildlife(target);
        if(seen){
            wildlifeLastKnown=target.position();
            wildlifeLost=0;
        }else{
            wildlifeLost++;
            if(wildlifeLastKnown!=null)face(wildlifeLastKnown);
        }
        if(wildlifeLost>42){
            clearWildlifeTarget();
            nextWildlifeScan=tickCount+34;
            return false;
        }
        if(seen)entityData.set(GAZE,target.getId());
        else if(entityData.get(GAZE)==target.getId())entityData.set(GAZE,-1);

        if(curious()){
            if(tickCount>=wildlifeObserveUntil){
                clearWildlifeTarget();
                nextWildlifeScan=tickCount+130;
                return false;
            }
            if(seen&&position().subtract(target.position()).horizontalDistance()<=4.25){
                goal=null;clearPath();face(target.getEyePosition());
                if(action()==IDLE&&tickCount>=nextIdleSense){act(LISTEN,22);nextIdleSense=tickCount+36;}
                return true;
            }
            if(!approachWildlife(level,.125,.4)){
                clearWildlifeTarget();nextWildlifeScan=tickCount+30;return false;
            }
            return true;
        }

        if(seen&&wildlifeInBiteReach(target)&&action()==IDLE&&tickCount>=wildlifeNextAttack&&stable()){
            goal=null;clearPath();
            wildlifeStrikeTarget=target;
            wildlifeCommitment=target.position();
            wildlifeHitAt=tickCount+BITE_CONTACT;
            entityData.set(STRIKE_TICK,(int)level.getGameTime()+BITE_CONTACT);
            act(SNAP,SNAP_TIME);
            face(target.position());
            return true;
        }

        double stop=seen?1.45:.35;
        double speed=aggressive()?.36:.265;
        if(!approachWildlife(level,speed,stop)){
            clearWildlifeTarget();nextWildlifeScan=tickCount+30;return false;
        }
        return true;
    }

    private void advanceWildlifeBite(){
        LivingEntity target=wildlifeStrikeTarget;
        if(target==null||target!=wildlifeTarget||!WildlifePrey.eligible(this,target)){
            wildlifeStrikeTarget=null;
            act(IDLE,0);
            return;
        }
        if(tickCount<wildlifeHitAt){
            if(seesWildlife(target)){
                entityData.set(GAZE,target.getId());face(target.position());
            }else{
                if(entityData.get(GAZE)==target.getId())entityData.set(GAZE,-1);
                if(wildlifeCommitment!=null)face(wildlifeCommitment);
            }
            return;
        }

        wildlifeStrikeTarget=null;
        boolean contact=distanceToSqr(target)<=2.25*2.25&&
            Math.abs(target.getY()-getY())<=Math.max(1.35,target.getBbHeight()*.5+.55)&&
            Encounter.clear(level(),getEyePosition(),target.getEyePosition(),this);
        if(contact){
            float damage=WildlifePrey.biteDamage((float)getAttributeValue(Attributes.ATTACK_DAMAGE));
            boolean landed=target.hurt(damageSources().mobAttack(this),damage);
            if(landed){
                if(!isSilent())level().playSound(null,target.getX(),target.getEyeY(),target.getZ(),
                    Vorax.BITE.get(),SoundSource.HOSTILE,1.35f,.86f+.08f*random.nextFloat());
                wildlifeNextAttack=tickCount+(aggressive()?25:38);
                if(!target.isAlive())clearWildlifeTarget();
            }else wildlifeNextAttack=tickCount+18;
        }else wildlifeNextAttack=tickCount+14;
        act(IDLE,0);
    }

    LivingEntity wildlifeTarget(){return wildlifeTarget;}

    /**
     * Low-priority cave wandering for a Hunter that has no player target.
     * It uses the same support-surface graph as pursuit, but never invents
     * a target, attack, or line-of-sight clue.
     */
    private void wanderWithoutTarget(ServerLevel level){
        if(block!=null||held!=null||jump!=null||obstacleJump!=null||bracing()||action()!=IDLE)return;

        if(goal!=null&&position().distanceToSqr(Vec3.atBottomCenterOf(goal))<.24){
            BlockPos reached=goal;
            goal=null;clearPath();
            nextIdleWander=tickCount+28+random.nextInt(34);
            nextIdleSense=Math.min(nextIdleSense,tickCount+10+random.nextInt(17));
            if(idleClue!=null&&Vec3.atBottomCenterOf(reached).distanceTo(idleClue)<4.0)idleClue=null;
            return;
        }

        if(goal==null&&idleSense(level))return;
        if(goal==null&&tickCount>=nextIdleWander){
            Surface graph=new Surface(level);
            BlockPos origin=blockPosition();
            BlockPos choice=null;
            double best=Double.POSITIVE_INFINITY;
            int budget=Math.min(Vorax.BUDGET.get(),96);

            for(int attempt=0;attempt<9;attempt++){
                double angle=random.nextDouble()*Math.PI*2;
                int radius=3+random.nextInt(6);
                BlockPos probe=BlockPos.containing(position().add(
                    Math.cos(angle)*radius,0,Math.sin(angle)*radius));
                BlockPos candidate=graph.nearFloor(probe,2);
                if(candidate==null||candidate.distManhattan(origin)<3||
                    !graph.open(candidate)||!graph.open(candidate.above())||
                    !graph.open(candidate.above(2))||level.canSeeSky(candidate))continue;

                Surface.Route route=graph.find(origin,candidate,false,budget);
                searches++;visited+=route.expanded();
                if(!route.reached()||route.steps().isEmpty()||route.steps().size()>14)continue;

                double score=route.cost()+level.getBrightness(LightLayer.BLOCK,candidate)*.18+
                    random.nextDouble()*1.4;
                if(idleClue!=null){
                    if(tickCount>idleClueUntil)idleClue=null;
                    else score+=Math.min(14,Vec3.atBottomCenterOf(candidate).distanceTo(idleClue)*.72);
                }
                if(lastWanderGoal!=null&&candidate.distSqr(lastWanderGoal)<12)score+=3.5;
                if(score<best){best=score;choice=candidate;}
            }

            nextIdleWander=tickCount+(choice==null?34:100+random.nextInt(65));
            if(choice!=null){
                goal=choice;lastWanderGoal=choice;cling=false;
                clearPath();nextPlan=tickCount;
            }
        }

        if(goal!=null){
            face(Vec3.atBottomCenterOf(goal));
            walk(.12);
            if(BehaviorRules.idleWanderRouteExhausted(goal,planned,connected,edge!=null,!path.isEmpty())){
                clearPath();goal=null;
                nextIdleWander=tickCount+18+random.nextInt(24);
            }
        }
    }
    protected void customServerAiStep(){
        ServerLevel l=(ServerLevel)level();
        intent=Vec3.ZERO;nextPullMark=0;phaseAge++;
        updateSocialMemory(l);
        if(biteTarget!=null){bite();return;}
        if(wildlifeStrikeTarget!=null){advanceWildlifeBite();return;}
        if(phase()==Phase.HUNT&&valid(prey)&&getTarget()==prey&&held==null&&jump==null&&
            side()==Direction.DOWN&&!prey.isInWater()&&distanceToSqr(prey)<1.98*1.98&&
            action()!=RELEASE&&action()!=HOLD&&!isStrike(action())&&visible)
            closeTicks=Math.min(CLOSE_TICKS,closeTicks+1);
        else if(!isStrike(action())||prey==null||distanceToSqr(prey)>=1.98*1.98)closeTicks=0;
        if(jump!=null&&advanceLeap())return;
        if(obstacleJump!=null&&advanceObstacleJump())return;
        if(tickCount<landAt){lookAtPrey(valid(prey)&&see(prey));return;}
        if(tickCount>=slopeUntil)entityData.set(GRADE,0);
        if(tickCount<blockedUntil&&phase()==Phase.HUNT&&(action()==ROARING||block!=null)){
            if(block!=null)face(Vec3.atCenterOf(block));
            else {
                boolean track=valid(prey)&&see(prey);
                lookAtPrey(track);
                if(track){lastKnown=prey.position();face(prey.getEyePosition());if(stable())makeRoom();}
                else if(getTarget()!=null)setTarget(null);
            }
            return;
        }
        if(action()!=IDLE&&tickCount>=actionUntil)act(IDLE,0);
        if(watchFor<=0)watchFor=(Vorax.WATCH.get()+random.nextInt(13))*20;
        if(held!=null){hold();return;}
        if(action()==SNAP){
            ServerPlayer victim=strikeTarget;
            boolean clear=valid(victim)&&victim==prey&&getTarget()==victim&&!victim.isInWater()&&see(victim);
            if(victim!=null)lookAtPrey(clear);
            if(tickCount<hitAt&&clear)face(victim.position());
            if(tickCount>=hitAt&&victim!=null){
                strikeTarget=null;
                if(clear&&lowPosture()&&distanceToSqr(victim)<1.98*1.98&&
                    (side()!=Direction.DOWN||getViewVector(1).dot(victim.position().subtract(position()).normalize())>.1)&&
                    Encounter.clear(level(),getEyePosition(),victim.position().add(0,Math.min(.67,victim.getEyeHeight()*.64),0),this)
                    &&doHurtTarget(victim)&&!isSilent())
                    level().playSound(null,getX(),getEyeY(),getZ(),Vorax.BITE.get(),SoundSource.HOSTILE,1.14f,.96f);
            }
            return;
        }
        if(isStrike(action())){
            advanceStrike();
            return;
        }
        strikeTarget=null;
        if(action()==BITE)return;
        if(action()==RELEASE){lookAtPrey(valid(prey)&&see(prey));return;}
        if(phase()==Phase.FLEE){
            if(curious()&&phaseAge>=80){waitForPrey();quietUntil=tickCount+200;return;}
            if(phaseAge%8==0){
                if(!valid(prey)&&phaseAge>=80)scan(l);
                if(phaseAge>=80&&valid(prey)&&!prey.isInWater()&&see(prey)){
                    target(prey);challenge();return;
                }
                if(!natural()&&phaseAge>=100){waitForPrey();quietUntil=tickCount+160;return;}
                hiddenTicks=observed(l)?0:hiddenTicks+8;
                if(natural()&&hiddenTicks>=56){discard();return;}
            }
            if(phaseAge<11||tickCount<withdrawUntil)return;
            if(tickCount>=nextChoice)shade(true);
            walk(.30);return;
        }
        if(tickCount<quietUntil)return;
        // Don't change victims while listening in cover unless the original one leaves.
        if(tickCount>=nextScan&&BehaviorRules.mayScanForReplacement(
                phase()==Phase.RETREAT,phase()==Phase.STANDOFF,corner!=null,valid(prey)))scan(l);
        if(!valid(prey)){
            if(roaming!=null)endRoam();
            closeTicks=0;lookAtPrey(false);
            if(prey==null){
                phaseAge=0;
                if(wildlifeTarget!=null&&wildlifeStep(l))return;
            }
            if(noPrey==0){
                clearPath();stopMining();setTarget(null);
                goal=ambush=null;cling=false;
            }
            if(++noPrey>=(natural()?200:20)){
                if(natural())stage(Phase.FLEE);
                else if(prey!=null)waitForPrey();
            }
            if(prey==null&&noPrey>=20){
                if(wildlifeStep(l))return;
                wanderWithoutTarget(l);
            }
            return;
        }
        noPrey=0;
        double alert=Awareness.alert(this,prey);
        visible=recognizes(prey,alert);if(roaming==null)lookAtPrey(visible&&phase()!=Phase.RETREAT);if(!visible)closeTicks=0;
        // Track a patch of ground, not the velocity field of a remote player.
        // Small steps and turning in place still count as standing one's ground.
        if(!visible||phase()!=Phase.HUNT||prey.isInWater()||distanceToSqr(prey)>100){
            stationary=0;anchor=null;
        }else if(anchor==null||prey.position().distanceToSqr(anchor)>.32*.32){
            stationary=0;anchor=prey.position();
        }else stationary=Math.min(20,stationary+1);
        if(visible){
            drift=prey.position().subtract(lastKnown).scale(1.0/Math.max(1,lost+1));
            if(drift.lengthSqr()>1)drift=Vec3.ZERO;
            lastKnown=prey.position();lastEvidence=tickCount;lost=0;hasSeen=true;exit=null;checkExit=0;
            scentAt=l.getGameTime();
            if(atOpening())return;
            breachSettle=0;
            if(waitingForSight&&phase()==Phase.HUNT&&!opening()){stage(Phase.ROAR);return;}
            if((phase()==Phase.HUNT||phase()==Phase.BANK)&&getTarget()!=prey&&tickCount>=nextLock){
                setTarget(prey);nextLock=tickCount+10;
            }
        }else{
            breachSettle=0;
            if(++lost>=12&&getTarget()!=null)setTarget(null);
            if(phase()!=Phase.RETREAT&&alert>=60&&alert<90&&tickCount%10==0&&sightLine(prey)&&block==null){
                // A silhouette warrants turning toward a sector, without a combat lock.
                Vec3 bearing=prey.position().subtract(position()).normalize();
                face(position().add(bearing));
                if(!hasSeen&&phase()==Phase.STALK)lastKnown=position().add(bearing.scale(12));
            }
        }
        if(!visible&&phase()==Phase.HUNT&&tickCount%5==0&&block==null){
            var trail=Encounter.of(l).trails.get(prey.getUUID());
            if(trail!=null)listenFor(trail.sound);
        }
        double gap=position().distanceTo(lastKnown);
        if(phase()==Phase.RETREAT){retreat(l,gap);return;}
        if(phase()==Phase.STANDOFF){standoff(gap);return;}
        if(phase()==Phase.STALK){stalk(l,gap);return;}
        if(phase()==Phase.ROAR){
            face(lastKnown);if(phaseAge>=21)stage(Phase.HUNT);return;
        }
        boolean swimming=prey.isInWater()&&level().containsAnyLiquid(prey.getBoundingBox().deflate(.001));
        if(visible&&swimming&&phase()!=Phase.BANK)stage(Phase.BANK);
        if(phase()==Phase.BANK){
            if(visible&&!swimming){
                if(++dryTicks>=3){stage(Phase.HUNT);patience=0;}
            }else dryTicks=0;
            if(phase()==Phase.BANK){
                if(++patience>=20*Vorax.SHORE.get()||lost>=44){stage(Phase.FLEE);return;}
                if(tickCount>=nextChoice)bank();
                walk(.28);
                if(intent.lengthSqr()<.001)face(lastKnown);
                if(phaseAge%64==0&&tickCount>=voiceBusy)
                    murmur(lastWhisper==SNARL?GROWL:SNARL,lastWhisper==SNARL?54:103);
                return;
            }
        }
        int memory=memoryTicks();
        boolean followingRoute=connected&&edge!=null&&tickCount-lastWalk<=2&&stalls==0&&exit==null;
        if(lost>memory&&tickCount-lastEvidence>memory&&block==null&&tickCount>=breachUntil&&
            !(followingRoute&&tickCount-lastEvidence<memory+100)){stage(Phase.FLEE);return;}
        // Recover from the last two-handed blow before moving into the gap.
        if(action()==POUND&&block==null&&tickCount<breachUntil)return;
        if(!visible&&lost>=24&&tickCount-lastEvidence>24&&block==null&&tickCount>=breachUntil&&
            (edge==null&&path.isEmpty()||action()==LISTEN||action()==SNIFF)&&sense(l))return;
        if(visible&&(action()==LISTEN||action()==SNIFF)&&!doorGentle)act(IDLE,0);
        if(hits>=3&&!feinted&&tickCount<=hitUntil&&visible&&action()==IDLE&&block==null&&stable()){
            hits=0;
            if(beginRetreat(gap))return;
        }
        if(visible&&getTarget()==prey&&!swimming&&startLeap())return;
        // An upright hunter strikes down with its hands. Keep the existing
        // reach even when its eyes are high above a crouching player.
        if(visible&&gap<(lowPosture()?1.93:2.04)&&Math.abs(Math.min(getEyeY(),getY()+2.34)-prey.getEyeY())<1.85){
            stopMining();clearPath();face(prey.position());
            if(action()==IDLE&&stable()&&makeRoom())return;
            if(tickCount>=attackAt&&!swimming&&getTarget()==prey&&action()==IDLE)attack();
            return;
        }
        // Carry the chase through short blind turns. Never start another
        // scream after losing the trail or while waiting at a barricade.
        if(!waitingForSight&&(visible&&getTarget()==prey||lost<18&&followingRoute)&&
            action()==IDLE&&block==null&&!opening()&&phaseAge>=3&&tickCount>=nextCry&&
            tickCount-lastWalk<=2&&hasRunway(gap))vocal(CHASE);
        // A breath can betray a close, searching hunter without giving it a target.
        if(!visible&&lost>10&&BehaviorRules.nearbyCueWithinRememberedRange(gap)&&block==null&&tickCount>=nearAt)
            murmur(NEARBY,162);
        if(tickCount>=styleUntil){
            styleUntil=tickCount+70+random.nextInt(76);
            ambush=!opening()&&visible&&gap>9&&stable()&&upright()&&random.nextFloat()<.22f?highRoute():null;
            cling=ambush!=null;
            nextPlan=0;
        }
        if(ambush!=null&&(position().distanceToSqr(Vec3.atBottomCenterOf(ambush))<.22||gap<3.25||lost>18||unreachable>1)){
            ambush=null;cling=false;nextPlan=0;
        }
        if(!visible&&tickCount%5==0)listen(l);
        goal=ambush!=null?ambush:BlockPos.containing(lastKnown.add(visible?Vec3.ZERO:drift.scale(Math.min(lost,7))));
        if(tickCount%4==0)openTraversalBlock(l);
        if(!visible||!connected){
            if((glassPlan!=null||block!=null||tickCount%4==0)&&glassBreach(l))return;
            if((block!=null||tickCount%4==0)&&mine(l))return;
        }
        if(block!=null)stopMining();
        if(!visible&&lost>20&&tickCount-lastEvidence>20&&tickCount>=breachUntil){
            // Reach the turn before searching. Cutting this short by two
            // blocks hides the next stretch of tunnel behind the inside wall.
            if(tickCount>=checkExit&&(gap<.95||unreachable>1||exit!=null||edge==null&&path.isEmpty()&&gap<2.25))
                sweep();
            if(exit!=null)goal=exit;
        }
        boolean open=visible&&side()==Direction.DOWN&&!lowPosture()&&block==null&&ambush==null&&
            action()==IDLE&&!bracing()&&entry()==0&&grade()==0;
        if(open&&body()==LOOM&&gap>9&&stable()&&phaseAge>=9&&tickCount>=nextBound){
            // A short gallop on a clear straightaway. Reconsider only
            // after a cooldown, never reroll for each path cell.
            nextBound=tickCount+62+random.nextInt(51);
            if(random.nextFloat()<.64f)untilBound=tickCount+25+random.nextInt(18);
        }
        boolean gallop=open&&gap>4.8&&tickCount<untilBound;
        boolean shoulderRush=action()==SHOULDER&&visible&&prey!=null&&phase()==Phase.HUNT;
        boolean searching=!visible&&lost>24&&tickCount-lastEvidence>24;
        walk(searching?(followingRoute&&gap>2.25?.32:.207):open?(gallop?BOUND_SPEED:RUN_SPEED):
            shoulderRush?RUN_SPEED:cling?.31:.365);
        if(obstacleJump==null&&visible&&side()==Direction.DOWN&&Math.abs(lastKnown.y-getY())<.68&&gap<2.7&&intent.y==0){
            double spare=Math.max(0,position().subtract(lastKnown).horizontalDistance()-BUFFER);
            if(intent.horizontalDistance()>spare&&intent.dot(lastKnown.subtract(position()))>0)
                intent=intent.normalize().scale(spare);
        }
    }
    // A repeat call needs a few strides before the next attack, or the
    // first syllable gets cut off by a bite. The initial roar is independent.
    private boolean hasRunway(double gap){
        return gap>4.8&&position().subtract(lastKnown).horizontalDistanceSqr()>4*4;
    }
    // Step back under our own power. A wall, liquid or a drop can prevent
    // recovery. In that case a grip is unavailable until there is room.
    private boolean makeRoom(){
        Vec3 delta=position().subtract(prey.position()).multiply(1,0,1);
        double distance=delta.length();
        if(distance>=BUFFER-.002)return false;
        Vec3 back=distance>.01?delta.scale(1/distance):getViewVector(1).multiply(-1,0,-1).normalize();
        Vec3 retreat=back.scale(Math.min(.18,BUFFER-distance));
        AABB feet=getBoundingBox().move(retreat);
        if(!space(getBoundingBox().expandTowards(retreat))||
            WorldCollision.noBlockCollision(level(),this,feet.deflate(.22,0,.22).move(0,-.08,0))||
            level().containsAnyLiquid(feet.move(0,-.08,0)))return false;
        intent=retreat;
        return true;
    }
    private boolean springAtPrey(){
        if(!stable()||!upright()||!visible||tickCount<nextLeap||prey.isInWater()||
            !Encounter.clear(level(),getEyePosition(),prey.getEyePosition(),this))return false;
        Pounce plan=Pounce.spring(this,prey.position());
        if(plan==null)return false;
        stage(Phase.HUNT);
        if(getTarget()!=prey)return false;
        spring=true;jump=plan;launchAt=tickCount+8;airTick=0;
        entityData.set(FANG_TIME,(int)level().getGameTime()+8+plan.ticks()-1);
        entityData.set(AIM,0);entityData.set(GRADE,0);
        face(prey.position());lookAtPrey(true);act(COIL,8);return true;
    }
    private boolean startLeap(){
        if(side()==Direction.DOWN||tickCount<nextLeap||action()!=IDLE||block!=null)return false;
        // Route edges advertise their destination surface. Until we arrive it
        // may be a whole cell away, so never release the route on that alone.
        BlockPos contact=blockPosition().relative(side());
        if(!level().getBlockState(contact).isFaceSturdy(level(),contact,side().getOpposite()))return false;
        if(edge!=null&&position().distanceToSqr(Vec3.atBottomCenterOf(edge.pos()))>.004)return false;
        double height=getY()-lastKnown.y;
        if(height<1.35||height>9||position().subtract(lastKnown).horizontalDistanceSqr()>38)return false;
        // Finish a deliberate roof approach before leaving the wall.
        if(side()!=Direction.UP&&ambush!=null&&ambush.getY()>getY()+.35)return false;
        nextLeap=tickCount+7;
        spring=false;entityData.set(FANG_TIME,0);jump=Pounce.find(this,lastKnown,drift);
        if(jump==null)return false;
        clearPath();ambush=null;cling=false;
        airTick=0;launchAt=tickCount+COIL_TIME;
        entityData.set(GRADE,0);entityData.set(AIM,0);
        face(jump.end());act(COIL,COIL_TIME);return true;
    }
    private boolean advanceLeap(){
        boolean watching=valid(prey)&&see(prey);
        lookAtPrey(watching);
        if(airTick==0){
            boolean supported=spring?onGround():side()!=Direction.DOWN&&
                level().getBlockState(blockPosition().relative(side())).isFaceSturdy(level(),blockPosition().relative(side()),side().getOpposite());
            if(!watching||prey.isInWater()||getTarget()!=prey||!supported){
                jump=null;act(IDLE,0);nextLeap=tickCount+22;return false;
            }
            face(jump.end());
            if(tickCount<launchAt)return true;
            if(spring){
                // A player can close in during the crouch. Commit only at takeoff.
                jump=Pounce.spring(this,prey.position());
                if(jump==null){act(IDLE,0);nextLeap=tickCount+20;return false;}
                springEye=prey.getEyePosition();
                face(springEye);
                entityData.set(FANG_TIME,(int)level().getGameTime()+jump.ticks()-1);
            }
            // Recheck after the wind-up, including blocks placed by the player.
            for(int i=1;i<=jump.ticks();i++)if(!Pounce.clear(this,jump.at(i-1),jump.at(i))){
                jump=null;act(IDLE,0);nextLeap=tickCount+18;return false;
            }
            act(LEAP,jump.ticks());vocal(SHRIEK);leaps++;nextLeap=tickCount+100;
            entityData.set(SIDE,Direction.DOWN.ordinal());
        }
        if(airTick>=jump.ticks()){
            jump=null;falling=0;clearPath();
            // Only the jaw has a hit window. Landing never deals a second hit.
            springEye=null;attackAt=Math.max(attackAt,tickCount+(spring?26:10));
            landAt=tickCount+9;act(LAND,10);return true;
        }
        Vec3 next=jump.at(airTick+1);
        if(position().distanceToSqr(jump.at(airTick))>.044||!Pounce.clear(this,position(),next)||spring&&!Pounce.headRoom(this,position(),next)){
            jump=null;falling=-.09;act(IDLE,0);clearPath();return true;
        }
        // A step into the arc can stop the feet, but not prevent the bite
        // if the head is already between the jaws. Keep a tolerance at rest.
        if(spring&&airTick==jump.ticks()-1&&watching)closeFangs();
        if(watching&&Math.abs(next.y-prey.getY())<1.95&&
            next.subtract(prey.position()).horizontalDistanceSqr()<BUFFER*BUFFER-.00001&&
            position().subtract(prey.position()).horizontalDistanceSqr()>next.subtract(prey.position()).horizontalDistanceSqr()){
            // Avoid passing through a player who rushed the committed arc.
            jump=null;springEye=null;falling=-.08;act(LAND,10);landAt=tickCount+9;
            attackAt=Math.max(attackAt,tickCount+(spring?26:10));return true;
        }
        intent=next.subtract(position());airTick++;return true;
    }
    private void closeFangs(){
        if(springEye==null||prey!=getTarget()||prey.isInWater()||Impact.downed(prey))return;
        Vec3 eyes=prey.getEyePosition();
        Vec3 miss=eyes.subtract(springEye);
        Vec3 approach=jump.end().subtract(jump.start()).normalize();
        double reach=eyes.subtract(position()).dot(approach);
        // The bite crosses the committed head position once. A player can
        // sidestep or put cover in the jaw's path after launch.
        if(miss.horizontalDistanceSqr()>.61*.61||Math.abs(miss.y)>.60||reach<1.42||reach>2.52||
            !Encounter.clear(level(),position().add(0,1.34,0),eyes,this))return;
        float power=(float)getAttributeValue(Attributes.ATTACK_DAMAGE);
        if(!prey.hurt(damageSources().mobAttack(this),power*1.28f))return;
        springHits++;
        if(!isSilent())level().playSound(null,eyes.x,eyes.y,eyes.z,Vorax.BITE.get(),SoundSource.HOSTILE,2.4f,.81f);
    }
    // Check a dry branch of the cave near the last clue, biased toward the direction of travel.
    private void sweep(){
        // Inspect only footprints newer than the last confirmed sight or
        // sound, and only on exposed ground immediately around the corner.
        var trail=Encounter.of((ServerLevel)level()).trails.get(prey.getUUID());
        if(trail!=null&&followPrint(trail)){
            goal=BlockPos.containing(lastKnown);
            return;
        }
        checkExit=tickCount+40+random.nextInt(24);
        Surface s=new Surface(level());
        double heading=drift.horizontalDistanceSqr()>.001?Math.atan2(drift.z,drift.x):random.nextDouble()*Math.PI*2;
        BlockPos previous=exit;exit=null;
        for(int i=0;i<10;i++){
            double a=heading+i*2.399963;
            int d=3+random.nextInt(4);
            BlockPos q=s.nearFloor(BlockPos.containing(lastKnown.add(Math.cos(a)*d,0,Math.sin(a)*d)),2);
            if(q==null||level().canSeeSky(q)||q.distManhattan(blockPosition())<3||previous!=null&&q.distManhattan(previous)<3)continue;
            exit=q;nextPlan=0;return;
        }
    }
    private void listen(ServerLevel l){
        // Placing blocks carries a few blocks through stone. It never resets the escape timer.
        if(!hasSeen)return;
        double nearest=64;BlockPos here=null;
        for(var e:Encounter.of(l).plugs.entrySet()){
            BlockPos q=e.getKey();
            if(!e.getValue().owner().equals(prey.getUUID())||e.getValue().expiry()-l.getGameTime()<820)continue;
            double d=position().distanceToSqr(Vec3.atCenterOf(q));
            // Prefer a floor plug over an overhead remnant left after crawling underneath.
            if(q.getY()==blockPosition().getY()&&d<nearest&&l.getBlockState(q).is(e.getValue().block().getBlock())){nearest=d;here=q;}
        }
        if(here!=null){lastKnown=Vec3.atBottomCenterOf(here);drift=Vec3.ZERO;exit=null;breachUntil=tickCount+10;}
    }
    private boolean stable(){
        if(side()!=Direction.DOWN||grade()!=0||entry()!=0||bracing())return false;
        if(edge!=null&&(edge.face()!=Direction.DOWN||edge.grade()!=0))return false;
        return onGround()||tickCount<=2&&!WorldCollision.noBlockCollision(level(),this,getBoundingBox().move(0,-.04,0));
    }
    private boolean eyeContact(double gap){
        if(!visible||gap>24)return false;
        Vec3 eye=prey.getEyePosition(),look=prey.getLookAngle(),focus=watchEyes();
        if(look.dot(focus.subtract(eye).normalize())>.962&&Encounter.clear(level(),focus,eye,this))return true;
        // In first person a crosshair on the chest also counts. Keep a
        // peeking hunter hidden until its head actually clears the corner.
        Vec3 chest=getBoundingBox().getCenter();
        return corner==null&&look.dot(chest.subtract(eye).normalize())>.966&&Encounter.clear(level(),chest,eye,this);
    }
    private void challenge(){
        waitingForSight=!visible;
        stage(visible?Phase.ROAR:Phase.HUNT);
    }
    private Vec3 watchEyes(){
        return corner!=null&&peekSide()!=0&&tickCount>=exposeAt+13?corner.eyes(getEyePosition()):getEyePosition();
    }
    private void faceCover(){
        if(corner!=null){
            face(position().relative(corner.forward(),2));
            if(peekSide()!=0&&tickCount%5==0&&wrapsCorner()&&!space(new AABB(entityData.get(GRIP_BLOCK).relative(corner.forward()))))
                plantAtCorner();
        }
        else face(lastKnown);
    }
    private void tuckAway(){
        if(corner!=null)lastCorner=corner.feet();
        if(peekSide()!=0)withdrawUntil=tickCount+24;
        corner=null;exposeAt=0;entityData.set(PEEK,0);
    }
    private boolean seekCover(){
        nextCover=tickCount+54+random.nextInt(22);
        Surface s=new Surface(level());
        Corner choice=Corner.find(this,s,lastKnown,lastCorner,orbit,!hasSeen);
        if(choice==null)return false;
        var route=s.find(blockPosition(),choice.feet(),false,Math.min(128,Vorax.BUDGET.get()));
        searches++;visited+=route.expanded();
        if(!route.reached()||route.steps().size()>16)return false;
        double floor=Math.min(11.7,position().distanceTo(lastKnown)-.25);
        for(var step:route.steps())if(step.face()!=Direction.DOWN||Vec3.atBottomCenterOf(step.pos()).distanceTo(lastKnown)<floor)return false;
        clearPath();corner=choice;cling=false;unreachable=0;connected=true;
        goal=planned=choice.feet();path=route.steps();nextPlan=tickCount+30;
        coverUntil=tickCount+162;eyeTicks=0;creepUntil=0;
        return true;
    }
    // Settle upright, move only the head and shoulders out, and retract
    // before changing direction. Lose the gaze as soon as the sockets hide.
    private boolean watchCorner(double gap){
        if(corner==null)return false;
        if(tickCount>coverUntil||gap>25||visible&&gap<10.8||unreachable>0||
            tickCount%10==0&&!corner.intact(new Surface(level()))){
            tuckAway();goal=null;clearPath();nextChoice=tickCount+2;return true;
        }
        if(position().distanceToSqr(Vec3.atBottomCenterOf(corner.feet()))>.055){
            walk(gap<12?.195:.134);return true;
        }
        clearPath();faceCover();
        if(!stable()||body()!=LOOM&&body()!=TALL)return true;
        if(exposeAt==0){
            exposeAt=tickCount+17+random.nextInt(10);
            coverUntil=exposeAt+72+random.nextInt(45);
        }
        if(tickCount>=exposeAt-10&&peekSide()==0)plantAtCorner();
        if(tickCount>=exposeAt+13&&eyeContact(gap))eyeTicks++;
        else eyeTicks=0;
        if(eyeTicks>=12&&tickCount>=nextStare&&stares<2)beginStare(gap);
        else if(tickCount==exposeAt+36&&tickCount>=noiseAt)murmur(INHALE,33);
        return true;
    }
    private void beginStare(double gap){
        watchFor-=phaseAge;
        stares++;stareFor=gap<11.6?69+random.nextInt(36):53+random.nextInt(42);
        bluff=!feinted&&random.nextFloat()<.55f;
        stage(Phase.STANDOFF);
        faceCover();
    }
    private void endRoam(){
        roaming=null;
        if(action()==FEED)act(IDLE,0);
        goal=null;clearPath();nextChoice=nextCover=tickCount+9;
        nextSense=tickCount+47;
        lookAtPrey(visible);
    }
    // One opening detour, still on the stalking clock. Never take a shortcut
    // through a lit camp or use the target selector to grant player awareness.
    private boolean roam(ServerLevel l,double gap){
        Forage f=roaming;
        if(visible&&gap<6.25||watchFor-phaseAge<=45||tickCount<withdrawUntil)return false;
        if(f.biteAt!=0){
            int beat=tickCount-f.biteAt;
            if(beat<0){
                if(!stable()||!upright()||!f.contact(this,l))return false;
                var z=f.meal;
                face(z.position());
                z.getNavigation().stop();
                if(beat%4==0)z.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,6,7,false,false,false),this);
                return f.lift(l,beat+TAKE);
            }
            if(beat==0){
                if(!stable()||!upright()||!f.contact(this,l))return false;
                var z=f.meal;
                if(!f.raised())return false;
                var body=Remains.plan(l,this,z,f.start.y);
                if(body==null||!z.hurt(damageSources().mobAttack(this),Math.max(80,z.getMaxHealth()*4))||!z.isDeadOrDying())return false;
                // Vanilla damage, death hooks and loot have run. Replace only the death pose.
                if(l.addFreshEntity(body))z.discard();
                f.meal=null;
                lookAtPrey(false);
                if(!isSilent())l.playSound(null,body.blockPosition(),Vorax.BITE.get(),SoundSource.HOSTILE,1.42f,.83f+.08f*random.nextFloat());
            }
            // Body stays facing the kill. Only a perceived witness gets the delayed look.
            if(beat>=f.stillAt)lookAtPrey(visible);
            if(beat<f.leaveAt)return true;
            orbit=-orbit;
            if(visible&&random.nextBoolean()&&beginRetreat(gap))return true;
            return false;
        }
        if(tickCount>=f.until||visible&&gap<10||eyeContact(gap)&&f.meal==null&&goal!=null)return false;
        if(tickCount%6==0){
            var trail=Encounter.of(l).trails.get(prey.getUUID());
            if(trail!=null&&listenFor(trail.sound))return false;
        }
        if(tickCount<f.wait)return true;
        if(f.meal!=null){
            if(!f.meal.isAlive()||f.meal.level()!=l||distanceToSqr(f.meal)>144||
                !Encounter.clear(l,getEyePosition(),f.meal.getEyePosition(),this))return false;
            if(distanceToSqr(f.meal)<1.42*1.42&&stable()&&upright()&&action()==IDLE){
                if(!f.contact(this,l)||watchFor-phaseAge<TAKE+RELEASE_MEAL+60)return false;
                face(f.meal.position());goal=null;clearPath();
                if(getViewVector(1).dot(f.meal.position().subtract(position()).normalize())<.88)return true;
                f.biteAt=tickCount+TAKE;
                f.stillAt=CHEW+4+random.nextInt(10);
                f.leaveAt=RELEASE_MEAL+random.nextInt(16);
                entityData.set(STRIKE_TICK,(int)l.getGameTime()+TAKE);
                entityData.set(GAZE,f.meal.getId());
                act(FEED,TAKE+f.leaveAt+1);return true;
            }
        }
        if(tickCount>=f.nextLook&&(goal==null||f.meal!=null&&!goal.equals(f.meal.blockPosition()))){
            BlockPos q=f.choose(this,l,lastKnown);
            if(q!=null&&f.meal==null&&eyeContact(gap))return false;
            if(q!=null&&(goal==null||!goal.equals(q))){
                var r=new Surface(l).find(blockPosition(),q,false,Math.min(112,Vorax.BUDGET.get()));
                visited+=r.expanded();searches++;
                if(!r.reached()||r.steps().size()>15)return false;
                for(var step:r.steps()){
                    if(step.face()!=Direction.DOWN||!Forage.dark(l,step.pos())||
                        Vec3.atBottomCenterOf(step.pos()).distanceToSqr(lastKnown)<81)return false;
                }
                clearPath();goal=planned=q;path=r.steps();connected=true;unreachable=0;
                nextPlan=f.until+1;
            }
        }
        if(goal==null)return false;
        if(position().distanceToSqr(Vec3.atBottomCenterOf(goal))<.13){
            if(f.meal!=null)return false;
            goal=null;clearPath();f.wait=tickCount+17+random.nextInt(20);
            f.nextLook=f.wait;return true;
        }
        if(edge==null&&path.isEmpty()||edge!=null&&!Forage.dark(l,edge.pos()))return false;
        walk(f.meal==null?.104:.138);return true;
    }
    private boolean readyToHunt(double gap){
        if(curious())return provoked;
        if(aggressive()&&visible&&gap<28&&phaseAge>=10)return true;
        // Standoffs don't reset patience. A sustained opening can end
        // the random extra wait, but a single frame at a bend cannot.
        observing++;
        if(visible&&prey.isInWater()){
            openingTicks=0;
            return phaseAge>=watchFor&&observing>=20*Vorax.WATCH.get();
        }
        if(!visible||gap>24||roaming!=null){
            openingTicks=0;return false;
        }
        double away=prey.getLookAngle().dot(watchEyes().subtract(prey.getEyePosition()).normalize());
        boolean exposed=gap<=18&&away<-.20&&!prey.isCrouching();
        openingTicks=exposed?Math.min(30,openingTicks+1):0;
        if(observing<20*Vorax.WATCH.get())return false;
        if(openingTicks>=18)return true;
        return phaseAge>=watchFor&&lost==0&&stable()&&
            (gap<=14||phaseAge>=watchFor+65);
    }
    private void stalk(ServerLevel level,double gap){
        if(glassPlan!=null){glassBreach(level);return;}
        if(curious()&&!provoked&&prey!=null){
            if(visible&&startledByApproach(gap)){
                nextStartle=tickCount+100;
                int retreatChance=socialMemory.familiar(prey.getUUID())?88:72;
                if(random.nextInt(100)<retreatChance&&beginRetreat(gap))return;
                provoked=true;challenge();return;
            }
            if(block!=null&&doorGentle){
                if(mine(level))return;
                stopMining();
            }else if(tickCount%4==0){
                if(openTraversalBlock(level)||investigateFamiliarDoor(level)||glassBreach(level))return;
            }
            if(visible&&investigatePlayer(level,gap))return;
        }
        if(aggressive()){
            if(aggressiveFlanking){
                if(prey==null||!valid(prey)||phase()!=Phase.STALK||
                    tickCount>aggressiveFlankDeadline||tickCount-lastEvidence>memoryTicks()||unreachable>1||goal==null){
                    aggressiveFlanking=false;
                    aggressiveFlankDeadline=0;
                    aggressiveFlankCooldown=Math.max(aggressiveFlankCooldown,tickCount+24);
                    goal=null;clearPath();
                }else if(position().distanceToSqr(Vec3.atBottomCenterOf(goal))>.20*.20){
                    face(Vec3.atBottomCenterOf(goal));
                    walk(.235);
                    return;
                }else{
                    clearPath();goal=null;aggressiveFlanking=false;aggressiveFlankDeadline=0;
                    aggressiveFreezeUntil=tickCount+12;
                    act(LISTEN,12);
                    face(visible?prey.getEyePosition():lastKnown);
                    return;
                }
            }
            if(aggressiveFreezeUntil>tickCount){
                if(prey!=null)face(visible?prey.getEyePosition():lastKnown);
                return;
            }
            if(visible&&gap<25&&phaseAge>=10){
                if(tickCount>=aggressiveFlankCooldown&&beginAggressiveFlank(level))return;
                challenge();return;
            }
        }
        if(visible&&gap<=STARE_RANGE&&(phaseAge>=12||stares>0)&&roaming==null&&!prey.isInWater()){
            if(!springAtPrey())challenge();
            return;
        }
        if(provoked||readyToHunt(gap)){challenge();return;}
        int memory=memoryTicks();
        if(!visible&&phaseAge>=watchFor&&tickCount-lastEvidence>memory&&
            !(closing&&tickCount-lastWalk<=2&&stalls==0&&tickCount-lastEvidence<memory+100)){
            stage(Phase.FLEE);return;
        }
        if(tickCount<withdrawUntil)return;
        if(roaming!=null){
            if(roam(level,gap))return;
            endRoam();
        }
        // Eye contact preempts sniffing, changing cover and retreating.
        // The normal six-block warning distance still takes priority.
        boolean caught=eyeContact(gap)&&stable();
        if(caught&&upright()&&stares<2&&tickCount>=nextStare&&
            (corner==null||exposeAt==0||peekSide()!=0&&tickCount>=exposeAt+13)){
            if(action()==SNIFF||action()==LISTEN)act(IDLE,0);
            if(action()==IDLE){
                if(corner!=null&&exposeAt==0)tuckAway();
                if(corner==null){closing=false;clearPath();goal=null;nextChoice=tickCount+8;}
                faceCover();
                if(++eyeTicks>=9&&phaseAge>=10)beginStare(gap);
                return;
            }
        }
        if(corner==null)eyeTicks=0;
        if(watchCorner(gap))return;
        if(caught&&tickCount<creepUntil){
            clearPath();goal=null;faceCover();return;
        }

        if(!visible&&tickCount%5==0){
            var trail=Encounter.of(level).trails.get(prey.getUUID());
            if(trail!=null&&trail.sound!=null&&trail.sound.time()>heardAt&&audible(trail.sound)){
                heardAt=trail.sound.time();lastKnown=trail.sound.point();drift=Vec3.ZERO;
                lastEvidence=tickCount;gap=position().distanceTo(lastKnown);
            }
        }
        // In winding caves a fixed radius can keep both parties on
        // opposite sides of a wall. Approach the last clue until there
        // is a view, then return to the usual stalking distance.
        if(!visible&&closing&&gap>7&&stable()&&exposure.containsKey(prey.getId())){
            // Hold the first clear sightline while recognition builds.
            face(lastKnown);return;
        }
        // Match a walking caver through a bend before stopping to sniff.
        // Ease off as soon as the player comes back into view. Keep the
        // destination on the last confirmed footprint when sight is broken.
        boolean lagging=visible&&(gap>19||closing&&gap>15.5)&&!caught;
        if((lagging||!visible&&gap>3.5&&(closing||!hasSeen||lost>16))&&unreachable<3){
            if(action()==SNIFF||action()==LISTEN)act(IDLE,0);
            closing=true;cling=false;goal=BlockPos.containing(lastKnown);
            walk(gap>19?.265:gap>13?.218:.137);
            return;
        }
        if(closing){
            closing=false;clearPath();goal=null;
            nextCover=nextChoice=tickCount+12;
        }
        if(!detourConsidered&&hasSeen){
            detourConsidered=true;
            if(gap>15&&!caught&&Vorax.FEED.get()&&random.nextInt(4)==0){
                beginRoam();return;
            }
        }
        if(watchFor-phaseAge<=42&&visible&&gap<=18&&stable()){faceCover();return;}
        boolean creeping=tickCount<creepUntil;
        if(action()==IDLE&&gap<25&&tickCount>=nextCover&&tickCount>=nextChoice&&stable()&&seekCover())return;
        if(visible&&gap<11.6){
            if(action()==LISTEN||action()==SNIFF)act(IDLE,0);
            if(tickCount>=nextChoice||goal==null||Vec3.atBottomCenterOf(goal).distanceTo(lastKnown)<12){
                shade(false);nextChoice=tickCount+28;
            }
            walk(.177);return;
        }
        if(!creeping&&gap>8&&sense(level))return;
        if(!creeping&&watchFor-phaseAge>165)stalkVoice(gap);
        if(tickCount>=nextChoice)shade(false);
        if(tickCount>=hesitate||gap>22||creeping)walk(creeping?.157:gap>22?.188:caught?.078:.107);
        if(intent.lengthSqr()<.0001)face(lastKnown);
    }
    /**
     * Select a connected support-surface destination behind the player's
     * current facing. Every accepted destination already has a complete
     * Surface route; there is no straight-line teleport or wall bypass.
     */
    private boolean beginAggressiveFlank(ServerLevel level){
        if(prey==null||!valid(prey)||!visible||prey.isInWater()||
            side()!=Direction.DOWN||!stable()||block!=null||opening()||
            distanceToSqr(prey)<6*6||distanceToSqr(prey)>25*25)return false;

        Vec3 playerPosition=prey.position();
        Vec3 heading=AggressiveFlank.heading(
            prey.getLookAngle(),prey.getDeltaMovement(),position().subtract(playerPosition));
        Vec3 right=new Vec3(-heading.z,0,heading.x);
        Surface graph=new Surface(level);
        double best=Double.NEGATIVE_INFINITY;
        BlockPos pick=null;
        Surface.Route pickedRoute=null;
        int budget=Math.min(160,Vorax.BUDGET.get());

        // A small fan behind the player's current facing. Each landing is
        // scored only after the support graph proves it is reachable.
        double[] radii={8.0,10.5};
        double[] sides={-3.0,0.0,3.0};
        for(double radius:radii)for(double sideOffset:sides){
            Vec3 sample=playerPosition.subtract(heading.scale(radius))
                .add(right.scale(sideOffset));
            BlockPos candidate=graph.nearFloor(BlockPos.containing(sample),3);
            if(candidate==null||level.canSeeSky(candidate)||
                !graph.open(candidate)||!graph.open(candidate.above())||
                !graph.open(candidate.above(2)))continue;

            Vec3 feet=Vec3.atBottomCenterOf(candidate);
            Surface.Route route=graph.find(blockPosition(),candidate,false,budget);
            searches++;visited+=route.expanded();
            if(!route.reached()||route.steps().isEmpty()||route.steps().size()>26)continue;
            if(!AggressiveFlank.viable(playerPosition,heading,feet,route.cost()))continue;

            Vec3 eye=feet.add(0,1.42,0);
            boolean occluded=!Encounter.clear(level,eye,prey.getEyePosition(),this);
            int light=level.getBrightness(LightLayer.BLOCK,candidate);
            double score=AggressiveFlank.score(
                playerPosition,heading,feet,route.cost(),light,occluded);
            score+=random.nextDouble()*.12;
            if(score>best){
                best=score;
                pick=candidate;
                pickedRoute=route;
            }
        }

        if(pick==null||pickedRoute==null)return false;
        clearPath();
        goal=planned=pick;
        path=pickedRoute.steps();
        connected=true;
        cling=false;
        aggressiveFlanking=true;
        aggressiveFlankDeadline=tickCount+180;
        // One cut-off per approach. After the short listening pause the
        // existing challenge decision takes over instead of looping around.
        aggressiveFlankCooldown=tickCount+240;
        nextPlan=tickCount+16;
        nextChoice=aggressiveFlankCooldown;
        return true;
    }

    private void standoff(double gap){
        if(curious()&&!provoked){stage(Phase.STALK);nextStare=tickCount+85;nextChoice=tickCount+10;return;}
        if(corner!=null&&tickCount%5==0&&!corner.intact(new Surface(level()))){
            stage(Phase.STALK);return;
        }
        faceCover();
        if(visible&&gap<=STARE_RANGE&&!prey.isInWater()){
            if(!springAtPrey())challenge();
            return;
        }
        if(provoked){challenge();return;}
        lookAway=eyeContact(gap)?0:lookAway+1;
        if(lookAway>=6){
            // Slip down one side of the remembered passage. No updates from an unseen player.
            stage(Phase.STALK);
            nextStare=tickCount+105;creepUntil=tickCount+28+random.nextInt(16);
            nextSense=creepUntil+14;orbit=-orbit;
            return;
        }
        if(phaseAge==17)murmur(INHALE,33);
        if(phaseAge==53&&stareFor>=80)murmur(GROWL,40);
        if(phaseAge<stareFor||lookAway!=0)return;
        if(bluff&&beginRetreat(gap))return;
        if(curious()&&!provoked){stage(Phase.STALK);nextStare=tickCount+110;nextChoice=tickCount+12;return;}
        if(observing<20*Vorax.WATCH.get()||stares==1&&watchFor>120&&random.nextBoolean()){
            stage(Phase.STALK);
            nextStare=tickCount+135;orbit=-orbit;hesitate=tickCount+8;
        }else challenge();
    }

    // One committed feint per encounter. Score a short fan of dry landings,
    // favoring occlusion. Validate only the winner and reuse the resulting path.
    private boolean beginRetreat(double gap){
        if(aggressive()&&getHealth()>getMaxHealth()*.25f)return false;
        if(feinted||!stable()||gap>20.5||prey.isInWater())return false;
        Surface surface=new Surface(level());
        double bearing=Math.atan2(getZ()-lastKnown.z,getX()-lastKnown.x);
        BlockPos cover=null;
        double best=Double.NEGATIVE_INFINITY;
        for(int i=0;i<13;i++){
            double angle=bearing+orbit*(i%2==0?1:-1)*((i+1)/2)*.225;
            double d=5+random.nextInt(4);
            BlockPos q=surface.nearFloor(BlockPos.containing(position().add(d*Math.cos(angle),0,d*Math.sin(angle))),2);
            if(q==null||level().canSeeSky(q))continue;
            Vec3 at=Vec3.atBottomCenterOf(q);
            double away=at.distanceTo(lastKnown);
            if(away<gap+2.35||away>27)continue;
            boolean hidden=!Encounter.clear(level(),at.add(0,1.52,0),prey.getEyePosition(),this);
            double score=(hidden?10:0)-level().getBrightness(LightLayer.BLOCK,q)*.8-Math.abs(away-9)*.45+random.nextDouble();
            if(score>best){best=score;cover=q;}
        }
        if(cover==null)return false;
        var route=surface.find(blockPosition(),cover,false,Math.min(Vorax.BUDGET.get(),112));
        searches++;visited+=route.expanded();
        if(!route.reached()||route.steps().size()>13)return false;
        for(var step:route.steps())if(Vec3.atBottomCenterOf(step.pos()).distanceTo(lastKnown)<gap-.5)return false;
        retreatFromCombat=phase()==Phase.HUNT;
        stage(Phase.RETREAT);
        feinted=true;retreatStart=position();listenUntil=0;
        goal=planned=cover;connected=true;unreachable=0;
        path=route.steps();nextPlan=tickCount+16;
        return true;
    }
    private void retreat(ServerLevel level,double gap){
        if(provoked||visible&&(listenUntil>0?gap<hideGap-2||gap<4.5:phaseAge>14&&gap<3.25)){
            challenge();return;
        }
        if(tickCount<withdrawUntil)return;
        if(listenUntil==0){
            if(goal!=null&&position().distanceToSqr(Vec3.atBottomCenterOf(goal))<.10&&stable()){
                clearPath();goal=null;hideGap=gap;
                listenUntil=tickCount+93+random.nextInt(59);
                // The sound of the fight itself must never trip the ambush.
                heardAt=checkedNoise=scentAt=level.getGameTime();
                entityData.set(EAR,orbit);act(LISTEN,25);
            }else if(phaseAge>85||unreachable>1){
                if(visible||position().distanceToSqr(retreatStart)<16)challenge();
                else stage(Phase.FLEE);
            }else walk(.285);
            return;
        }
        var trail=Encounter.of(level).trails.get(prey.getUUID());
        var noise=trail==null?null:trail.sound;
        if(noise!=null&&noise.time()>checkedNoise){
            checkedNoise=noise.time();
            if(listenFor(noise)){
                face(attention);
                challenge();return;
            }
        }
        if(tickCount>=listenUntil){
            if(visible&&observing<20*Vorax.WATCH.get()&&!retreatFromCombat){
                stage(Phase.STALK);nextStare=tickCount+80;
            }else if(visible)challenge();else stage(Phase.FLEE);
        }
    }
    private void shade(boolean fleeing){
        Surface s=new Surface(level());
        Vec3 anchor=lastKnown==null?position():lastKnown;
        double angle=Math.atan2(getZ()-anchor.z,getX()-anchor.x);
        double max=Double.NEGATIVE_INFINITY;
        BlockPos pick=null;
        boolean creeping=!fleeing&&tickCount<creepUntil;
        // Alternate between hiding the silhouette and showing it down a dark sight line.
        boolean glimpse=!fleeing&&(creeping||lost>46||!hasSeen||random.nextInt(4)==0);
        double radius=anchor.distanceTo(position());
        double distance=fleeing?19:creeping?Mth.clamp(radius-4,13,16):glimpse?15:16+random.nextInt(3);
        nextChoice=creeping?creepUntil:tickCount+(fleeing?26:51+random.nextInt(44));
        if(!creeping&&!fleeing&&random.nextInt(4)==0)orbit=-orbit;
        for(int i=0;i<26;i++){
            // Include the straight passage in narrow caves where side steps aren't viable.
            double turn=i<3?0:(random.nextDouble()-.2)*orbit*(creeping?.92:1.94);
            double a=angle+(fleeing?(random.nextDouble()-.5)*1.95:turn);
            double d=distance+(creeping?random.nextInt(3)-1:random.nextInt(7)-2);
            if(!fleeing&&(d<12.4||d>20.5))continue;
            BlockPos q=s.nearFloor(BlockPos.containing(anchor.add(d*Math.cos(a),0,d*Math.sin(a))),4);
            if(q==null||level().canSeeSky(q))continue;
            Vec3 to=Vec3.atCenterOf(q);
            double score=-level().getBrightness(LightLayer.BLOCK,q)*1.36-position().distanceTo(to)*.31+random.nextDouble()*3;
            if(fleeing)score+=to.distanceTo(anchor);
            else{
                double side=Math.sin(turn)*orbit;
                if(visible&&prey.getLookAngle().dot(to.subtract(anchor).normalize())>.65)score-=glimpse?1:6;
                boolean open=Encounter.clear(level(),to.add(0,.86,0),anchor.add(0,1.45,0),this);
                score+=open==glimpse?5:0;
                score+=side*(creeping?4:2.5);
                if(creeping)score-=Math.abs(d-distance)*1.25+position().distanceTo(to)*.55;
                else if(to.distanceToSqr(position())<5)score-=5;
            }
            if(score>max){max=score;pick=q;}
        }
        if(pick==null&&fleeing)pick=BlockPos.containing(position().add(position().subtract(anchor).normalize().scale(11)));
        if(pick==null&&!fleeing&&position().distanceTo(anchor)>21)pick=BlockPos.containing(anchor.lerp(position(),.5));
        if(pick==null&&!fleeing&&radius<12)pick=BlockPos.containing(position().add(position().subtract(anchor).normalize().scale(5)));
        goal=pick;cling=fleeing&&random.nextFloat()<.32f;
        if(!fleeing)hesitate=tickCount+(creeping?0:random.nextInt(26));
        nextPlan=0;
    }
    private BlockPos highRoute(){
        Surface s=new Surface(level());
        BlockPos wall=null;
        for(int h=3;h<=8;h++){
            for(double t:new double[]{.79,.53,.28}){
                BlockPos b=BlockPos.containing(position().lerp(lastKnown,t)).above(h-1);
                if((s.support(b)&(Surface.ROOF|Surface.FLOOR))==Surface.ROOF)return b;
                if(h==3)for(Direction d:Surface.SIDES)for(int j=0;j<4;j++){
                    BlockPos q=b.relative(d,j);
                    if((s.support(q)&Surface.WALLS)!=0&&!s.floor(q)&&wall==null)wall=q;
                }
            }
        }
        return wall;
    }
    private void bank(){
        // Score dry edge cells in the direction of travel and on either flank of the swimmer.
        var s=new Surface(level());
        Vec3 forecast=lastKnown.add(drift.scale(12));
        double around=Math.atan2(getZ()-lastKnown.z,getX()-lastKnown.x);
        double arc=(getId()%2==0?1:-1)*(.8+random.nextFloat()*.55);
        double min=Double.POSITIVE_INFINITY;
        BlockPos best=null;
        for(int i=0;i<20;i++){
            double a=around+arc+i*2.399963;
            for(int radius=1;radius<=11;radius++){
                BlockPos test=BlockPos.containing(lastKnown.add(Math.cos(a)*radius,0,Math.sin(a)*radius));
                BlockPos q=s.nearFloor(test,2);
                if(q==null)continue;
                boolean adjacent=false;
                for(var d:Surface.SIDES){
                    var edge=q.relative(d);
                    if(level().getFluidState(edge).is(FluidTags.WATER)||level().getFluidState(edge.below()).is(FluidTags.WATER)){adjacent=true;break;}
                }
                if(!adjacent)continue;
                Vec3 v=Vec3.atBottomCenterOf(q);
                double score=v.distanceTo(forecast)*1.6+v.distanceTo(position())*.23-3*Math.cos(a-around-arc);
                if(v.distanceTo(position())<1.6)score+=6;
                if(!Encounter.clear(level(),v.add(0,.74,0),lastKnown.add(0,1.4,0),this))score+=7;
                if(score<min){min=score;best=q;}
                break;
            }
        }
        goal=best;cling=false;nextChoice=tickCount+21+random.nextInt(10);nextPlan=0;
    }
    private void clearPath(){path.clear();edge=null;planned=null;nextPlan=0;blockedRouteTicks=0;}
    private void walk(double speed){
        if(goal==null)return;
        // A valid low-obstacle arc takes priority over stepping onto the
        // obstruction through the surface graph. The planner itself checks
        // the complete swept volume and only accepts a clear landing.
        if(tickCount>=nextObstacleJump&&startObstacleJump())return;
        if(edge!=null&&atNode(edge,Vec3.atBottomCenterOf(edge.pos()).subtract(position())))edge=null;
        // A stair has a transient, unsupported lip. Keep its landing
        // together with it when the target changes direction mid-stride.
        boolean lip=edge!=null&&!path.isEmpty()&&(edge.grade()==1||path.getFirst().grade()==-1);
        // A budget-limited route can still advance dozens of cells. Don't
        // discard those steps, or count a failure, just because time passed.
        if(!lip&&tickCount>=nextPlan&&(planned==null||edge==null&&path.isEmpty()||!planned.equals(goal))){
            // Finish the current edge first to avoid diagonal collisions on frequent retargets.
            BlockPos start=edge==null?blockPosition():edge.pos();
            if(edge!=null&&!new Surface(level()).open(start)){edge=null;start=blockPosition();}
            Surface graph=new Surface(level());
            BlockPos end=goal;
            if((phase()==Phase.HUNT||closing)&&ambush==null&&graph.open(goal)&&!graph.floor(goal)){
                // A jumping player's feet, or a sound above a step, need
                // a walkable destination rather than a wall attachment.
                BlockPos landing=graph.nearFloor(goal,2);
                if(landing!=null)end=landing;
            }
            Surface.Route route=graph.find(start,end,cling,Vorax.BUDGET.get());
            searches++;visited+=route.expanded();path=route.steps();connected=route.reached();
            if(connected){unreachable=0;blockedRouteTicks=0;}
            else{unreachable++;blockedRouteTicks=Math.min(100,blockedRouteTicks+1);}
            planned=goal;
            nextPlan=tickCount+(phase()==Phase.STALK?21:connected?5:10);
        }
        if(edge==null&&!path.isEmpty())edge=path.removeFirst();
        // A cached route may have lost its floor, or gained a barricade.
        // Check only the immediate destination. Stair lips have no floor.
        if(edge!=null&&edge.grade()==0&&(path.isEmpty()||path.getFirst().grade()!=-1)){
            var cell=level().getBlockState(edge.pos());
            if(!cell.getFluidState().isEmpty()||!cell.getCollisionShape(level(),edge.pos()).isEmpty()||
                !sturdy(edge.pos().relative(edge.face()),edge.face().getOpposite())){
                clearPath();return;
            }
        }
        if(edge==null){
            if(!connected&&blockedRouteTicks>=2&&tickCount>=nextObstacleJump&&startObstacleJump())return;
            if(phase()==Phase.HUNT&&connected&&planned!=null&&!planned.equals(goal))nextPlan=0;
            if(phase()==Phase.HUNT){
                face(lastKnown);
                if(!connected&&unreachable>=2&&lost>0&&lost<90)frustrated();
            }
            return;
        }
        // Gain the height over the approach to the lip. Keep the full swept
        // volume in open space and retain the ordered corner for low ceilings.
        if(edge.face()==Direction.DOWN&&!path.isEmpty()){
            Surface.Step after=path.getFirst();
            if((edge.grade()==0&&after.grade()==1)||(edge.grade()==-1&&after.grade()==0&&after.face()==Direction.DOWN)){
                Vec3 reach=Vec3.atBottomCenterOf(after.pos()).subtract(position());
                if(reach.horizontalDistanceSqr()>.035&&reach.horizontalDistanceSqr()<=2.1&&
                    space(SIZE[LOW].makeBoundingBox(position()).expandTowards(reach))){
                    edge=new Surface.Step(path.removeFirst().pos(),Direction.DOWN,after.grade()==1?1:-1);
                }
            }
        }
        if(phase()==Phase.STALK&&!closing&&roaming==null&&lastKnown!=null&&Vec3.atBottomCenterOf(edge.pos()).distanceToSqr(lastKnown)<11.55*11.55&&
           Vec3.atBottomCenterOf(edge.pos()).distanceToSqr(lastKnown)<position().distanceToSqr(lastKnown)){
            clearPath();goal=null;nextChoice=Math.min(nextChoice,tickCount+13);
            if(corner!=null)tuckAway();
            return;
        }
        Vec3 delta=Vec3.atBottomCenterOf(edge.pos()).subtract(position());
        if(atNode(edge,delta)){edge=null;return;}
        if(lowerForOpening(delta))return;
        speed*=Mth.clamp(getAttributeValue(Attributes.MOVEMENT_SPEED)/.34,0,1.5);
        // Shorten strides where a planted hand has to pull the whole body.
        // A low roof still requires a pull when a side wall opens up.
        // Use the same floor gait across windows and wider seams.
        boolean underRoof=side()==Direction.DOWN&&(body()==LOW||body()==BENT)&&
            (hands()==3||roof(blockPosition())!=0);
        boolean confined=underRoof&&body()==LOW;
        if(body()==LOW)speed*=confined?.65:.92;
        else if(underRoof)speed*=.78;
        if(level().getBlockState(blockPosition()).is(Blocks.COBWEB)||
            level().getBlockState(blockPosition().above()).is(Blocks.COBWEB)||
            level().getBlockState(edge.pos()).is(Blocks.COBWEB)||
            level().getBlockState(edge.pos().above()).is(Blocks.COBWEB))speed*=.24;
        // Start under load. Carry pace across adjacent nodes, but never
        // carry velocity across a stop or push the collision box past a turn.
        if(tickCount-lastWalk>2)momentum=0;
        lastWalk=tickCount;
        momentum=Math.min(speed,momentum+(body()==LOW?.042:.048));
        // A short drive followed by a loaded catch. On stairs leave the
        // continuous ascent alone so the trailing heel clears the lip.
        double pulse=edge.grade()==0&&grade()==0?Math.sin(tickCount*(body()==LOW?.86:.74)):.0;
        boolean hauling=underRoof&&action()==IDLE&&!bracing()&&
            side()==Direction.DOWN&&edge.face()==Direction.DOWN&&grade()==0&&edge.grade()==0&&
            delta.horizontalDistanceSqr()>.0001&&Math.abs(delta.y)<.01;
        if(hauling){
            Direction dir=Direction.getNearest(delta.x,0,delta.z);
            int mark=pullMark();
            nextPullMark=TunnelPull.redirect(mark,position(),dir,confined,firstHand());
            speed=TunnelPull.drive(nextPullMark,position(),momentum/(.365*(confined?.65:.78)));
        }else speed=momentum*(1+.106*pulse);
        if(bracing()){
            // Catch the near edge, load both palms and accelerate out.
            int age=rimAge();
            double cap=age<CATCH?.146:age<PULL?.042:age<LET_GO?.159:.168+.019*(age-LET_GO);
            speed=Math.min(speed,cap);
            momentum=Math.min(momentum,cap);
        }
        if(edge.grade()!=0){
            slopeUntil=tickCount+5;entityData.set(GRADE,edge.grade());
            speed=Math.min(speed,.365)*1.24;
        }
        // Consume a sub-tick remainder on the incline itself. Stopping
        // 0.007 below the lip leaves the collision box inside the riser
        // on the next horizontal move, even though the target is close.
        double distance=delta.length();
        intent=distance<=speed+(edge.grade()!=0?.04:0)?delta:delta.scale(speed/distance);
        // Keep momentum through a bend only if the entire swept hull
        // clears the inside corner. A tight elbow still needs its centre.
        if((hauling||phase()==Phase.HUNT)&&speed>distance&&side()==Direction.DOWN&&
            edge.face()==Direction.DOWN&&edge.grade()==0&&!path.isEmpty()&&!bracing()&&entry()==0){
            Surface.Step next=path.getFirst();
            Vec3 line=Vec3.atLowerCornerOf(next.pos().subtract(edge.pos())).normalize();
            int height=body()==LOW||body()==BENT?body():0;
            if(next.face()==Direction.DOWN&&next.grade()==0&&line.y==0&&
                    line.dot(delta)>=(hauling?distance*.998:-.001)&&roof(next.pos())==height){
                Vec3 extra=delta.add(line.scale(speed-distance));
                if(space(getBoundingBox().expandTowards(extra))){
                    intent=extra;edge=path.removeFirst();
                }
            }
        }
        Vec3 heading=edge.pos().getCenter();
        if(!path.isEmpty()&&edge.face()==Direction.DOWN){
            double lead=Mth.clamp(1-delta.length(),0,.81);
            heading=heading.lerp(path.getFirst().pos().getCenter(),lead);
        }
        face(heading);
    }
    // Inspect only the next two floor cells. No extra path searches while
    // kneeling. A continuous roof costs one stop, not one stop per block.
    private int roof(BlockPos p){
        if(!level().getBlockState(p).getCollisionShape(level(),p).isEmpty())return 0;
        if(!level().getBlockState(p.above()).getCollisionShape(level(),p.above()).isEmpty())return LOW;
        return level().getBlockState(p.above(2)).getCollisionShape(level(),p.above(2)).isEmpty()?0:BENT;
    }
    private boolean lowerForOpening(Vec3 delta){
        if(edge.face()!=Direction.DOWN||edge.grade()!=0||side()!=Direction.DOWN||Math.abs(delta.y)>.05){
            cancelEntry();return false;
        }
        int ahead=roof(edge.pos());
        if(!path.isEmpty()&&delta.horizontalDistanceSqr()<.45*.45){
            Surface.Step next=path.getFirst();
            if(next.face()==Direction.DOWN&&next.grade()==0&&next.pos().getY()==edge.pos().getY()&&
                next.pos().distManhattan(edge.pos())==1&&
                Vec3.atLowerCornerOf(next.pos().subtract(edge.pos())).dot(delta)>0)
                ahead=Math.max(ahead,roof(next.pos()));
        }
        if(entryDepth!=0&&ahead<entryDepth)cancelEntry();
        if(tickCount<lowerUntil){face(edge.pos().getCenter());return true;}
        int under=roof(blockPosition());
        findRim(under,delta);
        if(ahead>Math.max(under,entryDepth)){
            lowerUntil=tickCount+lowerTicks(ahead);
            entityData.set(ENTRY_TIME,(int)level().getGameTime());
            entryDepth=ahead;entityData.set(ENTRY,ahead);momentum=0;
            face(edge.pos().getCenter());
            return true;
        }
        if(ahead==0||under>=entryDepth)cancelEntry();
        return false;
    }
    private void cancelEntry(){
        if(entryDepth!=0){lowerUntil=entryDepth=0;entityData.set(ENTRY,0);}
    }
    private static boolean atNode(Surface.Step step,Vec3 delta){
        return delta.lengthSqr()<.000025&&(step.grade()==0||Math.abs(delta.y)<1e-7);
    }
    AABB obstacleBounds(Vec3 feet){return SIZE[LOW].makeBoundingBox(feet);}
    private boolean locomotionJumpPhase(){
        return phase()==Phase.HUNT||phase()==Phase.STALK||phase()==Phase.FLEE||phase()==Phase.BANK;
    }
    private boolean startObstacleJump(){
        boolean preparedRise=edge!=null&&edge.face()==Direction.DOWN&&edge.grade()==1;
        boolean stableLaunch=preparedRise
            ?side()==Direction.DOWN&&grade()==0&&entry()==0&&!bracing()
            :stable();
        if(obstacleJump!=null||jump!=null||!locomotionJumpPhase()||side()!=Direction.DOWN||
            !onGround()||action()!=IDLE||!stableLaunch||!upright()||block!=null||
            held!=null||biteTarget!=null||roaming!=null||ambush!=null||
            tickCount<landAt||tickCount<nextObstacleJump)return false;
        ObstacleJump plan=ObstacleJump.find(this,goal);
        if(plan==null){nextObstacleJump=tickCount+5;return false;}
        Vec3 first=plan.at(1);
        if(!ObstacleJump.clear(this,position(),first)){nextObstacleJump=tickCount+5;return false;}
        obstacleJump=plan;obstacleJumpAge=1;
        nextObstacleJump=tickCount+110;
        blockedRouteTicks=0;unreachable=0;
        clearPath();ambush=null;cling=false;
        entityData.set(SIDE,Direction.DOWN.ordinal());
        entityData.set(GRADE,0);entityData.set(AIM,0);
        intent=first.subtract(position());
        act(OBSTACLE_JUMP,plan.ticks()+1);
        return true;
    }
    private boolean advanceObstacleJump(){
        ObstacleJump plan=obstacleJump;
        if(plan==null)return false;
        if(obstacleJumpAge>=plan.ticks()){
            boolean landed=position().distanceToSqr(plan.end())<=.16&&
                new Surface(level()).floor(blockPosition());
            obstacleJump=null;obstacleJumpAge=0;falling=0;
            clearPath();blockedRouteTicks=0;
            nextObstacleJump=tickCount+105;
            if(landed){
                act(LAND,10);landAt=tickCount+8;
            }else{
                act(IDLE,0);
                intent=Vec3.ZERO;
            }
            return true;
        }
        Vec3 expected=plan.at(obstacleJumpAge);
        if(position().distanceToSqr(expected)>.09){
            abortObstacleJump();
            return true;
        }
        Vec3 next=plan.at(obstacleJumpAge+1);
        if(!ObstacleJump.clear(this,position(),next)){
            abortObstacleJump();
            return true;
        }
        intent=next.subtract(position());
        obstacleJumpAge++;
        return true;
    }
    private void abortObstacleJump(){
        obstacleJump=null;obstacleJumpAge=0;
        intent=Vec3.ZERO;falling=0;
        clearPath();blockedRouteTicks=0;
        nextObstacleJump=tickCount+55;
        act(IDLE,0);
    }
    private boolean space(AABB box){
        AABB b=box.deflate(.001);
        return WorldCollision.noBlockCollision(level(),this,b)&&!level().containsAnyLiquid(b);
    }
    private void fit(Vec3 motion,Direction surface){
        // A leap has a tucked collision hull until it lands. Ground locomotion
        // only folds for genuine overhead clearance or a prepared entrance.
        boolean flight=jump!=null||obstacleJump!=null||action()==LAND;
        int posture=(surface!=Direction.DOWN||flight)?LOW:block!=null?BENT:LOOM;
        if(entry()!=0&&block==null&&surface==Direction.DOWN&&action()==IDLE&&tickCount>=lowerUntil-5)
            posture=entry();
        if(posture!=LOW){
            // An obstructed foot cell is a collision, not a tunnel. A
            // narrower hull must not trigger a crawl alongside a wall.
            AABB feet=SIZE[LOW].makeBoundingBox(position()).expandTowards(motion);
            if(!space(feet))motion=Vec3.ZERO;
            if(posture==LOOM&&!space(SIZE[LOOM].makeBoundingBox(position()).expandTowards(motion)))posture=TALL;
            if(posture==TALL&&!space(SIZE[TALL].makeBoundingBox(position()).expandTowards(motion)))posture=BENT;
            if(posture==BENT&&!space(SIZE[BENT].makeBoundingBox(position()).expandTowards(motion))&&
                space(SIZE[LOW].makeBoundingBox(position()).expandTowards(motion)))posture=LOW;
        }
        entityData.set(BODY,posture);entityData.set(SIDE,surface.ordinal());
        int walls=0;
        if(posture==BENT||posture==LOW){
            Direction across=getDirection().getClockWise();
            BlockPos b=blockPosition().above(posture==BENT?1:0);
            if(level().getBlockState(b.relative(across)).isFaceSturdy(level(),b.relative(across),across.getOpposite()))walls|=1;
            if(level().getBlockState(b.relative(across.getOpposite())).isFaceSturdy(level(),b.relative(across.getOpposite()),across))walls|=2;
        }
        entityData.set(HANDS,walls);
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport){
        networkTargetX=x;networkTargetY=y;networkTargetZ=z;hasNetworkTarget=true;
        // A long server correction can cross several solid treads. Blending
        // through that stone would leave no space for a wrist or even a torso.
        if(level().isClientSide&&distanceToSqr(x,y,z)>36&&action()!=LEAP){
            moveTo(x,y,z,yaw,pitch);
            setOldPosAndRot();
            steps=0;
        }
        // Two ticks between tracking packets. Preserve the loaded catch
        // instead of smoothing the next pull over the one before it.
        if(pullMark()!=0)steps=Math.min(steps,2);
        super.lerpTo(x,y,z,yaw,pitch,steps,teleport);
    }
    @Override public void travel(Vec3 input){
        if(level().isClientSide){calculateEntityAnimation(true);return;}
        Direction surface=edge==null?side():edge.face();
        // Keep the wall through the last unsupported fraction of a
        // crossing. Switching to upright on selection of the floor node
        // made the model stand on air before it reached the bank.
        if(surface==Direction.DOWN&&edge!=null&&side().getAxis().isHorizontal()&&edge.grade()==0&&
            WorldCollision.noBlockCollision(level(),this,getBoundingBox().move(0,-.04,0))&&
            sturdy(blockPosition().relative(side()),side().getOpposite()))surface=side();
        if(!isAlive()||isNoAi())intent=Vec3.ZERO;
        if(edge==null&&surface!=Direction.DOWN){
            var contact=blockPosition().relative(surface);
            if(!level().getBlockState(contact).isFaceSturdy(level(),contact,surface.getOpposite())||
                !WorldCollision.noBlockCollision(level(),this,getBoundingBox().deflate(.04,0,.04).move(0,-.035,0)))surface=Direction.DOWN;
        }
        if(jump==null&&obstacleJump==null&&surface==Direction.DOWN&&edge==null&&WorldCollision.noBlockCollision(level(),this,getBoundingBox().move(0,-.06,0))){
            falling=Math.max(-.72,falling-.08);intent=new Vec3(0,falling,0);
        }else falling=0;
        if(edge==null||jump!=null||obstacleJump!=null||block!=null||tickCount>lowerUntil+18)cancelEntry();
        if(entityData.get(RIM_INFO)>=0&&(!bracing()||surface!=Direction.DOWN||grade()!=0||
                (rimAge()<=LET_GO+STAGGER&&(!sturdy(rimBlock(rimLead()),rimDirection())||!sturdy(rimBlock(-rimLead()),Direction.UP)||
                intent.dot(Vec3.atLowerCornerOf(rimDirection().getNormal()))<-.001))))entityData.set(RIM_INFO,-1);
        fit(intent,surface);
        boolean surge=phase()==Phase.HUNT&&action()==IDLE&&visible&&tickCount<untilBound&&
            body()==LOOM&&entry()==0&&!bracing()&&grade()==0&&surface==Direction.DOWN&&
            intent.horizontalDistanceSqr()>.027&&position().distanceToSqr(lastKnown)>4.8*4.8;
        if(bounding()!=surge)entityData.set(BOUND,surge?1:0);
        if(!surge&&tickCount<untilBound)untilBound=0;
        if(jump!=null||obstacleJump!=null||action()==LAND)uprightAfter=tickCount+12;
        else if(lowPosture())uprightAfter=tickCount+(body()==LOW?44:23);
        else if(bracing())uprightAfter=Math.max(uprightAfter,tickCount+12);
        if(surface.getAxis().isHorizontal()){
            int pitch=intent.y>.01?1:intent.y<-.01?-1:0;
            entityData.set(AIM,pitch);
        }else entityData.set(AIM,0);
        if(intent.lengthSqr()>0){
            Vec3 origin=position();
            Vec3 step=intent;
            if(level().containsAnyLiquid(getBoundingBox().expandTowards(step).deflate(.001))){
                // The bounding rectangle of a diagonal can touch a liquid
                // corner even though both endpoints are dry. Centre on the
                // safe axis first, then resume the same route next tick.
                step=Vec3.ZERO;
                if(edge!=null&&jump==null&&intent.x!=0&&intent.z!=0){
                    Vec3 x=new Vec3(intent.x,0,0),z=new Vec3(0,0,intent.z);
                    if(space(getBoundingBox().expandTowards(x)))step=x;
                    else if(space(getBoundingBox().expandTowards(z)))step=z;
                }
            }
            if(step.lengthSqr()>0&&level().hasChunkAt(BlockPos.containing(origin.add(step)))){
                move(MoverType.SELF,step);
            }
            if(origin.distanceToSqr(position())<.00005){
                nextPullMark=0;
                if(++stalls>3){clearPath();stalls=0;unreachable++;if(unreachable>=3)nextChoice=0;}
            }else stalls=0;
        }
        int mark=intent.lengthSqr()>0&&action()==IDLE&&!bracing()&&surface==Direction.DOWN?nextPullMark:0;
        // A route refresh can pause motion for a tick. Hold the loaded
        // limb at the same phase instead of starting a fresh catch.
        if(mark==0&&pullMark()!=0&&action()==IDLE&&!bracing()&&surface==Direction.DOWN&&
            tickCount-lastWalk<=3&&intent.lengthSqr()==0&&grade()==0&&
            (body()==LOW||body()==BENT)&&roof(blockPosition())!=0)mark=pullMark();
        if(mark!=pullMark())entityData.set(PULL_MARK,mark);
        resetFallDistance();setDeltaMovement(Vec3.ZERO);intent=Vec3.ZERO;
        setOnGround(surface==Direction.DOWN&&!WorldCollision.noBlockCollision(level(),this,getBoundingBox().move(0,-.04,0)));
    }
    private void stopMining(){
        if(block!=null){entityData.set(CONTACT,new org.joml.Vector3f());level().destroyBlockProgress(getId(),block,-1);block=null;barricade=null;strikes=0;}
        glassPlan=null;glassIndex=0;glassNextHit=0;
        doorGentle=false;doorInspectUntil=0;
    }
    public void remove(RemovalReason reason){if(biteTarget!=null)abortBite();stopMining();held=null;super.remove(reason);}
    private BlockPos doorBase(ServerLevel level,BlockPos pos){
        BlockState state=level.getBlockState(pos);
        boolean upperHalf=state.getBlock() instanceof DoorBlock&&
            state.getValue(DoorBlock.HALF)==net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        return TraversalGeometry.doorBottom(pos,upperHalf);
    }
    private boolean mobGriefing(ServerLevel level){
        return Vorax.BREAK.get()&&level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)&&
            ForgeEventFactory.getMobGriefingEvent(level,this);
    }
    private boolean nearRouteObstruction(BlockPos pos){
        return !connected||edge!=null&&edge.pos().distSqr(pos)<=4;
    }
    private BlockHitResult obstruction(ServerLevel level){
        if(goal==null)return null;
        Vec3 from=position().add(0,.43,0),to=Vec3.atCenterOf(goal);
        if(from.distanceToSqr(to)<.04)return null;
        BlockHitResult hit=level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getLocation().distanceTo(from)<=1.65?hit:null;
    }
    private boolean openTraversalBlock(ServerLevel level){
        if(!mobGriefing(level)||goal==null||action()!=IDLE)return false;
        BlockHitResult hit=obstruction(level);
        if(hit==null||!nearRouteObstruction(hit.getBlockPos()))return false;
        BlockPos pos=hit.getBlockPos();
        BlockState state=level.getBlockState(pos);
        BlockState opened;
        net.minecraft.sounds.SoundEvent sound;
        if(state.getBlock() instanceof TrapDoorBlock&&state.is(BlockTags.WOODEN_TRAPDOORS)&&
            !state.getValue(TrapDoorBlock.OPEN)){
            opened=state.setValue(TrapDoorBlock.OPEN,true);
            sound=SoundEvents.WOODEN_TRAPDOOR_OPEN;
        }else if(state.getBlock() instanceof FenceGateBlock&&state.is(BlockTags.FENCE_GATES)&&
            !state.getValue(FenceGateBlock.OPEN)){
            opened=state.setValue(FenceGateBlock.OPEN,true);
            sound=SoundEvents.FENCE_GATE_OPEN;
        }else return false;
        if(!level.setBlock(pos,opened,3))return false;
        if(!isSilent())level.playSound(null,pos,sound,SoundSource.BLOCKS,.92f,.92f+.08f*random.nextFloat());
        clearPath();nextPlan=tickCount;connected=false;act(IDLE,0);
        return true;
    }
    private boolean breakable(ServerLevel l,BlockPos pos,BlockState state){
        if(!Vorax.BREAK.get()||!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)||!ForgeEventFactory.getMobGriefingEvent(l,this))return false;
        if(state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty()||state.getDestroySpeed(l,pos)<0||
            state.is(BlockTags.DRAGON_IMMUNE)||state.is(BlockTags.WITHER_IMMUNE)||!state.canEntityDestroy(l,pos,this))return false;
        var record=Encounter.of(l).plugs.get(pos);
        if(state.is(GlassBreaching.BREACHABLE_GLASS))return false;
        boolean door=state.getBlock() instanceof DoorBlock&&state.is(BlockTags.WOODEN_DOORS)&&!state.getValue(DoorBlock.OPEN);
        boolean mechanism=state.getBlock() instanceof TrapDoorBlock||state.getBlock() instanceof FenceGateBlock;
        return door||!(state.getBlock() instanceof DoorBlock)&&!mechanism&&record!=null&&record.block().getBlock()==state.getBlock();
    }
    // Reuse the existing collision ray and failed route count. A long
    // barricade gets one reaction, never a scream at every strike or cell.
    private boolean frustrated(){
        if(phase()!=Phase.HUNT||!hasSeen||tickCount<nextRage||action()!=IDLE)return false;
        nextRage=tickCount+180;blockedUntil=tickCount+18;
        nextSense=Math.max(nextSense,blockedUntil+24);
        // A breakable obstruction gets a warning snarl. Save the full
        // scream and the wide jaw for the far face of the opening.
        if(block!=null)vocal(SNARL);
        else{act(ROARING,18);vocal(ANGER);}
        frustrations++;
        return true;
    }
    private boolean mine(ServerLevel l){
        if(!Vorax.BREAK.get()||goal==null||connected&&edge!=null)return false;
        var hit=obstruction(l);
        if(hit==null||!nearRouteObstruction(hit.getBlockPos()))return false;
        var pos=doorBase(l,hit.getBlockPos());var state=l.getBlockState(pos);
        if(!breakable(l,pos,state))return false;
        if(!pos.equals(block)||state!=barricade){
            stopMining();openedUntil=breachSettle=0;
            block=pos.immutable();barricade=state;
            doorGentle=state.getBlock() instanceof DoorBlock&&state.is(BlockTags.WOODEN_DOORS)&&
                !state.getValue(DoorBlock.OPEN)&&curious()&&prey!=null&&
                socialMemory.familiar(prey.getUUID())&&socialMemory.knowsDoor(prey.getUUID(),pos);
            doorInspectUntil=doorGentle?tickCount+24:0;
            nextHit=doorGentle?doorInspectUntil+DRAW:tickCount+17;
            clearPath();
            Vec3 plane=hit.getLocation(),center=Vec3.atCenterOf(pos);
            Direction.Axis axis=hit.getDirection().getAxis();
            Vec3 offset=new Vec3(axis==Direction.Axis.X?plane.x:center.x,
                axis==Direction.Axis.Y?plane.y:center.y,axis==Direction.Axis.Z?plane.z:center.z).subtract(position());
            entityData.set(PLUG,block);
            entityData.set(CONTACT,offset.toVector3f());
            if(frustrated())nextHit+=18;
        }
        face(Vec3.atCenterOf(pos));
        int doorDraw=DRAW;
        int doorBeat=doorGentle?30:BEAT;
        int doorBlows=doorGentle?6:BLOWS;
        if(doorGentle&&tickCount<doorInspectUntil){
            if(action()!=LISTEN)act(LISTEN,doorInspectUntil-tickCount);
            return true;
        }
        if(nextHit-tickCount==doorDraw){
            entityData.set(STRIKE_TICK,(int)l.getGameTime()+DRAW);
            act(POUND,20);
        }
        if(tickCount>=nextHit){
            if(!ForgeEventFactory.onEntityDestroyBlock(this,pos,state)){stopMining();return false;}
            nextHit=tickCount+doorBeat;strikes++;
            var v=hit.getLocation();
            // Carry the impulse through the face. The last heard clue
            // can be the barricade itself, so use the entry face of the
            // physical hit rather than the current tracking waypoint.
            Direction out=hit.getDirection().getOpposite();
            l.broadcastEntityEvent(this,(byte)(CHIP-6*(strikes-1)-out.get3DDataValue()));
            l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),v.x,v.y,v.z,5+strikes,.19,.18,.19,.10);
            if(!isSilent()){
                boolean last=strikes==doorBlows;
                var boom=SoundEvents.ANVIL_LAND;
                l.playSound(null,v.x,v.y,v.z,boom,SoundSource.HOSTILE,last?2.95f:2.24f,.87f-.046f*strikes);
                if(!last)l.playSound(null,v.x,v.y,v.z,state.getSoundType(l,pos,this).getBreakSound(),
                    SoundSource.HOSTILE,.68f+.14f*strikes,.72f);
            }
            if(strikes==doorBlows){
                stopMining();
                if(l.getBlockState(pos)==state&&l.destroyBlock(pos,true,this)){
                    if(state.getBlock() instanceof DoorBlock)socialMemory.forgetDoor(pos);
                    Encounter.of(l).plugs.remove(pos);breachUntil=tickCount+26;listen(l);
                    // Replacing the plug or breaking another one supersedes this lip.
                    if(out.getAxis().isHorizontal()){
                        breachOut=out;openedUntil=tickCount+140;breachSettle=0;
                        ambush=null;cling=false;nextCry=Math.max(nextCry,tickCount+35);
                    }
                }
                clearPath();
            }else l.destroyBlockProgress(getId(),block,(10*strikes-1)/(doorBlows-1));
        }
        return true;
    }
    private boolean lowPosture(){
        return body()==LOW||body()==BENT||side()!=Direction.DOWN;
    }
    private boolean upright(){
        return !lowPosture()&&!bracing()&&entry()==0&&tickCount>=uprightAfter;
    }
    private boolean windBite(){
        if(curious()||!upright())return false;
        if(!valid(prey)||prey.position().subtract(position()).horizontalDistance()<BUFFER-.01||!see(prey)||prey.isInWater()||Impact.busy(prey)||getTarget()!=prey||
            side()!=Direction.DOWN||Math.abs(prey.getY()-getY())>.38||
            !space(SIZE[TALL].makeBoundingBox(position())))return false;
        biteStart=tickCount;biteTarget=prey;clamped=false;
        entityData.set(ARM,random.nextBoolean()?1:-1);
        nextBite=tickCount+360;closeTicks=0;clearPath();cling=false;
        entityData.set(STRIKE_TICK,(int)level().getGameTime()+CHOMP);
        act(BITE,CHOMP+9);attackAt=tickCount+CHOMP+34;
        face(prey.position());vocal(GROWL);return true;
    }
    private void abortBite(){
        lastGrip=null;
        if(clamped&&biteTarget!=null&&biteTarget.isAlive()){
            var effect=biteTarget.getEffect(Vorax.STUN.get());
            if(effect!=null&&!effect.isAmbient()&&effect.getDuration()<=CHOMP-CLASP+2)biteTarget.removeEffect(Vorax.STUN.get());
        }
        biteTarget=null;clamped=false;act(IDLE,0);closeTicks=0;attackAt=tickCount+26;
        lookAtPrey(false);
    }
    private void bite(){
        ServerPlayer p=biteTarget;
        int t=tickCount-biteStart;
        if(!valid(p)||p!=prey||p.isPassenger()||p.isInWater()||getTarget()!=p||!see(p)||
            (!clamped&&(distanceToSqr(p)>2.04*2.04||Impact.busy(p)))||
            (clamped&&p.position().distanceToSqr(lastGrip)>1.44)){
            abortBite();return;
        }
        lookAtPrey(true);
        if(t<CLASP){face(p.position());if(stable())makeRoom();return;}
        if(!clamped&&p.position().subtract(position()).horizontalDistance()<BUFFER-.01){abortBite();return;}
        if(!clamped){
            gripStart=p.position();
            forward=gripStart.subtract(position()).multiply(1,0,1).normalize();
            if(forward.lengthSqr()<.5){abortBite();return;}
            lastGrip=gripStart;
            biteHeight=0;
            // Keep the player outside the snout while lifting. Reserve the
            // full swept volume, including the final draw into the mouth.
            gripEnd=position().add(forward.scale(1.16));
            for(double y:new double[]{1.41,1.14,.91,.68}){
                Vec3 apex=position().add(forward.scale(GRASP)).add(0,y,0);
                if(space(p.getBoundingBox().expandTowards(apex.subtract(gripStart))
                    .minmax(p.getBoundingBox().move(gripEnd.add(0,y,0).subtract(gripStart))))){
                    biteHeight=y;break;
                }
            }
            if(biteHeight==0){abortBite();return;}
            if(Vorax.FOCUS.get()>0)entityData.set(CAPTIVE,p.getId());
            clamped=true;Impact.stun(p,CHOMP-CLASP+2);vocal(SNATCH);
        }
        face(position().add(forward));
        double thrust=smooth((t-CRUSH)/4.);
        double y=Mth.lerp(hoist(t),gripStart.y,getY()+biteHeight);
        Vec3 target=gripEnd.add(forward.scale((GRASP-1.16)*(1-thrust)));
        Vec3 to=gripStart.lerp(target,smooth((t-CLASP)/8.)).with(Direction.Axis.Y,y);
        if(!space(p.getBoundingBox().expandTowards(to.subtract(p.position())))){abortBite();return;}
        lastGrip=to;
        carry(p,to);
        if(t<CHOMP)return;
        entityData.set(CAPTIVE,-1);
        biteTarget=null;lastGrip=null;clamped=false;lookAtPrey(false);
        if(!isSilent())level().playSound(null,p.getX(),p.getEyeY(),p.getZ(),Vorax.BITE.get(),SoundSource.HOSTILE,2.65f,.74f);
        // A completed execution has one death, without a normal swipe, a
        // secondary impact roll, or a held status carrying into respawn.
        p.removeEffect(Vorax.STUN.get());
        p.setHealth(0);
        Impact.consumeHead(p);
        p.die(damageSources().mobAttack(this));
        setTarget(null);
    }
    private void attack(){
        if(curious()&&!provoked)return;
        if(lowPosture()){
            if(entry()!=0||bracing())return;
            // Grounded jaws only. This is a normal hit, distinct from the rare lift and execution.
            strikeTarget=prey;hitAt=tickCount+BITE_CONTACT;
            entityData.set(STRIKE_TICK,(int)level().getGameTime()+BITE_CONTACT);
            act(SNAP,SNAP_TIME);attackAt=tickCount+39;
            return;
        }
        if(!upright())return;
        if(closeTicks>=CLOSE_TICKS&&tickCount>=nextBite&&random.nextInt(100)<7&&windBite())return;
        int grabChance=Vorax.GRABS.get();
        if(curious())grabChance=Math.max(3,grabChance/7);
        else if(aggressive())grabChance=Math.min(90,grabChance*2);
        if(tickCount>=nextGrab&&side()==Direction.DOWN&&random.nextInt(100)<grabChance&&!Impact.busy(prey)&&lift(random.nextInt(Impact.Style.values().length))){
            nextGrab=tickCount+(aggressive()?125:curious()?260:190);return;
        }
        beginStrike(selectStrike());
    }

    private int selectStrike(){
        // A planted target gives enough time for a committed high blow or a
        // sideways bite. A runner is easier to catch with an extended hook.
        boolean planted=stationary>=7||hits>0&&tickCount<=hitUntil||prey.isBlocking();
        if(prey.isBlocking()&&lastStrike!=HAMMER)return HAMMER;
        int hammer=planted&&lastStrike!=HAMMER?5:0;
        int bite=lastStrike==MAUL?0:planted?4:2;
        int hook=lastStrike==REEL?0:planted?2:4;
        int rake=planted||lastStrike==SWIPE?0:4;
        int pick=random.nextInt(hammer+bite+hook+rake);
        if(pick<hammer)return HAMMER;
        if(pick<hammer+bite)return MAUL;
        return pick<hammer+bite+hook?REEL:SWIPE;
    }
    private void beginStrike(int move){
        lastStrike=move;
        entityData.set(ARM,-swingSide());
        strikeTarget=prey;commitment=prey.position();
        int draw=windup(move),duration=draw+recovery(move);
        hitAt=tickCount+draw;
        entityData.set(STRIKE_TICK,(int)level().getGameTime()+draw);
        act(move,duration);attackAt=tickCount+duration+(move==REEL?3:9);
        vocal(switch(move){case HAMMER->ANGER;case REEL->SNARL;case MAUL->SNATCH;default->GROWL;});
    }
    private void advanceStrike(){
        if(!upright()){act(IDLE,0);strikeTarget=null;return;}
        boolean sight=valid(prey)&&see(prey);
        lookAtPrey(sight);
        if(!sight||prey.isInWater())closeTicks=0;
        else if(getTarget()==prey&&distanceToSqr(prey)<1.98*1.98)closeTicks=Math.min(CLOSE_TICKS,closeTicks+1);
        else closeTicks=0;
        ServerPlayer p=strikeTarget;
        if(p==null)return;
        int move=action();
        boolean exposed=sight&&p==prey&&getTarget()==p&&!p.isInWater();
        if(tickCount<hitAt){
            // The shoulders commit first. The eyes can still follow a dodge.
            if(exposed&&hitAt-tickCount>(move==HAMMER?9:move==MAUL?6:4))commitment=p.position();
            face(commitment);
            if(exposed&&stable())makeRoom();
            return;
        }
        strikeTarget=null; // Spend the attempt, including misses, exactly once.
        if(!exposed)return;
        double reach=move==REEL?2.58:move==HAMMER?2.22:2.04;
        double radius=move==HAMMER?.91:move==MAUL?1.03:1.42;
        Vec3 aim=p.position().add(0,Math.min(p.getEyeHeight(),move==REEL?.78:1.34),0);
        if(distanceToSqr(p)>reach*reach||p.position().subtract(commitment).horizontalDistanceSqr()>radius*radius||
            getViewVector(1).dot(p.position().subtract(position()).normalize())<-.05||
            !Encounter.clear(level(),getEyePosition(),aim,this))return;
        if(move==SWIPE){doHurtTarget(p);return;}
        DamageSource source=damageSources().mobAttack(this);
        boolean shield=move==HAMMER&&p.isBlocking()&&p.isDamageSourceBlocked(source);
        float power=(float)getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean landed=p.hurt(source,power*(move==HAMMER?1.5f:move==MAUL?1.28f:1));
        if(shield&&p.isBlocking())p.disableShield(true);
        if(!landed&&!shield)return;
        if(!isSilent())level().playSound(null,aim.x,aim.y,aim.z,
            move==MAUL?Vorax.BITE.get():move==HAMMER?Vorax.CRACK.get():Vorax.GRIP.get(),
            SoundSource.HOSTILE,1.55f,move==REEL?.92f:.79f);
        if(!landed||!p.isAlive())return;
        Vec3 away=p.position().subtract(position()).multiply(1,0,1);
        if(move==REEL){
            // Pull short of our own collider. A successful hook sets up the
            // next strike, but never teleports the player or locks movement.
            double pull=Mth.clamp((away.length()-BUFFER)*.32,0,.42)*(1-.6*p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            if(pull>0){
                p.setDeltaMovement(away.normalize().scale(-pull).add(0,.135,0));
                p.hurtMarked=true;
            }
        }else if(move==MAUL){
            p.knockback(1.24,-swingSide()*away.z,swingSide()*away.x);
            p.hurtMarked=true;
        }else{
            p.knockback(.9,-away.x,-away.z);
            p.hurtMarked=true;
        }
    }
    private boolean lift(int roll){
        if(!upright())return false;
        Vec3 d=prey.position().subtract(position()).multiply(1,0,1).normalize();
        if(prey.position().subtract(position()).horizontalDistance()<BUFFER-.01||d.lengthSqr()<.5||Math.abs(prey.getY()-getY())>.5||!space(SIZE[TALL].makeBoundingBox(position())))return false;
        gripStart=prey.position();forward=d;
        int sign=roll==Impact.Style.RIGHT.ordinal()?-1:roll==Impact.Style.LEFT.ordinal()?1:random.nextBoolean()?1:-1;
        // Extend the grasp away from the snout before the body rises.
        // Decline the pickup rather than shorten it against a wall.
        Vec3 base=position().add(d.scale(GRASP));
        boolean gentle=curious();
        gripEnd=base.add(0,gentle?.55:.82,0);
        if(!space(prey.getBoundingBox().expandTowards(gripEnd.subtract(gripStart)))||!see(prey))return false;
        choice=gentle?new Impact.Cast(Impact.Style.ARC,d.scale(.30).add(0,.16,0)):
            Impact.choose(prey,gripEnd,d,roll);
        boolean slam=!gentle&&choice.style()==Impact.Style.SLAM;
        if(slam){
            for(double high:new double[]{2.16,1.88,1.46,1.14,1.0}){
                Vec3 raised=base.add(0,high,0);
                if(space(prey.getBoundingBox().expandTowards(raised.subtract(gripStart)))){gripEnd=raised;break;}
            }
        }
        entityData.set(ARM,sign);cast(choice.velocity());
        heldFor=gentle?24:slam?SLAM_LIFT:LIFT;
        gentleRelease=gentle;
        entityData.set(STRIKE_TICK,(int)level().getGameTime()+heldFor);
        held=prey;heldTicks=0;act(HOLD,heldFor+1);Impact.stun(prey,heldFor+1);
        entityData.set(CAPTIVE,random.nextInt(100)<Vorax.FOCUS.get()?prey.getId():-1);
        face(prey.position());lookAtPrey(true);
        vocal(SNARL);return true;
    }
    private static void carry(ServerPlayer p,Vec3 to){
        // Send only a position correction. Relative rotations with the current
        // server angles encode *zero* mouse movement on the wire.
        p.resetFallDistance();p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(to.x,to.y,to.z,p.getYRot(),p.getXRot(),RelativeMovement.ROTATION);
    }
    private void hold(){
        if(!valid(held)||Impact.downed(held)||held.isPassenger()||held.isInWater()||distanceToSqr(held)>12||!see(held)){
            lookAtPrey(false);held=null;act(IDLE,0);attackAt=tickCount+20;return;
        }
        heldTicks++;
        face(position().add(forward));
        double progress=smooth((heldTicks-7)/12.);
        Vec3 p=gripStart.lerp(gripEnd,smooth((heldTicks-1)/7.))
            .with(Direction.Axis.Y,Mth.lerp(progress,gripStart.y,gripEnd.y));
        if(!space(held.getBoundingBox().expandTowards(p.subtract(held.position())))){
            held=null;attackAt=tickCount+18;act(IDLE,0);return;
        }
        carry(held,p);
        if(heldTicks>=heldFor){
            if(gentleRelease){
                Impact.releaseGently(held,forward.scale(.30).add(0,.16,0));
                held=null;choice=null;gentleRelease=false;
                entityData.set(CAPTIVE,-1);lookAtPrey(false);
                gentleEscape=true;stage(Phase.FLEE);withdrawUntil=tickCount+8;quietUntil=tickCount+200;
                return;
            }
            act(RELEASE,16);vocal(THROW);attackAt=tickCount+58;
            cast(Impact.throwPlayer(this,held,choice));held=null;choice=null;
        }
    }

    private static final class HunterPart extends PartEntity<Hunter> {
        private final HitRegion region;
        private EntityDimensions size=EntityDimensions.scalable(.002f,.002f);
        private boolean pickable=true;

        HunterPart(Hunter parent,HitRegion region){
            super(parent);
            this.region=region;
            setNoGravity(true);
            refreshDimensions();
        }

        /**
         * Entity#getBoundingBox is final. Use a centered, conservative square
         * broad-phase box around the exact oriented mesh bounds; the server's
         * AnatomyPose ray test remains the narrow phase and rejects false hits.
         */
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
}
