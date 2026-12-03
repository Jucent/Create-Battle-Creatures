package net.jucent.createbattlecreatures.combat;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
public final class ReconStationBlock extends Block implements EntityBlock,com.simibubi.create.content.equipment.wrench.IWrenchable {
    public ReconStationBlock(Properties p){super(p);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ReconStationEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){return type==BionicTechMod.RECON_STATION_TYPE.get()?(world,pos,state,be)->((ReconStationEntity)be).tick():null;}
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!(placer instanceof Player player) || !(level.getBlockEntity(pos) instanceof ReconStationEntity station)) return;
        station.claim(player);
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            if (stack.has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA)) station.restoreAtNewPosition();
            else ReconStationItem.restoreNetwork(server, station, player, stack);
            CombatService.register(server, station);
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !moving && level instanceof net.minecraft.server.level.ServerLevel server
                && level.getBlockEntity(pos) instanceof ReconStationEntity station) {
            BattleData.get(server).reconRemoved(station.id, station.networkGeneration());
            if (!station.recovering) { station.prepareRecovery(); station.dropScouts(); }
        }
        super.onRemove(state, level, pos, next, moving);
    }
    @Override public InteractionResult onSneakWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){return MachineRecovery.block(state,context);}
    @Override public InteractionResult onWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        return context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ReconStationEntity station?station.maintenance(player):InteractionResult.PASS;
    }
    public static boolean filterArea(BlockPos pos,BlockHitResult hit,boolean expanded){
        if(hit.getDirection().getAxis()!=Direction.Axis.Z)return false;
        var local=hit.getLocation().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(pos));
        double margin=expanded?.25:.15625;
        return Math.abs(local.x-.5)<=margin&&Math.abs(local.y-.4)<=margin;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof ReconStationEntity station){
            station.claim(player);
            if(filterArea(pos,hit,true)){
                if(filterArea(pos,hit,false)&&player.getMainHandItem().isEmpty()&&!station.bioFilter.isEmpty()&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID())){
                    var filter=station.bioFilter;station.bioFilter=ItemStack.EMPTY;
                    if(!player.addItem(filter))player.drop(filter,false);
                    station.setChanged();level.sendBlockUpdated(pos,state,state,3);
                }
            }else station.open(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(stack.getItem() instanceof net.jucent.createbattlecreatures.field.CommanderItem)return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(stack.is(BionicTechMod.BIO_FILTER.get())){if(!level.isClientSide&&level.getBlockEntity(pos) instanceof ReconStationEntity station){station.claim(player);if(net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID())&&station.bioFilter.isEmpty()){station.bioFilter=stack.copyWithCount(1);if(!player.getAbilities().instabuild)stack.shrink(1);station.setChanged();level.sendBlockUpdated(pos,state,state,3);}}return ItemInteractionResult.SUCCESS;}
        if(MachineRecovery.wrench(stack))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(stack.getItem() instanceof ReconBatItem||stack.getItem() instanceof net.jucent.createbattlecreatures.bee.BeePortItem)return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(stack.is(net.minecraft.world.item.Items.NAME_TAG)&&stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)){if(!level.isClientSide&&level.getBlockEntity(pos) instanceof ReconStationEntity station){station.claim(player);if(net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(station.owner,player.getUUID())){station.address=stack.getHoverName().getString().substring(0,Math.min(64,stack.getHoverName().getString().length()));station.setChanged();}}return ItemInteractionResult.SUCCESS;}return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
