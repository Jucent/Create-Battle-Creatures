package net.jucent.createbattlecreatures.assembly;

import net.minecraft.nbt.CompoundTag;

public record AircraftAssembly(int weapon, int armor, int wings) {
    public static final int NONE=0, ANDESITE=1, BRASS=2;
    public static final int GUN=1, SPRAYER=2, BOMB=3, ROCKET=4;
    public static final AircraftAssembly EMPTY=new AircraftAssembly(0,0,0);

    public AircraftAssembly {
        if(weapon<0||weapon>4||armor<0||armor>2||wings<0||wings>2)
            throw new IllegalArgumentException("Invalid aircraft assembly");
    }
    public boolean complete(boolean phantom){return phantom?(weapon==BOMB||weapon==ROCKET)&&wings!=NONE:weapon==GUN||weapon==SPRAYER;}
    public int packedParts(){return armor|(wings<<2);}
    public int itemVariant(boolean phantom){return phantom?(weapon==ROCKET?2:weapon==BOMB?1:0)*9+armor*3+wings:weapon;}
    public boolean visible(String part){return switch(part){case "armor"->armor!=NONE;case "wings"->wings!=NONE;case "weapon"->weapon!=NONE;default->true;};}
    public AircraftAssembly withWeapon(int value){return new AircraftAssembly(value,armor,wings);}
    public AircraftAssembly withArmor(int value){return new AircraftAssembly(weapon,value,wings);}
    public AircraftAssembly withWings(int value){return new AircraftAssembly(weapon,armor,value);}
    public void save(CompoundTag tag){tag.putInt("AssemblyVersion",1);tag.putInt("BeeMode",weapon);tag.putInt("Armor",armor);tag.putInt("Wings",wings);}
    public static AircraftAssembly load(CompoundTag tag,boolean phantom){
        int weapon=tag.getInt("BeeMode");
        if(!tag.contains("AssemblyVersion"))return phantom?new AircraftAssembly(weapon==ROCKET?ROCKET:BOMB,ANDESITE,ANDESITE):new AircraftAssembly(Math.max(0,Math.min(2,weapon)),0,0);
        return new AircraftAssembly(phantom?(weapon==BOMB||weapon==ROCKET?weapon:0):Math.max(0,Math.min(2,weapon)),
            phantom?Math.max(0,Math.min(2,tag.getInt("Armor"))):0,phantom?Math.max(0,Math.min(2,tag.getInt("Wings"))):0);
    }
}
