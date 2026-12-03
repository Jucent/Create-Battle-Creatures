package net.jucent.createbattlecreatures.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.assembly.AircraftPose;
import net.jucent.createbattlecreatures.assembly.ComponentTargeting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.io.*;
import java.util.*;

public final class BeeRenderer extends EntityRenderer<MechanicalBee> {
    private record Face(RenderType normal,RenderType item,RenderType brass,RenderType[] guardianStages,float[][] vertices,float[][] uv,float nx,float ny,float nz){}
    private record BombMesh(Node node, double[] center) {
        static BombMesh load(String name) {
            Node node = PayloadRenderer.findPayload(loadAircraft(name), "bomb_");
            return new BombMesh(node, PayloadRenderer.center(node));
        }
    }
    private static final class BombVariants {
        private static final BombMesh INCENDIARY = BombMesh.load("incendiary_bomb");
        private static final BombMesh ARMOR_PIERCING = BombMesh.load("armor_piercing_bomb");
        static BombMesh at(int rackId) {
            if (rackId == net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.INCENDIARY_BOMB.ordinal()+1) return INCENDIARY;
            if (rackId == net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.ARMOR_PIERCING_BOMB.ordinal()+1) return ARMOR_PIERCING;
            return null;
        }
    }
    private record Node(String name,String component,double[] from,double[] to,double[] origin,double[] rotation,List<Face> faces,List<Node> children){}
    private final List<Node> roots;
    private final List<Node> bomberRoots,rocketRoots;
    private ParrotMesh parrotMesh;
    private final Map<String,List<Node>> guardianMeshes=new HashMap<>();
    public BeeRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.45f;
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/mechanical_bee.json"))){var json=JsonParser.parseReader(reader).getAsJsonObject();roots=new ArrayList<>();for(var n:json.getAsJsonArray("roots"))roots.add(read(n.getAsJsonObject()));}
        catch(IOException e){throw new IllegalStateException("Missing mechanical bee model",e);}
        bomberRoots=loadAircraft("phantom_bomber");rocketRoots=loadAircraft("phantom_rocket");
    }
    private static List<Node> loadAircraft(String name){
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/"+name+".json"))){
            var result=new ArrayList<Node>();for(var node:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("roots"))result.add(read(node.getAsJsonObject()));return result;
        }catch(IOException exception){throw new IllegalStateException("Missing aircraft model "+name,exception);}
    }
    private static double[] array(JsonObject j,String key,double[] fallback){if(!j.has(key))return fallback;var a=j.getAsJsonArray(key);double[] v=new double[a.size()];for(int i=0;i<v.length;i++)v[i]=a.get(i).getAsDouble();return v;}
    private static Node read(JsonObject j){var faces=new ArrayList<Face>();if(j.has("faces"))for(var entry:j.getAsJsonObject("faces").entrySet())faces.add(prepareFace(j,entry.getKey(),entry.getValue().getAsJsonObject()));var children=new ArrayList<Node>();if(j.has("children"))for(var child:j.getAsJsonArray("children"))children.add(read(child.getAsJsonObject()));return new Node(j.get("name").getAsString(),j.has("component")?j.get("component").getAsString():"",array(j,"from",null),array(j,"to",null),array(j,"origin",new double[]{0,0,0}),array(j,"rotation",new double[]{0,0,0}),faces,children);}
    @Override public ResourceLocation getTextureLocation(MechanicalBee bee){return ResourceLocation.fromNamespaceAndPath("create","textures/block/industrial_iron_block.png");}
    @Override public boolean shouldRender(MechanicalBee bee,net.minecraft.client.renderer.culling.Frustum frustum,double x,double y,double z){
        if(super.shouldRender(bee,frustum,x,y,z))return true;
        return bee.isGuardian()&&bee.guardianBeam()!=0&&bee.shouldRender(x,y,z)&&frustum.isVisible(new net.minecraft.world.phys.AABB(ComponentTargeting.guardianMuzzle(bee),bee.guardianAim()).inflate(3));
    }
    @Override public void render(MechanicalBee bee,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        super.render(bee,yaw,partial,pose,buffers,light);pose.pushPose();
        var guardianAim=bee.isGuardian()?bee.guardianPose(partial):null;
        var portRotation=bee.portRotation(partial);if(portRotation!=null)pose.mulPose(portRotation);else pose.mulPose(Axis.YP.rotationDegrees(180-(guardianAim!=null?guardianAim.yaw():yaw)));pose.scale(1/16f,1/16f,1/16f);
        if(portRotation==null&&!bee.isPhantom()&&!bee.restingPose()&&!(bee.isGuardian()&&bee.guardianBeam()!=0)){pose.translate(0,6,0);pose.mulPose(Axis.ZP.rotationDegrees(bee.flightBank(partial)));pose.translate(0,-6,0);}
        double time=bee.level().getGameTime()+partial;
        double kick=Mth.lerp(partial,bee.previousRecoil,bee.recoil),phase=AircraftPose.phase(bee.isGuardian()?time:WorkshopPonder.wingTime(bee.level(),time));
        if(bee.isGuardian()){
            var guardianRoots=guardianMeshes.computeIfAbsent(bee.guardianAssembly().model(),BeeRenderer::loadAircraft);
            pose.translate(0,AircraftPose.bob(bee.restingPose()||bee.docking(),phase),0);
            if(!bee.restingPose()&&!bee.docking()){pose.translate(0,8.15,0);pose.mulPose(Axis.XP.rotationDegrees(-guardianAim.pitch()));pose.translate(0,-8.15,0);}
            pose.translate(0,-5.85,0);
            for(Node node:guardianRoots)draw(node,bee,bee.assembly(),pose,buffers,light,0,phase,0,bee.landingProgress(partial),partial);
            pose.popPose();GuardianBeamRenderer.render(bee,partial,pose,buffers);return;
        }
        if(bee.isParrot()){
            if(parrotMesh==null)parrotMesh=new ParrotMesh();
            pose.translate(0,ComponentTargeting.offset(ComponentTargeting.view(bee),bee.restingPose()),0);
            parrotMesh.draw(bee.assembly(),net.jucent.createbattlecreatures.parrot.ParrotPose.state(bee,partial,kick),pose,buffers,light,OverlayTexture.NO_OVERLAY);
            pose.popPose();return;
        }
        pose.translate(0,ComponentTargeting.offset(ComponentTargeting.view(bee),bee.restingPose())+AircraftPose.bob(bee.restingPose()||bee.docking(),phase),0);
        var assembly=bee.assembly();
        for(Node n:bee.isPhantom()?(bee.mode()==MechanicalBee.ROCKET?rocketRoots:bomberRoots):roots)draw(n,bee,assembly,pose,buffers,light,kick,phase,bee.visualPayloadKind(),bee.landingProgress(partial),partial);pose.popPose();
    }
    private static void draw(Node n,MechanicalBee bee,net.jucent.createbattlecreatures.assembly.AircraftAssembly assembly,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase,int payload,float fold,float partial){
        if(!assembly.visible(n.component))return;
        if(bee.isPhantom()){
            boolean bomb=n.name.startsWith("bomb_");boolean rocket=n.name.startsWith("rocket_");
            if(n.name.startsWith("rocket_right_"))payload=bee.rightPayloadKind();
            if(n.name.startsWith("rocket_left_")||bomb)payload=bee.payloadKind();
            if((bomb||rocket)&&payload==0)return;
            if(bomb){var variant=BombVariants.at(payload);if(variant!=null&&variant.node()!=null)n=variant.node();}
        }
        if(n.name.equals("docking_gear"))return;
        if(n.name.equals("gun_recoil")&&bee.mode()==MechanicalBee.NONE)return;
        if((n.name.equals("弹匣")||n.name.equals("背部弹仓盖"))&&bee.mode()==MechanicalBee.NONE)return;
        pose.pushPose();var o=n.origin;pose.translate(o[0],o[1],o[2]);
        double rx=n.rotation[0],ry=n.rotation[1],rz=n.rotation[2];
        if(bee.isGuardian())ry+=net.jucent.createbattlecreatures.guardian.GuardianPose.tailYaw(n.name,
            bee.restingPose()||bee.level() instanceof net.createmod.ponder.api.level.PonderLevel,phase);
        if(bee.isPhantom()){
            if(n.name.startsWith("root_")){rx-=bee.docking()?0:bee.aircraftPitch(partial);rx+=kick*bee.bodyKick();pose.translate(0,0,kick*bee.tailKick());}
            if(((n.name.startsWith("rocket_right_")&&bee.shotRight)||((n.name.startsWith("rocket_left_")||n.name.startsWith("bomb_"))&&!bee.shotRight))&&bee.shotAnimationTicks>0)pose.translate(0,-(8-bee.shotAnimationTicks)*.2,-(8-bee.shotAnimationTicks)*.7);
            if(n.name.startsWith("wing_left_inner"))rz+=AircraftPose.wingAngle(true,bee.restingPose(),phase,0);
            if(n.name.startsWith("wing_right_inner"))rz-=AircraftPose.wingAngle(true,bee.restingPose(),phase,0);
            if(n.name.startsWith("tail_root")&&!bee.restingPose())rx+=Math.sin(phase*.1)*3;
        }
        if(n.name.equals("body"))rx+=kick*bee.bodyKick()-(bee.docking()?0:bee.getXRot())+(bee.spraying()?1.5:0);
        if(n.name.equals("abdomen"))rx-=kick*bee.tailKick()+(bee.spraying()?2:0);
        if(n.name.equals("gun_recoil"))pose.translate(0,0,kick*.75);
        if(n.name.equals("wing_left"))rz+=AircraftPose.wingAngle(false,bee.restingPose(),phase,0);
        if(n.name.equals("wing_right"))rz-=AircraftPose.wingAngle(false,bee.restingPose(),phase,0);
        var folded=fold<=0?null:net.jucent.createbattlecreatures.assembly.DockingAnimation.folded(bee.isGuardian()?bee.guardianAssembly().model():bee.isPhantom()?(bee.mode()==MechanicalBee.ROCKET?"phantom_rocket":"phantom_bomber"):"mechanical_bee",n.name);
        if(folded!=null&&fold>0){rx=rx*(1-fold)+(n.rotation[0]+folded.x)*fold;ry=ry*(1-fold)+(n.rotation[1]+folded.y)*fold;rz=rz*(1-fold)+(n.rotation[2]+folded.z)*fold;}
        if(rz!=0)pose.mulPose(Axis.ZP.rotationDegrees((float)rz));if(ry!=0)pose.mulPose(Axis.YP.rotationDegrees((float)ry));if(rx!=0)pose.mulPose(Axis.XP.rotationDegrees((float)rx));
        if(bee.isPhantom()&&n.name.startsWith("root_")&&!bee.docking()&&!bee.restingPose())pose.mulPose(Axis.ZP.rotationDegrees(bee.flightBank(partial)));
        pose.translate(-o[0],-o[1],-o[2]);
        if(n.from!=null)for(Face f:n.faces)quad(n,f,bee,assembly,pose,buffers,light,payload);
        for(Node child:n.children)draw(child,bee,assembly,pose,buffers,light,kick,phase,payload,fold,partial);pose.popPose();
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
        ResourceLocation brass=texture;
        String component=node.has("component")?node.get("component").getAsString():"";
        if(component.equals("armor")&&texture.equals(ResourceLocation.parse("create:textures/block/andesite_block.png")))brass=ResourceLocation.parse("create:textures/block/brass_block.png");
        if(component.equals("wings")&&texture.equals(ResourceLocation.parse("create:textures/block/scaffold/andesite_scaffold_connected.png")))brass=ResourceLocation.parse("create:textures/block/scaffold/brass_scaffold_connected.png");
        RenderType[] stages=null;
        if(texture.getNamespace().equals(BionicTechMod.ID)&&texture.getPath().matches("textures/entity/mechanical_guardian/(copper|nixie_[0-9][0-9])\\.png")){
            stages=new RenderType[5];stages[0]=RenderType.entityCutoutNoCull(texture);
            String base=texture.getPath().substring(0,texture.getPath().length()-4);
            for(int i=1;i<stages.length;i++)stages[i]=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,base+"_"+i+".png"));
        }
        return new Face(RenderType.entityCutoutNoCull(texture),RenderType.entityCutoutNoCull(item),RenderType.entityCutoutNoCull(brass),stages,vertices,rotated,nx,ny,nz);
    }
    private static void quad(Node n,Face f,MechanicalBee bee,net.jucent.createbattlecreatures.assembly.AircraftAssembly assembly,PoseStack pose,MultiBufferSource buffers,int light,int payload){
        boolean brass=n.component.equals("armor")&&assembly.armor()==2||n.component.equals("wings")&&assembly.wings()==2;
        var consumer=buffers.getBuffer(f.guardianStages!=null?f.guardianStages[bee.guardianStage()]:brass?f.brass:bee.mode()==MechanicalBee.ITEM?f.item:f.normal);
        boolean redBand=bee.isPhantom()&&payload==3&&n.name.contains("识别圈");
        for(int i=0;i<4;i++){var v=f.vertices[i];var t=f.uv[i];consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(255,redBand?65:255,redBand?55:255,255).setUv(t[0],t[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),f.nx,f.ny,f.nz);}
    }

    public static final class ParrotMesh {
        private final List<Node> nodes;
        public ParrotMesh(){this("mechanical_parrot");}
        public ParrotMesh(String model){nodes=loadAircraft(model);}
        public void draw(net.jucent.createbattlecreatures.assembly.AircraftAssembly assembly,net.jucent.createbattlecreatures.parrot.ParrotPose.State state,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            for(Node node:nodes)draw(node,assembly,state,pose,buffers,light,overlay);
        }
        private void draw(Node node,net.jucent.createbattlecreatures.assembly.AircraftAssembly assembly,net.jucent.createbattlecreatures.parrot.ParrotPose.State state,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            if(!assembly.visible(node.component))return;
            var delta=net.jucent.createbattlecreatures.parrot.ParrotPose.delta(node.name,state);var p=delta.position();var r=delta.rotation();var o=node.origin;
            pose.pushPose();pose.translate(p.x,p.y,p.z);pose.translate(o[0],o[1],o[2]);
            pose.mulPose(Axis.ZP.rotationDegrees((float)(node.rotation[2]+r.z)));
            pose.mulPose(Axis.YP.rotationDegrees((float)(node.rotation[1]+r.y)));
            pose.mulPose(Axis.XP.rotationDegrees((float)(node.rotation[0]+r.x)));pose.translate(-o[0],-o[1],-o[2]);
            for(Face face:node.faces){
                var consumer=buffers.getBuffer(face.normal);for(int i=0;i<4;i++){var v=face.vertices[i];var uv=face.uv[i];
                    consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(255,255,255,255).setUv(uv[0],uv[1]).setOverlay(overlay).setLight(light).setNormal(pose.last(),face.nx,face.ny,face.nz);
                }
            }
            for(Node child:node.children)draw(child,assembly,state,pose,buffers,light,overlay);pose.popPose();
        }
    }

    public static final class PayloadRenderer extends EntityRenderer<net.jucent.createbattlecreatures.ordnance.AircraftProjectile> {
        private final Node bomb,rocket;
        private final double[] bombCenter,rocketCenter;
        public PayloadRenderer(EntityRendererProvider.Context context){
            super(context);
            bomb=findPayload(loadAircraft("phantom_bomber"),"bomb_");
            rocket=findPayload(loadAircraft("phantom_rocket"),"rocket_left_");
            bombCenter=center(bomb);rocketCenter=center(rocket);
        }
        private static Node findPayload(List<Node> nodes,String prefix){
            for(Node node:nodes){
                if(node.name.startsWith(prefix))return node;
                Node child=findPayload(node.children,prefix);
                if(child!=null)return child;
            }
            return null;
        }
        private static double[] center(Node node){
            double[] min={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY};
            double[] max={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
            if(node==null)return new double[3];
            bounds(node,min,max);
            return new double[]{(min[0]+max[0])/2,(min[1]+max[1])/2,(min[2]+max[2])/2};
        }
        private static void bounds(Node node,double[] min,double[] max){
            if(node.from!=null)for(int i=0;i<3;i++){min[i]=Math.min(min[i],node.from[i]);max[i]=Math.max(max[i],node.to[i]);}
            for(Node child:node.children)bounds(child,min,max);
        }
        @Override public ResourceLocation getTextureLocation(net.jucent.createbattlecreatures.ordnance.AircraftProjectile projectile){
            return ResourceLocation.parse("create:textures/block/andesite_block.png");
        }
        @Override public void render(net.jucent.createbattlecreatures.ordnance.AircraftProjectile projectile,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
            super.render(projectile,yaw,partial,pose,buffers,light);
            var kind=projectile.kind();
            var variant=kind.isBomb()?BombVariants.at(kind.ordinal()+1):null;
            Node node=variant!=null?variant.node():kind.isBomb()?bomb:rocket;
            if(node==null)return;
            double[] center=variant!=null?variant.center():node==bomb?bombCenter:rocketCenter;
            pose.pushPose();
            var velocity=projectile.getDeltaMovement();
            if(velocity.lengthSqr()>.000001){
                var direction=new org.joml.Vector3f((float)velocity.x,(float)velocity.y,(float)velocity.z).normalize();
                pose.mulPose(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0,0,-1),direction));
            }
            pose.scale(1/16f,1/16f,1/16f);pose.translate(-center[0],-center[1],-center[2]);
            drawDetached(node,projectile.kind()==net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.HIGH_EXPLOSIVE_ROCKET,pose,buffers,light);
            pose.popPose();
        }
        private static void drawDetached(Node node,boolean red,PoseStack pose,MultiBufferSource buffers,int light){
            pose.pushPose();pose.translate(node.origin[0],node.origin[1],node.origin[2]);
            pose.mulPose(Axis.ZP.rotationDegrees((float)node.rotation[2]));
            pose.mulPose(Axis.YP.rotationDegrees((float)node.rotation[1]));
            pose.mulPose(Axis.XP.rotationDegrees((float)node.rotation[0]));
            pose.translate(-node.origin[0],-node.origin[1],-node.origin[2]);
            for(Face face:node.faces){
                var consumer=buffers.getBuffer(face.normal);boolean band=red&&node.name.contains("识别圈");
                for(int i=0;i<4;i++){var v=face.vertices[i];var uv=face.uv[i];
                    consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(255,band?65:255,band?55:255,255)
                        .setUv(uv[0],uv[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),face.nx,face.ny,face.nz);
                }
            }
            for(Node child:node.children)drawDetached(child,red,pose,buffers,light);
            pose.popPose();
        }
    }
}
