package net.jucent.createbattlecreatures.parrot;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.DroneItemData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class ParrotItem extends Item {
    public ParrotItem(Properties p){super(p);}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
        net.jucent.createbattlecreatures.assembly.AssemblyStacks.tooltip(stack,lines,false);
        lines.add(Component.translatable("tooltip.create_battle_creatures.parrot").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    @Override public InteractionResult useOn(UseOnContext c){
        var player=c.getPlayer();if(player==null)return InteractionResult.PASS;var level=c.getLevel();if(level.isClientSide)return InteractionResult.SUCCESS;
        var parrot=BionicTechMod.PARROT_TYPE.get().create(level);if(parrot==null)return InteractionResult.FAIL;
        var tag=c.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();if(!tag.isEmpty())parrot.load(DroneItemData.portable(tag));
        var pos=c.getClickedPos().relative(c.getClickedFace());var at=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(pos.getX()+.5,pos.getY()+.02,pos.getZ()+.5));parrot.moveTo(at.x,at.y,at.z,player.getYRot(),0);parrot.placeBy(player);
        if(!level.noCollision(parrot)||!level.addFreshEntity(parrot)){player.displayClientMessage(Component.translatable("tooltip.create_battle_creatures.phantom.no_space"),true);return InteractionResult.FAIL;}
        if(!player.getAbilities().instabuild)c.getItemInHand().shrink(1);
        player.displayClientMessage(Component.translatable(parrot.assembled()?"assembly.create_battle_creatures.complete":"assembly.create_battle_creatures.install_parrot"),true);return InteractionResult.CONSUME;
    }
}
