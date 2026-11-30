package net.jucent.createbattlecreatures.field;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

final class ToolboxSounds {
    private interface Output {void play(SoundEvent event,float volume,float pitch);}
    private static void play(boolean open,Output output){
        if(open)output.play(SoundEvents.IRON_DOOR_OPEN,.25f,1.25f);
        output.play(open?SoundEvents.CHEST_OPEN:SoundEvents.CHEST_CLOSE,.1f,1.15f);
        if(!open)output.play(SoundEvents.IRON_DOOR_CLOSE,.25f,1.25f);
    }
    static void local(ServerPlayer player,boolean open){play(open,(event,volume,pitch)->player.playNotifySound(event,SoundSource.BLOCKS,volume,pitch));}
    static void world(Level level,BlockPos pos,boolean open){play(open,(event,volume,pitch)->level.playSound(null,pos,event,SoundSource.BLOCKS,volume,pitch));}
    static void repaired(ServerPlayer player){player.playNotifySound(SoundEvents.VILLAGER_WORK_TOOLSMITH,SoundSource.BLOCKS,.65f,1);}
    static void unloaded(ServerPlayer player){player.playNotifySound(SoundEvents.BUNDLE_INSERT,SoundSource.BLOCKS,.6f,1);}
    static void unloaded(Level level,BlockPos pos){level.playSound(null,pos,SoundEvents.BUNDLE_INSERT,SoundSource.BLOCKS,.6f,1);}
}
