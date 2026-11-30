package net.jucent.createbattlecreatures.transport;

import com.simibubi.create.content.logistics.box.PackageItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.*;

public final class CollectionInventory {
    private CollectionInventory(){}
    public static boolean accepts(ItemStack item){return !item.isEmpty()&&!(item.getItem() instanceof PackageItem);}
    public static ItemStack deposit(ItemStack item,IItemHandler bottom,IItemHandler buffer,boolean simulate){
        var remaining=item.copy();if(bottom!=null)remaining=ItemHandlerHelper.insertItemStacked(bottom,remaining,simulate);
        return buffer==null||buffer==bottom||remaining.isEmpty()?remaining:ItemHandlerHelper.insertItemStacked(buffer,remaining,simulate);
    }
    public static boolean flush(IItemHandlerModifiable source,IItemHandler bottom){return flush(source,bottom,null);}
    public static boolean flush(IItemHandlerModifiable source,IItemHandler bottom,IItemHandler buffer){
        boolean changed=false;if(source==bottom||source==buffer)return false;
        for(int i=0;i<source.getSlots();i++){var item=source.getStackInSlot(i);if(item.isEmpty())continue;var remaining=deposit(item,bottom,buffer,false);if(remaining.getCount()!=item.getCount()){source.setStackInSlot(i,remaining);changed=true;}}
        return changed;
    }
}
