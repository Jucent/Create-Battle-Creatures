package net.jucent.createbattlecreatures.bee;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class FlightVisibility {
    public static boolean observed(Level level, Vec3 position, EntityType<?> type) {
        double range = type.clientTrackingRange() * 16.0 + 16;
        for (var player : level.players())
            if (player.distanceToSqr(position) <= range * range) return true;
        return false;
    }
}
