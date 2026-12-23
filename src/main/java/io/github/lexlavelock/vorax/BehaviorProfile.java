package io.github.lexlavelock.vorax;

import net.minecraft.util.RandomSource;

/** Personality is an individual property of a Hunter, not a separate entity type. */
enum BehaviorProfile {
    CURIOUS(0),
    ORDINARY(1),
    AGGRESSIVE(2);

    private final int id;

    BehaviorProfile(int id){
        this.id=id;
    }

    int id(){
        return id;
    }

    static BehaviorProfile fromId(int id){
        return switch(id){
            case 0 -> CURIOUS;
            case 2 -> AGGRESSIVE;
            default -> ORDINARY;
        };
    }

    static BehaviorProfile roll(RandomSource random,int curiousWeight,int ordinaryWeight,int aggressiveWeight){
        int curious=Math.max(0,curiousWeight);
        int ordinary=Math.max(0,ordinaryWeight);
        int aggressive=Math.max(0,aggressiveWeight);
        int total=curious+ordinary+aggressive;
        if(total<=0)return ORDINARY;
        int roll=random.nextInt(total);
        if(roll<curious)return CURIOUS;
        roll-=curious;
        if(roll<ordinary)return ORDINARY;
        return AGGRESSIVE;
    }

    String displayName(){
        return switch(this){
            case CURIOUS -> "curious";
            case ORDINARY -> "ordinary";
            case AGGRESSIVE -> "aggressive";
        };
    }
}
