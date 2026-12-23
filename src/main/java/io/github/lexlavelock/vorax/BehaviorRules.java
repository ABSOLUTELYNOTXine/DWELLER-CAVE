package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;

/** Pure policy predicates shared by the server AI and deterministic checks. */
final class BehaviorRules {
    private BehaviorRules(){}

    static boolean mayAcquireReplacement(boolean currentPreyValid){
        return !currentPreyValid;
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

    /** Uniform full-circle angular offset for an aggressive flank candidate. */
    static double aggressiveFlankOffset(double sample){
        if(!Double.isFinite(sample))return 0;
        double unit=Math.max(0,Math.min(Math.nextDown(1.0),sample));
        return (unit-.5)*Math.PI*2.0;
    }
}
