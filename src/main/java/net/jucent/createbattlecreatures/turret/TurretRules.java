package net.jucent.createbattlecreatures.turret;

import com.google.gson.*;
import java.nio.file.*;
import net.neoforged.fml.loading.FMLPaths;

public final class TurretRules {
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    public record Config(int scanTicks,int supplyTicks,int supplySlotsPerPoll,int transferPerPoll,
        int candidateLimit,double detectionRange,double maximumRange,double minimumElevation,double maximumElevation,
        double yawDegreesPerTick,double pitchDegreesPerTick,double aimToleranceDegrees,
        int deployTicks,int retractTicks,int idleHoldTicks,double damageMultiplier) {}
    public static Config defaults(){return new Config(20,10,8,16,64,24,48,0,42,8,4,1.5,24,28,60,1);}
    public static Config config=defaults();
    public static String defaultJson(){return JSON.toJson(defaults());}
    public static Config parse(String raw) {
        JsonObject tree=JsonParser.parseString(raw).getAsJsonObject(),base=JSON.toJsonTree(defaults()).getAsJsonObject();
        for(var e:tree.entrySet()){
            if(!base.has(e.getKey())||!e.getValue().isJsonPrimitive()||!e.getValue().getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("Invalid turret field: "+e.getKey());
            double value=e.getValue().getAsDouble();if(!Double.isFinite(value))throw new IllegalArgumentException(e.getKey());
            if(java.util.Set.of("scanTicks","supplyTicks","supplySlotsPerPoll","transferPerPoll","candidateLimit","deployTicks","retractTicks","idleHoldTicks").contains(e.getKey())){
                var number=e.getValue().getAsBigDecimal();
                if(number.stripTrailingZeros().scale()>0||number.compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE))>0||number.compareTo(java.math.BigDecimal.valueOf(Integer.MIN_VALUE))<0)throw new IllegalArgumentException("Expected 32-bit integer: "+e.getKey());
            }
        }
        for(var e:base.entrySet())if(!tree.has(e.getKey()))tree.add(e.getKey(),e.getValue());
        Config c=JSON.fromJson(tree,Config.class);
        range(c.scanTicks,5,1200);range(c.supplyTicks,2,1200);range(c.supplySlotsPerPoll,1,64);range(c.transferPerPoll,1,64);range(c.candidateLimit,1,256);
        range(c.detectionRange,2,64);range(c.maximumRange,2,96);range(c.minimumElevation,0,42);range(c.maximumElevation,0,42);
        if(c.maximumElevation<c.minimumElevation||c.detectionRange>c.maximumRange)throw new IllegalArgumentException("Turret range/elevation order");
        range(c.yawDegreesPerTick,.1,30);range(c.pitchDegreesPerTick,.1,15);range(c.aimToleranceDegrees,.1,5);
        range(c.deployTicks,4,200);range(c.retractTicks,4,200);range(c.idleHoldTicks,0,1200);range(c.damageMultiplier,.01,100);
        return c;
    }
    private static void range(double n,double a,double b){if(!Double.isFinite(n)||n<a||n>b)throw new IllegalArgumentException("Turret number outside "+a+".."+b+": "+n);}
    public static void load()throws java.io.IOException {
        Path file=FMLPaths.CONFIGDIR.get().resolve("create-bionic-turret.json");
        if(!Files.exists(file)){Files.createDirectories(file.getParent());Files.writeString(file,defaultJson(),StandardOpenOption.CREATE_NEW);}
        config=parse(Files.readString(file));
    }
}
