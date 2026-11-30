package net.jucent.createbattlecreatures.field;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.UUID;

public final class FieldRecoveryData extends SavedData {
    private final CompoundTag pending;
    public FieldRecoveryData(){this(new CompoundTag());}
    private FieldRecoveryData(CompoundTag tag){pending=tag;}
    public static FieldRecoveryData get(ServerLevel level){return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(FieldRecoveryData::new,(tag,r)->new FieldRecoveryData(tag),null),"bionic_field_recovery");}
    public void detached(UUID box,UUID member,UUID entity){var list=pending.getList(box.toString(),10);var t=new CompoundTag();t.putUUID("Member",member);t.putUUID("Out",entity);list.add(t);pending.put(box.toString(),list);setDirty();}
    public void reconcile(ToolboxData box){String key=box.id().toString();if(!pending.contains(key))return;for(var n:pending.getList(key,10)){var t=(CompoundTag)n;var m=box.member(t.getUUID("Member"));if(m!=null&&m.hasUUID("Out")&&m.getUUID("Out").equals(t.getUUID("Out")))box.members().remove(m);}pending.remove(key);setDirty();}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){tag.merge(pending);return tag;}
}
