package net.jucent.createbattlecreatures.field;

import java.util.List;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

public final class ToolboxCurios {
    private static final String BELT="belt";

    public static void register(){
        CuriosApi.registerCurio(BionicTechMod.FIELD_TOOLBOX_ITEM.get(),new ICurioItem(){
            @Override public boolean canEquip(SlotContext slot,ItemStack stack){return BELT.equals(slot.identifier());}
            @Override public void curioTick(SlotContext slot,ItemStack stack){
                if(BELT.equals(slot.identifier())&&!slot.cosmetic()&&slot.entity() instanceof ServerPlayer player)
                    stack.getItem().inventoryTick(stack,player.level(),player,-1,false);
            }
        });
    }

    static List<ItemStack> worn(ServerPlayer player){
        return CuriosApi.getCuriosInventory(player).map(handler->handler.findCurios(BELT).stream()
            .filter(result->result.stack().is(BionicTechMod.FIELD_TOOLBOX_ITEM.get()))
            .filter(result->BELT.equals(result.slotContext().identifier())&&!result.slotContext().cosmetic()).map(SlotResult::stack).toList()).orElseGet(List::of);
    }
}
