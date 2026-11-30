package net.jucent.createbattlecreatures.combat;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.jucent.createbattlecreatures.bee.MechanicalBee;

public final class MachineFlightSounds {
    private MachineFlightSounds(){}

    public static void aircraft(MechanicalBee machine){
        if(machine.docked()||machine.onGround()||machine.servicing())return;
        if(machine.isPhantom())pulse(machine,SoundEvents.PHANTOM_FLAP,28,.28f,1.15f);
        else if(machine.isParrot()){
            if(machine.getDeltaMovement().lengthSqr()>.0025) pulse(machine,SoundEvents.PARROT_FLY,20,.23f,1f);
        }
        else if(machine.isGuardian()){
            if(!machine.getNavigation().isDone()&&machine.getDeltaMovement().lengthSqr()>.0025)
                pulse(machine,SoundEvents.BEE_LOOP,180,.08f,.85f);
        }
        else pulse(machine,SoundEvents.BEE_LOOP,26,.25f,1.12f);
    }
    public static void scout(Entity machine){pulse(machine,SoundEvents.PHANTOM_FLAP,26,.18f,1.65f);}
    private static void pulse(Entity machine,SoundEvent event,int period,float volume,float pitch){
        if(!machine.level().isClientSide&&machine.isAlive()&&Math.floorMod(machine.tickCount+machine.getId(),period)==0)
            machine.playSound(event,volume,pitch);
    }
}
