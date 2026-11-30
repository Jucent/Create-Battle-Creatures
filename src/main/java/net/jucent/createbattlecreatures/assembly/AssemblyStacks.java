package net.jucent.createbattlecreatures.assembly;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.List;

public final class AssemblyStacks {
    public static AircraftAssembly state(ItemStack stack){
        boolean phantom=stack.is(BionicTechMod.MECHANICAL_PHANTOM.get())||stack.is(BionicTechMod.PHANTOM_BOMBER.get())||stack.is(BionicTechMod.PHANTOM_ROCKET.get());
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(!tag.isEmpty())return AircraftAssembly.load(tag,phantom);
        if(stack.is(BionicTechMod.PHANTOM_BOMBER.get()))return new AircraftAssembly(3,1,1);
        if(stack.is(BionicTechMod.PHANTOM_ROCKET.get()))return new AircraftAssembly(4,1,1);
        return AircraftAssembly.EMPTY;
    }
    public static ItemStack support(String id){
        if(id.equals("create_battle_creatures:mechanical_allay"))return new ItemStack(BionicTechMod.MECHANICAL_ALLAY.get());
        var type=net.jucent.createbattlecreatures.combat.SupportCatalog.values().stream().filter(t->t.id().equals(id)).findFirst().orElse(null);
        int head=net.jucent.createbattlecreatures.combat.SupportCatalog.guardianHead(id);
        if(head>0){
            var stack=new ItemStack(BionicTechMod.MECHANICAL_GUARDIAN.get());var tag=new CompoundTag();
            new net.jucent.createbattlecreatures.guardian.GuardianAssembly(head,1).save(tag);
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
            return stack;
        }
        boolean phantom=id.contains("phantom_");
        var item=new ItemStack(id.equals(net.jucent.createbattlecreatures.combat.SupportCatalog.GUARDIAN)?BionicTechMod.MECHANICAL_GUARDIAN.get():id.equals(net.jucent.createbattlecreatures.combat.SupportCatalog.PARROT)?BionicTechMod.MECHANICAL_PARROT.get():phantom?BionicTechMod.MECHANICAL_PHANTOM.get():BionicTechMod.MECHANICAL_BEE.get());
        int mode=phantom?(id.endsWith("rocket")?4:3):id.endsWith("fluid_bee")?2:1;
        var tag=new CompoundTag();new AircraftAssembly(mode,phantom?1:0,phantom?1:0).save(tag);
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        item.set(DataComponents.CUSTOM_NAME,Component.translatable(id.equals("create_battle_creatures:mechanical_bee")?"support.create_battle_creatures.gun_bee":type==null?"item."+id.replace(':','.'):type.translation()));return item;
    }
    public static void tooltip(ItemStack stack,List<Component> lines,boolean phantom){
        var state=state(stack);
        lines.add(Component.translatable(state.complete(phantom)?"assembly.create_battle_creatures.complete":"assembly.create_battle_creatures.incomplete").withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.translatable("assembly.create_battle_creatures.weapon",Component.translatable("assembly.create_battle_creatures.weapon."+state.weapon())).withStyle(net.minecraft.ChatFormatting.GRAY));
        if(phantom){
            lines.add(Component.translatable("assembly.create_battle_creatures.armor",Component.translatable("assembly.create_battle_creatures.material."+state.armor())).withStyle(net.minecraft.ChatFormatting.GRAY));
            lines.add(Component.translatable("assembly.create_battle_creatures.wings",Component.translatable("assembly.create_battle_creatures.material."+state.wings())).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
