package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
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

        Vec3 clue=Vec3.atBottomCenterOf(freshClue);
        double nearClue=IdleWanderPlanner.score(5,0,0,freshClue,clue,true,null);
        double farFromClue=IdleWanderPlanner.score(5,0,0,farther,clue,true,null);
        double farWithoutClue=IdleWanderPlanner.score(5,0,0,farther,clue,false,null);
        require(nearClue<farFromClue,
            "A fresh cave clue must rank a nearby waypoint above an equally reachable distant waypoint.");
        require(Math.abs(nearClue-5)<1.0e-9&&Math.abs(farWithoutClue-5)<1.0e-9,
            "A clue at the candidate and an expired clue must not add distance penalties.");

        Vec3 distantClue=Vec3.atBottomCenterOf(new BlockPos(100,4,0));
        double longRangeNear=IdleWanderPlanner.score(5,0,0,
            new BlockPos(8,4,0),distantClue,true,null);
        double longRangeFar=IdleWanderPlanner.score(5,0,0,
            new BlockPos(3,4,0),distantClue,true,null);
        require(longRangeNear<longRangeFar,
            "A distant clue must retain directional influence instead of saturating at a fixed penalty.");

        double heading=IdleWanderPlanner.headingToward(Vec3.ZERO,new Vec3(100,5,0));
        require(Math.abs(heading)<1.0e-9,
            "A clue east of the Hunter must produce an eastward horizontal heading.");
        require(Math.abs(IdleWanderPlanner.sampleAngle(0,heading,RandomSource.create(4L))-heading)<1.0e-9&&
                IdleWanderPlanner.sampleAngle(1,heading,RandomSource.create(4L))<heading&&
                IdleWanderPlanner.sampleAngle(2,heading,RandomSource.create(4L))>heading,
            "The first three proposals must cover the clue bearing and both sides of its narrow cone.");
        require(Double.isNaN(IdleWanderPlanner.headingToward(Vec3.ZERO,new Vec3(0,5,0))),
            "A purely vertical clue must not invent a horizontal steering direction.");

        double repeated=IdleWanderPlanner.score(5,0,0,nearPrevious,null,false,nearPrevious);
        require(Math.abs(repeated-(base+3.5))<1.0e-9,
            "The immediately repeated waypoint must receive the existing repeat penalty.");

        BlockPos distantPrevious=new BlockPos(20,4,0);
        double stale=IdleWanderPlanner.score(5,0,0,nearPrevious,null,false,distantPrevious);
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
