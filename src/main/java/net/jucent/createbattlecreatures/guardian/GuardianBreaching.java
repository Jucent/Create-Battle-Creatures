package net.jucent.createbattlecreatures.guardian;

import com.mojang.authlib.GameProfile;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

public final class GuardianBreaching {
    public static final TagKey<Block> PROTECTED=TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("create_battle_creatures","guardian_unbreakable"));
    public static boolean allowedShape(float hardness,boolean blockEntity,boolean fluid,boolean protectedBlock){return hardness>=0&&hardness<=GuardianRules.config.maxBlockHardness()&&!blockEntity&&!fluid&&!protectedBlock;}
    public static boolean breakBlock(ServerLevel level,MechanicalBee guardian,BlockPos pos,Direction face){
        if(!GuardianRules.config.blockBreaking()||guardian.owner()==null||!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)||!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return false;
        var state=level.getBlockState(pos);
        if(state.isAir()||!allowedShape(state.getDestroySpeed(level,pos),state.hasBlockEntity(),!state.getFluidState().isEmpty(),state.is(PROTECTED)))return false;
        if(!CommonHooks.canEntityDestroy(level,pos,guardian))return false;
        var player=FakePlayerFactory.get(level,new GameProfile(guardian.owner(),"Guardian"));
        if(!level.mayInteract(player,pos))return false;
        var old=player.getMainHandItem();var gameType=player.gameMode.getGameModeForPlayer();var location=player.position();
        try{
            player.setPos(guardian.getX(),guardian.getY(),guardian.getZ());player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            var click=CommonHooks.onLeftClickBlock(player,pos,face,ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            if(click.isCanceled()||click.getUseBlock()==TriState.FALSE||click.getUseItem()==TriState.FALSE)return false;
            return player.gameMode.destroyBlock(pos)&&!level.getBlockState(pos).equals(state);
        }finally{player.setItemInHand(InteractionHand.MAIN_HAND,old);player.gameMode.changeGameModeForPlayer(gameType);player.setPos(location.x,location.y,location.z);}
    }
}
