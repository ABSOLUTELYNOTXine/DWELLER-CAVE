package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Posture-dependent anatomical anchors and root-relative orientations in a shared support frame.
 * The server advances bounded posture transitions, gait, turning and impact response,
 * then synchronizes centers and rotation vectors. This is not yet the full support-contact solver
 * or final collision volume.
 */
final class BodyPose {
    record Segment(Vec3 localCenter,double radius,Vec3 localRotation){
        Quaternionf localOrientation(){
            return orientation(localRotation);
        }

        Vec3 worldCenter(BodyFrame frame){
            return frame.toWorld(localCenter);
        }

        AABB worldBounds(BodyFrame frame){
            Vec3 center=worldCenter(frame);
            return new AABB(
                center.x-radius,center.y-radius,center.z-radius,
                center.x+radius,center.y+radius,center.z+radius);
        }
    }

    private final BodyFrame frame;
    private final Segment torso;
    private final Segment neck;
    private final Segment head;

    private BodyPose(BodyFrame frame,Segment torso,Segment neck,Segment head){
        this.frame=frame;
        this.torso=torso;
        this.neck=neck;
        this.head=head;
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head){
        return fromLocal(frame,torso,neck,head,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO);
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head,
                              Vec3 torsoRotation,Vec3 neckRotation,Vec3 headRotation){
        return new BodyPose(frame,
            new Segment(torso,.47,torsoRotation),
            new Segment(neck,.28,neckRotation),
            new Segment(head,.39,headRotation));
    }

    static Quaternionf interpolateOrientation(Quaternionf current,Quaternionf target,double amount){
        double finiteAmount=Double.isFinite(amount)?amount:0;
        float blend=(float)Math.max(0,Math.min(1,finiteAmount));
        return new Quaternionf(current).slerp(target,blend).normalize();
    }

    static Vec3 rotateAround(Vec3 pivot,Vec3 point,Quaternionf orientation){
        org.joml.Vector3f offset=new org.joml.Vector3f(
            (float)(point.x-pivot.x),(float)(point.y-pivot.y),(float)(point.z-pivot.z));
        orientation.transform(offset);
        return pivot.add(offset.x,offset.y,offset.z);
    }

    static Quaternionf orientation(Vec3 rotationVector){
        double angle=rotationVector.length();
        if(!Double.isFinite(angle)||angle<1.0e-8)return new Quaternionf();
        return new Quaternionf().rotationAxis((float)angle,
            (float)(rotationVector.x/angle),(float)(rotationVector.y/angle),(float)(rotationVector.z/angle));
    }

    /** Compose a segment's root-relative orientation after the support-frame rotation. */
    static Quaternionf combineOrientation(Quaternionf supportFrame,Quaternionf rootRelative){
        return new Quaternionf(supportFrame).mul(rootRelative).normalize();
    }

    static BodyPose rest(BodyFrame frame,int posture){
        Vec3 torso;
        Vec3 neck;
        Vec3 head;
        switch(posture){
            case Hunter.BENT -> {
                torso=new Vec3(0,.91,-.43);
                neck=new Vec3(0,1.28,.26);
                head=new Vec3(0,1.439,.682);
            }
            case Hunter.LOW -> {
                torso=new Vec3(0,.63,-.635);
                neck=new Vec3(0,.672,.37);
                head=new Vec3(0,.772,.86);
            }
            case Hunter.LOOM -> {
                torso=new Vec3(0,2.23,-.22);
                neck=new Vec3(0,3.13,.178);
                head=new Vec3(0,3.217,.532);
            }
            default -> {
                torso=new Vec3(0,1.49,-.22);
                neck=new Vec3(0,2.18,.178);
                head=new Vec3(0,2.447,.532);
            }
        }
        return new BodyPose(frame,
            new Segment(torso,.47,Vec3.ZERO),
            new Segment(neck,.28,Vec3.ZERO),
            new Segment(head,.39,Vec3.ZERO));
    }

    BodyFrame frame(){return frame;}
    Segment torso(){return torso;}
    Segment neck(){return neck;}
    Segment head(){return head;}

    /** The same torso -> neck -> head pivot order used by the procedural renderer. */
    Vec3 neckAnchorLocal(){
        return rotateAround(torso.localCenter,neck.localCenter,torso.localOrientation());
    }

    Vec3 headAnchorLocal(){
        Vec3 neckPivot=neckAnchorLocal();
        Vec3 headAfterTorso=rotateAround(
            torso.localCenter,head.localCenter,torso.localOrientation());
        return rotateAround(neckPivot,headAfterTorso,neck.localOrientation());
    }

