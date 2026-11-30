package net.jucent.createbattlecreatures.mixin;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingInventory;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.jucent.createbattlecreatures.assembly.CreateMachineAssembly;
import net.minecraft.world.item.crafting.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(value=SawBlockEntity.class,remap=false)
public abstract class SawAssemblyMixin {
    @Shadow public ProcessingInventory inventory;
    @Shadow private FilteringBehaviour filtering;
    @Inject(method="getRecipes",at=@At("HEAD"),cancellable=true)
    private void assembly$removeOne(CallbackInfoReturnable<List<RecipeHolder<? extends Recipe<?>>>> callback){
        var recipe=CreateMachineAssembly.cutting(inventory.getStackInSlot(0));if(recipe==null)return;
        var outputs=recipe.value().getRollableResultsAsItemStacks();
        if(filtering==null||outputs.stream().anyMatch(filtering::test))callback.setReturnValue(List.of(recipe));
    }
}
