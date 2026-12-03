package net.jucent.createbattlecreatures.combat;

import java.util.*;

public final class ScoutNavigation {
    public static final int SEARCH_RADIUS=6, SEARCH_NODES=192, RETRY_TICKS=20, PROBE_TICKS=10;
    public static final double LOOKAHEAD=4;

    public static final int HULL_RADIUS=32,HULL_NODES=8192,HULL_SLICE=96;
    public interface Space {
        boolean clear(ScoutFlight.Point from,ScoutFlight.Point to);
        boolean claimSearch(ScoutNavigation requester,long now);
        default double altitude(ScoutFlight.Point point){return point.y();}
        default ScoutFlight.Point atAltitude(ScoutFlight.Point point,double y){return new ScoutFlight.Point(point.x(),y,point.z());}
        default List<ScoutFlight.Point> shared(ScoutFlight.Point from,ScoutFlight.Point goal,long now){return List.of();}
        default void remember(ScoutFlight.Point goal,List<ScoutFlight.Point> route,long now){}
        default void forget(){}
    }
    public record Boundary(Space terrain,double centerX,double centerZ,double radius,ScoutPatrol.Area area,ScoutPatrol.Pursuit pursuit) implements Space {
        public Boundary(Space terrain,double centerX,double centerZ,double radius,ScoutPatrol.Area area){this(terrain,centerX,centerZ,radius,area,null);}
        public boolean claimSearch(ScoutNavigation requester,long now){return terrain.claimSearch(requester,now);}
        public double altitude(ScoutFlight.Point point){return terrain.altitude(point);}
        public ScoutFlight.Point atAltitude(ScoutFlight.Point point,double y){return terrain.atAltitude(point,y);}
        public boolean clear(ScoutFlight.Point from,ScoutFlight.Point to){
            if(pursuit!=null)return pursuit.permits(from,to)&&terrain.clear(from,to);

            double limit=Math.max(radius,Math.hypot(from.x()-centerX,from.z()-centerZ));
            return Math.hypot(to.x()-centerX,to.z()-centerZ)<=limit+1e-6
                &&(area==null||area.permits(from,to))&&terrain.clear(from,to);
        }
        public ScoutFlight.Point clamp(ScoutFlight.Point at){
            if(pursuit!=null)return pursuit.clamp(at);
            double d=Math.hypot(at.x()-centerX,at.z()-centerZ);
            var p=d<=radius?at:new ScoutFlight.Point(centerX+(at.x()-centerX)*radius/d,at.y(),centerZ+(at.z()-centerZ)*radius/d);
            return area==null?p:area.clamp(p);
        }
    }
    private record Cell(int x,int y,int z) {
        ScoutFlight.Point point(ScoutFlight.Point origin){return new ScoutFlight.Point(origin.x()+x,origin.y()+y,origin.z()+z);}
        Cell offset(int[] d){return new Cell(x+d[0],y+d[1],z+d[2]);}
    }
    private record Entry(Cell cell,double cost,double score,long order) {}
    private static final int[][] DIRECTIONS={{0,1,0},{1,0,0},{-1,0,0},{0,0,1},{0,0,-1},{0,-1,0}};
    private final Deque<ScoutFlight.Point> path=new ArrayDeque<>();
    private ScoutFlight.Stage stage;
    private ScoutFlight.Point goal,lastPosition;
    private long nextProbe,nextSearch,nextCorridor;
    private boolean corridor;
    private final boolean hull;
    private Search search;
    private ScoutFlight.Point velocity=new ScoutFlight.Point(0,0,0);
    public ScoutNavigation(){this(false);}
    public ScoutNavigation(boolean hull){this.hull=hull;}
    public void reset(){path.clear();search=null;stage=null;goal=null;lastPosition=null;nextProbe=nextSearch=nextCorridor=0;corridor=false;velocity=new ScoutFlight.Point(0,0,0);}

