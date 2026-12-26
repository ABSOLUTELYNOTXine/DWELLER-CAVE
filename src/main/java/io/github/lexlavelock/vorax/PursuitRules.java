package io.github.lexlavelock.vorax;

/** Pure selection limits for a quarry chosen after a successful throw. */
public final class PursuitRules {
    private PursuitRules(){}

    public static boolean followUpCandidate(boolean creative,boolean justThrown,boolean wet,
            boolean current,double distanceSquared,int evidenceAge,boolean visible,long soundAge){
        if(creative||justThrown||wet)return false;
        if(current)return evidenceAge<60&&distanceSquared<32*32;
        return distanceSquared<=24*24&&(visible||soundAge<=16);
    }
}
