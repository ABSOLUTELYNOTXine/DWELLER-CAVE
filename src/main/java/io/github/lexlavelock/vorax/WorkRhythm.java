package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/**
 * A short-lived cadence estimate for one confirmed mining bout.
 * It stores only timestamps and the sound location, never the player entity.
 */
final class WorkRhythm {
    private long impact=-1;
    private Vec3 vein;
    private int chain,period;

    long lastImpact(){return impact;}

    void breakHeard(long time,Vec3 point){
        if(point==null||time<=impact)return;
        long gap=time-impact;
        if(vein!=null&&gap<3&&point.distanceToSqr(vein)<=9)return;
        if(vein==null||gap<3||gap>42||point.distanceToSqr(vein)>9){
            chain=1;
            period=0;
        }else{
            int interval=(int)gap;
            if(chain>1&&Math.abs(interval-period)>Math.max(4,period/2)){
                chain=2;
                period=interval;
            }else{
                period=chain==1?interval:(period*2+interval+1)/3;
                chain=Math.min(6,chain+1);
            }
        }
        vein=point;
        impact=time;
    }

    boolean working(long now,Vec3 at){
        return chain>=3&&vein!=null&&now>=impact&&now-impact<=period+18&&
            vein.distanceToSqr(at)<36;
    }

    double approachSpeed(long now){
        long age=now-impact;
        int length=Math.max(4,Math.min(10,(period+1)/2));
        if(chain<3||age<0||age>=length)return 0;
        return .171*Math.min(1,Math.min((age+1)*.62,(length-age)*.48));
    }

    boolean missedBeat(long now){
        return chain>=3&&now>=impact&&now-impact>period+2;
    }

    int listeningTime(long now,Vec3 at){
        if(!missedBeat(now)||at==null||vein.distanceToSqr(at)>=36)return 0;
        int grace=Math.max(26,Math.min(52,2*period+8));
        return (int)Math.max(0,impact+period+grace-now);
    }

    void clear(){
        impact=-1;
        vein=null;
        chain=period=0;
    }
}
