package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.AssemblyStacks;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;

public final class AssemblyItemModels {
    public static void register(){
        var property=ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"assembly");
        for(Item item:new Item[]{BionicTechMod.MECHANICAL_PHANTOM.get(),BionicTechMod.PHANTOM_BOMBER.get(),BionicTechMod.PHANTOM_ROCKET.get(),BionicTechMod.MECHANICAL_BEE.get()}){
            ItemProperties.register(item,property,(stack,level,entity,seed)->AssemblyStacks.state(stack).itemVariant(!stack.is(BionicTechMod.MECHANICAL_BEE.get())));
        }
        ItemProperties.register(BionicTechMod.MECHANICAL_ALLAY.get(),property,(stack,level,entity,seed)->{
            var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();return (tag.getBoolean("Expanded")?1:0)|(tag.getBoolean("Magnet")?2:0);
        });
    }
}
