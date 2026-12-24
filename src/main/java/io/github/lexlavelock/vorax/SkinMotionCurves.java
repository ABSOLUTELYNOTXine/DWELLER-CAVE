package io.github.lexlavelock.vorax;

import net.minecraft.util.Mth;

/** Pure procedural gait and reaction curves shared by the client renderer. */
final class SkinMotionCurves {
    private SkinMotionCurves(){}

    private static final float[][] CHASE_ARC={
        {.22f,1.87f,-.49f,1.58f}, {.24f,1.96f,-.43f,1.61f},
        {.22f,2.02f,-.20f,1.56f}, {.18f,1.96f, .16f,1.41f},
        {.15f,1.74f, .47f,1.21f}, {.16f,1.61f, .60f,1.04f},
        {.19f,1.65f, .53f,1.03f}, {.27f,1.83f, .25f,1.21f},
        {.30f,1.95f,-.10f,1.40f}, {.27f,1.89f,-.38f,1.51f}
    };

    private static final float[][] KNUCKLE_ARC={
        {.68f,Hunter.PAD_LIFT,1.48f,0}, {.68f,Hunter.PAD_LIFT,.968f,0},
        {.69f,Hunter.PAD_LIFT,.456f,0},{.70f,Hunter.PAD_LIFT,-.056f,0},
        {.79f,.48f,-.31f,.63f}, {.91f,.91f,.035f,.97f},
        {.94f,1.25f,.88f,.82f}, {.86f,1.43f,1.83f,.44f},
        {.75f,1.28f,2.25f,.26f},{.69f,.73f,2.02f,.34f}
    };

    private static final float[][] WALK_ARC={
        {.21f,2.11f,-.35f,1.49f}, {.20f,2.15f,-.32f,1.52f},
        {.19f,2.19f,-.18f,1.50f}, {.17f,2.18f, .04f,1.43f},
        {.15f,2.11f, .26f,1.32f}, {.15f,2.02f, .40f,1.21f},
        {.18f,1.99f, .38f,1.17f}, {.23f,2.03f, .23f,1.26f},
        {.26f,2.11f, .01f,1.39f}, {.24f,2.13f,-.22f,1.46f}
    };

    static float chase(int column,float phase){return sample(CHASE_ARC,column,phase);}
    static float walk(int column,float phase){return sample(WALK_ARC,column,phase);}
    static float knuckle(int column,float phase){return sample(KNUCKLE_ARC,column,phase);}

    private static float sample(float[][] path,int column,float phase){
        int size=path.length;
        float scaled=(phase-Mth.floor(phase))*size;
        int index=(int)scaled;
        float t=scaled-index;
        float a=path[(index+size-1)%size][column];
        float b=path[index%size][column];
        float c=path[(index+1)%size][column];
        float d=path[(index+2)%size][column];
        return b+.5f*t*(c-a+t*(2*a-5*b+4*c-d+t*(3*(b-c)+d-a)));
    }

    static float flinch(float t){
        if(t<=0||t>=7)return 0;
        return Stride.ease(t/1.35f)*Stride.ease((3.6f-t)/2.25f)
            -.36f*Stride.ease((t-2.7f)/1.45f)*Stride.ease((7-t)/2.85f);
    }

    static float pulse(float t,float duration){
        float p=Mth.clamp(Math.min(t*.18f,(duration-t)*.16f),0,1);
        return p*p*(3-2*p);
    }

    static float support(float phase){
        if(phase>.82f)phase-=1;
        return Stride.ease((phase+.073f)/.19f)*Stride.ease((.56f-phase)/.21f);
    }

    static float contact(float phase){
        return Stride.ease((phase+.035f)/.14f)*Stride.ease((.43f-phase)/.33f);
    }
}
