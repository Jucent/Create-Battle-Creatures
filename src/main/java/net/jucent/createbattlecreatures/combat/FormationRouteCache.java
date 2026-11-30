package net.jucent.createbattlecreatures.combat;

import java.util.*;

public final class FormationRouteCache {
    private record Trace(ScoutFlight.Point goal,List<ScoutFlight.Point> points,long until){}
    private final LinkedHashMap<UUID,Trace> traces=new LinkedHashMap<>();
    public void remember(UUID group,ScoutFlight.Point goal,List<ScoutFlight.Point> route,long now){
        if(group==null||route.isEmpty())return;
        traces.put(group,new Trace(goal,List.copyOf(route.subList(0,Math.min(128,route.size()))),now+100));
        if(traces.size()>128)traces.pollFirstEntry();
    }
    public List<ScoutFlight.Point> find(UUID group,ScoutFlight.Point from,ScoutFlight.Point goal,long now,ScoutNavigation.Space space){
        var trace=group==null?null:traces.get(group);
        if(trace==null)return List.of();
        if(now>trace.until){traces.remove(group);return List.of();}
        if(Math.hypot(trace.goal.x()-goal.x(),trace.goal.z()-goal.z())>4||Math.abs(trace.goal.y()-goal.y())>16)return List.of();
        var candidates=new ArrayList<Integer>();
        for(int i=0;i<trace.points.size();i++)if(from.distance(trace.points.get(i))<=4&&from.distance(trace.points.get(i))>.1)candidates.add(i);
        candidates.sort(Comparator.comparingDouble(i->from.distance(trace.points.get(i))));
        for(int n=0;n<Math.min(4,candidates.size());n++){int index=candidates.get(n);if(space.clear(from,trace.points.get(index)))return trace.points.subList(index,trace.points.size());}
        return List.of();
    }
    public void reject(UUID group){traces.remove(group);}
}
