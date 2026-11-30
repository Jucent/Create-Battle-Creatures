package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.transport.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class AllayRenderer extends EntityRenderer<MechanicalAllay> {
    public AllayRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.3f;}
    @Override public ResourceLocation getTextureLocation(MechanicalAllay allay){return ResourceLocation.parse("create:textures/block/vault/vault_side_small.png");}
    @Override public void render(MechanicalAllay allay,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        super.render(allay,yaw,partial,pose,buffers,light);
        double amount=Mth.lerp(partial,allay.previousFold,allay.fold),reach=Mth.lerp(partial,allay.previousPickup,allay.pickup);
        double grip=Mth.lerp(partial,allay.previousArms,allay.arms);
        pose.pushPose();var dock=allay.portRotation(partial);if(dock!=null)pose.mulPose(dock);else pose.mulPose(Axis.YP.rotationDegrees(180-allay.getViewYRot(partial)));pose.scale(1/16f,1/16f,1/16f);pose.translate(0,-2,0);
        pose.translate(0,-reach*.35+net.jucent.createbattlecreatures.assembly.AircraftPose.bob(allay.motion()==2||allay.docking(),net.jucent.createbattlecreatures.assembly.AircraftPose.phase(allay.level().getGameTime()+partial)),0);pose.mulPose(Axis.XP.rotationDegrees((float)(reach*12)));
        PortRenderer.renderAllay((allay.upgrades()&2)!=0?"allay_magnet":"mechanical_allay",pose,buffers,light,amount,WorkshopPonder.wingTime(allay.level(),allay.tickCount+partial)*.8,allay.upgrades(),grip);
        pose.popPose();
    }
}
