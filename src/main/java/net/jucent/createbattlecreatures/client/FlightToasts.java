package net.jucent.createbattlecreatures.client;

import java.util.EnumMap;
import net.jucent.createbattlecreatures.field.FlightNotice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class FlightToasts {
    private static final ResourceLocation BACKGROUND=ResourceLocation.withDefaultNamespace("toast/advancement");
    private static final EnumMap<FlightNotice.Machine,ItemStack> icons=new EnumMap<>(FlightNotice.Machine.class);

    public static void receive(FlightNotice notice){
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        var toasts=mc.getToasts();
        var toast=toasts.getToast(FlightToast.class,notice.phase());
        if(notice.units().isEmpty()&&(toast==null||toast.level!=mc.level))return;
        if(toast==null||toast.level!=mc.level){toast=new FlightToast(mc.level,notice.phase());toasts.addToast(toast);}
        toast.merge(notice);
    }

    private static final class FlightToast implements Toast {
        final ClientLevel level;
        final FlightNotice.Phase phase;
        final EnumMap<FlightNotice.Machine,Integer> counts=new EnumMap<>(FlightNotice.Machine.class);
        final Component title;
        long due,changedAt;
        boolean changed=true;

        FlightToast(ClientLevel level,FlightNotice.Phase phase){
            this.level=level;this.phase=phase;
            title=Component.translatable("create_battle_creatures.toast."+switch(phase){case DEPLOYED->"deployed";case RETURNING,TOOLBOX_RETURNING->"returning";case RETURNED->"returned";case RESUPPLY_RETURNING->"resupply";case DAMAGE_RETURNING->"damaged";case REPAIRED->"repaired";});
        }
        void merge(FlightNotice notice){
            if(phase==FlightNotice.Phase.TOOLBOX_RETURNING||phase==FlightNotice.Phase.RETURNING){counts.clear();due=0;}
            for(var u:notice.units())counts.merge(u.machine(),u.count(),Integer::sum);
            if(notice.etaTicks()>0)due=Math.max(due,level.getGameTime()+notice.etaTicks());
            changed=true;
        }
        @Override public Object getToken(){return phase;}
        @Override public int width(){return 160;}
        @Override public int height(){return 32;}
        @Override public Visibility render(GuiGraphics g,ToastComponent toast,long elapsed){
            if(level!=toast.getMinecraft().level||counts.isEmpty())return Visibility.HIDE;
            long remaining=Math.max(0,due-level.getGameTime());
            boolean reason=phase==FlightNotice.Phase.RESUPPLY_RETURNING||phase==FlightNotice.Phase.DAMAGE_RETURNING;
            if(changed||remaining>0&&!reason){changedAt=elapsed;changed=false;}
            int total=counts.values().stream().mapToInt(Integer::intValue).sum();
            var detail=remaining>0?Component.translatable("create_battle_creatures.toast.eta",total,(remaining+19)/20):
                Component.translatable(reason||phase==FlightNotice.Phase.RETURNING||phase==FlightNotice.Phase.TOOLBOX_RETURNING?"create_battle_creatures.toast.awaiting":"create_battle_creatures.toast.total",total);
            var font=toast.getMinecraft().font;
            int titleColor=phase==FlightNotice.Phase.REPAIRED?0xff55ff55:0xffffff00;
            int iconX=7,iconStep=counts.size()>4?11:15;
            g.blitSprite(BACKGROUND,0,0,width(),height());
            if(counts.size()==1){
                var icon=icons.computeIfAbsent(counts.keySet().iterator().next(),k->new ItemStack(k.item()));
                g.renderItem(icon,8,8);
                g.drawString(font,title,30,7,titleColor,false);g.drawString(font,detail,30,18,0xffffffff,false);
            }else{
                g.drawString(font,title,7,4,titleColor,false);
                for(var machine:counts.keySet()){
                    var icon=icons.computeIfAbsent(machine,k->new ItemStack(k.item()));
                    float scale=counts.size()>4?.625f:.8125f;
                    g.pose().pushPose();g.pose().translate(iconX,23-8*scale,0);g.pose().scale(scale,scale,1);g.renderItem(icon,0,0);g.pose().popPose();iconX+=iconStep;
                }
                int detailX=Math.max(iconX+1,width()-7-font.width(detail));
                g.drawString(font,font.plainSubstrByWidth(detail.getString(),width()-7-detailX),detailX,18,0xffffffff,false);
            }
            return elapsed-changedAt<4000*toast.getNotificationDisplayTimeMultiplier()?Visibility.SHOW:Visibility.HIDE;
        }
    }
}
