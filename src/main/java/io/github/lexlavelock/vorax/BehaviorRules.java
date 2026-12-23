package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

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

    /**
     * Snapshot one perceptual location for target ranking. A hidden player's
     * live coordinates are deliberately ignored; only a fresh sound or a
     * previously confirmed position may enter route scoring.
     */
    static Vec3 perceivedEvidencePoint(boolean visible,Vec3 livePosition,
                                       Vec3 rememberedPosition,Vec3 soundPosition){
        Vec3 point=visible?livePosition:soundPosition!=null?soundPosition:rememberedPosition;
        return finite(point)?point:null;
    }

    private static boolean finite(Vec3 point){
        return point!=null&&Double.isFinite(point.x)&&
            Double.isFinite(point.y)&&Double.isFinite(point.z);
    }
}
