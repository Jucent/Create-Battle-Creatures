package net.jucent.createbattlecreatures.combat;
import java.util.List;
public final class ScoutPatrol {
    public static final int STEPS=6;
    public static ScoutFlight.Point point(double x,double y,double z,int slot,int cursor,double vision,double radius){
        int step=Math.floorMod(cursor,STEPS);
        double angle=slot*Math.PI/2+(step==0?0:step==5?Math.PI/2:(step-1)*Math.PI/6);
        double r=step==0||step==5?Math.min(vision*.5,radius*.15):Math.max(radius*.5,radius-vision*.5);
        return new ScoutFlight.Point(x+Math.cos(angle)*r,y,z+Math.sin(angle)*r);
    }

    public record Area(List<ScoutFlight.Point> route,double reach) {
        public Area {route=List.copyOf(route);if(route.isEmpty())throw new IllegalArgumentException("Empty scout route");}
        private ScoutFlight.Point nearest(ScoutFlight.Point at){
            double bestX=0,bestZ=0,distance=Double.MAX_VALUE;
            for(int i=0;i<route.size();i++){
                var a=route.get(i);var b=route.get((i+1)%route.size());double dx=b.x()-a.x(),dz=b.z()-a.z(),length=dx*dx+dz*dz;
                double t=length==0?0:Math.max(0,Math.min(1,((at.x()-a.x())*dx+(at.z()-a.z())*dz)/length));
                double x=a.x()+dx*t,z=a.z()+dz*t,d=(at.x()-x)*(at.x()-x)+(at.z()-z)*(at.z()-z);
                if(d<distance){distance=d;bestX=x;bestZ=z;}
            }
            return new ScoutFlight.Point(bestX,at.y(),bestZ);
        }
        private double distance(double x,double z){
            double best=Double.MAX_VALUE;
            for(int i=0;i<route.size();i++){
                var a=route.get(i);var b=route.get((i+1)%route.size());double dx=b.x()-a.x(),dz=b.z()-a.z(),length=dx*dx+dz*dz;
                double t=length==0?0:Math.max(0,Math.min(1,((x-a.x())*dx+(z-a.z())*dz)/length));
                double ex=x-a.x()-dx*t,ez=z-a.z()-dz*t;best=Math.min(best,ex*ex+ez*ez);
            }
            return Math.sqrt(best);
        }
        public double distance(ScoutFlight.Point at){return distance(at.x(),at.z());}
        public boolean contains(double x,double z){return distance(x,z)<=reach+1e-6;}
        public ScoutFlight.Point clamp(ScoutFlight.Point at){var p=nearest(at);double d=Math.hypot(at.x()-p.x(),at.z()-p.z());return d<=reach?at:p.lerp(at,reach/d);}
        public boolean permits(ScoutFlight.Point from,ScoutFlight.Point to){
            double limit=Math.max(reach,distance(from));

            int steps=Math.max(1,(int)Math.ceil(Math.hypot(from.x()-to.x(),from.z()-to.z())/.5));
            for(int i=1;i<=steps;i++){double t=(double)i/steps;if(distance(from.x()+(to.x()-from.x())*t,from.z()+(to.z()-from.z())*t)>limit+1e-6)return false;}
            return true;
        }
    }
}
