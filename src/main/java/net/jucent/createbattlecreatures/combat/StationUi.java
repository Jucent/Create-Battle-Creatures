package net.jucent.createbattlecreatures.combat;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;
import java.util.function.Consumer;

public final class StationUi {
    public record View(ResourceLocation dimension,BlockPos pos,CompoundTag data,boolean open) implements CustomPacketPayload {
        public static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"station_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of((b,p)->{b.writeResourceLocation(p.dimension);b.writeBlockPos(p.pos);b.writeNbt(p.data);b.writeBoolean(p.open);},b->new View(b.readResourceLocation(),b.readBlockPos(),Objects.requireNonNull(b.readNbt()),b.readBoolean()));
        public Type<View> type(){return TYPE;}
    }
    public record Action(BlockPos pos,String action,int slot,int value,String text,int x,int z) implements CustomPacketPayload {
        public static final Type<Action> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"station_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Action> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeUtf(p.action,16);b.writeVarInt(p.slot);b.writeVarInt(p.value);b.writeUtf(p.text,64);b.writeVarInt(p.x);b.writeVarInt(p.z);},b->new Action(b.readBlockPos(),b.readUtf(16),b.readVarInt(),b.readVarInt(),b.readUtf(64),b.readVarInt(),b.readVarInt()));
        public Type<Action> type(){return TYPE;}
    }
    public record Edit(BlockPos pos,int menuId,int slot,String kind,CompoundTag data) implements CustomPacketPayload {
        public static final Type<Edit> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"station_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeVarInt(p.menuId);b.writeVarInt(p.slot);b.writeUtf(p.kind,16);b.writeNbt(p.data);},b->new Edit(b.readBlockPos(),b.readVarInt(),b.readVarInt(),b.readUtf(16),Objects.requireNonNull(b.readNbt())));
        public Type<Edit> type(){return TYPE;}
    }
    public static Consumer<View> receiver=p->{};
    public record AlarmSample(BlockPos pos,int bat,int channel,net.minecraft.world.item.ItemStack stack) implements CustomPacketPayload {
        public static final Type<AlarmSample> TYPE=new Type<>(ResourceLocation.parse("create_battle_creatures:alarm_sample"));
        public static final StreamCodec<RegistryFriendlyByteBuf,AlarmSample> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeVarInt(p.bat);b.writeVarInt(p.channel);net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.encode(b,p.stack);},b->new AlarmSample(b.readBlockPos(),b.readVarInt(),b.readVarInt(),net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
        public Type<AlarmSample> type(){return TYPE;}
    }
    private static void alarmSample(ServerPlayer player,AlarmSample sample){
        if(sample.bat<0||sample.bat>=4||sample.channel<0||sample.channel>1)return;
        var watch=viewers.get(player);var level=player.serverLevel();
        if(watch==null||!watch.pos.equals(sample.pos)||!watch.dimension.equals(level.dimension().location())||!(player.containerMenu instanceof ReconStationMenu menu)||!menu.pos.equals(sample.pos))return;
        if(level.getChunkSource().getChunkNow(sample.pos.getX()>>4,sample.pos.getZ()>>4)==null||!(level.getBlockEntity(sample.pos) instanceof ReconStationEntity station)||!valid(player,station))return;
        if(menu.station!=station||!watch.stationId.equals(station.id)||!station.hasScout(sample.bat))return;
        station.alarms[sample.bat].frequency(sample.channel==0,sample.stack);send(player,station,false,false);
    }
    private static final class Watch {
        final ResourceLocation dimension;final BlockPos pos;final UUID stationId;
        final ScoutMapData map=new ScoutMapData();final Map<Integer,CompoundTag> drafts=new HashMap<>();
        int selected;boolean follow=true,editing;long[] loaded=new long[0];long fullMapAt=Long.MIN_VALUE;
        Watch(ResourceLocation d,ReconStationEntity s){dimension=d;pos=s.getBlockPos();stationId=s.id;map.load(s.scoutMap.save());for(int i=0;i<4;i++)if(s.hasScout(i)){selected=i;break;}}
    }
    private static final Map<ServerPlayer,Watch> viewers=new WeakHashMap<>();

