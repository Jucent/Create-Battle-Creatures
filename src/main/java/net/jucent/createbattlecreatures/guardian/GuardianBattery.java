package net.jucent.createbattlecreatures.guardian;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;

public final class GuardianBattery {
    public static ItemStack finish(SimpleContainer cargo,int slot,SimpleContainer spent,ItemStack empty){
        if(cargo.removeItem(slot,1).isEmpty())return ItemStack.EMPTY;
        return spent.addItem(empty);
    }
    public static void returnEmpties(SimpleContainer cargo,SimpleContainer destination,Item empty){
        for(int i=0;i<cargo.getContainerSize();i++)if(!cargo.getItem(i).isEmpty()&&(empty==null||cargo.getItem(i).is(empty))){
            var stack=cargo.getItem(i);int before=stack.getCount();var rest=destination.addItem(stack.copy());cargo.removeItem(i,before-rest.getCount());
        }
    }
    public static void returnEmpties(SimpleContainer buffer,SimpleContainer destination){returnEmpties(buffer,destination,null);}
}
