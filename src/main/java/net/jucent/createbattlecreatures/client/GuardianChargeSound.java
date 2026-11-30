package net.jucent.createbattlecreatures.client;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

final class GuardianChargeSound extends AbstractTickableSoundInstance {
    private static final WeakHashMap<MechanicalBee,WeakReference<GuardianChargeSound>> playing=new WeakHashMap<>();
    private final MechanicalBee guardian;
    private final int started;

    static void start(MechanicalBee guardian){
        var current=playing.get(guardian);
        var manager=Minecraft.getInstance().getSoundManager();
        var listener=manager.getListenerTransform().position();
        if(guardian.distanceToSqr(listener.x,listener.y,listener.z)>=BionicTechMod.GUARDIAN_SOUND_RANGE*BionicTechMod.GUARDIAN_SOUND_RANGE)return;
        var existing=current==null?null:current.get();
        if(existing!=null&&(manager.isActive(existing)||guardian.tickCount-existing.started<10))return;
        var sound=new GuardianChargeSound(guardian);
        playing.put(guardian,new WeakReference<>(sound));
        Minecraft.getInstance().getSoundManager().play(sound);
    }
    private GuardianChargeSound(MechanicalBee guardian){
        super(BionicTechMod.GUARDIAN_CHARGE.get(),SoundSource.HOSTILE,SoundInstance.createUnseededRandom());
        this.guardian=guardian;started=guardian.tickCount;looping=true;delay=0;tick();
    }
    @Override public void tick(){
        if(guardian.isRemoved()||guardian.isSilent()||(guardian.guardianBeam()!=1&&guardian.guardianBeam()!=2)||guardian.level()!=Minecraft.getInstance().level){var current=playing.get(guardian);if(current!=null&&current.get()==this)playing.remove(guardian);stop();return;}
        var progress=guardian.guardianProgress();
        x=guardian.getX();y=guardian.getEyeY();z=guardian.getZ();
        float fade=Math.min(1f,(guardian.tickCount-started+1)/4f);
        if(guardian.guardianBeam()==1){volume=.18f*fade;pitch=.76f;}
        else {volume=(.26f+.32f*progress*progress)*fade;pitch=.94f+.46f*progress;}
    }
}
