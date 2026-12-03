package net.jucent.createbattlecreatures.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import net.createmod.catnip.gui.element.ScreenElement;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import com.simibubi.create.content.trains.station.NoShadowFontWrapper;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

public final class CreateUiControls {
    public static final int NAME_COLOR=0xe4dfce;
    private CreateUiControls() {}
    public static int nameX(int panelWidth,int textWidth,int fieldWidth) {
        return panelWidth/2-(Math.min(textWidth,fieldWidth)+10)/2;
    }
    public static EditBox nameField(Font font,int left,int top,int panelWidth,int maxLength,String value) {
        var field=new EditBox(new NoShadowFontWrapper(font),left+10,top+4,panelWidth-20,10,Component.empty());
        field.setBordered(false);field.setTextColor(NAME_COLOR);field.setMaxLength(maxLength);field.setValue(value);
        field.setResponder(text->field.setX(left+nameX(panelWidth,font.width(text),field.getWidth())));
        field.setX(left+nameX(panelWidth,font.width(field.getValue()),field.getWidth()));
        field.setVisible(false);field.setFocused(false);return field;
    }
    public static int name(GuiGraphics graphics,Font font,String text,int left,int top,int panelWidth,int fieldWidth) {
        return name(graphics,font,text,left,top,panelWidth,fieldWidth,AllGuiTextures.FROGPORT_EDIT_NAME);
    }
    public static int name(GuiGraphics graphics,Font font,String text,int left,int top,int panelWidth,int fieldWidth,ScreenElement editor) {
        int x=left+nameX(panelWidth,font.width(text),fieldWidth);
        graphics.drawString(font,text,x,top+4,NAME_COLOR,false);
        int pencil=x+font.width(text)+5;
        editor.render(graphics,pencil,top+1);
        return pencil;
    }
    public static IconButton button(int x,int y,ScreenElement icon,String title,Runnable action) {
        return button(x,y,icon,action,Component.literal(title));
    }
    public static IconButton button(int x,int y,ScreenElement icon,Runnable action,Component... lines) {
        var button=new IconButton(x,y,icon);setTooltip(button,lines);button.withCallback(action);return button;
    }
    public static void setTooltip(IconButton button,Component... lines) {
        var tooltip=button.getToolTip();tooltip.clear();tooltip.addAll(List.of(lines));
    }
    public static IconButton latched(int x,int y,ScreenElement icon,String title,Runnable action,BooleanSupplier selected) {
        var button=new IconButton(x,y,icon) {
            @Override protected void drawBg(GuiGraphics graphics,AllGuiTextures texture) {
                if(active&&(selected.getAsBoolean()||texture==AllGuiTextures.BUTTON_DOWN)){
                    super.drawBg(graphics,AllGuiTextures.BUTTON);
                    int x=getX(),y=getY(),light=texture==AllGuiTextures.BUTTON_HOVER?0xffffffff:0xffe2e2e2;
                    graphics.fill(x,y,x+17,y+1,0xff000000);graphics.fill(x,y,x+1,y+17,0xff000000);
                    graphics.fill(x+1,y+17,x+18,y+18,light);graphics.fill(x+17,y+1,x+18,y+18,light);
                    graphics.fill(x+17,y,x+18,y+1,0xff747474);graphics.fill(x,y+17,x+1,y+18,0xff747474);
                }else super.drawBg(graphics,texture);
            }
        };
        button.setToolTip(Component.literal(title));button.withCallback(action);return button;
    }
    public static ScrollInput selection(int x,int y,int width,int height,List<? extends Component> options,String title) {
        return new SelectionScrollInput(x,y,width,height).forOptions(options).titled(Component.literal(title));
    }
    public static void options(ScrollInput input,List<? extends Component> options) {
        int state=input.getState();input.setState(0);
        ((SelectionScrollInput)input).forOptions(options);
        input.setState(Math.min(state,Math.max(0,options.size()-1)));
    }
    public static boolean tooltip(GuiGraphics graphics,Font font,List<IconButton> buttons,int mx,int my) {
        for(var button:buttons)if(button.visible&&button.isHovered()&&!button.getToolTip().isEmpty()) {
            graphics.renderTooltip(font,button.getToolTip(),Optional.empty(),mx,my);return true;
        }
        return false;
    }
}
