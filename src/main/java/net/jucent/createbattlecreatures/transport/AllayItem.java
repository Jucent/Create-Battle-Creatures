package net.jucent.createbattlecreatures.transport;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class AllayItem extends Item {
    public AllayItem(Properties properties){super(properties);}
    @Override public InteractionResult useOn(UseOnContext context){
        var player=context.getPlayer();if(player==null)return InteractionResult.PASS;
        if(context.getLevel().isClientSide)return InteractionResult.SUCCESS;
        var allay=BionicTechMod.ALLAY_TYPE.get().create(context.getLevel());if(allay==null)return InteractionResult.FAIL;
        var tag=context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.remove("UUID");tag.remove("Home");tag.remove("Destination");tag.remove("Unloading");tag.remove("Departure");
        if(!tag.isEmpty())allay.load(tag);allay.claim(player);
        if(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof TransportStation station){
            if(!station.permitted(player)||!station.accepts(allay))return InteractionResult.FAIL;
            if(station.owner==null)station.owner=player.getUUID();if(!station.park(allay))return InteractionResult.FAIL;
        }else{
            var pos=context.getClickedPos().relative(context.getClickedFace());var world=net.jucent.createbattlecreatures.compat.MovingStructures.world(context.getLevel(),new net.minecraft.world.phys.Vec3(pos.getX()+.5,pos.getY()+.1,pos.getZ()+.5));allay.moveTo(world.x,world.y,world.z,player.getYRot(),0);
            if(!context.getLevel().noCollision(allay)||!context.getLevel().addFreshEntity(allay))return InteractionResult.FAIL;
        }
        if(!player.getAbilities().instabuild)context.getItemInHand().shrink(1);return InteractionResult.CONSUME;
    }
}
