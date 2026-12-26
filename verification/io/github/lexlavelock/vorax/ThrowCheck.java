package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Regression checks for v1.2 throw reach and post-throw target selection. */
public final class ThrowCheck {
    private ThrowCheck(){}

    public static void main(String[] args){
        Vec3[] directions={
            new Vec3(0,0,1),new Vec3(1,0,0),
            new Vec3(-.70710678,0,.70710678),new Vec3(0,0,-1)
        };
        for(Vec3 direction:directions){
            Vec3 velocity=ThrowMotion.wallVelocity(direction);
            require(Math.abs(velocity.horizontalDistance()-1.56)<1e-6,
                "Wall throw horizontal launch speed must use the v1.2 value.");
            require(Math.abs(velocity.y-.12)<1e-6,
                "Wall throw must preserve the v1.2 upward launch component.");
        }

        require(!PursuitRules.followUpCandidate(false,true,false,true,1,0,true,0),
            "The just-thrown player is excluded from immediate target switching.");
        require(PursuitRules.followUpCandidate(false,false,false,false,20*20,100,true,Long.MAX_VALUE),
            "A visible nearby witness may draw focus after a throw.");
        require(PursuitRules.followUpCandidate(false,false,false,false,24*24,100,false,16),
            "A recent sound within the pursuit radius may draw focus.");
        require(!PursuitRules.followUpCandidate(false,false,false,false,24.01*24.01,100,true,0),
            "A witness beyond the follow-up radius cannot steal focus.");
        require(!PursuitRules.followUpCandidate(false,false,false,false,12*12,100,false,17),
            "A stale sound cannot trigger a target switch.");
        require(!PursuitRules.followUpCandidate(true,false,false,false,8*8,1,true,0),
            "Creative players are not selected as follow-up quarry.");
        require(!PursuitRules.followUpCandidate(false,false,true,false,8*8,1,true,0),
            "A wet target is not selected as follow-up quarry.");
        require(PursuitRules.followUpCandidate(false,false,false,true,31*31,59,false,Long.MAX_VALUE),
            "The current pursuit can survive a bend with recent evidence.");
        require(!PursuitRules.followUpCandidate(false,false,false,true,31*31,60,false,Long.MAX_VALUE),
            "The current pursuit clue expires at sixty ticks.");

        System.out.println("PASS v1.2 throw speed and follow-up target rules");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
