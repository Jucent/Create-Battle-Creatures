package net.jucent.createbattlecreatures.guardian;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.DroneItemData;
import net.jucent.createbattlecreatures.combat.SupportCatalog;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class GuardianItem extends Item {
    public GuardianItem(Properties p){super(p);}
    @Override public Component getName(ItemStack stack){
        return Component.translatable(SupportCatalog.guardianType(optics(stack).head()).translation());
    }
    private static GuardianAssembly optics(ItemStack stack){
        return GuardianAssembly.load(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag());
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
        lines.add(Component.translatable("tooltip.create_battle_creatures.guardian").withStyle(net.minecraft.ChatFormatting.GRAY));
        var optics=optics(stack);
        lines.add(Component.translatable("tooltip.create_battle_creatures.guardian_optics",Component.translatable("guardian.create_battle_creatures.head."+optics.head()),Component.translatable("guardian.create_battle_creatures.lens."+optics.lensType())).withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    @Override public InteractionResult useOn(UseOnContext c){
        var player=c.getPlayer();if(player==null)return InteractionResult.PASS;var level=c.getLevel();if(level.isClientSide)return InteractionResult.SUCCESS;
        var guardian=BionicTechMod.GUARDIAN_TYPE.get().create(level);if(guardian==null)return InteractionResult.FAIL;
        var tag=c.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();if(!tag.isEmpty())guardian.load(DroneItemData.portable(tag));
        var pos=c.getClickedPos().relative(c.getClickedFace());var at=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(pos.getX()+.5,pos.getY()+.02,pos.getZ()+.5));guardian.moveTo(at.x,at.y,at.z,player.getYRot(),0);guardian.placeBy(player);
        if(!level.noCollision(guardian)||!level.addFreshEntity(guardian)){player.displayClientMessage(Component.translatable("tooltip.create_battle_creatures.phantom.no_space"),true);return InteractionResult.FAIL;}
        if(!player.getAbilities().instabuild)c.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
