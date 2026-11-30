package net.jucent.createbattlecreatures.combat;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;

public final class BioFilterMenu extends AbstractContainerMenu {
    private final Inventory inventory;
    private final int filterSlot;
    private final ItemStack boundFilter;
    private final SimpleContainer sample = new SimpleContainer(1);

    public BioFilterMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, data.readVarInt());
    }

    public BioFilterMenu(int id, Inventory inventory, int slot) {
        super(BionicTechMod.BIO_FILTER_MENU.get(), id);
        this.inventory = inventory;
        filterSlot = Math.max(0, Math.min(8, slot));
        boundFilter = inventory.getItem(filterSlot);
        updateSampleIcon();
        addSlot(new Slot(sample, 0, 16, 28) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public boolean mayPickup(Player player) { return false; }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addPlayerSlot(col + row * 9 + 9, 36 + col * 18, 104 + row * 18);
        for (int col = 0; col < 9; col++) addPlayerSlot(col, 36 + col * 18, 162);
    }

    private void addPlayerSlot(int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override public boolean mayPickup(Player player) { return index != filterSlot; }
            @Override public boolean mayPlace(ItemStack item) { return index != filterSlot; }
        });
    }

    public ItemStack filter() { return inventory.getItem(filterSlot); }
    public BioFilterRules rules() { return BioFilterRules.read(filter()); }

    private void updateSampleIcon() {
        String id = BioFilterRules.data(filter()).getString("Sample");
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(location)) {
            sample.setItem(0, ItemStack.EMPTY); return;
        }
        SpawnEggItem egg = SpawnEggItem.byId(BuiltInRegistries.ENTITY_TYPE.get(location));
        sample.setItem(0, egg == null ? ItemStack.EMPTY : new ItemStack(egg));
    }

    public List<BioFilterRules.Rule> candidates() {
        List<BioFilterRules.Rule> choices = new ArrayList<>();
        ResourceLocation id = ResourceLocation.tryParse(BioFilterRules.data(filter()).getString("Sample"));
        if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            choices.add(new BioFilterRules.Rule("hostile", "true", false));
            choices.add(new BioFilterRules.Rule("type", id.toString(), false));
        }
        if(choices.isEmpty())choices.add(new BioFilterRules.Rule("hostile","true",false));
        return choices;
    }

    private void setSample(ItemStack stack) {
        String type = stack.getItem() instanceof SpawnEggItem egg ?
            BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(stack)).toString() : "";
        var rules = rules();
        BioFilterRules.write(filter(), rules.mode(), rules.entries(), type);
        updateSampleIcon(); inventory.setChanged(); broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        return player.level().isClientSide || player.isAlive() && filter() == boundFilter && filter().is(BionicTechMod.BIO_FILTER.get());
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;
        if (type == ClickType.SWAP && button == filterSlot) return;
        if (index == 0) {
            if (!player.level().isClientSide) {
                ItemStack input = type == ClickType.SWAP && button < 9 ? inventory.getItem(button) : getCarried();
                setSample(input);
            }
            return;
        }
        super.clicked(index, button, type, player);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player)) return false;
        if(button>=1000){
            var type=BuiltInRegistries.ENTITY_TYPE.byId(button-1000);
            var egg=type==null?null:SpawnEggItem.byId(type);
            if(egg==null)return false;
            setSample(new ItemStack(egg));
            return true;
        }
        var previous = rules();
        int mode = previous.mode();
        List<BioFilterRules.Rule> entries = new ArrayList<>(previous.entries());
        if (button >= 0 && button <= 2) mode = button;
        else if (button >= 100 && button < 164 && entries.size() < BioFilterRules.LIMIT) {
            int index = (button - 100) / 2;
            var choices = candidates();
            if (index >= choices.size()) return false;
            var candidate = choices.get(index);
            var added = new BioFilterRules.Rule(candidate.kind(), candidate.value(), (button - 100) % 2 == 1);
            if (!entries.contains(added)) entries.add(added);
        } else if (button >= 200 && button < 232 && button - 200 < entries.size()) entries.remove(button - 200);
        else if (button == 300) entries.clear();
        else return false;
        BioFilterRules.write(filter(), mode, entries, BioFilterRules.data(filter()).getString("Sample"));
        inventory.setChanged(); broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index <= 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        if (stack.getItem() instanceof SpawnEggItem) {
            if (!player.level().isClientSide) setSample(stack);
            return ItemStack.EMPTY;
        }
        ItemStack before = stack.copy();
        if (!moveItemStackTo(stack, index < 28 ? 28 : 1, index < 28 ? 37 : 28, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return before;
    }
}
