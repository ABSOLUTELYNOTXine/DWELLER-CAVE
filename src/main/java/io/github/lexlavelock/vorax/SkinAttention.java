package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.SkinMeshes.*;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Per-frame sensory attention, gaze memory, head aim and neck response. */
final class SkinAttention {
    private SkinAttention(){}

    static void advance(Hunter h,SkinMotion m,float partial,float dt,float t){
        float elapsed=t-m.actionStart;
        m.coil=Mth.lerp(Skin.damp(dt,.47f),m.coil,m.action==Hunter.COIL?.17f+.83f*Stride.ease(elapsed/6.8f):0);
        m.air=Mth.lerp(Skin.damp(dt,.59f),m.air,m.action==Hunter.LEAP||m.action==Hunter.OBSTACLE_JUMP?1:0);
        m.impact=Mth.lerp(Skin.damp(dt,.55f),m.impact,m.action==Hunter.LAND?Stride.ease((elapsed+1)/2.85f)*Stride.ease((10-elapsed)/7):0);
        m.smell=Mth.lerp(Skin.damp(dt,.55f),m.smell,m.action==Hunter.SNIFF?SkinMotionCurves.pulse(elapsed,3*Hunter.BREATH_TICKS):0);
        m.hear=Mth.lerp(Skin.damp(dt,.55f),m.hear,m.action==Hunter.LISTEN?SkinMotionCurves.pulse(elapsed,26):0);
        m.shout=Mth.lerp(Skin.damp(dt,.63f),m.shout,m.action==Hunter.ROARING?SkinMotionCurves.pulse(elapsed,h.cue==Hunter.BREACH_CUE?Hunter.BREACH_HOLD:21):0);
        VoiceCueScheduler voiceCue=VoiceCueScheduler.of(h);
        float opening=h.deathTime>0?VoiceLevels.at(VoiceLevels.forClip("death0"),h.deathTime+partial):voiceCue.mouth(t);
        m.voice=Mth.lerp(Skin.damp(dt,opening>m.voice?1.58f:.61f),m.voice,opening);
        if(t-voiceCue.screamingAt()<100&&h.phase()==Hunter.Phase.HUNT)
            m.shout=Math.max(m.shout,.64f*m.voice);
        float beat=t*m.tempo+m.offset;
        m.breathing=.72f*Skin.sin(beat*.116)+.28f*Skin.sin(beat*.213-.34);
        // A brief contraction with a smaller rebound, separated by quiet
        // stretches. Only the upper chain reacts, never a planted contact.
        if(t>=m.nextTwitch){
            boolean pursuit=h.phase()==Hunter.Phase.HUNT;
            m.twitchAt=t;
            m.kick=(m.rhythm.nextBoolean()?1:-1)*(.63f+.37f*m.rhythm.nextFloat());
            m.aftershock=m.rhythm.nextInt(3)==0?-.63f:0;
            m.nextTwitch=t+(pursuit?14:21)+m.rhythm.nextInt(pursuit?22:40);
        }
        // First plant the outside hand. Lean out against it, then reverse
        // the sequence before leaving. Retain the world anchor during release.
        if(h.peekSide()!=0){
            m.wallGrip=h.wallGrip();m.gripFront=h.gripFront();m.wrap=h.wrapsCorner();
        }
        float rate=h.phase()==Hunter.Phase.ROAR?.071f:1/23f;
        m.catchWall=Mth.approach(m.catchWall,h.peekSide(),dt*rate);
        m.peek=Math.signum(m.catchWall)*Mth.clamp((Math.abs(m.catchWall)-.43f)/.57f,0,1);
        m.stareTime=h.phase()==Hunter.Phase.STANDOFF?m.stareTime+dt:0;
        m.stare=Mth.clamp(m.stare+(h.phase()==Hunter.Phase.STANDOFF?dt/25:-dt/9),0,1);
        // A shoulder contracts, then the head recoils and the wrist catches up.
        // Use time in ticks, including partial ticks, rather than per-frame noise.
        float ageOfJolt=t-m.twitchAt;
        float strength=m.kick*(1-.88f*Math.max(m.stare,Math.abs(m.peek)));
        m.shiver=strength*(SkinMotionCurves.flinch(ageOfJolt)+m.aftershock*SkinMotionCurves.flinch(ageOfJolt-4.4f));
        m.jerk=strength*(SkinMotionCurves.flinch(ageOfJolt-.68f)+m.aftershock*SkinMotionCurves.flinch(ageOfJolt-5.08f));
        m.echo=strength*(SkinMotionCurves.flinch(ageOfJolt-1.32f)+m.aftershock*SkinMotionCurves.flinch(ageOfJolt-5.72f));
        if(h.bracing()){
            float age=h.rimAge()+partial;
            m.jerk+=h.rimLead()*(.67f*SkinMotionCurves.flinch(age-5)-SkinMotionCurves.flinch(age-11)+.53f*SkinMotionCurves.flinch(age-20));
        }
        m.shift=.71f*Skin.sin(beat*.047)+.29f*Skin.sin(beat*.093+1.3);
        // Pick a point, settle, then unwind. A visible hunt target overrides the search.
        if(t>=m.searchAt){
            var random=m.rhythm;
            boolean wide=random.nextInt(4)==0;
            float side=random.nextBoolean()?1:-1;
            m.unwind=t+(wide?29:12)+random.nextInt(17);
            m.searchAt=m.unwind+(wide?22:9)+random.nextInt(23);
            m.scan=side*(wide?2.49f:.23f+.76f*random.nextFloat());
            m.scanPitch=random.nextFloat()*.43f-.17f;
            m.cant=(random.nextBoolean()?1:-1)*(random.nextInt(4)==0?.81f:.05f+.17f*random.nextFloat());
        }
        // The opening itself draws attention even after the target has
        // ducked out of sight. Stop broad idle scans before folding the neck.
        float interest=Stride.ease((m.unwind+11-t)/11);
        if(h.entry()!=0||h.bracing())interest=0;
        else interest*=1-Math.max(m.slot,m.brace);
        float yaw=m.scan*interest,pitch=m.scanPitch*interest;
        var player=h.gazeId()<0?null:h.level().getEntity(h.gazeId());
        m.sight=null;m.aimError=-1;
        if(player!=null&&player.isAlive()){
            var mc=net.minecraft.client.Minecraft.getInstance();
            var camera=mc.gameRenderer.getMainCamera();
            // A spectator or a third-person camera must never steal another player's lock.
            Vec3 eyes=player==mc.player&&camera.getEntity()==player&&mc.options.getCameraType().isFirstPerson()
                ?camera.getPosition():player.getEyePosition(partial);
            if(h.action()==Hunter.FEED||h.phase()==Hunter.Phase.HUNT||h.phase()==Hunter.Phase.ROAR||h.phase()==Hunter.Phase.BANK||h.phase()==Hunter.Phase.STANDOFF||h.peekSide()!=0)
                m.sight=eyes.subtract(m.pos);
            Vec3 point=eyes.subtract(m.pos).subtract(0,.5,0);
            m.look.set((float)point.x,(float)point.y,(float)point.z);m.rotation.transformInverse(m.look);
            float horizontal=(float)Math.hypot(m.look.x,m.look.z);
            float bearing=(float)Math.atan2(m.look.x,m.look.z);
            yaw=Mth.clamp(bearing*.55f,-.79f,.79f);
            pitch=Mth.clamp((float)-Math.atan2(m.look.y-1.91-1.05*m.loom+1.96*m.low+.94*m.bent,horizontal)-.16f,-.46f,.53f);
            if(h.phase()==Hunter.Phase.STALK&&h.peekSide()==0){yaw=Mth.lerp(interest*(Math.abs(m.scan)>2?.95f:.35f),yaw,m.scan);pitch+=interest*m.scanPitch*.36f;}
            // Refresh the memory whenever an entity is still perceived, including
            // stalking/feeding states where the renderer uses a softer look target.
            m.headSearch.remember(yaw,pitch);
        }else{
            // GAZE is intentionally cleared as soon as sight is lost. Do not
            // interpret that as an instruction to fold the head to zero: keep
            // searching around the last bearing while the body chooses its route.
            yaw=m.headSearch.yaw(yaw);
            pitch=m.headSearch.pitch(pitch);
        }
        float focus=(1-m.hear*.8f)*(1-m.smell*.62f);
        if(h.entry()!=0&&m.sight==null){
            pitch=Mth.lerp(Stride.ease((13-h.entryAge())/7f),.005f,h.entry()==Hunter.LOW?.32f:.17f);
            yaw=0;
        }
        float tilt=Mth.lerp(m.hear,(m.sight==null?m.cant*interest*(1-.72f*m.move):.045f*m.shift)+.095f*m.turn,
            .86f*h.listenSide());
        tilt=Mth.lerp(Stride.ease(m.stare),tilt,m.restSide*(.34f+.037f*m.shift+.19f*Stride.ease((m.stareTime-30)/19)*Stride.ease((69-m.stareTime)/8)));
        m.tilt=Mth.lerp(Skin.damp(dt,.24f),m.tilt,tilt);
        m.pan=Mth.lerp(Skin.damp(dt,.34f),m.pan,focus*(yaw+.33f*m.turn));
        m.nod=Mth.lerp(Skin.damp(dt,.23f),m.nod,pitch*focus);
        m.neckYaw=Mth.lerp(Skin.damp(dt,.41f),m.neckYaw,m.pan);
        m.neckPitch=Mth.lerp(Skin.damp(dt,.35f),m.neckPitch,m.nod);
        m.twist=Mth.lerp(Skin.damp(dt,.19f),m.twist,Mth.clamp(.29f*m.neckYaw+.44f*m.turn,-.53f,.53f));
    }

