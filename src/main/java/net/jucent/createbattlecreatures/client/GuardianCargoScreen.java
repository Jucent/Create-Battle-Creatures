package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.guardian.GuardianCargoMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class GuardianCargoScreen extends AbstractContainerScreen<GuardianCargoMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    public GuardianCargoScreen(GuardianCargoMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageHeight=132;inventoryLabelY=38;}
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        g.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,35);
        g.blit(TEXTURE,leftPos,topPos+35,0,126,imageWidth,96);
        g.fill(leftPos+7,topPos+17,leftPos+79,topPos+35,0xffc6c6c6);
        g.fill(leftPos+97,topPos+17,leftPos+169,topPos+35,0xffc6c6c6);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);renderTooltip(g,x,y);}
}
