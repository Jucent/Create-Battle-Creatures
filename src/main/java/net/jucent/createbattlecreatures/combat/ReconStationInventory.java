package net.jucent.createbattlecreatures.combat;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ReconStationInventory implements Container {
    private final ReconStationEntity station;
    private final ItemStack[] displayed = new ItemStack[4];
    private long refreshedAt = Long.MIN_VALUE;

    public ReconStationInventory(ReconStationEntity station) {
        this.station = station;
    }

    public void invalidate() { refreshedAt = Long.MIN_VALUE; }

    private void refresh() {
        long now = station.getLevel().getGameTime();
        if (refreshedAt == now) return;
        for (int slot = 0; slot < 4; slot++) displayed[slot] = station.scoutItem(slot);
        refreshedAt = now;
    }

    @Override public int getContainerSize() { return 4; }
    @Override public int getMaxStackSize() { return 1; }
    @Override public boolean isEmpty() { return station.countScouts() == 0; }
    @Override public ItemStack getItem(int slot) { refresh(); return displayed[slot]; }
    @Override public ItemStack removeItem(int slot, int amount) {
        if (amount <= 0 || !station.scoutDocked(slot)) return ItemStack.EMPTY;
        ItemStack item = station.takeScout(slot);
        setChanged();
        return item;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return removeItem(slot, 1); }
    @Override public void setItem(int slot, ItemStack stack) {
        if (station.deliveryReserved(slot) || !station.scoutDocked(slot) && !station.scoutItem(slot).isEmpty()) return;
        if (stack.isEmpty()) station.takeScout(slot);
        else if (stack.is(BionicTechMod.RECON_BAT_ITEM.get())) station.putScout(slot, stack);
        setChanged();
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return !station.deliveryReserved(slot) && stack.is(BionicTechMod.RECON_BAT_ITEM.get()) &&
            (station.scoutDocked(slot) || station.scoutItem(slot).isEmpty());
    }
    @Override public void setChanged() { invalidate(); station.setChanged(); }
    @Override public boolean stillValid(Player player) {
        return !station.isRemoved() && station.getLevel() == player.level() &&
            net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID()) &&
            net.jucent.createbattlecreatures.compat.MovingStructures.distanceSquared(player,station.worldCenter()) < 64;
    }
    @Override public void clearContent() {
        for (int slot = 0; slot < 4; slot++) removeItem(slot, 1);
    }
}
