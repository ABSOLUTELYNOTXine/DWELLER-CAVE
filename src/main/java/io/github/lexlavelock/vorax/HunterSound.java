package io.github.lexlavelock.vorax;

import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** A finite positional take whose previous call can fade while the next one starts. */
final class HunterSound extends AbstractTickableSoundInstance {
    private final WeakReference<Hunter> owner;
    private final float level;
    private final boolean longCall;
    private int release,accent;
    private float gain=1;

    HunterSound(Hunter hunter,SoundEvent event,float reach,float speed,boolean longCall){
        super(event,SoundSource.HOSTILE,RandomSource.create(hunter.getRandom().nextLong()));
        owner=new WeakReference<>(hunter);
        volume=level=reach;
        pitch=speed;
        this.longCall=longCall;
        follow(hunter);
    }

    private void follow(Hunter h){
        x=h.getX();
        y=h.getY()+h.getBbHeight()*.69;
        z=h.getZ();
    }

    void makeRoom(int ticks){accent=Math.max(accent,ticks);}
    void trailOff(){if(release==0)release=1;}

    @Override public void tick(){
        Hunter h=owner.get();
        if(h!=null&&!h.isRemoved()&&h.isAlive()&&!h.isSilent())follow(h);
        else if(longCall)trailOff();

        if(release>0){
            gain=Math.min(gain,.025f+.975f*Stride.ease(1-release/8f));
            release=Math.min(release+1,8);
        }else if(accent>0){
            gain=Mth.approach(gain,.57f,.23f);
            accent--;
        }else gain=Mth.approach(gain,1,.095f);

        if(gain>=1)volume=level;
        else{
            float slider=Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.HOSTILE);
            volume=gain*Math.min(level,1/Math.max(.001f,slider));
        }
    }
}
