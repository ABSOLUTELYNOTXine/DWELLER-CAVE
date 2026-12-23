package io.github.lexlavelock.vorax;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Deterministic regression checks for the continuous body-support load solver. */
public final class BodySupportCheck {
    private BodySupportCheck(){}

    public static void main(String[] args){
        List<BodySupport.Contact> all=List.of(
            contact(0,-.4,-1.0),contact(1,.4,-1.0),
            contact(2,-.6,1.0),contact(3,.6,1.0));
        BodySupport.Sample balanced=new BodySupport.Sample(15,all,Vec3.ZERO);
        near(BodySupport.balance(balanced),Vec3.ZERO,1.0e-8,
            "Symmetric four-point support must not bias the body.");
        BodySupport.Load balancedLoad=BodySupport.load(balanced);
        near(balancedLoad.translation(),Vec3.ZERO,1.0e-8,
            "Symmetric contacts must not translate the body.");
        near(balancedLoad.rotation(),Vec3.ZERO,1.0e-8,
            "Symmetric contacts must not tilt the body.");

        BodySupport.Sample leftOnly=new BodySupport.Sample(0b0101,
            List.of(contact(0,-.4,-1.0),contact(2,-.6,1.0)),Vec3.ZERO);
        Vec3 left=BodySupport.balance(leftOnly);
        require(left.x<-.01&&left.x>=-.056,
            "Asymmetric support must shift the torso toward the planted left side.");
        require(Double.isFinite(left.x)&&Double.isFinite(left.z),
            "The support correction must remain finite.");
        BodySupport.Load leftLoad=BodySupport.load(leftOnly);
        require(leftLoad.rotation().z>.01&&leftLoad.rotation().z<=.060,
            "Left-side support must produce a bounded roll toward the planted side.");

        BodySupport.Sample frontOnly=new BodySupport.Sample(0b1100,
            List.of(contact(2,-.6,1.0),contact(3,.6,1.0)),Vec3.ZERO);
        Vec3 front=BodySupport.balance(frontOnly);
        require(front.z>.01&&front.z<=.040,
            "Front-only support must shift the body toward the planted forelimbs.");
        require(BodySupport.load(frontOnly).rotation().x>.01,
            "Forelimb-only support must produce a bounded forward pitch.");

        BodySupport.Sample rearOnly=new BodySupport.Sample(0b0011,
            List.of(contact(0,-.4,-1.0),contact(1,.4,-1.0)),Vec3.ZERO);
        Vec3 rear=BodySupport.balance(rearOnly);
        require(rear.z<-.01&&rear.z>=-.040,
            "Rear-only support must shift the body toward the planted hindlimbs.");
        require(BodySupport.load(rearOnly).rotation().x<-.01,
            "Hindlimb-only support must produce a bounded rearward pitch.");

        Vec3 bounded=BodySupport.balance(new BodySupport.Sample(1,
            List.of(contact(0,-20,-20)),Vec3.ZERO));
        require(Math.abs(bounded.x)<=.056&&Math.abs(bounded.z)<=.040,
            "Extreme probe coordinates must never destabilize the body solver.");
        BodySupport.Load boundedLoad=BodySupport.load(new BodySupport.Sample(1,
            List.of(contact(0,-20,-20)),Vec3.ZERO));
        require(Math.abs(boundedLoad.rotation().x)<=.055&&Math.abs(boundedLoad.rotation().z)<=.060,
            "Extreme contact offsets must not generate unbounded angular corrections.");

        Vec3 legacy=BodySupport.balance(0b0101);
        Vec3 empty=BodySupport.balance(BodySupport.Sample.fromMask(0b0101));
        near(empty,legacy,1.0e-8,
            "Legacy mask-only callers must preserve their original support response.");

        BodyFrame frame=BodyFrame.of(new Vec3(0,64,0),
            net.minecraft.core.Direction.DOWN,0,0);
        BodyPose neutral=BodyPose.rest(frame,Hunter.TALL);
        BodyPose.Simulation simulation=new BodyPose.Simulation();
        BodySupport.Sample rightContacts=new BodySupport.Sample(0b1010,
            List.of(contact(1,.4,-1.0),contact(3,.6,1.0)),Vec3.ZERO);
        BodyPose loaded=neutral;
        for(int tick=0;tick<24;tick++){
            loaded=simulation.advance(frame,Hunter.TALL,Vec3.ZERO,0,0,
                Hunter.IDLE,rightContacts,1);
        }
        require(loaded.torso().localCenter().x>neutral.torso().localCenter().x+.002,
            "Real right-side contacts must load the server torso spring toward the planted side.");
        require(loaded.torso().localRotation().z<-.002,
            "Real right-side contacts must feed bounded roll into the torso angular spring.");

        System.out.println("Body support solver checks passed: 8 groups.");
    }

    private static BodySupport.Contact contact(int index,double x,double z){
        return new BodySupport.Contact(index,new Vec3(x,0,z),.45);
    }

    private static void near(Vec3 actual,Vec3 expected,double epsilon,String message){
        require(actual.distanceTo(expected)<=epsilon,message+" actual="+actual+" expected="+expected);
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new IllegalStateException(message);
    }
}
