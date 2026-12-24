package io.github.lexlavelock.vorax;

import net.minecraft.util.Mth;

/** Posture transitions and support-surface adjustment for the procedural body pose. */
final class SkinPosture {
    private SkinPosture(){}

    static void update(Hunter h,SkinMotion m,Clearance clearance,float partial,float t,boolean first){
            boolean airborne=m.action==Hunter.LEAP||m.action==Hunter.OBSTACLE_JUMP||m.action==Hunter.COIL||m.action==Hunter.LAND;
            boolean floor=clearance.horizontal()&&!airborne;
            float dt=first?20:m.dt;
            // The server commits to a passage along the route, independent of head yaw.
            // Fold hips, catch the floor, then bring the ribs below the lintel.
            // When the next cell is lower again, start from the existing crouch.
            int depth=floor?h.entry():0;
            boolean entering=depth!=0;
            float age=entering?h.entryAge()+partial:-1;
            if(entering){
                m.lower=age;
                m.dropSide=h.firstHand();
                m.settling=Stride.ease(age/5)*Stride.ease((Hunter.lowerTicks(depth)+3-age)/6);
            }else{
                m.lower=-1;
                m.settling=Mth.approach(m.settling,0,dt*.14f);
            }
            boolean tunnel=floor&&(h.entry()==Hunter.LOW||h.body()==Hunter.LOW&&!airborne&&m.action!=Hunter.LAND);
            boolean low=tunnel||h.body()==Hunter.LOW;
            boolean bend=low||h.entry()==Hunter.BENT||h.body()==Hunter.BENT;
            if(low)m.recover=t+5;
            boolean unfolding=!bend&&t>=m.recover&&(m.duck>.08f||m.tuck>.08f);
            m.rising=Mth.approach(m.rising,unfolding?1:0,dt*.15f);
            float drop=airborne||!floor?.31f:.063f;
            if(entering){
                // Never lift a crawling hunter in order to replay an entrance.
                m.duck=Mth.approach(m.duck,Math.max(m.duck,Mth.clamp((age-.7f)/(depth==Hunter.LOW?12.6f:15.7f),0,1)),dt*.09f);
                if(depth==Hunter.LOW){
                    float fold=Mth.clamp((age-8)/12.5f,0,1);
                    m.tuck=Mth.approach(m.tuck,Math.max(m.tuck,fold),dt*.09f);
                    m.squeeze=Mth.approach(m.squeeze,Math.max(m.squeeze,fold),dt*.09f);
                }else{
                    m.tuck=Mth.approach(m.tuck,0,dt*.046f);
                    m.squeeze=Math.min(m.squeeze,m.tuck);
                }
            }else{
                m.duck=Mth.approach(m.duck,bend||m.tuck>.23f?1:0,dt*(bend?.075f:.045f));
                // On open ground the shoulders tip first. The back legs trail by a few ticks.
                boolean settle=low&&!tunnel&&floor;
                m.tuck=Mth.approach(m.tuck,low?1:0,dt*(low?settle?drop*Stride.ease(m.duck/.48f):drop:t<m.recover?0:.046f));
                m.squeeze=Mth.approach(m.squeeze,tunnel?1:0,dt*(tunnel?.064f:t<m.recover&&floor?.0f:.048f));
            }
            m.stand=Mth.approach(m.stand,h.body()==Hunter.LOOM?1:0,dt*.052f);
            // A spring already has both hands underneath the chest. Absorb
            // the landing, straighten the elbows and drive the hips up before
            // the next attack. A low roof keeps the normal tunnel recovery.
            if(m.action==Hunter.LAND)m.landedAt=m.actionStart;
            float after=t-m.landedAt;
            if(after>3&&after<=23&&clearance.horizontal()&&
                    !entering&&!tunnel&&(m.action==Hunter.LAND||h.body()==Hunter.LOOM||h.body()==Hunter.TALL)){
                m.recover=t;
                m.tuck=Math.min(m.tuck,1-Stride.ease((after-3)/9));
                m.duck=Math.min(m.duck,1-Stride.ease((after-9)/12));
                if(h.body()==Hunter.LOOM)m.stand=Math.max(m.stand,Stride.ease((after-10)/12));
            }
            m.low=Stride.ease(m.tuck);
            m.slot=Math.min(Stride.ease(m.squeeze),m.low);
            m.bent=(1-m.low)*Stride.ease(m.duck);
            m.loom=(1-m.low-m.bent)*Stride.ease(m.stand);
            // A floor crawl recovers through a hand-supported crouch. Keep
            // the rear leg loaded while the first knee steps under the hips.
            m.press=m.rising*Stride.ease(m.duck)*(1-m.low)*(1-m.slope);
            if(h.bracing()){
                m.rim=h.rimAge()+partial;
                m.hookSide=h.rimLead();
            }else if(m.emerge<=0)m.rim=-1;
            m.drag=Stride.ease((m.rim-9)/10);
            m.stepIn=Stride.ease((m.rim-16)/12);
            m.firstStep=Stride.ease((m.rim-23)/11);
            m.emerge=Mth.approach(m.emerge,h.bracing()?Stride.ease(m.rim/6)*Stride.ease((Hunter.RECOVERED-m.rim)/7):0,dt*.16f);
            if(m.rim>0&&m.rim<Hunter.RECOVERED&&!bend){
                // Let the knees follow the lip only once the sternum is outside.
                m.recover=t;
                m.tuck=Math.min(m.tuck,1-Stride.ease((m.rim-15)/10));
                m.squeeze=Math.min(m.squeeze,m.tuck);
                m.duck=Math.min(m.duck,1-Stride.ease((m.rim-22)/12));
                m.stand=Math.max(m.stand,Stride.ease((m.rim-23)/12));
            }
            boolean passage=floor&&(h.entry()!=0||h.body()==Hunter.BENT||tunnel||m.tuck>.23f);
            m.dropLoad=m.settling*Skin.sin(Math.PI*m.duck);
            m.kneel=m.settling*Skin.sin(Math.PI*m.tuck);
            m.passage=Mth.approach(m.passage,passage?1:0,dt*(passage?.103f:.052f));
            m.brace=Stride.ease(m.passage)*m.bent;
            boolean stepping=floor&&h.grade()!=0;
            double lower=stepping?Math.min(0,Math.max(clearance.floor(-.68),clearance.floor(-.43))):0;
            m.slope=Mth.approach(m.slope,stepping?1:0,dt*.135f);
            m.terrain=Mth.lerp(Skin.damp(dt,.32f),m.terrain,Math.max(-1,lower)*m.slope);
            var point=h.workPoint();
            boolean blocked=point.lengthSquared()>0;
            if(blocked){
                m.rotation.transformInverse(m.look.set(point));
                m.workAt=Skin.v(m.look.x,m.look.y,m.look.z);
            }
            // The last strike removes CONTACT. Carry the endpoint through its
            // follow-through, then release the two wrists and resume the gait.
            boolean pound=m.action==Hunter.POUND;
            m.work=Mth.approach(m.work,blocked||pound?1:0,dt*(blocked?.117f:.094f));
            float beat=(int)h.level().getGameTime()-h.strikeTick()+Hunter.DRAW+partial;
            if(beat< -2||beat>22)beat=t-m.actionStart;
            m.slam=pound?Stride.ease((beat-8.35f)/3.45f)*Stride.ease((20-beat)/6.5f):0;
            m.draw=pound?Stride.ease(beat/8.2f)*Stride.ease((12-beat)/3.35f):0;
        }
}
