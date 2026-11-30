package net.jucent.createbattlecreatures.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.turret.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.io.IOException;
import java.util.*;

public final class ShulkerTurretRenderer implements BlockEntityRenderer<ShulkerTurret> {
    private record Face(float[][] vertices,float[][] uv,float[][] onUv,boolean eye,float x,float y,float z,float cx,float cy,float cz) {}
    private record Node(String name,float[] origin,float[] rotation,List<Face> faces,List<Node> children) {}
    private final List<Node> roots;
    public ShulkerTurretRenderer(BlockEntityRendererProvider.Context context){
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"models/entity/shulker_emplacement.json"))){
            roots=new ArrayList<>();for(var node:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("roots"))roots.add(read(node.getAsJsonObject()));
        }catch(IOException e){throw new IllegalStateException("Missing shulker emplacement mesh",e);}
    }
    private static float[] vector(JsonObject json,String key){
        if(!json.has(key))return new float[]{0,0,0};var array=json.getAsJsonArray(key);return new float[]{array.get(0).getAsFloat(),array.get(1).getAsFloat(),array.get(2).getAsFloat()};
    }
    private static Node read(JsonObject json){
        var children=new ArrayList<Node>();if(json.has("children"))for(var child:json.getAsJsonArray("children"))children.add(read(child.getAsJsonObject()));
        var faces=new ArrayList<Face>();
        if(json.has("faces")){
            float[] a=vector(json,"from"),b=vector(json,"to");
            for(var entry:json.getAsJsonObject("faces").entrySet()){
                float x=0,y=0,z=0;float[][] vertices;
                switch(entry.getKey()){
                    case "north"->{vertices=new float[][]{{b[0],b[1],a[2]},{a[0],b[1],a[2]},{a[0],a[1],a[2]},{b[0],a[1],a[2]}};z=-1;}
                    case "south"->{vertices=new float[][]{{a[0],b[1],b[2]},{b[0],b[1],b[2]},{b[0],a[1],b[2]},{a[0],a[1],b[2]}};z=1;}
                    case "east"->{vertices=new float[][]{{b[0],b[1],b[2]},{b[0],b[1],a[2]},{b[0],a[1],a[2]},{b[0],a[1],b[2]}};x=1;}
                    case "west"->{vertices=new float[][]{{a[0],b[1],a[2]},{a[0],b[1],b[2]},{a[0],a[1],b[2]},{a[0],a[1],a[2]}};x=-1;}
                    case "up"->{vertices=new float[][]{{a[0],b[1],a[2]},{b[0],b[1],a[2]},{b[0],b[1],b[2]},{a[0],b[1],b[2]}};y=1;}
                    case "down"->{vertices=new float[][]{{a[0],a[1],b[2]},{b[0],a[1],b[2]},{b[0],a[1],a[2]},{a[0],a[1],a[2]}};y=-1;}
                    default->throw new IllegalArgumentException(entry.getKey());
                }
                var face=entry.getValue().getAsJsonObject();var raw=face.getAsJsonArray("uv");var size=face.getAsJsonArray("size");float w=size.get(0).getAsFloat(),h=size.get(1).getAsFloat();
                float[][] uv={{raw.get(0).getAsFloat()/w,raw.get(1).getAsFloat()/h},{raw.get(2).getAsFloat()/w,raw.get(1).getAsFloat()/h},{raw.get(2).getAsFloat()/w,raw.get(3).getAsFloat()/h},{raw.get(0).getAsFloat()/w,raw.get(3).getAsFloat()/h}};
                int turns=Math.floorMod(face.get("rotation").getAsInt()/90,4);float[][] rotated=new float[4][];for(int i=0;i<4;i++)rotated[i]=uv[(i+turns)%4];
                var id=ResourceLocation.parse(face.get("texture").getAsString());
                var atlas=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
                var sprite=atlas.apply(id);
                float[][] offUv=atlasUv(sprite,rotated),onUv=face.has("on")?atlasUv(atlas.apply(ResourceLocation.parse(face.get("on").getAsString())),rotated):offUv;
                faces.add(new Face(vertices,offUv,onUv,face.has("kind")&&face.get("kind").getAsString().equals("eye"),x,y,z,
                    (vertices[0][0]+vertices[2][0])*.5f,(vertices[0][1]+vertices[2][1])*.5f,(vertices[0][2]+vertices[2][2])*.5f));
            }
        }
        return new Node(json.get("name").getAsString(),vector(json,"origin"),vector(json,"rotation"),List.copyOf(faces),List.copyOf(children));
    }
    private static float[][] atlasUv(TextureAtlasSprite sprite,float[][] uv){
        var mapped=new float[4][2];for(int i=0;i<4;i++){mapped[i][0]=sprite.getU(uv[i][0]);mapped[i][1]=sprite.getV(uv[i][1]);}return mapped;
    }
    @Override public void render(ShulkerTurret turret,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        float yaw=Mth.rotLerp(partial,turret.previousYaw,turret.yaw),pitch=Mth.lerp(partial,turret.previousPitch,turret.pitch),open=Mth.lerp(partial,turret.previousOpen,turret.open);
        float age=turret.getLevel()==null?1000:turret.getLevel().getGameTime()-turret.shotAt+partial;
        float recoil=age>=0&&age<5?(float)Math.sin(Math.PI*age/5):0;
        pose.pushPose();mount(pose,turret);
        var world=new PoseStack();mount(world,turret);
        var lights=new Long2IntOpenHashMap();lights.defaultReturnValue(-1);
        var consumer=buffers.getBuffer(RenderType.cutoutMipped());
        for(var node:roots)draw(node,pose,world,consumer,turret,lights,light,yaw,pitch,open,recoil,turret.rightBarrel);
        pose.popPose();
    }
    private static void mount(PoseStack pose,ShulkerTurret turret){
        pose.translate(.5,.5,.5);pose.mulPose(TurretFrame.rotation(turret.mount()));pose.translate(0,-.5,0);pose.scale(1/16f,1/16f,1/16f);
    }
    private static float segment(float value,float from,float to){float x=Mth.clamp((value-from)/(to-from),0,1);return x*x*(3-2*x);}
    private static void transform(Node node,PoseStack pose,float yaw,float pitch,float open,float recoil,boolean nextRight){
        if(node.name.startsWith("lid_"))pose.translate(0,-2.75*(1-segment(open,0,TurretFrame.LID_OPEN)),0);
        if(node.name.startsWith("barrel_"))pose.translate(0,0,3.25*(1-segment(open,TurretFrame.LID_OPEN,TurretFrame.BARREL_FRAME_OUT)));
        if(node.name.startsWith("recoil_")){
            boolean firedRight=!nextRight;boolean thisRight=node.name.startsWith("recoil_R_");
            pose.translate(0,0,6.2*(1-segment(open,TurretFrame.BARREL_FRAME_OUT,1))+(firedRight==thisRight?1.05*recoil:0));
        }
        float[] o=node.origin,r=node.rotation;pose.translate(o[0],o[1],o[2]);
        if(r[2]!=0)pose.mulPose(Axis.ZP.rotationDegrees(r[2]));
        if(r[1]!=0||node.name.startsWith("turntable_"))pose.mulPose(Axis.YP.rotationDegrees(r[1]+(node.name.startsWith("turntable_")?yaw:0)));
        if(r[0]!=0||node.name.startsWith("barrel_"))pose.mulPose(Axis.XP.rotationDegrees(r[0]+(node.name.startsWith("barrel_")?pitch:0)));
        pose.translate(-o[0],-o[1],-o[2]);
    }
    private static int sample(Level level,BlockPos pos,Long2IntOpenHashMap cache){
        long key=pos.asLong();int light=cache.get(key);
        if(light<0){light=LevelRenderer.getLightColor(level,pos);cache.put(key,light);}return light;
    }
    private static void draw(Node node,PoseStack pose,PoseStack world,VertexConsumer consumer,ShulkerTurret turret,Long2IntOpenHashMap lights,int fallback,float yaw,float pitch,float open,float recoil,boolean nextRight){
        pose.pushPose();world.pushPose();
        transform(node,pose,yaw,pitch,open,recoil,nextRight);transform(node,world,yaw,pitch,open,recoil,nextRight);
        var normal=new Vector3f();var surface=new Vector3f();var level=turret.getLevel();var origin=turret.getBlockPos();
        for(var face:node.faces){
            world.last().normal().transform(normal.set(face.x,face.y,face.z));normal.normalize();
            boolean luminous=face.eye&&turret.powered;
            int light=fallback;float shade=1;
            if(level!=null){
                world.last().pose().transformPosition(surface.set(face.cx,face.cy,face.cz));surface.fma(.05f,normal);
                var position=BlockPos.containing(origin.getX()+surface.x,origin.getY()+surface.y,origin.getZ()+surface.z);
                light=sample(level,position,lights);
                if(position.equals(origin)){
                    int outward=sample(level,origin.relative(Direction.getNearest(normal.x,normal.y,normal.z)),lights);
                    light=LightTexture.pack(Math.max(LightTexture.block(light),LightTexture.block(outward)),Math.max(LightTexture.sky(light),LightTexture.sky(outward)));
                }
                shade=level.getShade(Direction.getNearest(normal.x,normal.y,normal.z),true);
            }
            if(luminous){light=LightTexture.FULL_BRIGHT;shade=1;}
            int color=Math.round(shade*255);var uv=turret.powered?face.onUv:face.uv;
            for(int i=3;i>=0;i--){float[] v=face.vertices[i],t=uv[i];consumer.addVertex(pose.last(),v[0],v[1],v[2]).setColor(color,color,color,255).setUv(t[0],t[1]).setLight(light).setNormal(pose.last(),face.x,face.y,face.z);}
        }
        for(var child:node.children)draw(child,pose,world,consumer,turret,lights,fallback,yaw,pitch,open,recoil,nextRight);
        world.popPose();pose.popPose();
    }
    @Override public int getViewDistance(){return 96;}
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(ShulkerTurret turret){return new net.minecraft.world.phys.AABB(turret.getBlockPos()).inflate(1);}
}
