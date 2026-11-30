package net.jucent.createbattlecreatures.client;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.SpawnEggItem;
import java.util.List;

@JeiPlugin
public final class BionicJeiPlugin implements IModPlugin {
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.parse("create_battle_creatures:ghost_reference");}
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration){
        registration.addGuiContainerHandler(TransportScreen.class,new mezz.jei.api.gui.handlers.IGuiContainerHandler<TransportScreen>(){
            @Override public List<Rect2i> getGuiExtraAreas(TransportScreen screen){return screen.previewAreas();}
        });
        registration.addGhostIngredientHandler(ReconStationScreen.class,new IGhostIngredientHandler<ReconStationScreen>(){
            @Override public <I> List<Target<I>> getTargetsTyped(ReconStationScreen screen,ITypedIngredient<I> ingredient,boolean start){
                var item=ingredient.getItemStack();if(item.isEmpty())return List.of();
                var areas=screen.alarmAreas();var targets=new java.util.ArrayList<Target<I>>();
                for(int i=0;i<areas.size();i++){final int slot=i;targets.add(new Target<I>(){
                    @Override public Rect2i getArea(){return areas.get(slot);}
                    @Override public void accept(I ignored){screen.chooseAlarm(slot,item.get());}
                });}return targets;
            }
            @Override public void onComplete(){}
        });
        registration.addGhostIngredientHandler(BioFilterScreen.class,new IGhostIngredientHandler<BioFilterScreen>(){
            @Override public <I> List<Target<I>> getTargetsTyped(BioFilterScreen screen,ITypedIngredient<I> ingredient,boolean start){
                var item=ingredient.getItemStack();
                if(item.isEmpty()||!(item.get().getItem() instanceof SpawnEggItem))return List.of();
                return List.of(new Target<I>(){
                    @Override public Rect2i getArea(){return screen.referenceArea();}
                    @Override public void accept(I ignored){screen.chooseReference(item.get());}
                });
            }
            @Override public void onComplete(){}
        });
    }
}