    Vec3 torsoWorld(){return frame.toWorld(torso.localCenter);}
    Vec3 neckWorld(){return frame.toWorld(neckAnchorLocal());}
    Vec3 headWorld(){return frame.toWorld(headAnchorLocal());}
    AnatomyPose anatomy(){return AnatomyPose.fromBodyPose(this);}
    AABB torsoBounds(){return bounds(torsoWorld(),torso.radius);}
    AABB neckBounds(){return bounds(neckWorld(),neck.radius);}
    AABB headBounds(){return bounds(headWorld(),head.radius);}

    private static AABB bounds(Vec3 center,double radius){
        return new AABB(center.x-radius,center.y-radius,center.z-radius,
            center.x+radius,center.y+radius,center.z+radius);
    }

    /**
     * Small, server-tick spring offsets over the neutral posture anchors.
     * This first driver models heading, root translation and major action
     * phases only; it deliberately does not copy the client's gait/contact solver.
     */
    static final class Simulation {
        private static final double HEAD_MASS=1.0,NECK_MASS=1.7,TORSO_MASS=3.4;
        private static final double HEAD_TO_NECK=HEAD_MASS/(HEAD_MASS+NECK_MASS)*.72;
        private static final double NECK_TO_TORSO=NECK_MASS/(NECK_MASS+TORSO_MASS)*.80;
        private Vec3 torsoOffset=Vec3.ZERO,neckOffset=Vec3.ZERO,headOffset=Vec3.ZERO;
        private Vec3 torsoVelocity=Vec3.ZERO,neckVelocity=Vec3.ZERO,headVelocity=Vec3.ZERO;
        private Vec3 torsoRotation=Vec3.ZERO,neckRotation=Vec3.ZERO,headRotation=Vec3.ZERO;
        private Vec3 torsoRotationVelocity=Vec3.ZERO,neckRotationVelocity=Vec3.ZERO,headRotationVelocity=Vec3.ZERO;
        private Vec3 postureTorso,postureNeck,postureHead;
        private boolean postureAnchorsInitialized;
        private BodyFrame previousFrame;
        private Vec3 previousMovement=Vec3.ZERO;
        private double gaitPhase,turnMomentum,headTurnMomentum,impact;
        private float previousYaw,previousHeadYaw;
        private int previousPosture=-1,previousAction=Hunter.IDLE;
        private boolean initialized;

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,0);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,int supportMask){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,
                BodySupport.Sample.fromMask(supportMask));
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,BodySupport.Sample support){
            BodyPose base=rest(frame,posture);
            if(previousFrame!=null&&previousFrame.up().dot(frame.up())<.9999){
                // Preserve the world-space spring displacement and velocity when
                // the support normal changes (floor <-> wall <-> ceiling).
                torsoOffset=previousFrame.rebaseVectorTo(frame,torsoOffset);
                neckOffset=previousFrame.rebaseVectorTo(frame,neckOffset);
                headOffset=previousFrame.rebaseVectorTo(frame,headOffset);
                torsoVelocity=previousFrame.rebaseVectorTo(frame,torsoVelocity);
                neckVelocity=previousFrame.rebaseVectorTo(frame,neckVelocity);
                headVelocity=previousFrame.rebaseVectorTo(frame,headVelocity);
                torsoRotation=previousFrame.rebaseVectorTo(frame,torsoRotation);
                neckRotation=previousFrame.rebaseVectorTo(frame,neckRotation);
                headRotation=previousFrame.rebaseVectorTo(frame,headRotation);
                torsoRotationVelocity=previousFrame.rebaseVectorTo(frame,torsoRotationVelocity);
                neckRotationVelocity=previousFrame.rebaseVectorTo(frame,neckRotationVelocity);
                headRotationVelocity=previousFrame.rebaseVectorTo(frame,headRotationVelocity);
                previousMovement=Vec3.ZERO;
                previousYaw=bodyYaw;
                previousHeadYaw=relativeHeadYaw;
                turnMomentum*=.35;
                headTurnMomentum*=.35;
            }
            previousFrame=frame;
            BodySupport.Load supportLoad=BodySupport.load(support);
            Vec3 supportBalance=supportLoad.translation();
            Vec3 supportRotation=supportLoad.rotation();
            if(!postureAnchorsInitialized){
                postureTorso=base.torso.localCenter;
                postureNeck=base.neck.localCenter;
                postureHead=base.head.localCenter;
                postureAnchorsInitialized=true;
            }else{
                // The physical root may resize immediately, but anatomical anchors
                // move at a bounded rate so a posture change cannot teleport the model.
                postureTorso=approach(postureTorso,base.torso.localCenter,.14);
                postureNeck=approach(postureNeck,base.neck.localCenter,.14);
                postureHead=approach(postureHead,base.head.localCenter,.14);
            }
            base=fromLocal(frame,postureTorso,postureNeck,postureHead);
            double travel=Math.min(.75,Math.sqrt(localMovement.x*localMovement.x+
                localMovement.z*localMovement.z));
            if(!Double.isFinite(travel))travel=0;

            double strideLength=switch(posture){
                case Hunter.LOW -> 1.82;
                case Hunter.BENT -> 2.12;
                case Hunter.LOOM -> 3.10;
                default -> 2.62;
            };
            gaitPhase=(gaitPhase+travel*(Math.PI*2.0/strideLength))%(Math.PI*2.0);
            double gait=Math.sin(gaitPhase);
            double bob=Math.cos(gaitPhase*2.0);
            double strideWeight=clamp(travel*3.6,0,1);

            double yaw=Math.toRadians(clamp(relativeHeadYaw,-85,85));
            double turn=Math.sin(yaw);
            double yawDelta=initialized?wrapDegrees(bodyYaw-previousYaw):0;
            double headDelta=initialized?wrapDegrees(relativeHeadYaw-previousHeadYaw):0;
            double turnInput=clamp(yawDelta/20.0,-1,1);
            double headInput=clamp(headDelta/18.0,-1,1);
            turnMomentum=clamp(turnMomentum*.62+turnInput*.38,-1,1);
            headTurnMomentum=clamp(headTurnMomentum*.66+headInput*.34,-1,1);

            double forward=clamp(localMovement.z*1.8,-.8,.8);
            double lateral=clamp(localMovement.x*1.8,-.8,.8);
            double braking=clamp(-(localMovement.z-previousMovement.z)*4.0,0,1);
            double lateralShift=clamp((localMovement.x-previousMovement.x)*4.0,-1,1);

            boolean airborne=action==Hunter.LEAP||action==Hunter.COIL||action==Hunter.OBSTACLE_JUMP;
            boolean landing=action==Hunter.LAND;
            if(initialized&&action!=previousAction){
                if(action==Hunter.LAND)impact=1;
                else if(action==Hunter.HAMMER||action==Hunter.MAUL||action==Hunter.SWIPE)
                    impact=Math.max(impact,.42);
            }
            if(braking>.55)impact=Math.max(impact,braking*.38);
            if(initialized&&posture!=previousPosture)impact=Math.max(impact,.18);
            impact*=landing?.82:.72;

            double reach=airborne?.16:
                action==Hunter.LAND?.07:
                action==Hunter.SWIPE||action==Hunter.HAMMER||action==Hunter.REEL||action==Hunter.MAUL?.10:
                action==Hunter.HOLD||action==Hunter.BITE?.08:0;
            double gaitBlend=airborne?strideWeight*.28:strideWeight;

            Vec3 torsoTarget=new Vec3(
                lateral*.035-turnMomentum*.020+lateralShift*.018,
                (landing?-.055:airborne?-.025:0)+bob*gaitBlend*.018-impact*.075,
                forward*.055+gait*gaitBlend*.030+braking*.045).add(supportBalance);
            Vec3 neckTarget=new Vec3(
                turn*.045+lateral*.018+turnMomentum*.065+headTurnMomentum*.018,
                airborne?.035:landing?-.018:bob*gaitBlend*.012,
                forward*.075+reach*.42+gait*gaitBlend*.016+braking*.035-impact*.035)
                .add(supportBalance.scale(.42));
            Vec3 headTarget=new Vec3(
                turn*.12+turnMomentum*.075+headTurnMomentum*.065,
                airborne?.055:landing?.018:bob*gaitBlend*.009,
                (Math.cos(yaw)-1)*.12+forward*.085+reach+
                    braking*.05-impact*.065).add(supportBalance.scale(.18));

            // Solve distal mass first. Acceleration from each segment is fed into
            // the next joint, so a head turn loads the neck and then the torso.
            Spring head=spring(headOffset,headVelocity,headTarget,.30,.68,.14,.32);
            Vec3 headAcceleration=head.velocity.subtract(headVelocity);
            headOffset=head.position;headVelocity=head.velocity;

            Vec3 headLoad=limit(
                headOffset.scale(HEAD_TO_NECK*.58)
                    .subtract(headAcceleration.scale(HEAD_TO_NECK)),.12);
            Spring neck=spring(neckOffset,neckVelocity,neckTarget.add(headLoad),.24,.71,.095,.22);
            Vec3 neckAcceleration=neck.velocity.subtract(neckVelocity);
            neckOffset=neck.position;neckVelocity=neck.velocity;

            Vec3 neckLoad=limit(
                neckOffset.scale(NECK_TO_TORSO*.58)
                    .add(headOffset.scale(.025))
                    .subtract(neckAcceleration.scale(NECK_TO_TORSO)),.08);
            Spring torso=spring(torsoOffset,torsoVelocity,torsoTarget.add(neckLoad),.20,.76,.06,.14);
            torsoOffset=torso.position;torsoVelocity=torso.velocity;

            // Root-relative angular state uses the same distal-to-proximal
            // mass chain as segment centers, but has tighter angular limits.
            Vec3 headRotationTarget=new Vec3(
                clamp(-forward*.026+reach*.16,-.12,.12),
                clamp(headTurnMomentum*.11,-.18,.18),
                clamp(-turnMomentum*.05-lateral*.025,-.11,.11))
                .add(supportRotation.scale(.10));
            Vec3 neckRotationTarget=new Vec3(
                -forward*.014+reach*.045,
                turnMomentum*.052+headTurnMomentum*.035,
                -lateral*.022+supportBalance.x*.035)
                .add(supportRotation.scale(.28));
            Vec3 torsoRotationTarget=new Vec3(
                -braking*.018,
                turnMomentum*.032,
                -lateralShift*.032+supportBalance.x*.06)
                .add(supportRotation.scale(.55));

            Spring headRot=spring(headRotation,headRotationVelocity,headRotationTarget,.25,.69,.12,.30);
            Vec3 headAngularAcceleration=headRot.velocity.subtract(headRotationVelocity);
            headRotation=headRot.position;headRotationVelocity=headRot.velocity;

            Vec3 neckAngularLoad=limit(
                headRotation.scale(HEAD_TO_NECK*.55)
                    .subtract(headAngularAcceleration.scale(HEAD_TO_NECK)),.10);
            Spring neckRot=spring(neckRotation,neckRotationVelocity,
                neckRotationTarget.add(neckAngularLoad),.23,.72,.08,.21);
            Vec3 neckAngularAcceleration=neckRot.velocity.subtract(neckRotationVelocity);
            neckRotation=neckRot.position;neckRotationVelocity=neckRot.velocity;

            Vec3 torsoAngularLoad=limit(
                neckRotation.scale(NECK_TO_TORSO*.55)
                    .subtract(neckAngularAcceleration.scale(NECK_TO_TORSO)),.07);
            Spring torsoRot=spring(torsoRotation,torsoRotationVelocity,
                torsoRotationTarget.add(torsoAngularLoad),.20,.76,.05,.13);
            torsoRotation=torsoRot.position;torsoRotationVelocity=torsoRot.velocity;

            previousMovement=localMovement;
            previousYaw=bodyYaw;
            previousHeadYaw=relativeHeadYaw;
            previousPosture=posture;
            previousAction=action;
            initialized=true;

            return fromLocal(frame,
                base.torso.localCenter.add(torsoOffset),
                base.neck.localCenter.add(neckOffset),
                base.head.localCenter.add(headOffset),
                torsoRotation,neckRotation,headRotation);
        }

        private static double wrapDegrees(double angle){
            angle%=360;
            if(angle>=180)angle-=360;
            if(angle< -180)angle+=360;
            return angle;
        }

        private static double clamp(double value,double min,double max){
            return Math.max(min,Math.min(max,value));
        }

        private static Vec3 approach(Vec3 current,Vec3 target,double maximumStep){
            Vec3 delta=target.subtract(current);
            double distance=delta.length();
            if(distance<=maximumStep||distance<1.0e-9)return target;
            return current.add(delta.scale(maximumStep/distance));
        }

        private static Vec3 limit(Vec3 value,double maximum){
            double length=value.length();
            if(!Double.isFinite(length)||length<1.0e-9)return Vec3.ZERO;
            return length>maximum?value.scale(maximum/length):value;
        }

        private static Spring spring(Vec3 position,Vec3 velocity,Vec3 target,
                                     double stiffness,double damping,
                                     double maximumVelocity,double maximumOffset){
            Vec3 nextVelocity=limit(
                velocity.add(target.subtract(position).scale(stiffness)).scale(damping),
                maximumVelocity);
            Vec3 nextPosition=limit(position.add(nextVelocity),maximumOffset);
            return new Spring(nextPosition,nextVelocity);
        }

        private record Spring(Vec3 position,Vec3 velocity){}
    }
}
