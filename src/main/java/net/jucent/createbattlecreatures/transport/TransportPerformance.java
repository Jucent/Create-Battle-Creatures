package net.jucent.createbattlecreatures.transport;

import com.google.gson.*;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.*;

public final class TransportPerformance {
    public record Settings(int collectionPollTicks,int idlePollTicks,
        int inventoryPollTicks,int sharedCellTicks,int cellQueriesPerTick,int candidatesPerCell,
        int collectionStepsPerTick,int pathSearchesPerTick,
        int cacheEntries,int collectionCandidates,int claimTicks) {
        public Settings {
            if(collectionPollTicks<20||collectionPollTicks>1200||
                idlePollTicks<20||idlePollTicks>1200||inventoryPollTicks<10||inventoryPollTicks>200||
                sharedCellTicks<20||sharedCellTicks>1200||cellQueriesPerTick<1||cellQueriesPerTick>32||
                candidatesPerCell<16||candidatesPerCell>1024||collectionStepsPerTick<16||collectionStepsPerTick>4096||
                pathSearchesPerTick<1||pathSearchesPerTick>16||
                cacheEntries<128||cacheEntries>8192||collectionCandidates<8||collectionCandidates>256||claimTicks<40||claimTicks>2400)
                throw new IllegalArgumentException("Invalid transport scheduling configuration");
        }
    }
    public static Settings defaults(){return new Settings(40,20,20,40,4,256,256,2,1024,64,160);}
    public static JsonObject upgrade(JsonObject input){
        var tree=input.deepCopy();
        if(!tree.has("schemaVersion")&&tree.has("routePollTicks")&&tree.has("idlePollTicks")&&tree.has("inventoryPollTicks")&&
            tree.get("routePollTicks").equals(new JsonPrimitive(100))&&tree.get("idlePollTicks").equals(new JsonPrimitive(100))&&tree.get("inventoryPollTicks").equals(new JsonPrimitive(40))){
            tree.addProperty("routePollTicks",20);tree.addProperty("idlePollTicks",20);tree.addProperty("inventoryPollTicks",20);
        }
        if(tree.has("schemaVersion")&&!tree.get("schemaVersion").equals(new JsonPrimitive(2))&&!tree.get("schemaVersion").equals(new JsonPrimitive(3)))throw new IllegalArgumentException("Unsupported transport scheduling schema");
        tree.remove("routePollTicks");tree.remove("routeStepsPerTick");
        tree.addProperty("schemaVersion",3);return tree;
    }
    public static Settings parse(String source){
        var gson=new GsonBuilder().create();var tree=gson.toJsonTree(defaults()).getAsJsonObject();
        for(var e:upgrade(JsonParser.parseString(source).getAsJsonObject()).entrySet()){
            if(e.getKey().equals("schemaVersion"))continue;
            if(!tree.has(e.getKey())||!e.getValue().isJsonPrimitive()||!e.getValue().getAsJsonPrimitive().isNumber()||
                e.getValue().getAsBigDecimal().stripTrailingZeros().scale()>0||
                e.getValue().getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(Integer.MIN_VALUE))<0||
                e.getValue().getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE))>0)
                throw new IllegalArgumentException("Unknown or non-integer transport performance setting: "+e.getKey());
            tree.add(e.getKey(),e.getValue());
        }
        return gson.fromJson(tree,Settings.class);
    }
    public static final Settings config=load();
    private static Settings load(){
        Path path=FMLPaths.CONFIGDIR.get().resolve("create-bionic-transport-performance.json");
        try{
            if(Files.exists(path)){
                var original=JsonParser.parseString(Files.readString(path)).getAsJsonObject();var upgraded=upgrade(original);
                var settings=parse(upgraded.toString());
                if(!original.equals(upgraded)){
                    var backup=path.resolveSibling(path.getFileName()+".before-v3");
                    if(!Files.exists(backup))Files.copy(path,backup);
                    Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(upgraded));
                }
                return settings;
            }
            Files.createDirectories(path.getParent());
            Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(upgrade(new Gson().toJsonTree(defaults()).getAsJsonObject())),StandardOpenOption.CREATE_NEW);
            return defaults();
        }catch(java.io.IOException e){throw new IllegalStateException("Cannot read transport performance configuration",e);}
    }
}
