package net.jucent.createbattlecreatures.combat;

import java.util.UUID;

public final class ScoutFlight {
    public enum Stage { DOCKED, TAKEOFF, OUTBOUND, PATROL, TRACKING, RETURNING, LANDING }
    public record Point(double x,double y,double z) {
        public double distance(Point p){double a=x-p.x,b=y-p.y,c=z-p.z;return Math.sqrt(a*a+b*b+c*c);}
        public Point lerp(Point p,double t){return new Point(x+(p.x-x)*t,y+(p.y-y)*t,z+(p.z-z)*t);}
    }
    public Stage stage=Stage.DOCKED;
    public Point position,from,to;
    public int elapsed,duration;
    public UUID task;
    public boolean virtualReturning;

    public Point dockOrigin;
    public UUID dockShip;
    public int dockTravel,dockAlign;
    public float dockYaw,dockEntryFold,dockEntryAlignment;
    public org.joml.Quaternionf dockPose;
    public ScoutFlight(Point at){position=at;from=at;to=at;}
    public boolean visible(){return stage!=Stage.DOCKED;}
    public boolean scanning(){return stage==Stage.OUTBOUND||stage==Stage.PATROL||stage==Stage.TRACKING;}
    public void transition(Stage next,Point destination,int ticks){
        float fold=0,alignment=0;
        if(next==Stage.LANDING&&stage==Stage.TAKEOFF&&dockTravel>0){fold=dockingFold();alignment=dockingAlignment();}
        stage=next;from=position;to=destination;elapsed=0;duration=Math.max(1,ticks);dockOrigin=null;dockTravel=0;dockPose=null;dockEntryFold=fold;dockEntryAlignment=alignment;
    }
    public float dockingFold(){
        if(dockTravel==0)return stage==Stage.TAKEOFF?1:dockEntryFold;
        float value=net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(stage==Stage.TAKEOFF,elapsed,dockTravel,dockAlign);
        return stage==Stage.LANDING?dockEntryFold+(1-dockEntryFold)*value:value;
    }
    public float dockingAlignment(){
        if(dockTravel==0)return stage==Stage.TAKEOFF?1:dockEntryAlignment;
        float value=net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(stage==Stage.TAKEOFF,elapsed,dockTravel,dockAlign);
        return stage==Stage.LANDING?dockEntryAlignment+(1-dockEntryAlignment)*value:value;
    }
    public void returnTo(Point above,Point bay,int ticks){
        if(stage==Stage.DOCKED||stage==Stage.LANDING)return;

        double dx=above.x()-bay.x(),dy=above.y()-bay.y(),dz=above.z()-bay.z(),length=dx*dx+dy*dy+dz*dz;
        double t=length<1e-12?0:((position.x()-bay.x())*dx+(position.y()-bay.y())*dy+(position.z()-bay.z())*dz)/length;
        if(t>=-1e-6&&t<=1+1e-6&&position.distance(bay.lerp(above,Math.max(0,Math.min(1,t))))<1e-6)
            transition(Stage.LANDING,bay,ticks);
        else stage=Stage.RETURNING;
    }
    public boolean advanceTransition(){return advanceTransition((a,b)->true);}
    public boolean advanceTransition(java.util.function.BiPredicate<Point,Point> clear){
        double t=Math.min(1,(double)(elapsed+1)/duration);var next=t>=1?to:from.lerp(to,t*t*(3-2*t));
        if(!clear.test(position,next))return false;
        elapsed++;position=next;return t>=1;
    }
    public boolean approach(Point destination,double speed){double distance=position.distance(destination);if(distance<=speed){position=destination;return true;}position=position.lerp(destination,speed/distance);return false;}
}