    public static void register(RegisterPayloadHandlersEvent event){var r=event.registrar("1");r.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)edit(player,p);}));r.playToServer(AlarmSample.TYPE,AlarmSample.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)alarmSample(player,p);}));r.playToClient(View.TYPE,View.CODEC,(p,c)->c.enqueueWork(()->receiver.accept(p)));r.playToServer(Action.TYPE,Action.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)action(player,p);}));}
    private static void edit(ServerPlayer player,Edit edit){
        if(edit.slot<0||edit.slot>=4||!(player.containerMenu instanceof ReconStationMenu menu)||
            menu.containerId!=edit.menuId||!menu.pos.equals(edit.pos))return;
        var watch=viewers.get(player);var level=player.serverLevel();
        if(watch==null||!watch.pos.equals(edit.pos)||!watch.dimension.equals(level.dimension().location())||
            level.getChunkSource().getChunkNow(edit.pos.getX()>>4,edit.pos.getZ()>>4)==null||
            !(level.getBlockEntity(edit.pos) instanceof ReconStationEntity station)||!valid(player,station))return;
        if(menu.station!=station||!station.hasScout(edit.slot))return;
        Map<String,Integer> available=edit.kind.equals("FORMATION")?CombatService.available(level,station):Map.of();
        if(!watch.stationId.equals(station.id))return;
        boolean patrol=edit.kind.equals("PATROL");
        boolean applied=patrol?StationEdits.patrol(station.settings[edit.slot],edit.data,watch.drafts.get(edit.slot),CombatRules.config.scoutPatrolRadius(),CombatRules.config.maxRoutePoints(),net.jucent.createbattlecreatures.compat.MovingStructures.available()):StationEdits.apply(station.settings[edit.slot],edit.kind,edit.data,CombatRules.config.scoutPatrolRadius(),CombatRules.config.maxRoutePoints(),available);
        if(applied){
            if(patrol){station.patrolChanged(edit.slot);watch.drafts.remove(edit.slot);}
            station.setChanged();station.refreshTasks(level);BattleData.get(level).setDirty();
        }else player.displayClientMessage(net.minecraft.network.chat.Component.translatable(patrol?"create_battle_creatures.ui.patrol.rejected":"create_battle_creatures.formation.limit_changed"),true);
        send(player,station,false,false);
    }
    private static boolean valid(ServerPlayer p,ReconStationEntity s){return p.isAlive()&&!p.isSpectator()&&!s.isRemoved()&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(s.owner,p.getUUID())&&net.jucent.createbattlecreatures.compat.MovingStructures.distanceSquared(p,s.worldCenter())<64;}
    public static void open(ServerPlayer player,ReconStationEntity station){if(!valid(player,station))return;player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,p)->new ReconStationMenu(id,inventory,station.getBlockPos(),station),net.minecraft.network.chat.Component.translatable("block.create_battle_creatures.recon_station")),b->b.writeBlockPos(station.getBlockPos()));viewers.put(player,new Watch(player.serverLevel().dimension().location(),station));send(player,station,false,true);}
    private static void sampleMap(ServerLevel level,ReconStationEntity s,Watch watch,int budget){
        var map=watch.map;map.configure(CombatRules.config.scoutPatrolRadius());
        if(watch.follow&&!watch.editing){var center=s.patrolCenter(watch.selected);map.position(center.x,center.z);}

        map.sample(level.getGameTime(),CombatRules.config.mapRefreshTicks(),budget,(x,z)->{
            int wx=(int)Math.floor(map.centerX()+x),wz=(int)Math.floor(map.centerZ()+z);
            var chunk=level.getChunkSource().getChunkNow(wx>>4,wz>>4);if(chunk==null)return 0;
            int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,wx&15,wz&15);
            var pos=new BlockPos(wx,y,wz);return 0xff000000|chunk.getBlockState(pos).getMapColor(level,pos).col;
        });
    }
    private static CompoundTag mapUpdate(ServerLevel level,Watch watch,boolean full){
        var map=watch.map;int radius=map.radius(),cx=(int)Math.floor(map.centerX()),cz=(int)Math.floor(map.centerZ());var loaded=new ArrayList<Long>();
        for(int z=(cz-radius)>>4;z<=(cz+radius)>>4;z++)for(int x=(cx-radius)>>4;x<=(cx+radius)>>4;x++)
            if(level.getChunkSource().getChunkNow(x,z)!=null)loaded.add((x&0xffffffffL)|((z&0xffffffffL)<<32));
        long[] chunks=new long[loaded.size()];for(int i=0;i<chunks.length;i++)chunks[i]=loaded.get(i);
        if(!Arrays.equals(watch.loaded,chunks))map.refresh();watch.loaded=chunks;
        var data=map.update(full);data.putLongArray("MapLoadedChunks",chunks);return data;
    }
    private static void send(ServerPlayer p,ReconStationEntity s,boolean open,boolean includeMap){
        var watch=viewers.get(p);CompoundTag update=null;
        if(includeMap&&watch!=null&&(watch.fullMapAt==Long.MIN_VALUE||p.serverLevel().getGameTime()-watch.fullMapAt>=5)){
            watch.fullMapAt=p.serverLevel().getGameTime();sampleMap(p.serverLevel(),s,watch,ScoutMapData.BUDGET);update=mapUpdate(p.serverLevel(),watch,true);
        }
        send(p,s,open,update);
        if(watch!=null&&update!=null)watch.map.sent();
    }
    private static void send(ServerPlayer p,ReconStationEntity s,boolean open,CompoundTag map){
        var data=s.view();var watch=viewers.get(p);if(watch!=null){var frames=new net.minecraft.nbt.ListTag();for(int i=0;i<4;i++)frames.add(watch.drafts.getOrDefault(i,new CompoundTag()).copy());data.put("EditFrames",frames);}
        data.put("FormationStatus",formationStatus(p.serverLevel(),s));
        var scouts=data.getList("Scouts",net.minecraft.nbt.Tag.TAG_COMPOUND);
        for(int slot=0;slot<4;slot++)scouts.getCompound(slot).putString("FormationState",formationState(p.serverLevel(),s,slot,data));
        data.putInt("MaxRoutePoints",CombatRules.config.maxRoutePoints());if(map!=null)data.merge(map);
        PacketDistributor.sendToPlayer(p,new View(p.serverLevel().dimension().location(),s.getBlockPos(),data,open));
    }
    private static CompoundTag formationStatus(ServerLevel level,ReconStationEntity station){
        var status=new CompoundTag();
        var types=SupportCatalog.values();
        for(var port:CombatService.loadedPorts(level,station.id))for(var unit:port.fieldItems(false))for(var type:types){
            if(!SupportCatalog.matches(type.id(),unit.mode()))continue;
            var counts=status.getCompound(type.id());
            count(counts,unit.status());
            if(!unit.deployIssue().isEmpty())count(counts,"deploy_"+unit.deployIssue());
            if(!unit.supplyIssue().isEmpty())count(counts,"supply_"+unit.supplyIssue());
            status.put(type.id(),counts);
        }
        return status;
    }
    private static String formationState(ServerLevel level,ReconStationEntity station,int slot,CompoundTag view){
        if(!station.portFrame().valid())return "unavailable";
        String docking=station.dockingState(slot);if(!docking.isEmpty())return docking;
        var ledger=BattleData.get(level).ledger;boolean deployed=false,returning=false,unloaded=false,requested=false,promised=false,missing=false;
        for(var task:ledger.tasks.values()){
            if(!task.station.equals(station.id)||station.slotOf(task)!=slot)continue;
            if(task.open()&&!task.targets.isEmpty()){
                requested=true;

                if(level.getChunkSource().getChunkNow(((int)Math.floor(task.anchor.x()))>>4,((int)Math.floor(task.anchor.z()))>>4)==null)unloaded=true;
            }
            for(var commitment:ledger.commitments.values())if(commitment.task.equals(task.id)){
                if(commitment.state==BattleLedger.Flight.RETURNING)returning=true;
                if(commitment.state==BattleLedger.Flight.PROMISED)promised=true;
                else if(commitment.occupies()){if(level.getEntity(commitment.unit)!=null)deployed=true;else missing=true;}
            }
        }
        if(deployed)return "deployed";
        if(returning)return "returning";
        if(unloaded)return "unloaded";
        if(promised)return "deploying";
        if(missing)return "unavailable";
        var rule=station.settings[slot];
        if(!station.enabled||rule.priority==0)return "stopped";
        if(rule.formation.units.isEmpty())return "unconfigured";
        if(requested)return "requesting";
        var available=view.getCompound("Available");
        for(var entry:rule.formation.units.entrySet())if(available.getInt(entry.getKey())<entry.getValue())return "unavailable";
        return "standby";
    }
    private static void count(CompoundTag counts,String key){counts.putInt(key,counts.getInt(key)+1);}
    public static void tick(ServerLevel level,ReconStationEntity s){
        if(viewers.isEmpty())return;
        var watching=new ArrayList<ServerPlayer>();
        for(var entry:List.copyOf(viewers.entrySet())){
            var p=entry.getKey();var w=entry.getValue();
            if(!w.dimension.equals(level.dimension().location())||!w.pos.equals(s.getBlockPos()))continue;
            if(!p.connection.isAcceptingMessages()||p.serverLevel()!=level||!valid(p,s)||!w.stationId.equals(s.id)||!(p.containerMenu instanceof ReconStationMenu menu)||menu.station!=s){viewers.remove(p);continue;}
            watching.add(p);
        }
        if(watching.isEmpty())return;
        int budget=Math.max(1,ScoutMapData.BUDGET/watching.size());
        for(var p:watching){var watch=viewers.get(p);

            if(level.getGameTime()%20==0||watch.map.radius()==0)sampleMap(level,s,watch,budget);
            else watch.map.sample(level.getGameTime(),CombatRules.config.mapRefreshTicks(),budget,(x,z)->{
                int wx=(int)Math.floor(watch.map.centerX()+x),wz=(int)Math.floor(watch.map.centerZ()+z);var chunk=level.getChunkSource().getChunkNow(wx>>4,wz>>4);if(chunk==null)return 0;
                int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,wx&15,wz&15);var pos=new BlockPos(wx,y,wz);return 0xff000000|chunk.getBlockState(pos).getMapColor(level,pos).col;
            });
            if(level.getGameTime()%20!=0)continue;
            send(p,s,false,mapUpdate(level,watch,false));watch.map.sent();
        }
        if(level.getGameTime()%100==0){s.scoutMap.load(viewers.get(watching.getFirst()).map.save());s.setChanged();}
    }

    private static void action(ServerPlayer p,Action a){
var watch=viewers.get(p);if(watch==null||!watch.pos.equals(a.pos)||!watch.dimension.equals(p.serverLevel().dimension().location()))return;if(a.action.equals("CLOSE")){viewers.remove(p);return;}var level=p.serverLevel();if(!(p.containerMenu instanceof ReconStationMenu menu)||!menu.pos.equals(a.pos)||level.getChunkSource().getChunkNow(a.pos.getX()>>4,a.pos.getZ()>>4)==null||!(level.getBlockEntity(a.pos) instanceof ReconStationEntity s)||menu.station!=s||!valid(p,s)){viewers.remove(p);return;}int slot=a.slot;if(slot<0||slot>=4)return;if(!s.hasScout(slot)&&!Set.of("POWER","ADDRESS","REFRESH","SELECT","FOLLOW","PAN","BEGIN_EDIT","END_EDIT").contains(a.action))return;if(!watch.stationId.equals(s.id))return;var settings=s.settings[slot];switch(a.action){
        case "SELECT" -> {watch.selected=slot;watch.follow=true;send(p,s,false,true);return;}
        case "PAN" -> {watch.follow=false;return;}
        case "FOLLOW" -> {watch.follow=true;if(watch.editing){var frame=watch.drafts.get(slot);if(frame!=null){boolean fixed=a.value==1;watch.map.position(frame.getDouble(fixed?"FixedX":"EscortX"),frame.getDouble(fixed?"FixedZ":"EscortZ"));}}send(p,s,false,true);return;}
        case "BEGIN_EDIT" -> {
            watch.editing=true;watch.drafts.clear();var frame=s.portFrame();
            for(int i=0;i<4;i++)if(s.hasScout(i)){
                var data=s.settings[i].patrolData();data.putUUID("EditToken",UUID.randomUUID());
                data.putDouble("EscortX",frame.center().x);data.putDouble("EscortY",frame.center().y);data.putDouble("EscortZ",frame.center().z);data.putDouble("EscortHeading",frame.heading());
                var rule=s.settings[i];data.putDouble("FixedX",rule.anchored?rule.anchorX:frame.center().x);data.putDouble("FixedY",rule.anchored?rule.anchorY:frame.center().y);data.putDouble("FixedZ",rule.anchored?rule.anchorZ:frame.center().z);watch.drafts.put(i,data);
            }
            send(p,s,false,true);return;
        }
        case "END_EDIT" -> {watch.editing=false;watch.drafts.clear();send(p,s,false,true);return;}
        case "POWER" -> s.enabled=a.value!=0;
        case "ADDRESS" -> {String text=a.text.strip();if(!text.isEmpty()&&text.length()<=25&&text.codePoints().noneMatch(Character::isISOControl))s.address=text;}
        case "PRIORITY" -> {settings.priority=Math.max(0,Math.min(2,a.value));if(settings.priority==0)s.recallScout(slot);else s.enabled=true;}
        case "ONCE" -> {settings.once=a.value!=0;settings.taskDeadline=0;}
        case "TIME" -> {settings.once=false;settings.taskDeadline=0;settings.promiseTicks=Math.max(20,Math.min(72000,a.value));}
        case "TYPE" -> {if(SupportCatalog.contains(a.text))settings.support=a.text;}
        case "FREQ1","FREQ2" -> s.alarms[slot].frequency(a.action.equals("FREQ1"),a.value==1?net.minecraft.world.item.ItemStack.EMPTY:(!p.containerMenu.getCarried().isEmpty()?p.containerMenu.getCarried():p.getMainHandItem()));
        case "GHOST1","GHOST2" -> {var id=ResourceLocation.tryParse(a.text);if(id!=null&&net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))s.alarms[slot].frequency(a.action.equals("GHOST1"),new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id)));}
        case "REFRESH" -> {send(p,s,false,true);return;}
        default -> {return;}
    }s.setChanged();s.refreshTasks(level);BattleData.get(level).setDirty();send(p,s,false,false);}
}
