package net.jucent.createbattlecreatures.parrot;

import com.google.gson.*;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;

public final class ParrotRules {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    public record Config(double health,double flightSpeed,double combatSpeed,double acceleration,
                         double turnDegrees,double shotConeDegrees,double range,double damage,int intervalTicks,
                         double standoffDistance,double leadTicks,double cruiseHeight,double pursuitRadius,
                         int blockedTicks,int windupTicks,int burstSize,int burstPauseTicks,List<String> flyingEntities,List<String> flyingTags){}
    public static Config defaults(){return new Config(24,3.4,.85,.16,12,50,40,3,6,12,12,8,64,60,4,4,20,
        List.of("minecraft:phantom","minecraft:ghast","minecraft:blaze","minecraft:breeze","minecraft:vex","minecraft:ender_dragon","minecraft:wither"),
        List.of("create_battle_creatures:air_targets"));}
    public static Config config=defaults();
    public static String defaultJson(){return GSON.toJson(defaults());}
    public static Config parse(String json){
        var tree=JsonParser.parseString(json).getAsJsonObject();var base=GSON.toJsonTree(defaults()).getAsJsonObject();
        for(String key:tree.keySet())if(!base.has(key))throw new IllegalArgumentException("Unknown parrot setting: "+key);
        for(var field:base.entrySet()){
            if(!tree.has(field.getKey()))tree.add(field.getKey(),field.getValue().deepCopy());
            var v=tree.get(field.getKey());
            if(field.getValue().isJsonArray()){
                if(!v.isJsonArray())throw new IllegalArgumentException(field.getKey());
                for(var id:v.getAsJsonArray())if(!id.isJsonPrimitive()||!id.getAsJsonPrimitive().isString()||net.minecraft.resources.ResourceLocation.tryParse(id.getAsString())==null)throw new IllegalArgumentException(field.getKey());
            }else if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber()||!Double.isFinite(v.getAsDouble()))throw new IllegalArgumentException(field.getKey());
        }
        for(String key:List.of("intervalTicks","blockedTicks","windupTicks","burstSize","burstPauseTicks")){
            var value=tree.get(key).getAsBigDecimal();if(value.stripTrailingZeros().scale()>0||value.compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE))>0||value.signum()<0)throw new IllegalArgumentException(key);
        }
        var c=GSON.fromJson(tree,Config.class);
        range(c.health,1,10000);range(c.flightSpeed,.1,5);range(c.combatSpeed,.05,1.5);range(c.acceleration,.01,.5);
        range(c.turnDegrees,1,45);range(c.shotConeDegrees,1,60);range(c.range,8,96);range(c.damage,.1,10000);range(c.intervalTicks,2,1200);
        range(c.standoffDistance,2,c.range*.8);range(c.leadTicks,0,40);range(c.cruiseHeight,1,32);range(c.pursuitRadius,8,256);
        range(c.blockedTicks,10,1200);range(c.windupTicks,1,20);range(c.burstSize,1,64);range(c.burstPauseTicks,1,1200);
        return c;
    }
    private static void range(double n,double min,double max){if(!Double.isFinite(n)||n<min||n>max)throw new IllegalArgumentException("Invalid interceptor value: "+n);}
    public static void load()throws IOException{load(FMLPaths.CONFIGDIR.get().resolve("create-battle-creatures-parrot.json"));}
    public static void load(Path path)throws IOException{
        Files.createDirectories(path.getParent());if(!Files.exists(path))Files.writeString(path,defaultJson(),StandardOpenOption.CREATE_NEW);
        var original=Files.readString(path);var next=parse(original);
        var backup=path.resolveSibling(path.getFileName()+".before-ammo-balance-v1");
        if(next.damage()==10&&!Files.exists(backup)){
            var tree=JsonParser.parseString(original).getAsJsonObject();tree.addProperty("damage",defaults().damage());
            var updated=GSON.toJson(tree);next=parse(updated);Files.copy(path,backup);Files.writeString(path,updated);
        }
        var speedBackup=path.resolveSibling(path.getFileName()+".before-interceptor-speed-v1");
        if(!Files.exists(speedBackup)){
            var tree=JsonParser.parseString(Files.readString(path)).getAsJsonObject();var baseline=GSON.toJsonTree(defaults()).getAsJsonObject();boolean updated=false;
            for(var entry:Map.of("flightSpeed",2.4,"combatSpeed",.6,"acceleration",.12).entrySet()){
                var current=tree.get(entry.getKey());
                if(current!=null&&current.getAsDouble()==entry.getValue()){
                    tree.add(entry.getKey(),baseline.get(entry.getKey()));updated=true;
                }
            }
            if(updated){var json=GSON.toJson(tree);next=parse(json);Files.copy(path,speedBackup);Files.writeString(path,json);}
        }
        config=next;
    }
}
