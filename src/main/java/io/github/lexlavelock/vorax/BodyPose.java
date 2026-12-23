package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.AABB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Posture-dependent anatomical anchors in a shared support frame.
 * The server advances small spring offsets and synchronizes the local centers.
 * The model is not yet the full gait/contact solver or final collision volume.
 */
final class BodyPose {
    record Segment(Vec3 localCenter,double radius){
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
        return new BodyPose(frame,new Segment(torso,.47),new Segment(neck,.28),new Segment(head,.39));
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
            new Segment(torso,.47),
            new Segment(neck,.28),
            new Segment(head,.39));
    }

    BodyFrame frame(){return frame;}
    Segment torso(){return torso;}
    Segment neck(){return neck;}
    Segment head(){return head;}

    Vec3 torsoWorld(){return torso.worldCenter(frame);}
    Vec3 neckWorld(){return neck.worldCenter(frame);}
    Vec3 headWorld(){return head.worldCenter(frame);}
    AABB torsoBounds(){return torso.worldBounds(frame);}
    AABB neckBounds(){return neck.worldBounds(frame);}
    AABB headBounds(){return head.worldBounds(frame);}

    /**
     * Small, server-tick spring offsets over the neutral posture anchors.
     * This first driver models heading, root translation and major action
     * phases only; it deliberately does not copy the client's gait/contact solver.
     */
    static final class Simulation {
        private Vec3 torsoOffset=Vec3.ZERO,neckOffset=Vec3.ZERO,headOffset=Vec3.ZERO;
        private Vec3 torsoVelocity=Vec3.ZERO,neckVelocity=Vec3.ZERO,headVelocity=Vec3.ZERO;

        BodyPose advance(BodyFrame frame,int posture,Vec3 localMovement,float relativeHeadYaw,int action){
            BodyPose base=rest(frame,posture);
            double forward=Mth.clamp(localMovement.z*1.8,-.8,.8);
            double lateral=Mth.clamp(localMovement.x*1.8,-.8,.8);
            double yaw=Math.toRadians(Mth.clamp(relativeHeadYaw,-85,85));
            double turn=Math.sin(yaw);
            double reach=action==Hunter.LEAP||action==Hunter.COIL||action==Hunter.OBSTACLE_JUMP?.16:
                action==Hunter.LAND?.07:(action==Hunter.SWIPE||action==Hunter.HAMMER||action==Hunter.REEL||action==Hunter.MAUL)?.10:
                action==Hunter.HOLD||action==Hunter.BITE?.08:0;
            boolean airborne=action==Hunter.LEAP||action==Hunter.COIL||action==Hunter.OBSTACLE_JUMP;
            boolean landing=action==Hunter.LAND;

            Vec3 torsoTarget=new Vec3(lateral*.035,landing?-.055:airborne?-.025:0,forward*.055);
            Vec3 neckTarget=new Vec3(turn*.045+lateral*.018,airborne?.035:landing?-.018:0,
                forward*.075+reach*.42);
            Vec3 headTarget=new Vec3(turn*.12,airborne?.055:landing?.018:0,
                (Math.cos(yaw)-1)*.12+forward*.085+reach);

            Spring torso=spring(torsoOffset,torsoVelocity,torsoTarget,.22,.72);
            torsoOffset=torso.position;torsoVelocity=torso.velocity;
            Spring neck=spring(neckOffset,neckVelocity,neckTarget,.24,.70);
            neckOffset=neck.position;neckVelocity=neck.velocity;
            Spring head=spring(headOffset,headVelocity,headTarget,.28,.68);
            headOffset=head.position;headVelocity=head.velocity;

            return fromLocal(frame,
                base.torso.localCenter.add(torsoOffset),
                base.neck.localCenter.add(neckOffset),
                base.head.localCenter.add(headOffset));
        }

        private static Spring spring(Vec3 position,Vec3 velocity,Vec3 target,double stiffness,double damping){
            Vec3 nextVelocity=velocity.add(target.subtract(position).scale(stiffness)).scale(damping);
            Vec3 nextPosition=position.add(nextVelocity);
            return new Spring(nextPosition,nextVelocity);
        }

        private record Spring(Vec3 position,Vec3 velocity){}
    }
}
