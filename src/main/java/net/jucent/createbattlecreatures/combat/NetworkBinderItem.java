package net.jucent.createbattlecreatures.combat;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
public final class NetworkBinderItem extends Item {
    public NetworkBinderItem(Properties p){super(p);}
    @Override public InteractionResult useOn(UseOnContext c){if(c.getPlayer()!=null&&!c.getLevel().isClientSide)c.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.binder.retired"),true);return InteractionResult.sidedSuccess(c.getLevel().isClientSide);}
}
