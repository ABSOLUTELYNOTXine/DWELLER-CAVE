package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Regression checks for confirmed circular footsteps and false-loop rejection. */
public final class HuntingTrailCheck {
    private HuntingTrailCheck() {}

    public static void main(String[] args) {
        HuntingTrail loop=new HuntingTrail();
        double[][] square={
            {0,0},{2,0},{4,0},{6,0},{6,2},{6,4},{6,6},
            {4,6},{2,6},{0,6},{0,4},{0,2},{0,0},{2,0}
        };
        for(int i=0;i<square.length;i++)
            loop.contact(i*6,new Vec3(square[i][0],0,square[i][1]));
        HuntingTrail.Loop circuit=loop.takeLoop(98);
        require(circuit!=null,"A repeated square circuit must be recognized.");
        require(circuit.exit().distanceTo(new Vec3(2,0,0))<.001,
            "The loop exit must be the latest confirmed footstep.");
        boolean recordedAhead=false;
        for(double[] point:square){
            if(circuit.ahead().distanceTo(new Vec3(point[0],0,point[1]))<.001){
                recordedAhead=true;
                break;
            }
        }
        require(recordedAhead&&!circuit.ahead().equals(circuit.exit()),
            "The interception point must be a separate, previously recorded point on the arc.");
        require(loop.takeLoop(99)==null,"A loop may be consumed only once.");

        HuntingTrail line=new HuntingTrail();
        for(int i=0;i<14;i++)line.contact(i*6,new Vec3(i*2,0,0));
        require(line.takeLoop(98)==null,"A straight corridor must not be classified as a loop.");

        HuntingTrail backtrack=new HuntingTrail();
        for(int i=0;i<7;i++)backtrack.contact(i*6,new Vec3(i*2,0,0));
        for(int i=1;i<=7;i++)backtrack.contact((7+i)*6,new Vec3((7-i)*2,0,0));
        require(backtrack.takeLoop(120)==null,"Walking back along the same corridor is not a circuit.");

        HuntingTrail stale=new HuntingTrail();
        for(int i=0;i<square.length;i++)stale.contact(i*6,new Vec3(square[i][0],0,square[i][1]));
        require(stale.takeLoop(200)==null,"An interception clue older than 24 ticks must expire.");

        HuntingTrail gap=new HuntingTrail();
        gap.contact(0,new Vec3(0,0,0));
        gap.contact(200,new Vec3(2,0,0));
        require(gap.takeLoop(200)==null,"A long gap must reset the previous route.");

        System.out.println("PASS hunting trail circuit, backtrack, stale and gap checks");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
