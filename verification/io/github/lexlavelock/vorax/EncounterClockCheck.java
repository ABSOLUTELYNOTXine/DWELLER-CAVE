package io.github.lexlavelock.vorax;

import net.minecraft.util.RandomSource;

/** Regression checks for the one-warning encounter schedule and cooldown ranges. */
public final class EncounterClockCheck {
    private EncounterClockCheck(){}

    public static void main(String[] args){
        RandomSource random=RandomSource.create(0x51A2L);
        int base=240;
        boolean immediateNatural=false,delayedNatural=false,immediateFast=false,delayedFast=false;
        for(int i=0;i<4000;i++){
            int initial=Encounter.Clock.delay(random,base,false);
            int repeat=Encounter.Clock.delay(random,base,true);
            int natural=Encounter.Clock.arrival(random,false);
            int fast=Encounter.Clock.arrival(random,true);
            require(initial>=base&&initial<=base*2,
                "Initial cooldown must stay within one to two base intervals.");
            require(repeat>=base*3/2&&repeat<=base*5/2,
                "Repeat cooldown must stay around two base intervals.");
            require(natural==0||natural>=3&&natural<=36,
                "Natural arrival is immediate or delayed by 3–36 seconds.");
            require(fast==0||fast>=1&&fast<=7,
                "Fast test arrival is immediate or delayed by 1–7 seconds.");
            immediateNatural|=natural==0;delayedNatural|=natural>0;
            immediateFast|=fast==0;delayedFast|=fast>0;
        }
        require(immediateNatural&&delayedNatural&&immediateFast&&delayedFast,
            "Both immediate and delayed arrivals must be reachable.");
        System.out.println("PASS single-warning arrival and randomized cooldown bounds");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
