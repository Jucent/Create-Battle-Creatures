package net.jucent.createbattlecreatures.ordnance;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class OrdnanceRules {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public record Profile(double damage, double radius, double speed, double gravity,
                          int lifetimeTicks, int fireSeconds, double knockback,
                          boolean terrainDamage, int intervalTicks, double range, int reloadTicks, double retreatDistance, double cruiseHeight, double attackHeight, double recoilVelocity,
                          double recoilPitchDegrees,double recoilOffset) {}
    public record Config(Profile aerialBomb, Profile incendiaryRocket, Profile highExplosiveRocket,
                         Profile incendiaryBomb, Profile armorPiercingBomb) {}
    public static Config config = defaults();

    public static Config defaults() {
        return new Config(
            new Profile(15, 12, .35, .06, 240, 0, .8, false, 60, 48, 60, 24, 18, 6, .03, .6, .05),
            new Profile(6, 4, 1.4, 0, 160, 8, .25, false, 2, 48, 60, 24, 14, 8, .035, 1.2, .1),
            new Profile(6, 6, 1.2, 0, 160, 0, 1, false, 2, 48, 60, 24, 14, 8, .045, 1.4, .12),
            new Profile(6, 6, .35, .06, 240, 10, .4, false, 60, 48, 60, 24, 18, 6, .03, .6, .05),
            new Profile(15, 6, .35, .06, 240, 0, .5, false, 60, 48, 60, 24, 18, 6, .03, .6, .05));
    }

    public static String defaultJson() {
        return GSON.toJson(defaults());
    }

    public static Config parse(String json) {
        JsonObject tree = JsonParser.parseString(json).getAsJsonObject();
        JsonObject defaults = GSON.toJsonTree(defaults()).getAsJsonObject();
        for (String key : tree.keySet()) {
            if (!defaults.has(key)) throw new IllegalArgumentException("Unknown ordnance setting: " + key);
        }
        for (var entry : defaults.entrySet()) {
            if (!tree.has(entry.getKey())) tree.add(entry.getKey(), entry.getValue().deepCopy());
            if (!tree.get(entry.getKey()).isJsonObject()) throw new IllegalArgumentException(entry.getKey());
            var profile = tree.getAsJsonObject(entry.getKey());
            var baseline = entry.getValue().getAsJsonObject();
            if(!profile.has("recoilPitchDegrees")&&profile.has("recoilVelocity")&&profile.get("recoilVelocity").isJsonPrimitive()
                    &&profile.get("recoilVelocity").getAsJsonPrimitive().isNumber()){
                double old=entry.getKey().equals("aerialBomb")?.06:entry.getKey().equals("incendiaryRocket")?.12:.18;
                if(profile.get("recoilVelocity").getAsDouble()==old)profile.add("recoilVelocity",baseline.get("recoilVelocity"));
            }
            if (entry.getKey().equals("aerialBomb") && (legacyBombBalance(profile) || previousBombBalance(profile))) {
                profile.add("damage", baseline.get("damage"));
                profile.add("radius", baseline.get("radius"));
            }
            if(!profile.has("reloadTicks")){
                boolean yellow=entry.getKey().equals("incendiaryRocket");
                boolean red=entry.getKey().equals("highExplosiveRocket");
                if(yellow||red){
                    for(String field : new String[]{"damage","radius","intervalTicks"}){
                        double old=field.equals("damage")?(yellow?12:32):field.equals("radius")?(yellow?3:7):(yellow?30:50);
                        if(profile.has(field)&&profile.get(field).isJsonPrimitive()&&profile.get(field).getAsJsonPrimitive().isNumber()&&profile.get(field).getAsDouble()==old)
                            profile.add(field,baseline.get(field));
                    }
                }
            }
            for (String key : profile.keySet()) {
                if (!baseline.has(key)) throw new IllegalArgumentException("Unknown ordnance field: " + key);
            }
            for (var field : baseline.entrySet()) {
                if (!profile.has(field.getKey())) profile.add(field.getKey(), field.getValue());
                var value = profile.get(field.getKey());
                if (!value.isJsonPrimitive()) throw new IllegalArgumentException(field.getKey());
                if (field.getKey().equals("terrainDamage")) {
                    if (!value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("terrainDamage");
                } else {
                    if (!value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException(field.getKey());
                    if ((field.getKey().equals("lifetimeTicks") || field.getKey().equals("fireSeconds") || field.getKey().equals("intervalTicks") || field.getKey().equals("reloadTicks"))
                            && (value.getAsBigDecimal().stripTrailingZeros().scale() > 0
                                || value.getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(Integer.MAX_VALUE)) > 0
                                || value.getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(Integer.MIN_VALUE)) < 0)) {
                        throw new IllegalArgumentException("Expected integer: " + field.getKey());
                    }
                }
            }
        }
        Config next = GSON.fromJson(tree, Config.class);
        validate(next.aerialBomb());
        validate(next.incendiaryRocket());
        validate(next.highExplosiveRocket());
        validate(next.incendiaryBomb());
        validate(next.armorPiercingBomb());
        return next;
    }

    private static void validate(Profile profile) {
        number(profile.damage(), 0, 10000, "damage");
        number(profile.radius(), .5, 16, "radius");
        number(profile.speed(), .05, 4, "speed");
        number(profile.gravity(), 0, .2, "gravity");
        number(profile.lifetimeTicks(), 1, 1200, "lifetimeTicks");
        number(profile.fireSeconds(), 0, 60, "fireSeconds");
        number(profile.knockback(), 0, 4, "knockback");
        number(profile.intervalTicks(), 2, 1200, "intervalTicks");
        number(profile.range(), 4, 96, "range");
        number(profile.reloadTicks(),1,1200,"reloadTicks");number(profile.retreatDistance(),8,96,"retreatDistance");number(profile.cruiseHeight(),4,64,"cruiseHeight");number(profile.attackHeight(),2,32,"attackHeight");number(profile.recoilVelocity(),0,1,"recoilVelocity");
        number(profile.recoilPitchDegrees(),0,15,"recoilPitchDegrees");number(profile.recoilOffset(),0,2,"recoilOffset");
    }

    private static void number(double value, double min, double max, String name) {
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(name);
    }

    private static boolean legacyBombBalance(JsonObject profile){
        return hasNumber(profile,"damage",48)&&hasNumber(profile,"radius",5);
    }
    private static boolean previousBombBalance(JsonObject profile) {
        return hasNumber(profile, "damage", 80) && hasNumber(profile, "radius", 10);
    }

    private static boolean hasNumber(JsonObject profile,String key,double expected){
        return profile.get(key) instanceof com.google.gson.JsonPrimitive p&&p.isNumber()&&p.getAsDouble()==expected;
    }

    public static void load() throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve("create-bionic-ordnance.json");
        if (!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, defaultJson(), StandardOpenOption.CREATE_NEW);
        }
        String original=Files.readString(file);
        Config next=parse(original);
        JsonObject tree=JsonParser.parseString(original).getAsJsonObject();
        boolean upgrade=false;
        for(String key:new String[]{"aerialBomb","incendiaryRocket","highExplosiveRocket"})
            if(tree.has(key)&&(!tree.getAsJsonObject(key).has("reloadTicks")||!tree.getAsJsonObject(key).has("recoilPitchDegrees")))upgrade=true;
        boolean bombUpgrade=tree.get("aerialBomb") instanceof JsonObject bomb&&legacyBombBalance(bomb);
        boolean bombDamageUpgrade = tree.get("aerialBomb") instanceof JsonObject bomb && previousBombBalance(bomb);
        boolean newBombs=!tree.has("incendiaryBomb")||!tree.has("armorPiercingBomb");
        if(upgrade||bombUpgrade||bombDamageUpgrade||newBombs){
            Path backup=file.resolveSibling(bombUpgrade?"create-bionic-ordnance.pre-bomber-balance.json":upgrade?"create-bionic-ordnance.pre-alpha23.json":
                    bombDamageUpgrade?"create-bionic-ordnance.pre-aerial-bomb-damage.json":"create-bionic-ordnance.pre-bomb-variants.json");
            if(!Files.exists(backup))Files.writeString(backup,original,StandardOpenOption.CREATE_NEW);
            Path temporary=Files.createTempFile(file.getParent(),"ordnance-",".json");
            try{
                Files.writeString(temporary,GSON.toJson(next));
                try{Files.move(temporary,file,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
                catch(java.nio.file.AtomicMoveNotSupportedException exception){Files.move(temporary,file,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(temporary);}
        }
        config = next;
    }
}