    public boolean approach(ScoutFlight flight,ScoutFlight.Point destination,double speed,long now,Space space){
        if(hull)return approachHull(flight,destination,speed,now,space);
        if(stage!=flight.stage||goal==null||goal.distance(destination)>LOOKAHEAD
            ||lastPosition!=null&&lastPosition.distance(flight.position)>1e-6){path.clear();corridor=false;nextProbe=now;nextCorridor=now;}
        stage=flight.stage;goal=destination;lastPosition=flight.position;
        if(flight.position.distance(destination)<1e-6)return true;
        if(!corridor&&now>=nextProbe){
            nextProbe=now+PROBE_TICKS;
            var direct=towards(flight.position,destination,LOOKAHEAD);
            if(space.clear(flight.position,direct)){path.clear();path.add(direct);}
        }
        if(path.isEmpty()){path.addAll(space.shared(flight.position,destination,now));corridor=!path.isEmpty();}
        if(path.isEmpty()){
            if(now<nextSearch||!space.claimSearch(this,now))return false;
            nextSearch=now+RETRY_TICKS;
            var limited=bounded(space,SEARCH_NODES*7);
            if(!space.clear(flight.position,flight.position)){
                path.addAll(find(flight.position,towards(flight.position,destination,SEARCH_RADIUS),limited));
                if(path.isEmpty())return false;
            }else
            if(now>=nextCorridor){
                nextCorridor=now+40;path.addAll(FlightCorridor.find(flight.position,destination,limited));corridor=!path.isEmpty();space.remember(destination,List.copyOf(path),now);
                if(path.isEmpty())path.addAll(find(flight.position,towards(flight.position,destination,SEARCH_RADIUS),limited));
                if(path.isEmpty())return false;
            }else{
            nextSearch=now+RETRY_TICKS;
            path.addAll(find(flight.position,towards(flight.position,destination,SEARCH_RADIUS),limited));
            if(path.isEmpty())return false;
            }
        }
        var next=towards(flight.position,path.peekFirst(),speed);

        if(!space.clear(flight.position,next)){space.forget();path.clear();corridor=false;nextProbe=now+1;return false;}
        flight.position=next;lastPosition=next;
        if(next.distance(path.peekFirst())<1e-6){path.removeFirst();if(path.isEmpty()){corridor=false;nextProbe=now+1;}}
        return next.distance(destination)<1e-6;
    }
    private static Space bounded(Space terrain,int limit){
        return new Space(){int remaining=limit;
            public boolean clear(ScoutFlight.Point a,ScoutFlight.Point b){return remaining-->0&&terrain.clear(a,b);}
            public boolean claimSearch(ScoutNavigation n,long now){return false;}
            public double altitude(ScoutFlight.Point p){return terrain.altitude(p);}
            public ScoutFlight.Point atAltitude(ScoutFlight.Point p,double y){return terrain.atAltitude(p,y);}
        };
    }
    private boolean approachHull(ScoutFlight flight,ScoutFlight.Point destination,double speed,long now,Space space){
        if(stage!=flight.stage||goal==null||goal.distance(destination)>LOOKAHEAD
            ||lastPosition!=null&&lastPosition.distance(flight.position)>2)reset();
        stage=flight.stage;goal=destination;lastPosition=flight.position;
        if(flight.position.distance(destination)<1e-6)return true;
        if(!space.clear(flight.position,flight.position)){

            if(now<nextSearch||!space.claimSearch(this,now))return false;
            path.clear();search=null;ScoutFlight.Point escape=null;double best=Double.POSITIVE_INFINITY;
            for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++){
                double length=Math.sqrt(x*x+y*y+z*z);if(length==0)continue;
                var next=new ScoutFlight.Point(flight.position.x()+x*speed/length,flight.position.y()+y*speed/length,flight.position.z()+z*speed/length);
                double distance=next.distance(destination);
                if(distance<best&&space.clear(flight.position,next)){escape=next;best=distance;}
            }
            if(escape==null){nextSearch=now+RETRY_TICKS;return false;}
            flight.position=escape;lastPosition=escape;nextSearch=now;return false;
        }
        if(now>=nextProbe&&(path.isEmpty()||flight.position.distance(destination)<=LOOKAHEAD)){
                nextProbe=now+PROBE_TICKS;
                var direct=towards(flight.position,destination,LOOKAHEAD);
                if(space.clear(flight.position,direct)){path.clear();path.add(direct);search=null;}
        }
        boolean planAhead=false;
        if(path.isEmpty()){var shared=space.shared(flight.position,destination,now);if(!shared.isEmpty()){path.addAll(shared);search=null;}}
        if(search==null&&!path.isEmpty()&&path.size()<3){
            var tail=path.peekLast();var future=towards(tail,destination,LOOKAHEAD);
            if(tail.distance(destination)>LOOKAHEAD){
                if(space.clear(tail,future))path.add(future);else planAhead=true;
            }
        }
        if((search!=null||path.isEmpty()||planAhead)&&now>=nextSearch&&space.claimSearch(this,now)){
            if(search==null){
                var start=path.isEmpty()?flight.position:path.peekLast();
                if(now>=nextCorridor){
                    nextCorridor=now+40;var detour=FlightCorridor.find(start,destination,space);
                    if(!detour.isEmpty()){path.addAll(detour);space.remember(destination,detour,now);}
                    else search=new Search(start,towards(start,destination,HULL_RADIUS));
                    nextSearch=now+1;
                }else search=new Search(start,towards(start,destination,HULL_RADIUS));
            }
            if(search!=null&&now>=nextSearch){
            if(search.advance(space)){
                var result=search.result();var start=search.start;search=null;
                space.remember(destination,result,now);
                if(!path.isEmpty()&&path.peekLast().distance(start)<1e-6)path.addAll(result);
                else if(!install(result,flight.position,space)&&path.isEmpty())nextSearch=now+RETRY_TICKS;
            }
            }
        }
        if(path.isEmpty()){

            velocity=velocity.lerp(new ScoutFlight.Point(0,0,0),.2);
            var next=new ScoutFlight.Point(flight.position.x()+velocity.x(),flight.position.y()+velocity.y(),flight.position.z()+velocity.z());
            if(space.clear(flight.position,next)){flight.position=next;lastPosition=next;}
            else velocity=new ScoutFlight.Point(0,0,0);
            return false;
        }

