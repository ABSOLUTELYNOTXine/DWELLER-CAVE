package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Geometry and scoring for a connected-cave cut-off behind a moving player. */
final class AggressiveFlank {
    private AggressiveFlank(){}

    static Vec3 heading(Vec3 view,Vec3 movement,Vec3 toHunter){
        Vec3 look=horizontal(view);
        Vec3 travel=horizontal(movement);
        Vec3 fallback=horizontal(toHunter);
        if(look.lengthSqr()>.04){
            look=look.normalize();
            if(travel.lengthSqr()>.0144){
                travel=travel.normalize();
                if(look.dot(travel)>.25)return look.scale(.72).add(travel.scale(.28)).normalize();
            }
            return look;
        }
        if(travel.lengthSqr()>.0144)return travel.normalize();
        return fallback.lengthSqr()>.0001?fallback.normalize():new Vec3(0,0,1);
    }

    static boolean viable(Vec3 player,Vec3 forward,Vec3 candidate,double routeCost){
        if(!finite(player)||!finite(forward)||!finite(candidate)||
            !Double.isFinite(routeCost)||routeCost<0)return false;
        Vec3 delta=horizontal(candidate.subtract(player));
        double distance=delta.length();
        double headingLength=horizontal(forward).length();
        if(distance<6||distance>14||headingLength<.5)return false;
        double behind=delta.dot(horizontal(forward))/(distance*headingLength);
        return Double.isFinite(behind)&&behind<=-.38;
    }

    /**
     * Higher is better. Route cost is authoritative Surface cost, not straight
     * line distance. Hidden candidates receive a modest bonus, but the planner
     * still works in open caves where the player's rear field provides cover.
     */
    static double score(Vec3 player,Vec3 forward,Vec3 candidate,
                        double routeCost,int blockLight,boolean occluded){
        if(!viable(player,forward,candidate,routeCost))return Double.NEGATIVE_INFINITY;
        Vec3 delta=horizontal(candidate.subtract(player));
        double distance=delta.length();
        double behind=-delta.dot(horizontal(forward))/(distance*horizontal(forward).length());
        return -routeCost*.82
            -Math.abs(distance-9.5)*1.25
            +behind*3.8
            -Math.max(0,Math.min(15,blockLight))*.62
            +(occluded?2.7:0);
    }

    private static Vec3 horizontal(Vec3 value){
        return new Vec3(value.x,0,value.z);
    }

    private static boolean finite(Vec3 value){
        return value!=null&&Double.isFinite(value.x)&&
            Double.isFinite(value.y)&&Double.isFinite(value.z);
    }
}
