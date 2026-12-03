package net.jucent.createbattlecreatures.combat;
import com.google.gson.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
public final class BattleData extends SavedData {
    private static final Gson JSON=new Gson();
    public final BattleLedger ledger=new BattleLedger(CombatRules.config.ledger());
    public final java.util.Map<java.util.UUID,Long> pendingUnbind=new java.util.LinkedHashMap<>();
    private record ReconRecovery(UUID generation, boolean removed) {}
    private final Map<UUID, ReconRecovery> reconRecovery = new HashMap<>();

    boolean reconRemoved(UUID network) {
        var entry = reconRecovery.get(network);
        return entry != null && entry.removed();
    }

    void reconRemoved(UUID network, UUID generation) {
        var entry = reconRecovery.get(network);
        if (entry != null && !Objects.equals(entry.generation(), generation)) return;
        reconRecovery.put(network, new ReconRecovery(generation, true));
        setDirty();
    }

    void reconRestored(UUID network, UUID generation) {
        reconRecovery.put(network, new ReconRecovery(generation, false));
        setDirty();
    }

    boolean canRestorePackedRecon(UUID network, UUID generation) {
        var entry = reconRecovery.get(network);
        return entry == null ? generation == null : entry.removed() && Objects.equals(entry.generation(), generation);
    }

    public static BattleData get(ServerLevel level){return level.getDataStorage().computeIfAbsent(new Factory<>(BattleData::new,BattleData::read,null),"bionic_battles");}
    private static BattleData read(CompoundTag tag,HolderLookup.Provider provider){var data=new BattleData();if(tag.contains("Ledger")){var old=JSON.fromJson(tag.getString("Ledger"),BattleLedger.class);data.ledger.tasks.putAll(old.tasks);data.ledger.commitments.putAll(old.commitments);if(old.resupplyReturns!=null)data.ledger.resupplyReturns.addAll(old.resupplyReturns);if(old.escortReturns!=null)data.ledger.escortReturns.addAll(old.escortReturns);data.ledger.rebuildIndexes();}for(var entry:tag.getList("PendingUnbind",net.minecraft.nbt.Tag.TAG_COMPOUND)){var t=(CompoundTag)entry;if(t.hasUUID("Unit"))data.pendingUnbind.put(t.getUUID("Unit"),t.getLong("Home"));}for (var entry : tag.getList("ReconRecovery", Tag.TAG_COMPOUND)) {
        var state = (CompoundTag) entry;
        if (state.hasUUID("Network")) data.reconRecovery.put(state.getUUID("Network"),
            new ReconRecovery(state.hasUUID("Generation") ? state.getUUID("Generation") : null, state.getBoolean("Removed")));
    }
    return data;}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){tag.putString("Ledger",JSON.toJson(ledger));var pending=new net.minecraft.nbt.ListTag();for(var entry:pendingUnbind.entrySet()){var t=new CompoundTag();t.putUUID("Unit",entry.getKey());t.putLong("Home",entry.getValue());pending.add(t);}tag.put("PendingUnbind",pending);
        var recovery = new ListTag();
        for (var entry : reconRecovery.entrySet()) {
            var state = new CompoundTag();
            state.putUUID("Network", entry.getKey());
            if (entry.getValue().generation() != null) state.putUUID("Generation", entry.getValue().generation());
            state.putBoolean("Removed", entry.getValue().removed());
            recovery.add(state);
        }
        tag.put("ReconRecovery", recovery);
        return tag;
    }
}
