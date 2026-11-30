package net.jucent.createbattlecreatures.bee;

import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

public final class BeeAmmo {
    public static String id(ItemStack stack){return stack.isEmpty()?"":BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();}
    public static BeeRules.Bullet rule(ItemStack stack){var rule=BeeRules.config.ammunition().get(id(stack));return rule!=null&&rule.enabled()!=0?rule:null;}
}
