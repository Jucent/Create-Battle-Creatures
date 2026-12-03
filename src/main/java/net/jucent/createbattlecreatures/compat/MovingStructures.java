package net.jucent.createbattlecreatures.compat;

import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.jucent.createbattlecreatures.combat.ScoutFlight;

public final class MovingStructures {
    private MovingStructures() {}
    public static boolean available(){var mods=net.neoforged.fml.ModList.get();return mods!=null&&mods.isLoaded("sable");}
    public record Frame(Vec3 center,double heading,UUID ship,boolean valid,boolean upright,UnaryOperator<Vec3> project,UnaryOperator<Vec3> unproject) {
        public Vec3 world(Vec3 local){return project.apply(local);}
        public Vec3 local(Vec3 world){return unproject.apply(world);}
        public org.joml.Quaternionf rotation(){
            var x=world(Vec3.ZERO.add(1,0,0)).subtract(world(Vec3.ZERO)).normalize();
            var y=world(Vec3.ZERO.add(0,1,0)).subtract(world(Vec3.ZERO)).normalize();
            var z=world(Vec3.ZERO.add(0,0,1)).subtract(world(Vec3.ZERO)).normalize();
            return new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f((float)x.x,(float)x.y,(float)x.z,(float)y.x,(float)y.y,(float)y.z,(float)z.x,(float)z.y,(float)z.z));
        }
        public Body body(double width,double height){return Body.upright(width,height).rotate(rotation());}
        public Vec3 point(BlockPos port,double x,double y,double z){return world(port.getCenter().add(x,y,z));}
        public Vec3 transition(Vec3 localFrom,Vec3 localTo,double progress){return world(localFrom.lerp(localTo,progress));}
        public Vec3 route(double x,double z){double c=Math.cos(heading),s=Math.sin(heading);return center.add(c*x-s*z,0,s*x+c*z);}
    }

    public record Body(Vec3 center,Vec3 x,Vec3 y,Vec3 z){
        public static Body upright(double width,double height){return new Body(new Vec3(0,height/2,0),new Vec3(width,0,0),new Vec3(0,height/2+.025,0),new Vec3(0,0,width));}
        private static Vec3 rotate(org.joml.Quaternionf q,Vec3 v){var p=q.transform(new org.joml.Vector3f((float)v.x,(float)v.y,(float)v.z));return new Vec3(p.x,p.y,p.z);}
        public Body rotate(org.joml.Quaternionf q){return new Body(rotate(q,center),rotate(q,x),rotate(q,y),rotate(q,z));}
        public Vec3 radii(){return new Vec3(Math.abs(x.x)+Math.abs(y.x)+Math.abs(z.x),Math.abs(x.y)+Math.abs(y.y)+Math.abs(z.y),Math.abs(x.z)+Math.abs(y.z)+Math.abs(z.z));}
    }
    public static Frame frame(Level level,BlockPos pos){
        if(available())return SableAdapter.frame(level,pos);
        return new Frame(pos.getCenter(),0,null,true,true,UnaryOperator.identity(),UnaryOperator.identity());
    }
    public static Vec3 world(Level level,Vec3 pos){return available()?SableAdapter.world(level,pos):pos;}
    public static Vec3 world(Entity entity){return world(entity.level(),entity.position());}

    public static net.minecraft.world.level.chunk.LevelChunk loadedChunk(net.minecraft.server.level.ServerLevel level,BlockPos pos){
        if(available()&&SableAdapter.storage(level,pos))return SableAdapter.loadedChunk(level,pos);
        return level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
    }
    public static net.minecraft.world.level.block.entity.BlockEntity loadedBlockEntity(net.minecraft.server.level.ServerLevel level,BlockPos pos){
        var chunk=loadedChunk(level,pos);return chunk==null?null:chunk.getBlockEntity(pos);
    }
    public static double distanceSquared(Entity entity,Vec3 world){return world(entity).distanceToSqr(world);}
    public interface RaySpace { Vec3 hit(Vec3 from,Vec3 to); }
    public static RaySpace turretRays(net.minecraft.server.level.ServerLevel level,BlockPos self,Vec3 center,double range){
        return filteredRays(level,center,range,(from,to)->new net.jucent.createbattlecreatures.turret.TurretRayContext(self,from,to));
    }
    public static RaySpace filteredRays(net.minecraft.server.level.ServerLevel level,Vec3 center,double range,
        java.util.function.BiFunction<Vec3,Vec3,net.minecraft.world.level.ClipContext> context){
        if(available())return SableAdapter.filteredRays(level,center,range,context);
        return (from,to)->{
            var hit=level.clip(context.apply(from,to));
            return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS?null:hit.getLocation();
        };
    }

    public static boolean escaping(Vec3 from,Vec3 to,net.minecraft.world.phys.AABB box){
        if(!box.contains(from))return false;
        double left=from.x-box.minX,right=box.maxX-from.x,bottom=from.y-box.minY,top=box.maxY-from.y,back=from.z-box.minZ,front=box.maxZ-from.z;
        double nearest=Math.min(Math.min(left,right),Math.min(Math.min(bottom,top),Math.min(back,front)))+1e-7;
        return left<=nearest&&to.x<from.x-1e-7||right<=nearest&&to.x>from.x+1e-7
            ||bottom<=nearest&&to.y<from.y-1e-7||top<=nearest&&to.y>from.y+1e-7
            ||back<=nearest&&to.z<from.z-1e-7||front<=nearest&&to.z>from.z+1e-7;
    }
    public interface Collision {
        boolean clear(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,double halfWidth);
        default boolean clearApproach(ScoutFlight.Point from,ScoutFlight.Point to,double halfWidth){return clear(from,to,true,halfWidth);}
        default boolean clearBody(ScoutFlight.Point from,ScoutFlight.Point to,Body body){return true;}
    }
    public static Collision collision(net.minecraft.server.level.ServerLevel level,BlockPos port,java.util.List<Vec3> nearby){
        return collision(level,port,nearby,.35,.5,.225);
    }
    public static Collision collision(net.minecraft.server.level.ServerLevel level,BlockPos port,java.util.List<Vec3> nearby,double width,double height,double folded){
        return available()?SableAdapter.collision(level,port,nearby,width,height,folded):(from,to,docking,halfWidth)->true;
    }
}
