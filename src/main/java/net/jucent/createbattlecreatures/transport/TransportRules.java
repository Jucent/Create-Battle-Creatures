package net.jucent.createbattlecreatures.transport;

import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.*;

public final class TransportRules {
    public record Settings(double radius,double speed,int transferTicks,int capacity,int expandedCapacity,double magnetRadius,int pathNodes,int pathRadius,int repathTicks,int pickupTicks,int collectionTicks,int stallTicks,int blockedTargetCooldown,double pickupHorizontal,double pickupVertical,int transitLeaseTicks,int maxWaiting,double waitingSpacing,int schemaVersion,double battlefieldRadius,double verticalRange,int cleanupTicks) {
        public Settings(double radius,double speed,int transferTicks,int capacity,int expandedCapacity,double magnetRadius){this(radius,speed,transferTicks,capacity,expandedCapacity,magnetRadius,1024,20,20,10,1200,100,200,.45,.3,60,16,1.5,2,48,24,200);}
        public Settings {
            if(schemaVersion!=2||!Double.isFinite(battlefieldRadius)||battlefieldRadius<4||battlefieldRadius>64||!Double.isFinite(verticalRange)||verticalRange<4||verticalRange>64||cleanupTicks<20||cleanupTicks>2400)throw new IllegalArgumentException("Invalid battlefield collector configuration");
            if(!Double.isFinite(radius)||radius<8||radius>512||!Double.isFinite(speed)||speed<=0||speed>2||transferTicks<1||capacity<1||expandedCapacity<capacity||expandedCapacity>54||!Double.isFinite(magnetRadius)||magnetRadius<1||magnetRadius>16)throw new IllegalArgumentException("Invalid transport configuration");
            if(pathNodes<64||pathNodes>4096||pathRadius<4||pathRadius>32||repathTicks<10||pickupTicks<4||pickupTicks>80||collectionTicks<100)throw new IllegalArgumentException("Invalid Allay flight configuration");
            if(stallTicks<20||blockedTargetCooldown<20||!Double.isFinite(pickupHorizontal)||pickupHorizontal<.1||pickupHorizontal>1||!Double.isFinite(pickupVertical)||pickupVertical<.05||pickupVertical>.5)throw new IllegalArgumentException("Invalid pickup configuration");
            if(transitLeaseTicks<20||transitLeaseTicks>1200||maxWaiting<1||maxWaiting>64||!Double.isFinite(waitingSpacing)||waitingSpacing<1||waitingSpacing>4)throw new IllegalArgumentException("Invalid station entrance configuration");
        }
    }
    private static final java.util.Set<String> REMOVED=java.util.Set.of("altitude","scanTicks","deliveryWaitTicks","meetingTimeoutTicks","meetingSpacing","parcelScale","parcelSwayDegrees","handoffArc");
    public static final Settings config=load();
    private static Settings load(){
        var json=new GsonBuilder().setPrettyPrinting().create();
        var file=FMLPaths.CONFIGDIR.get().resolve("create-bionic-transport.json");
        var defaults=new Settings(48,.3,40,5,10,6);
        try {
            if(Files.exists(file)){
                String original=Files.readString(file);var settings=parse(original);
                var input=com.google.gson.JsonParser.parseString(original).getAsJsonObject();
                if(REMOVED.stream().anyMatch(input::has)){var backup=file.resolveSibling(file.getFileName()+".before-collector");if(!Files.exists(backup))Files.copy(file,backup);}
                if(!input.has("schemaVersion")){var backup=file.resolveSibling(file.getFileName()+".before-combat-v2");if(!Files.exists(backup))Files.copy(file,backup);}
                Files.writeString(file,json.toJson(settings));return settings;
            }
            Files.createDirectories(file.getParent());Files.writeString(file,json.toJson(defaults));return defaults;
        }catch(java.io.IOException e){throw new IllegalStateException("Cannot read transport configuration",e);}
    }
    public static Settings parse(String source){
        var gson=new GsonBuilder().create();var defaults=gson.toJsonTree(new Settings(48,.3,40,5,10,6)).getAsJsonObject();
        var input=com.google.gson.JsonParser.parseString(source).getAsJsonObject();
        if(!input.has("schemaVersion")&&input.has("radius")&&input.get("radius").isJsonPrimitive()&&input.get("radius").getAsJsonPrimitive().isNumber()&&input.get("radius").getAsDouble()==128)input.addProperty("radius",48);
        for(var e:input.entrySet()){
            if(REMOVED.contains(e.getKey()))continue;
            var value=e.getValue();
            if(!defaults.has(e.getKey())||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("Unknown or non-numeric transport setting: "+e.getKey());
            if(!java.util.Set.of("radius","speed","magnetRadius","pickupHorizontal","pickupVertical","waitingSpacing","battlefieldRadius","verticalRange").contains(e.getKey())){
                var number=value.getAsBigDecimal();
                if(number.stripTrailingZeros().scale()>0||number.compareTo(java.math.BigDecimal.valueOf(Integer.MIN_VALUE))<0||number.compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE))>0)throw new IllegalArgumentException("Expected 32-bit integer: "+e.getKey());
            }
            defaults.add(e.getKey(),value);
        }
        return gson.fromJson(defaults,Settings.class);
    }
}
