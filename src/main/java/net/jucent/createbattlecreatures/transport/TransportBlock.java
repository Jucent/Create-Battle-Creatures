package net.jucent.createbattlecreatures.transport;
import net.minecraft.network.chat.Component;

import net.minecraft.world.level.block.entity.*;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class TransportBlock extends Block implements EntityBlock,IWrenchable {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING=HorizontalDirectionalBlock.FACING;
    public TransportBlock(Properties properties){super(properties);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new TransportStation(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return type==BionicTechMod.TRANSPORT_TYPE.get()?(world,pos,s,be)->((TransportStation)be).tick():null;}
    @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context){return Block.box(0,0,0,16,16,16);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity entity,ItemStack stack){super.setPlacedBy(level,pos,state,entity,stack);if(entity instanceof Player player&&level.getBlockEntity(pos) instanceof TransportStation station){station.owner=player.getUUID();var binding=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
            station.network=binding.hasUUID("BattleStation")&&binding.getString("BattleDimension").equals(level.dimension().location().toString())?binding.getUUID("BattleStation"):null;
            station.setChanged();if(!level.isClientSide){level.sendBlockUpdated(pos,state,state,3);player.displayClientMessage((station.network==null?Component.translatable("create_battle_creatures.message.collector.unlinked"):Component.translatable("create_battle_creatures.message.collector.linked")),true);}}}
    public static boolean filterSide(Direction facing,Direction side){
        return side.getAxis().isHorizontal()&&side.getAxis()!=facing.getAxis();
    }
    public static boolean filterArea(BlockState state,BlockHitResult hit){
        Direction side=hit.getDirection();
        if(!filterSide(state.getValue(FACING),side))return false;
        var local=hit.getLocation().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(hit.getBlockPos()));
        double across=side.getAxis()==Direction.Axis.X?local.z:local.x;
        return Math.abs(local.y-.5)<=3/16.0&&Math.abs(across-.5)<=3/16.0;
    }
    private static void giveFilter(Player player,ItemStack filter){
        if(!filter.isEmpty()&&!player.addItem(filter))player.drop(filter,false);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack item,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(item.getItem() instanceof net.jucent.createbattlecreatures.bee.BeePortItem)return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(item.is(BionicTechMod.MECHANICAL_ALLAY.get()))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(level.getBlockEntity(pos) instanceof TransportStation station&&filterArea(state,hit)&&item.getItem() instanceof com.simibubi.create.content.logistics.filter.FilterItem){
            if(!station.permitted(player))return ItemInteractionResult.FAIL;
            if(!level.isClientSide){
                giveFilter(player,station.replaceFilter(item));
                if(!player.getAbilities().instabuild)item.shrink(1);
            }
            return ItemInteractionResult.SUCCESS;
        }
        if(net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(item))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level.getBlockEntity(pos) instanceof TransportStation station&&station.permitted(player)){
            if(!level.isClientSide){if(filterArea(state,hit)){if(!station.filter().isEmpty())giveFilter(player,station.replaceFilter(ItemStack.EMPTY));return InteractionResult.CONSUME;}
                if(player instanceof net.minecraft.server.level.ServerPlayer server)server.openMenu(station,buf->buf.writeBlockPos(pos));}
            return InteractionResult.sidedSuccess(level.isClientSide);
        }return InteractionResult.PASS;
    }
    @Override public InteractionResult onWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        return context.getLevel().getBlockEntity(context.getClickedPos()) instanceof TransportStation station?station.maintenance(player):InteractionResult.PASS;
    }
    @Override public InteractionResult onSneakWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        var level=context.getLevel();if(level.isClientSide)return InteractionResult.SUCCESS;
        if(!(level.getBlockEntity(context.getClickedPos()) instanceof TransportStation station)||!station.permitted(player))return InteractionResult.FAIL;
        station.prepareRecovery();
        var tag=station.saveWithoutMetadata(level.registryAccess());tag.putString("id",BionicTechMod.ID+":transport_station");
        var recovered=new ItemStack(this);recovered.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.CustomData.of(tag));
        if(station.network!=null){var binding=new net.minecraft.nbt.CompoundTag();binding.putUUID("BattleStation",station.network);binding.putString("BattleDimension",level.dimension().location().toString());binding.putString("BattleAddress",station.network.toString().substring(0,8));recovered.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(binding));}
        station.recovering=true;level.removeBlock(context.getClickedPos(),false);if(!player.addItem(recovered))player.drop(recovered,false);return InteractionResult.CONSUME;
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){if(!state.is(next.getBlock())&&level.getBlockEntity(pos) instanceof TransportStation station)station.destroy();super.onRemove(state,level,pos,next,moving);}
}
