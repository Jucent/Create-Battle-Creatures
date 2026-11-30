package net.jucent.createbattlecreatures.compat;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.AircraftAssembly;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.IItemHandler;
import java.util.*;

public final class MachineReadout {
    private MachineReadout(){}
    public static List<ItemStack> items(IItemHandler inventory){
        var items=new ArrayList<ItemStack>();
        for(int i=0;i<inventory.getSlots();i++)if(!inventory.getStackInSlot(i).isEmpty())items.add(inventory.getStackInSlot(i).copy());
        return items;
    }
    public static List<ItemStack> cargo(Container inventory){
        var items=new ArrayList<ItemStack>();
        for(int i=0;i<inventory.getContainerSize();i++)if(!inventory.getItem(i).isEmpty())items.add(inventory.getItem(i).copy());
        return items;
    }
    public static List<ItemStack> compact(Iterable<ItemStack> inventory){
        var groups=new ArrayList<ItemStack>();
        for(var stack:inventory){
            if(stack.isEmpty())continue;
            ItemStack existing=null;for(var group:groups)if(ItemStack.isSameItemSameComponents(group,stack)){existing=group;break;}
            if(existing!=null)existing.grow(stack.getCount());else groups.add(stack.copy());
        }
        return groups;
    }
    public static ItemStack aircraftItem(CompoundTag saved){
        boolean phantom=saved.getBoolean("MechanicalPhantom");
        var item=new ItemStack(saved.getBoolean("MechanicalGuardian")?BionicTechMod.MECHANICAL_GUARDIAN.get():saved.getBoolean("MechanicalParrot")?BionicTechMod.MECHANICAL_PARROT.get():phantom?BionicTechMod.MECHANICAL_PHANTOM.get():BionicTechMod.MECHANICAL_BEE.get());
        var display=new CompoundTag();AircraftAssembly.load(saved,phantom).save(display);if(saved.getBoolean("MechanicalGuardian"))net.jucent.createbattlecreatures.guardian.GuardianAssembly.load(saved).save(display);
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(display));return item;
    }
    public static ItemStack allayItem(CompoundTag saved){
        var item=new ItemStack(BionicTechMod.MECHANICAL_ALLAY.get());var display=new CompoundTag();
        display.putBoolean("Expanded",saved.getBoolean("Expanded"));display.putBoolean("Magnet",saved.getBoolean("Magnet"));
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(display));return item;
    }
}
