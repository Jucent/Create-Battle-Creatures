package net.jucent.createbattlecreatures.combat;

import java.util.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class ScoutCollision implements ScoutNavigation.Space {

    static final double HALF_WIDTH=.65/2+.025, HEIGHT=.5, MARGIN=.025;

    static final double DOCK_HALF_WIDTH=.225;
    static final class SearchBudget {
        private long tick=Long.MIN_VALUE;
        private final LinkedHashMap<ScoutNavigation,Long> waiting=new LinkedHashMap<>();
        boolean claim(ScoutNavigation requester,long now){
            waiting.put(requester,now);
            while(!waiting.isEmpty()&&now-waiting.firstEntry().getValue()>2)waiting.pollFirstEntry();
            if(tick==now||waiting.firstEntry().getKey()!=requester)return false;
            waiting.remove(requester);tick=now;return true;
        }
    }
    private static final Map<ServerLevel,SearchBudget> SEARCH_BUDGET=new WeakHashMap<>();

    private record LoadedWorld(ServerLevel level) implements BlockGetter {
        public BlockState getBlockState(BlockPos pos){var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);return chunk==null?Blocks.BARRIER.defaultBlockState():chunk.getBlockState(pos);}
        public BlockEntity getBlockEntity(BlockPos pos){var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);return chunk==null?null:chunk.getBlockEntity(pos);}
        public FluidState getFluidState(BlockPos pos){return getBlockState(pos).getFluidState();}
        public int getHeight(){return level.getHeight();}
        public int getMinBuildHeight(){return level.getMinBuildHeight();}
    }
    private final BlockGetter world;
    private final Predicate<BlockPos> loaded;
    private final BiPredicate<ScoutNavigation,Long> budget;
    private final BlockPos port;
    private final Map<BlockPos,List<AABB>> shapes=new HashMap<>();
    private net.jucent.createbattlecreatures.compat.MovingStructures.Collision structures=(a,b,d,w)->true;
    private net.jucent.createbattlecreatures.compat.MovingStructures.Frame movingFrame;
    private net.jucent.createbattlecreatures.compat.MovingStructures.Body dockWideBody,dockFoldedBody;
    private double halfWidth=HALF_WIDTH,height=HEIGHT,dockHalfWidth=DOCK_HALF_WIDTH;
    private net.jucent.createbattlecreatures.compat.MovingStructures.Body wideBody=net.jucent.createbattlecreatures.compat.MovingStructures.Body.upright(HALF_WIDTH,HEIGHT),foldedBody=net.jucent.createbattlecreatures.compat.MovingStructures.Body.upright(DOCK_HALF_WIDTH,HEIGHT);
    public ScoutCollision(ServerLevel level,BlockPos port){
        this(new LoadedWorld(level),p->level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null,port,
            (requester,now)->SEARCH_BUDGET.computeIfAbsent(level,key->new SearchBudget()).claim(requester,now));
    }
    public ScoutCollision(ServerLevel level,BlockPos port,List<net.minecraft.world.phys.Vec3> nearby){
        this(level,port,nearby,HALF_WIDTH,HEIGHT,DOCK_HALF_WIDTH);
    }
    public ScoutCollision(ServerLevel level,BlockPos port,List<net.minecraft.world.phys.Vec3> nearby,double width,double bodyHeight,double folded){
        this(level,port);halfWidth=width;height=bodyHeight;dockHalfWidth=folded;var frame=net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,port);var points=new ArrayList<>(nearby);points.add(frame.center());
        wideBody=net.jucent.createbattlecreatures.compat.MovingStructures.Body.upright(halfWidth,height);foldedBody=net.jucent.createbattlecreatures.compat.MovingStructures.Body.upright(dockHalfWidth,height);
        if(frame.ship()!=null)movingFrame=frame;
        structures=net.jucent.createbattlecreatures.compat.MovingStructures.collision(level,port,points,halfWidth,height,dockHalfWidth);
    }
    ScoutCollision(BlockGetter world,Predicate<BlockPos> loaded,BlockPos port,BiPredicate<ScoutNavigation,Long> budget){
        this.world=world;this.loaded=loaded;this.port=port;this.budget=budget;
    }
    @Override public boolean claimSearch(ScoutNavigation requester,long now){return budget.test(requester,now);}
    @Override public boolean clear(ScoutFlight.Point from,ScoutFlight.Point to){return clear(from,to,false,halfWidth);}

    public boolean clearApproach(ScoutFlight.Point from,ScoutFlight.Point to){return clear(from,to,true,halfWidth,false);}

    public boolean clearAnimation(ScoutFlight.Point from,ScoutFlight.Point to,org.joml.Quaternionf before,org.joml.Quaternionf after,float previousFold,float nextFold){
        double width=halfWidth+(dockHalfWidth-halfWidth)*Math.max(0,Math.min(1,Math.min(previousFold,nextFold)));
        var base=net.jucent.createbattlecreatures.compat.MovingStructures.Body.upright(width,height);

        var middle=new org.joml.Quaternionf(before).slerp(after,.5f);var inverse=new org.joml.Quaternionf(middle).conjugate();
        var a=base.rotate(new org.joml.Quaternionf(inverse).mul(before));var b=base.rotate(new org.joml.Quaternionf(inverse).mul(after));var ar=a.radii();var br=b.radii();
        double pad=Math.sqrt(2*width*width+(height+.025)*(height+.025))*(1-Math.min(1,Math.abs(before.dot(after))));
        var low=new net.minecraft.world.phys.Vec3(Math.min(a.center().x-ar.x,b.center().x-br.x)-pad,Math.min(a.center().y-ar.y,b.center().y-br.y)-pad,Math.min(a.center().z-ar.z,b.center().z-br.z)-pad);
        var high=new net.minecraft.world.phys.Vec3(Math.max(a.center().x+ar.x,b.center().x+br.x)+pad,Math.max(a.center().y+ar.y,b.center().y+br.y)+pad,Math.max(a.center().z+ar.z,b.center().z+br.z)+pad);
        var center=low.add(high).scale(.5);var radius=high.subtract(low).scale(.5);
        var body=new net.jucent.createbattlecreatures.compat.MovingStructures.Body(center,new net.minecraft.world.phys.Vec3(radius.x,0,0),new net.minecraft.world.phys.Vec3(0,radius.y,0),new net.minecraft.world.phys.Vec3(0,0,radius.z)).rotate(middle);
        return clearBody(from,to,true,body,true)&&structures.clearBody(from,to,body);
    }
    public boolean clearDock(ScoutFlight.Point from,ScoutFlight.Point to){

        double fromY=from.y(),toY=to.y();
        if(movingFrame!=null){fromY=movingFrame.local(new net.minecraft.world.phys.Vec3(from.x(),from.y(),from.z())).y;toY=movingFrame.local(new net.minecraft.world.phys.Vec3(to.x(),to.y(),to.z())).y;}
        double unfold=port.getY()+1+MARGIN+1e-6;
        if(Math.max(fromY,toY)<=unfold)return clear(from,to,true,dockHalfWidth);
        if(Math.min(fromY,toY)>=unfold)return clear(from,to,true,halfWidth);
        var split=from.lerp(to,(unfold-fromY)/(toY-fromY));
        return clear(from,split,true,fromY<unfold?dockHalfWidth:halfWidth)
            &&clear(split,to,true,toY<unfold?dockHalfWidth:halfWidth);
    }
    private boolean clear(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,double halfWidth){
        return clear(from,to,docking,halfWidth,true);
    }
    private boolean clear(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,double halfWidth,boolean aligned){
        if(!Double.isFinite(from.x()+from.y()+from.z()+to.x()+to.y()+to.z())||from.distance(to)>8)return false;
        boolean folded=halfWidth<this.halfWidth-1e-6;
        if(movingFrame!=null&&docking&&aligned&&dockWideBody==null){var rotation=movingFrame.rotation();dockWideBody=wideBody.rotate(rotation);dockFoldedBody=foldedBody.rotate(rotation);}
        var body=movingFrame!=null&&docking&&aligned?(folded?dockFoldedBody:dockWideBody):folded?foldedBody:wideBody;var radius=body.radii();
        return clearBody(from,to,docking,body,aligned)&&(aligned?structures.clear(from,to,docking,halfWidth):structures.clearApproach(from,to,halfWidth));
    }
    private boolean clearBody(ScoutFlight.Point from,ScoutFlight.Point to,boolean docking,net.jucent.createbattlecreatures.compat.MovingStructures.Body body,boolean aligned){
        if(!Double.isFinite(from.x()+from.y()+from.z()+to.x()+to.y()+to.z())||from.distance(to)>8)return false;
        var radius=body.radii();
        double bottom=Math.min(from.y(),to.y())+body.center().y-radius.y,top=Math.max(from.y(),to.y())+body.center().y+radius.y;
        if(bottom<world.getMinBuildHeight()||top>world.getMaxBuildHeight())return false;
        int minX=(int)Math.floor(Math.min(from.x(),to.x())+body.center().x-radius.x),maxX=(int)Math.floor(Math.max(from.x(),to.x())+body.center().x+radius.x);

        int minY=Math.max(world.getMinBuildHeight(),(int)Math.floor(bottom)-1),maxY=(int)Math.floor(top);
        int minZ=(int)Math.floor(Math.min(from.z(),to.z())+body.center().z-radius.z),maxZ=(int)Math.floor(Math.max(from.z(),to.z())+body.center().z+radius.z);
        for(int x=minX;x<=maxX;x++)for(int y=minY;y<=maxY;y++)for(int z=minZ;z<=maxZ;z++){
            var pos=new BlockPos(x,y,z);
            if(!loaded.test(pos))return false;

            if(docking&&pos.equals(port))continue;
            var boxes=shapes.computeIfAbsent(pos,p->world.getBlockState(p).getCollisionShape(world,p,CollisionContext.empty()).toAabbs());
            for(var box:boxes){var obstacle=box.move(x,y,z);if(intersects(from,to,obstacle,body)
                &&(aligned||!net.jucent.createbattlecreatures.compat.MovingStructures.escaping(
                    new net.minecraft.world.phys.Vec3(from.x(),from.y(),from.z()).add(body.center()),
                    new net.minecraft.world.phys.Vec3(to.x(),to.y(),to.z()).add(body.center()),obstacle.inflate(radius.x-1e-8,radius.y-1e-8,radius.z-1e-8))))return false;}
        }
        return true;
    }
    private boolean intersects(ScoutFlight.Point from,ScoutFlight.Point to,AABB box,net.jucent.createbattlecreatures.compat.MovingStructures.Body body){
        var radius=body.radii();var offset=body.center();
        double enter=0,exit=1;
        for(int axis=0;axis<3;axis++){
            double a=axis==0?from.x()+offset.x:axis==1?from.y()+offset.y:from.z()+offset.z;
            double b=axis==0?to.x()+offset.x:axis==1?to.y()+offset.y:to.z()+offset.z;
            double min=axis==0?box.minX-radius.x:axis==1?box.minY-radius.y:box.minZ-radius.z;
            double max=axis==0?box.maxX+radius.x:axis==1?box.maxY+radius.y:box.maxZ+radius.z;
            double delta=b-a;
            if(Math.abs(delta)<1e-10){if(a<=min+1e-8||a>=max-1e-8)return false;}
            else {double lo=(min-a)/delta,hi=(max-a)/delta;
                enter=Math.max(enter,Math.min(lo,hi));exit=Math.min(exit,Math.max(lo,hi));if(enter>exit)return false;}
        }
        return true;
    }
}
