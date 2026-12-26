package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.Hunter.*;

/** One voice per Hunter. Short contact effects use a separate event slot. */
final class VocalTiming {
    static final int HURT_GAP=10;
    static final float HURT_MIN=.86f,HURT_MAX=.96f;
    private static final float PITCH_STEP=.024f;

    static float hurtPitch(float roll,float previous,int elapsed){
        if(elapsed>=40)return HURT_MIN+(HURT_MAX-HURT_MIN)*roll;
        float left=Math.max(0,previous-PITCH_STEP-HURT_MIN);
        float right=Math.max(0,HURT_MAX-previous-PITCH_STEP);
        float at=roll*(left+right);
        return (right==0||at<left)?HURT_MIN+at:HURT_MAX-(left+right-at);
    }

    static long hurtNanos(float pitch){return (long)Math.ceil(390_000_000d/pitch);}

    static boolean waitForHit(int cue,int elapsed){
        return elapsed<5&&(cue==CHASE||cue==SCREAM||cue==ROAR_CUE);
    }

    static boolean contact(int cue){return cue==SNATCH||cue==THROW;}

    static boolean shout(int cue){
        return switch(cue){
            case CHASE,SHRIEK,SCREAM,ROAR_CUE,BREACH_CUE -> true;
            default -> false;
        };
    }

    static int duration(int cue){
        return switch(cue){
            case CHASE -> 140;
            case ROAR_CUE -> 76;
            case SCREAM -> 91;
            case BREACH_CUE -> 128;
            case SHRIEK -> 57;
            case SNIFF_CUE -> BREATH_TICKS;
            case GROWL -> 51;
            case ANGER -> 88;
            case SNARL -> 100;
            case INHALE -> 32;
            case MOAN -> 60;
            case NEARBY -> 157;
            case MUTTER -> 103;
            case GROWLING -> 111;
            case SNATCH -> 16;
            case THROW -> 19;
            default -> throw new IllegalArgumentException("Unrecognized Vorax cue "+cue);
        };
    }

    private int end,commitment,priority,previous,reservedUntil;

    void reserve(int now,int remaining){
        if(remaining>0)reservedUntil=Math.max(reservedUntil,now+remaining);
    }

    boolean start(int now,int cue){
        if(contact(cue))return true;
        if(now<reservedUntil)return false;
        int rank=cue==BREACH_CUE?4:shout(cue)?3:
            cue==GROWL||cue==ANGER||cue==SNARL?2:1;
        if(now<end){
            boolean tail=previous==CHASE&&now>=commitment&&cue==SHRIEK;
            if(!tail&&rank<=priority)return false;
        }
        priority=rank;
        previous=cue;
        end=now+duration(cue);
        commitment=cue==CHASE?now+99:end;
        return true;
    }
}
