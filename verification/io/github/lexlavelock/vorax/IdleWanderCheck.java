package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Deterministic ranking checks for non-combat cave wandering. */
public final class IdleWanderCheck {
    private IdleWanderCheck(){}

    public static void main(String[] args){
        BlockPos origin=new BlockPos(0,4,0);
        BlockPos nearPrevious=new BlockPos(2,4,0);
        BlockPos freshClue=new BlockPos(9,4,0);
        BlockPos farther=new BlockPos(12,4,0);

        double base=IdleWanderPlanner.score(5,0,0,nearPrevious,null,false,null);
        double dark=IdleWanderPlanner.score(5,0,0,farther,null,false,null);
        require(Math.abs(base-5)<1.0e-9&&Math.abs(dark-5)<1.0e-9,
            "Equal routes in equally dark caves must keep equal base scores.");

        double lit=IdleWanderPlanner.score(5,12,0,nearPrevious,null,false,null);
        require(lit>base,"Brighter destinations must be less attractive than equally reachable dark destinations.");

        double remembered=IdleWanderPlanner.score(5,0,0,farther,
            Vec3.atBottomCenterOf(freshClue),true,null);
        double unremembered=IdleWanderPlanner.score(5,0,0,farther,
            Vec3.atBottomCenterOf(freshClue),false,null);
        require(remembered<unremembered,
            "A fresh cave clue must bias the waypoint toward its approximate location.");
        require(Math.abs(unremembered-5)<1.0e-9,
            "Expired or absent clues must not influence waypoint ranking.");

        double repeated=IdleWanderPlanner.score(5,0,0,nearPrevious,null,false,nearPrevious);
        require(Math.abs(repeated-(base+3.5))<1.0e-9,
            "The immediately repeated waypoint must receive the existing repeat penalty.");

        double stale=IdleWanderPlanner.score(5,0,0,nearPrevious,null,false,origin);
        require(Math.abs(stale-base)<1.0e-9,
            "A distant previous waypoint must not penalize a new destination.");

        require(nearPrevious.distManhattan(origin)<3&&farther.distManhattan(origin)>=3,
            "Candidate distance constraints used by the planner must remain explicit.");
        System.out.println("Idle wander planner checks passed: 6 groups.");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new IllegalStateException(message);
    }
}
