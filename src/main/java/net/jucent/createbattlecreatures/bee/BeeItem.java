package net.jucent.createbattlecreatures.bee;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
public final class BeeItem extends Item {
    public BeeItem(Properties p){super(p);}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){net.jucent.createbattlecreatures.assembly.AssemblyStacks.tooltip(stack,lines,false);}
    @Override public InteractionResult useOn(UseOnContext c){var level=c.getLevel();var player=c.getPlayer();if(player==null)return InteractionResult.PASS;if(level.isClientSide)return InteractionResult.SUCCESS;var bee=BionicTechMod.BEE_TYPE.get().create(level);if(bee==null)return InteractionResult.FAIL;var tag=c.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();if(!tag.isEmpty())bee.load(DroneItemData.portable(tag));var pos=c.getClickedPos().relative(c.getClickedFace());var at=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(pos.getX()+.5,pos.getY()+.02,pos.getZ()+.5));bee.moveTo(at.x,at.y,at.z,player.getYRot(),0);bee.placeBy(player);if(!level.noCollision(bee)){player.displayClientMessage(Component.translatable("create_battle_creatures.message.no_space"),true);return InteractionResult.FAIL;}if(!level.addFreshEntity(bee))return InteractionResult.FAIL;if(!player.getAbilities().instabuild)c.getItemInHand().shrink(1);player.displayClientMessage((bee.mode()==MechanicalBee.NONE?Component.translatable("create_battle_creatures.message.bee.bare"):Component.translatable("create_battle_creatures.message.bee.placed")),true);return InteractionResult.CONSUME;}
}
