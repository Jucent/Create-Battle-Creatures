package net.jucent.createbattlecreatures.bee;

import com.simibubi.create.content.fluids.potion.PotionFluidHandler;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public final class BeePortBlock extends Block implements EntityBlock,com.simibubi.create.content.equipment.wrench.IWrenchable {
    private final boolean liquid;
    public boolean fluid(){return liquid;}
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING=HorizontalDirectionalBlock.FACING;
    public BeePortBlock(Properties p){this(p,false);}
    public BeePortBlock(Properties p,boolean fluid){super(p);liquid=fluid;registerDefaultState(stateDefinition.any().setValue(FACING,net.minecraft.core.Direction.NORTH));}
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.rotate(m.getRotation(s.getValue(FACING)));}
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s,BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context){return HomePortShape.get(s.getValue(FACING));}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new BeePortEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){return type==BionicTechMod.BEE_PORT_TYPE.get()?(level,pos,state,be)->((BeePortEntity)be).tick():null;}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack){if(entity instanceof Player player&&l.getBlockEntity(p) instanceof BeePortEntity be){be.claim(player);var data=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();be.network=data.hasUUID("BattleStation")&&data.getString("BattleDimension").equals(l.dimension().location().toString())?data.getUUID("BattleStation"):null;if(stack.has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA))be.restoreAtNewPosition();be.setChanged();if(!l.isClientSide)l.sendBlockUpdated(p,s,s,3);if(!l.isClientSide)player.displayClientMessage((be.network==null?Component.translatable("create_battle_creatures.message.port.unlinked"):Component.translatable("create_battle_creatures.message.port.linked",net.jucent.createbattlecreatures.DisplayNames.component(data.getString("BattleAddress")))),true);}}
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        if(net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(stack))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(stack.getItem() instanceof BeePortItem||stack.getItem() instanceof net.jucent.createbattlecreatures.combat.ReconStationItem)return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(player.isShiftKeyDown()&&stack.getItem() instanceof net.jucent.createbattlecreatures.field.CommanderItem)return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(stack.is(BionicTechMod.MECHANICAL_BEE.get()))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(!(l.getBlockEntity(p) instanceof BeePortEntity be))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;be.claim(player);if(!BeeRules.mayOperate(be.owner(),player.getUUID()))return ItemInteractionResult.FAIL;
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){if(!l.isClientSide&&l.getBlockEntity(p) instanceof BeePortEntity be){be.claim(player);if(BeeRules.mayOperate(be.owner(),player.getUUID())){if(player.isShiftKeyDown()){be.redstoneMode=!be.redstoneMode;be.setChanged();}player.displayClientMessage(Component.translatable("create_battle_creatures.message.port.status",be.redstoneMode?Component.translatable("create_battle_creatures.message.port.redstone"):Component.translatable("create_battle_creatures.message.port.intel"),be.network==null?Component.translatable("create_battle_creatures.message.network.unlinked"):Component.translatable("create_battle_creatures.message.network.linked"),be.displayDocked),true);}}return InteractionResult.sidedSuccess(l.isClientSide);}
    @Override public InteractionResult onWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        return context.getLevel().getBlockEntity(context.getClickedPos()) instanceof BeePortEntity port?port.maintenance(player):InteractionResult.PASS;
    }
    @Override public InteractionResult onSneakWrenched(BlockState state,net.minecraft.world.item.context.UseOnContext context){return net.jucent.createbattlecreatures.combat.MachineRecovery.block(state,context);}
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())&&l.getBlockEntity(p) instanceof BeePortEntity be&&!be.recovering){be.dropStored();Containers.dropContents(l,p,be.cargo);}super.onRemove(s,l,p,next,moving);}
}
