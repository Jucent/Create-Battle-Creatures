package net.jucent.createbattlecreatures.guardian;

import com.google.gson.*;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.*;
import java.io.IOException;

public final class GuardianRules {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    public record Config(int capacity,int chargeTicks,double lensChargeMultiplier,int recoveryTicks,double cruiseHeight,double range,
                         double burstDamage,double sustainedDamage,int sustainedPulseTicks,int sustainedCellTicks,
                         int breachingPulseTicks,int breachingCellTicks,double breachingDamage,double maxBlockHardness,int maxBlocksPerCell,boolean blockBreaking,
                         double emeraldDamageMultiplier,double emeraldChargeMultiplier,double sustainedMaxMultiplier){}
    public static Config defaults(){return new Config(16,160,.625,24,18,40,48,4,10,600,20,600,15,5,4,true,2,1.5,8);}
    public static Config config=defaults();
    public static Config parse(String json){
        var tree=JsonParser.parseString(json).getAsJsonObject();var base=GSON.toJsonTree(defaults()).getAsJsonObject();
        for(var key:tree.keySet())if(!base.has(key))throw new IllegalArgumentException("Unknown guardian setting: "+key);
        for(var field:base.entrySet()){
            if(!tree.has(field.getKey()))tree.add(field.getKey(),field.getValue());var value=tree.get(field.getKey());
            if(!value.isJsonPrimitive())throw new IllegalArgumentException(field.getKey());
            if(field.getValue().getAsJsonPrimitive().isBoolean()){if(!value.getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException(field.getKey());}
            else if(!value.getAsJsonPrimitive().isNumber()||!Double.isFinite(value.getAsDouble()))throw new IllegalArgumentException(field.getKey());
        }
        for(String key:new String[]{"capacity","chargeTicks","recoveryTicks","sustainedPulseTicks","sustainedCellTicks","breachingPulseTicks","breachingCellTicks","maxBlocksPerCell"}){
            var n=tree.get(key).getAsBigDecimal();if(n.stripTrailingZeros().scale()>0||n.signum()<1||n.compareTo(java.math.BigDecimal.valueOf(12000))>0)throw new IllegalArgumentException(key);
        }
        var c=GSON.fromJson(tree,Config.class);
        range(c.capacity,1,16);range(c.chargeTicks,1,12000);range(c.lensChargeMultiplier,.1,1);range(c.range,8,96);range(c.cruiseHeight,8,48);
        range(c.burstDamage,.1,10000);range(c.sustainedDamage,.1,10000);range(c.breachingDamage,.1,10000);range(c.maxBlockHardness,0,50);
        range(c.emeraldDamageMultiplier,1,10);range(c.emeraldChargeMultiplier,1,10);
        range(c.sustainedMaxMultiplier,1,64);
        range(c.sustainedPulseTicks,10,1200);range(c.breachingPulseTicks,10,1200);range(c.maxBlocksPerCell,1,16);
        range(c.sustainedCellTicks,c.sustainedPulseTicks,12000);range(c.breachingCellTicks,c.breachingPulseTicks,12000);
        if(c.sustainedCellTicks%c.sustainedPulseTicks!=0||c.breachingCellTicks%c.breachingPulseTicks!=0)throw new IllegalArgumentException("Cell duration must be a multiple of pulse interval");
        return c;
    }
    private static void range(double n,double min,double max){if(!Double.isFinite(n)||n<min||n>max)throw new IllegalArgumentException("Invalid guardian setting: "+n);}
    public static void load()throws IOException{load(FMLPaths.CONFIGDIR.get().resolve("create-battle-creatures-guardian.json"));}
    public static void load(Path path)throws IOException{
        Files.createDirectories(path.getParent());if(!Files.exists(path))Files.writeString(path,GSON.toJson(defaults()),StandardOpenOption.CREATE_NEW);
        String original=Files.readString(path);var tree=JsonParser.parseString(original).getAsJsonObject();boolean migrate=false;
        if(!tree.has("emeraldChargeMultiplier"))for(String key:new String[]{"sustainedCellTicks","breachingCellTicks"})
            if(tree.has(key)&&tree.get(key).isJsonPrimitive()&&tree.get(key).getAsJsonPrimitive().isNumber()&&tree.get(key).getAsDouble()==100){tree.addProperty(key,600);migrate=true;}
        var next=parse(migrate?GSON.toJson(tree):original);
        if(migrate){var backup=path.resolveSibling(path.getFileName()+".before-30s");if(!Files.exists(backup))Files.copy(path,backup);tree.addProperty("emeraldDamageMultiplier",next.emeraldDamageMultiplier());tree.addProperty("emeraldChargeMultiplier",next.emeraldChargeMultiplier());if(!tree.has("sustainedMaxMultiplier"))tree.addProperty("sustainedMaxMultiplier",next.sustainedMaxMultiplier());Files.writeString(path,GSON.toJson(tree));}
        if(next.capacity()==4){var backup=path.resolveSibling(path.getFileName()+".before-16-cells");if(!Files.exists(backup))Files.copy(path,backup);tree.addProperty("capacity",16);next=parse(GSON.toJson(tree));Files.writeString(path,GSON.toJson(tree));}
        config=next;
    }
}
