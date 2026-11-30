package net.jucent.createbattlecreatures.assembly;

import net.jucent.createbattlecreatures.guardian.GuardianAssembly;
import net.minecraft.nbt.*;

public final class MachineAssembly {
    public enum Kind { BEE, PHANTOM, PARROT, GUARDIAN, ALLAY }
    public enum Slot { WEAPON, ARMOR, WINGS, HEAD, LENS, CARGO, MAGNET }
    public record Part(Slot slot,int value){}
    public record Change(CompoundTag data,Part removed){}
    public static Change install(Kind kind,CompoundTag original,Part part){
        if(!compatible(kind,part))return null;
        var data=original.copy();
        if(kind==Kind.GUARDIAN){var state=GuardianAssembly.load(data);if(part.slot==Slot.HEAD){if(state.head()!=0)return null;state=state.withHead(part.value);}else{if(state.lens()||state.head()==GuardianAssembly.NONE)return null;state=state.withLens(part.value);}state.save(data);}
        else if(kind==Kind.ALLAY){String key=part.slot==Slot.CARGO?"Expanded":"Magnet";if(data.getBoolean(key))return null;data.putBoolean(key,true);}
        else {var state=aircraft(kind,data);if(part.slot==Slot.WEAPON){if(state.weapon()!=0)return null;state=state.withWeapon(part.value);}else if(part.slot==Slot.ARMOR){if(state.armor()!=0)return null;state=state.withArmor(part.value);}else{if(state.wings()!=0)return null;state=state.withWings(part.value);}state.save(data);}
        return new Change(data,null);
    }
    private static AircraftAssembly aircraft(Kind kind,CompoundTag data){return data.isEmpty()?AircraftAssembly.EMPTY:AircraftAssembly.load(data,kind==Kind.PHANTOM);}
    public static boolean compatible(Kind kind,Part p){return switch(kind){
        case GUARDIAN->p.slot==Slot.HEAD&&p.value>=1&&p.value<=3||p.slot==Slot.LENS&&p.value>=1&&p.value<=3;
        case ALLAY->(p.slot==Slot.CARGO||p.slot==Slot.MAGNET)&&p.value==1;
        case BEE->p.slot==Slot.WEAPON&&(p.value==1||p.value==2);
        case PARROT->p.slot==Slot.WEAPON&&p.value==1;
        case PHANTOM->p.slot==Slot.WEAPON&&(p.value==3||p.value==4)||(p.slot==Slot.ARMOR||p.slot==Slot.WINGS)&&(p.value==1||p.value==2);
    };}
    public static Change remove(Kind kind,CompoundTag original,int baseCargoSlots){
        var data=original.copy();Part part;
        if(kind==Kind.GUARDIAN){var state=GuardianAssembly.load(data);if(state.lens()){part=new Part(Slot.LENS,state.lensType());state=state.withLens(0);}else if(state.removeHeadFirst()){part=new Part(Slot.HEAD,state.head());state=state.withHead(0);}else return null;state.save(data);}
        else if(kind==Kind.ALLAY){
            if(data.getBoolean("Magnet")){part=new Part(Slot.MAGNET,1);data.putBoolean("Magnet",false);}
            else if(data.getBoolean("Expanded")){
                for(var raw:data.getCompound("Cargo").getList("Items",Tag.TAG_COMPOUND))if(((CompoundTag)raw).getInt("Slot")>=baseCargoSlots)return null;
                part=new Part(Slot.CARGO,1);data.putBoolean("Expanded",false);
            }else return null;
        }else {
            var state=aircraft(kind,data);
            if(state.weapon()!=0){
                if(kind==Kind.PHANTOM&&(data.getInt("LeftRack")!=0||data.getInt("RightRack")!=0))return null;
                part=new Part(Slot.WEAPON,state.weapon());state=state.withWeapon(0);
            }else if(state.armor()!=0){part=new Part(Slot.ARMOR,state.armor());state=state.withArmor(0);}
            else if(state.wings()!=0){part=new Part(Slot.WINGS,state.wings());state=state.withWings(0);}else return null;
            state.save(data);
        }
        return new Change(data,part);
    }
    private MachineAssembly(){}
}
