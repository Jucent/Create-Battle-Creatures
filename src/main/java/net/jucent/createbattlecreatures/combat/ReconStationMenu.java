package net.jucent.createbattlecreatures.combat;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class ReconStationMenu extends AbstractContainerMenu {
    public boolean formationView;
    public boolean alarmView;
    public final BlockPos pos;
    public final ReconStationEntity station;
    private final Container scouts;
    private final boolean[] docked = {true, true, true, true};

    public ReconStationMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, data.readBlockPos(), null);
    }

    public ReconStationMenu(int id, Inventory inventory, BlockPos pos, ReconStationEntity station) {
        super(BionicTechMod.RECON_MENU.get(), id);
        this.pos = pos;
        this.station = station;
        scouts = station == null ? new SimpleContainer(4) : new ReconStationInventory(station);
        for (int index = 0; index < 4; index++) {
            final int slot = index;
            addSlot(new Slot(scouts, index, 176 + index % 2 * 18, 21 + index / 2 * 18) {
                @Override public boolean isActive(){return false;}
                @Override public boolean mayPlace(ItemStack item) {
                    return false;
                }
                @Override public boolean mayPickup(Player player) {
                    return false;
                }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, col + row * 9 + 9, 29 + col * 18, 139 + row * 18){@Override public boolean isActive(){return formationView||alarmView;}});
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 29 + col * 18, 197){@Override public boolean isActive(){return formationView||alarmView;}});
    }

    public void updateFlightState(net.minecraft.nbt.CompoundTag data) {
        var list = data.getList("Scouts", 10);
        for (int i = 0; i < 4; i++) docked[i] = list.getCompound(i).getString("Stage").equals("DOCKED");
    }

    public void layoutInventory(boolean compact) {
        for (int index = 4; index < slots.size(); index++) {
            Slot old = slots.get(index);
            int inventoryIndex = index - 4;
            int column = inventoryIndex < 27 ? inventoryIndex % 9 : inventoryIndex - 27;
            int row = inventoryIndex < 27 ? inventoryIndex / 9 : 3;
            int top=alarmView?85:(compact?120:121);
            int y=top+(alarmView&&compact?(row==3?62:4+row*18):compact?1+row*18:(row==3?76:18+row*18));
            int left=alarmView?29:21;
            Slot replacement = new Slot(old.container, old.getContainerSlot(), left+8+column*18, y){@Override public boolean isActive(){return formationView||alarmView;}};
            replacement.index = index;
            slots.set(index, replacement);
        }
    }

    @Override public boolean stillValid(Player player) {
        return station == null || scouts.stillValid(player);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;

        if (slot >= 0 && slot < 4) return;
        super.clicked(slot, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
