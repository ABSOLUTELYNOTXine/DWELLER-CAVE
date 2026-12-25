package io.github.lexlavelock.vorax;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Owns cue playback and the selected recording's jaw envelope for one Hunter. */
final class VoiceCueScheduler {
    private static final WeakHashMap<Hunter,VoiceCueScheduler> states=new WeakHashMap<>();
    static int cries;
    private int sequence;
    private int screamingAt=-200;
    private int onset=-200;
    private String envelope="";
    private float aperture,voicePitch=1;
    private WeakReference<SoundInstance> voice;

    static VoiceCueScheduler of(Hunter hunter){
        return states.computeIfAbsent(hunter,key->new VoiceCueScheduler());
    }
    float mouth(float tick){
        float age=(tick-onset)*voicePitch;
        if(age<0)return 0;
        float level=envelope.isEmpty()?AnatomyMath.ease((12-age)/6):VoiceLevels.at(envelope,age);
        return aperture*level;
    }
    int screamingAt(){return screamingAt;}

    void advance(Hunter hunter){
        if(sequence==hunter.sequence&&hunter.isAlive())return;
        var manager=Minecraft.getInstance().getSoundManager();
        if(voice!=null&&voice.get()!=null)manager.stop(voice.get());
        voice=null;
        sequence=hunter.sequence;
        aperture=0;
        if(!hunter.isAlive()||hunter.isSilent())return;
        SoundEvent cue=switch(hunter.cue){
            case Hunter.SNATCH->Vorax.SNAP.get();
            case Hunter.THROW->Vorax.CAST.get();
            case Hunter.INHALE->Vorax.BREATH.get();
            case Hunter.SNIFF_CUE->Vorax.SNIFF.get();
            case Hunter.ROAR_CUE->Vorax.CRY.get();
            case Hunter.ANGER->Vorax.RAGE.get();
            case Hunter.MOAN->Vorax.ECHO.get();
            case Hunter.SHRIEK->Vorax.POUNCE.get();
            case Hunter.CHASE->Vorax.HUNT.get();
            case Hunter.SCREAM,Hunter.BREACH_CUE->Vorax.SCREAM.get();
            case Hunter.NEARBY->Vorax.NEARBY.get();
            case Hunter.GROWLING->Vorax.GROWLING.get();
            case Hunter.MUTTER->Vorax.MUTTER.get();
            case Hunter.SNARL->Vorax.SNARL.get();
            case Hunter.GROWL->Vorax.GRIP.get();
            default->throw new IllegalArgumentException(
                "No sound event is mapped for Hunter vocal cue "+hunter.cue);
        };
        if(hunter.cue==Hunter.SHRIEK)cries++;
        screamingAt=hunter.cue==Hunter.CHASE?hunter.tickCount:-200;
        float volume=switch(hunter.cue){
            case Hunter.CHASE->3.25f;
            case Hunter.SHRIEK,Hunter.ROAR_CUE,Hunter.SCREAM,Hunter.BREACH_CUE->3f;
            case Hunter.ANGER,Hunter.SNARL->2.55f;
            case Hunter.MOAN,Hunter.GROWLING,Hunter.MUTTER->2.12f;
            case Hunter.NEARBY->.97f;
            default->1.62f;
        };
        voicePitch=switch(hunter.cue){
            case Hunter.BREACH_CUE->.72f;
            case Hunter.NEARBY->.62f;
            case Hunter.MUTTER->.87f;
            default->1f;
        };
        var sound=new EntityBoundSoundInstance(cue,SoundSource.HOSTILE,volume,voicePitch,
            hunter,hunter.getRandom().nextLong());
        manager.play(sound);
        voice=new WeakReference<>(sound);
        var clip=sound.getSound();
        envelope=clip==null?"":VoiceLevels.forClip(clip.getLocation().getPath());
        onset=hunter.tickCount;
        switch(hunter.cue){
            case Hunter.SCREAM,Hunter.BREACH_CUE,Hunter.ROAR_CUE,
                 Hunter.ANGER,Hunter.SHRIEK,Hunter.CHASE -> Tremor.shout(hunter,this);
        }
        aperture=switch(hunter.cue){
            case Hunter.SNIFF_CUE->.32f;
            case Hunter.INHALE,Hunter.NEARBY->.43f;
            case Hunter.GROWLING,Hunter.MUTTER->.63f;
            case Hunter.SNATCH,Hunter.GROWL->.68f;
            case Hunter.THROW,Hunter.MOAN->.91f;
            default->1.22f;
        };
    }
}
