package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.transport.TransportMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

public final class TransportScreen extends AbstractContainerScreen<TransportMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("create_battle_creatures:textures/gui/transport.png");
    private IconButton confirm;
    public TransportScreen(TransportMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=217;imageHeight=213;}
    public java.util.List<Rect2i> previewAreas(){return java.util.List.of(new Rect2i(leftPos+217,topPos+41,76,64));}
    @Override protected void init(){super.init();confirm=addRenderableWidget(CreateUiControls.button(leftPos+185,topPos+73,AllIcons.I_CONFIRM,Component.translatable("gui.done").getString(),this::onClose));}
    @Override protected void renderLabels(GuiGraphics graphics,int x,int y){}
    @Override public void renderBackground(GuiGraphics graphics,int x,int y,float partial){renderBg(graphics,partial,x,y);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.blit(TEXTURE,leftPos,topPos,0f,99f,217,97,243,196);
        AllGuiTextures.PLAYER_INVENTORY.render(g,leftPos+17,topPos+105);
        g.drawString(font,playerInventoryTitle,leftPos+25,topPos+111,0x404040,false);
        var heading=Component.translatable("block.create_battle_creatures.transport_station");
        g.drawString(font,heading,leftPos+(imageWidth-font.width(heading))/2,topPos+4,0x3d3c48,false);
        var status=Component.translatable("gui.create_battle_creatures.transport."+switch(menu.mode()){case 0->"collecting";case 1->"network_unbound";case 2->"battle_collecting";default->"network_wait";});
        g.drawString(font,font.plainSubstrByWidth(status.getString(),154),leftPos+25,topPos+78,0x404040,false);
        var preview=GuiGameElement.of(new ItemStack(BionicTechMod.TRANSPORT.get()));preview.at(leftPos+223,topPos+41,-200);preview.scale(4).render(g);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){g.fill(0,0,width,height,0x66000000);super.render(g,mx,my,partial);renderTooltip(g,mx,my);CreateUiControls.tooltip(g,font,java.util.List.of(confirm),mx,my);}
}
