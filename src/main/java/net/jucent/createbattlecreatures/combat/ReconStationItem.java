package net.jucent.createbattlecreatures.combat;

import java.util.UUID;
import net.jucent.createbattlecreatures.DisplayNames;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.bee.BeeRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class ReconStationItem extends BlockItem {
    private static final String NETWORK = "ReplacementNetwork", DIMENSION = "ReplacementDimension";
    private static final String MESSAGE = "create_battle_creatures.message.recon_recovery.";

    public ReconStationItem(ReconStationBlock block, Properties properties) { super(block, properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        if (player == null || !(level.getBlockEntity(context.getClickedPos()) instanceof BeePortEntity port))
            return super.useOn(context);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (context.getItemInHand().has(DataComponents.BLOCK_ENTITY_DATA)) {
            player.displayClientMessage(Component.translatable(MESSAGE + "fresh_item"), true);
            return InteractionResult.FAIL;
        }
        if (!BeeRules.mayOperate(port.owner(), player.getUUID())) {
            player.displayClientMessage(Component.translatable("create_battle_creatures.message.bind.not_owner"), true);
            return InteractionResult.FAIL;
        }
        var network = port.network;
        if (network == null) {
            player.displayClientMessage(Component.translatable(MESSAGE + "unlinked_port"), true);
            return InteractionResult.FAIL;
        }
        var failure = recoveryFailure(server, network);
        if (failure != null) {
            player.displayClientMessage(Component.translatable(MESSAGE + failure), true);
            return InteractionResult.FAIL;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, context.getItemInHand(), data -> {
            data.putUUID(NETWORK, network);
            data.putString(DIMENSION, server.dimension().location().toString());
        });
        player.displayClientMessage(Component.translatable(MESSAGE + "recorded"), true);
        return InteractionResult.CONSUME;
    }

    private static String recoveryFailure(ServerLevel level, UUID network) {
        if (CombatService.station(level, network) != null) return "active";
        return BattleData.get(level).reconRemoved(network) ? null : "unconfirmed";
    }

    static void restoreNetwork(ServerLevel level, ReconStationEntity station, Player player, ItemStack stack) {
        var binding = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!binding.hasUUID(NETWORK)) return;
        if (!binding.getString(DIMENSION).equals(level.dimension().location().toString())) {
            player.displayClientMessage(Component.translatable(MESSAGE + "dimension"), true);
            return;
        }
        var network = binding.getUUID(NETWORK);
        if (recoveryFailure(level, network) != null) {
            player.displayClientMessage(Component.translatable(MESSAGE + "placed_independent"), true);
            return;
        }
        var generation = UUID.randomUUID();
        BattleData.get(level).reconRestored(network, generation);
        station.id = network;
        station.networkGeneration(generation);
        station.setChanged();
        player.displayClientMessage(Component.translatable(MESSAGE + "restored", DisplayNames.component(station.address)), true);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
                                          java.util.List<Component> lines, TooltipFlag flag) {
        if (stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(NETWORK))
            lines.add(Component.translatable(MESSAGE + "tooltip").withStyle(ChatFormatting.GOLD));
        else if (!stack.has(DataComponents.BLOCK_ENTITY_DATA))
            lines.add(Component.translatable(MESSAGE + "tooltip_copy").withStyle(ChatFormatting.GRAY));
    }
}
