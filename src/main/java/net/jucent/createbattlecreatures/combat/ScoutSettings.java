package net.jucent.createbattlecreatures.combat;
import net.minecraft.nbt.*;
import java.util.*;
public final class ScoutSettings {
    public record RoutePoint(int x,int z){}
    public final Formation formation=new Formation();
    public int priority;
    public boolean automaticFormationName=true;
    public String formationName(String station,int slot){return automaticFormationName?station+"_"+(slot+1):formation.name;}
    public boolean once=true;
    public int promiseTicks=CombatRules.config.reinforcementTicks();
    public String support="create_battle_creatures:mechanical_bee";
    public final List<RoutePoint> route=new ArrayList<>();
    public final List<RoutePoint> fixedRoute=new ArrayList<>();
    public boolean fixed,anchored;
    public double anchorX,anchorY,anchorZ;
    public List<RoutePoint> activeRoute(){return fixed?fixedRoute:route;}
    public void resumeEscort(){fixed=false;cursor=0;taskDeadline=0;}
    public void anchor(double x,double y,double z){anchorX=x;anchorY=y;anchorZ=z;anchored=true;}
    public CompoundTag patrolData(){
        var t=new CompoundTag();t.putBoolean("Fixed",fixed);t.putBoolean("Anchored",anchored);
        t.putDouble("AnchorX",anchorX);t.putDouble("AnchorY",anchorY);t.putDouble("AnchorZ",anchorZ);
        t.put("EscortRoute",points(route));t.put("FixedRoute",points(fixedRoute));return t;
    }
    static ListTag points(List<RoutePoint> route){var list=new ListTag();for(var p:route){var t=new CompoundTag();t.putInt("X",p.x());t.putInt("Z",p.z());list.add(t);}return list;}
    public int cursor;
    public long taskDeadline,cooldownUntil;
    public CompoundTag save(){var t=new CompoundTag();t.put("Formation",formation.save());t.putBoolean("AutomaticFormationName",automaticFormationName);t.putInt("Priority",priority);t.putLong("TaskDeadline",taskDeadline);t.putLong("CooldownUntil",cooldownUntil);t.putBoolean("Once",once);t.putInt("Promise",promiseTicks);t.putString("Support",support);var points=new ListTag();for(var p:route){var v=new CompoundTag();v.putInt("X",p.x);v.putInt("Z",p.z);points.add(v);}t.put("Route",points);t.put("Patrol",patrolData());return t;}
    public void load(CompoundTag t){taskDeadline=Math.max(0,t.getLong("TaskDeadline"));cooldownUntil=Math.max(0,t.getLong("CooldownUntil"));priority=Math.max(0,Math.min(2,t.getInt("Priority")));once=t.getBoolean("Once");promiseTicks=t.contains("Promise")?Math.max(20,Math.min(72000,t.getInt("Promise"))):CombatRules.config.reinforcementTicks();support=t.contains("Support")?t.getString("Support"):"create_battle_creatures:mechanical_bee";if(t.contains("Formation"))formation.load(t.getCompound("Formation"));else {formation.units.clear();formation.count(support,1);}
        automaticFormationName=t.contains("AutomaticFormationName")?t.getBoolean("AutomaticFormationName"):net.jucent.createbattlecreatures.DisplayNames.isDefaultFormation(formation.name);
        route.clear();for(var e:t.getList("Route",Tag.TAG_COMPOUND)){var p=(CompoundTag)e;long x=p.getInt("X"),z=p.getInt("Z");if(route.size()<CombatRules.config.maxRoutePoints()&&(double)x*x+(double)z*z<=CombatRules.config.networkRadius()*CombatRules.config.networkRadius())route.add(new RoutePoint((int)x,(int)z));}cursor=0;
        fixedRoute.clear();fixed=false;anchored=false;
        if(t.contains("Patrol")){
            var patrol=t.getCompound("Patrol");fixed=patrol.getBoolean("Fixed");
            double x=patrol.getDouble("AnchorX"),y=patrol.getDouble("AnchorY"),z=patrol.getDouble("AnchorZ");
            if(patrol.getBoolean("Anchored")&&Double.isFinite(x+y+z)&&Math.abs(x)<30000000&&Math.abs(z)<30000000)anchor(x,y,z);
            for(var raw:patrol.getList("FixedRoute",Tag.TAG_COMPOUND)){
                var p=(CompoundTag)raw;long px=p.getInt("X"),pz=p.getInt("Z");
                if(fixedRoute.size()<CombatRules.config.maxRoutePoints()&&(double)px*px+(double)pz*pz<=Math.pow(CombatRules.config.networkRadius(),2))fixedRoute.add(new RoutePoint((int)px,(int)pz));
            }
        }
    }
}
