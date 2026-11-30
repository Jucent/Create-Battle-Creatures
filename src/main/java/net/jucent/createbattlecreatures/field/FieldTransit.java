package net.jucent.createbattlecreatures.field;

import java.util.*;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.combat.CombatRules;
import net.jucent.createbattlecreatures.combat.SupportCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

public final class FieldTransit extends SavedData {
    private final Map<UUID,Trip> trips=new LinkedHashMap<>();
    private final Map<UUID,FieldReturnVisual> approaches=new HashMap<>();
    private final Map<UUID,ApproachRetry> attemptedApproaches=new HashMap<>();
    private final Map<UUID,Long> nextHomeSearch=new HashMap<>();
    private record ApproachRetry(int attempts,long nextTick){}
    private record ReturnBox(UUID owner,UUID box){}
    private record Arrival(UUID id,EntityType<?> type){}
    private record ReturnBatch(FieldService.Source source,List<Arrival> arrivals){}

    private record Trip(EntityType<?> type,CompoundTag entity,Vec3 start,Vec3 end,long began,long due,double speed){
        Vec3 position(long now){return start.lerp(end,FlightTravel.progress(now,due,due-began));}
        CompoundTag orders(){var data=entity.getCompound("NeoForgeData");return data.getCompound(data.contains(FieldService.LINK,Tag.TAG_COMPOUND)?FieldService.LINK:"FieldNetwork");}
        Trip route(Vec3 goal,long now){return route(goal,now,speed);}
        Trip route(Vec3 goal,long now,double pace){var at=position(now);return new Trip(type,entity,at,goal,now,now+duration(at,goal,pace,orders()),pace);}
        double cruiseSpeed(){
            var machine=FlightNotice.Machine.of(type);
            return switch(machine){
                case BEE,GUARDIAN->FlightTravel.aircraftSpeed(BeeRules.config.flightSpeed());
                case PARROT->FlightTravel.aircraftSpeed(net.jucent.createbattlecreatures.parrot.ParrotRules.config.flightSpeed());
                case PHANTOM->FlightTravel.aircraftSpeed(BeeRules.config.flightSpeed()*
                    (net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(entity,true).wings()==net.jucent.createbattlecreatures.assembly.AircraftAssembly.BRASS?BeeRules.config.brassWingSpeedMultiplier():1));
                case ALLAY->FlightTravel.allaySpeed();
                case BAT->.22;
            };
        }
    }

    public static FieldTransit get(ServerLevel level){return level.getDataStorage().computeIfAbsent(new Factory<>(FieldTransit::new,(tag,r)->load(tag),null),"bionic_field_transit");}

    Long returnTicks(UUID unit,long now){
        var trip=trips.get(unit);
        return trip!=null&&trip.orders().getString("Command").equals("RECALL")?Math.max(0,trip.due-now):null;
    }