        var target=path.peekFirst();int look=0;
        for(var point:path){if(++look>4||flight.position.distance(point)>LOOKAHEAD)break;if(space.clear(flight.position,point))target=point;else break;}
        double distance=flight.position.distance(target);
        var desired=towards(new ScoutFlight.Point(0,0,0),new ScoutFlight.Point(target.x()-flight.position.x(),target.y()-flight.position.y(),target.z()-flight.position.z()),Math.min(speed,Math.sqrt(.12*distance)));
        velocity=towards(velocity,velocity.lerp(desired,.4),speed*.2);
        var next=distance<.12?target:new ScoutFlight.Point(flight.position.x()+velocity.x(),flight.position.y()+velocity.y(),flight.position.z()+velocity.z());
        if(!space.clear(flight.position,next)){

            velocity=new ScoutFlight.Point(0,0,0);nextProbe=now+1;
            if(!space.clear(flight.position,towards(flight.position,target,speed))){space.forget();path.clear();search=null;nextSearch=now+1;}
            return false;
        }
        flight.position=next;lastPosition=next;
        while(!path.isEmpty()&&(next.distance(path.peekFirst())<.12||path.peekFirst()!=target)){var removed=path.removeFirst();if(removed==target)break;}
        if(path.isEmpty())nextProbe=now+1;
        return next.distance(destination)<1e-6;
    }
    private boolean install(List<ScoutFlight.Point> route,ScoutFlight.Point from,Space space){

        int first=-1,checks=0;
        for(int i=route.size()-1;i>=0;i--)if(from.distance(route.get(i))<=LOOKAHEAD&&++checks<=4&&space.clear(from,route.get(i))){first=i;break;}
        if(first<0)return false;
        path.clear();for(int i=first;i<route.size();i++)if(from.distance(route.get(i))>.05)path.add(route.get(i));
        return !path.isEmpty();
    }
    private static final class Search {
        final ScoutFlight.Point start,goal;
        final Cell origin=new Cell(0,0,0);
        final PriorityQueue<Entry> open=new PriorityQueue<>(Comparator.comparingDouble(Entry::score).thenComparingLong(Entry::order));
        final Map<Cell,Double> costs=new HashMap<>();final Map<Cell,Cell> parents=new HashMap<>();
        Cell best=origin;double bestDistance;int expanded;long order;
        List<ScoutFlight.Point> route;
        boolean plane;
        Search(ScoutFlight.Point start,ScoutFlight.Point goal){
            this.start=start;this.goal=goal;bestDistance=start.distance(goal);
            plane=Math.abs(start.y()-goal.y())<1e-6;seed();
        }
        void seed(){
            open.clear();costs.clear();parents.clear();best=origin;bestDistance=start.distance(goal);
            costs.put(origin,0d);open.add(new Entry(origin,0,heuristic(start,goal),0));
        }
        boolean advance(Space space){
            int work=0;
            while(!open.isEmpty()&&expanded<(plane?2048:HULL_NODES)&&work++<HULL_SLICE){
                var entry=open.remove();var cell=entry.cell();
                if(entry.cost()>costs.getOrDefault(cell,Double.MAX_VALUE))continue;
                expanded++;var at=cell.point(start);double remaining=at.distance(goal);
                if(remaining<bestDistance){best=cell;bestDistance=remaining;}
                if(remaining<=LOOKAHEAD&&space.clear(at,goal)){
                    route=reconstruct(cell,origin,start,parents);route.add(goal);return true;
                }
                for(var d:DIRECTIONS){
                    if(plane&&d[1]!=0)continue;
                    var next=cell.offset(d);
                    if(Math.abs(next.x())>HULL_RADIUS||Math.abs(next.y())>HULL_RADIUS||Math.abs(next.z())>HULL_RADIUS)continue;
                    double cost=entry.cost()+1;
                    if(cost>=costs.getOrDefault(next,Double.MAX_VALUE)||!space.clear(at,next.point(start)))continue;
                    costs.put(next,cost);parents.put(next,cell);
                    open.add(new Entry(next,cost,cost+heuristic(next.point(start),goal),++order));
                }
            }

            if(plane&&(open.isEmpty()||expanded>=2048)){plane=false;seed();return false;}
            if(!open.isEmpty()&&expanded<HULL_NODES)return false;
            route=bestDistance<start.distance(goal)-1?reconstruct(best,origin,start,parents):List.of();return true;
        }
        List<ScoutFlight.Point> result(){return route;}
    }
    static ScoutFlight.Point towards(ScoutFlight.Point from,ScoutFlight.Point to,double distance){
        double length=from.distance(to);return length<=distance?to:from.lerp(to,distance/length);
    }
    private static double heuristic(ScoutFlight.Point a,ScoutFlight.Point b){return Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())+Math.abs(a.z()-b.z());}
    private static List<ScoutFlight.Point> find(ScoutFlight.Point start,ScoutFlight.Point goal,Space space){
        var origin=new Cell(0,0,0);
        var open=new PriorityQueue<Entry>(Comparator.comparingDouble(Entry::score).thenComparingLong(Entry::order));
        var costs=new HashMap<Cell,Double>();var parents=new HashMap<Cell,Cell>();
        costs.put(origin,0d);open.add(new Entry(origin,0,heuristic(start,goal),0));
        Cell best=origin;double bestDistance=start.distance(goal);int expanded=0;long order=0;
        while(!open.isEmpty()&&expanded<SEARCH_NODES){
            var entry=open.remove();var cell=entry.cell();
            if(entry.cost()>costs.getOrDefault(cell,Double.MAX_VALUE))continue;
            expanded++;var at=cell.point(start);double remaining=at.distance(goal);
            if(remaining<bestDistance){best=cell;bestDistance=remaining;}
            if(remaining<=LOOKAHEAD&&space.clear(at,goal)){
                var result=reconstruct(cell,origin,start,parents);result.add(goal);return result;
            }
            for(var d:DIRECTIONS){
                var next=cell.offset(d);
                if(Math.abs(next.x())>SEARCH_RADIUS||Math.abs(next.y())>SEARCH_RADIUS||Math.abs(next.z())>SEARCH_RADIUS)continue;
                double cost=entry.cost()+1;
                if(cost>=costs.getOrDefault(next,Double.MAX_VALUE)||!space.clear(at,next.point(start)))continue;
                costs.put(next,cost);parents.put(next,cell);
                open.add(new Entry(next,cost,cost+heuristic(next.point(start),goal),++order));
            }
        }

        return reconstruct(best,origin,start,parents);
    }
    private static ArrayList<ScoutFlight.Point> reconstruct(Cell at,Cell origin,ScoutFlight.Point start,Map<Cell,Cell> parents){
        var result=new ArrayList<ScoutFlight.Point>();
        for(var cell=at;!cell.equals(origin);cell=parents.get(cell))result.add(cell.point(start));
        Collections.reverse(result);return result;
    }
}
