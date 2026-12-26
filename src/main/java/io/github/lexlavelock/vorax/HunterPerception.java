package io.github.lexlavelock.vorax;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Owns delayed visual recognition and exposure history shared with wildlife perception. */
final class HunterPerception {
    record PlayerSight(ServerPlayer player,double distanceSquared,VisionModel.Zone zone,
                       double alert,boolean currentPrey,boolean hasSeen,Hunter.Phase phase,
                       int lost,int tickCount,int attackerUntil,BehaviorProfile profile,
                       boolean clearSight){}

    record WildlifeSight(LivingEntity entity,double distanceSquared,VisionModel.Zone zone,
                         boolean clearSight,int tickCount,BehaviorProfile profile){}

    private static final class Exposure {
        int first,last;
        boolean started;
    }

    private final Map<Integer,Exposure> exposures=new HashMap<>();

    boolean recognizesPlayer(PlayerSight sight){
        ServerPlayer player=sight.player();
        double distance=sight.distanceSquared();
        double visualLimit=sight.zone()==VisionModel.Zone.PRIMARY?32*32:18*18;
        if(sight.zone()==VisionModel.Zone.OUTSIDE||distance>visualLimit||!sight.clearSight()){
            forget(player.getId());
            return false;
        }

        boolean primary=sight.zone()==VisionModel.Zone.PRIMARY;
        boolean following=sight.currentPrey()&&sight.hasSeen()&&
            sight.phase()==Hunter.Phase.HUNT&&sight.lost()<60;
        double sensitivity=BehaviorRules.recognitionSensitivity(sight.profile());
        boolean immediate=primary&&((sight.currentPrey()&&sight.tickCount()<sight.attackerUntil())||
            (player.isInvisible()?distance<=4:
                player.isCrouching()?distance<=9||sight.alert()>=(following?45:75)*sensitivity:
                sight.alert()>=(following?16:player.isSprinting()?32:75)*sensitivity||
                    distance<=(following?32*32:player.isSprinting()?22*22:3.5*3.5)/sensitivity));

        boolean exposed=!player.isInvisible()&&!player.isCrouching()&&distance<=visualLimit;
        if(!(immediate||exposed))return false;
        if(immediate)return true;

        int required=distance<=8*8?12:distance<=16*16?20:32;
        if(!primary)required+=24;
        required=BehaviorRules.exposureTicks(sight.profile(),required);
        return exposureReached(player.getId(),sight.tickCount(),15,required);
    }

    boolean recognizesWildlife(WildlifeSight sight){
        LivingEntity entity=sight.entity();
        double distance=sight.distanceSquared();
        double limit=sight.zone()==VisionModel.Zone.PRIMARY?28*28:16*16;
        if(sight.zone()==VisionModel.Zone.OUTSIDE||distance>limit||!sight.clearSight()){
            forget(entity.getId());
            return false;
        }

        boolean primary=sight.zone()==VisionModel.Zone.PRIMARY;
        if(primary&&(distance<=9*9||entity.getDeltaMovement().horizontalDistanceSqr()>.012))
            return true;

        int required=distance<=14*14?8:distance<=22*22?14:22;
        if(!primary)required+=16;
        if(sight.profile()==BehaviorProfile.AGGRESSIVE)required=Math.max(5,required*2/3);
        if(sight.profile()==BehaviorProfile.CURIOUS)required+=4;
        return exposureReached(entity.getId(),sight.tickCount(),12,required);
    }

    boolean exposureReached(int entityId,int tickCount,int resetGap,int requiredTicks){
        Exposure exposure=exposures.computeIfAbsent(entityId,key->new Exposure());
        if(!exposure.started||tickCount<exposure.last||tickCount-exposure.last>resetGap){
            exposure.first=tickCount;
            exposure.started=true;
        }
        exposure.last=tickCount;
        return tickCount-exposure.first>=requiredTicks;
    }

    void expire(int tickCount){
        exposures.values().removeIf(exposure->tickCount-exposure.last>15);
    }

    void forget(int entityId){exposures.remove(entityId);}
    boolean hasExposure(int entityId){return exposures.containsKey(entityId);}
}