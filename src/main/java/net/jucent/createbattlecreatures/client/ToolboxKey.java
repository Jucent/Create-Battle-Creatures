package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.field.FieldPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class ToolboxKey {
    static final KeyMapping OPEN=new KeyMapping("key.create_battle_creatures.open_toolbox",KeyConflictContext.IN_GAME,
        KeyModifier.ALT,com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_G,"key.categories.create_battle_creatures");

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        boolean pressed=false;while(OPEN.consumeClick())pressed=true;
        if(pressed&&mc.player!=null&&mc.player.isAlive()&&!mc.player.isSpectator()&&mc.screen==null&&
            net.neoforged.fml.ModList.get().isLoaded("curios"))PacketDistributor.sendToServer(FieldPackets.OpenWornToolbox.INSTANCE);
    }
}
