package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Deterministic checks for observation-post eye anchors and ducking. */
public final class WatchPostCheck {
    private WatchPostCheck() {}

    public static void main(String[] args) {
        int orientations=0;
        for(Direction direction:new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
            Vec3 toward=Vec3.atLowerCornerOf(direction.getNormal());
            BlockPos feet=new BlockPos(7,64,-11);
            Vec3 base=Vec3.atBottomCenterOf(feet);
            WatchPost ground=new WatchPost(feet,base,toward,2.32,false);
            Vec3 standing=ground.eyes(base,0);
            Vec3 ducked=ground.eyes(base,WatchPost.DIP);
            require(Math.abs(standing.subtract(base).horizontalDistance()-.63)<1e-6,
                "A ground-post eye anchor must lean toward the sight opening.");
            require(Math.abs((standing.y-ducked.y)-WatchPost.DIP)<1e-6,
                "Ducking must lower the eye anchor by the defined dip.");
            require(ducked.subtract(base).dot(toward)>.62,
                "Ducking must not move the eyes behind the body pivot.");

            WatchPost hanging=new WatchPost(feet,base,toward,.47,true);
            Vec3 underRoof=hanging.eyes(base,0);
            require(Math.abs(underRoof.subtract(base).horizontalDistance()-.87)<1e-6,
                "A hanging-post eye anchor must extend beyond the head under the roof.");
            require(Math.abs(underRoof.y-(base.y+.47))<1e-6,
                "A hanging-post eye height must remain below the roof plane.");
            require(Math.abs(WatchPost.eyeHeight(Hunter.TALL)-2.44)<1e-6
                &&Math.abs(WatchPost.eyeHeight(Hunter.BENT)-1.48)<1e-6
                &&Math.abs(WatchPost.eyeHeight(Hunter.LOW)-.49)<1e-6
                &&Math.abs(WatchPost.eyeHeight(Hunter.LOOM)-3.42)<1e-6,
                "The observation eye must use the current anatomical body profile.");
            require(WatchPost.clearanceCells(2.44)==3&&WatchPost.clearanceCells(1.48)==2
                &&WatchPost.clearanceCells(.49)==1&&WatchPost.clearanceCells(3.42)==4,
                "Each body profile must require its complete collision volume.");
            orientations++;
        }
        System.out.println("PASS ground and hanging watch-post eye geometry in "+orientations+" orientations");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
