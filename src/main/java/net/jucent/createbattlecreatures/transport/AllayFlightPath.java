package net.jucent.createbattlecreatures.transport;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Predicate;

public final class AllayFlightPath {
    private record Entry(BlockPos pos,double cost,double score){}
    public record Result(List<Vec3> points,int expanded,boolean reached){}
    public static Result find(Vec3 start,Vec3 goal,int radius,int budget,Predicate<Vec3> clear){
        var origin=BlockPos.containing(start);var target=BlockPos.containing(goal);
        var open=new PriorityQueue<Entry>(Comparator.comparingDouble(Entry::score));
        var costs=new HashMap<BlockPos,Double>();var parents=new HashMap<BlockPos,BlockPos>();var passable=new HashMap<BlockPos,Boolean>();
        costs.put(origin,0d);open.add(new Entry(origin,0,origin.distManhattan(target)));BlockPos best=origin;int count=0;
        while(!open.isEmpty()&&count<budget){
            var entry=open.poll();var p=entry.pos;if(entry.cost>costs.getOrDefault(p,Double.MAX_VALUE))continue;count++;
            if(p.distManhattan(target)<best.distManhattan(target))best=p;
            if(p.equals(target)){best=p;break;}
            for(var direction:net.minecraft.core.Direction.values()){
                var q=p.relative(direction);if(Math.abs(q.getX()-origin.getX())>radius||Math.abs(q.getY()-origin.getY())>radius||Math.abs(q.getZ()-origin.getZ())>radius)continue;
                if(!passable.computeIfAbsent(q,key->clear.test(key.equals(target)?goal:point(key))))continue;
                double cost=entry.cost+1;if(cost>=costs.getOrDefault(q,Double.MAX_VALUE))continue;
                costs.put(q,cost);parents.put(q,p);open.add(new Entry(q,cost,cost+q.distManhattan(target)*1.05));
            }
        }
        var path=new ArrayList<Vec3>();boolean reached=best.equals(target);
        if(!best.equals(origin)){for(var p=best;!p.equals(origin);p=parents.get(p))path.add(p.equals(target)?goal:point(p));Collections.reverse(path);}
        return new Result(List.copyOf(path),count,reached);
    }
    private static Vec3 point(BlockPos p){return new Vec3(p.getX()+.5,p.getY()+.08,p.getZ()+.5);}
}
