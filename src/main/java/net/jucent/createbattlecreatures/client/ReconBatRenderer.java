package net.jucent.createbattlecreatures.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.ReconBat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.io.*;
import java.util.*;

public final class ReconBatRenderer extends EntityRenderer<ReconBat> {
    private record Face(RenderType normal,RenderType item,float[][] vertices,float[][] uv,float nx,float ny,float nz){}
    private record Node(String name,double[] from,double[] to,double[] origin,double[] rotation,List<Face> faces,List<Node> children){}
    private final List<Node> roots;
    public ReconBatRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.45f;
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/recon_bat.json"))){var json=JsonParser.parseReader(reader).getAsJsonObject();roots=new ArrayList<>();for(var n:json.getAsJsonArray("roots"))roots.add(read(n.getAsJsonObject()));}
        catch(IOException e){throw new IllegalStateException("Missing mechanical bee model",e);}
    }
    private static double[] array(JsonObject j,String key,double[] fallback){if(!j.has(key))return fallback;var a=j.getAsJsonArray(key);double[] v=new double[a.size()];for(int i=0;i<v.length;i++)v[i]=a.get(i).getAsDouble();return v;}
    private static Node read(JsonObject j){var faces=new ArrayList<Face>();if(j.has("faces"))for(var entry:j.getAsJsonObject("faces").entrySet())faces.add(prepareFace(j,entry.getKey(),entry.getValue().getAsJsonObject()));var children=new ArrayList<Node>();if(j.has("children"))for(var child:j.getAsJsonArray("children"))children.add(read(child.getAsJsonObject()));return new Node(j.get("name").getAsString(),array(j,"from",null),array(j,"to",null),array(j,"origin",new double[]{0,0,0}),array(j,"rotation",new double[]{0,0,0}),faces,children);}
    @Override public ResourceLocation getTextureLocation(ReconBat bee){return ResourceLocation.fromNamespaceAndPath("create","textures/block/industrial_iron_block.png");}
    @Override public void render(ReconBat bee,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        super.render(bee,yaw,partial,pose,buffers,light);pose.pushPose();var portRotation=bee.portRotation(partial);if(portRotation!=null)pose.mulPose(portRotation);else pose.mulPose(Axis.YP.rotationDegrees(180-yaw));pose.scale(1/16f,1/16f,1/16f);pose.translate(-8,-6,-8);
        double kick=0,phase=WorkshopPonder.wingTime(bee.level(),bee.tickCount+partial)*Math.PI*.8;
        for(Node n:roots)draw(n,bee,pose,buffers,light,kick,phase,bee.wingAmount(partial));pose.popPose();
    }
    private static void draw(Node n,ReconBat bee,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase,float wings){
        pose.pushPose();var o=n.origin;pose.translate(o[0],o[1],o[2]);
        double rx=n.rotation[0],ry=n.rotation[1],rz=n.rotation[2];
        if(n.name.equals("body")){rx+=kick*0-bee.getXRot()+(false?1.5:0);if(!false)pose.translate(0,Math.sin(phase/8)*.25,0);}
        if(n.name.equals("abdomen"))rx-=kick*0+(false?2:0);
        if(n.name.equals("gun_recoil"))pose.translate(0,0,kick*.75);
        if(n.name.equals("wing_左 翼根"))rz+=false?15:Math.sin(phase)*25*wings;
        if(n.name.equals("wing_右 翼根"))rz+=false?-15:-Math.sin(phase)*25*wings;
        var folded=net.jucent.createbattlecreatures.assembly.DockingAnimation.folded("recon_bat",n.name);
        if(folded!=null){rx=rx*wings+(n.rotation[0]+folded.x)*(1-wings);ry=ry*wings+(n.rotation[1]+folded.y)*(1-wings);rz=rz*wings+(n.rotation[2]+folded.z)*(1-wings);}
        if(rz!=0)pose.mulPose(Axis.ZP.rotationDegrees((float)rz));if(ry!=0)pose.mulPose(Axis.YP.rotationDegrees((float)ry));if(rx!=0)pose.mulPose(Axis.XP.rotationDegrees((float)rx));pose.translate(-o[0],-o[1],-o[2]);
        if(n.from!=null)for(Face f:n.faces)quad(n,f,bee,pose,buffers,light);
        for(Node child:n.children)draw(child,bee,pose,buffers,light,kick,phase,wings);pose.popPose();
    }
    private static Face prepareFace(JsonObject node,String side,JsonObject f){
        var id=ResourceLocation.parse(f.get("texture").getAsString());ResourceLocation texture=ResourceLocation.fromNamespaceAndPath(id.getNamespace(),"textures/"+id.getPath()+".png"),item=texture;
        if(texture.getNamespace().equals(BionicTechMod.ID)&&texture.getPath().endsWith("/back_fluid.png"))item=ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/entity/mechanical_bee/back_item.png");
        if(texture.equals(ResourceLocation.parse("create:textures/block/copper/copper_shingles.png")))item=ResourceLocation.parse("create:textures/block/vault/vault_front_small.png");
        var from=array(node,"from",null);var to=array(node,"to",null);float x0=(float)from[0],y0=(float)from[1],z0=(float)from[2],x1=(float)to[0],y1=(float)to[1],z1=(float)to[2];
        float[][] vertices;float nx=0,ny=0,nz=0;
        switch(side){case "north"->{vertices=new float[][]{{x1,y1,z0},{x0,y1,z0},{x0,y0,z0},{x1,y0,z0}};nz=-1;}case "south"->{vertices=new float[][]{{x0,y1,z1},{x1,y1,z1},{x1,y0,z1},{x0,y0,z1}};nz=1;}case "east"->{vertices=new float[][]{{x1,y1,z1},{x1,y1,z0},{x1,y0,z0},{x1,y0,z1}};nx=1;}case "west"->{vertices=new float[][]{{x0,y1,z0},{x0,y1,z1},{x0,y0,z1},{x0,y0,z0}};nx=-1;}case "up"->{vertices=new float[][]{{x0,y1,z0},{x1,y1,z0},{x1,y1,z1},{x0,y1,z1}};ny=1;}case "down"->{vertices=new float[][]{{x0,y0,z1},{x1,y0,z1},{x1,y0,z0},{x0,y0,z0}};ny=-1;}default->throw new IllegalArgumentException("Unknown bee face "+side);}
        double[] raw=array(f,"uv",null);float width=f.getAsJsonArray("size").get(0).getAsFloat(),height=f.getAsJsonArray("size").get(1).getAsFloat();float[][] uv={{(float)raw[0]/width,(float)raw[1]/height},{(float)raw[2]/width,(float)raw[1]/height},{(float)raw[2]/width,(float)raw[3]/height},{(float)raw[0]/width,(float)raw[3]/height}};
        int turns=Math.floorMod(f.get("rotation").getAsInt()/90,4);float[][] rotated=new float[4][];for(int i=0;i<4;i++)rotated[i]=uv[(i+turns)%4];
        MeshWinding.faceOutward(vertices,rotated);
        return new Face(RenderType.entityCutoutNoCull(texture),RenderType.entityCutoutNoCull(item),vertices,rotated,nx,ny,nz);
    }
    private static void quad(Node n,Face f,ReconBat bee,PoseStack pose,MultiBufferSource buffers,int light){
        var consumer=buffers.getBuffer(false?f.item:f.normal);
        for(int i=0;i<4;i++){var v=f.vertices[i];var t=f.uv[i];consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(255,255,255,255).setUv(t[0],t[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),f.nx,f.ny,f.nz);}
    }
}
