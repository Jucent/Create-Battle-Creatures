package net.jucent.createbattlecreatures.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.widget.IconButton;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class ReconStationButton extends IconButton {
    boolean heldDown;
    private static final ResourceLocation ICONS=ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/recon_station_icons.png");
    ReconStationButton(int x,int y,int width,int height,int u,int v){
        super(x,y,width,height,(g,gx,gy)->g.blit(ICONS,gx,gy,(float)(u+1),(float)(v+1),width-2,height-2,234,238));
    }
    ReconStationButton(int x,int y,net.createmod.catnip.gui.element.ScreenElement icon){super(x,y,icon);}
    @Override protected void drawBg(GuiGraphics g,AllGuiTextures state){
        boolean down=heldDown||state==AllGuiTextures.BUTTON_DOWN,hover=state==AllGuiTextures.BUTTON_HOVER;
        if(getWidth()<18){hover|=down;down=false;}
        int face=down?0xffa5afe6:hover?0xff8892c9:0xff747474;
        int top=down?0xff616681:hover?0xffffffff:0xffe2e2e2;
        int left=down?0xff616681:hover?0xffafb6da:0xffe2e2e2;
        int edge=down?0xffccd3f7:hover?0xff444964:0xff000000;
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        g.fill(x,y,x+w,y+h,face);
        g.fill(x,y,x+w-1,y+1,top);g.fill(x,y+1,x+1,y+h-1,left);
        g.fill(x+1,y+h-1,x+w,y+h,edge);g.fill(x+w-1,y+1,x+w,y+h,edge);
        if(!active&&!heldDown)g.fill(x+1,y+1,x+w-1,y+h-1,0x77535353);
    }
}
