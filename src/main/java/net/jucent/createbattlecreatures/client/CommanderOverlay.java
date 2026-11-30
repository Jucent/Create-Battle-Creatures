package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.field.FieldPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class CommanderOverlay {
    private static float openness,previousOpenness;
    private static Notes cachedNotes;
    private record Notes(int mode,int width,Language language,java.util.List<FormattedCharSequence> description,java.util.List<FormattedCharSequence> use){}

    private static int slot(Minecraft mc){
        var player=mc.player;
        if(player==null||!player.isAlive()||player.isSpectator()||mc.options.hideGui||mc.screen!=null
            ||mc.getOverlay()!=null||!mc.isWindowActive()||!mc.mouseHandler.isMouseGrabbed())return -1;
        return CommanderControls.heldSlot(player);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(slot(Minecraft.getInstance())<0){previousOpenness=openness=0;return;}
        previousOpenness=openness;
        openness=Mth.approach(openness,selecting()?1:0,.2f);
    }

    private static boolean selecting(){return Screen.hasAltDown()&&!Screen.hasShiftDown();}

    @SubscribeEvent public static void draw(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();
        int slot=slot(mc);
        if(slot<0)return;
        float progress=Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false),previousOpenness,openness);
        if(progress<=0)return;
        float fade=progress*progress*(3-2*progress);
        float notes=Mth.clamp((progress-.2f)/.8f,0,1);
        var data=ClientRegistration.commanderTag(mc.player.getInventory().getItem(slot));
        int first=0, selected=FieldPackets.commandMode(data);
        var gui=event.getGuiGraphics();
        int count=EquipmentScreen.ICONS.length-first;
        int spacing=Math.min(50,Math.max(18,(gui.guiWidth()-38)/count));
        int width=count*spacing+30, x=(gui.guiWidth()-width)/2;
        int panelHeight=52;
        int bottom=mc.player.isCreative()?29:66;
        int y=gui.guiHeight()-bottom-panelHeight-33+Math.round((1-fade)*22);
        int panelY=y+33+Math.round((1-notes)*12);
        var background=AllGuiTextures.HUD_BACKGROUND;
        RenderSystem.enableBlend();
        try{
            RenderSystem.setShaderColor(1,1,1,.875f*fade);
            gui.blit(background.location,x,y,background.getStartX(),background.getStartY(),width,30,background.getWidth(),background.getHeight());
            if(notes>0){
                RenderSystem.setShaderColor(.7f,.7f,.8f,notes);
                gui.blit(background.location,x,panelY,background.getStartX(),background.getStartY(),width,panelHeight,background.getWidth(),background.getHeight());
            }
            for(int mode=first;mode<EquipmentScreen.ICONS.length;mode++){
                int center=x+15+(mode-first)*spacing+spacing/2;
                int top=y+(mode==selected?2:7);
                var icon=EquipmentScreen.ICONS[mode];
                RenderSystem.setShaderColor(.15f,.15f,.25f,.85f*fade);
                icon.render(gui,center-7,top+1);
                float brightness=mode==selected?1f:.52f;
                RenderSystem.setShaderColor(brightness,brightness,brightness,fade);
                icon.render(gui,center-8,top);
            }
        }finally{
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.disableBlend();
        }
        int center=x+15+(selected-first)*spacing+spacing/2;
        var label=FieldPackets.commandModeLabel(selected);
        int labelCenter=Mth.clamp(center,mc.font.width(label)/2+2,gui.guiWidth()-mc.font.width(label)/2-2);
        if(fade>=.025f){
            gui.drawCenteredString(mc.font,label,labelCenter,y+20,textColor(0xFFFFFF,fade));
            gui.drawCenteredString(mc.font,Component.translatable("create_battle_creatures.commander.overlay_hint"),gui.guiWidth()/2,y-12,textColor(0xDDDDDD,fade));
        }
        if(notes>=.025f){
            var language=Language.getInstance();
            if(cachedNotes==null||cachedNotes.mode()!=selected||cachedNotes.width()!=width||cachedNotes.language()!=language){
                cachedNotes=new Notes(selected,width,language,mc.font.split(FieldPackets.commandModeDescription(selected),width-12),
                    mc.font.split(Component.translatable("create_battle_creatures.commander.overlay_use"),width-12));
            }
            int lineY=panelY+6;
            for(var line:cachedNotes.description()){
                gui.drawString(mc.font,line,x+6,lineY,textColor(0xEEEEEE,notes),false);lineY+=10;
            }
            for(var line:cachedNotes.use()){
                gui.drawString(mc.font,line,x+6,lineY,textColor(0xCCDCFF,notes),false);lineY+=10;
            }
        }
    }

    private static int textColor(int rgb,float alpha){return (Math.round(alpha*255)<<24)|rgb;}
}
