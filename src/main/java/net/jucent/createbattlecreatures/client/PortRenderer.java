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

public final class PortRenderer<T extends net.minecraft.world.level.block.entity.BlockEntity> implements net.minecraft.client.renderer.blockentity.BlockEntityRenderer<T> {
    private static final Map<String,List<Node>> transportMeshes=new HashMap<>();
    public static void renderAllay(String model,PoseStack pose,MultiBufferSource buffers,int light,double fold,double phase,int upgrades){
        renderAllay(model,pose,buffers,light,fold,phase,upgrades,(upgrades&4)!=0?1:0);
    }
    public static void renderAllay(String model,PoseStack pose,MultiBufferSource buffers,int light,double fold,double phase,int upgrades,double grip){
        renderAllay(model,pose,buffers,light,fold,phase,upgrades,grip,Double.NaN);
    }
    public static void renderAllay(String model,PoseStack pose,MultiBufferSource buffers,int light,double fold,double phase,int upgrades,double grip,double armAngle){
        var nodes=transportMeshes.computeIfAbsent(model,key->{
            try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/"+key+".json"))){var list=new ArrayList<Node>();for(var n:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("roots"))list.add(read(n.getAsJsonObject()));return list;}
            catch(IOException e){throw new IllegalStateException("Missing transport mesh "+key,e);}
        });
        for(var node:nodes)draw(node,null,pose,buffers,light,fold,phase,upgrades,grip,armAngle);
    }
    public static List<net.minecraft.world.phys.AABB> outline(net.minecraft.world.level.block.entity.BlockEntity entity) {
        if(entity instanceof net.jucent.createbattlecreatures.turret.ShulkerTurret turret)return List.of(net.jucent.createbattlecreatures.turret.TurretFrame.bounds(turret.mount(),new net.minecraft.world.phys.AABB(0,0,0,1,5/16.0,1)),net.jucent.createbattlecreatures.turret.TurretFrame.bounds(turret.mount(),new net.minecraft.world.phys.AABB(.125,5/16.0,.125,.875,18/16.0,.875)));
        if(entity instanceof net.jucent.createbattlecreatures.transport.TransportStation)return List.of(
            new net.minecraft.world.phys.AABB(0,0,0,1,1,1));
        if (entity instanceof net.jucent.createbattlecreatures.combat.ReconStationEntity) {
            return List.of(
                new net.minecraft.world.phys.AABB(0,0,0,1,.125,1),
                new net.minecraft.world.phys.AABB(.0625,.125,.0625,.9375,.625,.9375),
                new net.minecraft.world.phys.AABB(0,.625,0,1,.8125,1));
        }
        return List.of(
            new net.minecraft.world.phys.AABB(0,0,0,1,.75,1),
            new net.minecraft.world.phys.AABB(.125,.75,.125,.875,.875,.875));
    }
    private record Face(RenderType normal,RenderType item,float[][] vertices,float[][] uv,float nx,float ny,float nz,String kind,RenderType[] levels){}
    private record Node(String name,double[] from,double[] to,double[] origin,double[] rotation,List<Face> faces,List<Node> children,
                        org.joml.Matrix4f transform,org.joml.Matrix3f normal,boolean identity,int lamp,int bay){}
    private final List<Node> roots;
    private List<Node> fluidRoots;
    public PortRenderer(net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context context,String model){
        transportMeshes.clear();
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/"+model+".json"))){var json=JsonParser.parseReader(reader).getAsJsonObject();roots=new ArrayList<>();for(var n:json.getAsJsonArray("roots"))roots.add(read(n.getAsJsonObject()));}
        catch(IOException e){throw new IllegalStateException("Missing port model",e);}
        if(model.equals("bee_port")){try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/fluid_bee_port.json"))){fluidRoots=new ArrayList<>();for(var n:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("roots"))fluidRoots.add(read(n.getAsJsonObject()));}catch(IOException e){throw new IllegalStateException(e);}}
    }
    private static double[] array(JsonObject j,String key,double[] fallback){if(!j.has(key))return fallback;var a=j.getAsJsonArray(key);double[] v=new double[a.size()];for(int i=0;i<v.length;i++)v[i]=a.get(i).getAsDouble();return v;}
    private static Node read(JsonObject j){
        var faces=new ArrayList<Face>();if(j.has("faces"))for(var entry:j.getAsJsonObject("faces").entrySet())faces.add(prepareFace(j,entry.getKey(),entry.getValue().getAsJsonObject()));
        var children=new ArrayList<Node>();String name=j.get("name").getAsString();
        if(j.has("children"))for(var child:j.getAsJsonArray("children")){Node c=read(child.getAsJsonObject());if(name.startsWith("bay_"))c=withBay(c,name);children.add(c);}
        var from=array(j,"from",null);var origin=array(j,"origin",new double[]{0,0,0});var rotation=array(j,"rotation",new double[]{0,0,0});
        var transform=new PoseStack();transform.translate(origin[0],origin[1],origin[2]);
        if(rotation[2]!=0)transform.mulPose(Axis.ZP.rotationDegrees((float)rotation[2]));
        if(rotation[1]!=0)transform.mulPose(Axis.YP.rotationDegrees((float)rotation[1]));
        if(rotation[0]!=0)transform.mulPose(Axis.XP.rotationDegrees((float)rotation[0]));
        transform.translate(-origin[0],-origin[1],-origin[2]);
        int lamp=1,at=name.lastIndexOf('_');if(at>=0)try{lamp=Integer.parseInt(name.substring(at+1));}catch(NumberFormatException ignored){}
        return new Node(name,from,array(j,"to",null),origin,rotation,List.copyOf(faces),List.copyOf(children),
            new org.joml.Matrix4f(transform.last().pose()),new org.joml.Matrix3f(transform.last().normal()),
            rotation[0]==0&&rotation[1]==0&&rotation[2]==0,lamp,name.startsWith("bay_")&&name.length()>4?Character.digit(name.charAt(4),10)-1:-1);
    }
    private static Node withBay(Node n,String bay){return new Node(bay+" "+n.name,n.from,n.to,n.origin,n.rotation,n.faces,n.children.stream().map(c->withBay(c,bay)).toList(),n.transform,n.normal,n.identity,n.lamp,bay.length()>4?Character.digit(bay.charAt(4),10)-1:-1);}
    @Override public void render(T bee,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){pose.pushPose();if(bee.getBlockState().hasProperty(net.jucent.createbattlecreatures.bee.BeePortBlock.FACING)){pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(-bee.getBlockState().getValue(net.jucent.createbattlecreatures.bee.BeePortBlock.FACING).toYRot()+180));pose.translate(-.5,0,-.5);}pose.scale(1/16f,1/16f,1/16f);for(Node n:(bee instanceof net.jucent.createbattlecreatures.bee.BeePortEntity p&&p.fluidPort()?fluidRoots:roots))draw(n,bee,pose,buffers,light,0,partial);if(bee instanceof net.jucent.createbattlecreatures.transport.TransportStation station&&station.hasParked()){pose.pushPose();pose.translate(8,.08,8);renderAllay((station.parkedUpgrades()&2)!=0?"allay_magnet":"mechanical_allay",pose,buffers,light,1,0,station.parkedUpgrades());pose.popPose();}pose.popPose();renderFilter(bee,pose,buffers,light,overlay);}
    private static void renderFilter(net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light,int overlay){if(bee instanceof net.jucent.createbattlecreatures.transport.TransportStation station){
        if(station.filter().isEmpty())return;
        var facing=station.getBlockState().getValue(net.jucent.createbattlecreatures.transport.TransportBlock.FACING);
        for(var side:new net.minecraft.core.Direction[]{facing.getClockWise(),facing.getCounterClockWise()}){
            pose.pushPose();
            pose.translate(.5+side.getStepX()*.51,.5,.5+side.getStepZ()*.51);
            pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            pose.scale(.25f,.25f,.25f);
            Minecraft.getInstance().getItemRenderer().renderStatic(station.filter(),net.minecraft.world.item.ItemDisplayContext.FIXED,light,overlay,pose,buffers,station.getLevel(),0);
            pose.popPose();
        }
        return;
    }
    if(!(bee instanceof net.jucent.createbattlecreatures.combat.ReconStationEntity s)||s.bioFilter.isEmpty())return;for(int side=0;side<2;side++){pose.pushPose();pose.translate(.5,.4,side==0?.06:.94);pose.mulPose(Axis.YP.rotationDegrees(side==0?180:0));pose.scale(.28f,.28f,.28f);Minecraft.getInstance().getItemRenderer().renderStatic(s.bioFilter,net.minecraft.world.item.ItemDisplayContext.FIXED,light,overlay,pose,buffers,bee.getLevel(),0);pose.popPose();}}
    private static void draw(Node n,net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase){draw(n,bee,pose,buffers,light,kick,phase,-1);}
    private static void draw(Node n,net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase,int upgrades){
        draw(n,bee,pose,buffers,light,kick,phase,upgrades,(upgrades&4)!=0?1:0);
    }
    private static void draw(Node n,net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase,int upgrades,double grip){
        draw(n,bee,pose,buffers,light,kick,phase,upgrades,grip,Double.NaN);
    }
    private static void draw(Node n,net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light,double kick,double phase,int upgrades,double grip,double armAngle){
        if(bee==null&&n.name.startsWith("upgrade_vault")&&(upgrades&1)==0)return;
        boolean moving=bee==null&&(n.name.startsWith("wing_")||n.name.startsWith("arm_"));
        boolean transformed=moving||!n.identity;
        if(transformed)pose.pushPose();
        if(!moving){if(!n.identity){pose.last().pose().mul(n.transform);pose.last().normal().mul(n.normal);}}
        else{
        var o=n.origin;pose.translate(o[0],o[1],o[2]);
        double rx=n.rotation[0],ry=n.rotation[1],rz=n.rotation[2];
        if(bee==null){
            if(n.name.startsWith("wing_left")){ry-=12;rz+=Math.sin(phase)*18;}
            if(n.name.startsWith("wing_right")){ry+=12;rz-=Math.sin(phase)*18;}
            if(n.name.startsWith("arm_"))rx+=Double.isNaN(armAngle)?30*grip:armAngle;
            var folded=net.jucent.createbattlecreatures.assembly.DockingAnimation.folded((upgrades&2)!=0?"allay_magnet":"mechanical_allay",n.name);
            if(folded!=null&&kick>0){rx=rx*(1-kick)+(n.rotation[0]+folded.x)*kick;ry=ry*(1-kick)+(n.rotation[1]+folded.y)*kick;rz=rz*(1-kick)+(n.rotation[2]+folded.z)*kick;}
        }
        if(rz!=0)pose.mulPose(Axis.ZP.rotationDegrees((float)rz));if(ry!=0)pose.mulPose(Axis.YP.rotationDegrees((float)ry));if(rx!=0)pose.mulPose(Axis.XP.rotationDegrees((float)rx));pose.translate(-o[0],-o[1],-o[2]);
        }
        if(n.from!=null)for(Face f:n.faces)quad(n,f,bee,pose,buffers,light);
        for(Node child:n.children)draw(child,bee,pose,buffers,light,kick,phase,upgrades,grip,armAngle);if(transformed)pose.popPose();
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
        if(f.has("off")){var off=ResourceLocation.parse(f.get("off").getAsString());var on=ResourceLocation.parse(f.get("on").getAsString());texture=ResourceLocation.fromNamespaceAndPath(off.getNamespace(),"textures/"+off.getPath()+".png");item=ResourceLocation.fromNamespaceAndPath(on.getNamespace(),"textures/"+on.getPath()+".png");}RenderType[] levels=null;if(f.has("levels")){levels=new RenderType[f.getAsJsonArray("levels").size()];for(int i=0;i<levels.length;i++){var level=ResourceLocation.parse(f.getAsJsonArray("levels").get(i).getAsString());levels[i]=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(level.getNamespace(),"textures/"+level.getPath()+".png"));}}return new Face(RenderType.entityCutoutNoCull(texture),RenderType.entityCutoutNoCull(item),vertices,rotated,nx,ny,nz,f.has("kind")?f.get("kind").getAsString():"",levels);
    }
    private static void quad(Node n,Face f,net.minecraft.world.level.block.entity.BlockEntity bee,PoseStack pose,MultiBufferSource buffers,int light){
        int docked=0,alarm=0;
        if(bee instanceof net.jucent.createbattlecreatures.combat.ReconStationEntity s){docked=s.displayDocked;alarm=s.displayAlarm;}
        else if(bee instanceof net.jucent.createbattlecreatures.bee.BeePortEntity p)docked=p.displayDocked;
        boolean lit=false;
        if(f.kind.equals("transport_mode")&&bee instanceof net.jucent.createbattlecreatures.transport.TransportStation station)lit=station.localMode();
        if(f.kind.equals("transport_door")&&bee instanceof net.jucent.createbattlecreatures.transport.TransportStation station)lit=station.doorOpen();
        if(f.kind.equals("alarm"))lit=alarm>0;
        if(f.kind.equals("door")){
            if(bee instanceof net.jucent.createbattlecreatures.bee.BeePortEntity p)lit=p.displayDoor;
            else if(bee instanceof net.jucent.createbattlecreatures.combat.ReconStationEntity s)lit=n.bay>=0&&(s.displayDoorMask&(1<<n.bay))!=0;
        }
        if(f.kind.equals("lamp")){
            if(bee instanceof net.jucent.createbattlecreatures.bee.BeePortEntity port&&n.from!=null)lit=port.displayDocked>=1+(n.from[0]>=8?1:0)+(n.from[2]>=8?2:0);
            else lit=docked>=n.lamp;
        }
        var consumer=buffers.getBuffer(f.levels!=null?f.levels[Math.max(0,Math.min(f.levels.length-1,docked))]:lit?f.item:f.normal);
        for(int i=0;i<4;i++){var v=f.vertices[i];var t=f.uv[i];consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(255,255,255,255).setUv(t[0],t[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),f.nx,f.ny,f.nz);}
    }
}
