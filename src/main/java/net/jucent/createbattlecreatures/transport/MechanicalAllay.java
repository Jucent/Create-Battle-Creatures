package net.jucent.createbattlecreatures.transport;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.ComponentTargeting;
import net.jucent.createbattlecreatures.assembly.MaintenanceSession;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.items.*;
import java.util.*;

public final class MechanicalAllay extends PathfinderMob {
    public static final float BODY_WIDTH=.35f, BODY_HEIGHT=.6f, EYE_HEIGHT=9f/16;
    private static final double DOCK_ALIGNMENT_DISTANCE_SQR=.01;
    private static final EntityDataAccessor<Integer> MOTION=SynchedEntityData.defineId(MechanicalAllay.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> UPGRADES=SynchedEntityData.defineId(MechanicalAllay.class,EntityDataSerializers.INT);
    public UUID owner;
    public BlockPos home;
    private UUID targetItem,assignment;
    public void assignment(UUID id){assignment=id;}
    public int departing;
    private BlockPos departurePort;
    private int pickupTicks,collectionTicks,unloading;
    private BlockPos unloadAt;
    private Vec3 transitStart;
    private UUID transitShip;
    private int transitElapsed,transitAlign=6;
    private float transitYaw;
    private static final EntityDataAccessor<Boolean> PORT_POSE=SynchedEntityData.defineId(MechanicalAllay.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Quaternionf> PORT_ROTATION=SynchedEntityData.defineId(MechanicalAllay.class,EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Float> DOCK_FOLD=SynchedEntityData.defineId(MechanicalAllay.class,EntityDataSerializers.FLOAT);
    private final net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation orientation=new net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation();
    public org.joml.Quaternionf portRotation(float partial){return entityData.get(PORT_POSE)?orientation.sample(partial):null;}
    public boolean docking(){return entityData.get(PORT_POSE);}
    private int transitDuration(){return net.jucent.createbattlecreatures.assembly.DockingAnimation.total(TransportRules.config.transferTicks(),transitAlign);}
    private void beginDocking(TransportStation station,boolean outgoing){
        transitStart=station.flightFrame().local(position());transitShip=station.flightFrame().ship();transitElapsed=0;
        transitAlign=net.jucent.createbattlecreatures.assembly.DockingAnimation.alignmentTicks(station.dockRotation());transitYaw=outgoing?station.dockYaw():getYRot();
        entityData.set(DOCK_FOLD,outgoing?1f:0f);entityData.set(PORT_POSE,true);
        entityData.set(PORT_ROTATION,net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(station.dockRotation(),transitYaw,outgoing?1:0));
    }
    private boolean returning,resumeTransit,emergencyReturn;
    private BlockPos waitingAt;
    private final Map<UUID,Integer> unreachable=new HashMap<>();
    private List<Vec3> route=List.of();
    private int routeIndex,nextRepath,stalledTicks,nextCollectionCheck,observedFilterRevision;
    private Vec3 routeGoal;
    private int nextCorridor,nextFlightProbe;
    public UUID formationFlight(){
        if(!(level() instanceof ServerLevel server)||assignment==null)return null;
        var c=net.jucent.createbattlecreatures.combat.BattleData.get(server).ledger.commitments.get(assignment);
        return c!=null&&c.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE&&c.groupReleased?c.launchGroup:null;
    }
    public float previousFold,fold,previousPickup,pickup;
    public float previousArms,arms;
    private boolean expanded,magnet,collectionScanned;
    private final MaintenanceSession maintenance=new MaintenanceSession();
    public boolean servicing(){return maintenance.active(level().getGameTime());}
    public void beginMaintenance(){maintenance.begin(level().getGameTime(),net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks());assignment=null;returning=false;}
    private void refreshMaintenance(){if(servicing())beginMaintenance();}
    @Override public float getPickRadius(){return motion()==0?.35f:super.getPickRadius();}
    public boolean cargoOpen;
    public final ItemStackHandler cargo=new ItemStackHandler(TransportRules.config.expandedCapacity());
    public MechanicalAllay(EntityType<? extends MechanicalAllay> type,Level level){super(type,level);setNoAi(true);setNoGravity(true);}
    public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.3);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(MOTION,0);builder.define(UPGRADES,0);builder.define(PORT_POSE,false);builder.define(PORT_ROTATION,new org.joml.Quaternionf());builder.define(DOCK_FOLD,0f);}
    public int motion(){return entityData.get(MOTION);}
    public void fieldMotion(boolean moving){entityData.set(MOTION,moving?1:0);}
    public void previewReturn(int appearance){if(level().isClientSide){entityData.set(UPGRADES,appearance&3);fieldMotion(true);}}
    public int upgrades(){return entityData.get(UPGRADES);}
    public void departFrom(TransportStation station){beginDocking(station,true);departing=transitDuration();departurePort=station.getBlockPos();returning=false;unloading=0;unloadAt=null;waitingAt=null;targetItem=null;collectionScanned=false;nextCollectionCheck=0;observedFilterRevision=station.filterRevision();}
    public void claim(Player player){owner=player.getUUID();setPersistenceRequired();}
    public int capacity(){return expanded?TransportRules.config.expandedCapacity():TransportRules.config.capacity();}
    private ItemStack insert(ItemStack item){var remaining=item.copy();for(int i=0;i<capacity()&&!remaining.isEmpty();i++)remaining=cargo.insertItem(i,remaining,false);return remaining;}
    private boolean hasCargoSpace(ItemStack stack){
        for(int i=0;i<capacity();i++){
            var stored=cargo.getStackInSlot(i);
            if(stored.isEmpty())return true;
            if(stored.getCount()<Math.min(cargo.getSlotLimit(i),stored.getMaxStackSize())&&ItemStack.isSameItemSameComponents(stored,stack))return true;
        }
        return false;
    }
    private TransportStation station(ServerLevel level,BlockPos pos){return pos!=null&&level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof TransportStation station?station:null;}
    @Override public void travel(Vec3 input){}
    @Override public float getViewYRot(float partialTick){
        return partialTick==1?getYRot():net.minecraft.util.Mth.rotLerp(partialTick,yRotO,getYRot());
    }
    @Override public void tick(){
        previousFold=fold;fold=docking()?entityData.get(DOCK_FOLD):net.minecraft.util.Mth.clamp(fold+(motion()==2?.1f:-.1f),0,1);
        if(level().isClientSide)orientation.tick(docking()?entityData.get(PORT_ROTATION):net.jucent.createbattlecreatures.assembly.DockingAnimation.upright(getYRot()));
        else if(departing==0&&unloading==0)entityData.set(PORT_POSE,false);
        previousPickup=pickup;pickup=net.minecraft.util.Mth.clamp(pickup+(motion()==3?.2f:-.2f),0,1);
        previousArms=arms;arms+=((motion()==3?1f:0f)-arms)*.25f;
        if(!level().isClientSide&&emergencyReturn)setHealth(1);super.tick();setNoGravity(true);if(!(level() instanceof ServerLevel server))return;
        if(net.jucent.createbattlecreatures.assembly.MachineDelivery.tick(server,this)){fieldMotion(true);return;}
        if(!emergencyReturn&&servicing()&&departing==0){releaseTarget(server);releaseTransit(server);entityData.set(MOTION,0);noPhysics=false;stop();return;}
        if(maintenance.pending()&&!servicing()){
            if(cargoOpen)beginMaintenance();else {maintenance.end();returning=true;}
        }
        if(!emergencyReturn&&cargoOpen){releaseTarget(server);releaseTransit(server);entityData.set(MOTION,0);noPhysics=false;stop();return;}
        if(net.jucent.createbattlecreatures.field.FieldService.passive(this,emergencyReturn))return;
        TransportStation port=station(server,home);
        if(port==null||!port.accepts(this)){
            releaseTarget(server);releaseTransit(server);
            unloading=0;departing=0;transitStart=null;noPhysics=false;
            port=(tickCount+getId())%TransportPerformance.config.idlePollTicks()==0?TransportStation.home(server,this):null;
            if(port==null){entityData.set(MOTION,0);stop();return;}
        }
        if(!getUUID().equals(port.unit)||!port.getBlockPos().equals(home)){
            home=port.getBlockPos();port.unit=getUUID();port.setChanged();
            returning=true;route=List.of();routeGoal=null;nextRepath=0;stalledTicks=0;
        }
        if(resumeTransit){
            resumeTransit=false;var interrupted=station(server,blockPosition());
            if(interrupted!=null){var outside=interrupted.approach();moveTo(outside.x,outside.y,outside.z,interrupted.dockYaw(),0);}
            returning=true;
        }
        if(unloading>0){unload(server,port);return;}
        if(departing>0){
            var dock=station(server,departurePort);if(dock==null)dock=port;
            if(dock.requestTransit(this)!=0){stop();return;}
            entityData.set(MOTION,1);noPhysics=true;
            if(!advanceDocking(dock,true))return;
            departing=0;dock.releaseTransit(getUUID());noPhysics=false;transitStart=null;entityData.set(PORT_POSE,false);collectionTicks=0;route=List.of();
            return;
        }
        noPhysics=false;
        if(port.paused()||!port.canCollect(assignment)){returning=true;releaseTarget(server);}
        collectionTicks++;
        if(returning||full()||CollectorMission.localTripExpired(assignment,collectionTicks,TransportRules.config.collectionTicks())){returning=true;port.returning(getUUID());releaseTarget(server);returnTo(port);return;}
        if(assignment!=null){var data=net.jucent.createbattlecreatures.combat.BattleData.get(server);var c=data.ledger.commitments.get(assignment);
            if(c!=null&&c.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE&&!data.ledger.rallyReady(assignment,server.getGameTime())){fly(port.waitingPoint(1));data.setDirty();return;}}
        if(observedFilterRevision!=port.filterRevision()){
            observedFilterRevision=port.filterRevision();
            releaseTarget(server);
            nextCollectionCheck=0;
        }
        if(magnet){
            collectWithMagnet(server,port);
            if(full()){returning=true;port.returning(getUUID());releaseTarget(server);returnTo(port);return;}
        }
        if(targetItem==null&&tickCount<nextCollectionCheck){idleAtBattlefield(port);return;}
        if(!collectionScanned||targetItem==null&&tickCount>=nextCollectionCheck){
            collectionScanned=true;
            unreachable.values().removeIf(until->until<=tickCount);
            var selected=port.collectionTargets(server).stream().filter(e->!unreachable.containsKey(e.getUUID())&&hasCargoSpace(e.getItem())).min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            UUID selectedId=selected==null?null:selected.getUUID();
            if(selectedId!=null&&!TransportCoordinator.get(server).claim(selectedId,getUUID()))selectedId=null;
            if(!Objects.equals(targetItem,selectedId)){if(targetItem!=null)TransportCoordinator.get(server).release(targetItem,getUUID());pickupTicks=0;route=List.of();stalledTicks=0;}
            targetItem=selectedId;
        }
        var target=targetItem==null?null:server.getEntity(targetItem);
        if(target instanceof ItemEntity item&&item.isAlive()&&!item.getItem().isEmpty()&&port.contains(item.position())){
            if(!TransportCoordinator.get(server).claim(item.getUUID(),getUUID())){targetItem=null;collectionScanned=false;stop();return;}
            Vec3 reach=item.position().add(0,.05,0);
            if(magnet){
                pickupTicks=0;entityData.set(MOTION,0);fly(reach);
                if(stalledTicks>TransportRules.config.stallTicks()){unreachable.put(item.getUUID(),tickCount+TransportRules.config.blockedTargetCooldown());releaseTarget(server);stalledTicks=0;}
                return;
            }
            boolean near=horizontalDistance(reach)<TransportRules.config.pickupHorizontal()&&Math.abs(getY()-reach.y)<TransportRules.config.pickupVertical();
            boolean checkPickup=pickupTicks==0||pickupTicks+1>=TransportRules.config.pickupTicks();
            if(near&&item.hasPickUpDelay()){stop();pickupTicks=0;entityData.set(MOTION,0);return;}
            if(near&&(!checkPickup||clearSegment(position(),reach))){
                stop();entityData.set(MOTION,3);
                if(++pickupTicks>=TransportRules.config.pickupTicks()){
                    if(!port.matches(item.getItem())||!hasCargoSpace(item.getItem())){
                        releaseTarget(server);return;
                    }
                    var remaining=insert(item.getItem());if(remaining.isEmpty())item.discard();else item.setItem(remaining);
                    TransportCoordinator.get(server).release(item.getUUID(),getUUID());pickupTicks=0;targetItem=null;stalledTicks=0;playSound(SoundEvents.ALLAY_ITEM_TAKEN,1,1);
                }
            }else{
                pickupTicks=0;entityData.set(MOTION,0);fly(reach);
                if(stalledTicks>TransportRules.config.stallTicks()){unreachable.put(item.getUUID(),tickCount+TransportRules.config.blockedTargetCooldown());TransportCoordinator.get(server).release(item.getUUID(),getUUID());targetItem=null;stalledTicks=0;}
            }
        }else{
            if(targetItem!=null){releaseTarget(server);stop();return;}
            if(port.collectionPending(server)){nextCollectionCheck=tickCount+4;collectionScanned=false;idleAtBattlefield(port);return;}
            targetItem=null;collectionScanned=false;
            if(assignment!=null&&!port.paused()){
                nextCollectionCheck=tickCount+TransportPerformance.config.collectionPollTicks();
                idleAtBattlefield(port);return;
            }
            returning=true;port.returning(getUUID());returnTo(port);
        }
    }
    public boolean magnetInstalled(){return magnet;}
    public boolean cargoFull(){return full();}
    private ItemEntity fieldDrop;
    public Vec3 collectFollowing(ServerLevel level,Vec3 center,double radius){
        if(cargoOpen||full())return null;
        if(magnet)collectWithMagnet(level,null);
        double radiusSquared=radius*radius;
        if(Math.floorMod(tickCount+getId(),10)==0){
            fieldDrop=null;double nearest=Double.MAX_VALUE;
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(center,center).inflate(radius),
                    item->item.isAlive()&&!item.hasPickUpDelay()&&item.distanceToSqr(center)<=radiusSquared&&hasCargoSpace(item.getItem()))){
                double distance=distanceToSqr(drop);if(distance>=nearest||!canReachDrop(level,drop))continue;
                fieldDrop=drop;nearest=distance;
            }
        }
        if(fieldDrop==null||!fieldDrop.isAlive()||fieldDrop.distanceToSqr(center)>radiusSquared||!hasCargoSpace(fieldDrop.getItem()))return null;
        if(distanceToSqr(fieldDrop)>1.5)return fieldDrop.position().add(0,.35,0);
        if(canReachDrop(level,fieldDrop)&&!fieldDrop.hasPickUpDelay()){
            var work=TransportCoordinator.get(level);var id=fieldDrop.getUUID();
            if(work.claim(id,getUUID())){
                var rest=insert(fieldDrop.getItem());
                if(rest.isEmpty())fieldDrop.discard();else fieldDrop.setItem(rest);
                work.release(id,getUUID());playSound(SoundEvents.ALLAY_ITEM_TAKEN,.6f,1);
            }
        }
        fieldDrop=null;return null;
    }
    private boolean canReachDrop(ServerLevel level,ItemEntity drop){
        var target=drop.position().add(0,.12,0);
        return net.jucent.createbattlecreatures.combat.CombatService.loadedRay(level,position(),target)&&
            level.clip(new net.minecraft.world.level.ClipContext(position(),target,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    public void collectWithMagnet(ServerLevel server,TransportStation port){
        if(!magnet||full()||Math.floorMod(tickCount+getId(),3)!=0)return;
        double radius=TransportRules.config.magnetRadius(),radiusSquared=radius*radius;
        var work=TransportCoordinator.get(server);boolean collected=false;
        for(var drop:server.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(radius),item->item.isAlive()&&!item.hasPickUpDelay()&&distanceToSqr(item)<=radiusSquared)){
            var stack=drop.getItem();
            var target=drop.position().add(0,.12,0);
            if(!hasCargoSpace(stack)||port!=null&&(!port.contains(drop.position())||!port.matches(stack))||!net.jucent.createbattlecreatures.combat.CombatService.loadedRay(server,position(),target)||
                server.clip(new net.minecraft.world.level.ClipContext(position(),target,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS||!work.claim(drop.getUUID(),getUUID()))continue;
            var rest=insert(stack);int accepted=stack.getCount()-rest.getCount();
            if(accepted>0){take(drop,accepted);collected=true;}
            if(rest.isEmpty())drop.discard();else if(rest.getCount()<stack.getCount())drop.setItem(rest);
            work.release(drop.getUUID(),getUUID());
            if(drop.getUUID().equals(targetItem)&&(rest.isEmpty()||!hasCargoSpace(rest))){targetItem=null;collectionScanned=false;nextCollectionCheck=0;stalledTicks=0;}
            if(full())break;
        }
        if(collected)playSound(SoundEvents.ALLAY_ITEM_TAKEN,1,1);
    }
    private void idleAtBattlefield(TransportStation port){
        entityData.set(MOTION,0);
        if(assignment!=null&&!port.paused()){
            var center=port.collectionCenter();var waiting=new Vec3(center.x(),center.y()+2,center.z());
            if(distanceToSqr(waiting)>4){fly(waiting);return;}
        }
        stop();
    }
    private static double smooth(double t){t=net.minecraft.util.Mth.clamp(t,0,1);return t*t*(3-2*t);}
    private double horizontalDistance(Vec3 p){return Math.hypot(getX()-p.x,getZ()-p.z);}
    private void stop(){setDeltaMovement(Vec3.ZERO);}
    public int retryDelay(){return unreachable.isEmpty()?0:TransportRules.config.blockedTargetCooldown();}
    private void unload(ServerLevel server,TransportStation homePort){
        var dock=homePort;
        if(dock.requestTransit(this)!=0){stop();return;}
        entityData.set(MOTION,2);noPhysics=true;
        if(!advanceDocking(dock,false))return;
        unloading=0;entityData.set(PORT_POSE,false);
        moveTo(dock.dockPosition().x,dock.dockPosition().y,dock.dockPosition().z,dock.dockYaw(),0);
        for(int i=0;i<cargo.getSlots();i++)cargo.setStackInSlot(i,dock.deposit(cargo.getStackInSlot(i)));
        transitStart=null;returning=false;collectionTicks=0;unloadAt=null;
        dock.park(this);
    }
    private boolean advanceDocking(TransportStation station,boolean outgoing){
        var frame=station.flightFrame();if(!frame.valid()){stop();return false;}
        if(transitStart==null)beginDocking(station,outgoing);
        if(!Objects.equals(transitShip,frame.ship())){departing=0;unloading=0;transitStart=null;returning=true;noPhysics=false;entityData.set(PORT_POSE,false);stop();return false;}
        int travel=TransportRules.config.transferTicks();
        var destination=outgoing?station.approach():station.dockPosition();
        if(!docking()){
            transitElapsed=net.jucent.createbattlecreatures.assembly.DockingAnimation.elapsedAt(transitStart,frame.local(destination),frame.local(position()),travel,transitAlign);
            entityData.set(PORT_POSE,true);
            entityData.set(PORT_ROTATION,net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(station.dockRotation(),transitYaw,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(outgoing,transitElapsed,travel,transitAlign)));
            entityData.set(DOCK_FOLD,net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(outgoing,transitElapsed,travel,transitAlign));
        }
        double elapsed=transitElapsed+1;
        var next=frame.transition(transitStart,frame.local(destination),net.jucent.createbattlecreatures.assembly.DockingAnimation.travel(outgoing,elapsed,travel,transitAlign));
        var rotation=net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(station.dockRotation(),outgoing?station.dockYaw():transitYaw,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(outgoing,elapsed,travel,transitAlign));
        float nextFold=net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(outgoing,elapsed,travel,transitAlign);
        if(!station.flightSpace(this).clearAnimation(net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(position()),net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(next),entityData.get(PORT_ROTATION),rotation,entityData.get(DOCK_FOLD),nextFold)){stop();return false;}
        station.beginTransit();transit(station,next,outgoing);transitElapsed++;
        entityData.set(PORT_POSE,true);if(outgoing)transitYaw=station.dockYaw();
        entityData.set(PORT_ROTATION,net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(station.dockRotation(),transitYaw,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(outgoing,elapsed,travel,transitAlign)));
        entityData.set(DOCK_FOLD,net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(outgoing,elapsed,travel,transitAlign));
        if(outgoing)departing=Math.max(1,transitDuration()-transitElapsed);else unloading=Math.max(1,transitDuration()-transitElapsed);
        return transitElapsed>=transitDuration();
    }
    private void transit(TransportStation station,Vec3 point,boolean outgoing){
        var offset=point.subtract(position());setDeltaMovement(offset);move(MoverType.SELF,offset);
        float yaw=net.minecraft.util.Mth.rotLerp(.3f,getYRot(),station.dockYaw());setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        entityData.set(MOTION,outgoing?1:2);
    }
    private void returnTo(TransportStation port){
        if(emergencyReturn)net.jucent.createbattlecreatures.field.FlightNotice.automaticReturn(this,true,port.approach(),owner);
        entityData.set(MOTION,0);
        if(waitingAt!=null&&!waitingAt.equals(port.getBlockPos())&&level() instanceof ServerLevel server)releaseTransit(server);
        if(distanceToSqr(port.approach())>=144){fly(port.waitingPoint(0),TransportRules.config.speed());return;}
        waitingAt=port.getBlockPos();int rank=port.requestTransit(this);
        if(rank!=0){fly(port.waitingPoint(rank<0?TransportRules.config.maxWaiting():rank));return;}
        var above=port.approach();
        if(distanceToSqr(above)>=DOCK_ALIGNMENT_DISTANCE_SQR||!clearSegment(position(),above)){
            if(stalledTicks>TransportRules.config.stallTicks()){
                port.releaseTransit(getUUID());stalledTicks=0;fly(port.waitingPoint(0));return;
            }
            fly(above);return;
        }
        stop();unloadAt=port.getBlockPos();beginDocking(port,false);unloading=transitDuration();port.beginTransit();
    }
    private void faceDock(TransportStation port){float yaw=net.minecraft.util.Mth.rotLerp(.3f,getYRot(),port.dockYaw());setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;}
    private void releaseTarget(ServerLevel server){if(targetItem!=null)TransportCoordinator.releaseClaim(server,targetItem,getUUID());targetItem=null;pickupTicks=0;}
    private void releaseTransit(ServerLevel server){var dock=station(server,waitingAt);if(dock!=null)dock.releaseTransit(getUUID());waitingAt=null;}
    private boolean full(){for(int i=0;i<capacity();i++){var stack=cargo.getStackInSlot(i);if(stack.isEmpty()||stack.getCount()<Math.min(stack.getMaxStackSize(),cargo.getSlotLimit(i)))return false;}return true;}
    private boolean clearPoint(Vec3 point){
        if(!(level() instanceof ServerLevel server))return false;
        var box=getBoundingBox().move(point.subtract(position())).deflate(.01);
        if(box.minY<server.getMinBuildHeight()||box.maxY>=server.getMaxBuildHeight())return false;
        return loaded(server,box)&&server.noCollision(this,box);
    }
    private static boolean loaded(ServerLevel server,AABB box){
        int maxX=net.minecraft.util.Mth.floor(box.maxX)>>4;
        int maxZ=net.minecraft.util.Mth.floor(box.maxZ)>>4;
        for(int x=net.minecraft.util.Mth.floor(box.minX)>>4;x<=maxX;x++){
            for(int z=net.minecraft.util.Mth.floor(box.minZ)>>4;z<=maxZ;z++){
                if(server.getChunkSource().getChunkNow(x,z)==null)return false;
            }
        }
        return true;
    }
    private boolean clearSegment(Vec3 from,Vec3 to){
        int steps=Math.max(1,(int)Math.ceil(from.distanceTo(to)/.25));
        for(int i=1;i<=steps;i++)if(!clearPoint(from.lerp(to,i/(double)steps)))return false;
        return true;
    }
    public void flyFieldReturn(Vec3 target,double speed){
        fieldMotion(true);noPhysics=false;fly(target,speed);
    }
    private void fly(Vec3 target){
        fly(target,TransportRules.config.speed());
    }
    private void fly(Vec3 target,double speed){
        var server=(ServerLevel)level();
        Vec3 before=position();
        if(routeGoal==null||routeGoal.distanceToSqr(target)>1){
            route=List.of();routeIndex=0;routeGoal=target;
        }
        while(routeIndex<route.size()&&distanceToSqr(route.get(routeIndex))<.08)routeIndex++;
        Vec3 steer=routeIndex<route.size()?route.get(routeIndex):target;
        Vec3 offset=steer.subtract(before);
        boolean aheadBlocked=false;
        if(routeIndex>=route.size()&&offset.lengthSqr()>1&&tickCount>=nextFlightProbe){
            nextFlightProbe=tickCount+10;
            var terrain=new net.jucent.createbattlecreatures.combat.ScoutCollision(server,blockPosition(),List.of(position()),getBbWidth()/2+.025,getBbHeight(),getBbWidth()/2);
            aheadBlocked=!terrain.clear(net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(before),net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(before.add(offset.normalize().scale(Math.min(4,offset.length())))));
        }
        Vec3 desired=offset.normalize().scale(Math.min(speed,offset.length()*.6));
        Vec3 velocity=getDeltaMovement().lerp(desired,.3);
        var swept=getBoundingBox().expandTowards(velocity);
        if(swept.minY>=server.getMinBuildHeight()&&swept.maxY<server.getMaxBuildHeight()&&loaded(server,swept)){
            setDeltaMovement(velocity);
            move(MoverType.SELF,velocity);
        }else stop();

        Vec3 moved=position().subtract(before);
        boolean obstructed=desired.lengthSqr()>.0001&&moved.dot(desired)<velocity.dot(desired)*.5;
        if(obstructed||aheadBlocked){
            if(obstructed)stop();
            stalledTicks=aheadBlocked?Math.max(2,stalledTicks):stalledTicks+1;
            if(stalledTicks>=2&&tickCount>=nextRepath&&TransportCoordinator.get(server).pathPermit()){
                var terrain=new net.jucent.createbattlecreatures.combat.ScoutCollision(server,blockPosition(),List.of(position()),getBbWidth()/2+.025,getBbHeight(),getBbWidth()/2);
                var cache=net.jucent.createbattlecreatures.combat.FormationRoutes.get(server);var goal=net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(target);
                var shared=cache.find(formationFlight(),net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(position()),goal,server.getGameTime(),terrain);
                if(!shared.isEmpty()){
                    route=shared.stream().map(p->new Vec3(p.x(),p.y(),p.z())).toList();routeIndex=0;nextRepath=tickCount+TransportRules.config.repathTicks();
                }else
                if(tickCount>=nextCorridor){
                    nextCorridor=tickCount+40;
                    var detour=net.jucent.createbattlecreatures.combat.FlightCorridor.find(net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(position()),net.jucent.createbattlecreatures.bee.MechanicalBee.flightPoint(target),terrain);
                    cache.remember(formationFlight(),goal,detour,server.getGameTime());
                    route=detour.stream().map(p->new Vec3(p.x(),p.y(),p.z())).toList();routeIndex=0;
                    nextRepath=tickCount+(route.isEmpty()?1:TransportRules.config.repathTicks());
                }else{
                var result=AllayFlightPath.find(position(),target,TransportRules.config.pathRadius(),TransportRules.config.pathNodes(),this::clearPoint);
                route=result.points();routeIndex=0;
                cache.remember(formationFlight(),goal,route.stream().map(net.jucent.createbattlecreatures.bee.MechanicalBee::flightPoint).toList(),server.getGameTime());
                nextRepath=tickCount+TransportRules.config.repathTicks();
                }
            }
        }else stalledTicks=Math.max(0,stalledTicks-1);
        if(moved.horizontalDistanceSqr()>.0001){
            setYRot(net.minecraft.util.Mth.rotLerp(.3f,getYRot(),(float)Math.toDegrees(Math.atan2(moved.z,moved.x))-90));
            yBodyRot=getYRot();yHeadRot=getYRot();
        }
    }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source){return false;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source){return SoundEvents.ALLAY_HURT;}
    private void releaseHome(){if(level() instanceof ServerLevel server){releaseTransit(server);var port=station(server,home);if(port!=null){port.releaseTransit(getUUID());port.release(getUUID());}}}
    @Override public void remove(Entity.RemovalReason reason){if(level() instanceof ServerLevel server){if(targetItem!=null)TransportCoordinator.releaseClaim(server,targetItem,getUUID());releaseTransit(server);var port=station(server,home);if(port!=null)port.releaseTransit(getUUID());if(reason.shouldDestroy())releaseHome();}super.remove(reason);}
    private void disable(){setHealth(1);emergencyReturn=true;returning=true;departing=0;maintenance.end();removeAllEffects();if(level() instanceof ServerLevel server){releaseTarget(server);releaseTransit(server);}}
    @Override public boolean hurt(DamageSource source,float amount){if(isInvulnerableTo(source)||amount<=0)return false;if(!level().isClientSide&&getHealth()-amount<=getMaxHealth()*net.jucent.createbattlecreatures.bee.BeeRules.config.retreatHealthFraction()){disable();playSound(SoundEvents.ALLAY_HURT);return true;}return super.hurt(source,amount);}
    @Override public boolean isInvulnerableTo(DamageSource source){return emergencyReturn||super.isInvulnerableTo(source);}
    @Override public void die(DamageSource source){if(!level().isClientSide)disable();}
    public ItemStack item(){var tag=new CompoundTag();saveWithoutId(tag);return itemFromData(tag);}
    public static ItemStack itemFromData(CompoundTag saved){var item=new ItemStack(BionicTechMod.MECHANICAL_ALLAY.get());var tag=saved.copy();for(String key:List.of("UUID","Pos","Motion","Home","Destination","DeparturePort","UnloadAt","Departure","Unloading","ReturningHome","WaitingAt","DeliveryWait","ReceivingParcel","VisitorTransit","CollectorReturning","CollectorInTransit","DockingVersion","DockOutgoing","DockElapsed","DockAlign","DockYaw","DockX","DockY","DockZ","DockShip","DockPort","CollectorAssignment","MaintenanceUntil"))tag.remove(key);tag.putFloat("Health",Math.max(1,tag.getFloat("Health")));item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return item;}
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        if(net.jucent.createbattlecreatures.assembly.MachineDelivery.active(this))return InteractionResult.FAIL;
        var item=player.getItemInHand(hand);if(!level().isClientSide&&!net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID()))return InteractionResult.FAIL;
        if(hand==InteractionHand.MAIN_HAND&&item.isEmpty()&&(ComponentTargeting.component(player.getOffhandItem())||net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(player.getOffhandItem())))return InteractionResult.PASS;
        if(player.isShiftKeyDown()&&net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(item)){if(!level().isClientSide){net.jucent.createbattlecreatures.field.FieldService.detached(this);var recovered=item();if(!player.addItem(recovered))player.drop(recovered,false);releaseHome();discard();}return InteractionResult.sidedSuccess(level().isClientSide);}
        if(net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(item))return removeComponent(player);
        if(ComponentTargeting.component(item)){
            if(level().isClientSide)return InteractionResult.SUCCESS;
            refreshMaintenance();
            boolean vault=item.is(BionicTechMod.CARGO_UPGRADE.get()),upgrade=item.is(BionicTechMod.MAGNET_UPGRADE.get());
            String failure=!vault&&!upgrade?"incompatible":cargoOpen||departing>0||unloading>0?"grounded":vault&&expanded||upgrade&&magnet?"unchanged":null;
            if(failure!=null){player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures."+failure),true);return InteractionResult.CONSUME;}
            expanded|=vault;magnet|=upgrade;entityData.set(UPGRADES,(expanded?1:0)|(magnet?2:0));
            if(!player.getAbilities().instabuild)item.shrink(1);
            playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,.6f,1.2f);return InteractionResult.CONSUME;
        }
        if(motion()==1||motion()==2)return InteractionResult.PASS;
        if(player instanceof net.minecraft.server.level.ServerPlayer server)server.openMenu(new SimpleMenuProvider((id,inventory,p)->new AllayCargoMenu(id,inventory,this),net.minecraft.network.chat.Component.translatable("container.create_battle_creatures.allay_cargo")),buf->{buf.writeInt(getId());buf.writeVarInt(capacity());});
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private InteractionResult removeComponent(Player player){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        refreshMaintenance();
        if(cargoOpen||departing>0||unloading>0){player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.grounded"),true);return InteractionResult.CONSUME;}
        var part=ComponentTargeting.aimed(this,player);ItemStack removed=ItemStack.EMPTY;
        if(part==ComponentTargeting.Part.CARGO&&expanded){
            for(int i=TransportRules.config.capacity();i<cargo.getSlots();i++)if(!cargo.getStackInSlot(i).isEmpty()){
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.empty_expansion"),true);return InteractionResult.CONSUME;
            }
            expanded=false;removed=new ItemStack(BionicTechMod.CARGO_UPGRADE.get());
        }else if(part==ComponentTargeting.Part.MAGNET&&magnet){magnet=false;removed=new ItemStack(BionicTechMod.MAGNET_UPGRADE.get());}
        if(removed.isEmpty()){player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.aim_component"),true);return InteractionResult.CONSUME;}
        entityData.set(UPGRADES,(expanded?1:0)|(magnet?2:0));
        if(!player.addItem(removed))player.drop(removed,false);
        playSound(SoundEvents.IRON_TRAPDOOR_OPEN,.6f,1.2f);return InteractionResult.CONSUME;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);maintenance.save(tag);if(owner!=null)tag.putUUID("AllayOwner",owner);if(home!=null)tag.putLong("Home",home.asLong());
        if(assignment!=null)tag.putUUID("CollectorAssignment",assignment);
        tag.put("Cargo",cargo.serializeNBT(level().registryAccess()));tag.putBoolean("Expanded",expanded);tag.putBoolean("Magnet",magnet);tag.putBoolean("CollectorReturning",returning);tag.putBoolean("EmergencyReturn",emergencyReturn);
        tag.putBoolean("CollectorInTransit",departing>0||unloading>0);
        if((departing>0||unloading>0)&&transitStart!=null){tag.putInt("DockingVersion",1);tag.putBoolean("DockOutgoing",departing>0);tag.putInt("DockElapsed",transitElapsed);tag.putInt("DockAlign",transitAlign);tag.putFloat("DockYaw",transitYaw);tag.putDouble("DockX",transitStart.x);tag.putDouble("DockY",transitStart.y);tag.putDouble("DockZ",transitStart.z);if(transitShip!=null)tag.putUUID("DockShip",transitShip);if(departurePort!=null)tag.putLong("DockPort",departurePort.asLong());}
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);maintenance.load(tag);maintenance.limit(level().getGameTime(),net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks());owner=tag.hasUUID("AllayOwner")?tag.getUUID("AllayOwner"):null;home=tag.contains("Home")?BlockPos.of(tag.getLong("Home")):null;
        assignment=tag.hasUUID("CollectorAssignment")?tag.getUUID("CollectorAssignment"):null;
        emergencyReturn=tag.getBoolean("EmergencyReturn");expanded=tag.getBoolean("Expanded");magnet=tag.getBoolean("Magnet");if(tag.contains("Cargo"))cargo.deserializeNBT(level().registryAccess(),tag.getCompound("Cargo"));
        returning=tag.getBoolean("CollectorReturning")||tag.getBoolean("ReturningHome")||tag.contains("Destination")||tag.getBoolean("ReceivingParcel")||tag.getBoolean("VisitorTransit");
        resumeTransit=tag.getBoolean("CollectorInTransit")||tag.getInt("Departure")>0||tag.getInt("Unloading")>0||tag.getBoolean("VisitorTransit");
        departing=0;unloading=0;unloadAt=null;departurePort=null;waitingAt=null;transitStart=null;targetItem=null;
        if(tag.getInt("DockingVersion")==1&&resumeTransit){transitStart=new Vec3(tag.getDouble("DockX"),tag.getDouble("DockY"),tag.getDouble("DockZ"));transitShip=tag.hasUUID("DockShip")?tag.getUUID("DockShip"):null;transitAlign=Math.max(6,Math.min(26,tag.getInt("DockAlign")));transitYaw=tag.getFloat("DockYaw");transitElapsed=Math.max(0,Math.min(transitDuration()-1,tag.getInt("DockElapsed")));if(tag.getBoolean("DockOutgoing")){departing=transitDuration()-transitElapsed;departurePort=tag.contains("DockPort")?BlockPos.of(tag.getLong("DockPort")):home;}else {unloading=transitDuration()-transitElapsed;unloadAt=home;}resumeTransit=false;}
        entityData.set(UPGRADES,(expanded?1:0)|(magnet?2:0));
    }
}
