package io.github.lexlavelock.vorax;

/** Selects one confirmed clue without mixing timestamps from different players. */
public final class SignalRules {
    private SignalRules(){}

    public static Encounter.Noise select(Encounter.Noise work,Encounter.Noise sound,
            Encounter.Noise step,long after,long heardAt,long now,
            boolean workAudible,boolean soundAudible,boolean stepAudible){
        if(fresh(work,after,heardAt,now)&&now-work.time()<=5&&workAudible)return work;
        Encounter.Noise best=null;
        if(fresh(work,after,heardAt,now)&&workAudible)best=work;
        if(sound!=null&&!same(sound,work)&&fresh(sound,after,heardAt,now)&&soundAudible
            &&(best==null||sound.time()>best.time()))best=sound;
        if(step!=null&&!same(step,work)&&!same(step,sound)
            &&fresh(step,after,heardAt,now)&&stepAudible
            &&(best==null||step.time()>best.time()))best=step;
        return best;
    }

    private static boolean fresh(Encounter.Noise sound,long after,long heardAt,long now){
        return sound!=null&&sound.time()>after&&sound.time()>heardAt&&sound.time()<=now;
    }

    private static boolean same(Encounter.Noise a,Encounter.Noise b){
        return a!=null&&b!=null&&(a==b||a.equals(b));
    }
}
