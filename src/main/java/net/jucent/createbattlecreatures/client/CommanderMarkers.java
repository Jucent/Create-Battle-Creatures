package net.jucent.createbattlecreatures.client;

import com.simibubi.create.AllSoundEvents;
import net.createmod.catnip.outliner.Outliner;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.field.FieldPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=BionicTechMod.ID,value=Dist.CLIENT)
public final class CommanderMarkers {
    private static final java.util.EnumMap<FieldPackets.MarkerKind,Marker> markers=new java.util.EnumMap<>(FieldPackets.MarkerKind.class);
    static void clear(){markers.clear();}
    private record Marker(ClientLevel level,FieldPackets.Marker data,long until){}

    public static void receive(FieldPackets.Marker data){
        var mc=Minecraft.getInstance();var level=mc.level;
        if(level==null||!level.dimension().location().equals(data.dimension()))return;
        var marker=new Marker(level,data,level.getGameTime()+100);
        markers.put(data.kind(),marker);
        var point=data.point();
        if(mc.player!=null){
            AllSoundEvents.CONFIRM.playAt(level,mc.player.position(),.65f,data.focus()?.88f:1.15f,false);
            mc.gui.setOverlayMessage(Component.translatable("create_battle_creatures.commander."+data.kind().name().toLowerCase(java.util.Locale.ROOT)+"_marker",
                (int)Math.floor(point.x),(int)Math.floor(point.y),(int)Math.floor(point.z)),false);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var level=Minecraft.getInstance().level;
        var entries=markers.entrySet().iterator();
        while(entries.hasNext()){
            var entry=entries.next();
            if(!draw(level,entry.getValue(),entry.getKey()))entries.remove();
        }
    }

    private static boolean draw(ClientLevel level,Marker marker,FieldPackets.MarkerKind key){
        if(level==null||marker==null||marker.level!=level||level.getGameTime()>=marker.until)return false;
        var point=marker.data.point();var entity=level.getEntity(marker.data.entity());
        boolean target=entity!=null&&entity.isAlive();
        int color=switch(key){case FOCUS->0xE05A55;case MOVE->0x5EA9F2;case GUARD->0xE7BC48;};
        if(target)point=entity.position();
        var out=Outliner.getInstance();
        double half=marker.data.focus()?.54:.43;
        var foot=target?entity.getBoundingBox().inflate(.09):new AABB(point.add(-half,.025,-half),point.add(half,marker.data.focus()?.24:.085,half));
        out.showAABB(key,foot,2).colored(color).lineWidth(1/24f).disableLineNormals();
        Vec3 post=new Vec3(point.x,target?foot.maxY+.055:point.y+.1,point.z),top=post.add(0,.75,0);
        out.showLine(key+"_post",post,top).colored(color).lineWidth(1/24f).disableLineNormals();
        double cap=marker.data.focus()?.24:.17;
        out.showAABB(key+"_head",new AABB(top.add(-cap,0,-cap),top.add(cap,.14,cap)),2).colored(color).lineWidth(1/24f).disableLineNormals();
        return true;
    }
}