    // A correction for the jaw or lintel can move the socket midpoint.
    // Re-aim from there using the SAME angular lag. Never integrate twice
    // just because a frame needed more contact iterations.
    static void face(SkinMotion m,Matrix4f head,float yaw,float down,boolean advance){
        float x=head.m30(),y=head.m31(),z=head.m32();
        boolean tracking=m.sight!=null;
        if(tracking){
            var r=m.rotation.transformInverse(m.look.set((float)m.sight.x-x,(float)m.sight.y-y,(float)m.sight.z-z));
            yaw=(float)Math.atan2(r.x,r.z);
            down=(float)(Math.atan2(-r.y,Math.hypot(r.x,r.z))+Math.asin(SOCKET_Y/Math.max(.34f,r.length())));
        }
        // In the last part of a head bite the target belongs between
        // the teeth. Eye tracking alone points the muzzle into the floor.
        if(m.jawDrive>0){
            down=Mth.lerp(m.jawDrive,down,-.285f+.37f*m.fangClose);
            yaw=Mth.lerp(m.jawDrive,yaw,Mth.clamp(yaw,-.13f,.13f));
        }
        if(advance){
            m.head.turn(yaw,down,m.headTilt,m.dt,tracking,false,
                m.walking+m.sprint,m.phase*Mth.TWO_PI,m.jerk,m.breathing);
        }
        m.headTilt=m.head.tilt;
        m.headYaw=m.head.yaw(yaw);
        org.joml.Quaternionf articulated=BodyPose.composeHeadOrientation(
            m.poseTorsoOrientation,m.poseNeckOrientation,m.poseHeadOrientation);
        head.rotation(BodyPose.combineOrientation(m.rotation,articulated))
            .rotateY(m.headYaw).rotateX(m.head.down(down)).setTranslation(x,y,z);
        // The first pass rotates around the eye line. The fitted translation
        // already includes that offset on subsequent passes.
        if(advance)head.translate(0,SOCKET_Y,0).rotateZ(m.headTilt).translate(0,-SOCKET_Y,0);
        else head.rotateZ(m.headTilt);
    }
}
