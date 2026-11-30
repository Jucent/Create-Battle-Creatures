package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.transport.AllayCargoMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class AllayCargoScreen extends AbstractContainerScreen<AllayCargoMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    public AllayCargoScreen(AllayCargoMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageHeight=114+menu.rows*18;inventoryLabelY=imageHeight-94;}
    @Override protected void renderBg(GuiGraphics graphics,float partial,int x,int y){
        graphics.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,menu.rows*18+17);
        graphics.blit(TEXTURE,leftPos,topPos+menu.rows*18+17,0,126,imageWidth,96);
        for(int slot=menu.capacity;slot<menu.rows*9;slot++){int sx=leftPos+7+slot%9*18,sy=topPos+17+slot/9*18;graphics.fill(sx,sy,sx+18,sy+18,0xffc6c6c6);}
    }
    @Override public void render(GuiGraphics graphics,int x,int y,float partial){super.render(graphics,x,y,partial);renderTooltip(graphics,x,y);}
}
