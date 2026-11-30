package net.jucent.createbattlecreatures.bee;

import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import java.util.Objects;

public final class BeePortItem extends BlockItem {
    public BeePortItem(Block block,Properties properties){super(block,properties);}
    public static java.util.UUID frequency(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.hasUUID("BattleStation") ? data.getUUID("BattleStation") : null;
    }

    public static ItemStack clearFrequency(ItemStack stack) {
        ItemStack result = stack.copyWithCount(1);
        for (var component : java.util.List.of(DataComponents.CUSTOM_DATA, DataComponents.BLOCK_ENTITY_DATA)) {
            if (!result.has(component)) continue;
            var tag = result.get(component).copyTag();
            for (String key : java.util.List.of("BattleStation", "BattleDimension", "BattleAddress", "Network", "BattleNetwork", "CollectorMission", "MissionCollecting")) tag.remove(key);
            if (tag.isEmpty()) result.remove(component);
            else result.set(component, CustomData.of(tag));
        }
        return result;
    }

    @Override public boolean isFoil(ItemStack stack) { return frequency(stack) != null || super.isFoil(stack); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var target = context.getLevel().getBlockEntity(context.getClickedPos());
        if (context.getPlayer() == null || !(target instanceof ReconStationEntity || target instanceof BeePortEntity || target instanceof net.jucent.createbattlecreatures.transport.TransportStation || target instanceof net.jucent.createbattlecreatures.turret.ShulkerTurret))
            return super.useOn(context);
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        java.util.UUID network;
        String address;
        if (target instanceof ReconStationEntity station) {
            station.claim(context.getPlayer());
            if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,context.getPlayer().getUUID())){context.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.bind.not_owner"),true);return InteractionResult.FAIL;}
            network = station.id;
            address = station.address;
        } else if(target instanceof net.jucent.createbattlecreatures.transport.TransportStation collector){
            if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(collector.owner,context.getPlayer().getUUID())||collector.network==null){
                context.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.bind.collector"),true);return InteractionResult.FAIL;
            }
            network=collector.network;
            var station=net.jucent.createbattlecreatures.combat.CombatService.station((net.minecraft.server.level.ServerLevel)context.getLevel(),network);
            address=station==null?network.toString():station.address;
        } else if(target instanceof net.jucent.createbattlecreatures.turret.ShulkerTurret turret){
            if(!turret.mayOperate(context.getPlayer())||turret.network==null){context.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.bind.turret"),true);return InteractionResult.FAIL;}
            network=turret.network;
            var station=net.jucent.createbattlecreatures.combat.CombatService.station((net.minecraft.server.level.ServerLevel)context.getLevel(),network);
            address=station==null?network.toString():station.address;
        } else {
            var port = (BeePortEntity) target;
            port.claim(context.getPlayer());
            if (!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(port.owner(),context.getPlayer().getUUID()) || port.network == null) {
                context.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.bind.port"), true);
                return InteractionResult.FAIL;
            }
            network = port.network;
            var station = net.jucent.createbattlecreatures.combat.CombatService.station(
                (net.minecraft.server.level.ServerLevel) context.getLevel(), network);
            address = station == null ? network.toString() : station.address;
        }
        CompoundTag tag = context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putUUID("BattleStation", network);
        tag.putString("BattleDimension", context.getLevel().dimension().location().toString());
        tag.putString("BattleAddress", address);
        context.getItemInHand().set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        context.getPlayer().displayClientMessage(Component.translatable("create_battle_creatures.message.bind.done",net.jucent.createbattlecreatures.DisplayNames.component(address)), true);
        return InteractionResult.CONSUME;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(tag.hasUUID("BattleStation")){
            String address=tag.getString("BattleAddress");
            var name=address.isBlank()?Component.translatable("create_battle_creatures.port.bound"):net.jucent.createbattlecreatures.DisplayNames.component(address).copy();
            lines.add(Component.translatable("create_battle_creatures.port.network",name.withStyle(net.minecraft.ChatFormatting.GOLD)).withStyle(net.minecraft.ChatFormatting.GRAY));
        }else lines.add(Component.translatable("create_battle_creatures.port.bind").withStyle(net.minecraft.ChatFormatting.GRAY));
        if(getBlock() instanceof net.jucent.createbattlecreatures.turret.ShulkerTurretBlock){
            lines.add(Component.translatable("turret.create_battle_creatures.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));return;
        }
        lines.add(Component.translatable(getBlock() instanceof net.jucent.createbattlecreatures.transport.TransportBlock?
            "create_battle_creatures.port.transport_mode":"create_battle_creatures.port.switch_mode").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
