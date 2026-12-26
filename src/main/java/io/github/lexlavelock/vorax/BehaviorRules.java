package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Pure policy predicates shared by the server AI and deterministic checks. */
final class BehaviorRules {
    private BehaviorRules(){}

    /** Head-led turning: the eyes/head track the bearing while the root follows at a bounded rate. */
    static float rootTurnYaw(float currentYaw,float targetYaw,boolean stalking){
        float delta=Mth.wrapDegrees(targetYaw-currentYaw);
        float maximum=stalking?13f:26f;
        return currentYaw+Mth.clamp(delta*.52f,-maximum,maximum);
    }

    static float headTurnYaw(float currentHeadYaw,float targetYaw){
        return Mth.approachDegrees(currentHeadYaw,targetYaw,33f);
    }

    static boolean mayAcquireReplacement(boolean currentPreyValid){
        return !currentPreyValid;
    }

    static boolean mayAcquireWildlife(boolean hasPlayerPrey){
        return !hasPlayerPrey;
    }

    static boolean idleWanderRouteExhausted(BlockPos goal,BlockPos planned,boolean connected,
                                             boolean hasEdge,boolean hasSteps){
        return goal!=null&&goal.equals(planned)&&!connected&&!hasEdge&&!hasSteps;
    }

    /** Sparse pauses keep targetless movement from becoming a continuous patrol loop. */
    static int idleWanderPauseAction(int roll){
        return switch(Math.floorMod(roll,12)){
            case 0 -> Hunter.SNIFF;
            case 1,2,3,4 -> Hunter.LISTEN;
            default -> Hunter.IDLE;
        };
    }

    static int nextListeningSide(int current){
        return current<0?1:-1;
    }

    /** Reward a candidate cave waypoint behind the player's current facing direction. */
    static double aggressiveFlankBonus(double candidateAngle,double playerLookAngle){
        if(!Double.isFinite(candidateAngle)||!Double.isFinite(playerLookAngle))return 0;
        double rearAlignment=Math.cos(candidateAngle-playerLookAngle-Math.PI);
        return Math.max(0,Math.min(1,rearAlignment))*7.0;
    }

    /** Horizontal look bearing in world X/Z coordinates, matching VisionModel and Entity yaw. */
    static double horizontalLookAngle(double lookX,double lookZ,double yawDegrees){
        if(Double.isFinite(lookX)&&Double.isFinite(lookZ)&&lookX*lookX+lookZ*lookZ>1.0e-12)
            return Math.atan2(lookZ,lookX);
        if(!Double.isFinite(yawDegrees))return 0;
        double angle=Math.PI*.5+Math.toRadians(yawDegrees);
        return Math.atan2(Math.sin(angle),Math.cos(angle));
    }

    /** True only inside a 120-degree cone centred on the player's rear hemisphere. */
    static boolean isBehindPlayer(double hunterBearing,double playerLookAngle){
        return Double.isFinite(hunterBearing)&&Double.isFinite(playerLookAngle)&&
            Math.cos(hunterBearing-playerLookAngle)<=-.5+1.0e-12;
    }

    static int cornerPeekDelay(BehaviorProfile profile,int roll){
        int offset=Math.floorMod(roll,10);
        return profile==BehaviorProfile.AGGRESSIVE?6+offset%4:17+offset;
    }

    static int cornerPeekDuration(BehaviorProfile profile,int roll){
        int offset=Math.floorMod(roll,45);
        return profile==BehaviorProfile.AGGRESSIVE?22+offset%9:72+offset;
    }

    static int cornerPeekPlantLead(BehaviorProfile profile){
        return profile==BehaviorProfile.AGGRESSIVE?2:10;
    }

    static int cornerPeekNoticeTicks(BehaviorProfile profile){
        return profile==BehaviorProfile.AGGRESSIVE?3:12;
    }
    static int cornerPeekFreezeTicks(){return 6;}

