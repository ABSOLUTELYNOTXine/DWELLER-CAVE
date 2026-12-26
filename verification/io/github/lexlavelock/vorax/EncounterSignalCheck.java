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
        var olderStep=new Encounter.Noise(Vec3.ZERO,20,40,true,false,false);
        var fresherSound=new Encounter.Noise(Vec3.ZERO,22,30,false,false,false);
        var work=new Encounter.Noise(Vec3.ZERO,21,60,false,true,false);
        require(SignalRules.select(work,fresherSound,olderStep,0,0,23,true,true,true)==work,
            "Fresh mining evidence gets one sampling interval of priority.");
        require(SignalRules.select(work,fresherSound,olderStep,0,0,28,true,true,true)==fresherSound,
            "After that interval the newest audible signal wins.");
        var latestStep=new Encounter.Noise(Vec3.ZERO,23,40,true,false,false);
        require(SignalRules.select(work,fresherSound,latestStep,0,22,28,true,true,true)==latestStep,
            "A newly heard step remains usable after older cues were consumed.");
        require(SignalRules.select(work,fresherSound,olderStep,0,0,28,false,true,true)==fresherSound,
            "An inaudible mining signal cannot override a reachable clue.");
        require(SignalRules.select(work,fresherSound,olderStep,0,28,28,true,true,true)==null,
            "A clue already consumed at this timestamp is not repeated.");
        require(SignalRules.select(work,work,olderStep,0,0,23,true,true,true)==work,
            "A work event duplicated in two storage slots is selected only once.");
        System.out.println("PASS distinct signals and latest-evidence selection");
    }

    private static void require(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
}
