package net.jucent.createbattlecreatures.bee;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

public final class ClearPortFrequencyRecipe extends CustomRecipe {
    public ClearPortFrequencyRecipe(CraftingBookCategory category) { super(category); }

    @Override public boolean matches(CraftingInput input, Level level) {
        if (input.ingredientCount() != 1) return false;
        for (ItemStack stack : input.items()) {
            if (!stack.isEmpty()) return stack.getItem() instanceof BeePortItem && BeePortItem.frequency(stack) != null;
        }
        return false;
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (ItemStack stack : input.items()) {
            if (stack.getItem() instanceof BeePortItem && BeePortItem.frequency(stack) != null)
                return BeePortItem.clearFrequency(stack);
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 1; }
    @Override public RecipeSerializer<?> getSerializer() { return BionicTechMod.CLEAR_PORT_FREQUENCY.get(); }
}
