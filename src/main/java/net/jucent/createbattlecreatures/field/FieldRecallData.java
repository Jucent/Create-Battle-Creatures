package net.jucent.createbattlecreatures.field;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

public final class FieldRecallData extends SavedData {
    private static final int TICKET_TICKS=100, LOAD_SPACING_TICKS=20, MAX_ATTEMPTS=3;
    private static final TicketType<Long> RECALL=TicketType.create("bionic_recall",Long::compare,TICKET_TICKS);
    private record Location(ResourceKey<Level> dimension,long chunk){}
    private record Probe(Location location,int attempts,long until,boolean reported){
        boolean exhausted(long now){return attempts>=MAX_ATTEMPTS&&now>=until;}
    }
    private record NetworkFlight(Location location,UUID owner,UUID network,int squad,boolean recalling){}
    record Reservation(UUID owner,UUID box,UUID member,UUID unit){
        boolean matches(CompoundTag link){
            return link.hasUUID("Owner")&&owner.equals(link.getUUID("Owner"))&&matchesSource(link);
        }
        boolean matchesSource(CompoundTag link){
            return link.hasUUID("Box")&&box.equals(link.getUUID("Box"))&&link.hasUUID("Member")&&member.equals(link.getUUID("Member"));
        }
    }

    private final Map<UUID,Location> located=new HashMap<>();
    private final Map<UUID,Reservation> pending=new LinkedHashMap<>();
    private final Map<UUID,Probe> attempted=new HashMap<>();
    private Location loading;
    private long loadStarted;
    private final Map<UUID,NetworkFlight> dormantNetwork=new LinkedHashMap<>();

