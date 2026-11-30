package net.jucent.createbattlecreatures.field;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.combat.*;
import net.jucent.createbattlecreatures.transport.MechanicalAllay;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class FieldService {
    public static final String LINK="FieldMachine";
    private static final Map<ServerLevel,Map<BlockPos,FieldToolbox.BoxEntity>> boxes=new WeakHashMap<>();
    private record PassiveFlight(ScoutNavigation navigation,ScoutFlight flight){}
    private static final Map<Mob,PassiveFlight> passiveFlights=new WeakHashMap<>();
    private static final Map<ServerLevel,Set<UUID>> networkUnits=new WeakHashMap<>();
    private static final Map<ServerPlayer,Map<UUID,java.lang.ref.WeakReference<ItemStack>>> carriedIdentities=new WeakHashMap<>();
    private record BoxRead(ItemStack item,int slot,CustomData revision,ToolboxData data){}
    private static final Map<ServerPlayer,LinkedHashMap<UUID,BoxRead>> boxReads=new WeakHashMap<>();
    private record BoxOwner(UUID owner,UUID box){}
    private static final Map<ServerLevel,Map<BoxOwner,List<Mob>>> checkpoints=new WeakHashMap<>();
    private record ScoutMark(long expires,int color){}
    private static final Map<ServerLevel,Map<UUID,Map<UUID,ScoutMark>>> scoutMarks=new WeakHashMap<>();
    @net.neoforged.bus.api.SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        flushCheckpoints(level);
        if(level.getGameTime()%200==0){
            var world=scoutMarks.get(level);
            if(world!=null){
                world.values().removeIf(marks->{marks.values().removeIf(mark->mark.expires()<=level.getGameTime());return marks.isEmpty();});
                if(world.isEmpty())scoutMarks.remove(level);
            }
        }
        if(level.getGameTime()%5==0){FieldTransit.get(level).tick(level);FlightNotice.flush(level);if(level==level.getServer().overworld()&&level.getGameTime()%20==0){FieldRecallData.get(level).tick(level);FlightNotice.refreshReturns(level);}}
    }
    @net.neoforged.bus.api.SubscribeEvent public static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var unit=event.getEntity();
        if(linked(unit))FieldRecallData.get(level).locate(level,unit);
        else if(unit instanceof MechanicalBee bee&&unit.getPersistentData().contains("FieldNetwork",Tag.TAG_COMPOUND)){FieldRecallData.get(level).networkJoined(unit);trackNetwork(bee);}
    }
    @net.neoforged.bus.api.SubscribeEvent public static void moved(net.neoforged.neoforge.event.entity.EntityEvent.EnteringSection event){
        var unit=event.getEntity();if(event.didChunkChange()&&unit.level() instanceof ServerLevel level&&linked(unit))FieldRecallData.get(level).locate(level,unit);
    }
    @net.neoforged.bus.api.SubscribeEvent public static void left(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event){
        var unit=event.getEntity();
        if(!(event.getLevel() instanceof ServerLevel level))return;
        if(unit instanceof MechanicalBee bee){
            untrackNetwork(level,bee);
            if(unit.getRemovalReason()==Entity.RemovalReason.UNLOADED_TO_CHUNK)FieldRecallData.get(level).networkLeft(level,unit);
        }
        if(linked(unit)){
            if(unit.getRemovalReason()==null||unit.getRemovalReason()==Entity.RemovalReason.UNLOADED_TO_CHUNK)FieldRecallData.get(level).locate(level,unit);
            else FieldRecallData.get(level).forget(unit.getUUID());
        }
    }
    @net.neoforged.bus.api.SubscribeEvent public static void unloaded(net.neoforged.neoforge.event.level.LevelEvent.Unload event){if(event.getLevel() instanceof ServerLevel l){boxes.remove(l);networkUnits.remove(l);scoutMarks.remove(l);checkpoints.remove(l);}}
    public static void trackNetwork(MechanicalBee bee){if(bee.level() instanceof ServerLevel l)networkUnits.computeIfAbsent(l,k->new HashSet<>()).add(bee.getUUID());}
    public static void untrackNetwork(ServerLevel level,MechanicalBee bee){var ids=networkUnits.get(level);if(ids!=null)ids.remove(bee.getUUID());}
    public static List<MechanicalBee> networkUnits(ServerLevel l,UUID network){
        var list=new ArrayList<MechanicalBee>();var set=networkUnits.get(l);
        if(set!=null)set.removeIf(id->{var e=l.getEntity(id);if(!(e instanceof MechanicalBee b)||!e.isAlive()||!e.getPersistentData().contains("FieldNetwork",10))return true;var t=e.getPersistentData().getCompound("FieldNetwork");if(t.hasUUID("Network")&&t.getUUID("Network").equals(network))list.add(b);return false;});
        for(var port:net.jucent.createbattlecreatures.combat.CombatService.loadedPorts(l,network))list.addAll(port.queuedFieldUnits());
        return list;
    }
    public record Source(ToolboxData data,Vec3 position,Player carrier,FieldToolbox.BoxEntity block,ItemStack item){
        public void changed(){if(block!=null)block.changed();else data.write(item);}
    }
    public static void loaded(FieldToolbox.BoxEntity b){if(b.getLevel() instanceof ServerLevel sl)boxes.computeIfAbsent(sl,k->new HashMap<>()).put(b.getBlockPos(),b);}
    public static void removed(FieldToolbox.BoxEntity b){if(b.getLevel() instanceof ServerLevel sl){var index=boxes.get(sl);if(index!=null)index.remove(b.getBlockPos(),b);}}
    private static Source placedBox(ServerLevel l,UUID id,UUID owner){
        var map=boxes.get(l);if(map!=null){map.values().removeIf(b->b.isRemoved()||!l.hasChunkAt(b.getBlockPos())||l.getBlockEntity(b.getBlockPos())!=b);for(var b:map.values())if(b.id().equals(id))return new Source(b.data(),b.getBlockPos().getCenter(),l.getServer().getPlayerList().getPlayer(owner),b,null);}
        return null;
    }
    public static Source box(ServerLevel l,UUID id,UUID owner){
        return box(l,id,owner,false);
    }
    private static Source box(ServerLevel l,UUID id,UUID owner,boolean readOnly){
        var player=l.getServer().getPlayerList().getPlayer(owner);
        var carried=player!=null&&player.level()==l?(readOnly?readCarriedBox(player,id):carriedBox(player,id)):null;
        return carried!=null?carried:placedBox(l,id,owner);
    }
    static Source readCarriedBox(ServerPlayer player,UUID id){
        var reads=boxReads.computeIfAbsent(player,p->new LinkedHashMap<>(16,.75f,true));var inventory=player.getInventory();var read=reads.get(id);
        if(read!=null&&read.item.is(BionicTechMod.FIELD_TOOLBOX_ITEM.get())&&read.item.get(DataComponents.CUSTOM_DATA)==read.revision
            &&(read.slot>=0?inventory.getItem(read.slot)==read.item:wornBoxes(player).stream().anyMatch(stack->stack==read.item)))
            return new Source(read.data,player.position(),player,null,read.item);
        var source=carriedBox(player,id);
        if(source!=null){
            int slot=-1;for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i)==source.item){slot=i;break;}
            reads.put(id,new BoxRead(source.item,slot,source.item.get(DataComponents.CUSTOM_DATA),source.data));
            if(reads.size()>inventory.getContainerSize()+8)reads.pollFirstEntry();
        }else reads.remove(id);
        return source;
    }
    private static void flushCheckpoints(ServerLevel level){
        var batches=checkpoints.remove(level);if(batches==null)return;
        for(var entry:batches.entrySet()){
            var key=entry.getKey();var source=box(level,key.box,key.owner);if(source==null)continue;
            boolean changed=false;
            for(var entity:entry.getValue()){
                if(!entity.isAlive()||!linked(entity))continue;
                var order=link(entity);if(!key.box.equals(order.getUUID("Box")))continue;
                var member=outgoing(source,order,entity.getUUID());
                if(member!=null){snapshotInto(source.data,member,entity);changed=true;}
            }
            if(changed)source.changed();
        }
    }
    static Source carriedBox(ServerPlayer p,UUID id){
        var known=carriedIdentities.get(p);var reference=known==null?null:known.get(id);var original=reference==null?null:reference.get();
        var inventory=p.getInventory();ItemStack found=null;
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);if(!stack.is(BionicTechMod.FIELD_TOOLBOX_ITEM.get()))continue;
            var d=ToolboxData.of(stack,p.registryAccess());if(!d.tag.hasUUID("Id")||!id.equals(d.id()))continue;
            if(stack==original)return new Source(d,p.position(),p,null,stack);
            if(found==null)found=stack;
        }
        for(var stack:wornBoxes(p)){
            var d=ToolboxData.of(stack,p.registryAccess());if(!d.tag.hasUUID("Id")||!id.equals(d.id()))continue;
            if(stack==original)return new Source(d,p.position(),p,null,stack);
            if(found==null)found=stack;
        }
        if(found==null)return null;
        var data=normalizeCarried(p,found);
        return data.id().equals(id)?new Source(data,p.position(),p,null,found):null;
    }
    static ToolboxData normalizeCarried(ServerPlayer p,ItemStack stack){
        var data=ToolboxData.of(stack,p.registryAccess());var id=data.id();
        var known=carriedIdentities.computeIfAbsent(p,k->new HashMap<>());
        known.values().removeIf(ref->ref.get()==null);
        var inventory=p.getInventory();var reference=known.get(id);var original=reference==null?null:reference.get();boolean originalPresent=false;
        var stacks=new ArrayList<>(wornBoxes(p));for(int i=0;i<inventory.getContainerSize();i++)stacks.add(inventory.getItem(i));
        if(original!=null)for(var candidate:stacks)if(candidate==original){originalPresent=true;break;}
        if(!originalPresent)original=stack;
        boolean placed=false;for(var level:p.server.getAllLevels())if(placedBox(level,id,p.getUUID())!=null){placed=true;break;}
        if(placed||original!=stack){data.separateCopy();}
        else for(var sibling:stacks){
            if(sibling==stack||!sibling.is(BionicTechMod.FIELD_TOOLBOX_ITEM.get()))continue;
            var copy=ToolboxData.of(sibling,p.registryAccess());if(!copy.tag.hasUUID("Id")||!id.equals(copy.id()))continue;
            copy.separateCopy();copy.write(sibling);known.put(copy.id(),new java.lang.ref.WeakReference<>(sibling));
        }
        if(!ToolboxData.of(stack,p.registryAccess()).tag.equals(data.tag))data.write(stack);
        known.put(data.id(),new java.lang.ref.WeakReference<>(stack));return data;
    }
    static List<ItemStack> wornBoxes(ServerPlayer player){
        return net.neoforged.fml.ModList.get().isLoaded("curios")?ToolboxCurios.worn(player):List.of();
    }
    static ItemStack wornBox(ServerPlayer player,UUID id){
        for(var stack:wornBoxes(player)){var tag=ToolboxData.of(stack,player.registryAccess()).tag;if(tag.hasUUID("Id")&&id.equals(tag.getUUID("Id")))return stack;}
        return ItemStack.EMPTY;
    }
    public static boolean linked(Entity e){return e.getPersistentData().contains(LINK,10);}
    public static boolean managed(Entity e){return linked(e)||e.getPersistentData().contains("FieldNetwork",10);}
    public static CompoundTag link(Entity e){return e.getPersistentData().getCompound(LINK);}
    private static void link(Entity e,Source src,CompoundTag m,Player p){var t=new CompoundTag();t.putUUID("Box",src.data.id());t.putUUID("Member",m.getUUID("Id"));t.putUUID("Owner",p.getUUID());if(src.block!=null)t.putLong("BoxPos",src.block.getBlockPos().asLong());e.getPersistentData().put(LINK,t);}
    private enum DeployIssue { DAMAGED, COMPONENTS, SUPPLIES, SERVICE, BLOCKED, FORMATION, UNAVAILABLE }
    private record Missed(Component name,DeployIssue issue){}
    private static void missed(Map<Missed,Integer> misses,Component name,DeployIssue issue){misses.merge(new Missed(name,issue),1,Integer::sum);}
    private static void deployIssue(CompoundTag member,DeployIssue issue){member.putString("DeployIssue",issue.name().toLowerCase(Locale.ROOT));}
    public static String supplyIssue(MechanicalBee bee){
        if(!bee.assembled()||bee.hasFlightSupplies())return "";
        return bee.isGuardian()?"energy":bee.mode()==MechanicalBee.FLUID?"fluid":"ammo";
    }

    static void memberFlightStatus(ServerPlayer player,CompoundTag member){
        if(!member.hasUUID("Out"))return;
        var unit=member.getUUID("Out");var level=player.serverLevel();
        var recalls=FieldRecallData.get(level);
        if(recalls.pending(unit)){
            member.putString("FlightStatus",recalls.waitingForRetry(unit,level.getServer().overworld().getGameTime())?"return_retry":"return_queued");return;
        }
        for(var origin:level.getServer().getAllLevels()){
            var ticks=FieldTransit.get(origin).returnTicks(unit,origin.getGameTime());
            if(ticks!=null){FieldTransit.applyReturnStatus(member,ticks);return;}
            var entity=origin.getEntity(unit);
            if(entity!=null&&linked(entity)&&link(entity).getString("Command").equals("RECALL")){
                member.putString("FlightStatus",origin==level?"returning":"return_remote");return;
            }
        }
    }
    private static DeployIssue readiness(Entity unit){
        if(unit==null)return DeployIssue.UNAVAILABLE;
        if(unit instanceof LivingEntity living&&!FlightNotice.canSortie(living))return DeployIssue.DAMAGED;
        if(unit instanceof MechanicalBee bee){
            if(!bee.assembled())return DeployIssue.COMPONENTS;
            if(bee.servicing())return DeployIssue.SERVICE;
            if(!bee.hasFlightSupplies())return DeployIssue.SUPPLIES;
        }
        if(unit instanceof MechanicalAllay allay&&allay.servicing())return DeployIssue.SERVICE;
        return null;
    }
    public static int deploy(ServerPlayer p,Source src,int team){
        if(src.block!=null||src.item==null||src.carrier!=p)return 0;
        var carried=carriedBox(p,src.data.id());if(carried==null||carried.item!=src.item)return 0;
        src=carried;
        src.data.reconcile();
        record Prepared(CompoundTag member,Entity entity,Component name){}var prepared=new ArrayList<Prepared>();
        var misses=new LinkedHashMap<Missed,Integer>();
        for(var n:src.data.members()){var m=(CompoundTag)n;if(m.hasUUID("Out")||team!=0&&m.getInt("Team")!=team)continue;
            var item=src.data.stack(m);Entity e=create(item,p.serverLevel());var name=item.getHoverName();var issue=readiness(e);
            if(issue!=null){deployIssue(m,issue);missed(misses,name,issue);if(e!=null)e.discard();continue;}
            if(e instanceof MechanicalBee b){b.placeBy(p);b.redstoneMission();}
            if(e instanceof MechanicalAllay a)a.claim(p);
            if(e instanceof ReconBat b){b.setHealth(itemData(item).contains("Health")?itemData(item).getFloat("Health"):8);}
            int index=prepared.size();Vec3 at=src.position.add((index%3-1)*1.5,1.5+index/3,1.6);e.moveTo(at.x,at.y,at.z,p.getYRot(),0);
            if(!p.serverLevel().hasChunkAt(e.blockPosition())||!p.serverLevel().noCollision(e)){deployIssue(m,DeployIssue.BLOCKED);missed(misses,name,DeployIssue.BLOCKED);e.discard();continue;}
            prepared.add(new Prepared(m,e,name));
        }
        var blocked=new HashSet<Integer>();for(int squad=1;squad<=3;squad++){
            if(team!=0&&team!=squad)continue;
            var form=src.data.formation(squad);var owned=new HashMap<String,Integer>();var ready=new HashMap<String,Integer>();
            for(var raw:src.data.members()){var m=(CompoundTag)raw;if(m.getInt("Team")!=squad)continue;var type=ToolboxData.type(src.data.stack(m));owned.merge(type,1,Integer::sum);if(m.hasUUID("Out"))ready.merge(type,1,Integer::sum);}
            for(var candidate:prepared)if(candidate.member.getInt("Team")==squad)ready.merge(ToolboxData.type(src.data.stack(candidate.member)),1,Integer::sum);
            for(var raw:form.getList("Units",10)){var unit=(CompoundTag)raw;var type=unit.getString("Type");int wanted=unit.getInt("Count"),missing=wanted-owned.getOrDefault(type,0);
                if(missing>0){var label=SupportCatalog.values().stream().filter(t->t.id().equals(type)).map(SupportCatalog.Type::translation).findFirst().orElse("item.create_battle_creatures.recon_bat");p.displayClientMessage(Component.translatable("create_battle_creatures.deploy.missing",net.jucent.createbattlecreatures.DisplayNames.component(form.getString("Name")),Component.translatable(label),missing),false);}
                if(!form.getBoolean("Incomplete")&&ready.getOrDefault(type,0)<wanted)blocked.add(squad);
            }
        }
        int count=0;for(var candidate:prepared){var e=candidate.entity;var m=candidate.member;if(blocked.contains(m.getInt("Team"))){deployIssue(m,DeployIssue.FORMATION);missed(misses,candidate.name,DeployIssue.FORMATION);e.discard();continue;}link(e,src,m,p);if(!p.serverLevel().addFreshEntity(e)){deployIssue(m,DeployIssue.UNAVAILABLE);missed(misses,candidate.name,DeployIssue.UNAVAILABLE);e.discard();continue;}m.remove("DeployIssue");m.remove("SupplyIssue");m.putUUID("Out",e.getUUID());count++;FlightNotice.flight(p,FlightNotice.Phase.DEPLOYED,e,p.position().add(0,3,0));}
        misses.forEach((failure,total)->p.displayClientMessage(Component.translatable("create_battle_creatures.deploy.skipped",failure.name,total,Component.translatable("create_battle_creatures.deploy."+failure.issue.name().toLowerCase(Locale.ROOT))),false));
        src.changed();return count;
    }
    public static CompoundTag itemData(ItemStack s){return ToolboxData.data(s);}
    public static Entity create(ItemStack item,ServerLevel l){
        EntityType<?> type=item.is(BionicTechMod.RECON_BAT_ITEM.get())?BionicTechMod.RECON_BAT_TYPE.get():switch(Objects.toString(net.jucent.createbattlecreatures.assembly.MachineAssemblyItems.kind(item),"")){case "BEE"->BionicTechMod.BEE_TYPE.get();case "PARROT"->BionicTechMod.PARROT_TYPE.get();case "GUARDIAN"->BionicTechMod.GUARDIAN_TYPE.get();case "PHANTOM"->BionicTechMod.PHANTOM_TYPE.get();case "ALLAY"->BionicTechMod.ALLAY_TYPE.get();default->null;};
        if(type==null)return null;var e=type.create(l);if(e==null)return null;var t=DroneItemData.portable(itemData(item));
        for(String k:List.of("Home","AllayOwner","CollectorAssignment","CollectorReturning","EmergencyReturn"))t.remove(k);
        if(!t.isEmpty())e.load(t);if(e instanceof Mob mob){mob.setPersistenceRequired();if(e instanceof MechanicalAllay||e instanceof ReconBat)mob.setNoAi(true);}e.getPersistentData().remove(LINK);e.getPersistentData().remove("FieldNetwork");return e;
    }
    public static void command(Entity e,String command,Vec3 goal,LivingEntity target){
        var order=e.getPersistentData().getCompound(linked(e)?LINK:"FieldNetwork");
        if(!command.equals("RECALL")&&order.getString("Command").equals("RECALL")&&order.hasUUID("Owner")&&e.level() instanceof ServerLevel level){
            var player=level.getServer().getPlayerList().getPlayer(order.getUUID("Owner"));if(player!=null)FlightNotice.cancelReturn(player,e.getUUID());
        }
        startCommand(order,command,goal,target,e.level().getGameTime());
        if(e instanceof MechanicalBee bee&&bee.home()!=null&&e.level() instanceof ServerLevel server
            &&net.jucent.createbattlecreatures.compat.MovingStructures.loadedBlockEntity(server,bee.home()) instanceof net.jucent.createbattlecreatures.bee.BeePortEntity port)port.setChanged();
    }
    static void issueLiveBoxCommand(ServerPlayer player,Source source,Entity unit,String cmd,Vec3 goal,LivingEntity target){
        command(unit,cmd,goal,target);
        if(cmd.equals("FOLLOW"))link(unit).putUUID("Owner",player.getUUID());
        if(!cmd.equals("RECALL"))return;
        var end=unit.level()!=player.level()?unit.position():source.item!=null?FieldReturnVisual.hatch(player,1):source.position.add(0,.5,0);
        if(source.block!=null||!FieldTransit.recallToCarriedBox(unit,end))FlightNotice.flight(player,FlightNotice.Phase.RETURNING,unit,end);
    }
    enum BoxCommand { ISSUED, QUEUED, UNAVAILABLE }
    static BoxCommand issueBoxCommand(ServerPlayer player,Source source,CompoundTag member,String cmd,Vec3 goal,LivingEntity target){
        var unit=member.getUUID("Out");
        var request=new FieldRecallData.Reservation(player.getUUID(),source.data.id(),member.getUUID("Id"),unit);
        var recalls=FieldRecallData.get(player.serverLevel());
        boolean remoteRecall=cmd.equals("RECALL")&&source.block==null;
        for(var origin:player.server.getAllLevels()){
            if(origin!=player.serverLevel()&&!remoteRecall)continue;
            var entity=origin.getEntity(unit);
            if(entity!=null){
                if(!entity.isAlive()||!linked(entity)||(source.block==null?!request.matches(link(entity)):!request.matchesSource(link(entity))))return BoxCommand.UNAVAILABLE;
                issueLiveBoxCommand(player,source,entity,cmd,goal,target);
            }else if(!FieldTransit.get(origin).commandBox(origin,unit,player.getUUID(),request.box(),request.member(),cmd,goal,target))continue;
            recalls.cancel(unit);return BoxCommand.ISSUED;
        }
        if(remoteRecall){recalls.queue(request);return BoxCommand.QUEUED;}
        return BoxCommand.UNAVAILABLE;
    }
    static void command(CompoundTag t,String command,Vec3 goal,LivingEntity target){
        if(command.equals("HOLD_FIRE")){t.putBoolean("Cease",true);return;}
        if(command.equals("FOLLOW"))t.putBoolean("FollowAfterTask",true);
        else if(command.equals("RECALL")||command.equals("GUARD"))t.remove("FollowAfterTask");
        else if(t.getString("Command").equals("FOLLOW"))t.putBoolean("FollowAfterTask",true);
        t.remove("TaskUntil");t.remove("PointDone");t.remove("FocusDoneAt");t.remove("MoveIdleSince");
        t.putString("Command",command);t.putBoolean("Cease",false);
        if(goal!=null&&(command.equals("MOVE")||command.equals("GUARD")||command.equals("FOCUS"))){t.putDouble("X",goal.x);t.putDouble("Y",goal.y);t.putDouble("Z",goal.z);}
        if(!command.equals("MOVE"))t.remove("Target");
        if(target!=null&&command.equals("FOCUS"))t.putUUID("Target",target.getUUID());
    }
    static void startCommand(CompoundTag order,String command,Vec3 goal,LivingEntity target,long now){
        command(order,command,goal,target);
        if(command.equals("FOCUS"))order.putLong("TaskUntil",now+1200);
    }
    static String afterTask(CompoundTag order){return order.getBoolean("FollowAfterTask")?"FOLLOW":"RECALL";}
    static boolean timedToolboxMove(CompoundTag order){
        return order.hasUUID("Box")&&order.getString("Command").equals("MOVE")&&!order.getBoolean("FollowAfterTask");
    }
    static boolean moveReadyToReturn(CompoundTag order,long now,boolean arrived,boolean hasTarget){
        if(!timedToolboxMove(order))return false;
        if(!arrived||hasTarget){order.remove("MoveIdleSince");return false;}
        if(!order.contains("MoveIdleSince",Tag.TAG_LONG))order.putLong("MoveIdleSince",now);
        return now-order.getLong("MoveIdleSince")>=200;
    }
    static LivingEntity orderTarget(ServerLevel level,CompoundTag order){
        return order.hasUUID("Target")&&level.getEntity(order.getUUID("Target")) instanceof LivingEntity living&&living.isAlive()&&!living.isSpectator()?living:null;
    }
    public static void pointAttackDone(Entity unit){
        if(!managed(unit))return;
        var order=unit.getPersistentData().getCompound(linked(unit)?LINK:"FieldNetwork");
        if(order.contains("TaskUntil")&&order.getString("Command").equals("FOCUS")&&!order.hasUUID("Target"))order.putBoolean("PointDone",true);
    }
    static boolean focusFinished(CompoundTag order,ServerLevel level){
        if(!order.getString("Command").equals("FOCUS")||!order.contains("TaskUntil"))return false;
        if(order.getBoolean("PointDone")||order.getBoolean("Cease")||level.getGameTime()>=order.getLong("TaskUntil"))return true;
        if(!order.hasUUID("Target"))return false;
        var target=level.getEntity(order.getUUID("Target"));
        if(target!=null)return !target.isAlive()||target.isSpectator();
        var pos=BlockPos.containing(order.getDouble("X"),order.getDouble("Y"),order.getDouble("Z"));
        return level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))&&level.getChunkSource().hasChunk(pos.getX()>>4,pos.getZ()>>4);
    }
    static boolean focusReadyToReturn(CompoundTag order,long now,boolean finished){
        if(!order.contains("FocusDoneAt")){
            if(!finished)return false;
            order.putLong("FocusDoneAt",now+100);
        }
        return now>=order.getLong("FocusDoneAt");
    }
    static Vec3 commandPoint(CompoundTag order,String command){return switch(command){
        case "GUARD","FOCUS","MOVE"->new Vec3(order.getDouble("X"),order.getDouble("Y")+(command.equals("MOVE")?1:command.equals("FOCUS")?4:3),order.getDouble("Z"));
        default->null;
    };}
    static Vec3 formationGoal(String command,Vec3 center,int slot){
        if(!(command.equals("MOVE")||command.equals("GUARD"))||center==null||slot==0)return center;
        int ring=(int)Math.ceil((Math.sqrt(slot+1d)-1)/2);
        int side=2*ring, offset=slot-(side-1)*(side-1), along=offset%side;
        return switch(offset/side){
            case 0->center.add(3*ring,0,3*(along-ring));
            case 1->center.add(3*(ring-along),0,3*ring);
            case 2->center.add(-3*ring,0,3*(ring-along));
            default->center.add(3*(along-ring),0,-3*ring);
        };
    }
    public static boolean directedMove(Entity e){return managed(e)&&e.getPersistentData().getCompound(linked(e)?LINK:"FieldNetwork").getString("Command").equals("MOVE");}
    public static boolean retainedFocus(Entity unit,UUID target){
        if(!managed(unit))return false;
        var order=unit.getPersistentData().getCompound(linked(unit)?LINK:"FieldNetwork");
        return order.getString("Command").equals("MOVE")&&!order.getBoolean("Cease")
            &&order.hasUUID("Target")&&order.getUUID("Target").equals(target);
    }
    public static boolean forcedAttack(Entity e){if(!managed(e))return false;var t=e.getPersistentData().getCompound(linked(e)?LINK:"FieldNetwork");return t.getString("Command").equals("FOCUS")&&!t.getBoolean("Cease")&&!t.contains("FocusDoneAt");}
    public static boolean entityFocus(Entity e){return e.getPersistentData().getCompound(linked(e)?LINK:"FieldNetwork").hasUUID("Target");}
    public record Plan(Vec3 home,Vec3 goal,LivingEntity target,boolean cease,boolean returning,Source source,CompoundTag member,Vec3 focus,UUID focusId,boolean available){}
    public static Plan plan(Mob e,boolean emergency){
        if(!(e.level() instanceof ServerLevel l)||!managed(e))return null;
        var t=e.getPersistentData().getCompound(linked(e)?LINK:"FieldNetwork");UUID owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;if(owner==null)return null;
        Source source=linked(e)&&t.hasUUID("Box")?box(l,t.getUUID("Box"),owner,true):null;CompoundTag member=source!=null&&t.hasUUID("Member")?outgoing(source,t.getUUID("Member"),e.getUUID()):null;
        boolean unloaded=linked(e)&&source==null&&t.contains("BoxPos",Tag.TAG_LONG)&&!l.hasChunkAt(BlockPos.of(t.getLong("BoxPos")));
        if(linked(e)&&!unloaded&&(member==null||!member.hasUUID("Out")||!member.getUUID("Out").equals(e.getUUID())))return new Plan(e.position(),e.position(),null,true,false,null,null,null,null,false);
        if(source!=null){if(source.block!=null)t.putLong("BoxPos",source.block.getBlockPos().asLong());else t.remove("BoxPos");}
        Vec3 home=source!=null?source.position:unloaded?BlockPos.of(t.getLong("BoxPos")).getCenter():l.getPlayerByUUID(owner)!=null?l.getPlayerByUUID(owner).position():e.position();
        String current=t.getString("Command");
        boolean observed=current.equals("FOCUS")&&t.contains("TaskUntil")&&!(e instanceof MechanicalBee)&&e.distanceToSqr(commandPoint(t,current))<=4;
        boolean spent=current.equals("FOCUS")&&t.contains("TaskUntil")&&e instanceof MechanicalBee bee&&!bee.hasFlightSupplies();
        boolean finished=!emergency&&(observed||spent||focusFinished(t,l));
        if(focusReadyToReturn(t,l.getGameTime(),finished)){
            boolean cease=t.getBoolean("Cease");String next=afterTask(t);
            if(next.equals("RECALL"))FlightNotice.automaticReturn(e,false,linked(e)?home:e instanceof MechanicalBee bee&&bee.home()!=null?bee.homeFlightPoint():null,owner);
            command(t,next,null,null);if(cease)t.putBoolean("Cease",true);
        }
        if(emergency){FlightNotice.automaticReturn(e,true,linked(e)?home:e instanceof MechanicalBee bee&&bee.home()!=null?bee.homeFlightPoint():null,owner);if(!t.getString("Command").equals("RECALL"))command(t,"RECALL",null,null);}String command=t.getString("Command");boolean back=command.equals("RECALL");
        var player=l.getPlayerByUUID(owner);Vec3 follow=player!=null?player.position():home;
        boolean waiting=t.contains("FocusDoneAt");
        Vec3 goal=waiting?e.position():commandPoint(t,command);if(goal==null)goal=follow.add(Math.sin(e.getId())*2,3,Math.cos(e.getId())*2);
        LivingEntity target=orderTarget(l,t);
        if(timedToolboxMove(t)){
            boolean arrived=e.distanceToSqr(goal)<=.49;
            boolean available=arrived&&!t.getBoolean("Cease")&&target!=null&&e instanceof MechanicalBee bee
                &&bee.canEngageMoveTarget(target);
            if(moveReadyToReturn(t,l.getGameTime(),arrived,available)){
                command(t,"RECALL",null,null);
                var returning=new Plan(home,home,null,false,true,source,member,null,null,true);
                if(l.getPlayerByUUID(owner) instanceof ServerPlayer pilot)
                    FlightNotice.flight(pilot,FlightNotice.Phase.RETURNING,e,returnDestination(returning));
                return returning;
            }
        }
        if(target!=null&&!command.equals("MOVE")&&target.distanceToSqr(goal)>96*96)target=null;
        Vec3 focus=null;UUID focusId=null;if(command.equals("FOCUS")&&!t.getBoolean("Cease")){if(target!=null){var at=target.getBoundingBox().getCenter();t.putDouble("X",at.x);t.putDouble("Y",at.y);t.putDouble("Z",at.z);}focus=new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z"));focusId=t.hasUUID("Target")?t.getUUID("Target"):UUID.nameUUIDFromBytes((focus.x+","+focus.y+","+focus.z).getBytes(java.nio.charset.StandardCharsets.UTF_8));if((target!=null?FieldPackets.entityFocusDistanceSqr(target,home):focus.distanceToSqr(home))>96*96){focus=null;focusId=null;}}
        if(source!=null&&member!=null&&e.tickCount%20==0)
            checkpoints.computeIfAbsent(l,key->new HashMap<>()).computeIfAbsent(new BoxOwner(owner,t.getUUID("Box")),key->new ArrayList<>()).add(e);
        return new Plan(home,goal,target,waiting||t.getBoolean("Cease"),back,source,member,focus,focusId,true);
    }
    public static boolean awaitingFocusReturn(Entity unit){
        return unit.getPersistentData().getCompound(linked(unit)?LINK:"FieldNetwork").contains("FocusDoneAt");
    }
    public static Vec3 returnDestination(Plan plan){
        return plan.source!=null&&plan.source.item()!=null?FieldReturnVisual.hatch(plan.source.carrier(),1):plan.home.add(0,.5,0);
    }
    public static boolean dock(Mob e,Plan plan){
        if(plan.source==null||plan.member==null)return false;
        if(plan.source.item()!=null?e.distanceToSqr(returnDestination(plan))>.81:e.distanceToSqr(plan.home)>3)return false;
        var order=link(e);var source=plan.source.item==null?plan.source:carriedBox((ServerPlayer)plan.source.carrier,order.getUUID("Box"));
        var member=outgoing(source,order,e.getUUID());if(member==null)return false;
        unloadOnArrival(source,e);snapshotInto(source.data,member,e);if(e.level() instanceof ServerLevel level)FieldRecallData.get(level).forget(e.getUUID());e.getPersistentData().remove(LINK);
        member.remove("Out");source.changed();if(source.carrier() instanceof ServerPlayer player)FlightNotice.arrived(player,e.getUUID(),e.getType());e.discard();return true;
    }
    static CompoundTag outgoing(Source source,CompoundTag order,UUID entity){
        return source!=null&&order.hasUUID("Member")?outgoing(source,order.getUUID("Member"),entity):null;
    }
    static CompoundTag outgoing(Source source,UUID memberId,UUID entity){
        var member=source.data.member(memberId);
        return member!=null&&member.hasUUID("Out")&&member.getUUID("Out").equals(entity)?member:null;
    }
    static boolean returnSnapshot(Source source,CompoundTag order,UUID id,CompoundTag state,ServerLevel origin){
        var member=outgoing(source,order,id);if(member==null)return false;
        var entity=EntityType.create(state.copy(),origin).orElse(null);if(entity==null)return false;
        unloadOnArrival(source,entity);snapshotInto(source.data,member,entity);member.remove("Out");return true;
    }
    private static boolean unload(ToolboxData data,MechanicalAllay allay){
        boolean changed=false;
        for(int i=0;i<allay.capacity();i++){
            var stack=allay.cargo.getStackInSlot(i);var rest=data.acceptCargo(stack);
            if(rest.getCount()!=stack.getCount()){allay.cargo.setStackInSlot(i,rest);changed=true;}
        }
        return changed;
    }
    private static void unloadOnArrival(Source source,Entity entity){
        if(entity instanceof MechanicalAllay allay&&unload(source.data,allay)){
            if(source.block!=null)ToolboxSounds.unloaded(entity.level(),source.block.getBlockPos());
            else if(source.carrier instanceof ServerPlayer player)ToolboxSounds.unloaded(player);
        }
    }
    public static ItemStack snapshot(Entity e){
        ItemStack item;if(e instanceof MechanicalBee b){item=b.aircraftItem();var t=new CompoundTag();b.saveWithoutId(t);t=DroneItemData.portable(t);var pd=t.getCompound("NeoForgeData");pd.remove(LINK);pd.remove("FieldNetwork");t.put("NeoForgeData",pd);item.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}
        else if(e instanceof MechanicalAllay a)item=a.item();else{item=new ItemStack(BionicTechMod.RECON_BAT_ITEM.get());var t=new CompoundTag();t.putFloat("Health",((LivingEntity)e).getHealth());t.putBoolean("EmergencyReturn",e.getPersistentData().getBoolean("FieldEmergency"));item.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}
        var tag=itemData(item);var pd=tag.getCompound("NeoForgeData");pd.remove(LINK);pd.remove("FieldNetwork");pd.remove("FieldEmergency");if(pd.isEmpty())tag.remove("NeoForgeData");else tag.put("NeoForgeData",pd);tag.putFloat("MaxHealth",((LivingEntity)e).getMaxHealth());item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return item;
    }
    private static void snapshotInto(ToolboxData box,CompoundTag member,Entity e){var previous=box.stack(member);var current=snapshot(e);if(previous.isEmpty())previous=current;else previous.set(DataComponents.CUSTOM_DATA,current.get(DataComponents.CUSTOM_DATA));member.put("Stack",previous.save(e.registryAccess()));}
    public static void detached(Entity e){if(!linked(e))return;if(e.level() instanceof ServerLevel l){var recalls=FieldRecallData.get(l);recalls.forget(e.getUUID());recalls.cancel(e.getUUID());var t=link(e);if(t.hasUUID("Owner")&&t.hasUUID("Box")&&t.hasUUID("Member")){var src=box(l,t.getUUID("Box"),t.getUUID("Owner"));if(src!=null){var m=src.data.member(t.getUUID("Member"));if(m!=null&&m.hasUUID("Out")&&m.getUUID("Out").equals(e.getUUID())){src.data.members().remove(m);src.changed();}}else FieldRecoveryData.get(l).detached(t.getUUID("Box"),t.getUUID("Member"),e.getUUID());}}e.getPersistentData().remove(LINK);}
    public static boolean passive(Mob e,boolean emergency){
        if(!linked(e))return false;var p=plan(e,emergency);if(p==null||!p.available){e.setDeltaMovement(Vec3.ZERO);return true;}
        boolean returning=p.returning;Vec3 destination=returning?returnDestination(p):p.goal;
        var order=link(e);var level=(ServerLevel)e.level();
        if(!returning&&e instanceof MechanicalAllay allay){
            var owner=level.getPlayerByUUID(order.getUUID("Owner"));
            boolean following=order.getString("Command").equals("FOLLOW");
            var drop=following&&owner!=null&&e.distanceToSqr(owner)<144?allay.collectFollowing(level,owner.position(),8):
                !following?allay.collectFollowing(level,e.position(),2):null;
            if(allay.cargoFull()){
                FlightNotice.automaticReturn(e,false,p.home,order.getUUID("Owner"));command(order,"RECALL",null,null);
                returning=true;destination=returnDestination(p);
            }else if(following&&drop!=null)destination=drop;
        }
        if(returning&&p.source!=null&&p.source.item!=null&&e.tickCount%5==0&&FieldTransit.recallToCarriedBox(e,destination))return true;
        if(returning&&dock(e,p))return true;
        if(e.tickCount%5==0&&FieldTransit.transfer(e,destination))return true;
        if(e instanceof MechanicalAllay allay){allay.flyFieldReturn(destination,returning?FlightTravel.speed(e):.38);return true;}
        if(e instanceof ReconBat bat&&!p.returning&&!emergency)scan(bat);
        Vec3 delta=destination.subtract(e.position());e.setNoGravity(true);e.noPhysics=false;if(e instanceof MechanicalAllay a)a.fieldMotion(delta.lengthSqr()>.15);
        e.setDeltaMovement(Vec3.ZERO);
        if(delta.lengthSqr()>.15){
            var state=passiveFlights.computeIfAbsent(e,key->new PassiveFlight(new ScoutNavigation(true),new ScoutFlight(MechanicalBee.flightPoint(e.position()))));
            state.flight.position=MechanicalBee.flightPoint(e.position());state.flight.stage=returning?ScoutFlight.Stage.RETURNING:ScoutFlight.Stage.OUTBOUND;
            var terrain=new ScoutCollision(level,e.blockPosition(),List.of(e.position()),e.getBbWidth()/2+.025,e.getBbHeight(),e.getBbWidth()/2);
            double speed=returning?Math.min(FlightTravel.speed(e),delta.length()*.35):.22;var before=e.position();
            state.navigation.approach(state.flight,MechanicalBee.flightPoint(destination),speed,level.getGameTime(),terrain);
            e.move(MoverType.SELF,new Vec3(state.flight.position.x(),state.flight.position.y(),state.flight.position.z()).subtract(before));FlightTravel.faceTravel(e,e.position().subtract(before));
        }return true;
    }
    private static void scan(ReconBat bat){
        if(!(bat.level() instanceof ServerLevel level))return;
        var config=CombatRules.config;long now=level.getGameTime();
        if(Math.floorMod(now+bat.getId(),config.scanTicks())!=0)return;
        var link=link(bat);if(!link.hasUUID("Owner"))return;UUID owner=link.getUUID("Owner");
        var origin=bat.getEyePosition();double range=config.scoutVision();
        var marks=scoutMarks.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(owner,k->new LinkedHashMap<>());
        marks.entrySet().removeIf(e->e.getValue().expires()<=now);
        int color=Math.floorMod(link.getUUID("Member").hashCode(),8);
        int checked=0,count=0;
        for(var target:level.getEntitiesOfClass(LivingEntity.class,bat.getBoundingBox().inflate(range),e->CombatService.enemy(e,owner,level))){
            if(++checked>config.targetsPerTask()*4)break;
            if(target.distanceToSqr(origin)>range*range||!CombatService.loadedRay(level,origin,target.getEyePosition())||!bat.hasLineOfSight(target))continue;
            if(marks.size()<256||marks.containsKey(target.getUUID())){
                var prior=marks.get(target.getUUID());marks.put(target.getUUID(),new ScoutMark(now+config.targetTtlTicks(),prior==null?color:prior.color()));
            }
            if(++count>=config.targetsPerTask())break;
        }
    }
    public static void appendScoutMarks(ServerLevel level,ServerPlayer player,List<TargetMarksPayload.Mark> marks){
        var world=scoutMarks.get(level);if(world==null)return;
        var seen=world.get(player.getUUID());if(seen==null)return;
        long now=level.getGameTime();seen.entrySet().removeIf(e->e.getValue().expires()<=now);
        if(seen.isEmpty()){world.remove(player.getUUID());return;}
        var existing=new HashSet<Integer>();for(var mark:marks)existing.add(mark.entity());
        for(var mark:seen.entrySet())if(marks.size()<4096&&level.getEntity(mark.getKey()) instanceof LivingEntity e&&e.isAlive()&&existing.add(e.getId()))marks.add(new TargetMarksPayload.Mark(e.getId(),mark.getValue().color()));
    }
    public static boolean supply(ItemStack s){return s.is(BionicTechMod.REPAIR_KIT.get())||s.is(BionicTechMod.REDSTONE_ENERGY_CELL.get())||s.is(BionicTechMod.UNCHARGED_REDSTONE_ENERGY_CELL.get())||BeeAmmo.rule(s)!=null||net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(s)!=null;}
    private static final int AMMO_PER_SECOND=16;
    public record ServiceResult(boolean repaired,boolean unloaded,boolean changed,List<EntityType<?>> fullyRepaired){}
    public static ServiceResult service(ToolboxData d,ServerLevel l){return service(d,l,true);}
    static ServiceResult service(ToolboxData d,ServerLevel l,boolean upkeep){
        boolean repaired=false,unloaded=false;var fullyRepaired=new ArrayList<EntityType<?>>();
        int membersBefore=d.members().size();boolean hadId=d.tag.hasUUID("Id");
        FieldRecoveryData.get(l).reconcile(d);
        boolean updatedBox=membersBefore!=d.members().size()||!hadId;
        var supplies=new ItemStack[12];boolean ammo=false;
        for(int i=0;i<supplies.length;i++){var stack=supplies[i]=d.supply(i);ammo|=stack.is(BionicTechMod.REDSTONE_ENERGY_CELL.get())||BeeAmmo.rule(stack)!=null||net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(stack)!=null;}
        for(var n:d.members()){var m=(CompoundTag)n;if(m.hasUUID("Out"))continue;var item=d.stack(m);
            if(!upkeep&&(!ammo||item.is(BionicTechMod.MECHANICAL_ALLAY.get())||item.is(BionicTechMod.RECON_BAT_ITEM.get())))continue;
            if(!(create(item,l) instanceof LivingEntity e))continue;
            boolean changed=false;for(int i=0;upkeep&&i<12;i++){var s=d.supply(i);if(s.isEmpty())continue;
                if(s.is(BionicTechMod.REPAIR_KIT.get())&&s.getDamageValue()<s.getMaxDamage()&&e.getHealth()<e.getMaxHealth()){
                    float before=e.getHealth();e.heal(1);if(e.getHealth()>before){s.hurtAndBreak(1,l,null,itemType->{});d.supply(i,s);changed=repaired=true;if(e.getHealth()>=e.getMaxHealth())fullyRepaired.add(e.getType());}break;}}
            if(upkeep&&e instanceof MechanicalAllay allay&&unload(d,allay)){
                changed=unloaded=true;
                for(int i=0;i<supplies.length;i++)supplies[i]=d.supply(i);
                ammo=true;
            }
            if(e instanceof MechanicalBee b){
                if(upkeep&&b.hasGuardianEmpties()){
                    var dest=new net.minecraft.world.SimpleContainer(12);for(int i=0;i<12;i++)dest.setItem(i,d.supply(i));b.returnGuardianEmpties(dest);
                    for(int i=0;i<12;i++)if(!ItemStack.matches(dest.getItem(i),d.supply(i))){supplies[i]=dest.getItem(i);d.supply(i,supplies[i]);changed=true;}
                }
                int remaining=AMMO_PER_SECOND;
                for(int i=0;ammo&&i<supplies.length&&remaining>0;i++){
                    var stack=supplies[i];if(stack.isEmpty()||!b.acceptsSupply(stack))continue;
                    int amount=Math.min(Math.min(remaining,stack.getCount()),b.ammoRoom(stack));if(amount<=0)continue;
                    int moved=amount-b.cargo.addItem(stack.copyWithCount(amount)).getCount();
                    if(moved>0){stack.shrink(moved);d.supply(i,stack);remaining-=moved;changed=true;}
                }
                String issue=supplyIssue(b);
                if(issue.equals("fluid"))issue="fluid_port";
                if(!issue.equals(m.getString("SupplyIssue"))){if(issue.isEmpty())m.remove("SupplyIssue");else m.putString("SupplyIssue",issue);updatedBox=true;}
            }
            String previousIssue=m.getString("DeployIssue");
            if(!previousIssue.isEmpty()){
                var current=readiness(e);
                if(current==null&&Set.of("damaged","components","supplies","service").contains(previousIssue)){m.remove("DeployIssue");updatedBox=true;}
                else if(current!=null&&Set.of("damaged","components","supplies","service").contains(previousIssue)&&!previousIssue.equals(current.name().toLowerCase(Locale.ROOT))){deployIssue(m,current);updatedBox=true;}
            }
            if(changed){snapshotInto(d,m,e);var updated=d.stack(m);var tag=itemData(updated);tag.putBoolean("EmergencyReturn",itemData(item).getBoolean("EmergencyReturn")&&!FlightNotice.canSortie(e));updated.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));m.put("Stack",updated.save(l.registryAccess()));updatedBox=true;}e.discard();
        }
        return new ServiceResult(repaired,unloaded,updatedBox,List.copyOf(fullyRepaired));
    }
}
