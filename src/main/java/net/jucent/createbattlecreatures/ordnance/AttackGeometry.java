package net.jucent.createbattlecreatures.ordnance;

import net.minecraft.world.phys.Vec3;
import java.util.function.BiPredicate;
import java.util.function.BiFunction;

public final class AttackGeometry {
    private AttackGeometry() {}
    public record Flank(Vec3 entry,Vec3 release,Vec3 exit,Vec3 direction) {}

    public static boolean rocketReleaseWindow(Vec3 from,Vec3 target,OrdnanceRules.Profile profile){
        Vec3 delta=from.subtract(target);
        double horizontal=Math.min(profile.range(),profile.attackHeight()*1.5);
        return delta.y>=.25&&delta.y<=profile.attackHeight()+2
            &&delta.horizontalDistanceSqr()<=horizontal*horizontal
            &&delta.lengthSqr()<=profile.range()*profile.range();
    }

    public static Vec3 splashVelocity(Vec3 from,Vec3 target,boolean bomb,OrdnanceRules.Profile profile,
                                      BiFunction<Vec3,Vec3,Vec3> hit,BiPredicate<Vec3,Vec3> blastClear){
        return splashVelocity(from,target,bomb,profile,()->hit,blastClear);
    }

    public static Vec3 splashVelocity(Vec3 from,Vec3 target,boolean bomb,OrdnanceRules.Profile profile,
                                      java.util.function.Supplier<BiFunction<Vec3,Vec3,Vec3>> trace, BiPredicate<Vec3,Vec3> blastClear){
        double offset=Math.min(6,profile.radius()*.6),reach=profile.radius()*.8;
        for(int candidate=0;candidate<5;candidate++){
            Vec3 aim=candidate==0?target:target.add(candidate==1?offset:candidate==2?-offset:0,-1.5,candidate==3?offset:candidate==4?-offset:0);
            Vec3 velocity=bomb?bombVelocity(from,aim,profile.speed(),profile.gravity(),profile.lifetimeTicks()):aim.subtract(from).normalize().scale(profile.speed());
            if(velocity==null)continue;
            var hit=trace.get();
            if(!bomb){
                Vec3 contact=hit.apply(from,from.add(velocity.normalize().scale(profile.range())));
                if(contact!=null){Vec3 impact=contact.subtract(velocity.normalize().scale(.05));if(impact.distanceTo(target)<reach&&blastClear.test(impact,target))return velocity;}
                continue;
            }
            Vec3 at=from,v=velocity;
            for(int tick=0;tick<Math.min(48,profile.lifetimeTicks());tick++){
                Vec3 next=at.add(v),contact=hit.apply(at,next);
                if(contact!=null){Vec3 impact=contact.subtract(v.normalize().scale(.05));if(impact.distanceTo(target)<reach&&blastClear.test(impact,target))return velocity;break;}
                if(next.y<target.y-profile.radius()&&v.y<0)break;
                at=next;v=v.add(0,-profile.gravity(),0);
            }
        }
        return null;
    }

    public static Vec3 bombVelocity(Vec3 from,Vec3 target,double speed,double gravity,int lifetime) {
        if(gravity<=0)return target.subtract(from).normalize().scale(speed);
        Vec3 delta=target.subtract(from);
        double previous=error(delta,speed,gravity,1);
        for(int tick=2;tick<=lifetime;tick++) {
            double next=error(delta,speed,gravity,tick);
            if(previous>=0&&next<=0) {
                double lo=tick-1,hi=tick;
                for(int i=0;i<24;i++){double mid=(lo+hi)/2;if(error(delta,speed,gravity,mid)>0)lo=mid;else hi=mid;}
                double t=(lo+hi)/2;
                return new Vec3(delta.x/t,delta.y/t+gravity*(t-1)/2,delta.z/t);
            }
            previous=next;
        }
        return null;
    }
    private static double error(Vec3 delta,double speed,double gravity,double t) {
        double vy=delta.y/t+gravity*(t-1)/2;
        return (delta.x*delta.x+delta.z*delta.z)/(t*t)+vy*vy-speed*speed;
    }
    public static boolean clearTrajectory(Vec3 from,Vec3 target,Vec3 velocity,double gravity,
                                           int lifetime,BiPredicate<Vec3,Vec3> clear) {
        if(velocity==null)return false;
        Vec3 at=from,v=velocity;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<lifetime;i++) {
            Vec3 next=at.add(v);
            double fraction=Math.max(0,Math.min(1,target.subtract(at).dot(v)/Math.max(v.lengthSqr(),1e-9)));
            Vec3 nearest=at.add(v.scale(fraction));
            if(nearest.distanceToSqr(target)<.16)return clear.test(at,nearest);
            if(!clear.test(at,next))return false;
            double distance=nearest.distanceToSqr(target);
            if(distance>best&&v.y<0)return best<.36;
            best=distance;at=next;v=v.add(0,-gravity,0);
        }
        return false;
    }
    public static Flank flank(Vec3 center,Vec3 away,double retreat,double cruise,double eyeHeight,
                              boolean bomb,OrdnanceRules.Profile profile,
                              BiPredicate<Vec3,Vec3> bodyClear,BiPredicate<Vec3,Vec3> rayClear) {
        return flank(center,away,retreat,cruise,eyeHeight,bomb,bodyClear,from->bomb?clearTrajectory(from,center,
            bombVelocity(from,center,profile.speed(),profile.gravity(),profile.lifetimeTicks()),
            profile.gravity(),profile.lifetimeTicks(),rayClear):rayClear.test(from,center),false);
    }
    public static Flank flank(Vec3 center,Vec3 away,double retreat,double cruise,double eyeHeight,boolean bomb,
                              BiPredicate<Vec3,Vec3> bodyClear,java.util.function.Predicate<Vec3> usefulRelease,boolean allowBlind){
        double angle=Math.atan2(away.z,away.x);
        Flank fallback=null;
        int[] turns={0,1,-1,2,-2,3,-3,4};
        for(int turn:turns)for(double height:new double[]{1.25,.25}) {
            double a=angle+turn*Math.PI/4;Vec3 direction=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 release=center.add(direction.scale(bomb?2:8)).add(0,height,0);
            Vec3 entry=center.add(direction.scale(retreat)).add(0,height,0);
            Vec3 high=entry.add(0,cruise-height,0);
            Vec3 origin=release.add(0,eyeHeight,0);
            if(!bodyClear.test(high,entry)||!bodyClear.test(entry,release))continue;
            var flank=new Flank(entry,release,high,direction);
            if(usefulRelease.test(origin))return flank;
            if(allowBlind&&fallback==null)fallback=flank;
        }
        return fallback;
    }
}
