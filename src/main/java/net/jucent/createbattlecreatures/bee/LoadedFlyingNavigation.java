package net.jucent.createbattlecreatures.bee;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.Vec3;
import net.jucent.createbattlecreatures.combat.*;
import java.util.*;

final class LoadedFlyingNavigation extends FlyingPathNavigation {
    private final ScoutNavigation searchOwner=new ScoutNavigation();
    private long nextCorridor;
    private Path corridorPath;
    LoadedFlyingNavigation(Mob mob,Level level){super(mob,level);setCanOpenDoors(false);setCanPassDoors(true);setCanFloat(true);}
    private ScoutCollision space(){return new ScoutCollision((ServerLevel)level,mob.blockPosition(),List.of(mob.position()),mob.getBbWidth()/2+.025,mob.getBbHeight(),mob.getBbWidth()/2);}
    private UUID group(){return mob instanceof MechanicalBee bee?bee.formationFlight():null;}
    private Path corridor(List<ScoutFlight.Point> points,BlockPos target,ScoutCollision terrain){
        if(points.isEmpty())return null;double offset=(int)(mob.getBbWidth()+1)*.5;
        var nodes=new ArrayList<Node>();
        for(var p:points){var node=new Node((int)Math.round(p.x()-offset),(int)Math.round(p.y()),(int)Math.round(p.z()-offset));if(nodes.isEmpty()||!nodes.getLast().equals(node))nodes.add(node);}
        var route=new Path(nodes,target,points.getLast().distance(MechanicalBee.flightPoint(target.getBottomCenter()))<2);var before=MechanicalBee.flightPoint(mob.position());
        for(int i=0;i<route.getNodeCount();i++){var after=MechanicalBee.flightPoint(route.getEntityPosAtNode(mob,i));if(!terrain.clear(before,after))return null;before=after;}
        corridorPath=route;return route;
    }
    private void remember(Path route,BlockPos target){
        if(group()==null||route==null)return;var points=new ArrayList<ScoutFlight.Point>();
        for(int i=route.getNextNodeIndex();i<Math.min(route.getNodeCount(),128);i++)points.add(MechanicalBee.flightPoint(route.getEntityPosAtNode(mob,i)));
        FormationRoutes.get((ServerLevel)level).remember(group(),MechanicalBee.flightPoint(target.getBottomCenter()),points,level.getGameTime());
    }
    @Override protected void followThePath(){
        if(path!=corridorPath){super.followThePath();return;}
        var terrain=space();var from=MechanicalBee.flightPoint(mob.position());
        var next=path.getNextEntityPos(mob);
        if(mob.position().distanceToSqr(next)<.16){
            int index=path.getNextNodeIndex()+1;
            if(index==path.getNodeCount()||terrain.clear(from,MechanicalBee.flightPoint(path.getEntityPosAtNode(mob,index))))path.advance();
        }
        if(!path.isDone()&&!terrain.clear(from,MechanicalBee.flightPoint(path.getNextEntityPos(mob)))){FormationRoutes.get((ServerLevel)level).reject(group());stop();}
    }
    @Override protected Path createPath(Set<BlockPos> targets,int padding,boolean above,int accuracy,float distance){
        if(!(level instanceof ServerLevel sl))return null;
        if(path!=null&&path==corridorPath&&!path.isDone()&&targets.stream().anyMatch(p->p.distSqr(path.getTarget())<=16))return path;
        var target=targets.stream().min(Comparator.comparingDouble(p->p.distToCenterSqr(mob.position()))).orElse(null);
        if(target!=null&&group()!=null){var terrain=space();var shared=FormationRoutes.get(sl).find(group(),MechanicalBee.flightPoint(mob.position()),MechanicalBee.flightPoint(target.getBottomCenter()),sl.getGameTime(),terrain);var route=corridor(shared,target,terrain);if(route!=null)return route;}
        if(target!=null&&sl.getGameTime()>=nextCorridor){
            var terrain=space();var from=MechanicalBee.flightPoint(mob.position());var goal=MechanicalBee.flightPoint(target.getBottomCenter());
            if(!FlightCorridor.direct(from,goal,terrain)){
                if(!terrain.claimSearch(searchOwner,sl.getGameTime()))return null;
                nextCorridor=sl.getGameTime()+40;
                var points=FlightCorridor.find(from,goal,terrain);
                var route=corridor(points,target,terrain);if(route!=null){remember(route,target);return route;}
            }
        }
        BlockPos center=above?mob.blockPosition().above():mob.blockPosition();
        for(int radius=Math.min(40,(int)(distance+padding));radius>=4;radius-=2){
            boolean loaded=true;
            for(int x=(center.getX()-radius)>>4;x<=(center.getX()+radius)>>4&&loaded;x++)for(int z=(center.getZ()-radius)>>4;z<=(center.getZ()+radius)>>4;z++)if(sl.getChunkSource().getChunkNow(x,z)==null){loaded=false;break;}
            if(loaded){var route=super.createPath(targets,0,above,accuracy,radius);if(route!=null)remember(route,route.getTarget());return route;}
        }
        return null;
    }
}
