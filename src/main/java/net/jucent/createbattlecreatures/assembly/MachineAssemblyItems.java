package net.jucent.createbattlecreatures.assembly;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.BeeItem;
import net.jucent.createbattlecreatures.guardian.*;
import net.jucent.createbattlecreatures.ordnance.PhantomItem;
import net.jucent.createbattlecreatures.parrot.ParrotItem;
import net.jucent.createbattlecreatures.transport.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import static net.jucent.createbattlecreatures.assembly.MachineAssembly.*;

public final class MachineAssemblyItems {
    public record Result(ItemStack machine,ItemStack component){}
    public static Kind kind(ItemStack stack){var item=stack.getItem();return item instanceof BeeItem?Kind.BEE:item instanceof PhantomItem?Kind.PHANTOM:item instanceof ParrotItem?Kind.PARROT:item instanceof GuardianItem?Kind.GUARDIAN:item instanceof AllayItem?Kind.ALLAY:null;}
    public static Part part(ItemStack stack){
        if(stack.getItem() instanceof GuardianComponentItem p)return new Part(p.head==0?Slot.LENS:Slot.HEAD,p.head==0?p.lensType:p.head);
        if(stack.getItem() instanceof AssemblyComponentItem p)return new Part(switch(p.slot){case BEE_WEAPON,PHANTOM_WEAPON->Slot.WEAPON;case ARMOR->Slot.ARMOR;case WINGS->Slot.WINGS;},p.value);
        if(stack.is(BionicTechMod.CARGO_UPGRADE.get()))return new Part(Slot.CARGO,1);if(stack.is(BionicTechMod.MAGNET_UPGRADE.get()))return new Part(Slot.MAGNET,1);return null;
    }
    private static CompoundTag data(ItemStack stack,Kind kind){
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(kind==Kind.PHANTOM&&tag.isEmpty())AssemblyStacks.state(stack).save(tag);
        return tag;
    }
    public static ItemStack withData(ItemStack original,CompoundTag data){var result=original.copyWithCount(1);result.set(DataComponents.CUSTOM_DATA,CustomData.of(data));return result;}
    public static Result install(ItemStack machine,ItemStack component){
        Kind kind=kind(machine);if(kind==null||machine.getCount()!=1||component.isEmpty())return null;Part part=part(component);if(part==null||!compatible(kind,part))return null;
        if(component.getItem() instanceof AssemblyComponentItem p&&((kind==Kind.PHANTOM)==(p.slot==AssemblyComponentItem.Slot.BEE_WEAPON)))return null;
        var changed=MachineAssembly.install(kind,data(machine,kind),part);return changed==null?null:new Result(withData(machine,changed.data()),ItemStack.EMPTY);
    }
    public static Result remove(ItemStack machine){
        Kind kind=kind(machine);if(kind==null||machine.getCount()!=1)return null;var changed=MachineAssembly.remove(kind,data(machine,kind),TransportRules.config.capacity());
        return changed==null?null:new Result(withData(machine,changed.data()),component(kind,changed.removed()));
    }
    private static ItemStack component(Kind kind,Part p){return switch(p.slot()){
        case HEAD->GuardianComponentItem.stack(p.value());case LENS->GuardianComponentItem.lens(p.value());
        case CARGO->new ItemStack(BionicTechMod.CARGO_UPGRADE.get());case MAGNET->new ItemStack(BionicTechMod.MAGNET_UPGRADE.get());
        case WEAPON->AssemblyComponentItem.previous(kind==Kind.PHANTOM?AssemblyComponentItem.Slot.PHANTOM_WEAPON:AssemblyComponentItem.Slot.BEE_WEAPON,p.value());
        case ARMOR->AssemblyComponentItem.previous(AssemblyComponentItem.Slot.ARMOR,p.value());case WINGS->AssemblyComponentItem.previous(AssemblyComponentItem.Slot.WINGS,p.value());
    };}
}
