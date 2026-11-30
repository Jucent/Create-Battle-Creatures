package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class NameEditButton extends AbstractWidget {
    private boolean held;private final Runnable edit;
    NameEditButton(Runnable edit){super(0,0,13,13,Component.translatable("create_battle_creatures.ui.edit_name"));this.edit=edit;}
    @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial){String state=held?"edit-pressed":isHovered()?"edit-hover":"edit";g.blit(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/field/"+state+".png"),getX(),getY(),0,0,13,13,13,13);}
    @Override public boolean mouseClicked(double mx,double my,int button){if(button!=0||!active||!visible||!isMouseOver(mx,my))return false;held=true;return true;}
    @Override public boolean mouseReleased(double mx,double my,int button){if(button!=0||!held)return false;held=false;if(active&&visible&&isMouseOver(mx,my)){playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());edit.run();}return true;}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(isFocused()&&(key==257||key==32)){edit.run();return true;}return false;}
    @Override protected void updateWidgetNarration(NarrationElementOutput output){defaultButtonNarrationText(output);}
}
