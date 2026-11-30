package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.jucent.createbattlecreatures.assembly.AssemblyStacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.*;

public final class ParrotItemRenderer extends BlockEntityWithoutLevelRenderer {
    private BeeRenderer.ParrotMesh mesh;
    private final java.util.Map<String,BeeRenderer.ParrotMesh> guardians=new java.util.HashMap<>();
    public ParrotItemRenderer(){super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());}
    @Override public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager){mesh=null;guardians.clear();}
    @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        boolean isGuardian=stack.is(net.jucent.createbattlecreatures.BionicTechMod.MECHANICAL_GUARDIAN.get());
        var tag=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        var guardian=isGuardian?guardians.computeIfAbsent(net.jucent.createbattlecreatures.guardian.GuardianAssembly.load(tag).model(),BeeRenderer.ParrotMesh::new):null;
        if(!isGuardian&&mesh==null)mesh=new BeeRenderer.ParrotMesh();
        pose.pushPose();pose.translate(.5,.5,.5);pose.scale(1/16f,1/16f,1/16f);pose.translate(0,-11,0);
        if(isGuardian)pose.translate(0,-3,-9);
        (isGuardian?guardian:mesh).draw(AssemblyStacks.state(stack),new net.jucent.createbattlecreatures.parrot.ParrotPose.State(0,true,0,0,0,0,0),pose,buffers,light,overlay);
        pose.popPose();
    }
}
