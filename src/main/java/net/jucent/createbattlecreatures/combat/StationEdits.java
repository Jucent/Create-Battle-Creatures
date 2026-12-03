package net.jucent.createbattlecreatures.combat;

import net.minecraft.nbt.*;
import java.util.*;

public final class StationEdits {
    private StationEdits() {}

    public static final class Draft {
        private final Map<Integer,ListTag> routes=new LinkedHashMap<>();
        private final Map<Integer,ListTag> originals=new HashMap<>();
        private CompoundTag formation;
        private final Map<Integer,CompoundTag> patrols=new LinkedHashMap<>(),originalPatrols=new HashMap<>();
        public CompoundTag patrol(int slot,CompoundTag live){return patrols.computeIfAbsent(slot,key->{originalPatrols.put(key,live.copy());return live.copy();});}
        public Map<Integer,CompoundTag> finishPatrols(){
            var changed=new LinkedHashMap<Integer,CompoundTag>();
            patrols.forEach((slot,data)->{if(!data.equals(originalPatrols.get(slot)))changed.put(slot,data.copy());});
            patrols.clear();originalPatrols.clear();return changed;
        }

        public ListTag route(int slot,ListTag live) {
            return routes.computeIfAbsent(slot,key->{originals.put(key,live.copy());return live.copy();});
        }
        public Map<Integer,ListTag> finishRoutes() {
            var changed=new LinkedHashMap<Integer,ListTag>();
            routes.forEach((slot,route)->{if(!route.equals(originals.get(slot)))changed.put(slot,route.copy());});
            routes.clear();originals.clear();return changed;
        }
        public void beginFormation(CompoundTag live) { formation=live.copy(); }
        public CompoundTag formation() { return formation; }
        public CompoundTag finishFormation(boolean confirm) {
            var result=confirm&&formation!=null?formation.copy():null;
            formation=null;return result;
        }
    }

    public static boolean apply(ScoutSettings settings,String kind,CompoundTag data,
                                double radius,int maxPoints,Map<String,Integer> available) {
        if(kind.equals("ROUTE")) {
            if(!(data.get("Route") instanceof ListTag raw)||raw.size()>maxPoints)return false;
            var points=new ArrayList<ScoutSettings.RoutePoint>();
            for(var element:raw) {
                if(!(element instanceof CompoundTag point))return false;
                if(!point.contains("X",Tag.TAG_INT)||!point.contains("Z",Tag.TAG_INT))return false;
                int x=point.getInt("X"),z=point.getInt("Z");
                if((double)x*x+(double)z*z>radius*radius)return false;
                points.add(new ScoutSettings.RoutePoint(x,z));
            }
            settings.route.clear();settings.route.addAll(points);settings.cursor=0;return true;
        }
        if(!kind.equals("FORMATION")||!data.contains("Name",Tag.TAG_STRING)||
            !data.contains("Incomplete",Tag.TAG_BYTE)||!data.contains("Units",Tag.TAG_LIST)||
            data.contains("FollowPatrol")&&!data.contains("FollowPatrol",Tag.TAG_BYTE))return false;
        String name=data.getString("Name").strip();
        if(name.isEmpty()||name.length()>32||name.codePoints().anyMatch(Character::isISOControl))return false;
        var entries=(ListTag)data.get("Units");
        if(entries.size()>18)return false;
        var seen=new HashSet<String>();
        for(var raw:entries) {
            if(!(raw instanceof CompoundTag entry))return false;
            String type=entry.getString("Type");int count=entry.getInt("Count");
            if(!entry.contains("Count",Tag.TAG_INT)||!SupportCatalog.contains(type)||count<1||count>64||
                !seen.add(type)||count>Math.max(available.getOrDefault(type,0),settings.formation.units.getOrDefault(type,0)))return false;
        }
        if(seen.contains(SupportCatalog.GUARDIAN)&&seen.stream().anyMatch(id->SupportCatalog.guardianHead(id)>0))return false;
        var normalized=data.copy();normalized.putString("Name",name);
        settings.formation.load(normalized);settings.automaticFormationName=data.getBoolean("AutomaticName");return true;
    }

    public static boolean patrol(ScoutSettings live,CompoundTag data,CompoundTag snapshot,double radius,int maxPoints,boolean sable){
        if(snapshot==null||!data.hasUUID("EditToken")||!snapshot.hasUUID("EditToken")||!data.getUUID("EditToken").equals(snapshot.getUUID("EditToken")))return false;
        if(!data.contains("Fixed",Tag.TAG_BYTE)||!sable&&data.getBoolean("Fixed")!=live.fixed)return false;
        var escort=validated(data,"EscortRoute",radius,maxPoints);var fixed=validated(data,"FixedRoute",radius,maxPoints);
        if(escort==null||fixed==null)return false;
        live.route.clear();live.route.addAll(escort);live.fixedRoute.clear();live.fixedRoute.addAll(fixed);live.fixed=data.getBoolean("Fixed");
        if((live.fixed||data.getBoolean("Anchored"))&&!live.anchored)live.anchor(snapshot.getDouble("FixedX"),snapshot.getDouble("FixedY"),snapshot.getDouble("FixedZ"));
        live.cursor=0;return true;
    }
    private static List<ScoutSettings.RoutePoint> validated(CompoundTag data,String key,double radius,int maxPoints){
        if(!(data.get(key) instanceof ListTag list)||list.size()>maxPoints)return null;
        var result=new ArrayList<ScoutSettings.RoutePoint>();
        for(var entry:list){if(!(entry instanceof CompoundTag p)||!p.contains("X",Tag.TAG_INT)||!p.contains("Z",Tag.TAG_INT))return null;int x=p.getInt("X"),z=p.getInt("Z");if((double)x*x+(double)z*z>radius*radius)return null;result.add(new ScoutSettings.RoutePoint(x,z));}return result;
    }
}
