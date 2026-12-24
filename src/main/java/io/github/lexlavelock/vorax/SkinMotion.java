package io.github.lexlavelock.vorax;

import java.util.EnumMap;
import java.util.SplittableRandom;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Per-Hunter client presentation state, independent of model drawing. */
final class SkinMotion {

        Quaternionf rotation;
        Vec3 pos;
        Vec3 poseTorsoOffset=Vec3.ZERO,poseNeckOffset=Vec3.ZERO,poseHeadOffset=Vec3.ZERO;
        Quaternionf poseTorsoOrientation=new Quaternionf(),poseNeckOrientation=new Quaternionf(),poseHeadOrientation=new Quaternionf();
        boolean poseOffsetsReady,poseOrientationsReady;
        float previousPoseJawHinge=.065f,currentPoseJawHinge=.065f,poseJawHinge=.065f;
        int poseJawHingeTick=Integer.MIN_VALUE;
        boolean poseJawHingeReady;
        final org.joml.Matrix4f inverse=new org.joml.Matrix4f();
        final org.joml.Vector3f look=new org.joml.Vector3f();
        float feeding,swallow,chewing,mealHeight,stareTime,landedAt=-100;
        Vec3 supper=new Vec3(0,0,1.32);
        float follow,force,retract;
        float gazeX,gazeY,aimError,bite,openBite,chomp,hoist,voice,jaw,headTilt,headYaw;
        float rim=-1,drag,stepIn,firstStep,press,emerge;
        float twitchAt=-100,nextTwitch=12,jerk,kick,aftershock;
        int hookSide;
        Vec3 wallGrip;
        Direction gripFront;
        boolean wrap;
        final Matrix4f[] pad={new Matrix4f(),new Matrix4f()},fore={new Matrix4f(),new Matrix4f()};
        final BodyPoseSnapshots appendageSnapshots=new BodyPoseSnapshots();
        final EnumMap<AnatomyRegion,BodyPose.MeshPose> renderedAppendages=new EnumMap<>(AnatomyRegion.class);
        final Vec3[] loose=new Vec3[2];
        final boolean[] fitted=new boolean[2];
        final Rig rig=new Rig(fore,pad);
        float sprint,walking,armPace,shiver,echo;
        final HeadMotion head=new HeadMotion();
        final HeadSearch headSearch=new HeadSearch();
        double rawLevel,renderLevel;
        float stepWeight;
        float catchWall,peek,snapOpen,snapDrive,stare,cant,tilt,unwind,shift,breathing,hammer,biteEye=1.62f;
        final java.util.SplittableRandom rhythm;
        final float tempo,offset,restSide;
    SkinMotion(Hunter hunter){
            rhythm=new java.util.SplittableRandom(hunter.getUUID().getLeastSignificantBits());
            tempo=.81f+.38f*rhythm.nextFloat();
            offset=6.28f*rhythm.nextFloat();
            restSide=rhythm.nextBoolean()?1:-1;
        }
        Vec3 sight,release=Vec3.ZERO;
        final Vec3[] heldPalm=new Vec3[2];
        float bound,leaping,jawDrive,fangClose;
        float tuck,duck,stand,squeeze,slot,recover,slope;
        float lower=-1,settling,kneel,dropSide;
        float work,slam,draw,passage,brace,heft,haul,driveOut,dropLoad,rising;
        double terrain;
        Vec3 workAt=Vec3.ZERO;
        float balance,bank,surge,fall,counter;
        float load,carry,strike,clock,bent,low,loom,move,phase,actionStart;
        float turn,heading,pan,nod,neckYaw,neckPitch,scan,scanPitch,twist,searchAt;
        float coil,air,impact,smell,hear,shout,grade,dt,drawLoad;
        final Vec3[] palms=new Vec3[2],elbows=new Vec3[2];
        final float[] wristPitch=new float[2];
        Stride gait;
        int action,nextDrop=4;
        final Clearance contacts=new Clearance();

    }
}
