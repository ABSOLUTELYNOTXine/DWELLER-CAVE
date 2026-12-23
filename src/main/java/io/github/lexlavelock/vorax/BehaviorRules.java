package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;

/** Pure policy predicates shared by the server AI and deterministic checks. */
final class BehaviorRules {
    private BehaviorRules(){}

    static boolean mayScanForReplacement(boolean retreat,boolean standoff,boolean covered,boolean preyValid){
        return !preyValid||!retreat&&!standoff&&!covered;
    }

    static boolean idleWanderRouteExhausted(BlockPos goal,BlockPos planned,boolean connected,
                                             boolean hasEdge,boolean hasSteps){
        return goal!=null&&goal.equals(planned)&&!connected&&!hasEdge&&!hasSteps;
    }
}
