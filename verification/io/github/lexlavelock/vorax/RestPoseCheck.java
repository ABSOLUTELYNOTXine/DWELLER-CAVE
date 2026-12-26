package io.github.lexlavelock.vorax;

/** Deterministic bounds and release checks for the procedural idle gesture layer. */
public final class RestPoseCheck {
    private RestPoseCheck(){}

    public static void main(String[] args){
        for(long seed=0;seed<12;seed++){
            RestPose pose=new RestPose(seed);
            for(int tick=0;tick<5;tick++)pose.update(1,true,0.4f);
            require(quiet(pose),"Insufficient torso clearance must keep idle gestures dormant.");

            float peak=0;
            for(int tick=0;tick<120;tick++){
                pose.update(1,true,1);
                float value=magnitude(pose);
                peak=Math.max(peak,value);
                require(finite(pose),"Idle gesture state must remain finite.");
                require(value<=1.0001f,"Idle gesture output exceeds the normalized channel range: seed "+seed+", tick "+tick+", magnitude "+value);
            }
            require(peak>.04f,"A free standing pose eventually produces an upper-body gesture.");

            for(int tick=0;tick<30;tick++)pose.update(1,false,1);
            require(quiet(pose),"Leaving the standing pose must release every gesture channel.");
        }
        System.out.println("PASS deterministic idle gestures, clearance gating and release");
    }

    private static float magnitude(RestPose p){
        return Math.max(Math.max(Math.abs(p.ear),Math.abs(p.bow)),
            Math.max(Math.max(Math.abs(p.weight),Math.abs(p.sink)),
            Math.max(Math.max(Math.abs(p.shoulder),Math.abs(p.reach)),
            Math.max(Math.abs(p.twist),Math.abs(p.hand)))));
    }
    private static boolean finite(RestPose p){
        return Float.isFinite(p.ear)&&Float.isFinite(p.bow)&&Float.isFinite(p.focus)
            &&Float.isFinite(p.weight)&&Float.isFinite(p.sink)&&Float.isFinite(p.shoulder)
            &&Float.isFinite(p.reach)&&Float.isFinite(p.twist)&&Float.isFinite(p.hand);
    }
    private static boolean quiet(RestPose p){return magnitude(p)<.0001f;}
    private static void require(boolean valid,String message){
        if(!valid)throw new AssertionError(message);
    }
}
