package net.jucent.createbattlecreatures.guardian;

import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class GuardianCellItem extends Item {
    public GuardianCellItem(Properties properties){super(properties);}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        lines.add(Component.translatable("tooltip.create_battle_creatures.guardian_cell").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
