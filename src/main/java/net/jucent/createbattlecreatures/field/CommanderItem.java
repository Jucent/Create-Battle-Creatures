package net.jucent.createbattlecreatures.field;

import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.bee.BeeRules;
import net.jucent.createbattlecreatures.combat.*;
import net.jucent.createbattlecreatures.DisplayNames;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class CommanderItem extends Item {
    public CommanderItem(Properties p){super(p);}
    @Override public boolean isFoil(ItemStack s){var d=ToolboxData.data(s);return d.hasUUID("Box")||d.hasUUID("Network");}
    public static boolean usesBlockDirectly(boolean sneaking, net.minecraft.world.level.block.entity.BlockEntity block) {
        return sneaking ? block instanceof BeePortEntity : block instanceof FieldToolbox.BoxEntity || block instanceof ReconStationEntity;
    }
    @Override public InteractionResult useOn(UseOnContext c){
        var p=c.getPlayer();if(p==null)return InteractionResult.PASS;var l=c.getLevel();var be=l.getBlockEntity(c.getClickedPos());
        if(be instanceof FieldToolbox.BoxEntity box){if(!l.isClientSide&&box.permitted(p)){var d=ToolboxData.data(c.getItemInHand());d.remove("Network");d.putUUID("Box",box.id());d.putString("Dimension",l.dimension().location().toString());d.putString("Source",box.data().name());d.putInt("Team",1);d.putUUID("Controller",java.util.UUID.randomUUID());c.getItemInHand().set(DataComponents.CUSTOM_DATA,CustomData.of(d));p.displayClientMessage(Component.translatable("create_battle_creatures.commander.bound_toolbox",net.jucent.createbattlecreatures.DisplayNames.component(box.data().name())),true);}return InteractionResult.sidedSuccess(l.isClientSide);}
        if(be instanceof ReconStationEntity station){if(!l.isClientSide&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,p.getUUID())){var d=ToolboxData.data(c.getItemInHand());d.remove("Box");d.putUUID("Network",station.id);d.putString("Dimension",l.dimension().location().toString());d.putString("Source",station.address);d.putInt("Team",1);d.putUUID("Controller",java.util.UUID.randomUUID());c.getItemInHand().set(DataComponents.CUSTOM_DATA,CustomData.of(d));p.displayClientMessage(Component.translatable("create_battle_creatures.commander.bound_network",net.jucent.createbattlecreatures.DisplayNames.component(station.address)),true);}return InteractionResult.sidedSuccess(l.isClientSide);}
        if (be instanceof BeePortEntity port && p.isShiftKeyDown()) {
            if (!(l instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            var binding = ToolboxData.data(c.getItemInHand());
            if (!binding.hasUUID("Network") || !binding.getString("Dimension").equals(l.dimension().location().toString())) {
                p.displayClientMessage(Component.translatable("create_battle_creatures.message.port.rebind_source"), true);
                return InteractionResult.FAIL;
            }
            var station = CombatService.station(server, binding.getUUID("Network"));
            if (station == null) {
                p.displayClientMessage(Component.translatable("create_battle_creatures.message.port.rebind_source"), true);
                return InteractionResult.FAIL;
            }
            if (!BeeRules.mayOperate(port.owner(), p.getUUID()) || !BeeRules.mayOperate(station.owner, p.getUUID())) {
                p.displayClientMessage(Component.translatable("create_battle_creatures.message.bind.not_owner"), true);
                return InteractionResult.FAIL;
            }
            port.claim(p);
            port.linkNetwork(station.id);
            p.displayClientMessage(Component.translatable("create_battle_creatures.message.port.linked", DisplayNames.component(station.address)), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
    @Override public void appendHoverText(ItemStack s,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
        var data=ToolboxData.data(s);
        if(data.hasUUID("Box")||data.hasUUID("Network")){
            String source=data.getString("Source");
            if(!source.isBlank())lines.add(Component.translatable("create_battle_creatures.commander.source",net.jucent.createbattlecreatures.DisplayNames.component(source).copy().withStyle(net.minecraft.ChatFormatting.GOLD)).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
