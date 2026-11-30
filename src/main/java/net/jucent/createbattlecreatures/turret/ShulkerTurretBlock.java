package net.jucent.createbattlecreatures.turret;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.BeePortItem;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import java.util.EnumMap;

public final class ShulkerTurretBlock extends Block implements EntityBlock,IWrenchable {
    public static final DirectionProperty FACING=BlockStateProperties.FACING;
    private static final EnumMap<Direction,VoxelShape> SHAPES=new EnumMap<>(Direction.class);
    static {for(var mount:Direction.values())SHAPES.put(mount,Shapes.or(
        Shapes.create(TurretFrame.bounds(mount,new AABB(0,0,0,1,5/16.0,1))),
        Shapes.create(TurretFrame.bounds(mount,new AABB(2/16.0,5/16.0,2/16.0,14/16.0,15/16.0,14/16.0))),
        Shapes.create(TurretFrame.bounds(mount,new AABB(0,15/16.0,0,1,18/16.0,1)))));}
    public ShulkerTurretBlock(Properties properties){super(properties);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.UP));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getClickedFace());}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return SHAPES.get(state.getValue(FACING));}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ShulkerTurret(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return type==BionicTechMod.SHULKER_TURRET_TYPE.get()?(l,p,s,be)->((ShulkerTurret)be).tick():null;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){
        if(level.getBlockEntity(pos) instanceof ShulkerTurret turret&&placer instanceof Player player){
            turret.owner=player.getUUID();
            var data=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
            turret.network=data.hasUUID("BattleStation")&&data.getString("BattleDimension").equals(level.dimension().location().toString())?data.getUUID("BattleStation"):null;
            turret.resetIdentity();turret.sync();
            if(!level.isClientSide)player.displayClientMessage(Component.translatable(turret.network==null?"turret.create_battle_creatures.placed":"turret.create_battle_creatures.connected"),true);
        }
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(stack.getItem() instanceof BeePortItem||net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(stack))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof ShulkerTurret turret)player.displayClientMessage(turret.status(),true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public InteractionResult onWrenched(BlockState state,UseOnContext context){
        if(context.getPlayer()==null)return InteractionResult.PASS;
        if(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ShulkerTurret turret&&!turret.mayOperate(context.getPlayer()))return InteractionResult.FAIL;
        if(!context.getLevel().isClientSide){
            var next=state.setValue(FACING,Direction.values()[(state.getValue(FACING).ordinal()+1)%Direction.values().length]);
            context.getLevel().setBlock(context.getClickedPos(),next,3);
            context.getLevel().invalidateCapabilities(context.getClickedPos());
            if(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ShulkerTurret turret)turret.resetAim();
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
    @Override public InteractionResult onSneakWrenched(BlockState state,UseOnContext context){
        if(context.getPlayer()==null)return InteractionResult.PASS;
        if(context.getLevel().isClientSide)return InteractionResult.SUCCESS;
        if(!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ShulkerTurret turret)||!turret.mayOperate(context.getPlayer()))return InteractionResult.FAIL;
        var stack=new ItemStack(this);
        var tag=turret.saveWithoutMetadata(context.getLevel().registryAccess());tag.putString("id",BionicTechMod.ID+":shulker_emplacement");
        stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.CustomData.of(tag));
        turret.writeFrequency(stack);turret.recovering=true;context.getLevel().removeBlock(context.getClickedPos(),false);
        if(!context.getPlayer().addItem(stack))context.getPlayer().drop(stack,false);
        return InteractionResult.CONSUME;
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock())&&level.getBlockEntity(pos) instanceof ShulkerTurret turret&&!turret.recovering&&!level.isClientSide)
            popResource(level,pos,turret.ammunition.getStackInSlot(0).copy());
        super.onRemove(state,level,pos,next,moving);
    }
}
