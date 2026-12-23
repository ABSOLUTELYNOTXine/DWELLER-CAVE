package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Posture-dependent anatomical rest anchors in a shared support frame.
 * These are stable starting points for the future articulated server pose,
 * not the final animated positions or collision volumes.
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
}
