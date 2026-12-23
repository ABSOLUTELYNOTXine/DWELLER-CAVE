package io.github.lexlavelock.vorax;

/**
 * Keeps the last perceived bearing as the centre of the head's independent
 * search after a target disappears. The head scans around that remembered
 * direction instead of snapping back to the body's forward axis.
 */
final class HeadSearch {
    private static final float MAX_YAW=2.0943952f;
    private static final float MAX_PITCH=.72f;
    private boolean remembered;
    private float yaw,pitch;

    void remember(float yaw,float pitch){
        if(!Float.isFinite(yaw)||!Float.isFinite(pitch))return;
        this.yaw=clamp(yaw,-MAX_YAW,MAX_YAW);
        this.pitch=clamp(pitch,-MAX_PITCH,MAX_PITCH);
        remembered=true;
    }

    float yaw(float scan){
        float sweep=Float.isFinite(scan)?scan*.36f:0;
        return clamp((remembered?yaw*.92f:0)+sweep,-MAX_YAW,MAX_YAW);
    }

    float pitch(float scan){
        float sweep=Float.isFinite(scan)?scan*.48f:0;
        return clamp((remembered?pitch*.84f:0)+sweep,-MAX_PITCH,MAX_PITCH);
    }

    boolean hasRememberedBearing(){return remembered;}

    private static float clamp(float value,float minimum,float maximum){
        return Math.max(minimum,Math.min(maximum,value));
    }
}
