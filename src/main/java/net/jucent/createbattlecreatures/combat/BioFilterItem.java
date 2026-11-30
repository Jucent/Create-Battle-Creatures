package net.jucent.createbattlecreatures.combat;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.List;

public final class BioFilterItem extends Item {
    public BioFilterItem(Properties properties) { super(properties); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack item = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(item);
        if (player instanceof ServerPlayer server) {
            int slot = player.getInventory().selected;
            server.openMenu(new SimpleMenuProvider((id, inventory, p) -> new BioFilterMenu(id, inventory, slot),
                Component.translatable(getDescriptionId())), data -> data.writeVarInt(slot));
        }
        return InteractionResultHolder.sidedSuccess(item, level.isClientSide);
    }

    @Override public InteractionResult interactLivingEntity(ItemStack item, Player player, LivingEntity entity, InteractionHand hand) {
        if (!player.level().isClientSide) {
            var rules = BioFilterRules.read(item);
            BioFilterRules.write(item, rules.mode(), rules.entries(), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
            player.displayClientMessage(Component.translatable("create_battle_creatures.bio_filter.recorded"), true);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override public void appendHoverText(ItemStack item, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var rules = BioFilterRules.read(item);
        lines.add(Component.translatable("create_battle_creatures.bio_filter.help"));
        lines.add(Component.translatable("create_battle_creatures.bio_filter.summary",
            Component.translatable("create_battle_creatures.bio_filter.mode."+rules.mode()),rules.entries().size()));
    }
}
