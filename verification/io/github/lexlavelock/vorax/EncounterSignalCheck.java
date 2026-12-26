package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Checks that footsteps, mining and placement remain distinct signal types. */
public final class EncounterSignalCheck {
    private EncounterSignalCheck(){}

    public static void main(String[] args){
        var step=new Encounter.Noise(new Vec3(1,2,3),10,40,true,false,false);
        var dig=new Encounter.Noise(new Vec3(1,2,3),11,60,false,true,false);
        var place=new Encounter.Noise(new Vec3(1,2,3),12,42,false,false,true);
        require(step.movement()&&!step.edit()&&!step.digging()&&!step.placed(),
            "Footsteps remain their own movement signal.");
        require(!dig.movement()&&dig.edit()&&dig.digging()&&!dig.placed(),
            "Mining remains distinguishable from movement.");
        require(!place.movement()&&place.edit()&&!place.digging()&&place.placed(),
            "Placement remains distinguishable from mining and movement.");
        require(new Encounter.Noise(Vec3.ZERO,0,16).range()==16,
            "The normal activity constructor remains compatible.");
        require(new Encounter.Noise(Vec3.ZERO,0,16,true).movement(),
            "The existing movement constructor remains compatible.");
        System.out.println("PASS separate footstep, mining and placement signals");
    }

    private static void require(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
}
