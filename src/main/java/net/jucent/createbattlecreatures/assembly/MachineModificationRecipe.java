package net.jucent.createbattlecreatures.assembly;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

public final class MachineModificationRecipe extends CustomRecipe {
    public MachineModificationRecipe(CraftingBookCategory category){super(category);}
    private MachineAssemblyItems.Result result(CraftingInput input){
        if(input.ingredientCount()<1||input.ingredientCount()>2)return null;
        ItemStack machine=ItemStack.EMPTY,component=ItemStack.EMPTY;
        for(var stack:input.items())if(!stack.isEmpty()){
            if(MachineAssemblyItems.kind(stack)!=null){if(!machine.isEmpty())return null;machine=stack;}
            else {if(!component.isEmpty())return null;component=stack;}
        }
        return machine.isEmpty()?null:component.isEmpty()?MachineAssemblyItems.remove(machine):MachineAssemblyItems.install(machine,component);
    }
    @Override public boolean matches(CraftingInput input,Level level){return result(input)!=null;}
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries){var result=result(input);return result==null?ItemStack.EMPTY:result.machine();}
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input){
        var remainder=NonNullList.withSize(input.size(),ItemStack.EMPTY);var result=result(input);
        if(result!=null&&!result.component().isEmpty())for(int i=0;i<input.size();i++)if(MachineAssemblyItems.kind(input.getItem(i))!=null){remainder.set(i,result.component().copy());break;}
        return remainder;
    }
    @Override public boolean canCraftInDimensions(int width,int height){return width*height>=1;}
    @Override public RecipeSerializer<?> getSerializer(){return BionicTechMod.MODIFY_MACHINE.get();}
}
