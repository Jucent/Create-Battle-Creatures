package net.jucent.createbattlecreatures.field;

import java.util.*;
import java.util.function.Consumer;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.FlightTravel;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.combat.CombatRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public record FlightNotice(Phase phase,long etaTicks,List<Unit> units) implements CustomPacketPayload {
    public enum Phase {DEPLOYED,RETURNING,RESUPPLY_RETURNING,DAMAGE_RETURNING,RETURNED,TOOLBOX_RETURNING,REPAIRED}
    public static boolean canSortie(float health,float maxHealth){return health>maxHealth*.5f;}
    public static boolean canSortie(net.minecraft.world.entity.LivingEntity unit){return canSortie(unit.getHealth(),unit.getMaxHealth());}
    public static void repaired(ServerPlayer player,EntityType<?> type){queue(player,Phase.REPAIRED,type,0);}
    public static void repaired(ServerLevel level,UUID owner,EntityType<?> type){
        if(owner==null)return;
        var player=level.getServer().getPlayerList().getPlayer(owner);if(player!=null)repaired(player,type);
    }
    public enum Machine {
        BEE, PARROT, PHANTOM, GUARDIAN, BAT, ALLAY;
        public Item item(){return switch(this){
            case BEE->BionicTechMod.MECHANICAL_BEE.get();case PARROT->BionicTechMod.MECHANICAL_PARROT.get();
            case PHANTOM->BionicTechMod.MECHANICAL_PHANTOM.get();case GUARDIAN->BionicTechMod.MECHANICAL_GUARDIAN.get();
            case BAT->BionicTechMod.RECON_BAT_ITEM.get();case ALLAY->BionicTechMod.MECHANICAL_ALLAY.get();
        };}
        public EntityType<?> entityType(){return switch(this){
            case BEE->BionicTechMod.BEE_TYPE.get();case PARROT->BionicTechMod.PARROT_TYPE.get();case PHANTOM->BionicTechMod.PHANTOM_TYPE.get();
            case GUARDIAN->BionicTechMod.GUARDIAN_TYPE.get();case BAT->BionicTechMod.RECON_BAT_TYPE.get();case ALLAY->BionicTechMod.ALLAY_TYPE.get();
        };}
        static Machine of(EntityType<?> type){
            if(type==BionicTechMod.PARROT_TYPE.get())return PARROT;
            if(type==BionicTechMod.PHANTOM_TYPE.get())return PHANTOM;
            if(type==BionicTechMod.GUARDIAN_TYPE.get())return GUARDIAN;
            if(type==BionicTechMod.RECON_BAT_TYPE.get())return BAT;
            if(type==BionicTechMod.ALLAY_TYPE.get())return ALLAY;
            return BEE;
        }
    }
    public record Unit(Machine machine,int count){}
    public static final String NETWORK_SORTIE="FieldSortieNotice";
    private static final String AUTOMATIC_RETURN="FieldAutomaticReturn";
    static final Type<FlightNotice> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"flight_notice"));
    static final StreamCodec<RegistryFriendlyByteBuf,FlightNotice> CODEC=StreamCodec.of((b,p)->{
        b.writeEnum(p.phase);b.writeVarLong(p.etaTicks);b.writeVarInt(p.units.size());
        for(var u:p.units){b.writeEnum(u.machine);b.writeVarInt(u.count);}
    },b->{var phase=b.readEnum(Phase.class);long eta=b.readVarLong();int size=b.readVarInt();
        if(size<0||size==0&&phase!=Phase.TOOLBOX_RETURNING&&phase!=Phase.RETURNING||size>Machine.values().length||eta<0)throw new IllegalArgumentException("Invalid flight notice");
        var units=new ArrayList<Unit>(size);
        for(int i=0;i<size;i++){var machine=b.readEnum(Machine.class);int count=b.readVarInt();if(count<1)throw new IllegalArgumentException("Invalid machine count");units.add(new Unit(machine,count));}
        return new FlightNotice(phase,eta,List.copyOf(units));
    });
    public static Consumer<FlightNotice> receiver=p->{};
    private static final int BATCH_TICKS=10;
    private static final Map<ServerPlayer,Batch> pending=new WeakHashMap<>();
    private static final Map<ServerPlayer,Returns> ordinaryReturns=new WeakHashMap<>();
    private static final Set<ServerPlayer> notifiedReturns=Collections.newSetFromMap(new WeakHashMap<>());
    static final class ReturnStatus {
        final EnumMap<Machine,Integer> counts=new EnumMap<>(Machine.class);
        long eta;
        void add(EntityType<?> type,long remaining){counts.merge(Machine.of(type),1,Integer::sum);eta=Math.max(eta,remaining);}
    }
    private static final class Batch {
        final long due;
        final EnumMap<Phase,Group> groups=new EnumMap<>(Phase.class);
        Batch(long now){due=now+BATCH_TICKS;}
    }
    private static final class Group {
        final EnumMap<Machine,Integer> counts=new EnumMap<>(Machine.class);
        long latest;
    }
    static final class Returns {
        private record Leg(Machine machine,long due){}
        private final Map<UUID,Leg> legs=new HashMap<>();
        private boolean dirty;
        private ResourceLocation dimension;
        void start(UUID id,Machine machine,long due){legs.put(id,new Leg(machine,due));dirty=true;}
        void finish(UUID id){if(legs.remove(id)!=null)dirty=true;}
        boolean isEmpty(){return legs.isEmpty();}
        void inDimension(ResourceLocation current){if(!Objects.equals(current,dimension)){dimension=current;dirty=true;}}
        FlightNotice update(long now){
            if(legs.values().removeIf(leg->now-leg.due>=100))dirty=true;
            if(!dirty)return null;
            dirty=false;
            var counts=new EnumMap<Machine,Integer>(Machine.class);long eta=0;
            for(var leg:legs.values()){counts.merge(leg.machine,1,Integer::sum);eta=Math.max(eta,leg.due-now);}
            return new FlightNotice(Phase.RETURNING,eta,counts.entrySet().stream().map(e->new Unit(e.getKey(),e.getValue())).toList());
        }
    }
    @Override public Type<FlightNotice> type(){return TYPE;}

    static void refreshReturns(ServerLevel level){
        var statuses=new HashMap<ServerPlayer,ReturnStatus>();
        for(var origin:level.getServer().getAllLevels())FieldTransit.get(origin).collectBoxReturns(origin,statuses);
        for(var player:level.getServer().getPlayerList().getPlayers()){
            var status=statuses.get(player);
            if(status!=null){
                notifiedReturns.add(player);
                send(player,new FlightNotice(Phase.TOOLBOX_RETURNING,status.eta,status.counts.entrySet().stream().map(e->new Unit(e.getKey(),e.getValue())).toList()));
            }else if(notifiedReturns.remove(player))send(player,new FlightNotice(Phase.TOOLBOX_RETURNING,0,List.of()));
        }
    }

    static void flight(ServerPlayer player,Phase phase,Entity unit,Vec3 destination){
        double speed=FlightTravel.speed(unit);
        long eta=destination==null?0:FlightTravel.duration(unit.position(),destination,speed);
        if(phase==Phase.RETURNING){
            if(unit instanceof MechanicalBee&&!FieldService.linked(unit))unit.getPersistentData().putBoolean(NETWORK_SORTIE,true);
            returning(player,unit.getUUID(),unit.getType(),eta);
        }
        else queue(player,phase,unit.getType(),eta);
    }
    public static void clearAutomaticReturn(Entity unit){unit.getPersistentData().remove(AUTOMATIC_RETURN);}
    public static void finishAutomaticReturn(Entity unit,UUID owner){
        if(!(unit.level() instanceof ServerLevel level)||unit.getPersistentData().getInt(AUTOMATIC_RETURN)==0)return;
        clearAutomaticReturn(unit);
        var player=owner==null?null:level.getServer().getPlayerList().getPlayer(owner);
        if(player!=null)arrived(player,unit.getUUID(),unit.getType());
    }
    public static void automaticReturn(Entity unit,boolean damaged,Vec3 destination,UUID owner){
        if(!(unit.level() instanceof ServerLevel level)||owner==null)return;
        int reason=damaged?2:1;var data=unit.getPersistentData();
        if(data.getInt(AUTOMATIC_RETURN)>=reason)return;
        var player=level.getServer().getPlayerList().getPlayer(owner);if(player==null)return;
        data.putInt(AUTOMATIC_RETURN,reason);
        if(!FieldService.linked(unit)&&unit instanceof MechanicalBee)data.putBoolean(NETWORK_SORTIE,true);
        flight(player,damaged?Phase.DAMAGE_RETURNING:Phase.RESUPPLY_RETURNING,unit,player.level()==level?destination:null);
    }
    static void queue(ServerPlayer player,Phase phase,EntityType<?> unit,long eta){queue(player,phase,Machine.of(unit),eta);}
    static void returning(ServerPlayer player,UUID unit,EntityType<?> type,long eta){
        ordinaryReturns.computeIfAbsent(player,k->new Returns()).start(unit,Machine.of(type),player.server.overworld().getGameTime()+eta);
    }
    static void cancelReturn(ServerPlayer player,UUID unit){var returns=ordinaryReturns.get(player);if(returns!=null)returns.finish(unit);}
    static void arrived(ServerPlayer player,UUID unit,EntityType<?> type){arrived(player,unit,Machine.of(type));}
    private static void arrived(ServerPlayer player,UUID unit,Machine machine){cancelReturn(player,unit);queue(player,Phase.RETURNED,machine,0);}
    private static void queue(ServerPlayer player,Phase phase,Machine unit,long eta){
        long now=player.server.overworld().getGameTime();var b=pending.get(player);
        if(b==null){b=new Batch(now);pending.put(player,b);}
        var group=b.groups.computeIfAbsent(phase,k->new Group());group.counts.merge(unit,1,Integer::sum);
        if(eta>0)group.latest=Math.max(group.latest,now+eta);
    }
    public static void returnedToPort(ServerLevel level,UUID owner,CompoundTag unit){
        if(owner==null)return;var player=level.getServer().getPlayerList().getPlayer(owner);if(player==null)return;
        var machine=unit.getBoolean("MechanicalGuardian")?Machine.GUARDIAN:unit.getBoolean("MechanicalParrot")?Machine.PARROT:unit.getBoolean("MechanicalPhantom")?Machine.PHANTOM:Machine.BEE;
        if(unit.hasUUID("UUID"))arrived(player,unit.getUUID("UUID"),machine);
        else queue(player,Phase.RETURNED,machine,0);
    }
    static void flush(ServerLevel level){
        if(level!=level.getServer().overworld())return;
        for(var it=ordinaryReturns.entrySet().iterator();it.hasNext();){
            var e=it.next();var p=e.getKey();if(p==null||p.hasDisconnected()){it.remove();continue;}
            if(p.server!=level.getServer())continue;
            e.getValue().inDimension(p.level().dimension().location());
            var update=e.getValue().update(level.getGameTime());if(update!=null)send(p,update);
            if(e.getValue().isEmpty())it.remove();
        }
        for(var it=pending.entrySet().iterator();it.hasNext();){
            var e=it.next();var p=e.getKey();var b=e.getValue();
            if(p==null||p.hasDisconnected()){it.remove();continue;}
            if(p.server!=level.getServer()||level.getGameTime()<b.due)continue;
            for(var phase:Phase.values()){
                var group=b.groups.get(phase);if(group==null)continue;
                var units=group.counts.entrySet().stream().map(k->new Unit(k.getKey(),k.getValue())).toList();
                send(p,new FlightNotice(phase,group.latest==0?0:Math.max(1,group.latest-level.getGameTime()),units));
            }
            it.remove();
        }
    }
    private static void send(ServerPlayer player,FlightNotice notice){
        PacketDistributor.sendToPlayer(player,notice);
        if(notice.phase==Phase.DEPLOYED||notice.phase==Phase.RETURNED)ToolboxSounds.local(player,notice.phase==Phase.DEPLOYED);
    }
}
