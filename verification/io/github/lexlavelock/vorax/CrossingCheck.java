package io.github.lexlavelock.vorax;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Checks that screened crossings preserve the exact verified floor sequence. */
public final class CrossingCheck {
    private CrossingCheck(){}

    public static void main(String[] args){
        var points=new ArrayDeque<BlockPos>();
        points.add(new BlockPos(0,64,0));
        points.add(new BlockPos(0,64,-1));
        points.add(new BlockPos(1,64,-1));
        points.add(new BlockPos(2,64,-1));
        points.add(new BlockPos(3,65,-1));
        points.add(new BlockPos(3,65,0));
        var route=Surface.alongGround(points);
        require(route.reached(),"A verified crossing sequence must produce a route.");
        require(route.steps().size()==6,"The route must preserve every recorded destination and stair lip.");
        var step=route.steps().toArray(Surface.Step[]::new);
        require(step[0].pos().equals(new BlockPos(0,64,-1)),"The entrance begins at the first screened cell.");
        require(step[2].pos().equals(new BlockPos(2,64,-1)),"The exit cannot jump over the last covered bend.");
        require(step[3].pos().equals(new BlockPos(2,65,-1))&&step[3].grade()==1,
            "The ascent must include its supported approach lip.");
        require(step[4].pos().equals(new BlockPos(3,65,-1))&&step[4].grade()==0,
            "The ascent must complete on the upper tread.");
        require(step[5].pos().equals(new BlockPos(3,65,0)),
            "The route must retain the final opening beyond the obstruction.");

        var broken=new ArrayDeque<BlockPos>();
        broken.add(new BlockPos(0,64,0));
        broken.add(new BlockPos(0,64,-1));
        broken.add(new BlockPos(2,64,-1));
        require(!Surface.alongGround(broken).reached(),
            "A discontinuous shortcut must not become a route.");

        System.out.println("PASS screened crossing route sequence and discontinuity checks");
    }

    private static void require(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
}
