package net.jucent.createbattlecreatures.client;

import com.simibubi.create.CreateClient;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBox;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.createmod.catnip.outliner.Outliner;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.bee.BeePortItem;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.jucent.createbattlecreatures.combat.NetworkMembers;
import net.jucent.createbattlecreatures.transport.TransportBlock;
import net.jucent.createbattlecreatures.transport.TransportStation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.List;

@EventBusSubscriber(modid = BionicTechMod.ID, value = Dist.CLIENT)
public final class PortInteractionHints {
    private static final int COLOR = 0xd94a4a;

    private static final class FilterPositioning extends ValueBoxTransform.Sided {
        @Override protected Vec3 getSouthLocation() {
            return new Vec3(.5, .4, .94);
        }
        @Override protected boolean isSideActive(BlockState state, Direction side) {
            return side.getAxis() == Direction.Axis.Z;
        }
    }

    private static final class CollectorFilterPositioning extends ValueBoxTransform.Sided {
        @Override protected Vec3 getSouthLocation(){return new Vec3(.5,.5,1.01);}
    }

    private static void collectorFilterHint(TransportStation station,BlockHitResult hit){
        Direction side=hit.getDirection();
        var state=station.getBlockState();
        if(!TransportBlock.filterSide(state.getValue(TransportBlock.FACING),side))return;
        boolean active=TransportBlock.filterArea(state,hit);
        var title=Component.translatable("gui.create_battle_creatures.transport.filter");
        var positioning=new CollectorFilterPositioning().fromSide(side);
        var box=new ValueBox.ItemValueBox(title,new AABB(Vec3.ZERO,Vec3.ZERO).inflate(3/16.0),
            hit.getBlockPos(),station.filter(),null).transform(positioning).passive(!active);
        Outliner.getInstance().showOutline(List.of("collector_filter",hit.getBlockPos(),side),box)
            .lineWidth(1/64f).highlightFace(side);
        if(active)CreateClient.VALUE_SETTINGS_HANDLER.showHoverTip(List.of(title,
            Component.translatable(station.filter().isEmpty()?"gui.create_battle_creatures.transport.filter_insert":"gui.create_battle_creatures.transport.filter_remove")));
    }

    private static void networkHint(BlockHitResult hit, String title, String help) {
        CreateClient.VALUE_SETTINGS_HANDLER.showHoverTip(List.of(
            Component.literal(title), Component.literal(help)));
    }

    private static void networkOutlines(Minecraft client) {
        var held = client.player.getMainHandItem();
        if (!(held.getItem() instanceof BeePortItem)) return;
        var network = BeePortItem.frequency(held);
        var data = held.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
            net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        if (network == null || !client.level.dimension().location().toString().equals(data.getString("BattleDimension"))) return;
        for (var member : NetworkMembers.loaded(client.level)) {
            var frequency = member instanceof ReconStationEntity station ? station.id :
                member instanceof BeePortEntity port ? port.network : member instanceof TransportStation collector ? collector.network : member instanceof net.jucent.createbattlecreatures.turret.ShulkerTurret turret ? turret.network : null;
            if (!network.equals(frequency)) continue;
            var boxes = PortRenderer.outline(member);
            for (int index=0;index<boxes.size();index++)
                Outliner.getInstance().showAABB(List.of("bionic_network",member.getBlockPos(),index),
                        boxes.get(index).inflate(-1/128.0).move(member.getBlockPos()),2)
                    .colored(COLOR).lineWidth(1/32f).disableLineNormals();
        }
    }

    private static void filterHint(ReconStationEntity station, BlockHitResult hit, Vec3 local) {
        Direction face = hit.getDirection();
        if (face.getAxis() != Direction.Axis.Z || local.y > 11 / 16.0) return;
        var positioning = new FilterPositioning().fromSide(face);
        boolean active = net.jucent.createbattlecreatures.combat.ReconStationBlock.filterArea(hit.getBlockPos(),hit,false);
        var box = new ValueBox.ItemValueBox(Component.translatable("create_battle_creatures.ui.filter.target"),
            new AABB(Vec3.ZERO, Vec3.ZERO).inflate(.25), hit.getBlockPos(), station.bioFilter, null)
            .transform(positioning).passive(!active);
        Outliner.getInstance().showOutline(List.of("bionic_filter", hit.getBlockPos()), box)
            .lineWidth(1 / 64f).highlightFace(face);
        if (active) CreateClient.VALUE_SETTINGS_HANDLER.showHoverTip(List.of(
            Component.translatable("create_battle_creatures.ui.filter.target"), Component.literal(station.bioFilter.isEmpty() ?
                Component.translatable("create_battle_creatures.ui.filter.insert").getString() : Component.translatable("create_battle_creatures.ui.filter.take").getString())));
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.screen != null) return;
        networkOutlines(client);
        if (!(client.hitResult instanceof BlockHitResult hit)) return;
        var entity = client.level.getBlockEntity(hit.getBlockPos());
        Vec3 local = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getBlockPos()));
        boolean binding = client.player.getMainHandItem().getItem() instanceof BeePortItem ||
            client.player.getMainHandItem().is(BionicTechMod.NETWORK_BINDER.get());
        if (entity instanceof ReconStationEntity station) {
            if (binding) networkHint(hit, Component.translatable("create_battle_creatures.ui.network.name",net.jucent.createbattlecreatures.DisplayNames.component(station.address)).getString(),
                Component.translatable("create_battle_creatures.ui.network.bind_hint").getString());
            else filterHint(station, hit, local);
        } else if (entity instanceof TransportStation station) {
            if(binding)networkHint(hit,station.network==null?Component.translatable("create_battle_creatures.ui.network.unlinked").getString():Component.translatable("create_battle_creatures.ui.network.linked").getString(),Component.translatable("create_battle_creatures.ui.network.copy_station").getString());else collectorFilterHint(station,hit);
        } else if (entity instanceof BeePortEntity port) {
            if (binding) networkHint(hit, port.network == null ? Component.translatable("create_battle_creatures.ui.network.unlinked").getString() : Component.translatable("create_battle_creatures.ui.network.linked").getString(),
                Component.translatable("create_battle_creatures.ui.network.copy_port").getString());
        } else if(entity instanceof net.jucent.createbattlecreatures.turret.ShulkerTurret turret&&binding){
            networkHint(hit,turret.network==null?Component.translatable("create_battle_creatures.ui.network.unlinked").getString():Component.translatable("create_battle_creatures.ui.network.linked").getString(),Component.translatable("create_battle_creatures.ui.network.copy_turret").getString());
        }
    }
}
