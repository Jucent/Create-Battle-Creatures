package net.jucent.createbattlecreatures.combat;

import java.util.*;

public final class FlightCorridor {
    private FlightCorridor(){}
    public static final int PROBES=384;
    private static final int[] LEVELS={0,4,-4,8,-8,12,-12,20,-20,28,-28,32,-32};
    public static boolean direct(ScoutFlight.Point from,ScoutFlight.Point goal,ScoutNavigation.Space space){
        var end=ScoutNavigation.towards(from,goal,32);int steps=Math.max(1,(int)Math.ceil(from.distance(end)/4));var before=from;
        for(int i=1;i<=steps;i++){var next=from.lerp(end,(double)i/steps);if(!space.clear(before,next))return false;before=next;}return true;
    }
    public static List<ScoutFlight.Point> find(ScoutFlight.Point from,ScoutFlight.Point goal,ScoutNavigation.Space space){
        var end=ScoutNavigation.towards(from,goal,32);
        boolean complete=from.distance(goal)<=32;
        int[] remaining={PROBES};
        for(int offset:LEVELS){
            double level=offset<0?Math.min(space.altitude(from),space.altitude(end))+offset:Math.max(space.altitude(from),space.altitude(end))+offset;
            var a=space.atAltitude(from,level);var b=space.atAltitude(end,level);
            var route=new ArrayList<ScoutFlight.Point>();
            if(leg(from,a,space,route,remaining)&&leg(a,b,space,route,remaining)
                &&(!complete||leg(b,goal,space,route,remaining))&&!route.isEmpty())return route;
            if(remaining[0]<=0)break;
        }
        return List.of();
    }
    private static boolean leg(ScoutFlight.Point from,ScoutFlight.Point to,ScoutNavigation.Space space,List<ScoutFlight.Point> route,int[] remaining){
        int steps=(int)Math.ceil(from.distance(to)/4);
        var before=from;
        for(int step=1;step<=steps;step++){
            var next=from.lerp(to,(double)step/steps);
            if(remaining[0]--<=0||!space.clear(before,next))return false;
            route.add(next);before=next;
        }
        return true;
    }
}
