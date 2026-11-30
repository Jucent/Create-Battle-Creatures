package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.field.EquipmentMenu;
import net.jucent.createbattlecreatures.field.ToolboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import java.util.UUID;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class CommanderHandAnimation implements IClientItemExtensions {
    private static final CommanderPose MAIN=new CommanderPose(),OFF=new CommanderPose();
    private static Object world;
    private static UUID playerId;
    private static UUID identity(ItemStack stack){
        if(!stack.is(BionicTechMod.COMMANDER.get()))return null;
        var tag=ToolboxData.data(stack);return tag.hasUUID("Controller")?tag.getUUID("Controller"):null;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();var player=mc.player;
        if(mc.level!=world||player==null||!player.getUUID().equals(playerId)){
            MAIN.reset();OFF.reset();world=mc.level;playerId=player==null?null:player.getUUID();
        }
        if(player==null||mc.level==null)return;
        if(!player.isAlive()){MAIN.reset();OFF.reset();return;}
        if(mc.isPaused())return;
        EquipmentMenu menu=mc.screen instanceof EquipmentScreen&&player.containerMenu instanceof EquipmentMenu m&&m.commander?m:null;
        tickHand(MAIN,player.getMainHandItem(),player.getInventory().selected,menu);
        tickHand(OFF,player.getOffhandItem(),40,menu);
    }
    private static void tickHand(CommanderPose pose,ItemStack stack,int slot,EquipmentMenu menu){
        UUID id=identity(stack);
        pose.tick(id,slot,menu!=null&&menu.sourceSlot==slot&&menu.identity.equals(id));
    }
    @Override public boolean applyForgeHandTransform(PoseStack pose,LocalPlayer player,HumanoidArm arm,ItemStack stack,float partial,float equip,float swing){
        boolean main=arm==player.getMainArm();
        float progress=(main?MAIN:OFF).value(identity(stack),main?player.getInventory().selected:40,partial);
        int side=arm==HumanoidArm.RIGHT?1:-1;
        pose.translate(-side*.10f*progress,.24f*progress,-.12f*progress);
        pose.mulPose(Axis.YP.rotationDegrees(-18*side*progress));
        pose.mulPose(Axis.ZP.rotationDegrees(-12*side*progress));
        return false;
    }
}
