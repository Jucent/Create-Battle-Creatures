package net.jucent.createbattlecreatures.combat;

import com.simibubi.create.AllItems;
import net.jucent.createbattlecreatures.bee.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.Objects;

public final class MachineRecovery {
    @SubscribeEvent public void repair(PlayerInteractEvent.EntityInteractSpecific event){
        var player=event.getEntity();var hand=event.getHand();var kit=player.getItemInHand(hand);
        if(!kit.is(net.jucent.createbattlecreatures.BionicTechMod.REPAIR_KIT.get()))return;
        if(!(event.getTarget() instanceof net.minecraft.world.entity.LivingEntity machine)
                ||!(machine instanceof MechanicalBee||machine instanceof ReconBat||machine instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay)
                ||!machine.isAlive()||machine.getHealth()>=machine.getMaxHealth())return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if(!(player.level() instanceof ServerLevel level))return;
        if(machine instanceof MechanicalBee bee&&!bee.ownedBy(player))return;
        if(machine instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay allay&&!BeeRules.mayOperate(allay.owner,player.getUUID()))return;
        if(machine instanceof ReconBat bat){
            var field=net.jucent.createbattlecreatures.field.FieldService.link(bat);
            if(field.hasUUID("Owner")){if(!BeeRules.mayOperate(field.getUUID("Owner"),player.getUUID()))return;}
            else if(!level.hasChunkAt(bat.stationPos)||!(level.getBlockEntity(bat.stationPos) instanceof ReconStationEntity station)||!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID()))return;
        }
        int amount=Math.min(kit.getMaxDamage()-kit.getDamageValue(),(int)Math.ceil(machine.getMaxHealth()-machine.getHealth()));
        if(amount<=0)return;
        float before=machine.getHealth();if(machine instanceof MechanicalBee bee)bee.repairHealth(amount);else machine.heal(amount);
        if(machine instanceof ReconBat bat&&!net.jucent.createbattlecreatures.field.FieldService.linked(bat)&&level.getBlockEntity(bat.stationPos) instanceof ReconStationEntity station&&station.ownsVisual(bat))station.scoutHealth(bat.slot,machine.getHealth());
        int repaired=(int)Math.ceil(machine.getHealth()-before);
        if(repaired>0){
            if(machine.getHealth()>=machine.getMaxHealth()&&player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)net.jucent.createbattlecreatures.field.FlightNotice.repaired(serverPlayer,machine.getType());
            kit.hurtAndBreak(Math.min(amount,repaired),player,hand==net.minecraft.world.InteractionHand.MAIN_HAND?net.minecraft.world.entity.EquipmentSlot.MAINHAND:net.minecraft.world.entity.EquipmentSlot.OFFHAND);
            level.playSound(null,machine.getX(),machine.getY(),machine.getZ(),net.minecraft.sounds.SoundEvents.VILLAGER_WORK_TOOLSMITH,net.minecraft.sounds.SoundSource.BLOCKS,.65f,1);
        }
    }
    public static boolean wrench(ItemStack item){return item.is(AllItems.WRENCH.get());}
    private static void give(Player player,ItemStack stack){if(!player.addItem(stack))player.drop(stack,false);}
    public static InteractionResult block(BlockState state,UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        if(context.getLevel().isClientSide)return InteractionResult.SUCCESS;
        if(!(context.getLevel() instanceof ServerLevel level))return InteractionResult.PASS;
        var be=level.getBlockEntity(context.getClickedPos());
        if(be instanceof BeePortEntity port){
            port.claim(player);if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(port.owner(),player.getUUID()))return InteractionResult.FAIL;
            if(!port.prepareRecovery()){player.displayClientMessage(Component.translatable("create_battle_creatures.message.recovery.wait"),true);return InteractionResult.FAIL;}
        }else if(be instanceof ReconStationEntity station){
            station.claim(player);if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID()))return InteractionResult.FAIL;
            station.prepareRecovery();
        }else return InteractionResult.PASS;
        var data=be.saveWithoutMetadata(level.registryAccess());
        data.putString("id",BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString());
        var item=new ItemStack(state.getBlock());item.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(data));
        if(be instanceof BeePortEntity port){port.recovering=true;if(port.network!=null){var binding=new net.minecraft.nbt.CompoundTag();binding.putUUID("BattleStation",port.network);binding.putString("BattleDimension",level.dimension().location().toString());binding.putString("BattleAddress",port.network.toString().substring(0,8));item.set(DataComponents.CUSTOM_DATA,CustomData.of(binding));}}
        if(be instanceof ReconStationEntity station)station.recovering=true;
        level.removeBlock(context.getClickedPos(),false);give(player,item);return InteractionResult.CONSUME;
    }
    @SubscribeEvent public void entity(PlayerInteractEvent.EntityInteract event){
        var player=event.getEntity();if(!player.isShiftKeyDown()||!wrench(player.getItemInHand(event.getHand())))return;
        var target=event.getTarget();if(!(target instanceof MechanicalBee)&&!(target instanceof ReconBat))return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(!(player.level() instanceof ServerLevel level))return;
        if(target instanceof MechanicalBee bee){if(!bee.ownedBy(player)||!bee.isAlive())return;net.jucent.createbattlecreatures.field.FieldService.detached(bee);give(player,bee.recoverItem());}
        else if(target instanceof ReconBat bat&&net.jucent.createbattlecreatures.field.FieldService.linked(bat)&&BeeRules.mayOperate(net.jucent.createbattlecreatures.field.FieldService.link(bat).getUUID("Owner"),player.getUUID())){var item=net.jucent.createbattlecreatures.field.FieldService.snapshot(bat);net.jucent.createbattlecreatures.field.FieldService.detached(bat);bat.discard();give(player,item);}
        else if(target instanceof ReconBat bat&&level.hasChunkAt(bat.stationPos)&&level.getBlockEntity(bat.stationPos) instanceof ReconStationEntity station&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID())&&station.ownsVisual(bat)){var item=station.takeScout(bat.slot);if(!item.isEmpty()){bat.discard();give(player,item);}}
    }
}
