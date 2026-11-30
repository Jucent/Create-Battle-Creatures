package net.jucent.createbattlecreatures.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.combat.ReconBat;
import net.jucent.createbattlecreatures.field.FieldReturnVisual;
import net.jucent.createbattlecreatures.transport.MechanicalAllay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class FieldReturnRenderer {
    private record Approach(ClientLevel level,FieldReturnVisual visual,Entity model){}
    private static final Map<UUID,Approach> approaches=new HashMap<>();
    static void clear(){approaches.clear();}

    public static void receive(FieldReturnVisual visual){
        var mc=Minecraft.getInstance();var level=mc.level;
        if(level==null||!level.dimension().location().equals(visual.dimension()))return;
        if(visual.ticks()==0){approaches.remove(visual.unit());return;}
        if(level.getGameTime()>=visual.endsAt()||owner(mc,visual)==null)return;
        var model=visual.machine().entityType().create(level);if(model==null)return;
        if(model instanceof MechanicalBee bee)bee.previewReturn(visual.appearance());
        else if(model instanceof MechanicalAllay allay)allay.previewReturn(visual.appearance());
        else if(model instanceof ReconBat bat)bat.previewReturn();
        approaches.put(visual.unit(),new Approach(level,visual,model));
    }

    private static Player owner(Minecraft mc,FieldReturnVisual visual){
        if(mc.player!=null&&mc.player.getId()==visual.player())return mc.player;
        return mc.level.getEntity(visual.player()) instanceof Player p?p:null;
    }

    private static double progress(FieldReturnVisual visual,ClientLevel level,float partial){
        return Mth.clamp(1-(visual.endsAt()-level.getGameTime()-partial)/visual.ticks(),0,1);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(approaches.isEmpty())return;
        var mc=Minecraft.getInstance();var level=mc.level;
        approaches.values().removeIf(run->{
            var visual=run.visual;
            if(run.level!=level||level.getGameTime()>=visual.endsAt())return true;
            var player=owner(mc,visual);if(player==null||player.distanceToSqr(visual.start())>64*64)return true;
            double p=progress(visual,level,0);
            return !FieldReturnVisual.clearAt(level,run.model.getType(),FieldReturnVisual.point(visual.start(),FieldReturnVisual.hatch(player,1),p),p);
        });
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(approaches.isEmpty()||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        var mc=Minecraft.getInstance();var dispatcher=mc.getEntityRenderDispatcher();
        var camera=event.getCamera().getPosition();var pose=event.getPoseStack();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers=mc.renderBuffers().bufferSource();
        for(var run:approaches.values()){
            if(run.level!=mc.level)continue;
            var visual=run.visual;var player=owner(mc,visual);if(player==null)continue;
            double p=progress(visual,run.level,partial);float scale=FieldReturnVisual.scale(p);if(scale<.01f)continue;
            var hatch=FieldReturnVisual.hatch(player,partial);var at=FieldReturnVisual.point(visual.start(),hatch,p);
            var model=run.model;model.setPos(at);
            if(!event.getFrustum().isVisible(model.getBoundingBox()))continue;
            float yaw=FieldReturnVisual.facingYaw(at,player.getPosition(partial),model.getYRot());
            model.setYRot(yaw);model.setOldPosAndRot();
            if(model instanceof LivingEntity living){living.yHeadRot=living.yHeadRotO=yaw;living.yBodyRot=living.yBodyRotO=yaw;}
            model.tickCount=(int)run.level.getGameTime();
            pose.pushPose();pose.translate(at.x-camera.x,at.y-camera.y,at.z-camera.z);pose.scale(scale,scale,scale);
            dispatcher.getRenderer(model).render(model,yaw,partial,pose,buffers,dispatcher.getPackedLightCoords(model,partial));
            pose.popPose();
        }
    }
}
