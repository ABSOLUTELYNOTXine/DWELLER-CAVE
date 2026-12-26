package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Checks gaze rhythm, observed movement, alarm memory and block-work direction. */
public final class PursuitMemoryCheck {
    private PursuitMemoryCheck(){}

    public static void main(String[] args){
        gazeRhythm();
        observedMovement();
        blockWorkDirection();
        System.out.println("PASS pursuit gaze rhythm, witnessed movement and work direction");
    }

    private static void gazeRhythm(){
        PursuitMemory m=new PursuitMemory(new HuntingTrail());
        Vec3 player=Vec3.ZERO,hunter=new Vec3(0,0,5);
        m.observe(0,player,new Vec3(0,0,-1),hunter);
        require(m.unguarded(0),"A witnessed player looking away is initially unguarded.");
        for(int tick=1;tick<=140;tick++){
            boolean looking=tick>=41&&tick<=44||tick>=82&&tick<=85||tick>=123&&tick<=126;
            m.observe(tick,player,new Vec3(0,0,looking?1:-1),hunter);
        }
        require(m.watchful(),"Repeated deliberate checks make the player watchful.");
        require(m.aboutToLook(164),"Three consistent glances predict the next check window.");
        require(m.hasRhythm(164),"The prediction window is exposed to crossing and attack decisions.");
        require(m.wary(140),"Direct attention leaves a temporary alarm memory.");
        require(!m.unguarded(140),"A remembered alarm prevents an attack from treating silence as safety.");
        require(!m.wary(300),"Alarm memory expires instead of persisting forever.");
    }

    private static void observedMovement(){
        PursuitMemory m=new PursuitMemory(new HuntingTrail());
        Vec3 hunter=new Vec3(0,0,5);
        Vec3 look=new Vec3(0,0,-1);
        for(int tick=0;tick<=14;tick++){
            m.observe(tick,new Vec3(tick*.15,0,0),look,hunter);
        }
        require(m.running(),"Consecutive witnessed samples establish a running direction.");
        Vec3 step=m.walkingStep(14);
        require(Math.abs(step.x-.15)<.0001&&Math.abs(step.z)<.0001,
            "The short walking step comes only from observed positions.");
        Vec3 intercept=m.intercept(14,hunter,Math.sqrt(25+Math.pow(14*.15,2)));
        require(intercept!=null&&intercept.x>14*.15,
            "A crossing runner receives a bounded lead point.");
        m.observe(15,new Vec3(13*.15,0,0),look,hunter);
        require(m.turned(15),"A witnessed reversal invalidates the previous lead.");
        require(m.intercept(15,hunter,5)==null,"A cut cannot reuse the stale intercept.");

        PursuitMemory departure=new PursuitMemory(new HuntingTrail());
        Vec3 behind=new Vec3(0,0,-6);
        for(int tick=0;tick<=14;tick++){
            departure.observe(tick,new Vec3(0,0,tick*.15),new Vec3(0,0,1),behind);
        }
        require(departure.walkingAway(14,behind),
            "A sustained straight walk away is distinguishable from a sidestep.");
    }

    private static void blockWorkDirection(){
        PursuitMemory m=new PursuitMemory(new HuntingTrail());
        Vec3 observer=new Vec3(-3.5,.5,.5);
        BlockPos first=new BlockPos(0,0,0),second=new BlockPos(2,0,0);
        m.change(10,first,false,observer);
        require(m.workExit(15,first.getCenter())==null,
            "One isolated block change does not invent a work direction.");
        m.change(20,second,false,observer);
        Vec3 exit=m.workExit(25,second.getCenter());
        require(exit!=null&&exit.x>.99&&Math.abs(exit.z)<.001,
            "A short sequence of neighboring breaks records its observed direction.");
        m.change(21,new BlockPos(20,0,0),true,observer);
        require(m.workExit(22,new BlockPos(20.5,.5,.5))!=null,
            "A new placed block records the visible side of the work face.");
        m.resume(30);
        require(m.workExit(31,new BlockPos(20.5,.5,.5))==null,
            "Changing quarry clears the previous work direction.");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
