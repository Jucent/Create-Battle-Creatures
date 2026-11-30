package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.UUID;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.jucent.createbattlecreatures.field.EquipmentMenu;
import net.jucent.createbattlecreatures.field.FieldPackets.CommanderInput;
import net.jucent.createbattlecreatures.field.FieldToolbox;
import net.jucent.createbattlecreatures.field.ToolboxData;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class CommanderControls {
    private static Press press;
    private static Hold hold;
    private static int sequence;

    private static final class Press {
        final int mouse,key,scan;
        final boolean shift;
        boolean handled;

        Press(int mouse,int key,int scan,int modifiers){this.mouse=mouse;this.key=key;this.scan=scan;shift=(modifiers&GLFW.GLFW_MOD_SHIFT)!=0;}
        boolean down(Minecraft mc){
            long window=mc.getWindow().getWindow();
            return mouse>=0?GLFW.glfwGetMouseButton(window,mouse)==GLFW.GLFW_PRESS:InputConstants.isKeyDown(window,key);
        }
    }

    private static final class Hold {
        final LocalPlayer player;
        final int slot,selected,id;
        final UUID identity;
        boolean requested;

        Hold(LocalPlayer player,int slot){
            this.player=player;this.slot=slot;selected=player.getInventory().selected;
            if(++sequence==0)++sequence;
            id=sequence;
            var data=ToolboxData.data(player.getInventory().getItem(slot));
            identity=data.hasUUID("Controller")?data.getUUID("Controller"):null;
        }

        boolean valid(Minecraft mc){
            if(mc.player!=player||!player.isAlive()||!mc.isWindowActive()||mc.getOverlay()!=null||player.getInventory().selected!=selected)return false;
            var stack=player.getInventory().getItem(slot);
            if(!stack.is(BionicTechMod.COMMANDER.get()))return false;
            var data=ToolboxData.data(stack);
            return identity==null||(data.hasUUID("Controller")&&identity.equals(data.getUUID("Controller")));
        }
    }

    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event){
        var mc=Minecraft.getInstance();
        if(!mc.options.keyUse.matchesMouse(event.getButton()))return;
        if(event.getAction()==GLFW.GLFW_PRESS&&mc.screen==null&&mc.mouseHandler.isMouseGrabbed())begin(new Press(event.getButton(),-1,-1,event.getModifiers()));
        else if(event.getAction()==GLFW.GLFW_RELEASE&&!(mc.screen instanceof EquipmentScreen screen&&screen.getMenu().gesture!=0))releaseOutsideWheel();
    }

    @SubscribeEvent public static void key(InputEvent.Key event){
        var mc=Minecraft.getInstance();
        if(!mc.options.keyUse.matches(event.getKey(),event.getScanCode()))return;
        if(event.getAction()==GLFW.GLFW_PRESS&&mc.screen==null&&mc.mouseHandler.isMouseGrabbed())begin(new Press(-1,event.getKey(),event.getScanCode(),event.getModifiers()));
        else if(event.getAction()==GLFW.GLFW_RELEASE)releaseOutsideWheel();
    }

    private static void begin(Press input){press=input;hold=null;}
    private static void clear(){press=null;hold=null;}
    private static void releaseOutsideWheel(){
        if(press==null||press.handled)clear();
    }

    @SubscribeEvent public static void use(InputEvent.InteractionKeyMappingTriggered event){
        var mc=Minecraft.getInstance();var p=mc.player;
        if(!event.isUseItem()||p==null||p.isSpectator()||!p.getItemInHand(event.getHand()).is(BionicTechMod.COMMANDER.get()))return;
        if(!mc.isWindowActive()||mc.getOverlay()!=null)clear();
        if(press!=null&&!press.handled){
            press.handled=true;
            if(!press.shift&&mc.hitResult instanceof BlockHitResult hit){
                var block=p.level().getBlockEntity(hit.getBlockPos());
                if(block instanceof FieldToolbox.BoxEntity||block instanceof ReconStationEntity)return;
            }
            int slot=event.getHand()==InteractionHand.OFF_HAND?40:p.getInventory().selected;
            if(press.shift)send(slot,CommanderInput.FORMATION,0);
            else send(slot,CommanderInput.EXECUTE,0);
        }
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof EquipmentScreen screen&&screen.getMenu().gesture!=0){
            if(!matches(mc,screen.getMenu())||!press.down(mc))screen.onClose();
            return;
        }
        if(press==null)return;
        if(mc.screen!=null||!mc.isWindowActive()||!press.down(mc)){clear();return;}
        if(hold==null)return;
        if(!hold.valid(mc)){hold=null;return;}
    }

    private static boolean matches(Minecraft mc,EquipmentMenu menu){
        return press!=null&&hold!=null&&hold.requested&&hold.id==menu.gesture&&hold.slot==menu.sourceSlot&&hold.valid(mc)
            &&(hold.identity==null||hold.identity.equals(menu.identity));
    }

    static boolean wheelVisible(EquipmentMenu menu){return matches(Minecraft.getInstance(),menu);}

    static boolean releaseMouse(EquipmentMenu menu,int button){
        if(press==null||press.mouse!=button)return false;
        return release(menu);
    }

    static boolean releaseKey(EquipmentMenu menu,int key,int scan){
        if(press==null||press.mouse>=0||press.key!=key||press.scan!=scan)return false;
        return release(menu);
    }

    private static boolean release(EquipmentMenu menu){
        boolean accepted=matches(Minecraft.getInstance(),menu);
        clear();
        return accepted;
    }

    static void cancelWheel(EquipmentMenu menu){if(hold!=null&&hold.id==menu.gesture)hold=null;}

    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event){
        var mc=Minecraft.getInstance();var p=mc.player;double delta=event.getScrollDeltaY();
        boolean team=Screen.hasShiftDown();
        if(p==null||!p.isAlive()||p.isSpectator()||mc.screen!=null||!mc.isWindowActive()||!mc.mouseHandler.isMouseGrabbed()||(!team&&!Screen.hasAltDown())||delta==0)return;
        int slot=heldSlot(p);
        if(slot<0)return;
        event.setCanceled(true);
        send(slot,team?(delta<0?CommanderInput.NEXT:CommanderInput.PREVIOUS):(delta<0?CommanderInput.MODE_NEXT:CommanderInput.MODE_PREVIOUS),0);
    }

    static int heldSlot(LocalPlayer p){
        if(p.getMainHandItem().is(BionicTechMod.COMMANDER.get()))return p.getInventory().selected;
        return p.getMainHandItem().isEmpty()&&p.getOffhandItem().is(BionicTechMod.COMMANDER.get())?40:-1;
    }

    private static void send(int slot,int operation,int gesture){PacketDistributor.sendToServer(new CommanderInput(slot,operation,gesture));}
}
