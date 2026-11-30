package net.jucent.createbattlecreatures.guardian;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class GuardianCargoMenu extends AbstractContainerMenu {
    private final SimpleContainer cargo;

    public GuardianCargoMenu(int id,Inventory inventory){this(id,inventory,new SimpleContainer(1));}
    public GuardianCargoMenu(int id,Inventory inventory,MechanicalBee guardian){this(id,inventory,guardian.cargo);}
    private GuardianCargoMenu(int id,Inventory inventory,SimpleContainer cargo){
        super(BionicTechMod.GUARDIAN_CARGO_MENU.get(),id);this.cargo=cargo;
        addSlot(new Slot(cargo,0,80,18){
            @Override public boolean mayPlace(ItemStack stack){return stack.is(BionicTechMod.REDSTONE_ENERGY_CELL.get());}
            @Override public int getMaxStackSize(ItemStack stack){return mayPlace(stack)?Math.min(stack.getMaxStackSize(),getMaxStackSize()):0;}
            @Override public int getMaxStackSize(){return GuardianRules.config.capacity();}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,8+col*18,49+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,107));
        cargo.startOpen(inventory.player);
    }
    @Override public boolean stillValid(Player player){return cargo.stillValid(player);}
    @Override public void removed(Player player){super.removed(player);cargo.stopOpen(player);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(!stillValid(player)||index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);var item=slot.getItem();var copy=item.copy();
        if(item.isEmpty()||!moveItemStackTo(item,index==0?1:0,index==0?slots.size():1,index==0))return ItemStack.EMPTY;
        if(item.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,item);return copy;
    }
}
