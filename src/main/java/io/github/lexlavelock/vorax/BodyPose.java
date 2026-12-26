package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.EnumMap;
import java.util.Map;
import org.joml.Quaternionf;

/**
 * Posture-dependent anatomical anchors and root-relative orientations in a shared support frame.
 * The server advances bounded posture transitions, gait, turning and impact response,
 * then synchronizes centers and rotation vectors. Server-side hand/foot contacts add bounded
 * support translation and angular loading to the segment springs. This remains a kinematic
 * pose driver, not a complete rigid-body solver or final collision volume.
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

    record MeshPose(Vec3 anchorLocalCenter,Vec3 proximalLocal,Vec3 distalLocal,
                    Vec3 resolvedLocalCenter,Quaternionf localOrientation){
        MeshPose {
            if(anchorLocalCenter==null||proximalLocal==null||distalLocal==null||
                resolvedLocalCenter==null||localOrientation==null)
                throw new IllegalArgumentException("Incomplete anatomical mesh pose");
            localOrientation=new Quaternionf(localOrientation).normalize();
        }

        @Override public Quaternionf localOrientation(){
            return new Quaternionf(localOrientation);
        }

        static MeshPose link(Vec3 start,Vec3 end){
            return new MeshPose(start,start,end,start.add(end).scale(.5),
                AnatomyKinematics.orientationAlongY(start,end,new Quaternionf()));
        }

        static MeshPose point(Vec3 center,Quaternionf orientation){
            return new MeshPose(center,center,center,center,orientation);
        }
    }

    private final BodyFrame frame;
    private final Segment torso;
    private final Segment neck;
    private final Segment head;
    private final Map<AnatomyRegion,MeshPose> appendages;
    private final double jawHinge;
    private final double fringeAngle;

    private BodyPose(BodyFrame frame,Segment torso,Segment neck,Segment head,
                     Map<AnatomyRegion,MeshPose> appendages,double jawHinge){
        this(frame,torso,neck,head,appendages,jawHinge,.16);
    }

    private BodyPose(BodyFrame frame,Segment torso,Segment neck,Segment head,
                     Map<AnatomyRegion,MeshPose> appendages,double jawHinge,double fringeAngle){
        if(!Double.isFinite(jawHinge)||jawHinge<0||jawHinge>1.2)
            throw new IllegalArgumentException("Invalid jaw hinge angle");
        if(!Double.isFinite(fringeAngle)||fringeAngle<0||fringeAngle>1.55)
            throw new IllegalArgumentException("Invalid fringe angle");
        this.frame=frame;
        this.torso=torso;
        this.neck=neck;
        this.head=head;
        this.appendages=Map.copyOf(appendages);
        this.jawHinge=jawHinge;
        this.fringeAngle=fringeAngle;
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head){
        return fromLocal(frame,torso,neck,head,Vec3.ZERO,Vec3.ZERO,Vec3.ZERO);
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head,
                              Vec3 torsoRotation,Vec3 neckRotation,Vec3 headRotation){
        return fromLocal(frame,torso,neck,head,torsoRotation,neckRotation,headRotation,Map.of());
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head,
                              Vec3 torsoRotation,Vec3 neckRotation,Vec3 headRotation,
                              Map<AnatomyRegion,MeshPose> appendages){
        return fromLocal(frame,torso,neck,head,torsoRotation,neckRotation,headRotation,
            appendages,.065);
    }

    static BodyPose fromLocal(BodyFrame frame,Vec3 torso,Vec3 neck,Vec3 head,
                              Vec3 torsoRotation,Vec3 neckRotation,Vec3 headRotation,
                              Map<AnatomyRegion,MeshPose> appendages,double jawHinge){
        return new BodyPose(frame,
            new Segment(torso,.47,torsoRotation),
            new Segment(neck,.28,neckRotation),
            new Segment(head,.39,headRotation),appendages,jawHinge);
    }

    BodyPose withAppendages(Map<AnatomyRegion,MeshPose> solved){
        return new BodyPose(frame,torso,neck,head,solved,jawHinge,fringeAngle);
    }

    BodyPose withPosture(int currentPosture,int targetPosture){
        if(currentPosture==targetPosture)return this;
        BodyPose previousRest=restSkeleton(frame,currentPosture);
        BodyPose targetRest=restSkeleton(frame,targetPosture);
        return new BodyPose(frame,
            reposition(torso,previousRest.torso,targetRest.torso),
            reposition(neck,previousRest.neck,targetRest.neck),
            reposition(head,previousRest.head,targetRest.head),
            appendages,jawHinge,fringeAngle);
    }

    private static Segment reposition(Segment current,Segment previousRest,Segment targetRest){
        Vec3 displacement=current.localCenter().subtract(previousRest.localCenter());
        return new Segment(targetRest.localCenter().add(displacement),
            current.radius(),current.localRotation());
    }

    BodyPose withJawHinge(double angle){
        return new BodyPose(frame,torso,neck,head,appendages,angle,fringeAngle);
    }

    BodyPose withFringeAngle(double angle){
        return new BodyPose(frame,torso,neck,head,appendages,jawHinge,angle);
    }

    record LocalDisplacement(Vec3 torso,Vec3 neck,Vec3 head) {
        LocalDisplacement {
            if(torso==null||neck==null||head==null)
                throw new IllegalArgumentException("Incomplete body-pose displacement");
        }
    }

    LocalDisplacement localDisplacementFrom(BodyPose rest) {
        if(rest==null)throw new IllegalArgumentException("Missing rest body pose");
        return new LocalDisplacement(
            torso.localCenter.subtract(rest.torso.localCenter),
            neck.localCenter.subtract(rest.neck.localCenter),
            head.localCenter.subtract(rest.head.localCenter)
        );
    }

    BodyPose withHeadCenter(Vec3 center){
        if(center==null||!Double.isFinite(center.x)||!Double.isFinite(center.y)||!Double.isFinite(center.z))
            throw new IllegalArgumentException("Invalid solved head center");
        return new BodyPose(frame,torso,neck,
            new Segment(center,head.radius(),head.localRotation()),appendages,jawHinge,fringeAngle);
    }

    BodyPose withHeadAim(double yaw,double pitch,double roll){
        if(!Double.isFinite(yaw)||!Double.isFinite(pitch)||!Double.isFinite(roll))
            throw new IllegalArgumentException("Invalid solved head aim");
        Quaternionf aim=new Quaternionf()
            .rotateY((float)Math.max(-2.09439510239,Math.min(2.09439510239,yaw)))
            .rotateX((float)Math.max(-.78,Math.min(.78,pitch)))
            .rotateZ((float)Math.max(-.78,Math.min(.78,roll)));
        Quaternionf orientation=head.localOrientation().mul(aim).normalize();
        return new BodyPose(frame,torso,neck,
            new Segment(head.localCenter(),head.radius(),rotationVector(orientation)),
            appendages,jawHinge,fringeAngle);
    }

    private static Vec3 rotationVector(Quaternionf orientation){
        Quaternionf q=new Quaternionf(orientation).normalize();
        if(q.w<0)q.set(-q.x,-q.y,-q.z,-q.w);
        double w=Math.max(-1,Math.min(1,q.w));
        double angle=2*Math.acos(w);
        double sine=Math.sqrt(Math.max(0,1-w*w));
        if(angle<1.0e-7||sine<1.0e-7)return Vec3.ZERO;
        return new Vec3(q.x/sine*angle,q.y/sine*angle,q.z/sine*angle);
    }

    double jawHinge(){return jawHinge;}
    double fringeAngle(){return fringeAngle;}
    Map<AnatomyRegion,MeshPose> appendages(){return appendages;}

    static Quaternionf interpolateOrientation(Quaternionf current,Quaternionf target,double amount){
        double finiteAmount=Double.isFinite(amount)?amount:0;
        float blend=(float)Math.max(0,Math.min(1,finiteAmount));
        return new Quaternionf(current).slerp(target,blend).normalize();
    }

    static Vec3 rotateAround(Vec3 pivot,Vec3 point,Quaternionf orientation){
        return rotateOffsetFrom(pivot,point,orientation);
    }

    static Vec3 rotateOffsetFrom(Vec3 parent,Vec3 child,Quaternionf parentOrientation){
        org.joml.Vector3f offset=new org.joml.Vector3f(
            (float)(child.x-parent.x),(float)(child.y-parent.y),(float)(child.z-parent.z));
        parentOrientation.transform(offset);
        return parent.add(offset.x,offset.y,offset.z);
    }

    static Quaternionf orientation(Vec3 rotationVector){
        double angle=rotationVector.length();
        if(!Double.isFinite(angle)||angle<1.0e-8)return new Quaternionf();
        return new Quaternionf().rotationAxis((float)angle,
            (float)(rotationVector.x/angle),(float)(rotationVector.y/angle),(float)(rotationVector.z/angle));
    }

    static Quaternionf composeHeadOrientation(Quaternionf torso,Quaternionf neck,Quaternionf head){
        if(torso==null||neck==null||head==null)
            throw new IllegalArgumentException("Incomplete articulated head orientation");
        return new Quaternionf(torso).mul(neck).mul(head).normalize();
    }

    /** Compose a segment's root-relative orientation after the support-frame rotation. */
    static Quaternionf combineOrientation(Quaternionf supportFrame,Quaternionf rootRelative){
        return new Quaternionf(supportFrame).mul(rootRelative).normalize();
    }

    static BodyPose rest(BodyFrame frame,int posture){
        BodyPose skeleton=restSkeleton(frame,posture);
        return skeleton.withAppendages(solveAppendages(
            skeleton,0,0,posture,Hunter.IDLE,1,0,0,Vec3.ZERO,0,
            BodySupport.Sample.fromMask(0)));
    }

    private static BodyPose restSkeleton(BodyFrame frame,int posture){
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
            new Segment(head,.39,Vec3.ZERO),Map.of(),.065);
    }

    AnatomyPose anatomy(){return AnatomyPose.fromBodyPose(this);}

    BodyFrame frame(){return frame;}
    Segment torso(){return torso;}
    Segment neck(){return neck;}
    Segment head(){return head;}

    /** The same torso -> neck -> head pivot order used by the procedural renderer. */
    record ArticulatedAnchors(Vec3 torso,Vec3 spine,Vec3 neck,Vec3 head){
        ArticulatedAnchors {
            if(torso==null||spine==null||neck==null||head==null)
                throw new IllegalArgumentException("Incomplete articulated anchors");
        }
    }

    ArticulatedAnchors articulatedAnchors(){
        Vec3 hip=torso.localCenter();
        Vec3 neckPivot=rotateAround(hip,neck.localCenter(),torso.localOrientation());
        Vec3 headAfterTorso=rotateAround(
            hip,head.localCenter(),torso.localOrientation());
        Vec3 headPivot=rotateAround(neckPivot,headAfterTorso,neck.localOrientation());
        return new ArticulatedAnchors(hip,hip.lerp(neckPivot,.36),neckPivot,headPivot);
    }

    Vec3 neckAnchorLocal(){return articulatedAnchors().neck();}
    Vec3 headAnchorLocal(){return articulatedAnchors().head();}

    Vec3 torsoWorld(){return frame.toWorld(torso.localCenter);}
    Vec3 neckWorld(){return frame.toWorld(neckAnchorLocal());}
    Vec3 headWorld(){return frame.toWorld(headAnchorLocal());}
    AABB torsoBounds(){return bounds(torsoWorld(),torso.radius);}
    AABB neckBounds(){return bounds(neckWorld(),neck.radius);}
    AABB headBounds(){return bounds(headWorld(),head.radius);}

    static double shoulderBraceBlend(double age){
        double ticks=Math.max(0,age);
        return Stride.ease((float)(ticks/2.4))*Stride.ease((float)((10-ticks)/5.5));
    }

    private static EnumMap<AnatomyRegion,MeshPose> solveAppendages(
            BodyPose body,double gaitPhase,double travel,int posture,int action,
            int swingSide,int actionAge,int gapFootSide,Vec3 gapFootDirection,
            double gapFootBlend,BodySupport.Sample support){
        if(support==null)throw new IllegalArgumentException("Missing appendage support sample");
        EnumMap<AnatomyRegion,MeshPose> result=new EnumMap<>(AnatomyRegion.class);
        double movement=clamp(Math.max(0,travel)*3.4,0,1);
        double airborne=action==Hunter.LEAP||action==Hunter.COIL||
            action==Hunter.OBSTACLE_JUMP?.18:0;
        double landing=action==Hunter.LAND?.04:0;
        Vec3 hip=body.torso.localCenter;
        Vec3 neck=body.neckAnchorLocal();

        double thighLength=AnatomyGeometry.THIGH.height()-.065;
        double shinLength=AnatomyGeometry.SHIN.height()-.065;
        double upperArmLength=AnatomyGeometry.ARM.height()-.065;
        double forearmLength=AnatomyGeometry.FOREARM.height()-.065;

        for(int sign:new int[]{-1,1}){
            int index=sign<0?0:1;
            double legPhase=gaitPhase+(index==1?Math.PI:0);
            double legSwing=Math.cos(legPhase);
            double legLift=Math.max(0,Math.sin(legPhase))*movement;

            Vec3 legRoot=hip.add(sign*.156,
                .032*sign*(1-movement)-.05*legLift,
                .086*legSwing*movement);
            Vec3 foot=new Vec3(
                sign*(.233+.045*legSwing*movement),
                .164+.22*legLift+airborne+landing,
                -.09+.36*legSwing*movement);
            if(posture==Hunter.LOW){
                foot=foot.add(sign*.10,-.015,-1.48);
            }else if(posture==Hunter.BENT){
                foot=foot.add(0,0,-.48);
            }
            if(sign==gapFootSide&&gapFootBlend>1.0e-6){
                foot=foot.add(gapFootDirection.scale(.82*gapFootBlend))
                    .add(0,.32*gapFootBlend,0);
            }
            BodySupport.Contact footContact=support.contact(index);
            if(footContact!=null&&legLift<.04)foot=footContact.targetCenter();

            Vec3 kneePole=legRoot.add(sign*.30,-.36,.55+.12*legSwing);
            AnatomyKinematics.TwoBoneJoint leg=AnatomyKinematics.projectTwoBoneJoint(
                legRoot,foot,kneePole,thighLength,shinLength);
            Vec3 knee=leg.joint();
            foot=leg.target();
            AnatomyRegion thigh=sign<0?AnatomyRegion.LEFT_THIGH:AnatomyRegion.RIGHT_THIGH;
            AnatomyRegion shin=sign<0?AnatomyRegion.LEFT_SHIN:AnatomyRegion.RIGHT_SHIN;
            AnatomyRegion footRegion=sign<0?AnatomyRegion.LEFT_FOOT:AnatomyRegion.RIGHT_FOOT;
            result.put(thigh,MeshPose.link(legRoot,knee));
            result.put(shin,MeshPose.link(knee,foot));
            double footPitch=-.14*legLift+.035*legSwing*movement-
                .22*gapFootBlend*(sign==gapFootSide?1:0);
            result.put(footRegion,MeshPose.point(foot,
                new Quaternionf().rotationX((float)footPitch)));

            double armPhase=gaitPhase+(index==0?Math.PI:0);
            double armSwing=Math.sin(armPhase)*movement;
            double armLift=Math.max(0,Math.cos(armPhase))*movement;
            Vec3 shoulder=neck.add(sign*.437,-.04,-.02);
            Vec3 hand=new Vec3(
                sign*(.58+.055*armSwing),
                .78+.13*armLift,
                .27-.22*armSwing);

            double strike=attackBlend(action,actionAge);
            if(isStrikeAction(action)&&sign==swingSide){
                Vec3 target=switch(action){
                    case Hunter.SWIPE -> new Vec3(sign*1.28,1.24,1.42);
                    case Hunter.HAMMER -> new Vec3(sign*.50,3.38,.18);
                    case Hunter.REEL -> new Vec3(sign*.22,.82,2.20);
                    case Hunter.MAUL -> new Vec3(sign*.54,1.08,1.48);
                    default -> hand;
                };
                hand=hand.lerp(target,strike);
            }else if(action==Hunter.BITE||action==Hunter.SNAP){
                hand=hand.lerp(new Vec3(sign*.365,1.52,1.03),
                    smooth01(actionAge/7.0));
            }else if(action==Hunter.HOLD){
                hand=hand.lerp(new Vec3(sign*.34,1.17,1.02),.8);
            }else if(action==Hunter.RELEASE){
                hand=hand.lerp(new Vec3(sign*.82,1.28,.48),smooth01(actionAge/5.0));
            }else if(action==Hunter.SHOULDER){
                double brace=shoulderBraceBlend(actionAge);
                Vec3 tucked=new Vec3(sign*.78,1.24,-.62);
                Vec3 guarded=new Vec3(sign*.68,1.47,-.36);
                hand=hand.lerp(tucked.lerp(guarded,brace),brace);
            }else if(airborne>0){
                hand=hand.add(0,.10, .26);
            }
            BodySupport.Contact handContact=support.contact(index+2);
            if(handContact!=null&&action==Hunter.IDLE&&armLift<.04)
                hand=handContact.targetCenter();

            Vec3 elbowPole=shoulder.add(sign*.28,-.48,.46+.08*armSwing);
            AnatomyKinematics.TwoBoneJoint arm=AnatomyKinematics.projectTwoBoneJoint(
                shoulder,hand,elbowPole,upperArmLength,forearmLength);
            Vec3 elbow=arm.joint();
            hand=arm.target();
            AnatomyRegion upperArm=sign<0?AnatomyRegion.LEFT_UPPER_ARM:AnatomyRegion.RIGHT_UPPER_ARM;
            AnatomyRegion forearm=sign<0?AnatomyRegion.LEFT_FOREARM:AnatomyRegion.RIGHT_FOREARM;
            AnatomyRegion palm=sign<0?AnatomyRegion.LEFT_PALM:AnatomyRegion.RIGHT_PALM;
            result.put(upperArm,MeshPose.link(shoulder,elbow));
            MeshPose forePose=MeshPose.link(elbow,hand);
            result.put(forearm,forePose);
            // Store the rendered palm mesh orientation. The client wrist pad
            // frame applies its own +90 degree basis change before digits()
            // turns the mesh back by -90 degrees.
            result.put(palm,MeshPose.point(hand,forePose.localOrientation()));
        }
        return result;
    }

    private static boolean isStrikeAction(int action){
        return action==Hunter.SWIPE||action==Hunter.HAMMER||
            action==Hunter.REEL||action==Hunter.MAUL;
    }

    private static int strikeWindup(int action){
        return switch(action){
            case Hunter.HAMMER -> 18;
            case Hunter.REEL -> 10;
            case Hunter.MAUL -> 14;
            default -> 11;
        };
    }

    private static int strikeRecovery(int action){
        return switch(action){
            case Hunter.HAMMER -> 20;
            case Hunter.REEL -> 12;
            case Hunter.MAUL -> 16;
            default -> 13;
        };
    }

    private static double attackBlend(int action,int age){
        if(!isStrikeAction(action))return 0;
        int wind=strikeWindup(action),recovery=strikeRecovery(action);
        double enter=smooth01((age+1.0)/Math.max(1,wind));
        double leave=smooth01((wind+recovery-age)/Math.max(1,recovery*.45));
        return enter*leave;
    }

    private static double smooth01(double value){
        double t=Math.max(0,Math.min(1,value));
        return t*t*(3-2*t);
    }

    private static double clamp(double value,double min,double max){
        return Math.max(min,Math.min(max,value));
    }

    private static AABB bounds(Vec3 center,double radius){
        return new AABB(center.x-radius,center.y-radius,center.z-radius,
            center.x+radius,center.y+radius,center.z+radius);
    }

    /**
     * Server-tick, mass-weighted springs over the neutral posture anchors.
     * Advances gait phase, independent turning, braking, impact response and
     * bounded support-contact translation/angular loading. A six-pass inverse-mass
     * projection preserves torso-neck and neck-head joint lengths and removes
     * radial joint velocity. This remains a constrained kinematic rig, not a
     * deformable-body or root-collision solver.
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
        private double jawHinge=.065,jawVelocity;
        private float previousYaw,previousHeadYaw;
        private int previousPosture=-1,previousAction=Hunter.IDLE;
        private boolean initialized;

        private int actionAge;

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,0,1);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,int supportMask){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,supportMask,1);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,int supportMask,int swingSide){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,
                BodySupport.Sample.fromMask(supportMask),swingSide);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,BodySupport.Sample support){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,action,support,1);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,
                         BodySupport.Sample support,int swingSide){
            return advance(frame,posture,localMovement,relativeHeadYaw,bodyYaw,
                action,support,swingSide,0,Vec3.ZERO,0);
        }

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,
                         float relativeHeadYaw,float bodyYaw,int action,
                         BodySupport.Sample support,int swingSide,int gapFootSide,
                         Vec3 gapFootDirection,double gapFootBlend){
            if(gapFootDirection==null)
                throw new IllegalArgumentException("Missing gap-foot direction");
            gapFootBlend=Double.isFinite(gapFootBlend)?clamp(gapFootBlend,0,1):0;
            if(gapFootSide!=-1&&gapFootSide!=1)gapFootBlend=0;
            Vec3 normalizedGapDirection=gapFootDirection.lengthSqr()>1.0e-10
                ?gapFootDirection.normalize():Vec3.ZERO;
            if(normalizedGapDirection.lengthSqr()<1.0e-10)gapFootBlend=0;
            BodyPose base=restSkeleton(frame,posture);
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

            if(!initialized||action!=previousAction)actionAge=0;
            else actionAge=Math.min(1200,actionAge+1);
            double shoulderBrace=action==Hunter.SHOULDER?shoulderBraceBlend(actionAge):0;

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
                action==Hunter.HOLD||action==Hunter.BITE?.08:
                action==Hunter.SHOULDER?.075:0;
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

            solveCoupledChain(base);

            // Root-relative angular state uses the same distal-to-proximal
            // mass chain as segment centers, but has tighter angular limits.
            Vec3 headRotationTarget=new Vec3(
                clamp(-forward*.026+reach*.16,-.12,.12)+.055*shoulderBrace,
                clamp(headTurnMomentum*.11,-.18,.18),
                clamp(-turnMomentum*.05-lateral*.025,-.11,.11))
                .add(supportRotation.scale(.10));
            Vec3 neckRotationTarget=new Vec3(
                -forward*.014+reach*.045+.095*shoulderBrace,
                turnMomentum*.052+headTurnMomentum*.035,
                -lateral*.022+supportBalance.x*.035)
                .add(supportRotation.scale(.28));
            Vec3 torsoRotationTarget=new Vec3(
                -braking*.018+.12*shoulderBrace,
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

            double jawTarget=jawTarget(action,actionAge,gaitPhase);
            double jawAcceleration=(jawTarget-jawHinge)*.42-jawVelocity*.62;
            jawVelocity=clamp(jawVelocity+jawAcceleration,-.12,.12);
            jawHinge=clamp(jawHinge+jawVelocity,0,1.12);
            double fringeAngle=clamp(.16-.8*jawHinge+.095*travel+
                .045*Math.sin(gaitPhase*.23)+(posture==Hunter.BENT?.91:0),0,1.55);

            previousMovement=localMovement;
            previousYaw=bodyYaw;
            previousHeadYaw=relativeHeadYaw;
            previousPosture=posture;
            previousAction=action;
            initialized=true;

            BodyPose solved=fromLocal(frame,
                base.torso.localCenter.add(torsoOffset),
                base.neck.localCenter.add(neckOffset),
                base.head.localCenter.add(headOffset),
                torsoRotation,neckRotation,headRotation).withJawHinge(jawHinge)
                    .withFringeAngle(fringeAngle);
            return solved.withAppendages(solveAppendages(
                solved,gaitPhase,travel,posture,action,swingSide,actionAge,
                gapFootSide,normalizedGapDirection,gapFootBlend,support));
        }

        static double jawTarget(int action,int age,double gaitPhase){
            int tick=Math.max(0,age);
            return clamp(switch(action){
                case Hunter.ROARING -> .96;
                case Hunter.SNAP -> .055+.84*smooth01(tick/4.0)*(1-.42*smooth01((tick-8)/7.0));
                case Hunter.BITE -> .045+.72*smooth01(tick/8.0)*(1-smooth01((tick-24)/18.0));
                case Hunter.FEED -> .17+.035*Math.sin(tick*.31);
                case Hunter.HOLD -> .24;
                case Hunter.RELEASE -> .055+.24*(1-smooth01(tick/12.0));
                case Hunter.SWIPE -> .21;
                case Hunter.HAMMER -> .27;
                case Hunter.REEL -> .33;
                case Hunter.MAUL -> .29;
                case Hunter.LEAP, Hunter.COIL -> .16;
                case Hunter.OBSTACLE_JUMP -> .12;
                default -> .065+.018*(.5+.5*Math.sin(gaitPhase*.5));
            },0,1.12);
        }

        private static double smooth01(double value){
            double t=clamp(value,0,1);
            return t*t*(3-2*t);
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

        private record JointState(Vec3 position,Vec3 velocity){}
        private record JointPair(JointState proximal,JointState distal){}

        private static JointPair projectJointDistance(JointState proximal,JointState distal,
                                                       double restLength,
                                                       double proximalMass,double distalMass,
                                                       Vec3 restDirection){
            Vec3 delta=distal.position().subtract(proximal.position());
            double distance=delta.length();
            Vec3 direction=distance>1.0e-9?delta.scale(1.0/distance):
                restDirection.lengthSqr()>1.0e-12?restDirection.normalize():new Vec3(0,1,0);
            double error=distance-restLength;
            double proximalInverseMass=1.0/proximalMass;
            double distalInverseMass=1.0/distalMass;
            double inverseMassSum=proximalInverseMass+distalInverseMass;

            Vec3 proximalPosition=proximal.position().add(
                direction.scale(error*proximalInverseMass/inverseMassSum));
            Vec3 distalPosition=distal.position().subtract(
                direction.scale(error*distalInverseMass/inverseMassSum));

            double radialVelocity=distal.velocity().subtract(proximal.velocity()).dot(direction);
            Vec3 proximalVelocity=proximal.velocity().add(
                direction.scale(radialVelocity*proximalInverseMass/inverseMassSum));
            Vec3 distalVelocity=distal.velocity().subtract(
                direction.scale(radialVelocity*distalInverseMass/inverseMassSum));
            return new JointPair(new JointState(proximalPosition,proximalVelocity),
                new JointState(distalPosition,distalVelocity));
        }

        private void solveCoupledChain(BodyPose rest){
            JointState torso=new JointState(rest.torso.localCenter.add(torsoOffset),torsoVelocity);
            JointState neck=new JointState(rest.neck.localCenter.add(neckOffset),neckVelocity);
            JointState head=new JointState(rest.head.localCenter.add(headOffset),headVelocity);
            double torsoNeckLength=rest.torso.localCenter.distanceTo(rest.neck.localCenter);
            double neckHeadLength=rest.neck.localCenter.distanceTo(rest.head.localCenter);
            Vec3 torsoNeckDirection=rest.neck.localCenter.subtract(rest.torso.localCenter);
            Vec3 neckHeadDirection=rest.head.localCenter.subtract(rest.neck.localCenter);

            for(int iteration=0;iteration<48;iteration++){
                JointPair torsoNeck=projectJointDistance(torso,neck,torsoNeckLength,
                    TORSO_MASS,NECK_MASS,torsoNeckDirection);
                torso=torsoNeck.proximal();
                neck=torsoNeck.distal();
                JointPair neckHead=projectJointDistance(neck,head,neckHeadLength,
                    NECK_MASS,HEAD_MASS,neckHeadDirection);
                neck=neckHead.proximal();
                head=neckHead.distal();

                double torsoError=Math.abs(torso.position().distanceTo(neck.position())-torsoNeckLength);
                double neckError=Math.abs(neck.position().distanceTo(head.position())-neckHeadLength);
                if(Math.max(torsoError,neckError)<1.0e-10)break;
            }

            torsoOffset=torso.position().subtract(rest.torso.localCenter);
            neckOffset=neck.position().subtract(rest.neck.localCenter);
            headOffset=head.position().subtract(rest.head.localCenter);
            torsoVelocity=torso.velocity();
            neckVelocity=neck.velocity();
            headVelocity=head.velocity();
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
