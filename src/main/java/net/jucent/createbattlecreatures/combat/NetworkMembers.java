package net.jucent.createbattlecreatures.combat;

import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class NetworkMembers {
    private static final Map<Level, Map<BlockPos, WeakReference<BlockEntity>>> MEMBERS = new WeakHashMap<>();

    public static void loaded(BlockEntity entity) {
        Level level = entity.getLevel();
        if (level == null || !level.isClientSide) return;
        MEMBERS.computeIfAbsent(level, key -> new HashMap<>())
            .put(entity.getBlockPos(), new WeakReference<>(entity));
    }

    public static List<BlockEntity> loaded(Level level) {
        var index = MEMBERS.get(level);
        if (index == null) return List.of();
        var result = new ArrayList<BlockEntity>();
        index.values().removeIf(reference -> {
            BlockEntity entity = reference.get();
            if (entity == null || entity.isRemoved()) return true;
            result.add(entity);
            return false;
        });
        return result;
    }
}