    static FieldRecallData get(ServerLevel level){
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(FieldRecallData::new,(tag,r)->load(tag),null),"bionic_field_recall");
    }

    void locate(ServerLevel level,Entity unit){
        var here=new Location(level.dimension(),unit.chunkPosition().toLong());
        if(!here.equals(located.put(unit.getUUID(),here)))setDirty();
    }

    void forget(UUID unit){if(located.remove(unit)!=null)setDirty();}

    boolean pending(UUID unit){return pending.containsKey(unit);}

    boolean waitingForRetry(UUID unit,long now){
        var probe=attempted.get(unit);
        return probe!=null&&probe.location.equals(located.get(unit))&&probe.exhausted(now);
    }

    void queue(Reservation request){
        if(!request.equals(pending.put(request.unit,request)))setDirty();
        attempted.remove(request.unit);
    }

    void cancel(UUID unit){
        if(pending.remove(unit)!=null)setDirty();
        attempted.remove(unit);
    }

    void networkLeft(ServerLevel level,Entity unit){
        var order=unit.getPersistentData().getCompound("FieldNetwork");
        if(!order.hasUUID("Owner")||!order.hasUUID("Network"))return;
        boolean recalling=order.getString("Command").equals("RECALL");
        dormantNetwork.put(unit.getUUID(),new NetworkFlight(new Location(level.dimension(),unit.chunkPosition().toLong()),order.getUUID("Owner"),order.getUUID("Network"),order.getInt("Team"),recalling));
        setDirty();
    }

    void networkJoined(Entity unit){
        var old=dormantNetwork.remove(unit.getUUID());
        if(old==null)return;
        attempted.remove(unit.getUUID());
        var order=unit.getPersistentData().getCompound("FieldNetwork");
        if(old.recalling&&order.hasUUID("Network")&&old.network.equals(order.getUUID("Network"))&&order.hasUUID("Owner")&&old.owner.equals(order.getUUID("Owner"))){
            FieldService.command(unit,"RECALL",null,null);
            if(unit instanceof net.jucent.createbattlecreatures.bee.MechanicalBee bee&&unit.level() instanceof ServerLevel level){
                var player=level.getServer().getPlayerList().getPlayer(old.owner);
                if(player!=null&&bee.home()!=null)FlightNotice.flight(player,FlightNotice.Phase.RETURNING,bee,bee.home().getCenter().add(0,2,0));
            }
        }
        setDirty();
    }

    int queueNetwork(ServerLevel level,UUID network,int squad){
        int found=0;
        for(var entry:dormantNetwork.entrySet()){
            var flight=entry.getValue();
            if(!flight.location.dimension.equals(level.dimension())||!network.equals(flight.network)||(squad!=0&&squad!=flight.squad))continue;
            if(!flight.recalling){entry.setValue(new NetworkFlight(flight.location,flight.owner,network,flight.squad,true));setDirty();}
            attempted.remove(entry.getKey());found++;
        }
        return found;
    }

    void requestChunk(ServerLevel level,long chunk){
        if(loading!=null)return;
        level.getChunkSource().addRegionTicket(RECALL,new ChunkPos(chunk),1,chunk);
        loading=new Location(level.dimension(),chunk);
        loadStarted=level.getServer().overworld().getGameTime();
    }

    private void probe(ServerLevel level,UUID unit,Location location,long now,UUID owner){
        var previous=attempted.get(unit);
        int count=previous!=null&&previous.location.equals(location)?previous.attempts:0;
        if(count>=MAX_ATTEMPTS){
            if(!previous.reported&&previous.exhausted(now)){
                attempted.put(unit,new Probe(location,count,previous.until,true));
                var player=level.getServer().getPlayerList().getPlayer(owner);
                if(player!=null)player.displayClientMessage(net.minecraft.network.chat.Component.translatable("create_battle_creatures.toolbox.recall_timeout"),true);
            }
            return;
        }
        if(count>0&&now<previous.until)return;
        requestChunk(level,location.chunk);
        if(location.equals(loading))attempted.put(unit,new Probe(location,count+1,loadStarted+TICKET_TICKS+1,false));
    }

    void tick(ServerLevel overworld){
        long now=overworld.getGameTime();
        var server=overworld.getServer();
        if(loading!=null&&now-loadStarted>=LOAD_SPACING_TICKS){
            var origin=server.getLevel(loading.dimension);
            if(origin==null||now-loadStarted>TICKET_TICKS||origin.areEntitiesLoaded(loading.chunk)){
                if(origin!=null)origin.getChunkSource().removeRegionTicket(RECALL,new ChunkPos(loading.chunk),1,loading.chunk);
                loading=null;
            }
        }
        for(var entry:dormantNetwork.entrySet()){
            var flight=entry.getValue();

            if(!flight.recalling)continue;
            var origin=server.getLevel(flight.location.dimension);
            if(origin!=null)probe(origin,entry.getKey(),flight.location,now,flight.owner);
        }
        if(pending.isEmpty())return;
        for(var request:List.copyOf(pending.values())){
            var player=server.getPlayerList().getPlayer(request.owner);
            if(player==null||!player.isAlive())continue;
            var source=FieldService.carriedBox(player,request.box);
            if(source==null)continue;
            if(FieldService.outgoing(source,request.member,request.unit)==null){cancel(request.unit);continue;}
            var location=located.get(request.unit);
            if(location==null){
                for(var origin:server.getAllLevels())if(FieldTransit.get(origin).commandBox(origin,request.unit,request.owner,request.box,request.member,"RECALL",null,null)){
                    cancel(request.unit);break;
                }
                continue;
            }
            var origin=server.getLevel(location.dimension);
            if(origin==null)continue;
            var entity=origin.getEntity(request.unit);
            if(entity!=null){
                if(!FieldService.linked(entity)||!request.matches(FieldService.link(entity))||!entity.isAlive()){cancel(request.unit);continue;}
                FieldService.issueLiveBoxCommand(player,source,entity,"RECALL",null,null);
                cancel(request.unit);
            }else probe(origin,request.unit,location,now,request.owner);
        }
    }

    static FieldRecallData load(CompoundTag tag){
        var data=new FieldRecallData();
        for(var raw:tag.getList("DormantNetwork",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)raw;var dim=ResourceLocation.tryParse(entry.getString("Dimension"));
            if(dim!=null&&entry.hasUUID("Unit")&&entry.hasUUID("Owner")&&entry.hasUUID("Network"))
                data.dormantNetwork.put(entry.getUUID("Unit"),new NetworkFlight(new Location(ResourceKey.create(Registries.DIMENSION,dim),entry.getLong("Chunk")),entry.getUUID("Owner"),entry.getUUID("Network"),entry.getInt("Squad"),entry.getBoolean("Recall")));
        }
        for(var raw:tag.getList("Located",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)raw;var dim=ResourceLocation.tryParse(entry.getString("Dimension"));
            if(dim!=null&&entry.hasUUID("Unit"))data.located.put(entry.getUUID("Unit"),new Location(ResourceKey.create(Registries.DIMENSION,dim),entry.getLong("Chunk")));
        }
        for(var raw:tag.getList("Pending",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)raw;
            if(entry.hasUUID("Owner")&&entry.hasUUID("Box")&&entry.hasUUID("Member")&&entry.hasUUID("Unit")){
                var unit=entry.getUUID("Unit");
                data.pending.put(unit,new Reservation(entry.getUUID("Owner"),entry.getUUID("Box"),entry.getUUID("Member"),unit));
            }
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        var positions=new ListTag();located.forEach((unit,location)->{
            var entry=new CompoundTag();entry.putUUID("Unit",unit);entry.putString("Dimension",location.dimension.location().toString());entry.putLong("Chunk",location.chunk);positions.add(entry);
        });
        var orders=new ListTag();pending.values().forEach(request->{
            var entry=new CompoundTag();entry.putUUID("Unit",request.unit);entry.putUUID("Owner",request.owner);entry.putUUID("Box",request.box);entry.putUUID("Member",request.member);orders.add(entry);
        });
        var network=new ListTag();dormantNetwork.forEach((unit,flight)->{
            var entry=new CompoundTag();entry.putUUID("Unit",unit);entry.putUUID("Owner",flight.owner);entry.putUUID("Network",flight.network);entry.putInt("Squad",flight.squad);entry.putBoolean("Recall",flight.recalling);entry.putString("Dimension",flight.location.dimension.location().toString());entry.putLong("Chunk",flight.location.chunk);network.add(entry);
        });
        tag.put("Located",positions);tag.put("Pending",orders);tag.put("DormantNetwork",network);return tag;
    }
}
