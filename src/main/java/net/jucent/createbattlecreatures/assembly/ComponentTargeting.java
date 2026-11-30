package net.jucent.createbattlecreatures.assembly;

import com.google.gson.*;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.transport.MechanicalAllay;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ComponentTargeting {
    public enum Part { BODY, WEAPON, ARMOR, WINGS, CARGO, MAGNET, LENS }
    public record View(String model,int weapon,int armor,int wings,int upgrades){}
    public record Pose(double offset,boolean resting,double phase,float landing,net.jucent.createbattlecreatures.parrot.ParrotPose.State parrot,float guardianPitch){
        public Pose(double offset,boolean resting,double phase,float landing,net.jucent.createbattlecreatures.parrot.ParrotPose.State parrot){this(offset,resting,phase,landing,parrot,0);}
        public Pose(double offset,boolean resting,double phase,float landing){this(offset,resting,phase,landing,null);}
    }
    private record Node(String name,String component,AABB bounds,Vector3f origin,Vector3f rotation,List<Node> children){}
    private static final Map<String,List<Node>> MESHES=new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<View,Double> REST_OFFSETS=new java.util.concurrent.ConcurrentHashMap<>();
    public static View view(MechanicalBee bee){return new View(bee.isGuardian()?bee.guardianAssembly().model():bee.isParrot()?"mechanical_parrot":bee.isPhantom()?(bee.mode()==MechanicalBee.ROCKET?"phantom_rocket":"phantom_bomber"):"mechanical_bee",bee.mode(),bee.assembly().armor(),bee.assembly().wings(),0);}
    public static double offset(View view,boolean resting){
        if(view.model.startsWith("guardian_"))return -5.85;
        if(view.model.startsWith("allay")||view.model.equals("mechanical_allay"))return -2;
        if(!resting)return view.model.startsWith("phantom")?2:-4;
        return REST_OFFSETS.computeIfAbsent(view,v->.02-bounds(v,new Pose(0,true,0,0)).minY*16);
    }
    public static boolean component(ItemStack stack){return stack.getItem() instanceof net.jucent.createbattlecreatures.guardian.GuardianComponentItem||stack.getItem() instanceof AssemblyComponentItem||stack.is(BionicTechMod.CARGO_UPGRADE.get())||stack.is(BionicTechMod.MAGNET_UPGRADE.get());}
    public static Part aimed(Entity entity,Player player){
        View view=entity instanceof MechanicalBee bee?view(bee):
            entity instanceof MechanicalAllay allay?new View((allay.upgrades()&2)!=0?"allay_magnet":"mechanical_allay",0,0,0,allay.upgrades()):null;
        if(view==null)return Part.BODY;
        Vec3 from=player.getEyePosition(),to=from.add(player.getViewVector(1).scale(player.entityInteractionRange()));
        var wall=player.level().clip(new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,player));
        if(wall.getType()!=HitResult.Type.MISS)to=wall.getLocation();
        boolean resting=entity instanceof MechanicalBee bee&&bee.restingPose();
        double phase=AircraftPose.phase(entity.level().getGameTime());
        return pick(view,entity.position(),entity.getYRot(),from,to,new Pose(offset(view,resting),resting,phase,entity instanceof MechanicalBee bee?bee.landingProgress():0,entity instanceof MechanicalBee bee&&bee.isParrot()?net.jucent.createbattlecreatures.parrot.ParrotPose.state(bee,0,bee.recoil):null,entity instanceof MechanicalBee bee&&bee.isGuardian()&&!resting?bee.getXRot():0));
    }
    public static Part pick(View view,Vec3 position,float yaw,Vec3 from,Vec3 to){
        return pick(view,position,yaw,from,to,new Pose(offset(view,false),true,0,0));
    }
    public static Part pick(View view,Vec3 position,float yaw,Vec3 from,Vec3 to,Pose pose){
        from=from.subtract(position);to=to.subtract(position);
        Matrix4f matrix=root(view,pose,yaw);
        var best=new Hit();
        for(Node node:mesh(view.model))trace(node,view,pose,matrix,Part.BODY,from,to,best);
        return best.part;
    }
    private static final class Hit {double distance=Double.POSITIVE_INFINITY;Part part=Part.BODY;}
    private static boolean visible(Node n,View v){
        return !(n.component.equals("armor")&&v.armor==0||n.component.equals("wings")&&v.wings==0||n.component.equals("weapon")&&v.weapon==0||
            n.name.equals("docking_gear")||n.name.startsWith("bomb_")||n.name.startsWith("rocket_left_")||n.name.startsWith("rocket_right_")||
            v.weapon==0&&v.model.equals("mechanical_bee")&&Set.of("gun_recoil","背部弹仓盖","弹匣").contains(n.name)||n.name.startsWith("upgrade_vault")&&(v.upgrades&1)==0);
    }
    private static Matrix4f transform(Node n,View v,Pose pose,Matrix4f parent){
        float rx=n.rotation.x,ry=n.rotation.y,rz=n.rotation.z;
        if(v.model.startsWith("guardian_"))ry+=net.jucent.createbattlecreatures.guardian.GuardianPose.tailYaw(n.name,pose.resting,pose.phase);
        if(v.model.equals("mechanical_parrot")){
            var state=pose.parrot!=null?pose.parrot:new net.jucent.createbattlecreatures.parrot.ParrotPose.State(pose.phase/(Math.PI*.8),pose.resting,pose.landing,0,0,0,0);
            var delta=net.jucent.createbattlecreatures.parrot.ParrotPose.delta(n.name,state);var p=delta.position();var r=delta.rotation();
            return new Matrix4f(parent).translate((float)p.x,(float)p.y,(float)p.z).translate(n.origin).rotateZ((float)Math.toRadians(rz+r.z)).rotateY((float)Math.toRadians(ry+r.y)).rotateX((float)Math.toRadians(rx+r.x)).translate(-n.origin.x,-n.origin.y,-n.origin.z);
        }
        double wing=AircraftPose.wingAngle(v.model.startsWith("phantom"),pose.resting,pose.phase,pose.landing);
        if(n.name.startsWith("wing_left_inner")||n.name.equals("wing_left"))rz+=wing;
        if(n.name.startsWith("wing_right_inner")||n.name.equals("wing_right"))rz-=wing;
        if(v.model.startsWith("phantom")&&n.name.startsWith("tail_root")&&!pose.resting)rx+=Math.sin(pose.phase*.1)*3;
        return new Matrix4f(parent).translate(n.origin).rotateZ((float)Math.toRadians(rz)).rotateY((float)Math.toRadians(ry)).rotateX((float)Math.toRadians(rx)).translate(-n.origin.x,-n.origin.y,-n.origin.z);
    }
    public static AABB bounds(View v,Pose pose){
        var points=new double[]{Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        var root=v.model.startsWith("guardian_")?root(v,pose,180):new Matrix4f().scale(1/16f).translate(0,(float)(pose.offset+bob(v,pose)),0);
        for(Node n:mesh(v.model))bounds(n,v,pose,root,points);
        return new AABB(points[0],points[1],points[2],points[3],points[4],points[5]);
    }
    private static void bounds(Node n,View v,Pose pose,Matrix4f parent,double[] points){
        if(!visible(n,v))return;var matrix=transform(n,v,pose,parent);
        if(n.bounds!=null)for(double x:new double[]{n.bounds.minX,n.bounds.maxX})for(double y:new double[]{n.bounds.minY,n.bounds.maxY})for(double z:new double[]{n.bounds.minZ,n.bounds.maxZ}){
            var p=transform(matrix,new Vec3(x,y,z));double[] a={p.x,p.y,p.z};for(int i=0;i<3;i++){points[i]=Math.min(points[i],a[i]);points[i+3]=Math.max(points[i+3],a[i]);}
        }
        for(Node child:n.children)bounds(child,v,pose,matrix,points);
    }
    private static void trace(Node n,View v,Pose pose,Matrix4f parent,Part inherited,Vec3 from,Vec3 to,Hit best){
        if(!visible(n,v))return;
        Part part=switch(n.component){case "head","weapon"->Part.WEAPON;case "lens"->Part.LENS;case "armor"->Part.ARMOR;case "wings"->Part.WINGS;default->inherited;};
        if(n.name.startsWith("upgrade_magnet"))part=Part.MAGNET;
        if(n.name.startsWith("upgrade_vault"))part=Part.CARGO;
        if(v.model.equals("mechanical_bee")&&Set.of("gun_recoil","背部弹仓盖","弹匣").contains(n.name))part=Part.WEAPON;
        Matrix4f matrix=transform(n,v,pose,parent);
        if(n.bounds!=null){
            var inverse=new Matrix4f(matrix).invert();Vec3 a=transform(inverse,from),b=transform(inverse,to);
            var hit=n.bounds.inflate(.01).clip(a,b);
            if(hit.isPresent()){
                double distance=from.distanceToSqr(transform(matrix,hit.get()));
                if(distance<best.distance-1e-7||Math.abs(distance-best.distance)<1e-7&&best.part==Part.BODY){best.distance=distance;best.part=part;}
            }
        }
        for(Node child:n.children)trace(child,v,pose,matrix,part,from,to,best);
    }
    private static Vec3 transform(Matrix4f matrix,Vec3 point){var v=matrix.transformPosition(new Vector3f((float)point.x,(float)point.y,(float)point.z));return new Vec3(v.x,v.y,v.z);}
    private static double bob(View view,Pose pose){return view.model.equals("mechanical_parrot")?0:AircraftPose.bob(pose.resting,pose.phase);}
    private static Matrix4f root(View view,Pose pose,float yaw){
        var matrix=new Matrix4f().rotateY((float)Math.toRadians(180-yaw)).scale(1/16f);
        if(view.model.startsWith("guardian_"))return matrix.translate(0,(float)bob(view,pose),0).translate(0,8.15f,0).rotateX((float)Math.toRadians(-pose.guardianPitch)).translate(0,-8.15f,0).translate(0,(float)pose.offset,0);
        return matrix.translate(0,(float)(pose.offset+bob(view,pose)),0);
    }
    public static Vec3 guardianMuzzle(MechanicalBee bee){return guardianMuzzle(bee,0);}
    public static Vec3 guardianMuzzle(MechanicalBee bee,float partial){
        var aim=bee.guardianPose(partial);
        return guardianMuzzle(bee.guardianAssembly(),bee.position(),aim.yaw(),aim.pitch(),bee.restingPose(),AircraftPose.phase(bee.level().getGameTime()+partial));
    }
    public static Vec3 guardianMuzzle(net.jucent.createbattlecreatures.guardian.GuardianAssembly assembly,Vec3 position,float yaw,float pitch,boolean resting,double phase){
        var view=new View(assembly.model(),1,0,0,0);var pose=new Pose(-5.85,resting,phase,0,null,pitch);
        var matrix=root(view,pose,yaw);
        if(assembly.lens())for(Node node:mesh(view.model)){var muzzle=guardianLens(node,view,pose,matrix);if(muzzle!=null)return position.add(muzzle);}
        for(Node node:mesh(view.model)){var muzzle=guardianOptic(node,view,pose,matrix);if(muzzle!=null)return position.add(muzzle);}
        return position.add(transform(matrix,new Vec3(0,14,-8)));
    }
    private static Vec3 guardianOptic(Node node,View view,Pose pose,Matrix4f parent){
        var matrix=transform(node,view,pose,parent);
        if(node.bounds!=null&&(node.name.startsWith("crystal_玫瑰石英光学晶体")||node.name.equals("sustained_光学窗")||node.name.equals("breach_深置光学窗")||node.name.equals("lens_凸起曲面中心")))return transform(matrix,new Vec3((node.bounds.minX+node.bounds.maxX)/2,(node.bounds.minY+node.bounds.maxY)/2,node.bounds.minZ-.02));
        for(Node child:node.children){var found=guardianOptic(child,view,pose,matrix);if(found!=null)return found;}return null;
    }
    private static Vec3 guardianLens(Node node,View view,Pose pose,Matrix4f parent){
        var matrix=transform(node,view,pose,parent);
        if(node.bounds!=null&&node.name.equals("lens_凸起曲面中心"))return transform(matrix,new Vec3((node.bounds.minX+node.bounds.maxX)/2,(node.bounds.minY+node.bounds.maxY)/2,node.bounds.minZ-.02));
        for(Node child:node.children){var found=guardianLens(child,view,pose,matrix);if(found!=null)return found;}return null;
    }
    public static Vec3 parrotMuzzle(MechanicalBee bee){
        var view=view(bee);var pose=new Pose(offset(view,bee.restingPose()),bee.restingPose(),AircraftPose.phase(bee.level().getGameTime()),bee.landingProgress(),net.jucent.createbattlecreatures.parrot.ParrotPose.state(bee,0,0));
        return bee.position().add(parrotMuzzle(view,pose,bee.getYRot()));
    }
    public static Vec3 parrotMuzzle(View view,Pose pose,float yaw){
        var root=new Matrix4f().rotateY((float)Math.toRadians(180-yaw)).scale(1/16f).translate(0,(float)pose.offset,0);
        for(Node node:mesh(view.model)){var found=muzzle(node,view,pose,root);if(found!=null)return found;}
        throw new IllegalStateException("Parrot muzzle missing");
    }
    private static Vec3 muzzle(Node node,View view,Pose pose,Matrix4f parent){
        var matrix=transform(node,view,pose,parent);
        if(node.name.startsWith("muzzle_inset_"))return transform(matrix,new Vec3((node.bounds.minX+node.bounds.maxX)/2,(node.bounds.minY+node.bounds.maxY)/2,node.bounds.minZ-.02));
        for(Node child:node.children){var found=muzzle(child,view,pose,matrix);if(found!=null)return found;}return null;
    }
    private static List<Node> mesh(String name){return MESHES.computeIfAbsent(name,key->{
        String path="/assets/create_battle_creatures/models/entity/"+key+".json";
        try(var stream=ComponentTargeting.class.getResourceAsStream(path)){
            if(stream==null)throw new IllegalStateException("Missing component mesh: "+path);
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){var result=new ArrayList<Node>();for(var raw:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("roots"))result.add(read(raw.getAsJsonObject()));return List.copyOf(result);}
        }catch(IOException e){throw new IllegalStateException("Cannot read component mesh",e);}
    });}
    private static Vector3f vector(JsonObject node,String key){if(!node.has(key))return new Vector3f();var a=node.getAsJsonArray(key);return new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat());}
    private static Node read(JsonObject node){
        var children=new ArrayList<Node>();if(node.has("children"))for(var child:node.getAsJsonArray("children"))children.add(read(child.getAsJsonObject()));
        var a=vector(node,"from");var b=vector(node,"to");
        return new Node(node.get("name").getAsString(),node.has("component")?node.get("component").getAsString():"",node.has("from")?new AABB(a.x,a.y,a.z,b.x,b.y,b.z):null,vector(node,"origin"),vector(node,"rotation"),List.copyOf(children));
    }
}
