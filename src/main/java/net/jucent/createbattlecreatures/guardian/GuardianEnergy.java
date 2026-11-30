package net.jucent.createbattlecreatures.guardian;

import net.minecraft.nbt.CompoundTag;

public final class GuardianEnergy {
    private int remaining,blocks;
    public boolean active(){return remaining>0;}
    public int remaining(){return remaining;}
    public int blocks(){return blocks;}
    public void begin(int ticks){remaining=ticks;blocks=0;}
    public void used(int ticks,boolean block){remaining=Math.max(0,remaining-ticks);if(block)blocks++;}
    public void clear(){remaining=0;blocks=0;}
    public void save(CompoundTag tag){tag.putInt("GuardianEnergyTicks",remaining);tag.putInt("GuardianEnergyBlocks",blocks);}
    public void load(CompoundTag tag){remaining=Math.max(0,Math.min(12000,tag.getInt("GuardianEnergyTicks")));blocks=Math.max(0,Math.min(16,tag.getInt("GuardianEnergyBlocks")));}
}
