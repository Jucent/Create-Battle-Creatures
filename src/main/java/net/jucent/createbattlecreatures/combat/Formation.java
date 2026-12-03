package net.jucent.createbattlecreatures.combat;

import net.minecraft.nbt.*;
import java.util.*;

public final class Formation {
    public String name="Squad";
    public boolean allowIncomplete=true;
    public boolean followPatrol;
    public final LinkedHashMap<String,Integer> units=new LinkedHashMap<>();
    public void count(String type,int value){
        if(!SupportCatalog.contains(type))return;
        if(value<=0){units.remove(type);return;}
        if(units.containsKey(type)||units.size()<18)units.put(type,Math.min(64,value));
    }
    public int size(){return units.values().stream().mapToInt(Integer::intValue).sum();}
    public CompoundTag save(){
        var tag=new CompoundTag();tag.putString("Name",name);tag.putBoolean("Incomplete",allowIncomplete);tag.putBoolean("FollowPatrol",followPatrol);
        var entries=new ListTag();units.forEach((type,count)->{var entry=new CompoundTag();entry.putString("Type",type);entry.putInt("Count",count);entries.add(entry);});tag.put("Units",entries);return tag;
    }
    public void load(CompoundTag tag){
        name=tag.getString("Name");if(name.isBlank())name="Squad";
        followPatrol=tag.getBoolean("FollowPatrol");
        allowIncomplete=!tag.contains("Incomplete")||tag.getBoolean("Incomplete");units.clear();
        for(var raw:tag.getList("Units",Tag.TAG_COMPOUND)){var entry=(CompoundTag)raw;count(entry.getString("Type"),entry.getInt("Count"));}
    }
}
