package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.field.FieldToolbox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class FieldToolboxRenderer implements BlockEntityRenderer<FieldToolbox.BoxEntity> {
    public static final ModelResourceLocation LID=ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"block/field_toolbox/lid"));
    public FieldToolboxRenderer(BlockEntityRendererProvider.Context context){}
    @Override public void render(FieldToolbox.BoxEntity box,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        pose.pushPose();pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(180-box.getBlockState().getValue(FieldToolbox.FACING).toYRot()));pose.translate(-.5,0,-.5);
        pose.translate(.5,7/16d,12/16d);pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial,box.previousLid,box.lid)*135));pose.translate(-.5,-7/16d,-12/16d);
        var mc=Minecraft.getInstance();var model=mc.getModelManager().getModel(LID);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(RenderType.cutout()),box.getBlockState(),model,1,1,1,light,overlay);pose.popPose();
    }
    @Override public boolean shouldRenderOffScreen(FieldToolbox.BoxEntity box){return true;}
}
