package net.jucent.createbattlecreatures.combat;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import java.util.*;
public final class ReconStationEntity extends BlockEntity {
    @Override public void onLoad(){super.onLoad();NetworkMembers.loaded(this);}
    public boolean recovering;
    public final ScoutMapData scoutMap=new ScoutMapData();
    public void prepareRecovery(){if(level instanceof ServerLevel sl){var data=BattleData.get(sl);for(var task:java.util.List.copyOf(data.ledger.tasks.values()))if(task.station.equals(id)&&task.open())data.ledger.cancel(task.id);for(int i=0;i<4;i++)if(occupancy[i]>=0){if(scoutIds[i]!=null)data.ledger.releaseScout(scoutIds[i]);service[i].end();discardVisual(i);flights[i]=new ScoutFlight(bay(i));returnAt[i]=-1;}data.setDirty();}setChanged();}
    public void restoreAtNewPosition(){scoutMap.clear();if(level instanceof ServerLevel sl){var existing=CombatService.station(sl,id);if(existing!=null&&existing!=this)id=UUID.randomUUID();}for(int i=0;i<4;i++)getPersistentData().remove(deliveryKey(i));for(int i=0;i<4;i++)if(occupancy[i]>=0){service[i].end();discardVisual(i);flights[i]=new ScoutFlight(bay(i));scoutIds[i]=UUID.randomUUID();returnAt[i]=-1;}setChanged();}
    public final AlarmLink[] alarms={new AlarmLink(this),new AlarmLink(this),new AlarmLink(this),new AlarmLink(this)}; public final AlarmLink alarm=alarms[0];
    @Override public void setRemoved(){for(var link:alarms)link.remove();super.setRemoved();}
    public UUID id=UUID.randomUUID(),owner;
    public ItemStack bioFilter=ItemStack.EMPTY;
    private ItemStack cachedFilter;
    private BioFilterRules cachedRules;
    public BioFilterRules filterRules(){
        if(bioFilter.isEmpty())return null;
        if(cachedFilter!=bioFilter){cachedFilter=bioFilter;cachedRules=BioFilterRules.read(bioFilter);}
        return cachedRules;
    }
    private final int[] scanCandidates=new int[4],scanVisible=new int[4];
    public int requestedMode=1;
    public boolean enabled=true;
    public final ScoutSettings[] settings={new ScoutSettings(),new ScoutSettings(),new ScoutSettings(),new ScoutSettings()};
    public String address="Defense Area";
    public long scoutCoverageUntil;
    public int displayDocked,displayAlarm,displayActive;
    public boolean displayDoor;
    public int displayDoorMask;
    private final long[] doorUntil=new long[4];
    private void pulseDoor(int bay){doorUntil[bay]=level.getGameTime()+net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks();}
    private void updateDoors(){int mask=0;for(int i=0;i<4;i++)if(doorUntil[i]>level.getGameTime())mask|=1<<i;if(mask!=displayDoorMask){if(displayDoorMask==0&&mask!=0)level.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_OPEN,net.minecraft.sounds.SoundSource.BLOCKS);if(displayDoorMask!=0&&mask==0)level.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_CLOSE,net.minecraft.sounds.SoundSource.BLOCKS);displayDoorMask=mask;displayDoor=mask!=0;level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}}
    private void syncDisplay(int alarm){int docked=0,active=0;for(int i=0;i<4;i++)if(occupancy[i]>=0){if(flying(i)||returnAt[i]>0)active++;else docked++;}if(docked!=displayDocked||active!=displayActive||alarm!=displayAlarm){displayDocked=docked;displayActive=active;displayAlarm=alarm;level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){var t=new CompoundTag();t.putString("Address",address);t.putUUID("Station",id);t.putInt("Docked",displayDocked);t.putInt("Active",displayActive);t.putInt("Alarm",displayAlarm);t.putInt("Doors",displayDoorMask);if(!bioFilter.isEmpty())t.put("BioFilter",bioFilter.save(r));return t;}
    @Override public void handleUpdateTag(CompoundTag t,HolderLookup.Provider r){if(t.contains("Address"))address=t.getString("Address");if(t.hasUUID("Station"))id=t.getUUID("Station");displayDocked=t.getInt("Docked");displayActive=t.getInt("Active");displayAlarm=t.getInt("Alarm");displayDoorMask=t.getInt("Doors");displayDoor=displayDoorMask!=0;bioFilter=t.contains("BioFilter")?ItemStack.parseOptional(r,t.getCompound("BioFilter")):ItemStack.EMPTY;}
    @Override public void onDataPacket(net.minecraft.network.Connection c,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider r){handleUpdateTag(packet.getTag(),r);}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    private final int[] occupancy={-1,-1,-1,-1};
    public boolean hasScout(int slot){return slot>=0&&slot<occupancy.length&&occupancy[slot]>=0;}
    private final int[] health={800,800,800,800};
    private final boolean[] disabled=new boolean[4];
    public boolean scoutDisabled(int slot){return slot>=0&&slot<4&&disabled[slot];}
    public void disableScout(int slot){if(slot<0||slot>=4||occupancy[slot]<0)return;health[slot]=100;disabled[slot]=true;cancelScoutTasks(slot);var f=flight(slot);f.returnTo(above(slot),bay(slot),CombatRules.config.approachTicks());setChanged();}
    private final Map<UUID,Long> targetCooldowns=new HashMap<>();
    public float scoutHealth(int slot){return health[slot]/100f;}
    public void scoutHealth(int slot,float value){health[slot]=Math.max(0,Math.min(800,Math.round(value*100)));setChanged();}
    private final long[] returnAt=new long[4];
    private final UUID[] visuals=new UUID[4],scoutIds=new UUID[4];
    private final ScoutFlight[] flights=new ScoutFlight[4];
    private final ScoutNavigation[] navigation=new ScoutNavigation[4];
    private ScoutCollision flightSpace;
    private long frameTick=Long.MIN_VALUE;
    private net.jucent.createbattlecreatures.compat.MovingStructures.Frame frame;
    private double portSpeed;
    public net.jucent.createbattlecreatures.compat.MovingStructures.Frame portFrame(){
        long now=level.getGameTime();if(frame==null||frameTick!=now){var next=net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,worldPosition);portSpeed=frame==null?0:next.center().distanceTo(frame.center())/Math.max(1,now-frameTick);frame=next;frameTick=now;}return frame;
    }
    private final boolean[] dockBlocked=new boolean[4];
    public String dockingState(int slot){
        if(!hasScout(slot))return "";var f=flight(slot);
        if(f.virtualReturning)return "bat_virtual_return";
        if(f.stage==ScoutFlight.Stage.TAKEOFF)return dockBlocked[slot]?"bat_exit_blocked":"";
        if(f.stage!=ScoutFlight.Stage.RETURNING&&f.stage!=ScoutFlight.Stage.LANDING)return "";
        if(dockBlocked[slot])return "bat_dock_blocked";
        if(f.stage==ScoutFlight.Stage.LANDING)return "bat_landing";
        return portFrame().ship()!=null&&portSpeed>=CombatRules.config.travelBlocksPerTick()&&f.position.distance(above(slot))>8?"bat_catching_up":"bat_returning";
    }
    public org.joml.Quaternionf dockingRotation(int slot){
        var f=flight(slot);if(f.stage!=ScoutFlight.Stage.TAKEOFF&&f.stage!=ScoutFlight.Stage.LANDING)return null;
        if(f.dockTravel==0){var visual=visuals[slot]==null?null:((ServerLevel)level).getEntity(visuals[slot]);f.dockYaw=f.stage==ScoutFlight.Stage.TAKEOFF?(float)Math.toDegrees(portFrame().heading()):visual==null?0:visual.getYRot();}
        return f.dockPose==null?net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(portFrame().rotation().rotateY((float)Math.PI),f.dockYaw,f.dockingAlignment()):new org.joml.Quaternionf(f.dockPose);
    }
    public float dockingYaw(int slot){return flight(slot).dockYaw;}
    public net.minecraft.world.phys.Vec3 worldCenter(){return portFrame().center();}
    public net.minecraft.world.phys.Vec3 patrolCenter(int slot){var r=settings[slot];var p=worldCenter();if(r.fixed&&!r.anchored){r.anchor(p.x,p.y,p.z);setChanged();}return r.fixed?new net.minecraft.world.phys.Vec3(r.anchorX,r.anchorY,r.anchorZ):p;}
    private net.minecraft.world.phys.Vec3 routePoint(int slot,double x,double z){return settings[slot].fixed?patrolCenter(slot).add(x,0,z):portFrame().route(x,z);}
    public void patrolChanged(int slot){cancelScoutTasks(slot);navigation[slot]=null;patrolAreas[slot]=null;settings[slot].cursor=0;if(flights[slot]!=null&&flights[slot].scanning())flights[slot].stage=ScoutFlight.Stage.OUTBOUND;}
    public CompoundTag patrolView(int slot){
        var t=settings[slot].patrolData();var p=patrolCenter(slot);t.putDouble("CenterX",p.x);t.putDouble("CenterY",p.y);t.putDouble("CenterZ",p.z);t.putDouble("Heading",settings[slot].fixed?0:portFrame().heading());return t;
    }
    private long areaTick=Long.MIN_VALUE;
    private final ScoutPatrol.Area[] patrolAreas=new ScoutPatrol.Area[4];
    private ScoutPatrol.Area patrolArea(int slot){
        long now=level.getGameTime();if(areaTick!=now){Arrays.fill(patrolAreas,null);areaTick=now;}
        if(patrolAreas[slot]==null){
            var c=CombatRules.config;var points=new ArrayList<ScoutFlight.Point>();var center=patrolCenter(slot);double x=center.x,z=center.z;
            var circle=new ScoutNavigation.Boundary(flightSpace(),x,z,c.scoutPatrolRadius(),null);
            if(settings[slot].activeRoute().isEmpty())for(int i=0;i<ScoutPatrol.STEPS;i++){
                var p=ScoutPatrol.point(0,0,0,slot,i,c.scoutVision(),c.scoutPatrolRadius());var w=routePoint(slot,p.x(),p.z());points.add(new ScoutFlight.Point(w.x,0,w.z));
            }else for(var p:settings[slot].activeRoute()){var w=routePoint(slot,p.x(),p.z());points.add(circle.clamp(new ScoutFlight.Point(w.x,0,w.z)));}
            patrolAreas[slot]=new ScoutPatrol.Area(points,c.scoutVision());
        }
        return patrolAreas[slot];
    }
    public boolean inScoutArea(int slot,double x,double z){
        if(slot<0||slot>=4)return false;var center=patrolCenter(slot);double dx=x-center.x,dz=z-center.z;
        return slot>=0&&slot<4&&dx*dx+dz*dz<=Math.pow(CombatRules.config.scoutPatrolRadius(),2)&&patrolArea(slot).contains(x,z);
    }
    private ScoutCollision flightSpace(){if(flightSpace==null)flightSpace=new ScoutCollision((ServerLevel)level,worldPosition,java.util.stream.IntStream.range(0,4).filter(this::hasScout).mapToObj(this::scoutPosition).toList());return flightSpace;}
    private boolean moveScout(int slot,ScoutFlight.Point destination,double speed){
        if(navigation[slot]==null)navigation[slot]=new ScoutNavigation();
        var f=flight(slot);var area=f.stage==ScoutFlight.Stage.PATROL||f.stage==ScoutFlight.Stage.TRACKING?patrolArea(slot):null;
        var center=patrolCenter(slot);

        var space=new ScoutNavigation.Boundary(flightSpace(),center.x,center.z,area==null?Double.MAX_VALUE:CombatRules.config.scoutPatrolRadius(),area);
        destination=space.clamp(destination);
        if(area!=null&&!area.contains(f.position.x(),f.position.z()))destination=space.clamp(f.position);
        return navigation[slot].approach(f,destination,speed,level.getGameTime(),space);
    }
    private boolean advanceScout(int slot){
        var f=flight(slot);var frame=portFrame();if(!frame.valid())return false;
        if(f.dockTravel>0&&!Objects.equals(f.dockShip,frame.ship())){f.stage=ScoutFlight.Stage.RETURNING;f.dockTravel=0;return false;}
        if(f.dockTravel==0){
            f.dockOrigin=point(frame.local(vector(f.position)));f.dockShip=frame.ship();f.dockTravel=CombatRules.config.approachTicks();f.dockPose=null;
            f.dockAlign=net.jucent.createbattlecreatures.assembly.DockingAnimation.alignmentTicks(frame.rotation());
            var visual=visuals[slot]==null?null:((ServerLevel)level).getEntity(visuals[slot]);
            f.dockYaw=f.stage==ScoutFlight.Stage.TAKEOFF?(float)Math.toDegrees(frame.heading()):visual==null?0:visual.getYRot();
            f.duration=net.jucent.createbattlecreatures.assembly.DockingAnimation.total(f.dockTravel,f.dockAlign);f.elapsed=0;
        }
        var target=f.stage==ScoutFlight.Stage.LANDING?bay(slot):above(slot);
        if(f.stage==ScoutFlight.Stage.TAKEOFF)f.dockYaw=(float)Math.toDegrees(frame.heading());
        if(f.dockPose==null)f.elapsed=net.jucent.createbattlecreatures.assembly.DockingAnimation.elapsedAt(vector(f.dockOrigin),frame.local(vector(target)),frame.local(vector(f.position)),f.dockTravel,f.dockAlign);
        double t=net.jucent.createbattlecreatures.assembly.DockingAnimation.travel(f.stage==ScoutFlight.Stage.TAKEOFF,f.elapsed+1,f.dockTravel,f.dockAlign);
        var next=point(frame.transition(vector(f.dockOrigin),frame.local(vector(target)),t));
        var rotation=frame.rotation().rotateY((float)Math.PI);
        var before=f.dockPose==null?net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(rotation,f.dockYaw,f.dockingAlignment()):f.dockPose;
        float fold=f.dockingFold();f.elapsed++;float nextFold=f.dockingFold();
        var after=net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(rotation,f.dockYaw,f.dockingAlignment());f.elapsed--;
        if(!flightSpace().clearAnimation(f.position,next,before,after,fold,nextFold)){dockBlocked[slot]=true;return false;}
        dockBlocked[slot]=false;f.dockPose=after;f.position=next;f.to=target;f.elapsed=Math.min(f.duration,f.elapsed+1);return f.elapsed>=f.duration;
    }
    private boolean scoutLoaded(ServerLevel sl,ScoutFlight.Point at){return sl.isPositionEntityTicking(BlockPos.containing(vector(at)));}
    private boolean recoverUnloadedScout(ServerLevel sl,int slot){
        var f=flight(slot);
        if(f.stage==ScoutFlight.Stage.DOCKED)return false;
        if(!f.virtualReturning&&portFrame().ship()==null)return false;
        if(!f.virtualReturning&&!scoutLoaded(sl,f.position)){
            cancelScoutTasks(slot);service[slot].end();discardVisual(slot);
            if(portFrame().ship()!=null)settings[slot].resumeEscort();
            f.virtualReturning=true;f.stage=ScoutFlight.Stage.RETURNING;f.dockOrigin=null;f.dockTravel=0;
            navigation[slot]=null;patrolAreas[slot]=null;returnAt[slot]=0;setChanged();
        }
        if(!f.virtualReturning)return false;
        f.stage=ScoutFlight.Stage.RETURNING;

        var target=above(slot);double speed=CombatRules.config.travelBlocksPerTick();
        double distance=f.position.distance(target);var next=distance<=speed?target:f.position.lerp(target,speed/distance);
        if(scoutLoaded(sl,f.position)&&flightSpace().clear(f.position,f.position)){
            f.virtualReturning=false;navigation[slot]=null;setChanged();return false;
        }
        if(scoutLoaded(sl,next)){
            if(!flightSpace().clear(next,next))return true;
            f.position=next;f.virtualReturning=false;navigation[slot]=null;setChanged();return false;
        }
        f.position=next;
        if(sl.getGameTime()%CombatRules.config.updateTicks()==0)setChanged();
        return true;
    }
    private final net.jucent.createbattlecreatures.assembly.MaintenanceSession[] service={new net.jucent.createbattlecreatures.assembly.MaintenanceSession(),new net.jucent.createbattlecreatures.assembly.MaintenanceSession(),new net.jucent.createbattlecreatures.assembly.MaintenanceSession(),new net.jucent.createbattlecreatures.assembly.MaintenanceSession()};
    public boolean servicing(int slot){return slot>=0&&slot<4&&service[slot].pending();}
    public boolean ownsVisual(ReconBat bat){return bat.slot>=0&&bat.slot<4&&occupancy[bat.slot]>=0&&Objects.equals(scoutIds[bat.slot],bat.scoutId)&&Objects.equals(visuals[bat.slot],bat.getUUID());}
    private void discardVisual(int slot){if(level instanceof ServerLevel server&&visuals[slot]!=null){var entity=server.getEntity(visuals[slot]);if(entity instanceof ReconBat)entity.discard();}visuals[slot]=null;}
    public InteractionResult maintenance(Player player){
        claim(player);if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID()))return InteractionResult.FAIL;
        if(!(level instanceof ServerLevel server))return InteractionResult.SUCCESS;
        int slot=ScoutMaintenance.nextBay(i->scoutDocked(i)&&!service[i].pending());
        if(slot<0){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.no_parked_machine"),true);return InteractionResult.CONSUME;}
        var bat=BionicTechMod.RECON_BAT_TYPE.get().create(server);if(bat==null)return InteractionResult.FAIL;
        var end=above(slot);bat.setPos(vector(end));
        if(!server.noCollision(bat)){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.exit_blocked"),true);return InteractionResult.CONSUME;}
        bat.stationPos=worldPosition;bat.slot=slot;bat.scoutId=scoutIds[slot];bat.setHealth(scoutHealth(slot));bat.setPos(vector(bay(slot)));
        if(!server.addFreshEntity(bat))return InteractionResult.FAIL;
        discardVisual(slot);visuals[slot]=bat.getUUID();cancelScoutTasks(slot);
        service[slot].begin(server.getGameTime(),net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks());
        flight(slot).transition(ScoutFlight.Stage.TAKEOFF,end,CombatRules.config.approachTicks());returnAt[slot]=0;pulseDoor(slot);setChanged();
        player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.maintenance",net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks()/20),true);return InteractionResult.CONSUME;
    }
    private final Map<UUID,Long> coverage=new HashMap<>();
    private ScoutFlight.Point bay(int slot){return point(portFrame().world(new net.minecraft.world.phys.Vec3(worldPosition.getX()+(slot%2==0?4.5:11.5)/16,worldPosition.getY()+.8,worldPosition.getZ()+(slot<2?4.5:11.5)/16)));}
    private static ScoutFlight.Point point(net.minecraft.world.phys.Vec3 p){return new ScoutFlight.Point(p.x,p.y,p.z);}
    private ScoutFlight flight(int slot){if(flights[slot]==null)flights[slot]=new ScoutFlight(bay(slot));if(scoutIds[slot]==null)scoutIds[slot]=UUID.randomUUID();return flights[slot];}
    private ScoutFlight.Point above(int slot){return point(portFrame().world(new net.minecraft.world.phys.Vec3(worldPosition.getX()+(slot%2==0?4.5:11.5)/16,worldPosition.getY()+2.5,worldPosition.getZ()+(slot<2?4.5:11.5)/16)));}
    private ScoutFlight.Point patrol(int slot){
        var rule=settings[slot];var route=rule.activeRoute();double x,z;int count;
        if(!route.isEmpty()){var p=route.get(Math.floorMod(rule.cursor,route.size()));x=p.x();z=p.z();count=route.size();}
        else{var p=ScoutPatrol.point(0,0,0,slot,rule.cursor,CombatRules.config.scoutVision(),CombatRules.config.scoutPatrolRadius());x=p.x();z=p.z();count=ScoutPatrol.STEPS;}
        double length=Math.hypot(x,z),limit=CombatRules.config.scoutPatrolRadius();if(length>limit){x*=limit/length;z*=limit/length;}
        var world=routePoint(slot,x,z);double y=patrolCenter(slot).y-.5+CombatRules.config.scoutAltitude();
        if(level instanceof ServerLevel sl){var chunk=sl.getChunkSource().getChunkNow(((int)Math.floor(world.x))>>4,((int)Math.floor(world.z))>>4);if(chunk!=null)y=Math.max(y,chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,((int)Math.floor(world.x))&15,((int)Math.floor(world.z))&15)+CombatRules.config.scoutAltitude());}
        var destination=new ScoutFlight.Point(world.x,y,world.z);if(flight(slot).position.distance(destination)<=CombatRules.config.travelBlocksPerTick())rule.cursor=(rule.cursor+1)%count;return destination;
    }
    private static net.minecraft.world.phys.Vec3 vector(ScoutFlight.Point p){return new net.minecraft.world.phys.Vec3(p.x(),p.y(),p.z());}
    public int countScouts(){int n=0;for(int value:occupancy)if(value>=0)n++;return n;}
    public java.util.List<ItemStack> jadeContents(){
        var contents=new java.util.ArrayList<ItemStack>();
        for(int i=0;i<4;i++)if(occupancy[i]>=0&&(flights[i]==null||flights[i].stage==ScoutFlight.Stage.DOCKED))
            contents.add(new ItemStack(BionicTechMod.RECON_BAT_ITEM.get()));
        return contents;
    }
    public boolean covers(UUID task,long now){return coverage.getOrDefault(task,Long.MIN_VALUE)>=now;}
    public boolean addScout(Player player,ItemStack item){
        if(!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID()))return false;
        int slot=freeDeliveryBay();if(slot<0)return false;putScout(slot,item);return true;
    }
    boolean deliveryReserved(int slot){return getPersistentData().hasUUID(deliveryKey(slot));}
    private String deliveryKey(int slot){return "IncomingScout"+slot;}
    public int freeDeliveryBay(){
        for(int slot=0;slot<CombatRules.config.scoutCount();slot++)if(occupancy[slot]<0&&!getPersistentData().hasUUID(deliveryKey(slot)))return slot;
        return -1;
    }
    public int reserveDelivery(UUID id){int slot=freeDeliveryBay();if(slot>=0){getPersistentData().putUUID(deliveryKey(slot),id);setChanged();}return slot;}
    public boolean holdsDelivery(int slot,UUID id){return slot>=0&&slot<CombatRules.config.scoutCount()&&occupancy[slot]<0&&getPersistentData().hasUUID(deliveryKey(slot))&&id.equals(getPersistentData().getUUID(deliveryKey(slot)));}
    public void releaseDelivery(int slot,UUID id){if(slot>=0&&slot<4&&getPersistentData().hasUUID(deliveryKey(slot))&&id.equals(getPersistentData().getUUID(deliveryKey(slot)))){getPersistentData().remove(deliveryKey(slot));setChanged();}}
    public boolean finishDelivery(int slot,UUID id,ItemStack item){if(!holdsDelivery(slot,id))return false;releaseDelivery(slot,id);putScout(slot,item);return true;}
    public boolean scoutDocked(int slot){return slot>=0&&slot<4&&occupancy[slot]>=0&&flight(slot).stage==ScoutFlight.Stage.DOCKED;}
    public ItemStack scoutItem(int slot){
        if(slot<0||slot>=4||occupancy[slot]<0)return ItemStack.EMPTY;
        var item=new ItemStack(BionicTechMod.RECON_BAT_ITEM.get());
        var tag=new CompoundTag();tag.putInt("Health",health[slot]);tag.putBoolean("EmergencyReturn",disabled[slot]);tag.put("ScoutSettings",settings[slot].save());
        item.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));return item;
    }
    public void putScout(int slot,ItemStack item){
        if(slot<0||slot>=CombatRules.config.scoutCount()||getPersistentData().hasUUID(deliveryKey(slot))||!item.is(BionicTechMod.RECON_BAT_ITEM.get()))return;
        if(occupancy[slot]>=0)loseScout(slot);
        var tag=item.getOrDefault(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        occupancy[slot]=1;disabled[slot]=tag.getBoolean("EmergencyReturn");health[slot]=tag.contains("Health")?Math.max(100,Math.min(800,tag.getInt("Health"))):800;
        settings[slot]=new ScoutSettings();if(tag.contains("ScoutSettings"))settings[slot].load(tag.getCompound("ScoutSettings"));
        service[slot].end();settings[slot].taskDeadline=0;settings[slot].cooldownUntil=0;flights[slot]=new ScoutFlight(bay(slot));scoutIds[slot]=UUID.randomUUID();returnAt[slot]=-1;enabled=true;setChanged();
    }
    public void recallScout(int slot){
        if(slot<0||slot>=4)return;settings[slot].priority=0;
        cancelScoutTasks(slot);
        if(occupancy[slot]>=0){var f=flight(slot);f.returnTo(above(slot),bay(slot),CombatRules.config.approachTicks());}
        setChanged();
    }
    private void cancelScoutTasks(int slot){
        if(level instanceof ServerLevel server&&scoutIds[slot]!=null){
            var data=BattleData.get(server);
            for(UUID task:data.ledger.cancelScout(id,scoutIds[slot]))coverage.remove(task);
            data.setDirty();CombatService.syncMarks(server,data);
        }
        settings[slot].taskDeadline=0;
        if(flights[slot]!=null)flights[slot].task=null;
    }
    public void resumeEscortAfterUnload(){
        coverage.clear();
        for(int slot=0;slot<4;slot++){
            settings[slot].resumeEscort();
            navigation[slot]=null;patrolAreas[slot]=null;
            if(flights[slot]!=null){flights[slot].task=null;if(flights[slot].scanning())flights[slot].stage=ScoutFlight.Stage.OUTBOUND;}
        }
        setChanged();
    }
    public boolean flying(int slot){return slot>=0&&slot<4&&occupancy[slot]>=0&&flight(slot).visible();}
    public float wingAmount(int slot){var f=flight(slot);return switch(f.stage){case DOCKED->0;case TAKEOFF,LANDING->1-f.dockingFold();default->1;};}
    public boolean hasObservers(int slot){return level instanceof ServerLevel server&&net.jucent.createbattlecreatures.bee.FlightVisibility.observed(server,scoutPosition(slot),BionicTechMod.RECON_BAT_TYPE.get());}
    public net.minecraft.world.phys.Vec3 scoutPosition(int slot){return vector(flight(slot).position);}
    public void loseScout(int slot){if(slot<0||slot>=4)return;if(level instanceof ServerLevel sl&&scoutIds[slot]!=null){var data=BattleData.get(sl);for(var task:data.ledger.tasks.values())if(Objects.equals(task.scout,scoutIds[slot])&&task.open())data.ledger.cancel(task.id);data.setDirty();}service[slot].end();discardVisual(slot);occupancy[slot]=-1;returnAt[slot]=0;flights[slot]=null;scoutIds[slot]=null;setChanged();}
    public ItemStack takeScout(int slot){ItemStack item=scoutItem(slot);if(!item.isEmpty())loseScout(slot);return item;}
    public void dropScouts(){if(level==null||level.isClientSide)return;if(!bioFilter.isEmpty()){net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,bioFilter);bioFilter=ItemStack.EMPTY;}for(int i=0;i<4;i++){var item=takeScout(i);if(!item.isEmpty())net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,item);}}
    private void expireTask(ServerLevel level,int slot){
        var flight=flight(slot);
        var data=BattleData.get(level);
        var task=data.ledger.tasks.get(flight.task);
        var rule=settings[slot];
        if(task==null||!task.open()){rule.taskDeadline=0;return;}
        if(rule.once){rule.taskDeadline=0;return;}
        if(rule.taskDeadline==0)rule.taskDeadline=level.getGameTime()+rule.promiseTicks;
        if(level.getGameTime()<rule.taskDeadline)return;
        for(UUID target:task.targets.keySet())targetCooldowns.put(target,level.getGameTime()+CombatRules.config.taskCooldownTicks());
        data.ledger.cancel(task.id);
        rule.cooldownUntil=level.getGameTime()+CombatRules.config.taskCooldownTicks();
        rule.taskDeadline=0;
        flight.task=null;
        if(flight.scanning())flight.stage=ScoutFlight.Stage.PATROL;
        data.setDirty();setChanged();
    }
    private void followTask(ServerLevel sl,int slot){var f=flight(slot);var ledger=BattleData.get(sl).ledger;var task=ledger.tasks.get(f.task);if(task!=null&&(!task.open()||!scoutIds[slot].equals(task.scout))){f.task=null;task=null;}

        if(task!=null&&task.targets.isEmpty()){cancelScoutTasks(slot);task=null;}
        if(task==null){f.stage=ScoutFlight.Stage.PATROL;moveScout(slot,patrol(slot),CombatRules.config.travelBlocksPerTick());return;}
        f.stage=ScoutFlight.Stage.TRACKING;double phase=sl.getGameTime()/(double)(CombatRules.config.scanTicks()*4)+slot;double r=CombatRules.config.scoutOrbitRadius();double x=task.anchor.x()+Math.cos(phase)*r,z=task.anchor.z()+Math.sin(phase)*r;var center=patrolCenter(slot);double dx=x-center.x,dz=z-center.z,length=Math.sqrt(dx*dx+dz*dz),limit=CombatRules.config.scoutPatrolRadius();if(length>limit){x=center.x+dx/length*limit;z=center.z+dz/length*limit;}double trackingY=patrolCenter(slot).y-.5+CombatRules.config.scoutAltitude();var chunk=sl.getChunkSource().getChunkNow(((int)Math.floor(x))>>4,((int)Math.floor(z))>>4);if(chunk!=null)trackingY=Math.max(trackingY,chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,((int)Math.floor(x))&15,((int)Math.floor(z))&15)+CombatRules.config.scoutAltitude());moveScout(slot,new ScoutFlight.Point(x,trackingY,z),CombatRules.config.travelBlocksPerTick());
    }
    static net.minecraft.world.level.ClipContext scanRay(net.minecraft.world.phys.Vec3 from,net.minecraft.world.phys.Vec3 to){

        return new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty());
    }
    private void scan(ServerLevel sl,int slot){if(sl.getGameTime()<settings[slot].cooldownUntil)return;var c=CombatRules.config;var f=flight(slot);var pos=vector(f.position);if(!sl.hasChunkAt(BlockPos.containing(pos)))return;var data=BattleData.get(sl);var task=data.ledger.tasks.get(f.task);if(task!=null&&task.open()&&scoutIds[slot].equals(task.scout))coverage.put(task.id,sl.getGameTime()+c.scanTicks()+c.updateTicks());var bounds=new net.minecraft.world.phys.AABB(pos,pos).inflate(c.scoutVision());int count=0;scanCandidates[slot]=0;scanVisible[slot]=0;
        for(var target:sl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,bounds,e->CombatService.enemy(e,owner,sl,filterRules()))){if(count++>=c.targetsPerTask())break;if(!sl.isPositionEntityTicking(target.blockPosition()))continue;scanCandidates[slot]++;if(sl.getGameTime()<targetCooldowns.getOrDefault(target.getUUID(),0L))continue;if(target.distanceToSqr(pos)>c.scoutVision()*c.scoutVision()||!inScoutArea(slot,target.getX(),target.getZ())||net.jucent.createbattlecreatures.compat.MovingStructures.world(target).distanceToSqr(patrolCenter(slot))>Math.pow(c.scoutPatrolRadius()+c.scoutVision(),2)||!CombatService.loadedRay(sl,pos,target.getEyePosition()))continue;var ray=sl.clip(scanRay(pos,target.getEyePosition()));if(ray.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)continue;scanVisible[slot]++;var found=data.ledger.observeByScout(id,id,sl.dimension().location().toString(),address+" / Bat "+(slot+1),scoutIds[slot],f.task,target.getUUID(),new BattleLedger.Position(target.getX(),target.getY(),target.getZ()),sl.getGameTime());if(found!=null&&scoutIds[slot].equals(found.scout)){f.task=found.id;f.stage=ScoutFlight.Stage.TRACKING;task=found;coverage.put(found.id,sl.getGameTime()+c.scanTicks()+c.updateTicks());}}
        if(task!=null&&scoutIds[slot].equals(task.scout)){double x=0,y=0,z=0;int n=0;for(var target:task.targets.values())if(sl.getGameTime()-target.seenAt<c.targetTtlTicks()){x+=target.position.x();y+=target.position.y();z+=target.position.z();n++;}if(n>0)task.anchor=new BattleLedger.Position(x/n,y/n,z/n);}data.setDirty();
    }
    private void scoutTick(ServerLevel sl){var c=CombatRules.config;long now=sl.getGameTime();flightSpace=null;if(!portFrame().valid())return;if(now%c.updateTicks()==0)targetCooldowns.entrySet().removeIf(e->e.getValue()<=now);
        for(int i=0;i<4;i++){dockBlocked[i]=false;if(occupancy[i]<0)continue;if((!enabled||settings[i].priority==0)&&flight(i).task!=null)cancelScoutTasks(i);expireTask(sl,i);var f=flight(i);var projected=net.jucent.createbattlecreatures.compat.MovingStructures.world(sl,vector(f.position));
            if(!projected.equals(vector(f.position))){f.position=point(projected);f.from=point(net.jucent.createbattlecreatures.compat.MovingStructures.world(sl,vector(f.from)));f.to=point(net.jucent.createbattlecreatures.compat.MovingStructures.world(sl,vector(f.to)));}
            if(recoverUnloadedScout(sl,i))continue;if(service[i].pending()){serviceTick(sl,i,now);syncVisual(sl,i);continue;}
            if(f.stage==ScoutFlight.Stage.DOCKED)f.position=bay(i);if((!enabled||settings[i].priority==0)&&f.stage!=ScoutFlight.Stage.DOCKED&&f.stage!=ScoutFlight.Stage.RETURNING&&f.stage!=ScoutFlight.Stage.LANDING){f.returnTo(above(i),bay(i),c.approachTicks());returnAt[i]=now+c.returnTicks();}
            if(f.stage==ScoutFlight.Stage.DOCKED){if(now%20==0&&health[i]<800){health[i]=Math.min(800,health[i]+Math.round((float)net.jucent.createbattlecreatures.bee.BeeRules.config.repairHealthPerSecond()*100));setChanged();}if(net.jucent.createbattlecreatures.field.FlightNotice.canSortie(health[i],800)&&disabled[i]){disabled[i]=false;setChanged();}if(enabled&&!disabled[i]&&net.jucent.createbattlecreatures.field.FlightNotice.canSortie(health[i],800)&&settings[i].priority>0){returnAt[i]=0;f.transition(ScoutFlight.Stage.TAKEOFF,above(i),c.approachTicks());pulseDoor(i);}}
            else if(f.stage==ScoutFlight.Stage.RETURNING){dockBlocked[i]=!flightSpace().clearDock(above(i),bay(i));if(!dockBlocked[i])f.returnTo(above(i),bay(i),c.approachTicks());if(f.stage==ScoutFlight.Stage.RETURNING&&moveScout(i,above(i),c.travelBlocksPerTick())&&flightSpace().clearDock(f.position,bay(i))){f.transition(ScoutFlight.Stage.LANDING,bay(i),c.approachTicks());pulseDoor(i);}}
            else if(f.stage==ScoutFlight.Stage.LANDING){pulseDoor(i);if(advanceScout(i)){f.stage=ScoutFlight.Stage.DOCKED;returnAt[i]=-1;}}
            else {if(f.stage==ScoutFlight.Stage.TAKEOFF){pulseDoor(i);if(advanceScout(i))f.stage=ScoutFlight.Stage.OUTBOUND;}
                else if(f.stage==ScoutFlight.Stage.OUTBOUND){if(moveScout(i,patrol(i),c.travelBlocksPerTick()))f.stage=ScoutFlight.Stage.PATROL;}
                else {followTask(sl,i);}}
            if(enabled&&(now+i*7)%c.scanTicks()==0&&f.scanning())scan(sl,i);
            syncVisual(sl,i);
        }
        if(now%c.updateTicks()==0){coverage.entrySet().removeIf(e->e.getValue()<now-c.targetTtlTicks());setChanged();}
    }
    private void serviceTick(ServerLevel sl,int slot,long now){
        var f=flight(slot);var c=CombatRules.config;
        service[slot].limit(now,net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks());
        if(ScoutMaintenance.tick(f,service[slot],now,above(slot),bay(slot),c.approachTicks(),c.travelBlocksPerTick(),()->advanceScout(slot),(destination,speed)->{boolean reached=moveScout(slot,destination,speed);dockBlocked[slot]=!flightSpace().clearDock(above(slot),bay(slot));return reached&&!dockBlocked[slot];}))pulseDoor(slot);
        if(f.stage==ScoutFlight.Stage.DOCKED)returnAt[slot]=-1;

    }
    private void syncVisual(ServerLevel sl,int slot){
        var f=flight(slot);
        if(f.virtualReturning)return;
        if(!hasObservers(slot)||!f.visible()||!sl.hasChunkAt(BlockPos.containing(vector(f.position))))return;
        if(visuals[slot]!=null&&sl.getEntity(visuals[slot])!=null)return;
        var bat=BionicTechMod.RECON_BAT_TYPE.get().create(sl);if(bat==null)return;
        bat.stationPos=worldPosition;bat.slot=slot;bat.scoutId=scoutIds[slot];bat.setHealth(scoutHealth(slot));bat.setPos(vector(f.position));
        if(sl.addFreshEntity(bat))visuals[slot]=bat.getUUID();
    }
    private ListTag saveFlights(){var list=new ListTag();for(int i=0;i<4;i++){if(occupancy[i]<0)continue;var f=flight(i);var tag=new CompoundTag();tag.putInt("Slot",i);service[i].save(tag);tag.putUUID("Scout",scoutIds[i]);tag.putString("Stage",f.stage.name());tag.putBoolean("VirtualReturn",f.virtualReturning);tag.putDouble("X",f.position.x());tag.putDouble("Y",f.position.y());tag.putDouble("Z",f.position.z());tag.putDouble("FromX",f.from.x());tag.putDouble("FromY",f.from.y());tag.putDouble("FromZ",f.from.z());tag.putDouble("ToX",f.to.x());tag.putDouble("ToY",f.to.y());tag.putDouble("ToZ",f.to.z());if(f.dockOrigin!=null){tag.putDouble("DockX",f.dockOrigin.x());tag.putDouble("DockY",f.dockOrigin.y());tag.putDouble("DockZ",f.dockOrigin.z());tag.putInt("DockTravel",f.dockTravel);tag.putInt("DockAlign",f.dockAlign);tag.putFloat("DockYaw",f.dockYaw);tag.putFloat("DockEntryFold",f.dockEntryFold);tag.putFloat("DockEntryAlignment",f.dockEntryAlignment);if(f.dockShip!=null)tag.putUUID("DockShip",f.dockShip);}tag.putInt("Elapsed",f.elapsed);tag.putInt("Duration",f.duration);if(f.task!=null)tag.putUUID("Task",f.task);list.add(tag);}return list;}
    private void loadFlights(ListTag tags){for(int i=0;i<4;i++){service[i].end();visuals[i]=null;}java.util.Arrays.fill(flights,null);java.util.Arrays.fill(scoutIds,null);for(var entry:tags){var t=(CompoundTag)entry;int i=t.getInt("Slot");if(i<0||i>=4||occupancy[i]<0)continue;service[i].load(t);var f=new ScoutFlight(new ScoutFlight.Point(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z")));try{f.stage=ScoutFlight.Stage.valueOf(t.getString("Stage"));}catch(IllegalArgumentException ignored){f.stage=ScoutFlight.Stage.DOCKED;}f.virtualReturning=t.getBoolean("VirtualReturn");if(f.virtualReturning)f.stage=ScoutFlight.Stage.RETURNING;f.from=new ScoutFlight.Point(t.getDouble("FromX"),t.getDouble("FromY"),t.getDouble("FromZ"));f.to=new ScoutFlight.Point(t.getDouble("ToX"),t.getDouble("ToY"),t.getDouble("ToZ"));f.elapsed=Math.max(0,t.getInt("Elapsed"));f.duration=Math.max(1,t.getInt("Duration"));if(t.contains("DockTravel")&&t.contains("DockX")){f.dockOrigin=new ScoutFlight.Point(t.getDouble("DockX"),t.getDouble("DockY"),t.getDouble("DockZ"));f.dockTravel=Math.max(1,Math.min(200,t.getInt("DockTravel")));f.dockAlign=Math.max(6,Math.min(26,t.getInt("DockAlign")));f.dockYaw=t.getFloat("DockYaw");f.dockEntryFold=net.minecraft.util.Mth.clamp(t.getFloat("DockEntryFold"),0,1);f.dockEntryAlignment=net.minecraft.util.Mth.clamp(t.getFloat("DockEntryAlignment"),0,1);f.dockShip=t.hasUUID("DockShip")?t.getUUID("DockShip"):null;f.duration=net.jucent.createbattlecreatures.assembly.DockingAnimation.total(f.dockTravel,f.dockAlign);f.elapsed=Math.min(f.elapsed,f.duration);}f.task=t.hasUUID("Task")?t.getUUID("Task"):null;flights[i]=f;scoutIds[i]=t.hasUUID("Scout")?t.getUUID("Scout"):UUID.randomUUID();}}

    public final BattleLedger.Policy policy=new BattleLedger.Policy();
    public ReconStationEntity(BlockPos p,BlockState s){super(BionicTechMod.RECON_STATION_TYPE.get(),p,s);var c=CombatRules.config;policy.batchSize=c.batchSize();policy.maxConcurrent=c.maxConcurrent();policy.reinforcementInterval=c.reinforcementTicks();}
    public void claim(Player p){if(owner==null){owner=p.getUUID();setChanged();}}
    public void tick(){if(!(level instanceof ServerLevel sl)||owner==null)return;CombatService.register(sl,this);scoutTick(sl);updateDoors();StationUi.tick(sl,this);if(sl.getGameTime()%CombatRules.config.updateTicks()==0){int targets=BattleData.get(sl).ledger.tasks.values().stream().filter(t->t.station.equals(id)&&t.phase==BattleLedger.Phase.ACTIVE).mapToInt(t->t.targets.size()).sum();syncDisplay(targets>0?1:0);for(int i=0;i<4;i++){final int index=i;int count=BattleData.get(sl).ledger.tasks.values().stream().filter(t->t.station.equals(id)&&t.phase==BattleLedger.Phase.ACTIVE&&scoutIds[index]!=null&&scoutIds[index].equals(t.scout)).mapToInt(t->t.targets.size()).sum();alarms[i].update(Math.min(15,(count+CombatRules.config.signalEnemiesPerLevel()-1)/CombatRules.config.signalEnemiesPerLevel()));}}}
    public boolean inRange(double x,double z){var center=worldCenter();double dx=x-center.x,dz=z-center.z;return dx*dx+dz*dz<=Math.pow(CombatRules.config.networkRadius(),2);}
    public int slotOf(BattleLedger.Task task){for(int i=0;i<4;i++)if(Objects.equals(scoutIds[i],task.scout))return i;return -1;}
    public BattleLedger.Policy policyFor(BattleLedger.Task task){var p=new BattleLedger.Policy();int slot=slotOf(task);p.maxConcurrent=CombatRules.config.maxConcurrent();p.batchSize=task.formation==null||task.formation.isEmpty()?1:task.formation.values().stream().mapToInt(Integer::intValue).sum();p.maxConcurrent=Math.max(p.batchSize,p.maxConcurrent);p.oneBatch=false;p.reinforcementInterval=CombatRules.config.updateTicks();if(task.priority<2)p.maxConcurrent=p.batchSize;return p;}
    public void refreshTasks(ServerLevel sl){var data=BattleData.get(sl);for(var task:data.ledger.tasks.values())if(task.station.equals(id)&&task.open()){int slot=slotOf(task);if(slot<0)continue;var rule=settings[slot];if(!enabled||rule.priority==0||servicing(slot)){data.ledger.cancel(task.id);coverage.remove(task.id);flight(slot).task=null;rule.taskDeadline=0;continue;}task.priority=rule.priority;task.support=rule.support;task.formation=new LinkedHashMap<>(rule.formation.units);task.allowIncomplete=rule.formation.allowIncomplete;task.address=address+" / Bat "+(slot+1);task.awaitingScout=!enabled||rule.priority==0||!flight(slot).scanning();task.totalHealth=0;for(var target:task.targets.values())if(sl.getEntity(target.id) instanceof net.minecraft.world.entity.LivingEntity living&&living.isAlive())task.totalHealth+=living.getHealth();task.computedDemand=SupportDemand.calculate(task.targets.size(),task.totalHealth,task.priority,CombatRules.config.enemyWeight(),CombatRules.config.healthWeight(),CombatRules.config.mediumSupportMultiplier(),CombatRules.config.maxConcurrent());}}
    public CompoundTag view(){var tag=new CompoundTag();tag.putBoolean("Sable",net.jucent.createbattlecreatures.compat.MovingStructures.available());tag.putBoolean("PortOnStructure",portFrame().ship()!=null&&portFrame().valid());var wc=worldCenter();tag.putDouble("PortX",wc.x);tag.putDouble("PortY",wc.y);tag.putDouble("PortZ",wc.z);tag.putBoolean("PortAvailable",portFrame().valid());tag.putString("Address",address);if(level instanceof ServerLevel server){var available=new CompoundTag();CombatService.available(server,this).forEach(available::putInt);tag.put("Available",available);}tag.putBoolean("Enabled",enabled);tag.putDouble("Radius",CombatRules.config.scoutPatrolRadius());tag.putDouble("Vision",CombatRules.config.scoutVision());tag.putInt("HealthCapacity",800);if(level!=null){if(!alarm.first.isEmpty())tag.put("Frequency1",alarm.first.save(level.registryAccess()));if(!alarm.second.isEmpty())tag.put("Frequency2",alarm.second.save(level.registryAccess()));}var list=new ListTag();for(int i=0;i<4;i++){var t=settings[i].save();t.put("Patrol",patrolView(i));var formationTag=t.getCompound("Formation");formationTag.putString("Name",settings[i].formationName(address,i));formationTag.putBoolean("AutomaticName",settings[i].automaticFormationName);t.put("Formation",formationTag);if(occupancy[i]>=0){var location=flight(i).position;t.putDouble("X",location.x());t.putDouble("Z",location.z());}if(level!=null){if(!alarms[i].first.isEmpty())t.put("Frequency1",alarms[i].first.save(level.registryAccess()));if(!alarms[i].second.isEmpty())t.put("Frequency2",alarms[i].second.save(level.registryAccess()));}t.putBoolean("Servicing",servicing(i));t.putInt("Candidates",scanCandidates[i]);t.putInt("Visible",scanVisible[i]);int targets=0;if(level instanceof ServerLevel sl)for(var task:BattleData.get(sl).ledger.tasks.values())if(scoutIds[i]!=null&&scoutIds[i].equals(task.scout)&&task.open())targets+=task.targets.size();t.putInt("Targets",targets);t.putInt("Health",occupancy[i]<0?0:health[i]);t.putString("Stage",occupancy[i]<0?"EMPTY":!portFrame().valid()?"UNAVAILABLE":flight(i).stage.name());if(level instanceof ServerLevel sl){int count=0,needed=0,ready=0;boolean capped=false,strict=false;for(var task:BattleData.get(sl).ledger.tasks.values())if(scoutIds[i]!=null&&task.station.equals(id)&&Objects.equals(task.scout,scoutIds[i])&&task.open()){count+=BattleData.get(sl).ledger.activeCount(task.id);if(task.phase==BattleLedger.Phase.ACTIVE&&!task.awaitingScout){needed+=Math.max(0,policyFor(task).batchSize-BattleData.get(sl).ledger.activeCount(task.id));if(!task.allowIncomplete){strict=true;ready+=task.dispatchReady;capped|=task.dispatchCapped;}}}t.putInt("Responding",count);t.putInt("Needed",needed);if(strict){t.putInt("DispatchReady",ready);t.putBoolean("DispatchCapped",capped);}}list.add(t);}tag.put("Scouts",list);return tag;}
    public void open(Player player){if(player instanceof net.minecraft.server.level.ServerPlayer server&&net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID()))StationUi.open(server,this);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider r){super.saveAdditional(tag,r);tag.put("SurveyedMap",scoutMap.save());var channels=new ListTag();for(var link:alarms){var channel=new CompoundTag();if(!link.first.isEmpty())channel.put("First",link.first.save(r));if(!link.second.isEmpty())channel.put("Second",link.second.save(r));channels.add(channel);}tag.put("AlarmChannels",channels);if(!bioFilter.isEmpty())tag.put("BioFilter",bioFilter.save(r));if(!alarm.first.isEmpty())tag.put("Frequency1",alarm.first.save(r));if(!alarm.second.isEmpty())tag.put("Frequency2",alarm.second.save(r));tag.putBoolean("Enabled",enabled);var configs=new ListTag();for(var rule:settings)configs.add(rule.save());tag.put("ScoutSettings",configs);tag.putIntArray("Batteries",occupancy);tag.putIntArray("ScoutHealth",health);var damaged=new int[4];for(int i=0;i<4;i++)damaged[i]=disabled[i]?1:0;tag.putIntArray("DisabledScouts",damaged);var cooldownTags=new ListTag();for(var entry:targetCooldowns.entrySet()){var cooldownTag=new CompoundTag();cooldownTag.putUUID("Entity",entry.getKey());cooldownTag.putLong("Until",entry.getValue());cooldownTags.add(cooldownTag);}tag.put("TargetCooldowns",cooldownTags);tag.putLongArray("ReturnAt",returnAt);tag.put("Flights",saveFlights());tag.putUUID("Station",id);if(owner!=null)tag.putUUID("Owner",owner);tag.putString("Address",address);tag.putInt("Response",requestedMode);tag.putInt("Batch",policy.batchSize);tag.putInt("Limit",policy.maxConcurrent);tag.putLong("Interval",policy.reinforcementInterval);tag.putBoolean("Once",policy.oneBatch);}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider r){super.loadAdditional(tag,r);scoutMap.load(tag.getCompound("SurveyedMap"));targetCooldowns.clear();for(var raw:tag.getList("TargetCooldowns",Tag.TAG_COMPOUND)){var cooldownTag=(CompoundTag)raw;if(cooldownTag.hasUUID("Entity"))targetCooldowns.put(cooldownTag.getUUID("Entity"),cooldownTag.getLong("Until"));}bioFilter=tag.contains("BioFilter")?ItemStack.parseOptional(r,tag.getCompound("BioFilter")):ItemStack.EMPTY;alarm.first=tag.contains("Frequency1")?ItemStack.parseOptional(r,tag.getCompound("Frequency1")):ItemStack.EMPTY;alarm.second=tag.contains("Frequency2")?ItemStack.parseOptional(r,tag.getCompound("Frequency2")):ItemStack.EMPTY;var channels=tag.getList("AlarmChannels",Tag.TAG_COMPOUND);for(int i=0;i<channels.size()&&i<4;i++){var channel=channels.getCompound(i);alarms[i].first=ItemStack.parseOptional(r,channel.getCompound("First"));alarms[i].second=ItemStack.parseOptional(r,channel.getCompound("Second"));}int[] damaged=tag.getIntArray("DisabledScouts");for(int i=0;i<4;i++)disabled[i]=i<damaged.length&&damaged[i]!=0;int[] hs=tag.getIntArray("ScoutHealth");for(int h=0;h<4;h++)health[h]=h<hs.length?Math.max(100,Math.min(800,hs[h])):800;int[] bs=tag.getIntArray("Batteries");long[] rs=tag.getLongArray("ReturnAt");for(int i=0;i<4;i++){occupancy[i]=i<bs.length?Math.max(-1,Math.min(CombatRules.config.batCapacity(),bs[i])):-1;returnAt[i]=i<rs.length?rs[i]:-1;}if(tag.hasUUID("Station"))id=tag.getUUID("Station");owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;address=tag.getString("Address");requestedMode=tag.getInt("Response")==2?2:1;policy.maxConcurrent=Math.max(1,Math.min(CombatRules.config.totalDeployments(),tag.getInt("Limit")));policy.batchSize=Math.max(1,Math.min(policy.maxConcurrent,tag.getInt("Batch")));policy.reinforcementInterval=Math.max(20,tag.getLong("Interval"));policy.oneBatch=tag.getBoolean("Once");loadFlights(tag.getList("Flights",Tag.TAG_COMPOUND));enabled=!tag.contains("Enabled")||tag.getBoolean("Enabled");var configs=tag.getList("ScoutSettings",Tag.TAG_COMPOUND);for(int i=0;i<4;i++){if(i<configs.size())settings[i].load(configs.getCompound(i));else {settings[i].promiseTicks=(int)Math.min(72000,policy.reinforcementInterval);settings[i].once=policy.oneBatch;}}}
}
