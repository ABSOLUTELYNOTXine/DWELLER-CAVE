package io.github.lexlavelock.vorax;

/** Deterministic checks for voice duration, priority, contact slots and injury pitch. */
public final class VocalTimingCheck {
    private VocalTimingCheck(){}

    public static void main(String[] args){
        require(VocalTiming.duration(Hunter.CHASE)==140,"Chase duration is measured in gameplay ticks.");
        require(VocalTiming.duration(Hunter.ROAR_CUE)==76,"Roar duration remains independent.");
        require(VocalTiming.duration(Hunter.SCREAM)==91,"Scream duration remains independent.");
        require(VocalTiming.duration(Hunter.BREACH_CUE)==128,"Breach reserves its full call.");
        require(VocalTiming.duration(Hunter.SHRIEK)==57,"Shriek duration is explicit.");
        require(VocalTiming.duration(Hunter.SNIFF_CUE)==Hunter.BREATH_TICKS,"Sniff uses its breath cycle.");
        require(VocalTiming.duration(Hunter.SNATCH)==16&&VocalTiming.duration(Hunter.THROW)==19,
            "Contact cues retain separate event durations.");
        expectUnknownCue();

        VocalTiming schedule=new VocalTiming();
        require(schedule.start(0,Hunter.CHASE),"An idle voice slot accepts its first cue.");
        require(!schedule.start(20,Hunter.GROWL),"A low-priority grunt cannot cut a chase call.");
        require(!schedule.start(30,Hunter.ROAR_CUE),"An equal-priority call cannot restart an active call.");
        require(schedule.start(31,Hunter.BREACH_CUE),"A breach call can supersede a lower-priority call.");
        require(!schedule.start(32,Hunter.SHRIEK),"A shriek cannot cut the higher-priority breach call.");
        require(schedule.start(160,Hunter.GROWL),"A new cue is accepted after the active duration.");

        VocalTiming echo=new VocalTiming();
        echo.reserve(30,40);
        require(!echo.start(69,Hunter.GROWL),"A reserved warning echo cannot be interrupted.");
        require(!echo.start(69,Hunter.BREACH_CUE),"Even a higher priority call waits for the reserved echo.");
        require(echo.start(70,Hunter.GROWL),"The voice slot reopens at the exact end of the reservation.");
        
        VocalTiming tail=new VocalTiming();
        require(tail.start(10,Hunter.CHASE),"A new chase starts.");
        require(!tail.start(108,Hunter.GROWL),"A grunt cannot interrupt the committed first part of a chase.");
        require(tail.start(109,Hunter.SHRIEK),"A leap shriek can use the permitted chase tail.");
        require(!tail.start(110,Hunter.MOAN),"The chase tail does not open the slot to low-priority calls.");

        VocalTiming contacts=new VocalTiming();
        require(contacts.start(0,Hunter.CHASE),"Contact test begins with a long call.");
        require(VocalTiming.contact(Hunter.SNATCH)&&contacts.start(4,Hunter.SNATCH),
            "Snatch is accepted as a separate contact event.");
        require(VocalTiming.contact(Hunter.THROW)&&contacts.start(5,Hunter.THROW),
            "Throw is accepted as a separate contact event.");
        require(!contacts.start(12,Hunter.INHALE),"A contact event does not clear or replace the active voice slot.");

        for(float previous:new float[]{.86f,.90f,.94f,.96f}){
            for(float roll:new float[]{0,.25f,.5f,.75f,.999f}){
                float pitch=VocalTiming.hurtPitch(roll,previous,0);
                require(pitch>=VocalTiming.HURT_MIN&&pitch<=VocalTiming.HURT_MAX,
                    "Injury pitch must remain inside its playback interval.");
                require(Math.abs(pitch-previous)>=.0239f,
                    "A nearby injury pitch must avoid the previous take.");
            }
        }
        require(VocalTiming.hurtPitch(.5f,.90f,40)>=VocalTiming.HURT_MIN,
            "The injury pitch can settle after its cooldown.");
        require(VocalTiming.hurtNanos(.86f)>VocalTiming.hurtNanos(.96f),
            "The quietest pitch occupies the longest audio-clock interval.");
        require(VocalTiming.waitForHit(Hunter.CHASE,4)
                &&!VocalTiming.waitForHit(Hunter.CHASE,5),
            "A hit may briefly defer the initial chase call.");
        require(!VocalTiming.waitForHit(Hunter.BREACH_CUE,0)
                &&!VocalTiming.waitForHit(Hunter.SHRIEK,0),
            "Breach and leap calls are not deferred by the initial hit rule.");

        System.out.println("PASS vocal timing, priority, contact slots and injury pitch bounds");
    }

    private static void expectUnknownCue(){
        try{
            VocalTiming.duration(99);
            throw new AssertionError("Unknown vocal cues must not silently receive an arbitrary duration.");
        }catch(IllegalArgumentException expected){
            // A missing duration is a programming error, not a guessed fallback.
        }
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
