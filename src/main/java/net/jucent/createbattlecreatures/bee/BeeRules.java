package net.jucent.createbattlecreatures.bee;

import com.google.gson.*;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.*;
import java.util.*;

public final class BeeRules {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    public record Bullet(double damage,int intervalTicks,double range,int energyPerShot,double knockback,double blastRadius,int maxPierced,int enabled){}
    public record Liquid(double damage,int fireSeconds,int amountPerPulse,int intervalTicks,double range,int energyPerPulse){}
    public record Config(int scanIntervalTicks,int navigationIntervalTicks,int maxBeesPerPort,double defenseRadius,int batteryCapacity,int idleEnergyPerTick,int rechargePerTick,int tankCapacity,int portTankCapacity,int portEnergyCapacity,int portPullPerTick,int transferItemsPerSecond,double bodyRecoilDegrees,double tailCounterDegrees,double potionDurationScale,double potionInstantStrength,int maxPotionDurationTicks,Map<String,Bullet> ammunition,Map<String,Liquid> fluids,double flightHeight,double flightSpeed,double retreatHealthFraction,double repairHealthPerSecond,int transferFluidPerSecond,int fluidServiceSeconds,int fluidReadyPercent,int airborneIdleTicks,double brassArmorHealthMultiplier,double brassWingSpeedMultiplier,double unarmoredPhantomHealth,int maintenanceTicks,int maintenanceVersion){}
    public static Config defaults(){return new Config(20,10,1,8,200000,1,500,2000,8000,2000000,2000,64,4,11,.25,.1,1200,
        Map.of("create_battle_creatures:bee_dart",new Bullet(5,5,24,0,.15,0,1,1),"create_battle_creatures:explosive_round",new Bullet(7,20,24,0,.4,3,1,1),"create_battle_creatures:penetrating_round",new Bullet(15,40,48,0,.6,0,4,1)),
        Map.of("minecraft:lava",new Liquid(3,3,10,4,8,8),"minecraft:water",new Liquid(1,0,10,4,8,5),"create:potion",new Liquid(0,0,25,10,8,8)),5,1.6,.25,2,1000,3,75,100,1.5,1.2,4,200,2);}
    public static Config config=defaults();
    public static String defaultJson(){
        var tree=GSON.toJsonTree(defaults()).getAsJsonObject();
        for(String key:List.of("batteryCapacity","idleEnergyPerTick","rechargePerTick","portEnergyCapacity","portPullPerTick"))tree.remove(key);
        for(var entry:tree.getAsJsonObject("ammunition").entrySet())entry.getValue().getAsJsonObject().remove("energyPerShot");
        for(var entry:tree.getAsJsonObject("fluids").entrySet())entry.getValue().getAsJsonObject().remove("energyPerPulse");
        return GSON.toJson(tree);
    }
    private static void require(boolean ok,String why){if(!ok)throw new IllegalArgumentException(why);}
    private static void number(double n,double min,double max,String key){require(Double.isFinite(n)&&n>=min&&n<=max,key);}
    public static Config parse(String json){
        JsonObject tree=JsonParser.parseString(json).getAsJsonObject(),defaults=GSON.toJsonTree(defaults()).getAsJsonObject();
        migrateAmmoIds(tree);
        for(var e:tree.entrySet())require(defaults.has(e.getKey()),"Unknown bee setting: "+e.getKey());
        if(tree.has("ammunition")&&tree.get("ammunition").isJsonObject()&&!tree.getAsJsonObject("ammunition").isEmpty()){
            var ammo=tree.getAsJsonObject("ammunition");for(String id:List.of("create_battle_creatures:explosive_round","create_battle_creatures:penetrating_round"))if(!ammo.has(id))ammo.add(id,defaults.getAsJsonObject("ammunition").get(id).deepCopy());
        }
        for(var e:defaults.entrySet())if(!tree.has(e.getKey()))tree.add(e.getKey(),e.getValue());
        for(var e:tree.entrySet())if(!e.getValue().isJsonObject()){
            require(e.getValue().isJsonPrimitive()&&e.getValue().getAsJsonPrimitive().isNumber(),"Expected numeric bee setting: "+e.getKey());
            if(!Set.of("defenseRadius","bodyRecoilDegrees","tailCounterDegrees","potionDurationScale","potionInstantStrength","flightHeight","flightSpeed","retreatHealthFraction","repairHealthPerSecond","brassArmorHealthMultiplier","brassWingSpeedMultiplier","unarmoredPhantomHealth").contains(e.getKey()))integerValue(e.getValue(),e.getKey());
        }
        weaponMap(tree,"ammunition",Set.of("damage","intervalTicks","range","energyPerShot","knockback","blastRadius","maxPierced","enabled"),Set.of("damage","range","knockback","blastRadius"));
        weaponMap(tree,"fluids",Set.of("damage","fireSeconds","amountPerPulse","intervalTicks","range","energyPerPulse"),Set.of("damage","range"));
        Config c=GSON.fromJson(tree,Config.class);require(c.ammunition!=null&&c.fluids!=null,"Missing weapon maps");
        number(c.scanIntervalTicks,5,1200,"scanIntervalTicks");number(c.navigationIntervalTicks,2,200,"navigationIntervalTicks");number(c.maxBeesPerPort,1,16,"maxBeesPerPort");number(c.defenseRadius,4,48,"defenseRadius");number(c.batteryCapacity,100,10000000,"batteryCapacity");number(c.idleEnergyPerTick,0,1000,"idleEnergyPerTick");number(c.rechargePerTick,1,100000,"rechargePerTick");number(c.tankCapacity,100,16000,"tankCapacity");number(c.portEnergyCapacity,1000,100000000,"portEnergyCapacity");number(c.portPullPerTick,1,100000,"portPullPerTick");number(c.transferItemsPerSecond,1,256,"transferItemsPerSecond");number(c.bodyRecoilDegrees,0,15,"bodyRecoilDegrees");number(c.tailCounterDegrees,0,30,"tailCounterDegrees");
        number(c.portTankCapacity,100,64000,"portTankCapacity");number(c.potionDurationScale,0,1,"potionDurationScale");number(c.potionInstantStrength,0,1,"potionInstantStrength");number(c.maxPotionDurationTicks,1,72000,"maxPotionDurationTicks");
        number(c.flightHeight,1,24,"flightHeight");number(c.flightSpeed,.1,4,"flightSpeed");number(c.retreatHealthFraction,.01,.95,"retreatHealthFraction");number(c.repairHealthPerSecond,.1,100,"repairHealthPerSecond");
        number(c.transferFluidPerSecond,1,64000,"transferFluidPerSecond");number(c.fluidServiceSeconds,0,120,"fluidServiceSeconds");number(c.fluidReadyPercent,1,100,"fluidReadyPercent");require(c.ammunition.size()<=128&&c.fluids.size()<=128,"Weapon map too large");
        number(c.airborneIdleTicks,0,1200,"airborneIdleTicks");number(c.brassArmorHealthMultiplier,1,10,"brassArmorHealthMultiplier");number(c.brassWingSpeedMultiplier,1,4,"brassWingSpeedMultiplier");number(c.unarmoredPhantomHealth,1,24,"unarmoredPhantomHealth");number(c.maintenanceTicks,100,12000,"maintenanceTicks");number(c.maintenanceVersion,1,2,"maintenanceVersion");
        for(var e:c.ammunition.entrySet()){id(e.getKey());Bullet b=e.getValue();require(b!=null,"Null bullet");number(b.damage,0,10000,"damage");number(b.intervalTicks,2,1200,"intervalTicks");number(b.range,1,48,"range");number(b.energyPerShot,0,c.batteryCapacity,"energyPerShot");number(b.knockback,0,2,"knockback");number(b.blastRadius,0,8,"blastRadius");number(b.maxPierced,1,16,"maxPierced");number(b.enabled,0,1,"enabled");require(b.blastRadius==0||b.maxPierced==1,"Choose explosive or piercing ammunition");}
        for(var e:c.fluids.entrySet()){id(e.getKey());Liquid f=e.getValue();require(f!=null,"Null liquid");number(f.damage,0,10000,"damage");number(f.fireSeconds,0,60,"fireSeconds");number(f.amountPerPulse,1,c.tankCapacity,"amountPerPulse");number(f.intervalTicks,2,1200,"intervalTicks");number(f.range,1,16,"range");number(f.energyPerPulse,0,c.batteryCapacity,"energyPerPulse");}
        return new Config(c.scanIntervalTicks,c.navigationIntervalTicks,c.maxBeesPerPort,c.defenseRadius,c.batteryCapacity,c.idleEnergyPerTick,c.rechargePerTick,c.tankCapacity,c.portTankCapacity,c.portEnergyCapacity,c.portPullPerTick,c.transferItemsPerSecond,c.bodyRecoilDegrees,c.tailCounterDegrees,c.potionDurationScale,c.potionInstantStrength,c.maxPotionDurationTicks,Map.copyOf(c.ammunition),Map.copyOf(c.fluids),c.flightHeight,c.flightSpeed,c.retreatHealthFraction,c.repairHealthPerSecond,c.transferFluidPerSecond,c.fluidServiceSeconds,c.fluidReadyPercent,c.airborneIdleTicks,c.brassArmorHealthMultiplier,c.brassWingSpeedMultiplier,c.unarmoredPhantomHealth,c.maintenanceTicks,c.maintenanceVersion);
    }
    private static void id(String s){require(s.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"),"Invalid resource ID: "+s);}
    private static void integerValue(JsonElement e,String name){var n=e.getAsBigDecimal();require(n.stripTrailingZeros().scale()<=0&&n.compareTo(java.math.BigDecimal.valueOf(Integer.MIN_VALUE))>=0&&n.compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE))<=0,"Expected 32-bit integer: "+name);}
    private static void weaponMap(JsonObject tree,String name,Set<String> keys,Set<String> doubles){
        require(tree.get(name).isJsonObject(),"Expected weapon map: "+name);
        for(var entry:tree.getAsJsonObject(name).entrySet()){
            require(entry.getValue().isJsonObject(),"Expected weapon profile: "+entry.getKey());var profile=entry.getValue().getAsJsonObject();
            if(name.equals("ammunition")){if(!profile.has("enabled"))profile.addProperty("enabled",1);if(!profile.has("blastRadius"))profile.addProperty("blastRadius",0);if(!profile.has("maxPierced"))profile.addProperty("maxPierced",1);}
            String legacyEnergy=name.equals("ammunition")?"energyPerShot":"energyPerPulse";
            if(!profile.has(legacyEnergy))profile.addProperty(legacyEnergy,0);
            require(profile.keySet().equals(keys),"Weapon profile fields: "+entry.getKey());
            for(var field:profile.entrySet()){var value=field.getValue();require(value.isJsonPrimitive()&&value.getAsJsonPrimitive().isNumber(),"Expected number: "+entry.getKey()+"."+field.getKey());if(!doubles.contains(field.getKey()))integerValue(value,field.getKey());}
        }
    }
    public static void load()throws java.io.IOException{
        load(FMLPaths.CONFIGDIR.get().resolve("create-bionic-tech.json"));
    }
    public static void load(Path file)throws java.io.IOException{
        if(!Files.exists(file)){
            Files.createDirectories(file.getParent());Path legacy=file.resolveSibling("disturbance-bees.json");
            String initial=Files.exists(legacy)?migrateLegacy(Files.readString(legacy)):defaultJson();Files.writeString(file,initial,StandardOpenOption.CREATE_NEW);
        }
        String original=Files.readString(file);Config next=parse(original);
        var tree=JsonParser.parseString(original).getAsJsonObject();
        if(migrateAmmoIds(tree)){
            var backup=file.resolveSibling(file.getFileName()+".before-ammo-namespace-v1");
            if(!Files.exists(backup))Files.copy(file,backup);
            Files.writeString(file,GSON.toJson(tree));
        }
        if(!tree.has("brassArmorHealthMultiplier")||!tree.has("brassWingSpeedMultiplier")||!tree.has("unarmoredPhantomHealth")){
            var backup=file.resolveSibling(file.getFileName()+".before-assembly-v2");if(!Files.exists(backup))Files.copy(file,backup);
            if(!tree.has("brassArmorHealthMultiplier"))tree.addProperty("brassArmorHealthMultiplier",next.brassArmorHealthMultiplier());
            if(!tree.has("brassWingSpeedMultiplier"))tree.addProperty("brassWingSpeedMultiplier",next.brassWingSpeedMultiplier());
            if(!tree.has("unarmoredPhantomHealth"))tree.addProperty("unarmoredPhantomHealth",next.unarmoredPhantomHealth());
            Files.writeString(file,GSON.toJson(tree));
        }
        if(!tree.has("maintenanceTicks")){
            var backup=file.resolveSibling(file.getFileName()+".before-maintenance-v1");if(!Files.exists(backup))Files.copy(file,backup);
            tree.addProperty("maintenanceTicks",next.maintenanceTicks());Files.writeString(file,GSON.toJson(tree));
        }
        if(!tree.has("maintenanceVersion")||tree.get("maintenanceVersion").getAsInt()<2){
            var backup=file.resolveSibling(file.getFileName()+".before-maintenance-v2");if(!Files.exists(backup))Files.copy(file,backup);
            if(tree.get("maintenanceTicks").getAsInt()==1200)tree.addProperty("maintenanceTicks",defaults().maintenanceTicks());
            tree.addProperty("maintenanceVersion",2);Files.writeString(file,GSON.toJson(tree));
        }
        var ammoBackup=file.resolveSibling(file.getFileName()+".before-ammo-balance-v1");
        if(!Files.exists(ammoBackup)&&tree.has("ammunition")){
            var ammo=tree.getAsJsonObject("ammunition");boolean changed=false;
            for(var entry:defaults().ammunition().entrySet())if(ammo.has(entry.getKey())){
                var profile=ammo.getAsJsonObject(entry.getKey());if(!profile.has("damage"))continue;
                double damage=profile.get("damage").getAsDouble();
                boolean old=switch(entry.getKey()){
                    case "create_battle_creatures:bee_dart"->damage==8||damage==4&&next.ammunition().get(entry.getKey()).energyPerShot()==12;
                    case "create_battle_creatures:explosive_round"->damage==12;
                    case "create_battle_creatures:penetrating_round"->damage==48;
                    default->false;
                };
                if(old){profile.addProperty("damage",entry.getValue().damage());changed=true;}
            }
            if(changed){Files.copy(file,ammoBackup);Files.writeString(file,GSON.toJson(tree));}
        }
        config=parse(GSON.toJson(tree));
    }
    private static boolean migrateAmmoIds(JsonObject tree){
        if(!tree.has("ammunition")||!tree.get("ammunition").isJsonObject())return false;
        var ammo=tree.getAsJsonObject("ammunition");boolean changed=false;
        for(String namespace:List.of("create_bionic_tech:","disturbance_value:"))for(String name:List.of("bee_dart","explosive_round","penetrating_round")){
            var profile=ammo.remove(namespace+name);
            if(profile==null)continue;
            String id="create_battle_creatures:"+name;
            if(!ammo.has(id))ammo.add(id,profile);
            changed=true;
        }
        return changed;
    }
    public static String migrateLegacy(String json){return GSON.toJson(parse(json));}
    public static double assemblyHealthMultiplier(boolean phantom,int armor,double baseHealth){
        if(!phantom)return 1;
        if(armor==net.jucent.createbattlecreatures.assembly.AircraftAssembly.NONE)return config.unarmoredPhantomHealth()/baseHealth;
        return armor==net.jucent.createbattlecreatures.assembly.AircraftAssembly.BRASS?config.brassArmorHealthMultiplier():1;
    }

    public static boolean mayOperate(java.util.UUID owner,java.util.UUID player){return player!=null;}
    public static double recoilStep(double value,double velocity){return Math.max(-.08,Math.min(1,value+velocity));}
    public static double recoilVelocity(double value,double velocity){return (velocity-value*.35)*.55;}
    public static double recoilKick(double velocity){return Math.min(.65,velocity+.5);}
}
