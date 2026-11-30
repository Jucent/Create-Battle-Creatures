package net.jucent.createbattlecreatures.compat;

import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.jucent.createbattlecreatures.transport.*;
import net.jucent.createbattlecreatures.turret.ShulkerTurret;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import snownee.jade.api.*;
import snownee.jade.api.view.*;
import java.util.List;

@WailaPlugin
public final class BionicJadePlugin implements IWailaPlugin {
    @Override public void register(IWailaCommonRegistration r){
        r.registerItemStorage(Storage.INSTANCE,BeePortEntity.class);
        r.registerItemStorage(Storage.INSTANCE,ReconStationEntity.class);
        r.registerItemStorage(Storage.INSTANCE,TransportStation.class);
        r.registerItemStorage(Storage.INSTANCE,ShulkerTurret.class);
        r.registerItemStorage(Storage.INSTANCE,MechanicalBee.class);
        r.registerItemStorage(Storage.INSTANCE,MechanicalAllay.class);
        r.registerFluidStorage(Fluids.INSTANCE,BeePortEntity.class);
        r.registerFluidStorage(Fluids.INSTANCE,MechanicalBee.class);
    }
    @Override public void registerClient(IWailaClientRegistration r){
        r.registerItemStorageClient(Storage.INSTANCE);
        r.registerFluidStorageClient(Fluids.INSTANCE);
    }
    public enum Storage implements IServerExtensionProvider<ItemStack>,IClientExtensionProvider<ItemStack,ItemView> {
        INSTANCE;
        @Override public ResourceLocation getUid(){return ResourceLocation.parse("create_battle_creatures:contents");}
        @Override public List<ViewGroup<ItemStack>> getGroups(Accessor<?> accessor){
            List<ItemStack> items;
            Object target=accessor.getTarget();
            if(target instanceof BeePortEntity port)items=port.jadeContents();
            else if(target instanceof ReconStationEntity station)items=station.jadeContents();
            else if(target instanceof TransportStation station)items=station.jadeContents();
            else if(target instanceof ShulkerTurret turret)items=MachineReadout.items(turret.ammunition);
            else if(target instanceof MechanicalBee bee)items=bee.jadeContents();
            else if(target instanceof MechanicalAllay allay)items=MachineReadout.items(allay.cargo);
            else return null;
            var contents=MachineReadout.compact(items);
            return contents.isEmpty()?List.of():List.of(new ViewGroup<>(contents));
        }
        @Override public List<ClientViewGroup<ItemView>> getClientGroups(Accessor<?> accessor,List<ViewGroup<ItemStack>> groups){
            return ClientViewGroup.map(groups,ItemView::new,null);
        }
    }
    public enum Fluids implements IServerExtensionProvider<CompoundTag>,IClientExtensionProvider<CompoundTag,FluidView> {
        INSTANCE;
        @Override public ResourceLocation getUid(){return ResourceLocation.parse("create_battle_creatures:fluids");}
        @Override public List<ViewGroup<CompoundTag>> getGroups(Accessor<?> accessor){
            FluidTank tank;Object target=accessor.getTarget();
            if(target instanceof BeePortEntity port){if(!port.fluidPort())return List.of();tank=port.tank;}
            else if(target instanceof MechanicalBee bee){if(bee.mode()!=MechanicalBee.FLUID)return List.of();tank=bee.tank;}
            else return null;
            var fluid=tank.getFluid();var object=snownee.jade.api.fluid.JadeFluidObject.of(fluid.getFluid(),fluid.getAmount(),fluid.getComponentsPatch());
            return List.of(new ViewGroup<>(List.of(FluidView.writeDefault(object,tank.getCapacity(),accessor.nbtOps()))));
        }
        @Override public List<ClientViewGroup<FluidView>> getClientGroups(Accessor<?> accessor,List<ViewGroup<CompoundTag>> groups){
            return ClientViewGroup.map(groups,data->FluidView.readDefault(data,accessor.nbtOps()),null);
        }
    }
}
