package net.jucent.createbattlecreatures.transport;

import com.simibubi.create.content.logistics.filter.FilterItemStack;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.SmartInventory;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.*;
import java.util.*;

public final class TransportStation extends SmartBlockEntity implements MenuProvider {
    public UUID owner,unit,network;
    private CollectorMission mission;
    private boolean missionCollecting;
    public UUID assignment(){return mission==null?null:mission.commitment;}
    public boolean localMode(){return !paused;}
    public boolean canCollect(UUID assignment){
        if(level instanceof ServerLevel server&&unit!=null&&net.jucent.createbattlecreatures.combat.BattleData.get(server).ledger.resupplyReturns.contains(unit))return false;
        return mission==null?assignment==null&&localMode():missionCollecting&&!mission.returning&&Objects.equals(assignment,mission.commitment);
    }
    public net.jucent.createbattlecreatures.combat.BattleLedger.Position collectionCenter(){var p=flightFrame().center();return mission==null?new net.jucent.createbattlecreatures.combat.BattleLedger.Position(p.x,p.y,p.z):mission.center;}
    public double collectionRadius(){return mission==null?TransportRules.config.radius():TransportRules.config.battlefieldRadius();}
    public boolean contains(Vec3 point){
        if(!CollectorMission.within(point.x,point.y,point.z,collectionCenter(),collectionRadius(),TransportRules.config.verticalRange()))return false;
        if(mission==null)return true;
        if(!(level instanceof ServerLevel server))return false;
        var recon=net.jucent.createbattlecreatures.combat.CombatService.station(server,network);
        return recon!=null&&recon.inRange(point.x,point.z);
    }
    public boolean availableUnit(){return unit!=null&&(parked!=null||level instanceof ServerLevel server&&server.getEntity(unit) instanceof MechanicalAllay);}
    public boolean readySupport(){return !localMode()&&mission==null&&parked!=null&&parkedReady()&&unit!=null&&level instanceof ServerLevel server&&server.getGameTime()>=retryAfter&&!parkedHasCargo();}
    private boolean parkedHasCargo(){if(parkedCargo==null)cacheParkedCargo();if(parkedCargo!=null)for(int i=0;i<parkedCargo.getSlots();i++)if(!parkedCargo.getStackInSlot(i).isEmpty())return true;return false;}
    public boolean schedule(net.jucent.createbattlecreatures.combat.BattleLedger.Task task,UUID commitment){
        if(!readySupport()||!Objects.equals(network,task.network))return false;
        mission=new CollectorMission(task.id,commitment,task.anchor);missionCollecting=true;
        if(!launch((ServerLevel)level)){mission=null;missionCollecting=false;return false;}
        TransportCoordinator.get((ServerLevel)level).invalidateCollection(this);TransportCoordinator.get((ServerLevel)level).powerChanged(this);notifyUpdate();return true;
    }
    public void returning(UUID aircraft){
        if(mission==null||!Objects.equals(unit,aircraft)||!(level instanceof ServerLevel server))return;
        mission.returning=true;missionCollecting=false;
        var data=net.jucent.createbattlecreatures.combat.BattleData.get(server);data.ledger.withdraw(mission.commitment);data.setDirty();
        TransportCoordinator.get(server).powerChanged(this);setChanged();
    }
    private void finishMission(){
        if(mission==null)return;
        if(level instanceof ServerLevel server){var data=net.jucent.createbattlecreatures.combat.BattleData.get(server);data.ledger.withdraw(mission.commitment);data.ledger.finishReturn(mission.commitment);data.setDirty();}
        mission=null;missionCollecting=false;
        if(level instanceof ServerLevel server){TransportCoordinator.get(server).invalidateCollection(this);TransportCoordinator.get(server).powerChanged(this);}
        setChanged();
    }
    public void prepareRecovery(){finishMission();if(parked==null)unit=null;}
    private boolean missionAllowed(net.jucent.createbattlecreatures.combat.ReconStationEntity recon,net.jucent.createbattlecreatures.combat.BattleLedger.Task task){
        if(localMode()||task==null||recon==null||!recon.enabled||!Objects.equals(network,task.network)||task.priority==0)return false;
        if(task.formation==null||task.formation.getOrDefault(net.jucent.createbattlecreatures.combat.SupportCatalog.ALLAY,0)==0)return false;
        int scout=recon.slotOf(task);
        if(scout<0||recon.settings[scout].priority==0||recon.settings[scout].formation.units.getOrDefault(net.jucent.createbattlecreatures.combat.SupportCatalog.ALLAY,0)==0)return false;
        return recon.inRange(worldPosition.getX()+.5,worldPosition.getZ()+.5)&&recon.inRange(mission.center.x(),mission.center.z());
    }
    private void updateMission(ServerLevel server){
        if(mission==null)return;
        var data=net.jucent.createbattlecreatures.combat.BattleData.get(server);var task=data.ledger.tasks.get(mission.task);var promise=data.ledger.commitments.get(mission.commitment);
        var recon=net.jucent.createbattlecreatures.combat.CombatService.station(server,network);
        long previousCleanup=mission.cleanupUntil;
        boolean active=mission.collecting(task,promise,missionAllowed(recon,task),server.getGameTime(),TransportRules.config.cleanupTicks());
        if(previousCleanup!=mission.cleanupUntil)setChanged();
        if(active!=missionCollecting){missionCollecting=active;TransportCoordinator.get(server).powerChanged(this);notifyUpdate();}
        if(!active&&!mission.returning)returning(unit);
        if(parked!=null){finishMission();return;}
        if(active&&promise!=null&&(promise.launchGroup==null||promise.groupReleased)&&promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE&&server.getEntity(unit) instanceof MechanicalAllay allay&&allay.departing==0&&allay.distanceToSqr(mission.center.x(),mission.center.y(),mission.center.z())<=collectionRadius()*collectionRadius()){
            data.ledger.arrive(promise.id,server.getGameTime());data.setDirty();
        }
    }
    private ItemStack filter=ItemStack.EMPTY;
    private int filterRevision;
    public final SmartInventory inventory;
    private final IItemHandler output;
    private CompoundTag parked;
    private ItemStackHandler parkedCargo;
    private final TransferQueue transfers=new TransferQueue();
    private boolean paused=true;
    private int doorTicks;
    private long retryAfter,inventoryDelay;
    public float previousDoor,door;
    public boolean recovering;
    private FilterItemStack cachedFilter;
    public TransportStation(BlockPos pos,BlockState state){
        super(BionicTechMod.TRANSPORT_TYPE.get(),pos,state);
        inventory=new SmartInventory(18,this,(slot,item)->CollectionInventory.accepts(item));
        output=new IItemHandler(){
            public int getSlots(){return inventory.getSlots();}
            public ItemStack getStackInSlot(int slot){return inventory.getStackInSlot(slot);}
            public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return stack;}
            public ItemStack extractItem(int slot,int amount,boolean simulate){return inventory.extractItem(slot,amount,simulate);}
            public int getSlotLimit(int slot){return inventory.getSlotLimit(slot);}
            public boolean isItemValid(int slot,ItemStack stack){return false;}
        };
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours){}
    @Override public void onLoad(){super.onLoad();net.jucent.createbattlecreatures.combat.NetworkMembers.loaded(this);if(level instanceof ServerLevel server)TransportCoordinator.get(server).register(this);}
    @Override public void onChunkUnloaded(){if(level instanceof ServerLevel server)TransportCoordinator.removed(server,this);super.onChunkUnloaded();}
    @Override public void remove(){if(level instanceof ServerLevel server)TransportCoordinator.removed(server,this);super.remove();}
    public boolean paused(){return !collection();}
    public boolean collection(){return localMode()||missionCollecting;}
    public boolean doorOpen(){return doorTicks>0;}
    public boolean hasParked(){return parked!=null;}
    public java.util.List<ItemStack> jadeContents(){
        var contents=net.jucent.createbattlecreatures.compat.MachineReadout.items(inventory);
        if(parked!=null)contents.add(net.jucent.createbattlecreatures.compat.MachineReadout.allayItem(parked));
        return contents;
    }
    public int parkedUpgrades(){return parked==null?0:(parked.getBoolean("Expanded")?1:0)|(parked.getBoolean("Magnet")?2:0);}
    private long frameTick=Long.MIN_VALUE;
    private net.jucent.createbattlecreatures.compat.MovingStructures.Frame cachedFrame;
    public net.jucent.createbattlecreatures.compat.MovingStructures.Frame flightFrame(){long now=level==null?0:level.getGameTime();if(cachedFrame==null||frameTick!=now){cachedFrame=net.jucent.createbattlecreatures.compat.MovingStructures.frame(level,worldPosition);frameTick=now;}return cachedFrame;}
    public float dockYaw(){return getBlockState().getValue(TransportBlock.FACING).toYRot()+(float)Math.toDegrees(flightFrame().heading());}
    public org.joml.Quaternionf dockRotation(){return flightFrame().rotation().rotateY((float)Math.toRadians(180-getBlockState().getValue(TransportBlock.FACING).toYRot()));}
    public net.jucent.createbattlecreatures.combat.ScoutCollision flightSpace(MechanicalAllay allay){return new net.jucent.createbattlecreatures.combat.ScoutCollision((ServerLevel)level,worldPosition,List.of(allay.position()),MechanicalAllay.BODY_WIDTH/2+.025,MechanicalAllay.BODY_HEIGHT,MechanicalAllay.BODY_WIDTH/2+.025);}
    public Vec3 dockPosition(){return flightFrame().world(Vec3.atLowerCornerOf(worldPosition).add(.5,.13,.5));}
    public static final double APPROACH_HEIGHT=2.125;
    public Vec3 approach(){return flightFrame().world(Vec3.atLowerCornerOf(worldPosition).add(.5,APPROACH_HEIGHT,.5));}
    public Vec3 waitingPoint(int index){int slot=Math.max(0,index);double angle=(slot%8)*Math.PI/4,radius=TransportRules.config.waitingSpacing()*2;return flightFrame().world(Vec3.atLowerCornerOf(worldPosition).add(.5+Math.cos(angle)*radius,APPROACH_HEIGHT+.5+(slot/8)*TransportRules.config.waitingSpacing(),.5+Math.sin(angle)*radius));}
    public int requestTransit(MechanicalAllay allay){return level instanceof ServerLevel?transfers.request(allay.getUUID(),level.getGameTime(),TransportRules.config.transitLeaseTicks(),TransportRules.config.maxWaiting()):-1;}
    public void releaseTransit(UUID allay){transfers.release(allay);}
    public void beginTransit(){
        if(!(level instanceof ServerLevel server))return;
        boolean wasOpen=doorOpen();doorTicks=TransportRules.config.transferTicks()+2;
        if(!wasOpen){server.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_OPEN,net.minecraft.sounds.SoundSource.BLOCKS,.7f,1f);notifyUpdate();}
    }
    public List<net.minecraft.world.entity.item.ItemEntity> collectionTargets(ServerLevel server){return collection()?TransportCoordinator.get(server).collectionTargets(this):List.of();}
    public boolean collectionPending(ServerLevel server){return collection()&&TransportCoordinator.get(server).collectionPending(this);}
    public boolean permitted(Player player){return net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID());}
    public IItemHandler automation(){return output;}
    public static void unload(ServerLevel level){TransportCoordinator.unload(level);}
    public static TransportStation home(ServerLevel level,MechanicalAllay allay){return TransportCoordinator.get(level).home(allay);}
    public boolean accepts(MechanicalAllay allay){return parked==null&&(unit==null||unit.equals(allay.getUUID()));}
    public boolean park(MechanicalAllay allay){
        if(!accepts(allay))return false;
        net.jucent.createbattlecreatures.field.FlightNotice.finishAutomaticReturn(allay,owner);
        finishMission();allay.assignment(null);unit=allay.getUUID();parked=new CompoundTag();allay.saveWithoutId(parked);cacheParkedCargo();transfers.release(allay.getUUID());
        if(level instanceof ServerLevel server){var battle=net.jucent.createbattlecreatures.combat.BattleData.get(server);if(battle.ledger.resupplyReturns.remove(unit))battle.setDirty();}
        if(level!=null)retryAfter=level.getGameTime()+allay.retryDelay();allay.discard();notifyUpdate();return true;
    }
    public void release(UUID drone){if(Objects.equals(unit,drone)&&parked==null){finishMission();unit=null;notifyUpdate();}}
    public ItemStack filter(){return filter;}
    public int filterRevision(){return filterRevision;}
    public ItemStack replaceFilter(ItemStack replacement){
        var previous=filter;
        filter=replacement.copyWithCount(1);
        cachedFilter=filter.isEmpty()?null:FilterItemStack.of(filter.copy());
        filterRevision++;
        if(level instanceof ServerLevel server)TransportCoordinator.get(server).invalidateCollection(this);
        notifyUpdate();
        return previous;
    }
    public boolean matches(ItemStack item){
        if(level==null||!CollectionInventory.accepts(item))return false;
        return cachedFilter==null||cachedFilter.test(level,item);
    }
    public IItemHandler below(){if(level==null||!level.hasChunkAt(worldPosition.below()))return null;return level.getCapability(Capabilities.ItemHandler.BLOCK,worldPosition.below(),Direction.UP);}
    public boolean canDeposit(ItemStack item){return !item.isEmpty()&&CollectionInventory.deposit(item,below(),inventory,true).getCount()<item.getCount();}
    public ItemStack deposit(ItemStack stack){return CollectionInventory.deposit(stack,below(),inventory,false);}
    private void serviceInventory(){
        var bottom=below();CollectionInventory.flush(inventory,bottom);
        if(parked==null)return;if(parkedCargo==null)cacheParkedCargo();
        if(parkedCargo!=null&&CollectionInventory.flush(parkedCargo,bottom,inventory)){parked.put("Cargo",parkedCargo.serializeNBT(level.registryAccess()));setChanged();}
    }
    @Override public void tick(){
        previousDoor=door;door=net.minecraft.util.Mth.clamp(door+(doorOpen()?.15f:-.15f),0,1);
        super.tick();if(!(level instanceof ServerLevel server))return;
        boolean nextPaused=!server.hasNeighborSignal(worldPosition);
        if(nextPaused!=paused){
            paused=nextPaused;
            TransportCoordinator.get(server).invalidateCollection(this);
            TransportCoordinator.get(server).powerChanged(this);
            notifyUpdate();
        }
        if(parked!=null&&server.getGameTime()%20==0){
            float before=parked.contains("Health")?parked.getFloat("Health"):12;
            if(before<12){float hp=Math.min(12,Math.max(1,before)+(float)net.jucent.createbattlecreatures.bee.BeeRules.config.repairHealthPerSecond());parked.putFloat("Health",hp);setChanged();}
            if(parkedReady()&&parked.getBoolean("EmergencyReturn")){parked.putBoolean("EmergencyReturn",false);setChanged();}
        }
        updateMission(server);
        if(doorTicks>0&&--doorTicks==0){server.playSound(null,worldPosition,net.minecraft.sounds.SoundEvents.BARREL_CLOSE,net.minecraft.sounds.SoundSource.BLOCKS,.7f,1f);notifyUpdate();}
        if(server.getGameTime()>=inventoryDelay){inventoryDelay=server.getGameTime()+TransportPerformance.config.inventoryPollTicks();serviceInventory();}
        if((server.getGameTime()+worldPosition.asLong())%TransportPerformance.config.idlePollTicks()!=0)return;
        if(parked==null||owner==null||!localMode()||mission!=null||server.getGameTime()<retryAfter||!hasWork(server))return;
        launch(server);
    }
    public InteractionResult maintenance(Player player){
        if(!permitted(player))return InteractionResult.FAIL;
        if(!(level instanceof ServerLevel server))return InteractionResult.SUCCESS;
        if(parked==null||mission!=null){player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.no_parked_machine"),true);return InteractionResult.CONSUME;}
        var allay=BionicTechMod.ALLAY_TYPE.get().create(server);if(allay==null)return InteractionResult.FAIL;
        allay.load(parked);allay.owner=parked.hasUUID("AllayOwner")?parked.getUUID("AllayOwner"):owner;allay.home=worldPosition;
        var exit=approach();allay.moveTo(exit.x,exit.y,exit.z,dockYaw(),0);
        if(!server.noCollision(allay)){player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.exit_blocked"),true);return InteractionResult.CONSUME;}
        if(transfers.request(allay.getUUID(),server.getGameTime(),TransportRules.config.transitLeaseTicks(),TransportRules.config.maxWaiting())!=0){releaseTransit(allay.getUUID());return InteractionResult.CONSUME;}
        var dock=dockPosition();allay.moveTo(dock.x,dock.y,dock.z,dockYaw(),0);allay.departFrom(this);allay.beginMaintenance();
        if(!server.addFreshEntity(allay)){releaseTransit(allay.getUUID());return InteractionResult.FAIL;}
        parked=null;parkedCargo=null;unit=allay.getUUID();beginTransit();notifyUpdate();
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("assembly.create_battle_creatures.maintenance",net.jucent.createbattlecreatures.bee.BeeRules.config.maintenanceTicks()/20),true);return InteractionResult.CONSUME;
    }
    private boolean parkedReady(){return parked!=null&&(!parked.contains("Health")||net.jucent.createbattlecreatures.field.FlightNotice.canSortie(parked.getFloat("Health"),12));}
    private boolean launch(ServerLevel server){
        if(!parkedReady())return false;
        if(unit==null&&parked.hasUUID("UUID"))unit=parked.getUUID("UUID");
        if(unit==null||transfers.request(unit,server.getGameTime(),TransportRules.config.transitLeaseTicks(),TransportRules.config.maxWaiting())!=0)return false;
        var allay=BionicTechMod.ALLAY_TYPE.get().create(server);if(allay==null){releaseTransit(unit);return false;}
        parked.remove("EmergencyReturn");allay.load(parked);allay.owner=parked.hasUUID("AllayOwner")?parked.getUUID("AllayOwner"):owner;allay.home=worldPosition;
        var dock=dockPosition();allay.moveTo(dock.x,dock.y,dock.z,dockYaw(),0);allay.departFrom(this);allay.assignment(assignment());
        if(server.addFreshEntity(allay)){parked=null;parkedCargo=null;unit=allay.getUUID();beginTransit();notifyUpdate();return true;}
        releaseTransit(allay.getUUID());return false;
    }
    private void cacheParkedCargo(){
        parkedCargo=null;if(parked==null||level==null||level.isClientSide)return;
        parkedCargo=new ItemStackHandler(TransportRules.config.expandedCapacity());if(parked.contains("Cargo"))parkedCargo.deserializeNBT(level.registryAccess(),parked.getCompound("Cargo"));
    }
    private boolean hasWork(ServerLevel server){
        if(parkedCargo==null)cacheParkedCargo();
        if(parkedCargo!=null)for(int slot=0;slot<parkedCargo.getSlots();slot++)if(!parkedCargo.getStackInSlot(slot).isEmpty())return false;
        return collectionTargets(server).stream().anyMatch(item->canDeposit(item.getItem()));
    }
    public void dropDrone(){
        if(parked==null||!(level instanceof ServerLevel))return;
        var item=MechanicalAllay.itemFromData(parked);parked=null;parkedCargo=null;unit=null;setChanged();drop(item);
    }
    private void drop(ItemStack item){if(!item.isEmpty())Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,item);}
    @Override public void destroy(){
        finishMission();transfers.clear();
        if(!recovering&&level instanceof ServerLevel){dropDrone();drop(filter);filter=ItemStack.EMPTY;for(int slot=0;slot<inventory.getSlots();slot++){drop(inventory.getStackInSlot(slot));inventory.setStackInSlot(slot,ItemStack.EMPTY);}}
        super.destroy();
    }
    @Override public AbstractContainerMenu createMenu(int id,Inventory inventory,Player player){return new TransportMenu(id,inventory,worldPosition,this);}
    @Override public net.minecraft.network.chat.Component getDisplayName(){return net.minecraft.network.chat.Component.translatable("block.create_battle_creatures.transport_station");}
    @Override protected void write(CompoundTag tag,HolderLookup.Provider provider,boolean client){
        super.write(tag,provider,client);tag.put("Inventory",inventory.serializeNBT(provider));
        if(network!=null)tag.putUUID("BattleNetwork",network);
        if(!client&&mission!=null){var t=new CompoundTag();t.putUUID("Task",mission.task);t.putUUID("Commitment",mission.commitment);t.putDouble("X",mission.center.x());t.putDouble("Y",mission.center.y());t.putDouble("Z",mission.center.z());t.putLong("CleanupUntil",mission.cleanupUntil);t.putBoolean("Returning",mission.returning);tag.put("CollectorMission",t);}
        tag.putBoolean("MissionCollecting",missionCollecting);
        if(owner!=null)tag.putUUID("TransportOwner",owner);if(unit!=null)tag.putUUID("TransportUnit",unit);
        if(parked!=null){if(client){var visual=new CompoundTag();visual.putBoolean("Expanded",parked.getBoolean("Expanded"));visual.putBoolean("Magnet",parked.getBoolean("Magnet"));tag.put("ParkedAllay",visual);}else tag.put("ParkedAllay",parked);}
        if(!filter.isEmpty())tag.put("TransportFilter",filter.save(provider));tag.putBoolean("CollectionPaused",paused);tag.putInt("TransportDoor",doorTicks);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider provider,boolean client){
        super.read(tag,provider,client);if(tag.contains("Inventory"))inventory.deserializeNBT(provider,tag.getCompound("Inventory"));
        network=tag.hasUUID("BattleNetwork")?tag.getUUID("BattleNetwork"):null;
        mission=null;missionCollecting=client&&tag.getBoolean("MissionCollecting");
        if(!client&&tag.contains("CollectorMission")){var t=tag.getCompound("CollectorMission");if(t.hasUUID("Task")&&t.hasUUID("Commitment")){mission=new CollectorMission(t.getUUID("Task"),t.getUUID("Commitment"),new net.jucent.createbattlecreatures.combat.BattleLedger.Position(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z")));mission.cleanupUntil=t.contains("CleanupUntil")?t.getLong("CleanupUntil"):-1;mission.returning=t.getBoolean("Returning");}}
        owner=tag.hasUUID("TransportOwner")?tag.getUUID("TransportOwner"):null;unit=tag.hasUUID("TransportUnit")?tag.getUUID("TransportUnit"):null;
        parked=tag.contains("ParkedAllay")?tag.getCompound("ParkedAllay"):null;cacheParkedCargo();filter=ItemStack.parseOptional(provider,tag.getCompound("TransportFilter"));
        cachedFilter=client||filter.isEmpty()?null:FilterItemStack.of(filter.copy());
        if(client)paused=tag.getBoolean("CollectionPaused");
        doorTicks=Math.max(0,Math.min(TransportRules.config.transferTicks()+2,tag.getInt("TransportDoor")));
    }
}
