package net.jucent.createbattlecreatures.transport;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.*;

public final class TransportMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    public final TransportStation station;
    private final ContainerData mode;
    public TransportMenu(int id,Inventory inventory,RegistryFriendlyByteBuf data){this(id,inventory,data.readBlockPos(),null);}
    public TransportMenu(int id,Inventory playerInventory,BlockPos position,TransportStation station){
        super(BionicTechMod.TRANSPORT_MENU.get(),id);pos=position;this.station=station;
        IItemHandler buffer=station==null?new ItemStackHandler(18){@Override public boolean isItemValid(int slot,ItemStack stack){return CollectionInventory.accepts(stack);}}:station.inventory;
        for(int row=0;row<2;row++)for(int col=0;col<9;col++)addSlot(new SlotItemHandler(buffer,row*9+col,25+col*18,24+row*18));
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(playerInventory,col+row*9+9,25+col*18,123+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(playerInventory,col,25+col*18,181));
        mode=station==null?new SimpleContainerData(1):new ContainerData(){public int get(int index){return station.localMode()?0:station.network==null?1:station.paused()?3:2;}public void set(int index,int value){}public int getCount(){return 1;}};addDataSlots(mode);
    }
    public boolean paused(){return mode.get(0)==1||mode.get(0)==3;}
    public int mode(){return mode.get(0);}
    @Override public boolean stillValid(Player player){return station==null||!station.isRemoved()&&station.permitted(player)&&player.distanceToSqr(pos.getCenter())<64;}
    @Override public ItemStack quickMoveStack(Player player,int index){if(!stillValid(player)||index<0||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);var item=slot.getItem();var copy=item.copy();if(item.isEmpty()||!moveItemStackTo(item,index<18?18:0,index<18?slots.size():18,index<18))return ItemStack.EMPTY;if(item.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,item);return copy;}
}
