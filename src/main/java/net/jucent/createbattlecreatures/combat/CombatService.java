package net.jucent.createbattlecreatures.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import java.util.stream.Stream;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.compat.MovingStructures;
import net.jucent.createbattlecreatures.transport.TransportStation;

public final class CombatService {
    @SubscribeEvent public void preventScoutTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event){
        if(event.getNewAboutToBeSetTarget() instanceof ReconBat)event.setNewAboutToBeSetTarget(null);
    }
    private static final Map<ServerLevel,Map<net.minecraft.core.BlockPos,net.jucent.createbattlecreatures.bee.BeePortEntity>> ports=new WeakHashMap<>();
    public static List<net.jucent.createbattlecreatures.bee.BeePortEntity> loadedPorts(ServerLevel level,UUID network){return ports.getOrDefault(level,Map.of()).values().stream().filter(p->!p.isRemoved()&&MovingStructures.loadedBlockEntity(level,p.getBlockPos())==p&&Objects.equals(p.network,network)).toList();}
    public static void registerPort(ServerLevel level,net.jucent.createbattlecreatures.bee.BeePortEntity port){ports.computeIfAbsent(level,k->new HashMap<>()).put(port.getBlockPos(),port);stations.computeIfAbsent(level,k->new HashMap<>());}
    public static void ensurePortRegistered(ServerLevel level,BeePortEntity port){
        var index=ports.get(level);if(index==null||index.get(port.getBlockPos())!=port)registerPort(level,port);
    }
    public static void unregisterPort(ServerLevel level,net.jucent.createbattlecreatures.bee.BeePortEntity port){var index=ports.get(level);if(index!=null)index.remove(port.getBlockPos(),port);}
    public static java.util.Collection<net.jucent.createbattlecreatures.bee.BeePortEntity> deliveryPorts(ServerLevel level){return ports.getOrDefault(level,Map.of()).values();}
    public static BeePortEntity findPort(ServerLevel level,net.jucent.createbattlecreatures.bee.MechanicalBee bee){
        var index=ports.get(level);if(index==null)return null;

        if(bee.home()!=null){
            if(MovingStructures.loadedChunk(level,bee.home())==null)return null;
            if(MovingStructures.loadedBlockEntity(level,bee.home()) instanceof BeePortEntity home
                &&home.accepts(bee)&&home.canHost(bee.getUUID()))return home;
        }
        boolean known=bee.homeNetworkKnown();UUID network=bee.homeNetwork();
        double radius=CombatRules.config.homeSearchRadius();var position=MovingStructures.world(bee);
        return index.values().stream().filter(p->!p.isRemoved()&&MovingStructures.loadedBlockEntity(level,p.getBlockPos())==p
            &&p.flightAvailable()&&p.accepts(bee)&&p.canHost(bee.getUUID())
            &&(!known||Objects.equals(network,p.network))
            &&(known&&network!=null||position.distanceToSqr(p.worldCenter())<=radius*radius))
            .min(Comparator.<BeePortEntity>comparingInt(p->p.hasCompatibleSupply(bee)?0:1)
                .thenComparingDouble(p->position.distanceToSqr(p.worldCenter()))).orElse(null);
    }
    private static final Map<ServerLevel,TargetAllocation> fireControl=new WeakHashMap<>();
    public static LivingEntity chooseTarget(ServerLevel level,net.jucent.createbattlecreatures.bee.MechanicalBee bee,
                                            Collection<LivingEntity> targets,LivingEntity current) {
        if(bee.holdsGuardianTarget(current,level.getGameTime())&&targets.contains(current))return current;
        var candidates=new ArrayList<TargetAllocation.Candidate>();
        for(var target:targets)if(bee.enemy(target)&&(!bee.isParrot()||net.jucent.createbattlecreatures.parrot.Interception.flying(target)))candidates.add(new TargetAllocation.Candidate(
            target.getUUID(),target.getHealth()+target.getAbsorptionAmount(),bee.distanceToSqr(target),(!bee.isParrot()||loadedRay(level,bee.getEyePosition(),target.getEyePosition()))&&bee.hasLineOfSight(target)));
        UUID chosen=fireControl.computeIfAbsent(level,k->new TargetAllocation()).choose(bee.getUUID(),
            current==null?null:current.getUUID(),candidates,bee.plannedDamage(),level.getGameTime(),
            Math.max(1,net.jucent.createbattlecreatures.bee.BeeRules.config.scanIntervalTicks()*3));
        return chosen!=null&&level.getEntity(chosen) instanceof LivingEntity living?living:null;
    }
    private static void taskTargets(ServerLevel level,BattleLedger.Task task,
                                     net.jucent.createbattlecreatures.bee.MechanicalBee bee,List<LivingEntity> targets) {
        var station=station(level,task.station);
        if(station==null)return;
        boolean patrol=task.patrol;
        if(patrol){task=station.patrolContact(task,BattleData.get(level).ledger);if(task==null)return;}
        int slot=station.slotOf(task);
        for(var mark:task.targets.values()) {
            if(!task.awaitingScout&&level.getGameTime()-mark.seenAt>=CombatRules.config.targetTtlTicks())continue;
            var entity=level.getEntity(mark.id);
            if(entity instanceof LivingEntity living&&bee.enemy(living)){
                var world=MovingStructures.world(living);
                if(patrol?trackedContact(level,station,slot,mark,world):slot>=0
                    ?station.inScoutArea(slot,world.x,world.z)&&station.inScoutArea(slot,mark.position.x(),mark.position.z())
                    :station.inRange(world.x,world.z))targets.add(living);
            }
        }
    }
    public static LivingEntity targetFor(ServerLevel level,UUID network,net.jucent.createbattlecreatures.bee.MechanicalBee bee,LivingEntity current) {
        var targets=new ArrayList<LivingEntity>();
        for(var task:BattleData.get(level).ledger.tasks.values())
            if(!task.patrol&&task.network.equals(network)&&task.phase==BattleLedger.Phase.ACTIVE)taskTargets(level,task,bee,targets);
        return chooseTarget(level,bee,targets,current);
    }
    public static LivingEntity targetForTask(ServerLevel level,BattleLedger.Task task,
                                              net.jucent.createbattlecreatures.bee.MechanicalBee bee,boolean inRange) {
        var targets=new ArrayList<LivingEntity>();taskTargets(level,task,bee,targets);
        if(inRange)targets.removeIf(t->bee.distanceToSqr(t)>bee.attackRange()*bee.attackRange()||bee.isParrot()&&!loadedRay(level,bee.getEyePosition(),t.getEyePosition())||!bee.isPhantom()&&!bee.guardianBreaching()&&!bee.hasLineOfSight(t));
        return chooseTarget(level,bee,targets,bee.getTarget());
    }
    public static boolean patrolTargetValid(ServerLevel level,BattleLedger.Task patrol,LivingEntity target){
        var station=station(level,patrol.station);if(station==null)return false;
        var contact=station.patrolContact(patrol,BattleData.get(level).ledger);
        var mark=contact==null?null:contact.targets.get(target.getUUID());
        return mark!=null&&trackedContact(level,station,station.slotOf(patrol),mark,MovingStructures.world(target));
    }
    private static boolean trackedContact(ServerLevel level,ReconStationEntity station,int slot,BattleLedger.Target mark,net.minecraft.world.phys.Vec3 world){

        return slot>=0&&level.getGameTime()-mark.seenAt<CombatRules.config.targetTtlTicks()
            &&level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(world))&&station.inScoutPursuit(slot,world)
            &&station.inScoutPursuit(slot,new net.minecraft.world.phys.Vec3(mark.position.x(),mark.position.y(),mark.position.z()));
    }
    public static void releaseTarget(ServerLevel level,UUID unit){var control=fireControl.get(level);if(control!=null)control.release(unit);}
    public static LivingEntity chooseTarget(ServerLevel level,UUID unit,LivingEntity current,List<TargetAllocation.Candidate> candidates,double damage,int ttl){
        UUID chosen=fireControl.computeIfAbsent(level,k->new TargetAllocation()).choose(unit,current==null?null:current.getUUID(),candidates,damage,level.getGameTime(),ttl);
        return chosen!=null&&level.getEntity(chosen) instanceof LivingEntity living?living:null;
    }
    public static void deferTarget(ServerLevel level,UUID unit,UUID target){fireControl.computeIfAbsent(level,k->new TargetAllocation()).defer(unit,target,
        level.getGameTime()+CombatRules.config.blockedTargetRetryTicks());}
    public static UUID reassign(ServerLevel level,net.jucent.createbattlecreatures.bee.MechanicalBee bee,net.jucent.createbattlecreatures.bee.BeePortEntity port,UUID previous){if(bee.resupplyReturning()||port.redstoneMode||port.network==null)return null;var station=station(level,port.network);if(station==null||!station.enabled||!station.inRange(bee.getX(),bee.getZ()))return null;var data=BattleData.get(level);var tasks=data.ledger.tasks.values().stream().filter(t->t.network.equals(port.network)&&t.priority>0&&!t.patrol&&!station.followsPatrol(t)&&wanted(level,t,bee.supportMode())&&!t.awaitingScout&&t.phase==BattleLedger.Phase.ACTIVE&&!t.targets.isEmpty()).sorted(Comparator.comparingDouble(t->t.anchor.distanceSquared(new BattleLedger.Position(bee.getX(),bee.getY(),bee.getZ())))).toList();for(var t:tasks){var next=previous==null?data.ledger.enlist(t,bee.getUUID(),portId(level,port),station.policyFor(t),level.getGameTime()):data.ledger.adopt(previous,t,station.policyFor(t),level.getGameTime());if(next!=null){data.setDirty();return next.id;}}return null;}
    public static Map<String,Integer> available(ServerLevel level,ReconStationEntity station){
        Map<String,Integer> counts=new LinkedHashMap<>();var index=ports.getOrDefault(level,Map.of());
        for(var collector:collectors(level,station))if(collector.availableUnit()&&!collector.localMode())counts.merge(SupportCatalog.ALLAY,1,Integer::sum);
        var types=SupportCatalog.values();
        for(var port:index.values())if(!port.isRemoved()&&MovingStructures.loadedBlockEntity(level,port.getBlockPos())==port&&station.id.equals(port.network)&&port.flightAvailable()&&station.inRange(port.worldCenter().x,port.worldCenter().z))
            for(var id:port.unitIds()){int mode=port.unitMode(id);for(var type:types)if(!type.id().equals(SupportCatalog.GUARDIAN)&&SupportCatalog.matches(type.id(),mode))counts.merge(type.id(),1,Integer::sum);}
        return counts;
    }
    static void dispatch(ServerLevel level,BattleData data,Map<UUID,ReconStationEntity> stations){var index=ports.computeIfAbsent(level,k->new HashMap<>());index.values().removeIf(p->p.isRemoved()||MovingStructures.loadedBlockEntity(level,p.getBlockPos())!=p);
        var readyByPort=new HashMap<BeePortEntity,List<BeePortEntity.ReadyUnit>>();
        var ordered=new ArrayList<>(data.ledger.tasks.values());ordered.sort(Comparator.comparingInt((BattleLedger.Task t)->t.priority).reversed());Set<UUID> emergencies=new HashSet<>();
        for(var task:ordered){var station=stations.get(task.station);
            if(station==null||!station.enabled||task.priority==0||!task.open()||task.phase!=BattleLedger.Phase.ACTIVE
                ||(!task.patrol&&task.targets.isEmpty())||task.awaitingScout||task.formation==null||task.formation.isEmpty())continue;
            boolean emergency=task.priority==2&&!task.patrol&&!station.followsPatrol(task);
            if(emergency&&!emergencies.add(task.network))continue;
            if(task.patrol){
                reconcilePatrol(level,data,task);
            }else for(var commitment:List.copyOf(data.ledger.commitments.values()))if(commitment.task.equals(task.id)&&commitment.occupies()){
    var aircraft=level.getEntity(commitment.unit);boolean wrong=aircraft instanceof net.jucent.createbattlecreatures.bee.MechanicalBee bee&&!matches(task,bee.supportMode());
    if(aircraft==null)for(var home:index.values())if(home.bound(commitment.unit)&&!matches(task,home.unitMode(commitment.unit)))wrong=true;
    if(wrong){data.ledger.withdraw(commitment.id);data.setDirty();}
}
var policy=station.policyFor(task);int demand=data.ledger.demand(task,policy,level.getGameTime());
            task.dispatchReady=0;task.dispatchCapped=false;
            if(demand==0&&!task.allowIncomplete&&task.batchMissing>0){task.dispatchCapped=true;continue;}
            if(demand==0&&!emergency)continue;
            var candidates=index.values().stream().filter(p->(emergency||!p.redstoneMode)&&task.network.equals(p.network)&&p.flightAvailable()&&station.inRange(p.worldCenter().x,p.worldCenter().z)).sorted(Comparator.comparingDouble(p->{var c=p.worldCenter();return task.anchor.distanceSquared(new BattleLedger.Position(c.x,c.y,c.z));})).toList();
            if(emergency&&!task.allowIncomplete&&collectDispatchPlan(level,data.ledger,task,station,candidates,readyByPort,demand).isEmpty())continue;
            if(emergency){demand=Math.max(0,Math.min(task.batchMissing,policy.maxConcurrent-data.ledger.activeCount(task.id)));}if(emergency&&task.open()&&task.phase==BattleLedger.Phase.ACTIVE&&!task.targets.isEmpty()){
                for(var old:List.copyOf(data.ledger.commitments.values())){if(demand<=0)break;var source=data.ledger.tasks.get(old.task);if(source==null||source.patrol||!source.network.equals(task.network)||source.priority>=2||!old.occupies())continue;var entity=level.getEntity(old.unit);net.jucent.createbattlecreatures.bee.BeePortEntity transit=null;for(var port:index.values())if(task.network.equals(port.network)&&port.flightAvailable()&&station.inRange(port.worldCenter().x,port.worldCenter().z)&&port.hasTransit(old.unit)&&wanted(level,task,port.unitMode(old.unit))){transit=port;break;}if(!(entity instanceof net.jucent.createbattlecreatures.bee.MechanicalBee)&&transit==null)continue;if(entity instanceof net.jucent.createbattlecreatures.bee.MechanicalBee bee&&(!station.inRange(bee.getX(),bee.getZ())||!bee.ready()||!wanted(level,task,bee.supportMode())))continue;var next=data.ledger.preempt(old.id,task,level.getGameTime());if(next!=null){if(entity instanceof net.jucent.createbattlecreatures.bee.MechanicalBee bee)bee.assignment(next.id);if(transit!=null)transit.retarget(old.unit,next.id,task);data.ledger.consumePreempted(task,policy,level.getGameTime());demand--;}}
                for(var bee:level.getEntitiesOfClass(net.jucent.createbattlecreatures.bee.MechanicalBee.class,new AABB(station.worldCenter(),station.worldCenter()).inflate(CombatRules.config.networkRadius()),b->b.manualSortie()&&wanted(level,task,b.supportMode())&&b.ready()&&station.inRange(b.getX(),b.getZ()))){if(demand<=0)break;var home=bee.home();if(home==null||!(MovingStructures.loadedBlockEntity(level,home) instanceof net.jucent.createbattlecreatures.bee.BeePortEntity port)||!task.network.equals(port.network)||!port.bound(bee.getUUID())||!port.flightAvailable()||!station.inRange(port.worldCenter().x,port.worldCenter().z))continue;var next=data.ledger.enlist(task,bee.getUUID(),portId(level,port),policy,level.getGameTime());if(next!=null){bee.assignment(next.id);demand--;}}

            }
            demand=data.ledger.demand(task,policy,level.getGameTime());if(demand==0)continue;
            var batch=new ArrayList<UUID>();boolean failed=false;
            for(var unit:collectDispatchPlan(level,data.ledger,task,station,candidates,readyByPort,demand)){
                var port=unit.port;var collector=unit.collector;
                var origin=port!=null?portId(level,port):UUID.nameUUIDFromBytes((level.dimension().location()+":collector:"+collector.getBlockPos().asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                var promise=data.ledger.reserve(task,unit.id,origin,policy,level.getGameTime());if(promise==null)continue;
                if(port!=null?port.schedule(unit.id,promise.id,task):collector.schedule(task,promise.id)){data.ledger.depart(promise.id,policy,level.getGameTime());batch.add(promise.id);}
                else{failed=true;data.ledger.withdraw(promise.id);data.ledger.finishReturn(promise.id);}data.setDirty();
            }
            if(failed&&!task.allowIncomplete){for(UUID id:batch)data.ledger.withdraw(id);continue;}
            data.ledger.groupSortie(batch,!task.allowIncomplete,level.getGameTime());
        }
    }
    private static List<DispatchUnit> collectDispatchPlan(ServerLevel level,BattleLedger ledger,BattleLedger.Task task,ReconStationEntity station,List<BeePortEntity> candidates,Map<BeePortEntity,List<BeePortEntity.ReadyUnit>> readyByPort,int limit){
        if(limit<=0)return List.of();
        var missing=new LinkedHashMap<>(task.formation);
        for(var commitment:ledger.commitments.values())if(commitment.task.equals(task.id)&&commitment.occupies()){
            int mode=activeMode(level,task,commitment.unit);
            takeFormationSlot(missing,mode);
        }
        Stream<DispatchUnit> allays=missing.getOrDefault(SupportCatalog.ALLAY,0)>0?collectors(level,station).stream()
            .filter(collector->collector.readySupport()&&!ledger.reserved(collector.unit))
            .map(collector->new DispatchUnit(collector.unit,5,null,collector)):Stream.empty();
        var aircraft=candidates.stream().flatMap(port->readyByPort.computeIfAbsent(port,BeePortEntity::readyUnits).stream()
            .filter(unit->!ledger.reserved(unit.id())).map(unit->new DispatchUnit(unit.id(),unit.mode(),port,null)));
        Iterable<DispatchUnit> ready=Stream.concat(allays,aircraft)::iterator;
        if(task.allowIncomplete)return dispatchPlan(missing,ready,limit,true);
        int requested=missing.values().stream().mapToInt(Integer::intValue).sum();
        var planned=dispatchPlan(missing,ready,requested,true);
        task.dispatchReady=planned.size();task.dispatchCapped=limit<requested;
        return !task.dispatchCapped&&planned.size()==requested?planned:List.of();
    }
    private static void reconcilePatrol(ServerLevel level,BattleData data,BattleLedger.Task task){
        var remaining=new LinkedHashMap<>(task.formation);
        var active=data.ledger.commitments.values().stream().filter(c->c.task.equals(task.id)&&c.occupies())
            .sorted(Comparator.comparingInt(c->switch(c.state){case FIGHTING->0;case EN_ROUTE->1;default->2;})).toList();
        var unknown=new ArrayList<BattleLedger.Commitment>();
        for(var member:active){
            int mode=activeMode(level,task,member.unit);
            if(mode<=0){unknown.add(member);continue;}
            if(!takeFormationSlot(remaining,mode)){member.launchGroup=null;data.ledger.withdraw(member.id);data.setDirty();}
        }

        int unclassified=remaining.values().stream().mapToInt(Integer::intValue).sum();
        for(var member:unknown)if(unclassified--<=0){member.launchGroup=null;data.ledger.withdraw(member.id);data.setDirty();}
    }
    private static boolean takeFormationSlot(Map<String,Integer> remaining,int mode){
        for(var entry:remaining.entrySet())if(!entry.getKey().equals(SupportCatalog.GUARDIAN)&&entry.getValue()>0&&SupportCatalog.matches(entry.getKey(),mode)){
            entry.setValue(entry.getValue()-1);return true;
        }
        if(remaining.getOrDefault(SupportCatalog.GUARDIAN,0)>0&&SupportCatalog.matches(SupportCatalog.GUARDIAN,mode)){
            remaining.computeIfPresent(SupportCatalog.GUARDIAN,(type,count)->count-1);return true;
        }
        return false;
    }
    private static boolean matches(BattleLedger.Task task,int mode){return task.formation!=null&&task.formation.keySet().stream().anyMatch(type->SupportCatalog.matches(type,mode));}
    private static int activeType(ServerLevel level,BattleLedger.Task task,String type){
        int count=0;
        for(var c:BattleData.get(level).ledger.commitments.values())if(c.task.equals(task.id)&&c.occupies()){
            if(SupportCatalog.matches(type,activeMode(level,task,c.unit)))count++;
        }return count;
    }
    private static int activeMode(ServerLevel level,BattleLedger.Task task,UUID unit){
        var entity=level.getEntity(unit);
        if(entity instanceof net.jucent.createbattlecreatures.bee.MechanicalBee bee)return bee.supportMode();
        if(entity instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay)return 5;
        var recon=station(level,task.station);
        if(recon!=null)for(var collector:collectors(level,recon))if(Objects.equals(collector.unit,unit))return 5;
        for(var port:ports.getOrDefault(level,Map.of()).values())if(port.bound(unit))return port.unitMode(unit);
        return -1;
    }
    private static boolean wanted(ServerLevel level,BattleLedger.Task task,int mode){
        if(task.formation==null)return false;
        return task.formation.entrySet().stream().anyMatch(entry->SupportCatalog.matches(entry.getKey(),mode)&&activeType(level,task,entry.getKey())<entry.getValue());
    }
    record DispatchUnit(UUID id,int mode,BeePortEntity port,TransportStation collector){}
    static List<DispatchUnit> dispatchPlan(Map<String,Integer> missing,Iterable<DispatchUnit> ready,int limit,boolean incomplete){
        int requested=missing.values().stream().mapToInt(Integer::intValue).sum();
        if(limit<=0||!incomplete&&limit<requested)return List.of();
        var remaining=new LinkedHashMap<>(missing);var selected=new ArrayList<DispatchUnit>();var seen=new HashSet<UUID>();
        for(var it=ready.iterator();selected.size()<Math.min(limit,requested)&&it.hasNext();){
            var unit=it.next();
            if(!seen.add(unit.id))continue;
            if(takeFormationSlot(remaining,unit.mode))selected.add(unit);
        }
        return incomplete||selected.size()==requested?selected:List.of();
    }
    private static List<net.jucent.createbattlecreatures.transport.TransportStation> collectors(ServerLevel level,ReconStationEntity recon){
        return net.jucent.createbattlecreatures.transport.TransportCoordinator.get(level).networkStations(recon);
    }
    private static UUID portId(ServerLevel level,net.jucent.createbattlecreatures.bee.BeePortEntity port){return UUID.nameUUIDFromBytes((level.dimension().location()+":"+port.getBlockPos().asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8));}

    private static final Map<ServerLevel,Map<UUID,ReconStationEntity>> stations=new WeakHashMap<>();
    private static final Map<net.minecraft.server.level.ServerPlayer,TargetMarksPayload> sentMarks=new WeakHashMap<>();
    public static void syncMarks(ServerLevel level,BattleData data){for(var player:level.players()){List<TargetMarksPayload.Mark> marks=new ArrayList<>();if(data!=null)for(var t:data.ledger.tasks.values()){var station=station(level,t.station);if(station==null||!station.enabled||!t.open())continue;int slot=station.slotOf(t);if(slot<0||station.settings[slot].priority==0)continue;for(var target:t.targets.values()){var entity=level.getEntity(target.id);if((t.awaitingScout||level.getGameTime()-target.seenAt<CombatRules.config.targetTtlTicks())&&entity!=null&&entity.distanceToSqr(player)<=Math.pow(CombatRules.config.networkRadius()+64,2)&&marks.size()<4096)marks.add(new TargetMarksPayload.Mark(entity.getId(),t.color));}}net.jucent.createbattlecreatures.field.FieldService.appendScoutMarks(level,player,marks);var packet=new TargetMarksPayload(level.dimension().location(),List.copyOf(marks));if(!packet.equals(sentMarks.get(player))){net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,packet);sentMarks.put(player,packet);}}}
    public static void register(ServerLevel level,ReconStationEntity station){stations.computeIfAbsent(level,k->new HashMap<>()).put(station.id,station);}
    public static java.util.Collection<ReconStationEntity> deliveryStations(ServerLevel level){return stations.getOrDefault(level,Map.of()).values();}
    public static ReconStationEntity station(ServerLevel level,UUID id){var map=stations.get(level);if(map==null)return null;var s=map.get(id);return s!=null&&!s.isRemoved()&&MovingStructures.loadedBlockEntity(level,s.getBlockPos())==s?s:null;}
    public static boolean enemy(LivingEntity target,UUID owner,ServerLevel level){return enemy(target,owner,level,null);}
    public static boolean enemy(LivingEntity target,UUID owner,ServerLevel level,BioFilterRules filter){
        if(!target.isAlive()||target.isSpectator()||target instanceof Player||target instanceof net.jucent.createbattlecreatures.bee.MechanicalBee||target instanceof ReconBat||target instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay||target instanceof TamableAnimal tame&&tame.isTame())return false;
        var player=owner==null?null:level.getPlayerByUUID(owner);
        if(player!=null&&player.isAlliedTo(target))return false;
        return filter==null?target instanceof Enemy:filter.matches(target);
    }
    public static boolean loadedRay(ServerLevel level,net.minecraft.world.phys.Vec3 a,net.minecraft.world.phys.Vec3 b){int x0=(int)Math.floor(Math.min(a.x,b.x))>>4,x1=(int)Math.floor(Math.max(a.x,b.x))>>4,z0=(int)Math.floor(Math.min(a.z,b.z))>>4,z1=(int)Math.floor(Math.max(a.z,b.z))>>4;for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)if(!level.hasChunk(x,z))return false;return true;}
    private static void validateTargets(ServerLevel level,BattleData data,Set<UUID> coverage){
        long now=level.getGameTime();int ttl=CombatRules.config.targetTtlTicks();
        for(var task:data.ledger.tasks.values())if(task.open()&&!task.patrol){
            var station=station(level,task.station);if(station==null){coverage.remove(task.id);continue;}
            int slot=task.scout==null?-1:station.slotOf(task);
            if(slot>=0){
                BattleLedger.Target anchor=null;
                double nearest=Double.POSITIVE_INFINITY,totalHealth=0;int contacts=0;
                for(var target:List.copyOf(task.targets.values())){
                    var entity=level.getEntity(target.id);
                    if(!(entity instanceof LivingEntity living))continue;
                    var world=MovingStructures.world(living);
                    if(!enemy(living,station.owner,level,station.filterRules())||!station.inScoutPursuit(slot,world)){
                        station.deferScoutTarget(target.id,now);data.ledger.removeTarget(target.id);continue;
                    }
                    if(now-target.seenAt>=ttl||!station.inScoutArea(slot,world.x,world.z)
                        ||!station.inScoutArea(slot,target.position.x(),target.position.z()))continue;
                    contacts++;totalHealth+=living.getHealth();
                    double distance=task.anchor.distanceSquared(target.position);
                    if(distance<nearest){nearest=distance;anchor=target;}
                }
                if(anchor==null)coverage.remove(task.id);else task.anchor=anchor.position;
                task.totalHealth=totalHealth;
                var c=CombatRules.config;
                task.computedDemand=SupportDemand.calculate(contacts,totalHealth,task.priority,c.enemyWeight(),c.healthWeight(),c.mediumSupportMultiplier(),c.maxConcurrent());

                if(task.targets.values().stream().anyMatch(t->now-t.seenAt<ttl)){
                    for(var target:List.copyOf(task.targets.values()))if(now-target.seenAt>=ttl){station.deferScoutTarget(target.id,now);data.ledger.removeTarget(target.id);}
                }
                continue;
            }
            for(var target:List.copyOf(task.targets.values())){
                var entity=level.getEntity(target.id);
                if(entity instanceof LivingEntity living&&(!enemy(living,station.owner,level,station.filterRules())||!station.inRange(living.getX(),living.getZ())
                    ||task.anchor.distanceSquared(new BattleLedger.Position(living.getX(),living.getY(),living.getZ()))>CombatRules.config.releaseRadius()*CombatRules.config.releaseRadius()))data.ledger.removeTarget(target.id);
            }
            if(task.awaitingScout)continue;
            boolean fresh=task.targets.values().stream().anyMatch(t->now-t.seenAt<ttl);
            for(var target:List.copyOf(task.targets.values()))if(now-target.seenAt>=ttl){if(fresh)data.ledger.removeTarget(target.id);else coverage.remove(task.id);}
        }
    }
    @SubscribeEvent public void died(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event){if(event.getEntity().level() instanceof ServerLevel level&&stations.containsKey(level)){var data=BattleData.get(level);data.ledger.removeTarget(event.getEntity().getUUID());data.setDirty();}}

    @SubscribeEvent public void patrolAircraftUnloaded(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event){
        var unit=event.getEntity();
        if(!(event.getLevel() instanceof ServerLevel level)
            ||!(unit instanceof net.jucent.createbattlecreatures.bee.MechanicalBee)
            ||unit.getRemovalReason()!=net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK)return;
        var data=BattleData.get(level);
        var promise=data.ledger.current(unit.getUUID());
        var task=promise==null?null:data.ledger.tasks.get(promise.task);
        if(task==null||!task.patrol)return;
        data.ledger.resupplyReturns.add(unit.getUUID());
        data.ledger.withdraw(promise.id);data.ledger.finishReturn(promise.id);data.setDirty();
    }
    @SubscribeEvent public void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel level){stations.remove(level);ports.remove(level);fireControl.remove(level);net.jucent.createbattlecreatures.transport.TransportStation.unload(level);}}
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public void transportDrop(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
        if(event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item&&event.getLevel() instanceof ServerLevel level)
            net.jucent.createbattlecreatures.transport.TransportCoordinator.itemJoined(level,item);
    }
    @SubscribeEvent public void transportTick(LevelTickEvent.Post event){if(event.getLevel() instanceof ServerLevel level)net.jucent.createbattlecreatures.transport.TransportCoordinator.tick(level);}
    public static void sight(ServerLevel level,ReconStationEntity station,LivingEntity target){var data=BattleData.get(level);data.ledger.observe(station.id,station.id,level.dimension().location().toString(),station.address,target.getUUID(),new BattleLedger.Position(target.getX(),target.getY(),target.getZ()),level.getGameTime());data.setDirty();}
    private static void endUnloadedBattles(ServerLevel level,BattleData data,Map<UUID,ReconStationEntity> map){
        if(data.ledger.tasks.isEmpty()&&data.ledger.escortReturns.isEmpty())return;
        Map<Long,Boolean> loaded=new HashMap<>();
        var ended=data.ledger.cancelUnloadedTasks(p->{
            if(!Double.isFinite(p.x()+p.y()+p.z()))return false;
            var world=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(p.x(),p.y(),p.z()));
            var pos=net.minecraft.core.BlockPos.containing(world);long key=net.minecraft.world.level.ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4);
            return loaded.computeIfAbsent(key,k->level.isPositionEntityTicking(pos));
        },target->{var entity=level.getEntity(target.id);return entity==null?target.position:new BattleLedger.Position(entity.getX(),entity.getY(),entity.getZ());});
        if(!ended.isEmpty())data.setDirty();
        for(UUID id:List.copyOf(data.ledger.escortReturns)){
            var station=map.get(id);
            if(station==null||station.isRemoved()||MovingStructures.loadedBlockEntity(level,station.getBlockPos())!=station)continue;
            station.resumeEscortAfterUnload();
            data.ledger.escortReturns.remove(id);data.setDirty();
        }
        if(!ended.isEmpty())syncMarks(level,data);
    }
    private static void updatePatrolLeaders(ServerLevel level,BattleData data,Map<UUID,ReconStationEntity> map){
        for(var task:data.ledger.tasks.values())if(task.patrol&&task.open()){
            var station=map.get(task.station);
            var leader=station==null||station.isRemoved()?null:station.patrolLeader(station.slotOf(task));
            if(leader==null||MovingStructures.loadedBlockEntity(level,station.getBlockPos())!=station||!station.portFrame().valid()){
                data.ledger.cancel(task.id);data.setDirty();
            }else task.anchor=leader;
        }
    }
    @SubscribeEvent public void tick(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var map=stations.get(level);if(map==null){syncMarks(level,null);return;}
        var data=BattleData.get(level);

        updatePatrolLeaders(level,data,map);
        endUnloadedBattles(level,data,map);
        if(level.getGameTime()%CombatRules.config.updateTicks()!=0)return;
        map.values().removeIf(s->s.isRemoved()||MovingStructures.loadedBlockEntity(level,s.getBlockPos())!=s);
        for(var station:map.values())station.refreshTasks(level);
        Set<UUID> coverage=new HashSet<>();for(var task:data.ledger.tasks.values()){var s=map.get(task.station);if(s!=null&&s.covers(task.id,level.getGameTime()))coverage.add(task.id);}
        validateTargets(level,data,coverage);data.ledger.maintainTasks(level.getGameTime(),coverage);data.ledger.resumeCompletedPriorities(level.getGameTime());dispatch(level,data,map);syncMarks(level,data);
        if(level.getGameTime()%1200==0)data.ledger.prune();data.setDirty();
    }
}
