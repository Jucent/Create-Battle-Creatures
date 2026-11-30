package net.jucent.createbattlecreatures.combat;
import com.google.gson.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
public final class BattleData extends SavedData {
    private static final Gson JSON=new Gson();
    public final BattleLedger ledger=new BattleLedger(CombatRules.config.ledger());
    public final java.util.Map<java.util.UUID,Long> pendingUnbind=new java.util.LinkedHashMap<>();
    public static BattleData get(ServerLevel level){return level.getDataStorage().computeIfAbsent(new Factory<>(BattleData::new,BattleData::read,null),"bionic_battles");}
    private static BattleData read(CompoundTag tag,HolderLookup.Provider provider){var data=new BattleData();if(tag.contains("Ledger")){var old=JSON.fromJson(tag.getString("Ledger"),BattleLedger.class);data.ledger.tasks.putAll(old.tasks);data.ledger.commitments.putAll(old.commitments);if(old.resupplyReturns!=null)data.ledger.resupplyReturns.addAll(old.resupplyReturns);if(old.escortReturns!=null)data.ledger.escortReturns.addAll(old.escortReturns);data.ledger.rebuildIndexes();}for(var entry:tag.getList("PendingUnbind",net.minecraft.nbt.Tag.TAG_COMPOUND)){var t=(CompoundTag)entry;if(t.hasUUID("Unit"))data.pendingUnbind.put(t.getUUID("Unit"),t.getLong("Home"));}return data;}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){tag.putString("Ledger",JSON.toJson(ledger));var pending=new net.minecraft.nbt.ListTag();for(var entry:pendingUnbind.entrySet()){var t=new CompoundTag();t.putUUID("Unit",entry.getKey());t.putLong("Home",entry.getValue());pending.add(t);}tag.put("PendingUnbind",pending);return tag;}
}
