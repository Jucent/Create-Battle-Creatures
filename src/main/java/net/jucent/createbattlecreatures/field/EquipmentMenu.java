package net.jucent.createbattlecreatures.field;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class EquipmentMenu extends AbstractContainerMenu {
    static final int PLACED=-1,WORN=-2;
    public final boolean commander;public boolean formation;
    public final int sourceSlot,gesture;public final BlockPos pos;public final FieldToolbox.BoxEntity box;
    public final UUID identity;public final Player player;private long lastSync;private SimpleContainer supply;private boolean loadingSupply;private final ItemStack[] supplyBaseline=new ItemStack[12];
    private CompoundTag lastView;
    public EquipmentMenu(int id,Inventory inv,RegistryFriendlyByteBuf b){this(id,inv,b.readBoolean(),b.readInt(),b.readBlockPos(),b.readUUID(),b.readBoolean(),b.readVarInt());}
    public EquipmentMenu(int id,Inventory inv,boolean commander,int sourceSlot,BlockPos pos,UUID identity,boolean formation,int gesture){
        super(BionicTechMod.EQUIPMENT_MENU.get(),id);this.player=inv.player;this.commander=commander;this.sourceSlot=sourceSlot;this.pos=pos;this.identity=identity;this.formation=formation;
        this.gesture=gesture;
        box=sourceSlot==PLACED&&inv.player.level().getBlockEntity(pos) instanceof FieldToolbox.BoxEntity b?b:null;
        if(!commander){
            supply=new SimpleContainer(12){
                @Override public void setChanged(){super.setChanged();if(loadingSupply)return;var s=source();if(s!=null){for(int i=0;i<12;i++)if(supplyBaseline[i]==null||!ItemStack.matches(getItem(i),supplyBaseline[i])){s.data().supply(i,getItem(i));supplyBaseline[i]=getItem(i).copy();}s.changed();}}
            };
            refreshSupply();
            for(int i=0;i<12;i++)addSlot(new Slot(supply,i,165+i%3*18,21+i/3*18){@Override public boolean isActive(){return !EquipmentMenu.this.formation;}@Override public boolean mayPlace(ItemStack s){return FieldService.supply(s);}});
            for(int row=0;row<4;row++)for(int col=0;col<9;col++){int index=row==3?col:9+row*9+col;addSlot(new Slot(inv,index,37+col*18,inventorySlotY(false,row)){@Override public boolean isActive(){return true;}@Override public boolean mayPickup(Player p){return index!=sourceSlot;}@Override public boolean mayPlace(ItemStack s){return index!=sourceSlot;}});}
        }
    }
    public ItemStack controller(){return sourceSlot>=0?player.getInventory().getItem(sourceSlot):sourceSlot==WORN&&player instanceof ServerPlayer server?FieldService.wornBox(server,identity):ItemStack.EMPTY;}
    public static int inventorySlotY(boolean formation,int row){return (formation?121:166)+(row==3?76:18+row*18);}
    public void layoutInventory(){if(commander)return;for(int i=12;i<slots.size();i++){var old=slots.get(i);int j=i-12,row=j/9,index=old.getContainerSlot();var replacement=new Slot(old.container,index,(formation?29:37)+j%9*18,inventorySlotY(formation,row)){
        @Override public boolean mayPickup(Player p){return index!=sourceSlot;}
        @Override public boolean mayPlace(ItemStack stack){return index!=sourceSlot;}
    };replacement.index=i;slots.set(i,replacement);}}
    public FieldService.Source source(){
        if(player.level().isClientSide)return null;
        if(commander){var t=ToolboxData.data(controller());return t.hasUUID("Box")?FieldService.carriedBox((net.minecraft.server.level.ServerPlayer)player,t.getUUID("Box")):null;}
        if(sourceSlot==PLACED)return box!=null&&!box.isRemoved()?new FieldService.Source(box.data(),box.getBlockPos().getCenter(),player,box,null):null;
        var item=controller();return item.is(BionicTechMod.FIELD_TOOLBOX_ITEM.get())?new FieldService.Source(ToolboxData.of(item,player.registryAccess()),player.position(),player,null,item):null;
    }
    @Override public boolean stillValid(Player p){
        if(!p.isAlive())return false;if(sourceSlot==PLACED)return box!=null&&!box.isRemoved()&&box.permitted(p)&&p.distanceToSqr(pos.getCenter())<64;
        if(sourceSlot==WORN)return p.level().isClientSide||!controller().isEmpty();
        if(gesture!=0&&sourceSlot!=40&&sourceSlot!=p.getInventory().selected)return false;
        var item=controller();var t=ToolboxData.data(item);
        return commander?item.is(BionicTechMod.COMMANDER.get())&&t.hasUUID("Controller")&&identity.equals(t.getUUID("Controller")):item.is(BionicTechMod.FIELD_TOOLBOX_ITEM.get())&&ToolboxData.of(item,p.registryAccess()).id().equals(identity);
    }
    public CompoundTag view(){
        var t=new CompoundTag();t.putInt("Menu",containerId);t.putBoolean("Commander",commander);t.putBoolean("Formation",formation);var src=source();
        if(src!=null){var before=src.data().tag.copy();src.data().reconcile();if(!before.equals(src.data().tag))src.changed();var boxView=src.data().tag.copy();if(formation&&player instanceof ServerPlayer server)for(var n:boxView.getList("Members",Tag.TAG_COMPOUND))FieldService.memberFlightStatus(server,(CompoundTag)n);t.put("Box",boxView);t.putBoolean("Online",true);t.putString("SourceName",src.data().name());}
        if(!commander){t.putInt("TankCapacity",net.jucent.createbattlecreatures.bee.BeeRules.config.tankCapacity());t.putInt("CellCapacity",net.jucent.createbattlecreatures.guardian.GuardianRules.config.capacity());}
        if(commander){var c=ToolboxData.data(controller());t.putInt("Team",Math.max(0,Math.min(3,c.getInt("Team"))));t.putString("Name",controller().getHoverName().getString());if(src==null)t.putString("SourceName",c.getString("Source"));if(c.hasUUID("Network"))FieldPackets.networkView((ServerPlayer)player,c,t);}
        else {t.putString("Name",src==null?"Field Toolbox":src.data().name());t.putInt("Team",1);}
        return t;
    }
    public void sync(){sync(true);}
    private void sync(boolean force){
        if(!(player instanceof ServerPlayer p))return;
        var current=view();
        if(!force&&current.equals(lastView))return;
        lastView=current;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,new FieldPackets.View(current));
    }
    private void refreshSupply(){if(supply==null||player.level().isClientSide)return;var s=source();if(s==null)return;loadingSupply=true;try{for(int i=0;i<12;i++){var item=s.data().supply(i);supplyBaseline[i]=item.copy();supply.setItem(i,item);}}finally{loadingSupply=false;}}
    @Override public void broadcastChanges(){refreshSupply();super.broadcastChanges();if(!player.level().isClientSide&&player.level().getGameTime()-lastSync>=10){lastSync=player.level().getGameTime();sync(false);}}
    @Override public void clicked(int index,int button,ClickType type,Player p){if(!stillValid(p)||formation&&index>=0&&index<12||type==ClickType.SWAP&&button==sourceSlot||index>=0&&index<slots.size()&&slots.get(index).container==p.getInventory()&&slots.get(index).getContainerSlot()==sourceSlot)return;refreshSupply();super.clicked(index,button,type,p);}
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(commander||formation||!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.mayPickup(p)||!slot.hasItem())return ItemStack.EMPTY;var s=slot.getItem();var before=s.copy();
        if(index<12){if(!moveItemStackTo(s,12,slots.size(),true))return ItemStack.EMPTY;}
        else if(ToolboxData.size(s)!=null){var src=source();if(src==null||s.getCount()!=1||!src.data().insertFirst(s))return ItemStack.EMPTY;s.shrink(1);src.changed();}
        else if(!FieldService.supply(s)||!moveItemStackTo(s,0,12,false))return ItemStack.EMPTY;
        slot.setByPlayer(s.isEmpty()?ItemStack.EMPTY:s);sync();return before;
    }
    @Override public void removed(Player p){super.removed(p);if(p instanceof net.minecraft.server.level.ServerPlayer server){if(box!=null)box.opened(p,false);else if(!commander&&sourceSlot!=PLACED)ToolboxSounds.local(server,false);}}
}
