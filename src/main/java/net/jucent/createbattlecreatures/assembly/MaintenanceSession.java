package net.jucent.createbattlecreatures.assembly;

import net.minecraft.nbt.CompoundTag;

public final class MaintenanceSession {
    private long until;
    public boolean active(long now){return until>now;}
    public boolean pending(){return until!=0;}
    public void begin(long now,int ticks){until=now+ticks;}
    public void end(){until=0;}
    public void limit(long now,int ticks){if(until>now)until=Math.min(until,now+ticks);}
    public void save(CompoundTag tag){if(until!=0)tag.putLong("MaintenanceUntil",until);else tag.remove("MaintenanceUntil");}
    public void load(CompoundTag tag){until=Math.max(0,tag.getLong("MaintenanceUntil"));}
}
