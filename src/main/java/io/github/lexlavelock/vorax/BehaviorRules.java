package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;

/** Pure policy predicates shared by the server AI and deterministic checks. */
final class BehaviorRules {
    private BehaviorRules(){}

    static boolean mayScanForReplacement(boolean retreat,boolean standoff,boolean covered,boolean preyValid){
        return !preyValid;
    }

    static boolean mayAcquireWildlife(boolean hasPlayerPrey){
        return !hasPlayerPrey;
    }

    static boolean freshEvidence(long evidenceTime,long consumedTime,long now,long lifetime){
        return evidenceTime>consumedTime&&evidenceTime<=now&&now-evidenceTime<=lifetime;
    }

    static boolean idleWanderRouteExhausted(BlockPos goal,BlockPos planned,boolean connected,
                                             boolean hasEdge,boolean hasSteps){
        return goal!=null&&goal.equals(planned)&&!connected&&!hasEdge&&!hasSteps;
    }

    /** A proximity cue may use only the last evidence point, never a hidden entity position. */
    static boolean nearbyCueWithinRememberedRange(double rememberedGap){
        return Double.isFinite(rememberedGap)&&rememberedGap>=0&&rememberedGap<=9.0;
    }

    static boolean mayInvestigateRememberedDoor(boolean familiar,boolean hasEvidence,
                                                 int evidenceAge,int memoryTicks){
        return familiar&&hasEvidence&&evidenceAge>=0&&memoryTicks>=0&&evidenceAge<=memoryTicks;
    }
}
