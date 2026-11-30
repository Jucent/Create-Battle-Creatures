package net.jucent.createbattlecreatures.bee;
import net.minecraft.nbt.CompoundTag;
import java.util.Set;
public final class DroneItemData {
    private static final Set<String> SESSION=Set.of("MaintenanceUntil","PortQueuedField","UUID","Pos","Motion","Rotation","FallDistance","OnGround","NoGravity","PortalCooldown","Passengers","Leash","BeeHome","HomeNetwork","HomeNetworkKnown","BeeOwner","Commitment","Takeoff","TakeoffToData","TakeoffTicks","DockingAlign","DockingYaw","TakeoffShip","TakeoffX","TakeoffY","TakeoffZ","Returning","GroundPlaced","RedstoneSortie","NoAI","Brain");
    public static CompoundTag portable(CompoundTag source){
        var result=source.copy();SESSION.forEach(result::remove);
        var data=result.getCompound("NeoForgeData");
        for(var key:Set.of("FieldMachine","FieldNetwork","FieldEmergency","FieldSortieNotice","FieldAutomaticReturn"))data.remove(key);
        if(data.isEmpty())result.remove("NeoForgeData");
        return result;
    }
}