    void appendNetworkTrips(ServerLevel level,UUID network,ListTag members){
        for(var entry:trips.entrySet()){
            var trip=entry.getValue();var order=trip.orders();
            if(!network.equals(id(order,"Network")))continue;
            var type=trip.type;
            var definition=type==BionicTechMod.BEE_TYPE.get()?BionicTechMod.MECHANICAL_BEE.get():type==BionicTechMod.PHANTOM_TYPE.get()?BionicTechMod.MECHANICAL_PHANTOM.get():type==BionicTechMod.PARROT_TYPE.get()?BionicTechMod.MECHANICAL_PARROT.get():type==BionicTechMod.GUARDIAN_TYPE.get()?BionicTechMod.MECHANICAL_GUARDIAN.get():null;
            if(definition==null)continue;
            var item=new net.minecraft.world.item.ItemStack(definition);
            var display=DroneItemData.portable(trip.entity);display.remove("NeoForgeData");
            item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(display));
            var member=new CompoundTag();member.put("Stack",item.save(level.registryAccess()));member.putUUID("Out",entry.getKey());member.putInt("Team",order.getInt("Team"));
            applyReturnStatus(member,returnTicks(entry.getKey(),level.getGameTime()));members.add(member);
        }
    }

    static boolean shouldRerouteToolboxReturn(boolean sameLevel,long remaining,int approachWindow,Vec3 end,Vec3 goal){
        return sameLevel&&remaining>approachWindow&&goal.distanceToSqr(end)>64;
    }

    static void applyReturnStatus(CompoundTag member,Long ticks){
        if(ticks==null)return;
        member.putString("FlightStatus",ticks>0?"return_eta":"approach");
        member.putLong("ReturnSeconds",(ticks+19)/20);
    }

    public static boolean transfer(Mob unit,Vec3 destination){
        if(!(unit.level() instanceof ServerLevel level)||!FieldService.managed(unit)||unit.distanceToSqr(destination)<16||unit.isPassenger()||unit.isVehicle()||!level.getWorldBorder().isWithinBounds(BlockPos.containing(destination)))return false;
        if(FlightVisibility.observed(level,unit.position(),unit.getType())&&FlightTravel.physicalRoute(level,unit.position(),destination))return false;
        return store(unit,level,destination);
    }

    public static boolean recallToCarriedBox(Entity entity,Vec3 destination){
        if(!(entity instanceof Mob unit)||!(unit.level() instanceof ServerLevel level)||!FieldService.linked(unit)||unit.isPassenger()||unit.isVehicle())return false;
        var order=FieldService.link(unit);
        var player=order.hasUUID("Owner")?level.getServer().getPlayerList().getPlayer(order.getUUID("Owner")):null;
        if(level.getEntity(unit.getUUID())==unit&&player!=null&&player.level()==level
            &&FlightVisibility.observed(level,unit.position(),unit.getType())&&FlightTravel.physicalRoute(level,unit.position(),destination))return false;
        return store(unit,level,destination);
    }

    private static boolean store(Mob unit,ServerLevel level,Vec3 destination){
        var transit=get(level);var state=new CompoundTag();
        if(!unit.save(state)||transit.trips.containsKey(unit.getUUID()))return false;
        var order=state.getCompound("NeoForgeData").getCompound(FieldService.linked(unit)?FieldService.LINK:"FieldNetwork");
        double speed=FlightTravel.speed(unit);
        long now=level.getGameTime();var start=unit.position();
        transit.trips.put(unit.getUUID(),new Trip(unit.getType(),state,start,destination,now,now+duration(start,destination,speed,order),speed));
        transit.setDirty();unit.discard();return true;
    }

    private static long duration(Vec3 start,Vec3 end,double speed,CompoundTag order){
        long travel=FlightTravel.duration(start,end,speed);
        return order.getString("Command").equals("RECALL")&&order.hasUUID("Box")?Math.max(travel,FieldReturnVisual.window(speed)):travel;
    }

    boolean commandBox(ServerLevel level,UUID unit,UUID pilot,UUID box,UUID member,String command,Vec3 goal,LivingEntity target){
        var trip=trips.get(unit);if(trip==null)return false;
        var order=trip.orders();
        if(!box.equals(id(order,"Box"))||!member.equals(id(order,"Member")))return false;
        if(command.equals("FOLLOW"))order.putUUID("Owner",pilot);
        command(level,unit,trip,command,goal,target);return true;
    }

    int commandNetwork(ServerLevel level,UUID network,UUID pilot,int squad,String command,Vec3 goal,LivingEntity target){
        int count=0;
        for(var entry:trips.entrySet()){var order=entry.getValue().orders();if(network.equals(id(order,"Network"))&&(squad==0||order.getInt("Team")==squad)){if(command.equals("FOLLOW"))order.putUUID("Owner",pilot);command(level,entry.getKey(),entry.getValue(),command,FieldService.formationGoal(command,goal,count),target);count++;}}
        return count;
    }

    int networkCount(UUID network,int squad,String unit){
        int count=0;
        for(var trip:trips.values()){var order=trip.orders();if(!network.equals(id(order,"Network"))||order.getInt("Team")!=squad)continue;
            int kind=trip.entity.getBoolean("MechanicalGuardian")?SupportCatalog.guardianMode(net.jucent.createbattlecreatures.guardian.GuardianAssembly.load(trip.entity)):trip.entity.getBoolean("MechanicalParrot")?6:net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(trip.entity,trip.entity.getBoolean("MechanicalPhantom")).weapon();
            if(SupportCatalog.matches(unit,kind))count++;
        }
        return count;
    }

    private void command(ServerLevel level,UUID id,Trip trip,String cmd,Vec3 goal,LivingEntity target){
        var order=trip.orders();boolean wasReturning=order.getString("Command").equals("RECALL"), returning=cmd.equals("RECALL"), recall=returning&&!wasReturning;
        if(cmd.equals("HOLD_FIRE")){FieldService.command(order,cmd,goal,target);setDirty();return;}
        if(!cmd.equals("RECALL"))clearApproach(level,id,true);
        FieldService.startCommand(order,cmd,goal,target,level.getGameTime());
        Vec3 end=destination(level,trip);
        if(recall&&end==null&&id(order,"Box")!=null)end=trip.position(level.getGameTime());
        if(!approaches.containsKey(id)&&end!=null&&(returning!=wasReturning||!returning&&end.distanceToSqr(trip.end)>.01))
            trips.put(id,trip.route(end,level.getGameTime(),trip.cruiseSpeed()));
        var owner=id(order,"Owner");
        if(recall&&owner!=null&&level.getServer().getPlayerList().getPlayer(owner) instanceof net.minecraft.server.level.ServerPlayer player){
            if(id(order,"Box")==null)trip.entity.getCompound("NeoForgeData").putBoolean(FlightNotice.NETWORK_SORTIE,true);
            Long remaining=returnTicks(id,level.getGameTime());FlightNotice.returning(player,id,trip.type,remaining==null?0:remaining);
        }
        if(!cmd.equals("RECALL")&&owner!=null&&level.getServer().getPlayerList().getPlayer(owner) instanceof net.minecraft.server.level.ServerPlayer player)
            FlightNotice.cancelReturn(player,id);
        setDirty();
    }

    private void clearApproach(ServerLevel level,UUID unit,boolean cancel){
        nextHomeSearch.remove(unit);
        var visual=approaches.remove(unit);
        attemptedApproaches.remove(unit);
        if(cancel&&visual!=null){
            var target=level.getServer().getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,visual.dimension()));
            if(target!=null)visual.send(target,true);
        }
    }

    void tick(ServerLevel level){
        if(trips.isEmpty())return;
        long now=level.getGameTime();
        var returns=new HashMap<ReturnBox,ReturnBatch>();
        for(var it=trips.entrySet().iterator();it.hasNext();){
            var entry=it.next();var trip=entry.getValue();
            var present=level.getEntity(entry.getKey());
            if(present!=null&&!present.isRemoved()){clearApproach(level,entry.getKey(),true);it.remove();setDirty();continue;}
            var order=trip.orders();var boxId=id(order,"Box");
            boolean waiting=order.contains("FocusDoneAt");
            boolean moveReturn=false;
            if(FieldService.timedToolboxMove(order)){
                boolean hadIdle=order.contains("MoveIdleSince");
                var target=FieldService.orderTarget(level,order);
                boolean available=!order.getBoolean("Cease")&&target!=null&&!trip.type.equals(net.jucent.createbattlecreatures.BionicTechMod.RECON_BAT_TYPE.get())
                    &&!trip.type.equals(net.jucent.createbattlecreatures.BionicTechMod.ALLAY_TYPE.get())&&target.distanceToSqr(trip.end)<=96*96;
                moveReturn=FieldService.moveReadyToReturn(order,now,now>=trip.due,available);
                if(hadIdle!=order.contains("MoveIdleSince"))setDirty();
            }
            if(moveReturn||FieldService.focusReadyToReturn(order,now,FieldService.focusFinished(order,level))){
                boolean cease=order.getBoolean("Cease");
                command(level,entry.getKey(),trip,FieldService.afterTask(order),null,null);
                trip=entry.getValue();if(cease)order.putBoolean("Cease",true);
            }
            if(waiting!=order.contains("FocusDoneAt"))setDirty();
            if(order.contains("FocusDoneAt")){
                if(!waiting){entry.setValue(trip.route(trip.position(now),now));setDirty();}
                continue;
            }
            if(boxId!=null&&order.hasUUID("Owner")&&order.getString("Command").equals("RECALL")){
                var player=level.getServer().getPlayerList().getPlayer(id(order,"Owner"));
                if(player!=null){
                    var carried=FieldService.readCarriedBox(player,boxId);
                    if(carried!=null){
                        UUID unit=entry.getKey();
                        if(FieldService.outgoing(carried,order,unit)==null){clearApproach(level,unit,true);it.remove();setDirty();continue;}
                        var goal=FieldReturnVisual.hatch(player,1);
                        var viewLevel=player.serverLevel();
                        var existing=approaches.get(unit);
                        if(existing!=null&&!existing.dimension().equals(viewLevel.dimension().location()))clearApproach(level,unit,true);
                        if(!approaches.containsKey(unit)){
                            boolean sameLevel=viewLevel==level;
                            int window=FieldReturnVisual.window(trip.speed);
                            if(shouldRerouteToolboxReturn(sameLevel,trip.due-now,window,trip.end,goal)){trip=trip.route(goal,now);entry.setValue(trip);setDirty();}
                            long remaining=trip.due-now;
                            if(remaining>window)attemptedApproaches.remove(unit);
                            else if(remaining>0&&tryApproach(unit,now)){
                                var visual=FieldReturnVisual.begin(player,unit,trip.type,trip.entity,sameLevel?trip.start:goal,viewLevel.getGameTime(),(int)remaining);
                                if(visual!=null){approaches.put(unit,visual);visual.send(viewLevel,false);}
                            }
                        }
                        if(now>=trip.due){
                            var key=new ReturnBox(player.getUUID(),boxId);
                            var batch=returns.computeIfAbsent(key,k->new ReturnBatch(FieldService.carriedBox(player,boxId),new ArrayList<>()));
                            if(FieldService.returnSnapshot(batch.source,order,unit,trip.entity,level)){
                                batch.arrivals.add(new Arrival(unit,trip.type));clearApproach(level,unit,false);it.remove();setDirty();
                            }
                        }
                        continue;
                    }
                }
                clearApproach(level,entry.getKey(),true);
                if(level.players().isEmpty())continue;
            }
            if(boxId==null&&id(order,"Network")!=null&&order.getString("Command").equals("RECALL")){
                repairNetworkHome(level,entry.getKey(),trip,now);
                Vec3 returnPoint=destination(level,trip);
                if(returnPoint==null)continue;
                if(returnPoint.distanceToSqr(trip.end)>64){trip=trip.route(returnPoint,now);entry.setValue(trip);setDirty();}
                if(now<trip.due)continue;
                if(trip.entity.contains("BeeHome",Tag.TAG_LONG)){
                    var home=BlockPos.of(trip.entity.getLong("BeeHome"));
                    if(!net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,home).valid())continue;
                    var chunk=net.jucent.createbattlecreatures.compat.MovingStructures.loadedChunk(level,home);
                    var owner=id(order,"Owner");
                    if(chunk==null&&net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,home).ship()==null&&owner!=null&&level.getServer().getPlayerList().getPlayer(owner)!=null)
                        FieldRecallData.get(level).requestChunk(level,net.minecraft.world.level.ChunkPos.asLong(home));
                    if(chunk!=null&&chunk.getBlockEntity(home) instanceof BeePortEntity port
                        &&!FlightVisibility.observed(level,returnPoint,trip.type)
                        &&EntityType.create(trip.entity.copy(),level).orElse(null) instanceof MechanicalBee bee&&port.exitClear(bee)&&port.storeFieldReturn(bee)){
                        clearApproach(level,entry.getKey(),false);it.remove();setDirty();continue;
                    }
                }
            }
            if(level.players().isEmpty())continue;
            Vec3 desired=destination(level,trip);
            if(desired==null&&order.getString("Command").equals("RECALL")&&(boxId!=null||id(order,"Network")!=null&&trip.entity.contains("BeeHome",Tag.TAG_LONG)))continue;
            if(desired!=null&&desired.distanceToSqr(trip.end)>64){trip=trip.route(desired,now);entry.setValue(trip);setDirty();}
            Vec3 at=trip.position(now);
            if(!FlightTravel.canResume(level,at,trip.end,trip.type,now>=trip.due))continue;
            if(id(trip.orders(),"Box")!=null&&desired==null&&trip.orders().getString("Command").equals("RECALL"))continue;
            var unit=EntityType.create(trip.entity.copy(),level).orElse(null);
            if(unit==null)continue;
            unit.moveTo(at.x,at.y,at.z,unit.getYRot(),unit.getXRot());unit.setDeltaMovement(Vec3.ZERO);
            if(!level.noCollision(unit)&&now>=trip.due)for(int y=1;y<=4;y++){unit.setPos(at.add(0,y,0));if(level.noCollision(unit))break;}
            if(!level.noCollision(unit)||!level.addFreshEntity(unit))continue;
            if(unit instanceof MechanicalBee bee&&!FieldService.linked(bee))FieldService.trackNetwork(bee);
            clearApproach(level,entry.getKey(),true);it.remove();setDirty();
        }
        for(var batch:returns.values())if(!batch.arrivals.isEmpty()){
            batch.source.changed();var player=(net.minecraft.server.level.ServerPlayer)batch.source.carrier();
            for(var arrival:batch.arrivals)FlightNotice.arrived(player,arrival.id,arrival.type);
        }
    }

    private boolean tryApproach(UUID unit,long now){
        var retry=attemptedApproaches.get(unit);
        if(retry!=null&&(retry.attempts>=3||now<retry.nextTick))return false;
        attemptedApproaches.put(unit,new ApproachRetry(retry==null?1:retry.attempts+1,now+10));return true;
    }

    private void repairNetworkHome(ServerLevel level,UUID unit,Trip trip,long now){
        if(trip.entity.contains("BeeHome",Tag.TAG_LONG)){
            var home=BlockPos.of(trip.entity.getLong("BeeHome"));
            var chunk=net.jucent.createbattlecreatures.compat.MovingStructures.loadedChunk(level,home);
            if(chunk==null)return;
            if(chunk.getBlockEntity(home) instanceof BeePortEntity port&&port.bound(unit)&&Objects.equals(port.owner(),id(trip.orders(),"Owner")))return;
        }
        if(now<nextHomeSearch.getOrDefault(unit,Long.MIN_VALUE))return;
        nextHomeSearch.put(unit,now+CombatRules.config.homeSearchTicks());
        if(EntityType.create(trip.entity.copy(),level).orElse(null) instanceof MechanicalBee bee){
            bee.setPos(trip.position(now));
            var port=bee.recoverHomePort();
            if(port!=null){trip.entity.putLong("BeeHome",port.getBlockPos().asLong());setDirty();}
        }
    }

    void collectBoxReturns(ServerLevel level,Map<net.minecraft.server.level.ServerPlayer,FlightNotice.ReturnStatus> statuses){
        long now=level.getGameTime();
        for(var entry:trips.entrySet()){
            var trip=entry.getValue();var order=trip.orders();var box=id(order,"Box");
            if(box==null||!order.getString("Command").equals("RECALL")||!order.hasUUID("Owner"))continue;
            var player=level.getServer().getPlayerList().getPlayer(order.getUUID("Owner"));if(player==null)continue;
            var carried=FieldService.readCarriedBox(player,box);if(carried==null||FieldService.outgoing(carried,order,entry.getKey())==null)continue;
            statuses.computeIfAbsent(player,k->new FlightNotice.ReturnStatus()).add(trip.type,Math.max(0,trip.due-now));
        }
    }

    private static Vec3 destination(ServerLevel level,Trip trip){
        var order=trip.orders();String cmd=order.getString("Command");var owner=id(order,"Owner");
        if(cmd.equals("RECALL")){
            var box=id(order,"Box");
            if(box!=null&&owner!=null){var source=FieldService.box(level,box,owner);return source==null?null:source.item()!=null?FieldReturnVisual.hatch(source.carrier(),1):source.position().add(0,.5,0);}
            if(trip.entity.contains("BeeHome",Tag.TAG_LONG)){var home=BlockPos.of(trip.entity.getLong("BeeHome"));var frame=net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,home);return frame.valid()?frame.point(home,0,2,0):null;}
            return null;
        }
        if(cmd.equals("FOLLOW")){var player=owner==null?null:level.getPlayerByUUID(owner);return player==null?null:player.position().add(0,3,0);}
        UUID target=id(order,"Target");
        if(cmd.equals("FOCUS")&&target!=null&&level.getEntity(target) instanceof LivingEntity living&&living.isAlive())return living.position().add(0,4,0);
        return FieldService.commandPoint(order,cmd);
    }

    private static UUID id(CompoundTag tag,String key){return tag.hasUUID(key)?tag.getUUID(key):null;}
    private static Vec3 vector(CompoundTag t,String key){var v=t.getList(key,Tag.TAG_DOUBLE);return new Vec3(v.getDouble(0),v.getDouble(1),v.getDouble(2));}
    private static void vector(CompoundTag t,String key,Vec3 v){var list=new ListTag();for(double n:new double[]{v.x,v.y,v.z})list.add(DoubleTag.valueOf(n));t.put(key,list);}
    private static FieldTransit load(CompoundTag tag){var data=new FieldTransit();for(var raw:tag.getList("Trips",Tag.TAG_COMPOUND)){var t=(CompoundTag)raw;var state=t.getCompound("Entity");if(!state.hasUUID("UUID"))continue;EntityType.by(state).ifPresent(type->data.trips.put(state.getUUID("UUID"),new Trip(type,state,vector(t,"Start"),vector(t,"End"),t.getLong("Began"),t.getLong("Due"),t.getDouble("Speed"))));}return data;}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){var list=new ListTag();for(var trip:trips.values()){var t=new CompoundTag();t.put("Entity",trip.entity);vector(t,"Start",trip.start);vector(t,"End",trip.end);t.putLong("Began",trip.began);t.putLong("Due",trip.due);t.putDouble("Speed",trip.speed);list.add(t);}tag.put("Trips",list);return tag;}
}