    static boolean shouldFreezeMicroPeek(BehaviorProfile profile,boolean microPeek,
                                         int eyeTicks,int freezeUntil){
        return profile==BehaviorProfile.AGGRESSIVE&&microPeek&&
            eyeTicks>=cornerPeekNoticeTicks(profile)&&freezeUntil==0;
    }

    /** Allow the previous peek to retract fully before choosing another cover point. */
    static int aggressiveMicroPeekRetryDelay(){return 28;}

    static double watchMultiplier(BehaviorProfile profile){
        return switch(profile){
            case CURIOUS -> 1.6;
            case ORDINARY -> 1.0;
            case AGGRESSIVE -> .52;
        };
    }

    static double recognitionSensitivity(BehaviorProfile profile){
        return profile==BehaviorProfile.AGGRESSIVE?.72:1.0;
    }

    static int exposureTicks(BehaviorProfile profile,int requiredTicks){
        return profile==BehaviorProfile.AGGRESSIVE?Math.max(5,requiredTicks*2/3):requiredTicks;
    }

    static int evidenceMemoryTicks(BehaviorProfile profile,int baseTicks,boolean familiar){
        return switch(profile){
            case CURIOUS -> familiar?baseTicks*2:baseTicks+baseTicks/2;
            case ORDINARY -> baseTicks;
            case AGGRESSIVE -> baseTicks+baseTicks/2;
        };
    }

    static int startleRetreatChance(BehaviorProfile profile,boolean familiar){
        return profile==BehaviorProfile.CURIOUS?(familiar?88:72):0;
    }

    static boolean calmRequiresProvocation(BehaviorProfile profile){
        return profile==BehaviorProfile.CURIOUS;
    }

    static boolean aggressiveEarlyHunt(BehaviorProfile profile,boolean visible,double gap,int phaseAge){
        return profile==BehaviorProfile.AGGRESSIVE&&visible&&gap<28&&phaseAge>=10;
    }

    static boolean aggressiveCloseChallenge(BehaviorProfile profile,boolean visible,double gap,int phaseAge){
        return profile==BehaviorProfile.AGGRESSIVE&&visible&&gap<25&&phaseAge>=10;
    }

    static boolean returnToStalkAfterStandoff(BehaviorProfile profile,boolean provoked){
        return profile==BehaviorProfile.CURIOUS&&!provoked;
    }

    static boolean mayRetreatFromCombat(BehaviorProfile profile,double healthFraction){
        return profile!=BehaviorProfile.AGGRESSIVE||healthFraction<=.25;
    }

    static boolean mayAttack(BehaviorProfile profile,boolean provoked){
        return profile!=BehaviorProfile.CURIOUS||provoked;
    }

    static int grabChance(BehaviorProfile profile,int baseChance){
        return switch(profile){
            case CURIOUS -> Math.max(3,baseChance/7);
            case ORDINARY -> baseChance;
            case AGGRESSIVE -> Math.min(90,baseChance*2);
        };
    }

    static int grabCooldown(BehaviorProfile profile){
        return switch(profile){
            case CURIOUS -> 260;
            case ORDINARY -> 190;
            case AGGRESSIVE -> 125;
        };
    }

    static int aggressiveFlankRouteChecks(int candidateCount){
        return Math.max(0,Math.min(3,candidateCount));
    }

    /** Longer connected routes receive more time, with a hard 320-tick ceiling. */
    static int aggressiveFlankDeadlineTicks(int routeSteps){
        int steps=Math.min(100,Math.max(0,routeSteps));
        return Math.min(320,Math.max(160,60+steps*6));
    }

    /** Uniform full-circle angular offset for an aggressive flank candidate. */
    static double aggressiveFlankOffset(double sample){
        if(!Double.isFinite(sample))return 0;
        double unit=Math.max(0,Math.min(Math.nextDown(1.0),sample));
        return (unit-.5)*Math.PI*2.0;
    }
}
