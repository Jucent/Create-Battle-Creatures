package net.jucent.createbattlecreatures.combat;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
public final class ReconBatItem extends Item {
    public ReconBatItem(Properties p){super(p);}
    @Override public InteractionResult useOn(UseOnContext c){if(c.getPlayer()==null)return InteractionResult.PASS;if(!(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof ReconStationEntity s)){if(!c.getLevel().isClientSide)c.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.translatable("create_battle_creatures.message.bat.use_station"),true);return InteractionResult.FAIL;}if(c.getLevel().isClientSide)return InteractionResult.SUCCESS;s.claim(c.getPlayer());if(!s.addScout(c.getPlayer(),c.getItemInHand())){c.getPlayer().displayClientMessage((net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(s.owner,c.getPlayer().getUUID())?Component.translatable("create_battle_creatures.message.bat.full"):Component.translatable("create_battle_creatures.message.bat.not_owner")),true);return InteractionResult.FAIL;}if(!c.getPlayer().getAbilities().instabuild)c.getItemInHand().shrink(1);c.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.translatable("create_battle_creatures.message.bat.docked"),true);return InteractionResult.CONSUME;}
}
