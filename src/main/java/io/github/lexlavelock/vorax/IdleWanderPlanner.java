package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * Chooses a reachable, covered waypoint for targetless cave wandering.
 *
 * This planner never assigns prey, creates a sensory target, or invokes
 * combat behavior. It only ranks walkable destinations on the Surface graph.
 */
final class IdleWanderPlanner {
    private IdleWanderPlanner(){}

    record Result(BlockPos goal,int searches,int visited){
        Result{
            if(searches<0||visited<0)throw new IllegalArgumentException("Invalid wander search metrics");
            goal=goal==null?null:goal.immutable();
        }
    }

    static Result choose(ServerLevel level,Vec3 position,BlockPos origin,
                         BlockPos previousGoal,Vec3 clue,boolean clueFresh,
                         int budget,RandomSource random){
        if(level==null||position==null||origin==null||random==null)
            throw new IllegalArgumentException("Wander planner requires a level, origin, position and random source");
        if(budget<1)throw new IllegalArgumentException("Wander route budget must be positive");

        Surface graph=new Surface(level);
        BlockPos choice=null;
        double best=Double.POSITIVE_INFINITY;
        int searches=0,visited=0;

        for(int attempt=0;attempt<9;attempt++){
            double angle=random.nextDouble()*Math.PI*2;
            int radius=3+random.nextInt(6);
            BlockPos probe=BlockPos.containing(position.add(
                Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            BlockPos candidate=graph.nearFloor(probe,2);
            if(candidate==null||candidate.distManhattan(origin)<3||
                !graph.open(candidate)||!graph.open(candidate.above())||
                !graph.open(candidate.above(2))||level.canSeeSky(candidate))continue;

            Surface.Route route=graph.find(origin,candidate,false,budget);
            searches++;
            visited+=route.expanded();
            if(!route.reached()||route.steps().isEmpty()||route.steps().size()>14)continue;

            double tieBreak=random.nextDouble()*1.4;
            double score=score(route.cost(),
                level.getBrightness(LightLayer.BLOCK,candidate),
                tieBreak, candidate,clue,clueFresh,previousGoal);
            if(score<best){best=score;choice=candidate;}
        }
        return new Result(choice,searches,visited);
    }

    static double score(double routeCost,int blockLight,double tieBreak,
                        BlockPos candidate,Vec3 clue,boolean clueFresh,
                        BlockPos previousGoal){
        if(!Double.isFinite(routeCost)||routeCost<0||
            !Double.isFinite(tieBreak)||tieBreak<0||
            blockLight<0||blockLight>15||candidate==null)
            throw new IllegalArgumentException("Invalid wander candidate score inputs");
        double result=routeCost+blockLight*.18+tieBreak;
        if(clueFresh&&clue!=null)
            result+=Math.min(14,Vec3.atBottomCenterOf(candidate).distanceTo(clue)*.72);
        if(previousGoal!=null&&candidate.distSqr(previousGoal)<12)result+=3.5;
        return result;
    }
}
