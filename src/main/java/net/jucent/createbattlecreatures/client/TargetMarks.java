package net.jucent.createbattlecreatures.client;
import net.jucent.createbattlecreatures.combat.TargetMarksPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class TargetMarks {
    private static java.lang.ref.WeakReference<ClientLevel> markedLevel=new java.lang.ref.WeakReference<>(null);
    private static final Int2IntOpenHashMap marks=new Int2IntOpenHashMap();
    public static boolean visible=true;
    private static final int[] COLORS={0x65e4f5,0xe3bfff,0xffff66,0xffae71,0xf06292,0xffee58,0xef5350,0x80cbc4};
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){
        markedLevel.clear();marks.clear();
        EquipmentScreen.clearPendingView();ReconStationScreen.clearPendingView();
        FieldReturnRenderer.clear();CommanderMarkers.clear();
    }
    public static void receive(TargetMarksPayload p){
        var level=Minecraft.getInstance().level;
        if(level==null||!level.dimension().location().equals(p.dimension()))return;
        if(markedLevel.get()!=level)markedLevel=new java.lang.ref.WeakReference<>(level);
        marks.clear();
        for(var mark:p.marks())marks.putIfAbsent(mark.entity(),COLORS[Math.floorMod(mark.color(),COLORS.length)]);
    }
    public static int color(Entity entity){
        if(marks.isEmpty())return -1;
        var level=markedLevel.get();
        if(level==null||level!=Minecraft.getInstance().level){markedLevel.clear();marks.clear();return -1;}
        return visible&&entity.level()==level&&entity.isAlive()?marks.getOrDefault(entity.getId(),-1):-1;
    }
}
