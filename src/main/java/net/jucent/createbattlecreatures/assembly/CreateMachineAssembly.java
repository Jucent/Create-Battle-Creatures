package net.jucent.createbattlecreatures.assembly;

import com.simibubi.create.content.kinetics.deployer.*;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.recipe.*;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.neoforged.bus.api.SubscribeEvent;
import java.util.*;

public final class CreateMachineAssembly {
    private static final ResourceLocation INSTALL=ResourceLocation.fromNamespaceAndPath("create_battle_creatures","install_component");
    private static final ResourceLocation REMOVE=ResourceLocation.fromNamespaceAndPath("create_battle_creatures","remove_component");
    @SubscribeEvent public void deployer(DeployerRecipeSearchEvent event){
        var inventory=event.getInventory();var input=inventory.getItem(0);var held=inventory.getItem(1);var result=MachineAssemblyItems.install(input,held);
        if(result==null)return;
        event.addRecipe(()->Optional.of(new RecipeHolder<>(INSTALL,new ItemApplicationRecipe.Builder<>(DeployerApplicationRecipe::new,INSTALL).require(input.getItem()).require(held.getItem()).output(result.machine()).build())),75);
    }
    public static RecipeHolder<CuttingRecipe> cutting(ItemStack input){
        var result=MachineAssemblyItems.remove(input);if(result==null)return null;
        return cutting(input,result.machine(),result.component());
    }
    public static RecipeHolder<CuttingRecipe> cutting(ItemStack input,ItemStack machine,ItemStack component){return new RecipeHolder<>(REMOVE,new CuttingRecipe(new CuttingParams(input,machine,component)));}
    private static final class CuttingParams extends ProcessingRecipeParams {
        CuttingParams(ItemStack input,ItemStack machine,ItemStack component){
            ingredients=NonNullList.of(Ingredient.EMPTY,Ingredient.of(input.getItem()));
            results=NonNullList.of(ProcessingOutput.EMPTY,new ProcessingOutput(machine.copy(),1),new ProcessingOutput(component.copy(),1));processingDuration=100;
        }
    }
}
