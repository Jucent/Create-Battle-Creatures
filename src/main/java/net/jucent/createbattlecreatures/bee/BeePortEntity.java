package net.jucent.createbattlecreatures.bee;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.energy.*;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import java.util.*;

public final class BeePortEntity extends BlockEntity {

    private final LinkedHashMap<UUID,Long> trafficWaiting=new LinkedHashMap<>();
    private MechanicalBee trafficOwner;
    private long trafficSince,departureRetryAt;
    private final Map<UUID,MechanicalBee> queuedField=new LinkedHashMap<>();
    private boolean queuedFieldNeedsRestore;
    public boolean requestTraffic(MechanicalBee bee){
        long now=level.getGameTime();
        trafficWaiting.entrySet().removeIf(e->now-e.getValue()>40);
        if(trafficOwner!=null&&(!trafficOwner.isAlive()||trafficOwner.isRemoved()||!worldPosition.equals(trafficOwner.home())
            ||trafficOwner.staleTakeoffAt(this)||!trafficOwner.portTransitioning()&&now-trafficSince>120))trafficOwner=null;

        if(trafficOwner==null&&level instanceof ServerLevel server)for(var id:bees){
            var entity=server.getEntity(id);
            if(entity instanceof MechanicalBee active&&active.isAlive()&&active.portTransitioning()&&worldPosition.equals(active.home())&&!active.staleTakeoffAt(this)){trafficOwner=active;trafficSince=now;break;}
        }
        if(trafficOwner==bee)return true;
        trafficWaiting.put(bee.getUUID(),now);
        if(trafficOwner!=null||!trafficWaiting.firstEntry().getKey().equals(bee.getUUID()))return false;
        trafficOwner=bee;trafficSince=now;trafficWaiting.remove(bee.getUUID());return true;
    }
    public void releaseTraffic(MechanicalBee bee){if(trafficOwner==bee)trafficOwner=null;trafficWaiting.remove(bee.getUUID());}
    public net.minecraft.world.phys.Vec3 holdingPoint(MechanicalBee bee){
        int slot=Math.max(0,new ArrayList<>(bees).indexOf(bee.getUUID()));
        double angle=slot*Math.PI/2,radius=Math.max(4,bee.getBbWidth()*2+1);
        var space=flightSpace(bee);
        for(int extra=0;extra<3;extra++){
            var point=flightPoint(Math.cos(angle)*(radius+extra*2),3+slot/4*2,Math.sin(angle)*(radius+extra*2));
            if(space.clear(MechanicalBee.flightPoint(point),MechanicalBee.flightPoint(point)))return point;
        }
        return bee.position();
    }
    private boolean departureReady(MechanicalBee bee){return exitClear(bee)&&requestTraffic(bee);}
    private long frameTick=Long.MIN_VALUE,spaceTick=Long.MIN_VALUE;
    private final Map<net.minecraft.world.entity.EntityType<?>,net.jucent.createbattlecreatures.combat.ScoutCollision> flightSpaces=new HashMap<>();
    public net.jucent.createbattlecreatures.combat.ScoutCollision flightSpace(MechanicalBee bee){
        long now=level.getGameTime();if(spaceTick!=now){flightSpaces.clear();spaceTick=now;}
        return flightSpaces.computeIfAbsent(bee.getType(),type->{
            var nearby=new ArrayList<net.minecraft.world.phys.Vec3>();nearby.add(bee.position());nearby.add(worldCenter());
            if(level instanceof ServerLevel server)for(var id:bees){var entity=server.getEntity(id);if(entity!=null)nearby.add(entity.position());}
            return new net.jucent.createbattlecreatures.combat.ScoutCollision((ServerLevel)level,worldPosition,nearby,bee.getBbWidth()/2+.025,bee.getBbHeight(),Math.min(.35,bee.getBbWidth()/2));
        });
    }
    public boolean exitClear(MechanicalBee bee){return level.getGameTime()>=departureRetryAt&&flightSpace(bee).clearDock(MechanicalBee.flightPoint(flightPoint(0,.5,0)),MechanicalBee.flightPoint(flightPoint(0,3,0)));}
    private net.jucent.createbattlecreatures.compat.MovingStructures.Frame frame;
    public net.jucent.createbattlecreatures.compat.MovingStructures.Frame flightFrame(){
        long now=level.getGameTime();
        if(frame==null||frameTick!=now){frame=net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,worldPosition);frameTick=now;}
        return frame;
    }
    public net.minecraft.world.phys.Vec3 worldCenter(){return flightFrame().center();}
    public net.minecraft.world.phys.Vec3 flightPoint(double x,double y,double z){return flightFrame().point(worldPosition,x,y,z);}
    public net.minecraft.world.phys.Vec3 arrivalPoint(MechanicalBee bee){

        return flightPoint(0,flightFrame().upright()?2:Math.max(3,bee.getBbWidth()+bee.getBbHeight()+1),0);
    }
    public float flightYaw(){return getBlockState().getValue(BeePortBlock.FACING).toYRot()+(float)Math.toDegrees(flightFrame().heading());}
    public boolean flightAvailable(){return flightFrame().valid()&&level instanceof ServerLevel server&&server.isPositionEntityTicking(BlockPos.containing(worldCenter()));}
    private void recordFlightStart(CompoundTag saved,net.minecraft.world.phys.Vec3 position){var list=new ListTag();for(double v:new double[]{position.x,position.y,position.z})list.add(DoubleTag.valueOf(v));saved.put("Pos",list);}

    @Override public void setLevel(Level level){
        super.setLevel(level);
        restoreQueuedField();
    }
    private void restoreQueuedField(){
        if(!queuedFieldNeedsRestore||!(level instanceof ServerLevel))return;
        queuedFieldNeedsRestore=false;
        for(var entry:stored.entrySet())if(entry.getValue().getBoolean("PortQueuedField")){
            var bee=restore(entry.getValue());if(bee!=null)queuedField.put(entry.getKey(),bee);
        }
    }
    @Override public void onLoad(){super.onLoad();net.jucent.createbattlecreatures.combat.NetworkMembers.loaded(this);if(level instanceof ServerLevel sl)net.jucent.createbattlecreatures.combat.CombatService.registerPort(sl,this);}
    public boolean redstoneMode;
    public boolean recovering;
    public boolean prepareRecovery(){if(!(level instanceof ServerLevel sl))return false;List<MechanicalBee> active=new ArrayList<>();for(UUID id:bees){if(stored.containsKey(id))continue;var entity=sl.getEntity(id);if(!(entity instanceof MechanicalBee bee)||!bee.isAlive()||net.jucent.createbattlecreatures.assembly.MachineDelivery.active(bee)||!accepts(bee))return false;active.add(bee);}for(var bee:active){bee.retireMission();if(!store(bee,false))return false;}var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);for(var trip:outbound.values()){data.ledger.withdraw(trip.commitment);data.ledger.finishReturn(trip.commitment);}data.setDirty();outbound.clear();arrival.clear();for(var id:queuedField.keySet()){var saved=stored.get(id);if(saved!=null){saved.remove("PortQueuedField");saved.getCompound("NeoForgeData").remove("FieldNetwork");}}queuedField.clear();trafficWaiting.clear();trafficOwner=null;setChanged();return true;}
    public void restoreAtNewPosition(){var next=new LinkedHashMap<UUID,CompoundTag>();bees.clear();for(var old:stored.values()){UUID id=UUID.randomUUID();var tag=DroneItemData.portable(old);tag.putUUID("UUID",id);tag.putLong("BeeHome",worldPosition.asLong());if(owner!=null)tag.putUUID("BeeOwner",owner);next.put(id,tag);bees.add(id);}stored.clear();stored.putAll(next);arrival.clear();outbound.clear();queuedField.clear();trafficWaiting.clear();trafficOwner=null;setChanged();}
    private long doorUntil;
    public boolean displayDoor;
    public boolean powered(){return level!=null&&level.hasNeighborSignal(worldPosition);}
    public static final int CAPACITY=4;
    public boolean canHost(UUID unit){return bees.contains(unit)||bees.size()<CAPACITY;}
    public boolean observed(){if(!(level instanceof ServerLevel sl))return false;return flightAvailable()&&FlightVisibility.observed(sl,worldCenter(),BionicTechMod.BEE_TYPE.get());}
    public InteractionResult maintenance(Player player){
        claim(player);if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID()))return InteractionResult.FAIL;
        if(!(level instanceof ServerLevel server))return InteractionResult.SUCCESS;
        if(!flightAvailable())return InteractionResult.CONSUME;
        for(var entry:stored.entrySet()){
            UUID id=entry.getKey();if(arrival.containsKey(id)||outbound.containsKey(id)||queuedField.containsKey(id))continue;
            var bee=restore(entry.getValue());if(bee==null)continue;
            var start=flightPoint(0,.5,0);var end=flightPoint(0,3,0);
            bee.moveTo(end.x,end.y,end.z,flightYaw(),0);
            if(!departureReady(bee)){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.exit_blocked"),true);return InteractionResult.CONSUME;}
            bee.moveTo(start.x,start.y,start.z,bee.getYRot(),0);bee.beginMaintenance();bee.beginTakeoff(false);
            if(!server.addFreshEntity(bee)){releaseTraffic(bee);return InteractionResult.FAIL;}
            stored.remove(id);dockedStates.remove(id);syncDisplay();pulseDoor();setChanged();
            player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.maintenance",BeeRules.config.maintenanceTicks()/20),true);return InteractionResult.CONSUME;
        }
        player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.no_parked_machine"),true);return InteractionResult.CONSUME;
    }
    public void pulseDoor(){if(level==null)return;doorUntil=level.getGameTime()+Math.max(2,net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks()/4);if(!displayDoor){displayDoor=true;level.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_OPEN,net.minecraft.sounds.SoundSource.BLOCKS);level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}}
    public boolean completeDeparture(MechanicalBee bee){if(!outbound.containsKey(bee.getUUID())||stored.containsKey(bee.getUUID()))return false;var tag=new CompoundTag();bee.saveWithoutId(tag);stored.put(bee.getUUID(),tag);setChanged();bee.discard();return true;}
    public void deployRedstone(){if(!(level instanceof ServerLevel sl)||!flightAvailable()||!redstoneMode||!powered())return;UUID unit=firstReady();if(unit==null)return;var bee=restore(stored.get(unit));if(bee==null)return;var at=flightPoint(0,.5,0);bee.moveTo(at.x,at.y,at.z,0,0);bee.redstoneMission();if(!departureReady(bee))return;bee.beginTakeoff(false);if(!sl.addFreshEntity(bee)){releaseTraffic(bee);return;}stored.remove(unit);syncDisplay();pulseDoor();setChanged();}
    public UUID network;
    public void linkNetwork(UUID station) {
        if (Objects.equals(network, station)) return;
        network = station;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
    private final LinkedHashMap<UUID,CompoundTag> stored=new LinkedHashMap<>();
    private static final class DockedState {
        CompoundTag tag;final MechanicalBee bee;long supply=-1;Object rules;boolean pending=true;
        DockedState(CompoundTag tag,MechanicalBee bee){this.tag=tag;this.bee=bee;}
    }
    private final Map<UUID,DockedState> dockedStates=new HashMap<>();
    private static final String FLUID_SERVICE_SINCE="PortFluidServiceSince";
    private long supplyRevision;
    private DockedState docked(UUID id,CompoundTag tag){
        if(fluidPort()&&!tag.contains(FLUID_SERVICE_SINCE)){tag.putLong(FLUID_SERVICE_SINCE,level.getGameTime());setChanged();}
        var state=dockedStates.get(id);
        if(state==null||state.tag!=tag){var bee=restore(tag);if(bee==null)return null;state=new DockedState(tag,bee);dockedStates.put(id,state);}
        return state;
    }
    private final Map<UUID,Long> arrival=new HashMap<>();
    private record Outbound(UUID commitment,long due,double x,double y,double z,boolean waiting){
        Outbound(UUID commitment,long due,double x,double y,double z){this(commitment,due,x,y,z,false);}
    }
    private final Map<UUID,Outbound> outbound=new HashMap<>();
    public boolean schedule(UUID unit,UUID commitment,net.jucent.createbattlecreatures.combat.BattleLedger.Task task){
        if(!flightAvailable()||redstoneMode&&(task.patrol||task.priority!=2)||!stored.containsKey(unit)||arrival.containsKey(unit)||outbound.containsKey(unit)||queuedField.containsKey(unit))return false;
        var ready=docked(unit,stored.get(unit));
        if(ready==null||!ready.bee.ready()||!accepts(ready.bee)||fluidPort()&&!readyToLeave(ready)||!exitClear(ready.bee))return false;
        var p=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(task.anchor.x(),task.anchor.y(),task.anchor.z()));
        recordFlightStart(stored.get(unit),flightPoint(0,.5,0));
        long duration=FlightTravel.duration(worldCenter(),p,net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*ready.bee.flightSpeed());
        var trip=new Outbound(commitment,level.getGameTime()+duration+net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks(),p.x,p.y,p.z,observed());
        outbound.put(unit,trip);if(trip.waiting)launchScheduled((ServerLevel)level,unit,trip);
        setChanged();return true;
    }
    private boolean launchScheduled(ServerLevel server,UUID unit,Outbound trip){
        var bee=restore(stored.get(unit));if(bee==null)return false;
        bee.setPos(flightPoint(0,.5,0));bee.assignment(trip.commitment);
        if(!departureReady(bee))return false;
        bee.beginTakeoff(false);
        if(!server.addFreshEntity(bee)){releaseTraffic(bee);return false;}
        stored.remove(unit);outbound.remove(unit);syncDisplay();pulseDoor();setChanged();return true;
    }
    public boolean hasTransit(UUID unit){return outbound.containsKey(unit);}
    private double travelSpeed(UUID unit){var saved=stored.get(unit);var parts=saved==null?null:net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(saved,saved.getBoolean("MechanicalPhantom"));return (saved!=null&&saved.getBoolean("MechanicalParrot")?net.jucent.createbattlecreatures.parrot.ParrotRules.config.flightSpeed():BeeRules.config.flightSpeed())*(parts!=null&&parts.wings()==2?BeeRules.config.brassWingSpeedMultiplier():1);}
    public void retarget(UUID unit,UUID commitment,net.jucent.createbattlecreatures.combat.BattleLedger.Task task){var old=outbound.get(unit);if(old==null)return;var at=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(task.anchor.x(),task.anchor.y(),task.anchor.z()));long duration=Math.max(1,(long)Math.ceil(worldCenter().distanceTo(new net.minecraft.world.phys.Vec3(at.x(),at.y(),at.z()))/(net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*travelSpeed(unit))));outbound.put(unit,new Outbound(commitment,level.getGameTime()+duration,at.x(),at.y(),at.z(),old.waiting));setChanged();}
    private void travelTick(ServerLevel sl){var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);for(var entry:List.copyOf(outbound.entrySet())){var trip=entry.getValue();var canonical=data.ledger.current(entry.getKey());if(canonical!=null&&!canonical.id.equals(trip.commitment)){var assigned=data.ledger.tasks.get(canonical.task);if(assigned!=null){retarget(entry.getKey(),canonical.id,assigned);continue;}}var c=data.ledger.commitments.get(trip.commitment);var task=c==null?null:data.ledger.tasks.get(c.task);if(redstoneMode&&(task==null||task.patrol||task.priority!=2)||c==null||!c.occupies()||task==null||!task.open()){if(c!=null){data.ledger.withdraw(c.id);data.ledger.finishReturn(c.id);data.setDirty();}outbound.remove(entry.getKey());if(trip.waiting)finishSortie(sl,stored.get(entry.getKey()));else arrival.put(entry.getKey(),sl.getGameTime()+net.jucent.createbattlecreatures.combat.CombatRules.config.returnTicks());setChanged();continue;}if(trip.waiting){
            if(observed())launchScheduled(sl,entry.getKey(),trip);
            else {
                recordFlightStart(stored.get(entry.getKey()),flightPoint(0,.5,0));
                long duration=FlightTravel.duration(worldCenter(),new net.minecraft.world.phys.Vec3(trip.x,trip.y,trip.z),net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*travelSpeed(entry.getKey()));
                outbound.put(entry.getKey(),new Outbound(trip.commitment,sl.getGameTime()+duration,trip.x,trip.y,trip.z));setChanged();
            }
            continue;
        }
        if(c.launchGroup!=null&&!c.groupReleased){
            if(observed()){launchScheduled(sl,entry.getKey(),trip);continue;}
            boolean ready=data.ledger.rallyReady(c.id,sl.getGameTime());data.setDirty();
            long duration=FlightTravel.duration(worldCenter(),new net.minecraft.world.phys.Vec3(trip.x,trip.y,trip.z),net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*travelSpeed(entry.getKey()));
            trip=new Outbound(trip.commitment,sl.getGameTime()+duration,trip.x,trip.y,trip.z);outbound.put(entry.getKey(),trip);setChanged();if(!ready)continue;
        }
        if(task.patrol&&sl.getGameTime()>=trip.due){
            var at=task.anchor;
            if(!sl.isPositionEntityTicking(BlockPos.containing(at.x(),at.y(),at.z())))continue;
            trip=new Outbound(trip.commitment,trip.due,at.x(),at.y(),at.z());
        }
        if(materializeObserved(sl,entry.getKey(),trip)){continue;}if(sl.getGameTime()<trip.due)continue;var destination=new net.minecraft.world.phys.Vec3(trip.x,trip.y+BeeRules.config.flightHeight(),trip.z);var from=worldCenter().subtract(destination);var direction=from.normalize();
        double approach=net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*travelSpeed(entry.getKey())*net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks();
        var at=destination.add(direction.scale(task.patrol?Math.min(from.length()*.75,approach):approach));if(!sl.hasChunkAt(BlockPos.containing(at)))continue;if(!stored.containsKey(entry.getKey()))continue;var bee=restore(stored.get(entry.getKey()));if(bee==null)continue;bee.moveTo(at.x,at.y,at.z,0,0);bee.assignment(trip.commitment);if(!net.jucent.createbattlecreatures.combat.CombatService.loadedRay(sl,at,destination)||!sl.noCollision(bee)||!sl.addFreshEntity(bee))continue;stored.remove(entry.getKey());outbound.remove(entry.getKey());setChanged();}}
    private boolean materializeObserved(ServerLevel level,UUID unit,Outbound trip){
        CompoundTag saved=stored.get(unit);if(saved==null)return false;
        var coordinates=saved.getList("Pos",Tag.TAG_DOUBLE);
        var start=coordinates.size()==3?new net.minecraft.world.phys.Vec3(coordinates.getDouble(0),coordinates.getDouble(1),coordinates.getDouble(2)):flightPoint(0,2,0);
        var end=new net.minecraft.world.phys.Vec3(trip.x,trip.y+BeeRules.config.flightHeight(),trip.z);
        start=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,start);
        double duration=Math.max(1,start.distanceTo(end)/(net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*travelSpeed(unit)));
        double progress=FlightTravel.progress(level.getGameTime(),trip.due,duration);
        var position=start.lerp(end,progress);
        var type=saved.getBoolean("MechanicalGuardian")?BionicTechMod.GUARDIAN_TYPE.get():saved.getBoolean("MechanicalParrot")?BionicTechMod.PARROT_TYPE.get():saved.getBoolean("MechanicalPhantom")?BionicTechMod.PHANTOM_TYPE.get():BionicTechMod.BEE_TYPE.get();
        if(!FlightTravel.canResume(level,position,end,type,level.getGameTime()>=trip.due))return false;
        var bee=restore(saved);if(bee==null)return false;
        bee.moveTo(position.x,position.y,position.z,0,0);bee.assignment(trip.commitment);
        if(progress<=.01){if(!departureReady(bee))return false;bee.beginTakeoff(false);}
        if(!level.noCollision(bee)||!level.addFreshEntity(bee)){releaseTraffic(bee);return false;}
        stored.remove(unit);outbound.remove(unit);setChanged();return true;
    }
    public void virtualDeparture(MechanicalBee bee,net.jucent.createbattlecreatures.combat.BattleLedger.Task task,UUID commitment){
        if(stored.containsKey(bee.getUUID()))return;
        var end=task.anchor;long duration=FlightTravel.duration(bee.position(),new net.minecraft.world.phys.Vec3(end.x(),end.y()+BeeRules.config.flightHeight(),end.z()),net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*bee.flightSpeed());
        var saved=new CompoundTag();bee.saveWithoutId(saved);stored.put(bee.getUUID(),saved);
        outbound.put(bee.getUUID(),new Outbound(commitment,level.getGameTime()+duration,end.x(),end.y(),end.z()));
        bee.discard();setChanged();
    }
    public int displayDocked,displayActive;
    private void syncDisplay(){int docked=0;for(var id:stored.keySet())if(!arrival.containsKey(id)&&!outbound.containsKey(id))docked++;int active=bees.size()-docked;if(docked!=displayDocked||active!=displayActive){displayDocked=docked;displayActive=active;level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}}
    private MechanicalBee restore(CompoundTag tag){var type=tag.getBoolean("MechanicalGuardian")?BionicTechMod.GUARDIAN_TYPE.get():tag.getBoolean("MechanicalParrot")?BionicTechMod.PARROT_TYPE.get():tag.getBoolean("MechanicalPhantom")?BionicTechMod.PHANTOM_TYPE.get():BionicTechMod.BEE_TYPE.get();var aircraft=type.create(level);if(aircraft!=null){aircraft.load(tag);aircraft.attachHome(worldPosition);}return aircraft;}
    public int unitMode(UUID id){var saved=stored.get(id);if(saved!=null)return saved.getBoolean("MechanicalGuardian")?net.jucent.createbattlecreatures.combat.SupportCatalog.guardianMode(net.jucent.createbattlecreatures.guardian.GuardianAssembly.load(saved)):saved.getBoolean("MechanicalParrot")?6:saved.getInt("BeeMode");var entity=level instanceof ServerLevel server?server.getEntity(id):null;return entity instanceof MechanicalBee bee?bee.supportMode():0;}
    public boolean hasCompatibleSupply(MechanicalBee aircraft){
        if(!accepts(aircraft))return false;
        if(fluidPort()){
            if(tank.isEmpty())return false;
            String id=net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(tank.getFluid().getFluid()).toString();
            var rule=BeeRules.config.fluids().get(id);
            if(rule==null||tank.getFluidAmount()<rule.amountPerPulse())return false;
            return aircraft.tank.isEmpty()||net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(aircraft.tank.getFluid(),tank.getFluid());
        }
        for(int i=0;i<cargo.getContainerSize();i++)if(aircraft.acceptsSupply(cargo.getItem(i)))return true;
        return false;
    }
    public boolean fluidPort(){return getBlockState().getBlock() instanceof BeePortBlock b&&b.fluid();}
    public boolean accepts(MechanicalBee bee){return bee.assembled()&&(fluidPort()?bee.mode()==MechanicalBee.FLUID:bee.mode()==MechanicalBee.ITEM||bee.isPhantom());}
    private boolean canDispatch(DockedState state){
        return state!=null&&accepts(state.bee)&&state.bee.ready()&&readyToLeave(state);
    }
    private boolean readyToLeave(DockedState state){
        var bee=state.bee;
        if(!net.jucent.createbattlecreatures.field.FlightNotice.canSortie(bee))return false;
        if(fluidPort()){
            var rules=BeeRules.config;
            int minimum=(bee.tank.getCapacity()*rules.fluidReadyPercent()+99)/100;
            return level.getGameTime()-state.tag.getLong(FLUID_SERVICE_SINCE)>=20L*rules.fluidServiceSeconds()
                &&bee.hasFlightSupplies()&&bee.tank.getFluidAmount()>=minimum;
        }
        return bee.isPhantom()&&bee.hasLoadedAircraftRack()||!canLoadSupply(bee);
    }
    private boolean canLoadSupply(MechanicalBee bee){
        if(fluidPort())return canRefillLiquid(bee);
        for(int i=0;i<cargo.getContainerSize();i++){
            var item=cargo.getItem(i);
            if(bee.acceptsSupply(item)&&supplyRoom(bee,item)>0)return true;
        }
        return false;
    }
    private static int supplyRoom(MechanicalBee bee,ItemStack item){
        if(!bee.cargo.canAddItem(item))return 0;
        int max=bee.cargo.getMaxStackSize(item),room=0;
        for(int i=0;i<bee.cargo.getContainerSize();i++){
            var held=bee.cargo.getItem(i);
            if(held.isEmpty())room+=max;
            else if(ItemStack.isSameItemSameComponents(item,held))room+=Math.max(0,max-held.getCount());
        }
        return Math.min(room,bee.ammoRoom(item));
    }
    private void distributeSupply(List<DockedState> recipients){
        int size=recipients.size();
        if(size==0||cargo.isEmpty())return;
        int[] total=new int[size],budget=new int[size],room=new int[size],shares=new int[size];
        int rate=BeeRules.config.transferItemsPerSecond();
        for(int i=0;i<size;i++){total[i]=recipients.get(i).bee.onboardAmmo();budget[i]=rate;}
        for(int slot=0;slot<cargo.getContainerSize();slot++){
            var stack=cargo.getItem(slot);
            if(stack.isEmpty())continue;
            for(int i=0;i<size;i++){
                var bee=recipients.get(i).bee;
                room[i]=budget[i]>0&&bee.acceptsSupply(stack)?Math.min(budget[i],supplyRoom(bee,stack)):0;
                shares[i]=0;
            }
            for(int left=stack.getCount();left>0;left--){
                int least=-1;
                for(int i=0;i<size;i++)if(room[i]>0&&(least<0||total[i]<total[least]))least=i;
                if(least<0)break;
                room[least]--;shares[least]++;total[least]++;
            }
            int moved=0;
            for(int i=0;i<size;i++)if(shares[i]>0){
                int actual=shares[i]-recipients.get(i).bee.cargo.addItem(stack.copyWithCount(shares[i])).getCount();
                budget[i]-=actual;total[i]-=shares[i]-actual;moved+=actual;
            }
            if(moved>0)cargo.removeItem(slot,moved);
        }
    }
    private boolean canRefillLiquid(MechanicalBee bee){
        if(tank.isEmpty())return false;
        var fluid=tank.getFluid();
        var id=net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString();
        return BeeRules.config.fluids().containsKey(id)
            &&(bee.tank.fill(fluid,FluidAction.SIMULATE)>0||bee.hasSpentLiquid());
    }
    private void refillLiquid(MechanicalBee bee){
        if(!canRefillLiquid(bee))return;
        if(bee.tank.fill(tank.getFluid(),FluidAction.SIMULATE)==0)bee.clearSpentLiquid();
        int amount=bee.tank.fill(tank.drain(BeeRules.config.transferFluidPerSecond(),FluidAction.SIMULATE),FluidAction.SIMULATE);
        if(amount>0)bee.tank.fill(tank.drain(amount,FluidAction.EXECUTE),FluidAction.EXECUTE);
    }
    public UUID firstReady(){return firstReady(null);}
    public record ReadyUnit(UUID id,int mode){}
    public List<ReadyUnit> readyUnits(){
        var units=new ArrayList<ReadyUnit>();
        if(!(level instanceof ServerLevel))return units;
        for(var entry:stored.entrySet()){
            var id=entry.getKey();if(arrival.containsKey(id)||outbound.containsKey(id)||queuedField.containsKey(id))continue;
            var state=docked(id,entry.getValue());if(state==null)continue;
            var bee=state.bee;if(canDispatch(state))units.add(new ReadyUnit(id,bee.supportMode()));
        }
        return units;
    }
    public record FieldMember(net.minecraft.world.item.ItemStack item,int mode,String deployIssue,String supplyIssue,String status){}
    public List<FieldMember> fieldItems(boolean icons){
        if(!(level instanceof ServerLevel))return List.of();
        var items=new ArrayList<FieldMember>();
        for(var entry:stored.entrySet()){
            var state=docked(entry.getKey(),entry.getValue());if(state==null)continue;
            var bee=state.bee;boolean arrived=arrival.containsKey(entry.getKey());
            String missing=net.jucent.createbattlecreatures.field.FieldService.supplyIssue(bee);
            boolean replenishing=bee.hasFlightSupplies()&&!readyToLeave(state)&&net.jucent.createbattlecreatures.field.FlightNotice.canSortie(bee);
            String issue=!net.jucent.createbattlecreatures.field.FlightNotice.canSortie(bee)?"damaged":!accepts(bee)?"components":bee.servicing()||arrived||replenishing?"service":missing.isEmpty()?"":"supplies";
            items.add(new FieldMember(icons?net.jucent.createbattlecreatures.field.FieldService.snapshot(bee):net.minecraft.world.item.ItemStack.EMPTY,bee.supportMode(),issue,missing,arrived?"approach":replenishing?"resupplying":"docked_port"));
        }
        return items;
    }
    public UUID firstReady(String support){if(!(level instanceof ServerLevel))return null;for(var entry:stored.entrySet()){if(arrival.containsKey(entry.getKey())||outbound.containsKey(entry.getKey())||queuedField.containsKey(entry.getKey()))continue;var state=docked(entry.getKey(),entry.getValue());if(state==null)continue;var bee=state.bee;if(canDispatch(state)&&(support==null||net.jucent.createbattlecreatures.combat.SupportCatalog.matches(support,bee.supportMode())))return entry.getKey();}return null;}
    public MechanicalBee prepareFieldLaunch(UUID unit){
        if(!(level instanceof ServerLevel sl)||redstoneMode||!flightAvailable()
            ||!stored.containsKey(unit)||arrival.containsKey(unit)||outbound.containsKey(unit)||queuedField.containsKey(unit))return null;
        var state=docked(unit,stored.get(unit));
        if(!canDispatch(state))return null;
        var bee=restore(stored.get(unit));
        if(bee==null)return null;
        var at=flightPoint(0,1.2,0);
        bee.moveTo(at.x,at.y,at.z,getBlockState().getValue(BeePortBlock.FACING).toYRot(),0);
        return exitClear(bee)?bee:null;
    }
    public boolean launchField(MechanicalBee bee){
        if(!(level instanceof ServerLevel)||!stored.containsKey(bee.getUUID())||queuedField.containsKey(bee.getUUID()))return false;
        queuedField.put(bee.getUUID(),bee);saveQueuedField();queuedFieldTick();syncDisplay();setChanged();return true;
    }
    private void saveQueuedField(){
        for(var entry:queuedField.entrySet()){
            var saved=new CompoundTag();entry.getValue().saveWithoutId(saved);saved.putBoolean("PortQueuedField",true);stored.put(entry.getKey(),saved);
        }
    }
    public List<MechanicalBee> queuedFieldUnits(){return List.copyOf(queuedField.values());}
    private void queuedFieldTick(){
        if(!(level instanceof ServerLevel server))return;
        for(var entry:List.copyOf(queuedField.entrySet())){
            var bee=entry.getValue();var order=bee.getPersistentData().getCompound("FieldNetwork");
            if(order.isEmpty()||order.getString("Command").equals("RECALL")){
                var saved=new CompoundTag();bee.saveWithoutId(saved);saved.getCompound("NeoForgeData").remove("FieldNetwork");stored.put(entry.getKey(),saved);queuedField.remove(entry.getKey());releaseTraffic(bee);setChanged();continue;
            }
            bee.setPos(flightPoint(0,.5,0));
            if(!departureReady(bee))continue;
            bee.beginTakeoff(false);
            if(!server.addFreshEntity(bee)){releaseTraffic(bee);continue;}
            stored.remove(entry.getKey());queuedField.remove(entry.getKey());dockedStates.remove(entry.getKey());syncDisplay();pulseDoor();setChanged();
        }
    }
    public MechanicalBee deploy(UUID unit,UUID commitment){if(!(level instanceof ServerLevel sl)||!flightAvailable()||!stored.containsKey(unit)||arrival.containsKey(unit)||outbound.containsKey(unit))return null;var state=docked(unit,stored.get(unit));if(state==null||!accepts(state.bee)||!state.bee.ready()||fluidPort()&&!readyToLeave(state))return null;var bee=restore(stored.get(unit));if(bee==null)return null;var at=flightPoint(0,1.2,0);bee.moveTo(at.x,at.y,at.z,0,0);bee.assignment(commitment);if(!departureReady(bee))return null;bee.beginTakeoff(false);if(!sl.addFreshEntity(bee)){releaseTraffic(bee);return null;}stored.remove(unit);setChanged();return bee;}
    public boolean store(MechanicalBee bee,boolean transit){if(!accepts(bee)||!bees.contains(bee.getUUID())||stored.containsKey(bee.getUUID()))return false;CompoundTag tag=new CompoundTag();bee.saveWithoutId(tag);tag.getCompound("NeoForgeData").remove("FieldNetwork");stored.put(bee.getUUID(),tag);if(transit)arrival.put(bee.getUUID(),level.getGameTime()+net.jucent.createbattlecreatures.combat.CombatRules.config.returnTicks());else if(level instanceof ServerLevel sl){if(fluidPort())tag.putLong(FLUID_SERVICE_SINCE,sl.getGameTime());finishSortie(sl,tag);}releaseTraffic(bee);setChanged();bee.discard();syncDisplay();return true;}
    boolean recoverBlockedDeparture(MechanicalBee bee){
        departureRetryAt=level.getGameTime()+80;
        releaseTraffic(bee);

        if(!worldPosition.equals(bee.home())||!bound(bee.getUUID()))return false;
        return stored.containsKey(bee.getUUID())||store(bee,false);
    }
    public boolean storeFieldReturn(MechanicalBee bee){
        if(!worldPosition.equals(bee.home()))return false;
        if(stored.containsKey(bee.getUUID()))return true;
        return store(bee,false);
    }
    private void finishSortie(ServerLevel level,CompoundTag tag){
        if(tag==null)return;
        if(tag.hasUUID("UUID")){var battle=net.jucent.createbattlecreatures.combat.BattleData.get(level);if(battle.ledger.resupplyReturns.remove(tag.getUUID("UUID")))battle.setDirty();}
        var data=tag.getCompound("NeoForgeData");
        var key=net.jucent.createbattlecreatures.field.FlightNotice.NETWORK_SORTIE;
        if(!data.getBoolean(key))return;
        data.remove(key);net.jucent.createbattlecreatures.field.FlightNotice.returnedToPort(level,owner,tag);
    }
    public void dropStored(){if(level==null)return;for(var tag:stored.values()){var aircraft=restore(tag);if(aircraft==null)continue;var stack=aircraft.aircraftItem();stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(DroneItemData.portable(tag)));net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,stack);}stored.clear();arrival.clear();outbound.clear();queuedField.clear();trafficWaiting.clear();trafficOwner=null;}
    private UUID owner;
    private final Set<UUID> bees=new LinkedHashSet<>();
    public final SimpleContainer cargo=new SimpleContainer(20){@Override public void setChanged(){super.setChanged();supplyRevision++;BeePortEntity.this.setChanged();}@Override public boolean stillValid(Player p){return level!=null&&!isRemoved()&&BeeRules.mayOperate(owner,p.getUUID())&&p.distanceToSqr(worldCenter())<64;}};
    public final InvWrapper items=new InvWrapper(cargo);
    public final FluidTank tank=new FluidTank(BeeRules.config.portTankCapacity()){@Override protected void onContentsChanged(){supplyRevision++;setChanged();}};
    public BeePortEntity(BlockPos p,BlockState s){super(BionicTechMod.BEE_PORT_TYPE.get(),p,s);}
    public UUID owner(){return owner;}
    public void claim(Player p){if(owner==null){owner=p.getUUID();setChanged();}}
    public boolean bind(MechanicalBee bee){if(!canHost(bee.getUUID()))return false;if(bees.add(bee.getUUID()))setChanged();return true;}
    public void unbind(UUID bee){if(bees.remove(bee)){stored.remove(bee);arrival.remove(bee);outbound.remove(bee);queuedField.remove(bee);trafficWaiting.remove(bee);setChanged();}}
    public java.util.List<UUID> unitIds(){return java.util.List.copyOf(bees);}
    public java.util.List<net.minecraft.world.item.ItemStack> jadeContents(){
        var contents=fluidPort()?new java.util.ArrayList<net.minecraft.world.item.ItemStack>():net.jucent.createbattlecreatures.compat.MachineReadout.items(items);
        for(var entry:stored.entrySet())if(!arrival.containsKey(entry.getKey())&&!outbound.containsKey(entry.getKey()))
            contents.add(net.jucent.createbattlecreatures.compat.MachineReadout.aircraftItem(entry.getValue()));
        return contents;
    }
    public int count(){return bees.size();}
    public boolean bound(UUID bee){return bees.contains(bee);}
    public void tick(){
        if(!(level instanceof ServerLevel sl))return;

        net.jucent.createbattlecreatures.combat.CombatService.ensurePortRegistered(sl,this);
        if(!flightAvailable())return;
        var battle=net.jucent.createbattlecreatures.combat.BattleData.get(sl);for(UUID unit:List.copyOf(bees))if(Objects.equals(battle.pendingUnbind.get(unit),worldPosition.asLong())){unbind(unit);battle.pendingUnbind.remove(unit);battle.setDirty();}travelTick(sl);queuedFieldTick();if(displayDoor&&sl.getGameTime()>doorUntil){displayDoor=false;sl.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_CLOSE,net.minecraft.sounds.SoundSource.BLOCKS);sl.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
        for(UUID id:List.copyOf(arrival.keySet()))if(sl.getGameTime()>=arrival.get(id)){if(observed()&&stored.containsKey(id)){var bee=restore(stored.get(id));if(bee==null)continue;var previous=bee.position().subtract(worldCenter());var direction=previous.horizontalDistanceSqr()>.01?new net.minecraft.world.phys.Vec3(previous.x,0,previous.z).normalize():new net.minecraft.world.phys.Vec3(0,0,1);var at=flightPoint(0,2,0).add(direction.scale(3));if(!sl.hasChunkAt(BlockPos.containing(at)))continue;bee.moveTo(at.x,at.y,at.z,0,0);bee.approachReturn();if(!sl.noCollision(bee)||!sl.addFreshEntity(bee))continue;stored.remove(id);}else finishSortie(sl,stored.get(id));arrival.remove(id);syncDisplay();setChanged();}

        if(Math.floorMod(sl.getGameTime()+worldPosition.asLong(),20)!=0)return;
        dockedStates.keySet().removeIf(id->!stored.containsKey(id)||arrival.containsKey(id)||outbound.containsKey(id));
        var serviced=new ArrayList<Map.Entry<UUID,CompoundTag>>(stored.size());
        var recipients=new ArrayList<DockedState>(stored.size());
        for(var entry:stored.entrySet()){if(arrival.containsKey(entry.getKey())||outbound.containsKey(entry.getKey())||queuedField.containsKey(entry.getKey()))continue;var state=docked(entry.getKey(),entry.getValue());if(state==null)continue;var bee=state.bee;
            boolean rulesChanged=bee.refreshAssemblyRules();
            boolean active=rulesChanged||bee.needsPortRepair()||bee.needsRackReload()||bee.hasGuardianEmpties();
            if(!active&&!state.pending&&state.supply==supplyRevision&&state.rules==BeeRules.config)continue;
            if(!active&&!canLoadSupply(bee)){state.supply=supplyRevision;state.rules=BeeRules.config;state.pending=false;continue;}
            bee.repairAtPort();bee.reloadAircraft(20);
            if(fluidPort())refillLiquid(bee);
            else bee.returnGuardianEmpties(cargo);
            serviced.add(entry);recipients.add(state);
        }
        if(!fluidPort())distributeSupply(recipients);
        for(int i=0;i<serviced.size();i++){
            var entry=serviced.get(i);var state=recipients.get(i);var bee=state.bee;
            CompoundTag tag=new CompoundTag();bee.saveWithoutId(tag);if(fluidPort())tag.putLong(FLUID_SERVICE_SINCE,state.tag.getLong(FLUID_SERVICE_SINCE));if(!tag.equals(entry.getValue())){entry.setValue(tag);state.tag=tag;setChanged();}state.supply=supplyRevision;state.rules=BeeRules.config;
            state.pending=bee.needsPortRepair()||bee.needsRackReload()||canLoadSupply(bee);}
        deployRedstone();
        syncDisplay();
    }
    private void clearLoadedState(){dockedStates.clear();if(level instanceof ServerLevel sl)net.jucent.createbattlecreatures.combat.CombatService.unregisterPort(sl,this);}
    @Override public void setRemoved(){clearLoadedState();super.setRemoved();}
    @Override public void onChunkUnloaded(){clearLoadedState();super.onChunkUnloaded();}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){var t=new CompoundTag();t.putInt("Docked",displayDocked);t.putInt("Active",displayActive);t.putBoolean("Door",displayDoor);t.putBoolean("RedstoneMode",redstoneMode);if(network!=null)t.putUUID("Network",network);return t;}
    @Override public void handleUpdateTag(CompoundTag t,HolderLookup.Provider r){displayDocked=t.getInt("Docked");displayActive=t.getInt("Active");displayDoor=t.getBoolean("Door");redstoneMode=t.getBoolean("RedstoneMode");network=t.hasUUID("Network")?t.getUUID("Network"):null;}
    @Override public void onDataPacket(net.minecraft.network.Connection c,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider r){handleUpdateTag(packet.getTag(),r);}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider r){super.saveAdditional(tag,r);saveQueuedField();tag.putBoolean("RedstoneMode",redstoneMode);if(network!=null)tag.putUUID("Network",network);ListTag docked=new ListTag();for(var e:stored.entrySet()){CompoundTag d=new CompoundTag();d.putUUID("Id",e.getKey());d.put("Entity",e.getValue().copy());if(arrival.containsKey(e.getKey()))d.putLong("Arrival",arrival.get(e.getKey()));docked.add(d);}tag.put("Stored",docked);ListTag trips=new ListTag();for(var e:outbound.entrySet()){var d=new CompoundTag();d.putUUID("Unit",e.getKey());d.putUUID("Commitment",e.getValue().commitment);d.putLong("Due",e.getValue().due);d.putBoolean("Waiting",e.getValue().waiting);d.putDouble("X",e.getValue().x);d.putDouble("Y",e.getValue().y);d.putDouble("Z",e.getValue().z);trips.add(d);}tag.put("Outbound",trips);if(owner!=null)tag.putUUID("Owner",owner);ListTag ids=new ListTag();for(UUID id:bees){CompoundTag entry=new CompoundTag();entry.putUUID("Id",id);ids.add(entry);}tag.put("Bees",ids);tag.put("Cargo",cargo.createTag(r));tag.put("Tank",tank.writeToNBT(r,new CompoundTag()));}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider r){super.loadAdditional(tag,r);trafficOwner=null;trafficWaiting.clear();queuedField.clear();dockedStates.clear();redstoneMode=tag.getBoolean("RedstoneMode");network=tag.hasUUID("Network")?tag.getUUID("Network"):null;stored.clear();arrival.clear();outbound.clear();for(Tag raw:tag.getList("Stored",Tag.TAG_COMPOUND)){CompoundTag d=(CompoundTag)raw;if(d.hasUUID("Id")&&stored.size()<16){UUID id=d.getUUID("Id");stored.put(id,d.getCompound("Entity").copy());if(d.contains("Arrival"))arrival.put(id,d.getLong("Arrival"));}}for(Tag raw:tag.getList("Outbound",Tag.TAG_COMPOUND)){var d=(CompoundTag)raw;if(d.hasUUID("Unit")&&d.hasUUID("Commitment")&&stored.containsKey(d.getUUID("Unit")))outbound.put(d.getUUID("Unit"),new Outbound(d.getUUID("Commitment"),d.getLong("Due"),d.getDouble("X"),d.getDouble("Y"),d.getDouble("Z"),d.getBoolean("Waiting")));}owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;bees.clear();for(Tag entry:tag.getList("Bees",Tag.TAG_COMPOUND)){if(bees.size()>=16)break;CompoundTag e=(CompoundTag)entry;if(e.hasUUID("Id"))bees.add(e.getUUID("Id"));}queuedFieldNeedsRestore=true;restoreQueuedField();cargo.fromTag(tag.getList("Cargo",Tag.TAG_COMPOUND),r);tank.readFromNBT(r,tag.getCompound("Tank"));if(tank.getFluidAmount()>tank.getCapacity())tank.getFluid().setAmount(tank.getCapacity());}
}
