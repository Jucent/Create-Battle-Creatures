package net.jucent.createbattlecreatures.guardian;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class GuardianComponentItem extends Item {
    public final int head;
    public final int lensType;
    public GuardianComponentItem(Properties properties,int head){this(properties,head,head==0?GuardianAssembly.AMETHYST:GuardianAssembly.NO_LENS);}
    public GuardianComponentItem(Properties properties,int head,int lensType){super(properties);this.head=head;this.lensType=lensType;}
    public static ItemStack stack(int head){return new ItemStack(switch(head){case 1->BionicTechMod.GUARDIAN_BURST_HEAD.get();case 2->BionicTechMod.GUARDIAN_SUSTAINED_HEAD.get();case 3->BionicTechMod.GUARDIAN_BREACHING_HEAD.get();default->BionicTechMod.GUARDIAN_LENS.get();});}
    public static ItemStack lens(int type){return new ItemStack(switch(type){case GuardianAssembly.REDSTONE->BionicTechMod.GUARDIAN_REDSTONE_LENS.get();case GuardianAssembly.EMERALD->BionicTechMod.GUARDIAN_EMERALD_LENS.get();default->BionicTechMod.GUARDIAN_LENS.get();});}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){lines.add(Component.translatable(head==0?"tooltip.create_battle_creatures.guardian_lens."+lensType:"tooltip.create_battle_creatures.guardian_head").withStyle(net.minecraft.ChatFormatting.GRAY));}
}
