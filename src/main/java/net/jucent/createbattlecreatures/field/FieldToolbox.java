package net.jucent.createbattlecreatures.field;

import com.mojang.serialization.MapCodec;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.MachineRecovery;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.phys.BlockHitResult;
import java.util.*;

public final class FieldToolbox extends BaseEntityBlock implements com.simibubi.create.content.equipment.wrench.IWrenchable {
    public static final MapCodec<FieldToolbox> CODEC=simpleCodec(FieldToolbox::new);
    public static final DirectionProperty FACING=HorizontalDirectionalBlock.FACING;
    public FieldToolbox(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return s.getValue(FACING).getAxis()==Direction.Axis.X?Block.box(3,0,1,13,10,15):Block.box(1,0,3,15,10,13);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new BoxEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return createTickerHelper(t,BionicTechMod.FIELD_TOOLBOX_TYPE.get(),BoxEntity::tick);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity by,ItemStack stack){if(l instanceof ServerLevel&&l.getBlockEntity(p) instanceof BoxEntity b){
        var data=by instanceof net.minecraft.server.level.ServerPlayer player?FieldService.normalizeCarried(player,stack):ToolboxData.of(stack,l.registryAccess());
        b.box=data.tag.copy();b.owner=by==null?null:by.getUUID();
        if(by instanceof Player player&&player.getAbilities().instabuild)b.data().separateCopy();else b.id();
        FieldService.loaded(b);b.changed();
    }}
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand h,BlockHitResult hit){
        if(h==InteractionHand.MAIN_HAND&&player.isShiftKeyDown()&&stack.isEmpty()&&player.getOffhandItem().isEmpty()){
            if(l.isClientSide)return ItemInteractionResult.SUCCESS;
            if(l.getBlockEntity(p) instanceof BoxEntity b&&b.permitted(player)&&player.getInventory().getFreeSlot()>=0){
                var item=b.item();b.recovered=true;
                if(l.removeBlock(p,false)){player.addItem(item);ToolboxSounds.world(l,p,false);}else b.recovered=false;
            }else if(l.getBlockEntity(p) instanceof BoxEntity b&&b.permitted(player))player.displayClientMessage(net.minecraft.network.chat.Component.translatable("create_battle_creatures.toolbox.no_space"),true);
            return ItemInteractionResult.CONSUME;
        }
        if(stack.getItem() instanceof CommanderItem||MachineRecovery.wrench(stack))return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult h){if(!l.isClientSide&&l.getBlockEntity(p) instanceof BoxEntity b&&b.permitted(player))FieldPackets.openBox(player,b);return InteractionResult.sidedSuccess(l.isClientSide);}
    @Override public InteractionResult onWrenched(BlockState s,UseOnContext c){return onSneakWrenched(s,c);}
    @Override public InteractionResult onSneakWrenched(BlockState s,UseOnContext c){var p=c.getPlayer();if(p==null)return InteractionResult.PASS;if(c.getLevel().isClientSide)return InteractionResult.SUCCESS;if(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof BoxEntity b&&b.permitted(p)){var item=b.item();b.recovered=true;c.getLevel().removeBlock(c.getClickedPos(),false);if(!p.addItem(item))p.drop(item,false);return InteractionResult.CONSUME;}return InteractionResult.FAIL;}
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState n,boolean moving){if(!s.is(n.getBlock())&&l.getBlockEntity(p) instanceof BoxEntity b&&!b.recovered&&!l.isClientSide)Block.popResource(l,p,b.item());super.onRemove(s,l,p,n,moving);}
    public static final class BoxItem extends BlockItem {
        public BoxItem(Block block,Properties p){super(block,p);}
        @Override public net.minecraft.network.chat.Component getName(ItemStack stack){var tag=ToolboxData.data(stack).getCompound("FieldBox");return tag.contains("Name")?net.jucent.createbattlecreatures.DisplayNames.component(tag.getString("Name")):super.getName(stack);}
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){if(!l.isClientSide)FieldPackets.openCarried(p,h);return InteractionResultHolder.sidedSuccess(p.getItemInHand(h),l.isClientSide);}
        @Override public void inventoryTick(ItemStack s,Level l,net.minecraft.world.entity.Entity e,int slot,boolean selected){
            if(!(l instanceof ServerLevel sl)||!(e instanceof net.minecraft.server.level.ServerPlayer p)||l.getGameTime()%20!=0)return;
            boolean upkeep=l.getGameTime()%100==0;
            var d=upkeep?FieldService.normalizeCarried(p,s):ToolboxData.of(s,p.registryAccess());
            if(!upkeep&&!d.tag.hasUUID("Id"))return;
            var result=FieldService.service(d,sl,upkeep);if(result.changed())d.write(s);
            for(var type:result.fullyRepaired())FlightNotice.repaired(p,type);
            if(result.repaired()&&p.containerMenu instanceof EquipmentMenu menu&&!menu.commander&&menu.stillValid(p)&&menu.controller()==s)ToolboxSounds.repaired(p);
            if(result.unloaded())ToolboxSounds.unloaded(p);
        }
    }
    public static final class BoxEntity extends BlockEntity {
        public CompoundTag box=new CompoundTag();public UUID owner;public boolean recovered;public float lid,previousLid;private final Set<UUID> viewers=new HashSet<>();
        public BoxEntity(BlockPos p,BlockState s){super(BionicTechMod.FIELD_TOOLBOX_TYPE.get(),p,s);}
        @Override public void onLoad(){super.onLoad();FieldService.loaded(this);}
        @Override public void setRemoved(){FieldService.removed(this);super.setRemoved();}
        @Override public void onChunkUnloaded(){FieldService.removed(this);super.onChunkUnloaded();}
        public UUID id(){return data().id();} public ToolboxData data(){return new ToolboxData(box,level.registryAccess());}
        public boolean permitted(Player p){return net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,p.getUUID());}
        public ItemStack item(){var s=new ItemStack(BionicTechMod.FIELD_TOOLBOX_ITEM.get());data().write(s);return s;}
        public void opened(Player p,boolean open){boolean was=viewers.isEmpty();if(open)viewers.add(p.getUUID());else viewers.remove(p.getUUID());if(was!=viewers.isEmpty()&&level!=null)ToolboxSounds.world(level,worldPosition,!viewers.isEmpty());changed();}
        public void changed(){setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
        public static void tick(Level l,BlockPos p,BlockState s,BoxEntity b){
            b.previousLid=b.lid;b.lid=net.minecraft.util.Mth.approach(b.lid,b.viewers.isEmpty()?0:1,.2f);
            if(l instanceof ServerLevel sl){if(l.getGameTime()%20==0){boolean was=!b.viewers.isEmpty();b.viewers.removeIf(id->{var player=sl.getPlayerByUUID(id);return player==null||!(player.containerMenu instanceof EquipmentMenu m)||m.box!=b;});if(was!=!b.viewers.isEmpty())b.changed();
                var result=FieldService.service(b.data(),sl,l.getGameTime()%100==0);if(result.changed())b.setChanged();
                for(var type:result.fullyRepaired())FlightNotice.repaired(sl,b.owner,type);
                if(result.repaired())for(var id:b.viewers)if(sl.getPlayerByUUID(id) instanceof net.minecraft.server.level.ServerPlayer player)ToolboxSounds.repaired(player);
                if(result.unloaded())ToolboxSounds.unloaded(sl,b.getBlockPos());
            }}
        }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r){super.saveAdditional(t,r);t.put("FieldBox",box);if(owner!=null)t.putUUID("Owner",owner);}
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r){super.loadAdditional(t,r);box=t.getCompound("FieldBox");owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;}
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){var t=new CompoundTag();t.putBoolean("Open",!viewers.isEmpty());return t;}
        @Override public void handleUpdateTag(CompoundTag t,HolderLookup.Provider r){viewers.clear();if(t.getBoolean("Open"))viewers.add(new UUID(0,1));}
        @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider r){handleUpdateTag(packet.getTag(),r);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
}
