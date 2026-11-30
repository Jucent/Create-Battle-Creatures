package net.jucent.createbattlecreatures.assembly;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class DockingAnimation {
    private DockingAnimation() {}
    public static final int FOLD_TICKS=11;
    private static final Map<String,Map<String,Vec3>> FOLDED=load();
    private static Map<String,Map<String,Vec3>> load(){
        try(var in=DockingAnimation.class.getResourceAsStream("/assets/create_battle_creatures/models/entity/docking_poses.json")){
            if(in==null)throw new IllegalStateException("Missing docking poses");
            var json=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
            var models=new HashMap<String,Map<String,Vec3>>();
            for(var model:json.entrySet()){
                var parts=new HashMap<String,Vec3>();
                for(var part:model.getValue().getAsJsonObject().entrySet()){
                    var a=part.getValue().getAsJsonArray();
                    parts.put(part.getKey(),new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble()));
                }
                models.put(model.getKey(),Map.copyOf(parts));
            }
            return Map.copyOf(models);
        }catch(java.io.IOException e){throw new IllegalStateException("Docking poses",e);}
    }
    public static Vec3 folded(String model,String part){
        if(model.startsWith("guardian_sustained"))model="guardian_sustained";
        else if(model.startsWith("guardian_breaching"))model="guardian_breaching";
        else if(model.startsWith("guardian_"))model="focus_guardian";
        return FOLDED.getOrDefault(model,Map.of()).get(part);
    }
    public static double smooth(double t){t=Math.max(0,Math.min(1,t));return t*t*(3-2*t);}
    public static int alignmentTicks(Quaternionf dock){
        var up=dock.transform(new org.joml.Vector3f(0,1,0));
        return Math.max(6,Math.min(26,(int)Math.ceil(26*Math.acos(Math.max(-1,Math.min(1,up.y)))/Math.PI)));
    }
    public static int total(int travel,int align){return Math.max(Math.max(1,travel),2*Math.max(FOLD_TICKS,align));}
    public static double travel(boolean departing,double elapsed,int travel,int align){
        return smooth(elapsed/total(travel,align));
    }
    public static float fold(boolean departing,double elapsed,int travel,int align){

        double t=travel(departing,elapsed,travel,align);
        return (float)(departing?1-smooth(2*t-1):smooth(2*t));
    }
    public static float alignment(boolean departing,double elapsed,int travel,int align){
        return fold(departing,elapsed,travel,align);
    }

    public static int elapsedAt(Vec3 start,Vec3 end,Vec3 position,int travel,int align){
        var delta=end.subtract(start);double length=delta.lengthSqr();
        double progress=length<1e-12?1:Math.max(0,Math.min(1,position.subtract(start).dot(delta)/length));
        double low=0,high=1;for(int i=0;i<24;i++){double middle=(low+high)/2;if(smooth(middle)<progress)low=middle;else high=middle;}
        return (int)Math.round((low+high)*.5*total(travel,align));
    }
    public static Quaternionf upright(float yaw){return new Quaternionf().rotationY((float)Math.toRadians(180-yaw));}
    public static Quaternionf attitude(Quaternionf dock,float yaw,float amount){
        var start=upright(yaw);var end=new Quaternionf(dock).normalize();double dot=start.dot(end);

        if(Math.abs(dot)<1e-6){
            var relative=new Quaternionf(start).conjugate().mul(end);
            float axis=Math.abs(relative.z)>1e-6?relative.z:Math.abs(relative.x)>1e-6?relative.x:relative.y;
            if(axis<0)end.set(-end.x,-end.y,-end.z,-end.w);
            dot=0;
        }else if(dot<0){end.set(-end.x,-end.y,-end.z,-end.w);dot=-dot;}
        double t=Math.max(0,Math.min(1,amount)),a=1-t,b=t;
        if(dot<.9995){double angle=Math.acos(Math.max(0,Math.min(1,dot))),sin=Math.sin(angle);a=Math.sin((1-t)*angle)/sin;b=Math.sin(t*angle)/sin;}
        return new Quaternionf((float)(start.x*a+end.x*b),(float)(start.y*a+end.y*b),(float)(start.z*a+end.z*b),(float)(start.w*a+end.w*b)).normalize();
    }

    public static final class Orientation {
        private Quaternionf previous,current;
        public void tick(Quaternionf target){previous=current;current=new Quaternionf(target);if(previous==null)previous=new Quaternionf(target);}
        public Quaternionf sample(float partial){return current==null?null:new Quaternionf(previous).slerp(current,Math.max(0,Math.min(1,partial)));}
    }
}
