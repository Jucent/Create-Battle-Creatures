package net.jucent.createbattlecreatures.transport;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.*;
import java.util.Objects;

public final class AllayCargoMenu extends AbstractContainerMenu {
    public final int capacity,rows;
    private final MechanicalAllay allay;
    public AllayCargoMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buf){this(id,inventory,buf.readInt(),buf.readVarInt());}
    private AllayCargoMenu(int id,Inventory inventory,int entityId,int count){this(id,inventory,inventory.player.level().getEntity(entityId) instanceof MechanicalAllay a?a:null,count);}
    public AllayCargoMenu(int id,Inventory inventory,MechanicalAllay allay){this(id,inventory,allay,allay.capacity());}
    private AllayCargoMenu(int id,Inventory inventory,MechanicalAllay allay,int count){
        super(BionicTechMod.ALLAY_CARGO_MENU.get(),id);this.allay=allay;capacity=Math.max(1,Math.min(54,count));rows=(capacity+8)/9;
        var handler=inventory.player.level().isClientSide?new ItemStackHandler(capacity):allay.cargo;
        for(int i=0;i<capacity;i++)addSlot(new SlotItemHandler(handler,i,8+i%9*18,18+i/9*18));
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,8+col*18,rows*18+31+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,rows*18+89));
        if(allay!=null&&!inventory.player.level().isClientSide)allay.cargoOpen=true;
    }
    @Override public boolean stillValid(Player player){return allay!=null&&allay.isAlive()&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(allay.owner,player.getUUID())&&player.distanceToSqr(allay)<64;}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(!stillValid(player)||index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);var item=slot.getItem();var copy=item.copy();if(item.isEmpty()||!moveItemStackTo(item,index<capacity?capacity:0,index<capacity?slots.size():capacity,index<capacity))return ItemStack.EMPTY;
        if(item.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,item);return copy;
    }
    @Override public void removed(Player player){super.removed(player);if(allay!=null&&!player.level().isClientSide)allay.cargoOpen=false;}
}
