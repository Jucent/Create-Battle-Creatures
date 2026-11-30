package net.jucent.createbattlecreatures.assembly;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class AssemblyComponentItem extends Item {
    public enum Slot { BEE_WEAPON, PHANTOM_WEAPON, ARMOR, WINGS }
    public final Slot slot;
    public final int value;
    public AssemblyComponentItem(Properties properties,Slot slot,int value){super(properties);this.slot=slot;this.value=value;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<net.minecraft.network.chat.Component> lines,net.minecraft.world.item.TooltipFlag flag){
        lines.add(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.component_use").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    public static ItemStack previous(Slot slot,int value){
        if(value==0)return ItemStack.EMPTY;
        return new ItemStack(switch(slot){
            case BEE_WEAPON->value==1?BionicTechMod.BEE_GUN_COMPONENT.get():BionicTechMod.BEE_SPRAYER_COMPONENT.get();
            case PHANTOM_WEAPON->value==3?BionicTechMod.BOMB_RACK.get():BionicTechMod.ROCKET_RACK.get();
            case ARMOR->value==1?BionicTechMod.ANDESITE_ARMOR.get():BionicTechMod.BRASS_ARMOR.get();
            case WINGS->value==1?BionicTechMod.ANDESITE_WINGS.get():BionicTechMod.BRASS_WINGS.get();
        });
    }
}
