package net.jucent.createbattlecreatures.compat;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.jucent.createbattlecreatures.combat.ScoutFlight;
import java.util.*;

final class SableAdapter {
    static boolean storage(Level level,BlockPos pos){return SubLevelContainer.getContainer(level).inBounds(pos);}
    static net.minecraft.world.level.chunk.LevelChunk loadedChunk(ServerLevel level,BlockPos pos){
        if(!(SableCompanion.INSTANCE.getContaining(level,pos) instanceof SubLevel ship)||ship.isRemoved())return null;
        var plot=ship.getPlot();return plot.getChunk(plot.toLocal(new net.minecraft.world.level.ChunkPos(pos)));
    }
    static Vec3 world(Level level,Vec3 pos){return SableCompanion.INSTANCE.projectOutOfSubLevel(level,pos);}
    static MovingStructures.Frame frame(Level level,BlockPos pos){
        var container=SubLevelContainer.getContainer(level);
        var ship=SableCompanion.INSTANCE.getContaining(level,pos);
        if(ship==null)return new MovingStructures.Frame(pos.getCenter(),0,null,!container.inBounds(pos),true,v->v,v->v);

        var pose=new dev.ryanhcode.sable.companion.math.Pose3d(ship.logicalPose());
        Vec3 forward=pose.transformNormal(new Vec3(0,0,1));
        double yaw=Math.atan2(-forward.x,forward.z);
        Vec3 up=pose.transformNormal(new Vec3(0,1,0)).normalize();
        return new MovingStructures.Frame(pose.transformPosition(pos.getCenter()),yaw,ship.getUniqueId(),true,up.y>.85,pose::transformPosition,pose::transformPositionInverse);
    }
    private record LoadedWorld(ServerLevel level,dev.ryanhcode.sable.sublevel.plot.LevelPlot plot) implements BlockGetter {
        private net.minecraft.world.level.chunk.LevelChunk chunk(BlockPos p){return plot.getChunk(plot.toLocal(new net.minecraft.world.level.ChunkPos(p)));}
        public BlockState getBlockState(BlockPos p){var c=chunk(p);return c==null?Blocks.AIR.defaultBlockState():c.getBlockState(p);}
        public BlockEntity getBlockEntity(BlockPos p){var c=chunk(p);return c==null?null:c.getBlockEntity(p);}
        public FluidState getFluidState(BlockPos p){return getBlockState(p).getFluidState();}
        public int getHeight(){return level.getHeight();}
        public int getMinBuildHeight(){return level.getMinBuildHeight();}
    }
    private record GroundWorld(ServerLevel level) implements BlockGetter {
        private net.minecraft.world.level.chunk.LevelChunk chunk(BlockPos p){return level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);}
        public BlockState getBlockState(BlockPos p){var c=chunk(p);return c==null?Blocks.AIR.defaultBlockState():c.getBlockState(p);}
        public BlockEntity getBlockEntity(BlockPos p){var c=chunk(p);return c==null?null:c.getBlockEntity(p);}
        public FluidState getFluidState(BlockPos p){return getBlockState(p).getFluidState();}
        public int getHeight(){return level.getHeight();}
        public int getMinBuildHeight(){return level.getMinBuildHeight();}
    }
    private record RayShip(Pose3dc pose,AABB bounds,LoadedWorld world) {}
    private static AABB worldBounds(SubLevel ship,Pose3dc pose){
        var b=ship.getPlot().getBoundingBox();if(b==null)return null;
        double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0,x1=Double.NEGATIVE_INFINITY,y1=x1,z1=x1;
        for(int corner=0;corner<8;corner++){
            var point=pose.transformPosition(new Vec3((corner&1)==0?b.minX():b.maxX()+1,(corner&2)==0?b.minY():b.maxY()+1,(corner&4)==0?b.minZ():b.maxZ()+1));
            x0=Math.min(x0,point.x);y0=Math.min(y0,point.y);z0=Math.min(z0,point.z);x1=Math.max(x1,point.x);y1=Math.max(y1,point.y);z1=Math.max(z1,point.z);
        }
        return new AABB(x0,y0,z0,x1,y1,z1);
    }
    static MovingStructures.RaySpace filteredRays(ServerLevel level,Vec3 center,double range,
        java.util.function.BiFunction<Vec3,Vec3,net.minecraft.world.level.ClipContext> context){
        var ships=new ArrayList<RayShip>();var area=new AABB(center,center).inflate(range+2);
        for(SubLevel ship:SubLevelContainer.getContainer(level).getAllSubLevels()){
            if(ship.isRemoved())continue;
            var pose=new dev.ryanhcode.sable.companion.math.Pose3d(ship.logicalPose());
            var bounds=worldBounds(ship,pose);
            if(bounds!=null&&bounds.intersects(area))ships.add(new RayShip(pose,bounds,new LoadedWorld(level,ship.getPlot())));
        }
        var ground=new GroundWorld(level);
        return (from,to)->{
            var hit=ground.clip(context.apply(from,to));
            Vec3 closest=hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS?null:hit.getLocation();
            for(var ship:ships){
                if(!ship.bounds.contains(from)&&!ship.bounds.contains(to)&&ship.bounds.clip(from,to).isEmpty())continue;

                var local=ship.world.clip(context.apply(ship.pose.transformPositionInverse(from),ship.pose.transformPositionInverse(to)));
                if(local.getType()==net.minecraft.world.phys.HitResult.Type.MISS)continue;
                var point=ship.pose.transformPosition(local.getLocation());
                if(closest==null||from.distanceToSqr(point)<from.distanceToSqr(closest))closest=point;
            }
            return closest;
        };
    }
    private record Candidate(Pose3dc pose,AABB bounds,Vec3 wide,Vec3 folded,Vec3 dockWide,LoadedWorld world,Map<BlockPos,List<AABB>> shapes) {}
    static Vec3 localRadii(Pose3dc pose,MovingStructures.Body body){
        Vec3 zero=pose.transformPositionInverse(Vec3.ZERO),x=pose.transformPositionInverse(body.x()).subtract(zero),y=pose.transformPositionInverse(body.y()).subtract(zero),z=pose.transformPositionInverse(body.z()).subtract(zero);
        return new MovingStructures.Body(Vec3.ZERO,x,y,z).radii();
    }
    static Vec3 localRadii(Pose3dc pose,double width){
        return localRadii(pose,width,.275);
    }
    static Vec3 localRadii(Pose3dc pose,double width,double halfHeight){
        double rx=0,ry=0,rz=0;Vec3 zero=pose.transformPositionInverse(Vec3.ZERO);
        for(int i=0;i<8;i++){
            var d=pose.transformPositionInverse(new Vec3((i&1)==0?-width:width,(i&2)==0?-halfHeight:halfHeight,(i&4)==0?-width:width)).subtract(zero);
            rx=Math.max(rx,Math.abs(d.x));ry=Math.max(ry,Math.abs(d.y));rz=Math.max(rz,Math.abs(d.z));
        }
        return new Vec3(rx,ry,rz);
    }
    static boolean intersects(Vec3 from,Vec3 to,AABB box,Vec3 radii){
        var expanded=box.inflate(radii.x-1e-8,radii.y-1e-8,radii.z-1e-8);
        return expanded.contains(from)||expanded.contains(to)||expanded.clip(from,to).isPresent();
    }
    static MovingStructures.Collision collision(ServerLevel level,BlockPos port,List<Vec3> nearby,double bodyWidth,double height,double folded){
        var ships=new ArrayList<Candidate>();
        var frame=frame(level,port);var uprightBody=MovingStructures.Body.upright(bodyWidth,height);
        var dockBody=frame.body(bodyWidth,height);var foldedBody=frame.body(folded,height);

        for(SubLevel ship:SubLevelContainer.getContainer(level).getAllSubLevels()){
            if(ship.isRemoved())continue;
            var pose=new dev.ryanhcode.sable.companion.math.Pose3d(ship.logicalPose());
            var b=ship.getPlot().getBoundingBox();if(b==null)continue;

            double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0,x1=Double.NEGATIVE_INFINITY,y1=x1,z1=x1;
            for(int corner=0;corner<8;corner++){
                var point=pose.transformPosition(new Vec3((corner&1)==0?b.minX():b.maxX()+1,(corner&2)==0?b.minY():b.maxY()+1,(corner&4)==0?b.minZ():b.maxZ()+1));
                x0=Math.min(x0,point.x);y0=Math.min(y0,point.y);z0=Math.min(z0,point.z);x1=Math.max(x1,point.x);y1=Math.max(y1,point.y);z1=Math.max(z1,point.z);
            }
            var bounds=new AABB(x0,y0,z0,x1,y1,z1);
            var reach=bounds.inflate(16);if(nearby.stream().noneMatch(reach::contains))continue;
            ships.add(new Candidate(pose,bounds,localRadii(pose,uprightBody),localRadii(pose,foldedBody),localRadii(pose,dockBody),new LoadedWorld(level,ship.getPlot()),new HashMap<>()));
        }
        return new MovingStructures.Collision(){
            public boolean clear(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,double width){return sweep(from,to,docking,width,true);}
            public boolean clearApproach(ScoutFlight.Point from,ScoutFlight.Point to,double width){return sweep(from,to,true,width,false);}
            public boolean clearBody(ScoutFlight.Point from,ScoutFlight.Point to,MovingStructures.Body body){return sweepBody(from,to,true,body,true,null);}
            private boolean sweep(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,double width,boolean aligned){
                var body=docking&&aligned?(width<bodyWidth-1e-6?foldedBody:dockBody):uprightBody;
                return sweepBody(from,to,docking,body,aligned,width);
            }
            private boolean sweepBody(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,MovingStructures.Body body,boolean aligned,Double width){
            var radius=body.radii();
            var a=new Vec3(from.x(),from.y(),from.z()).add(body.center());var b=new Vec3(to.x(),to.y(),to.z()).add(body.center());
            var swept=new AABB(a,b).inflate(radius.x,radius.y,radius.z);
            for(var ship:ships){
                if(!ship.bounds.intersects(swept))continue;
                Vec3 la=ship.pose.transformPositionInverse(a),lb=ship.pose.transformPositionInverse(b);

                var radii=width==null?localRadii(ship.pose,body):docking&&aligned?(width<bodyWidth-1e-6?ship.folded:ship.dockWide):ship.wide;double rx=radii.x,ry=radii.y,rz=radii.z;
                int x0=(int)Math.floor(Math.min(la.x,lb.x)-rx),x1=(int)Math.floor(Math.max(la.x,lb.x)+rx);
                int y0=(int)Math.floor(Math.min(la.y,lb.y)-ry)-1,y1=(int)Math.floor(Math.max(la.y,lb.y)+ry);
                int z0=(int)Math.floor(Math.min(la.z,lb.z)-rz),z1=(int)Math.floor(Math.max(la.z,lb.z)+rz);
                if((long)(x1-x0+1)*(y1-y0+1)*(z1-z0+1)>4096)return false;
                for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++){
                    var p=new BlockPos(x,y,z);if(docking&&p.equals(port))continue;

                    var boxes=ship.shapes.computeIfAbsent(p,k->ship.world.getBlockState(k).getCollisionShape(ship.world,k,CollisionContext.empty()).toAabbs());
                    for(var box:boxes){var obstacle=box.move(x,y,z);if(intersects(la,lb,obstacle,radii)
                        &&(aligned||!MovingStructures.escaping(la,lb,obstacle.inflate(rx-1e-8,ry-1e-8,rz-1e-8))))return false;}
                }
            }
            return true;
            }
        };
    }
}
