package net.jucent.createbattlecreatures.bee;

import com.simibubi.create.content.fluids.potion.PotionFluidHandler;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.BattleData;
import net.jucent.createbattlecreatures.combat.CombatService;
import net.jucent.createbattlecreatures.field.FieldService;
import net.jucent.createbattlecreatures.compat.MovingStructures;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import java.util.*;
import net.jucent.createbattlecreatures.assembly.AircraftAssembly;
import net.jucent.createbattlecreatures.assembly.AssemblyComponentItem;
import net.jucent.createbattlecreatures.assembly.ComponentTargeting;
import net.jucent.createbattlecreatures.assembly.MaintenanceSession;
import net.jucent.createbattlecreatures.assembly.AircraftPose;
import net.jucent.createbattlecreatures.parrot.*;
import net.jucent.createbattlecreatures.guardian.*;

public final class MechanicalBee extends PathfinderMob {
    public static final int CARGO_SLOTS=5;
    private final MaintenanceSession maintenance=new MaintenanceSession();
    public boolean servicing(){return level().isClientSide?entityData.get(SERVICING):maintenance.active(level().getGameTime());}
    public void beginMaintenance(){retireMission();maintenance.begin(level().getGameTime(),BeeRules.config.maintenanceTicks());entityData.set(SERVICING,true);returning=false;groundPlaced=!assembled();entityData.set(DOCKED,!assembled());setNoGravity(assembled());}
    private void refreshMaintenance(){if(servicing())maintenance.begin(level().getGameTime(),BeeRules.config.maintenanceTicks());}
    @Override public float getPickRadius(){return docked()||servicing()?(isPhantom()?.9f:isGuardian()?.8f:.2f):super.getPickRadius();}
    @Override public boolean causeFallDamage(float distance,float multiplier,net.minecraft.world.damagesource.DamageSource source){return false;}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source){return isGuardian()?SoundEvents.GUARDIAN_HURT:isPhantom()?SoundEvents.PHANTOM_HURT:isParrot()?SoundEvents.PARROT_HURT:SoundEvents.BEE_HURT;}
    @Override protected float getSoundVolume(){return isGuardian()?BionicTechMod.GUARDIAN_SOUND_RANGE/16f:super.getSoundVolume();}
    public static final int NONE=0,ITEM=1,FLUID=2,BOMB=3,ROCKET=4;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PARTS=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    private static final net.minecraft.resources.ResourceLocation ARMOR_HEALTH=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create_battle_creatures","brass_backplate");
    private BeeRules.Config appliedAssemblyRules;
    private ParrotRules.Config appliedParrotRules;
    public AircraftAssembly assembly(){int parts=entityData.get(PARTS);return new AircraftAssembly(mode(),parts&3,(parts>>2)&3);}
    public boolean assembled(){return isGuardian()?guardianAssembly().complete():assembly().complete(isPhantom());}
    public double flightSpeed(){return (isParrot()?ParrotRules.config.flightSpeed():BeeRules.config.flightSpeed())*(isPhantom()&&assembly().wings()==AircraftAssembly.BRASS?BeeRules.config.brassWingSpeedMultiplier():1);}
    private void setAssembly(AircraftAssembly state){
        float fraction=getMaxHealth()>0?getHealth()/getMaxHealth():1;
        entityData.set(MODE,state.weapon());entityData.set(PARTS,state.packedParts());
        var health=getAttribute(Attributes.MAX_HEALTH);
        if(health!=null){health.removeModifier(ARMOR_HEALTH);
            double multiplier=isParrot()?ParrotRules.config.health()/health.getBaseValue():BeeRules.assemblyHealthMultiplier(isPhantom(),state.armor(),health.getBaseValue());
            if(multiplier!=1)health.addTransientModifier(new AttributeModifier(ARMOR_HEALTH,multiplier-1,AttributeModifier.Operation.ADD_MULTIPLIED_BASE));}
        setHealth(emergencyReturn&&!docked()?1:getMaxHealth()*fraction);appliedAssemblyRules=BeeRules.config;appliedParrotRules=ParrotRules.config;
    }
    private static final EntityDataAccessor<Boolean> DOCKED=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SERVICING=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> OWNER=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> BODY_KICK=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT),TAIL_KICK=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT);
    private UUID owner;
    private BlockPos home;
    private UUID homeNetwork;
    private boolean homeNetworkKnown;
    private int cooldown,viewers,sprayTicks;
    private boolean returning;
    private boolean emergencyReturn;

    private void startEmergencyReturn() {
        setHealth(1);emergencyReturn=true;
        retireMission();
        if(!servicing())approachReturn();
        clearFire();
        removeAllEffects();
    }

    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount) {
        if(isInvulnerableTo(source)||amount<=0)return false;
        if(!level().isClientSide && getHealth()-amount<=getMaxHealth()*BeeRules.config.retreatHealthFraction()) {
            setHealth(1);
            startEmergencyReturn();
            playSound(getHurtSound(source),getSoundVolume(),getVoicePitch());
            return true;
        }
        return super.hurt(source,amount);
    }

    @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return emergencyReturn||source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)||super.isInvulnerableTo(source);
    }

    @Override public void die(net.minecraft.world.damagesource.DamageSource source) {
        setHealth(1);
        startEmergencyReturn();
    }

    public void repairAtPort() {
        if(appliedAssemblyRules!=BeeRules.config||isParrot()&&appliedParrotRules!=ParrotRules.config)setAssembly(assembly());
        repairHealth((float)BeeRules.config.repairHealthPerSecond());
    }
    public void repairHealth(float amount){
        if(amount>0)heal(amount);
        if(net.jucent.createbattlecreatures.field.FlightNotice.canSortie(this))emergencyReturn=false;
    }
    public boolean refreshAssemblyRules(){if(appliedAssemblyRules!=BeeRules.config||isParrot()&&appliedParrotRules!=ParrotRules.config){setAssembly(assembly());return true;}return false;}
    public boolean needsPortRepair(){return getHealth()<getMaxHealth()||emergencyReturn;}
    public boolean emergencyReturning(){return emergencyReturn;}
    public boolean hasFlightSupplies(){return supplied();}
    public boolean hasLoadedAircraftRack(){return leftRack!=0||rightRack!=0;}
    public boolean needsRackReload(){return isPhantom()&&!hasLoadedAircraftRack()&&ammoSlot()>=0;}
    int onboardAmmo(){
        int count=(leftRack==0?0:1)+(rightRack==0?0:1);
        for(int i=0;i<cargo.getContainerSize();i++){
            var stack=cargo.getItem(i);if(acceptsAmmo(stack))count+=stack.getCount();
        }
        return count;
    }
    public boolean hasSpentLiquid(){var rule=liquid();return !tank.isEmpty()&&(rule==null||tank.getFluidAmount()<rule.amountPerPulse());}
    private UUID commitment;
    private boolean groundPlaced,redstoneSortie,landing;
    private int landingTicks;
    private int dockingAlign=6;
    private float dockingYaw,previousFold,visualFold;
    private final net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation dockingOrientation=new net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation();
    private Vec3 landingFrom;
    private Vec3 captureFrom;
    private int captureTicks,captureDuration;
    private UUID landingShip,takeoffShip;
    private final net.jucent.createbattlecreatures.combat.ScoutNavigation portNavigation=new net.jucent.createbattlecreatures.combat.ScoutNavigation(true);
    private UUID navigationShip;
    private boolean hullRouting;
    private final net.jucent.createbattlecreatures.combat.ScoutFlight portFlight=new net.jucent.createbattlecreatures.combat.ScoutFlight(new net.jucent.createbattlecreatures.combat.ScoutFlight.Point(0,0,0));
    public static net.jucent.createbattlecreatures.combat.ScoutFlight.Point flightPoint(Vec3 p){return new net.jucent.createbattlecreatures.combat.ScoutFlight.Point(p.x,p.y,p.z);}
    private static final EntityDataAccessor<Boolean> PORT_POSE=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Quaternionf> PORT_ROTATION=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.QUATERNION);
    public org.joml.Quaternionf portRotation(){return entityData.get(PORT_POSE)?new org.joml.Quaternionf(entityData.get(PORT_ROTATION)):null;}
    public org.joml.Quaternionf portRotation(float partial){return entityData.get(PORT_POSE)?dockingOrientation.sample(partial):null;}
    private org.joml.Quaternionf dockRotation(BeePortEntity p){return p.flightFrame().rotation().rotateY((float)Math.toRadians(180-p.getBlockState().getValue(BeePortBlock.FACING).toYRot()));}
    private void portPose(BeePortEntity p,float amount){
        entityData.set(PORT_POSE,true);
        entityData.set(PORT_ROTATION,net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(dockRotation(p),dockingYaw,amount));
    }
    private boolean takeoff,takeoffToData;
    private int takeoffTicks,takeoffBlockedTicks,departureNoProgress;
    private long departureNavigationTick=Long.MIN_VALUE;
    private Vec3 takeoffFrom,takeoffEnd;
    public void beginTakeoff(boolean dataFlight){
        net.jucent.createbattlecreatures.field.FlightNotice.clearAutomaticReturn(this);
        takeoff=true;takeoffToData=dataFlight;takeoffTicks=0;takeoffBlockedTicks=0;departureNoProgress=0;
        var port=port();var frame=port==null?null:port.flightFrame();
        takeoffFrom=frame==null?position():frame.local(position());takeoffEnd=takeoffFrom.add(0,2.5,0);takeoffShip=frame==null?null:frame.ship();
        dockingYaw=port==null?getYRot():port.flightYaw();dockingAlign=port==null?6:net.jucent.createbattlecreatures.assembly.DockingAnimation.alignmentTicks(dockRotation(port));
        if(port!=null)portPose(port,1);
        groundPlaced=false;noPhysics=true;entityData.set(DOCKED,false);entityData.set(LANDING_PROGRESS,1f);
    }
    private void takeoffStep(BeePortEntity port){
        getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);
        var frame=port.flightFrame();if(!port.flightAvailable())return;

        if(staleTakeoffAt(port)){
            port.releaseTraffic(this);retireMission();approachReturn();entityData.set(PORT_POSE,false);
            if(level() instanceof ServerLevel sl&&!servicing()&&!net.jucent.createbattlecreatures.field.FieldService.managed(this)){
                var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);
                data.ledger.resupplyReturns.add(getUUID());data.setDirty();
            }
            return;
        }
        if(!port.requestTraffic(this)){
            if(++takeoffBlockedTicks>=80)abortBlockedDeparture(port);
            return;
        }
        port.pulseDoor();noPhysics=true;
        if(takeoffFrom==null||!Objects.equals(takeoffShip,frame.ship())){takeoffTicks=0;takeoffFrom=frame.local(net.jucent.createbattlecreatures.compat.MovingStructures.world(this));takeoffEnd=takeoffFrom.add(0,2.5,0);takeoffShip=frame.ship();}
        int duration=net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks();
        if(!docking()){
            takeoffTicks=net.jucent.createbattlecreatures.assembly.DockingAnimation.elapsedAt(takeoffFrom,takeoffEnd,frame.local(position()),duration,dockingAlign);
            portPose(port,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(true,takeoffTicks,duration,dockingAlign));
            entityData.set(LANDING_PROGRESS,net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(true,takeoffTicks,duration,dockingAlign));
        }
        double elapsed=takeoffTicks+1,t=net.jucent.createbattlecreatures.assembly.DockingAnimation.travel(true,elapsed,duration,dockingAlign),smooth=t;
        Vec3 next=frame.transition(takeoffFrom,takeoffEnd,smooth);
        var rotation=net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(dockRotation(port),port.flightYaw(),net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(true,elapsed,duration,dockingAlign));
        float fold=net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(true,elapsed,duration,dockingAlign);
        if(!port.flightSpace(this).clearAnimation(flightPoint(position()),flightPoint(next),entityData.get(PORT_ROTATION),rotation,landingProgress(),fold)){
            if(++takeoffBlockedTicks>=80)abortBlockedDeparture(port);
            return;
        }
        takeoffBlockedTicks=0;
        takeoffTicks++;dockingYaw=port.flightYaw();portPose(port,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(true,elapsed,duration,dockingAlign));setPos(next);setYRot(port.flightYaw());yBodyRot=getYRot();yHeadRot=getYRot();entityData.set(LANDING_PROGRESS,net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(true,elapsed,duration,dockingAlign));
        if(elapsed>=net.jucent.createbattlecreatures.assembly.DockingAnimation.total(duration,dockingAlign)){entityData.set(PORT_POSE,false);takeoff=false;noPhysics=false;port.releaseTraffic(this);if(takeoffToData&&!port.completeDeparture(this))approachReturn();}
    }

    private void abortBlockedDeparture(BeePortEntity port){
        var focused=net.jucent.createbattlecreatures.field.FieldService.managed(this);
        retireMission();approachReturn();entityData.set(PORT_POSE,false);
        maintenance.end();entityData.set(SERVICING,false);
        if(port.recoverBlockedDeparture(this)){if(!isRemoved())discard();return;}
        if(focused)net.jucent.createbattlecreatures.field.FieldService.command(this,"RECALL",null,null);
    }
    private static final EntityDataAccessor<Float> LANDING_PROGRESS=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT);
    public float landingProgress(){return entityData.get(LANDING_PROGRESS);}
    public float landingProgress(float partial){return level().isClientSide?net.minecraft.util.Mth.lerp(partial,previousFold,visualFold):landingProgress();}
    public boolean docking(){return entityData.get(PORT_POSE);}
    public boolean portTransitioning(){return takeoff||landing;}
    boolean staleTakeoffAt(BeePortEntity port){return takeoff&&position().distanceToSqr(port.worldCenter())>64;}
    @Override public boolean isPushable(){return !docking()&&super.isPushable();}
    @Override public void push(Entity other){if(!docking()&&!(other instanceof MechanicalBee bee&&bee.docking()))super.push(other);}
    public void placeBy(Player p){owner=p.getUUID();entityData.set(OWNER,Optional.of(owner));home=null;homeNetwork=null;homeNetworkKnown=false;commitment=null;landing=false;takeoff=false;noPhysics=false;entityData.set(LANDING_PROGRESS,0f);landingTicks=0;returning=false;redstoneSortie=false;groundPlaced=true;entityData.set(DOCKED,true);setNoGravity(false);}
    public void attachHome(BlockPos pos){landing=false;takeoff=false;noPhysics=false;entityData.set(LANDING_PROGRESS,0f);home=pos.immutable();rememberHomeNetwork();groundPlaced=false;returning=true;entityData.set(DOCKED,false);setNoGravity(true);}
    public boolean manualSortie(){return redstoneSortie;}
    public void redstoneMission(){net.jucent.createbattlecreatures.field.FlightNotice.clearAutomaticReturn(this);commitment=null;redstoneSortie=true;returning=false;groundPlaced=false;entityData.set(DOCKED,false);}
    public void approachReturn(){releaseFireControl();takeoff=false;landing=false;noPhysics=false;entityData.set(LANDING_PROGRESS,0f);commitment=null;redstoneSortie=false;returning=true;groundPlaced=false;entityData.set(DOCKED,false);}
    public void assignment(UUID id){net.jucent.createbattlecreatures.field.FlightNotice.clearAutomaticReturn(this);releaseFireControl();commitment=id;idleUntil=0;returning=false;groundPlaced=false;landing=false;noPhysics=false;redstoneSortie=false;entityData.set(LANDING_PROGRESS,0f);entityData.set(DOCKED,false);}
    public void previewMode(int value){if(level().isClientSide)entityData.set(MODE,value);}
    public void previewReturn(int appearance){if(level().isClientSide){entityData.set(DOCKED,false);if(isGuardian())setGuardianAssembly(new GuardianAssembly(appearance&3,(appearance>>2)&3));else {entityData.set(MODE,appearance&7);entityData.set(PARTS,appearance>>3);}}}
    public void previewGuardianBeam(Vec3 end,int mode,float progress){
        if(!level().isClientSide||!isGuardian())return;
        if(mode==0){setXRot(0);setOldPosAndRot();guardianBeam(end,0,0);return;}
        var pose=GuardianPose.aim(end.subtract(position()),AircraftPose.phase(level().getGameTime()),getYRot());
        setYRot(pose.yaw());setYBodyRot(pose.yaw());setYHeadRot(pose.yaw());setXRot(pose.pitch());
        guardianBeam(end,mode,progress);
    }
    public void previewPayload(net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind,boolean loaded){
        if(level().isClientSide&&isPhantom())entityData.set(PAYLOAD,loaded?kind.ordinal()+1:0);
    }
    public boolean resupplyReturning(){return level() instanceof ServerLevel server&&net.jucent.createbattlecreatures.combat.BattleData.get(server).ledger.resupplyReturns.contains(getUUID());}
    public boolean ready(){return !resupplyReturning()&&!servicing()&&assembled()&&!emergencyReturn&&net.jucent.createbattlecreatures.field.FlightNotice.canSortie(this)&&supplied();}
    public void retireMission(){releaseFireControl();if(level() instanceof ServerLevel sl&&commitment!=null){var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);data.ledger.withdraw(commitment);data.ledger.finishReturn(commitment);data.setDirty();}commitment=null;redstoneSortie=false;}
    private void releaseFireControl(){if(level() instanceof ServerLevel sl)net.jucent.createbattlecreatures.combat.CombatService.releaseTarget(sl,getUUID());setTarget(null);guardianFocus.reset();guardianFiring=false;guardianChargeTarget=null;if(isGuardian()){entityData.set(GUARDIAN_STAGE,0);entityData.set(GUARDIAN_BEAM,0);}diveTarget=null;runStart=null;runEnd=null;runEntry=null;burstTicks=0;parrotBurst.reset();parrotHolding=false;parrotTarget=null;parrotWindup=parrotBlocked=0;flightAim=null;}
    public ItemStack recoverItem(){retireMission();var p=port();if(p!=null)p.unbind(getUUID());else if(level() instanceof ServerLevel sl&&home!=null&&MovingStructures.loadedChunk(sl,home)==null){var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);data.pendingUnbind.put(getUUID(),home.asLong());data.setDirty();}if(level() instanceof ServerLevel sl){var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);if(data.ledger.resupplyReturns.remove(getUUID()))data.setDirty();}var tag=new CompoundTag();saveWithoutId(tag);var item=aircraftItem();item.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(DroneItemData.portable(tag)));discard();return item;}
    public double recoil,previousRecoil,recoilVelocity;
    public final FluidTank tank=new FluidTank(BeeRules.config.tankCapacity(),f->BeeRules.config.fluids().containsKey(BuiltInRegistries.FLUID.getKey(f.getFluid()).toString()));
    private final SimpleContainer guardianSpent=new SimpleContainer(5);
    public final SimpleContainer cargo=new SimpleContainer(isGuardian()?1:CARGO_SLOTS){
        @Override public ListTag createTag(HolderLookup.Provider registries){
            var contents=super.createTag(registries);
            if(isGuardian())contents.addAll(guardianSpent.createTag(registries));
            return contents;
        }
        @Override public void fromTag(ListTag contents,HolderLookup.Provider registries){
            if(!isGuardian()){super.fromTag(contents,registries);return;}
            clearContent();guardianSpent.clearContent();
            for(var entry:contents){
                var stack=ItemStack.parseOptional(registries,(CompoundTag)entry);
                if(acceptsAmmo(stack))stack=addItem(stack);
                if(!stack.isEmpty())guardianSpent.addItem(stack);
            }
        }
        @Override public boolean stillValid(Player p){return MechanicalBee.this.isAlive()&&ownedBy(p)&&p.distanceToSqr(MechanicalBee.this)<64&&(isGuardian()?guardianCargoAccessible():mode()==ITEM||isPhantom());}
        @Override public void startOpen(Player p){if(!p.level().isClientSide)viewers++;}
        @Override public void stopOpen(Player p){if(!p.level().isClientSide)viewers=Math.max(0,viewers-1);}
    };
    public MechanicalBee(EntityType<? extends MechanicalBee> type,Level level){super(type,level);moveControl=new FlyingMoveControl(this,20,true){
            @Override public void tick(){
                if(AircraftPose.rests(assembled(),servicing(),groundPlaced,takeoff,landing)){
                    operation=Operation.WAIT;setSpeed(0);setXxa(0);setYya(0);setZza(0);setNoGravity(false);return;
                }
                if(servicing()){operation=Operation.WAIT;setSpeed(0);setXxa(0);setYya(0);setZza(0);return;}
                if(isParrot()&&flightAim!=null&&steerInterceptor())return;
                if(isPhantom()&&flightAim!=null){steerAircraft();}else super.tick();
                if(isGuardian()&&guardianBeam()!=0&&!returning&&!landing&&!takeoff){
                    var aim=guardianPose(0);setYRot(aim.yaw());yBodyRot=getYRot();yHeadRot=getYRot();setXRot(aim.pitch());
                }
            }
        };setNoGravity(true);setPersistenceRequired();setCanPickUpLoot(false);setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,-1);}
    public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24).add(Attributes.MOVEMENT_SPEED,.25).add(Attributes.FLYING_SPEED,.45).add(Attributes.FOLLOW_RANGE,32);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(PORT_POSE,false);b.define(PORT_ROTATION,new org.joml.Quaternionf());b.define(PARROT_MOUTH,0f);b.define(PARROT_HEAD_YAW,0f);b.define(PARROT_HEAD_PITCH,0f);b.define(FIRED_KIND,0);b.define(RIGHT_PAYLOAD,0);b.define(AIR_PITCH,0f);b.define(PAYLOAD,0);b.define(MODE,isGuardian()?ITEM:NONE);b.define(GUARDIAN_STAGE,0);b.define(GUARDIAN_HEAD,0);b.define(GUARDIAN_LENS,0);b.define(GUARDIAN_BEAM,0);b.define(GUARDIAN_AIM,new org.joml.Vector3f());b.define(GUARDIAN_PROGRESS,0f);b.define(PARTS,0);b.define(DOCKED,true);b.define(SERVICING,false);b.define(LANDING_PROGRESS,0f);b.define(OWNER,Optional.empty());b.define(BODY_KICK,4f);b.define(TAIL_KICK,11f);}
    @Override protected PathNavigation createNavigation(Level l){return new LoadedFlyingNavigation(this,l);}

    @Override public boolean onClimbable(){return false;}
    public int mode(){return entityData.get(MODE);}
    public boolean docked(){return entityData.get(DOCKED);}
    public boolean restingPose(){return docked()&&!(servicing()&&assembled());}
    public float bodyKick(){return entityData.get(BODY_KICK);}
    public float tailKick(){return entityData.get(TAIL_KICK);}
    public boolean spraying(){return sprayTicks>0;}
    public boolean ownedBy(Player p){return BeeRules.mayOperate(owner(),p.getUUID());}
    public UUID owner(){return entityData.get(OWNER).orElse(owner);}
    public BlockPos home(){return home;}
    public Vec3 homeFlightPoint(){if(home==null)return null;var p=port();var frame=p==null?net.jucent.createbattlecreatures.compat.MovingStructures.frame(level(),home):p.flightFrame();return frame.valid()?frame.point(home,0,2,0):null;}
    public void bind(Player p,BlockPos at){owner=p.getUUID();entityData.set(OWNER,Optional.of(owner));home=at.immutable();rememberHomeNetwork();}
    public void bindDelivery(UUID owner,BlockPos port){this.owner=owner;entityData.set(OWNER,Optional.of(owner));attachHome(port);}
    public boolean enemy(Entity entity){
        if(owner==null||!(entity instanceof LivingEntity target)||!(level() instanceof ServerLevel server))return false;
        if(net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this)||net.jucent.createbattlecreatures.field.FieldService.retainedFocus(this,target.getUUID()))return entity!=this&&target.isAlive()&&!target.isSpectator();
        var homePort=port();
        var station=homePort==null||homePort.network==null?null:net.jucent.createbattlecreatures.combat.CombatService.station(server,homePort.network);
        return net.jucent.createbattlecreatures.combat.CombatService.enemy(target,owner,server,station==null?null:station.filterRules());
    }
    private void rememberHomeNetwork(){if(level() instanceof ServerLevel sl&&home!=null&&MovingStructures.loadedBlockEntity(sl,home) instanceof BeePortEntity p){homeNetwork=p.network;homeNetworkKnown=true;}}
    public boolean homeNetworkKnown(){rememberHomeNetwork();return homeNetworkKnown;}
    public UUID homeNetwork(){rememberHomeNetwork();return homeNetwork;}
    private BeePortEntity port(){if(!(level() instanceof ServerLevel sl)||home==null)return null;if(MovingStructures.loadedBlockEntity(sl,home) instanceof BeePortEntity p&&p.bound(getUUID())){homeNetwork=p.network;homeNetworkKnown=true;return p;}return null;}
    private long nextHomeRecoveryTick=Long.MIN_VALUE;

    public BeePortEntity recoverHomePort(){
        if(!(level() instanceof ServerLevel server))return null;
        if(home!=null&&MovingStructures.loadedChunk(server,home)==null)return null;
        var previous=port();if(previous!=null&&previous.accepts(this))return previous;
        long now=server.getGameTime();if(now<nextHomeRecoveryTick)return null;
        nextHomeRecoveryTick=now+net.jucent.createbattlecreatures.combat.CombatRules.config.homeSearchTicks();
        var replacement=net.jucent.createbattlecreatures.combat.CombatService.findPort(server,this);
        if(replacement==null||!replacement.bind(this))return null;
        if(previous!=null&&previous!=replacement)previous.unbind(getUUID());
        attachHome(replacement.getBlockPos());return replacement;
    }
    private static final EntityDataAccessor<Float> PARROT_MOUTH=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT),PARROT_HEAD_YAW=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT),PARROT_HEAD_PITCH=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT);
    public boolean isGuardian(){return getType()==net.jucent.createbattlecreatures.BionicTechMod.GUARDIAN_TYPE.get();}
    public boolean isParrot(){return getType()==net.jucent.createbattlecreatures.BionicTechMod.PARROT_TYPE.get();}
    public int supportMode(){return isGuardian()?net.jucent.createbattlecreatures.combat.SupportCatalog.guardianMode(guardianAssembly()):isParrot()?6:mode();}
    public float parrotMouth(){return entityData.get(PARROT_MOUTH);}
    public float parrotHeadYaw(){return entityData.get(PARROT_HEAD_YAW);}
    public float parrotHeadPitch(){return entityData.get(PARROT_HEAD_PITCH);}
    private BeeRules.Bullet bullet(ItemStack stack){if(isGuardian())return new BeeRules.Bullet((guardianAssembly().head()==2?GuardianRules.config.sustainedDamage():guardianAssembly().head()==3?GuardianRules.config.breachingDamage():GuardianRules.config.burstDamage())*guardianAssembly().damageMultiplier(),GuardianRules.config.recoveryTicks(),GuardianRules.config.range(),0,0,0,1,1);if(!isParrot())return BeeAmmo.rule(stack);var c=ParrotRules.config;return new BeeRules.Bullet(c.damage(),c.intervalTicks(),c.range(),0,.1,0,1,1);}
    public boolean isPhantom(){return getType()==net.jucent.createbattlecreatures.BionicTechMod.PHANTOM_TYPE.get();}
    public void setAircraftLoadout(int mode){if(isPhantom()&&(mode==BOMB||mode==ROCKET))setAssembly(new AircraftAssembly(mode,AircraftAssembly.ANDESITE,AircraftAssembly.ANDESITE));}
    public ItemStack aircraftItem(){return new ItemStack(isGuardian()?net.jucent.createbattlecreatures.BionicTechMod.MECHANICAL_GUARDIAN.get():isParrot()?net.jucent.createbattlecreatures.BionicTechMod.MECHANICAL_PARROT.get():isPhantom()?net.jucent.createbattlecreatures.BionicTechMod.MECHANICAL_PHANTOM.get():net.jucent.createbattlecreatures.BionicTechMod.MECHANICAL_BEE.get());}
    public boolean acceptsAmmo(ItemStack stack){if(isGuardian())return stack.is(net.jucent.createbattlecreatures.BionicTechMod.REDSTONE_ENERGY_CELL.get());if(isParrot())return mode()==ITEM&&stack.is(net.jucent.createbattlecreatures.BionicTechMod.BEE_DART.get())&&BeeAmmo.rule(stack)!=null;if(!isPhantom())return mode()==ITEM&&BeeAmmo.rule(stack)!=null;if(mode()!=BOMB&&mode()!=ROCKET)return false;var kind=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(stack);return kind!=null&&((mode()==BOMB)==kind.isBomb());}
    public boolean acceptsSupply(ItemStack stack){return acceptsAmmo(stack);}
    private double weaponRange(){int slot=ammoSlot();if(isPhantom()){int rack=leftRack!=0?leftRack:rightRack;return rack!=0?net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[rack-1].profile().range():slot<0?0:net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(cargo.getItem(slot)).profile().range();}return mode()==ITEM?bullet(cargo.getItem(slot)).range():liquid().range();}
    public double attackRange(){return supplied()?(isGuardian()?GuardianRules.config.range():weaponRange()):0;}
    public double plannedDamage(){
        if(!supplied())return 1;
        if(isPhantom()){int rack=leftRack!=0?leftRack:rightRack;var kind=rack!=0?net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[rack-1]:net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(cargo.getItem(ammoSlot()));return kind.profile().damage()*(mode()==ROCKET?2:1);}
        return mode()==ITEM?bullet(cargo.getItem(ammoSlot())).damage():Math.max(1,liquid().damage());
    }
    private int ammoSlot(){for(int i=0;i<cargo.getContainerSize();i++)if(acceptsAmmo(cargo.getItem(i)))return i;return -1;}
    private BeeRules.Liquid liquid(){return tank.isEmpty()?null:BeeRules.config.fluids().get(BuiltInRegistries.FLUID.getKey(tank.getFluid().getFluid()).toString());}
    public void clearSpentLiquid(){var rule=liquid();if(!tank.isEmpty()&&(rule==null||tank.getFluidAmount()<rule.amountPerPulse()))tank.setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);}
    private long idleUntil;
    private boolean supplied(){if(!assembled())return false;if(isGuardian()&&guardianAssembly().head()!=GuardianAssembly.BURST&&guardianEnergy.active())return true;if(isPhantom()&&(leftRack!=0||rightRack!=0))return true;if(mode()==ITEM||isPhantom()){int slot=ammoSlot();return slot>=0;}var f=liquid();return mode()==FLUID&&f!=null&&tank.getFluidAmount()>=f.amountPerPulse();}
    @Override protected void customServerAiStep(){
        var projected=net.jucent.createbattlecreatures.compat.MovingStructures.world(this);if(!projected.equals(position())){setPos(projected);getNavigation().stop();}
        super.customServerAiStep();if(!takeoff&&!landing)entityData.set(PORT_POSE,false);flightAim=null;rocketAiming=false;if(isGuardian()&&level().getGameTime()>=guardianFlashUntil)entityData.set(GUARDIAN_BEAM,0);
        if(isParrot()){
            entityData.set(PARROT_MOUTH,Math.max(0,parrotMouth()-.25f));
            if(getTarget()==null&&!net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this)){parrotWindup=0;entityData.set(PARROT_HEAD_YAW,net.minecraft.util.Mth.approach(parrotHeadYaw(),0,8));entityData.set(PARROT_HEAD_PITCH,net.minecraft.util.Mth.approach(parrotHeadPitch(),0,8));}
        }if(!(level() instanceof ServerLevel sl)||owner==null)return;
        if(net.jucent.createbattlecreatures.assembly.MachineDelivery.tick(sl,this))return;
        if(servicing()){
            var servicePort=port();
            if(takeoff&&servicePort!=null){takeoffStep(servicePort);return;}
            takeoff=false;noPhysics=false;setTarget(null);setXRot(0);
            if(!assembled()){restOnGround();return;}
            entityData.set(DOCKED,false);setNoGravity(true);getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;
        }
        if(maintenance.pending()){
            if(viewers>0){maintenance.begin(sl.getGameTime(),BeeRules.config.maintenanceTicks());return;}
            maintenance.end();entityData.set(SERVICING,false);if(assembled()){if(net.jucent.createbattlecreatures.field.FieldService.managed(this))net.jucent.createbattlecreatures.field.FieldService.command(this,"RECALL",null,null);approachReturn();}
        }
        var cfg=BeeRules.config;var combat=net.jucent.createbattlecreatures.combat.CombatRules.config;
        if(cooldown>0)cooldown--;
        if(isGuardian()&&getTarget()==null&&!net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this)){guardianFocus.reset();guardianRamp.reset();guardianFiring=false;guardianChargeTarget=null;entityData.set(GUARDIAN_STAGE,0);entityData.set(GUARDIAN_PROGRESS,0f);if(sl.getGameTime()>=guardianFlashUntil)entityData.set(GUARDIAN_BEAM,0);}
        if(viewers>0){getNavigation().stop();setDeltaMovement(Vec3.ZERO);setTarget(null);return;}
        if(!assembled()){restOnGround();return;}
        if(net.jucent.createbattlecreatures.field.FieldService.managed(this)){
            var fieldPort=port();if(takeoff&&fieldPort!=null){takeoffStep(fieldPort);return;}
            fieldStep();return;
        }
        var p=port();
        if(emergencyReturn) {
            clearFire();
            if(p!=null&&!p.accepts(this)){p.unbind(getUUID());home=null;p=null;}
            if(p==null && (tickCount+getId())%combat.homeSearchTicks()==0) {
                var candidate=net.jucent.createbattlecreatures.combat.CombatService.findPort(sl,this);
                if(candidate!=null&&candidate.bind(this)){
                    if(home!=null&&MovingStructures.loadedChunk(sl,home)==null){
                        var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);
                        data.pendingUnbind.put(getUUID(),home.asLong());data.setDirty();
                    }
                    attachHome(candidate.getBlockPos());p=candidate;
                }
            }
            if(p==null){setNoGravity(true);getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}
            if(landing)landAt(p);else returnData(p);
            return;
        }
        if(mode()==NONE){restOnGround();return;}
        if(p!=null&&!p.accepts(this)){p.unbind(getUUID());home=null;p=null;landing=false;noPhysics=false;}
        if(home==null||p==null&&MovingStructures.loadedChunk(sl,home)!=null){

            boolean firstPlacementSearch=home==null&&groundPlaced&&(tickCount==1||tickCount==5);
            if(firstPlacementSearch||(tickCount+getId())%combat.homeSearchTicks()==0){var candidate=net.jucent.createbattlecreatures.combat.CombatService.findPort(sl,this);if(candidate!=null&&candidate.bind(this)){attachHome(candidate.getBlockPos());p=candidate;}}
            if(p==null){restOnGround();return;}
        }
        if(p==null||!p.flightAvailable()){getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}
        if(resupplyReturning()){
            if(takeoff){retireMission();approachReturn();}
            if(landing)landAt(p);else returnData(p);
            return;
        }
        var canonical=net.jucent.createbattlecreatures.combat.BattleData.get(sl).ledger.current(getUUID());if(canonical!=null&&!canonical.id.equals(commitment)&&!takeoff)assignment(canonical.id);
        if(takeoff){takeoffStep(p);return;}
        if(returning&&!emergencyReturn&&ready()&&!p.redstoneMode&&tickCount%combat.updateTicks()==0){UUID next=net.jucent.createbattlecreatures.combat.CombatService.reassign(sl,this,p,commitment);if(next!=null){assignment(next);return;}}
        if(landing){landAt(p);return;}
        if(commitment==null&&!redstoneSortie){
            if(!returning&&ready()&&idleUntil>sl.getGameTime()){
                if(tickCount%combat.updateTicks()==0){UUID next=net.jucent.createbattlecreatures.combat.CombatService.reassign(sl,this,p,null);if(next!=null){assignment(next);idleUntil=0;return;}}
                if(isPhantom()&&runEnd!=null&&distanceToSqr(runEnd)>9){flightAim=runEnd;return;}
                if(isGuardian()){guardianStandby(p.worldCenter());return;}
                getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;
            }
            approachPort(p);return;
        }

        if(!supplied()){returnData(p);return;}
        if(redstoneSortie){
            if(!p.redstoneMode||!p.powered()){returnData(p);return;}
            if((tickCount+getId())%cfg.scanIntervalTicks()==0){var marked=p.network==null?null:net.jucent.createbattlecreatures.combat.CombatService.targetFor(sl,p.network,this,getTarget());setTarget(marked!=null?marked:selfDefenseTarget());}
            if(getTarget()!=null&&enemy(getTarget()))engage(getTarget());
            else if(isGuardian()){if((tickCount+getId())%cfg.navigationIntervalTicks()==0){var station=p.network==null?null:net.jucent.createbattlecreatures.combat.CombatService.station(sl,p.network);guardianStandby(station==null?p.worldCenter():station.worldCenter());}}
            else if(isPhantom()||tickCount%cfg.navigationIntervalTicks()==0){var station=p.network==null?null:net.jucent.createbattlecreatures.combat.CombatService.station(sl,p.network);Vec3 center=station==null?p.worldCenter():station.worldCenter();double phase=tickCount*.02;if(isPhantom()){double altitude=mode()==BOMB?net.jucent.createbattlecreatures.ordnance.OrdnanceRules.config.aerialBomb().cruiseHeight():net.jucent.createbattlecreatures.ordnance.OrdnanceRules.config.incendiaryRocket().cruiseHeight();flightAim=center.add(Math.cos(phase)*cfg.defenseRadius(),altitude,Math.sin(phase)*cfg.defenseRadius());}else moveLoaded(center.add(Math.cos(phase)*cfg.defenseRadius(),3,Math.sin(phase)*cfg.defenseRadius()));}
            return;
        }
        var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);var promise=data.ledger.commitments.get(commitment);var task=promise==null?null:data.ledger.tasks.get(promise.task);
        if(task!=null&&task.patrol){followReconPatrol(sl,p,data,promise,task);return;}
        var recon=task==null?null:net.jucent.createbattlecreatures.combat.CombatService.station(sl,task.station);
        if(recon!=null&&recon.followsPatrol(task)){returnData(p);return;}
        if(p.redstoneMode&&(task==null||task.priority!=2)){if(p.powered()){data.ledger.withdraw(commitment);data.ledger.finishReturn(commitment);commitment=null;redstoneSortie=true;data.setDirty();return;}returnData(p);return;}
        if(task!=null&&!task.open()){UUID next=net.jucent.createbattlecreatures.combat.CombatService.reassign(sl,this,p,commitment);if(next!=null){commitment=next;return;}}
        if((task==null||!task.open())&&ready()&&!p.redstoneMode){
            if(commitment!=null){data.ledger.withdraw(commitment);data.ledger.finishReturn(commitment);data.setDirty();}
            commitment=null;returning=false;idleUntil=sl.getGameTime()+cfg.airborneIdleTicks();setTarget(null);return;
        }
        if(promise==null||task==null||!task.open()||task.phase==net.jucent.createbattlecreatures.combat.BattleLedger.Phase.PAUSED||promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.RETURNING||promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EXPIRED){returnData(p);return;}
        if(promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE&&!data.ledger.rallyReady(commitment,sl.getGameTime())){
            setTarget(null);navigateHull(p,p.holdingPoint(this),Math.min(.4,FlightTravel.speed(this)),false);data.setDirty();return;
        }
        if(promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE){
            LivingEntity nearby=null;
            if((tickCount+getId())%cfg.scanIntervalTicks()==0)nearby=net.jucent.createbattlecreatures.combat.CombatService.targetForTask(sl,task,this,true);
            if(nearby!=null){data.ledger.arrive(commitment,sl.getGameTime());data.setDirty();setTarget(nearby);engage(nearby);return;}
            var at=task.anchor;Vec3 destination=new Vec3(at.x(),at.y()+(isGuardian()?GuardianRules.config.cruiseHeight():isParrot()?ParrotRules.config.cruiseHeight():cfg.flightHeight()),at.z());
            if(!FlightVisibility.observed(sl,position(),getType())||tickCount%cfg.navigationIntervalTicks()==0&&!FlightTravel.physicalRoute(sl,position(),destination)){p.virtualDeparture(this,task,commitment);return;}
            if(distanceToSqr(destination)<16){if(!data.ledger.arrive(commitment,sl.getGameTime())){returnData(p);return;}data.setDirty();}else{if(shipDeparture(p)||tickCount%cfg.navigationIntervalTicks()==0)moveLoaded(destination);return;}}
        if((tickCount+getId())%cfg.scanIntervalTicks()==0){var chosen=net.jucent.createbattlecreatures.combat.CombatService.targetForTask(sl,task,this,false);setTarget(chosen!=null?chosen:selfDefenseTarget());}
        if(getTarget()!=null&&enemy(getTarget()))engage(getTarget());
        else if(isGuardian())guardianStandby(new Vec3(task.anchor.x(),task.anchor.y(),task.anchor.z()));
    }
    private void followReconPatrol(ServerLevel level,BeePortEntity port,
            net.jucent.createbattlecreatures.combat.BattleData data,
            net.jucent.createbattlecreatures.combat.BattleLedger.Commitment promise,
            net.jucent.createbattlecreatures.combat.BattleLedger.Task task){
        var station=net.jucent.createbattlecreatures.combat.CombatService.station(level,task.station);
        var at=station==null?null:station.patrolLeader(station.slotOf(task));
        if(!task.open()||!promise.occupies()||port.redstoneMode||!task.network.equals(port.network)||at==null
            ||!level.isPositionEntityTicking(BlockPos.containing(at.x(),at.y(),at.z()))){
            data.ledger.resupplyReturns.add(getUUID());data.setDirty();returnData(port);return;
        }
        var cfg=BeeRules.config;long now=level.getGameTime();
        boolean enRoute=promise.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE;
        if(enRoute&&!data.ledger.rallyReady(commitment,now)){
            setTarget(null);navigateHull(port,port.holdingPoint(this),Math.min(.4,FlightTravel.speed(this)),false);data.setDirty();return;
        }

        int lane=Math.floorMod(getUUID().hashCode(),24);
        double angle=(lane%8)*Math.PI/4,radius=3+2*(lane/8);
        Vec3 leader=new Vec3(at.x(),at.y(),at.z());
        Vec3 destination=leader.add(Math.cos(angle)*radius,2+lane%3,Math.sin(angle)*radius);
        if(!loadedArea(destination,0))destination=leader;
        var current=getTarget();
        if(current!=null&&(!enemy(current)||!net.jucent.createbattlecreatures.combat.CombatService.patrolTargetValid(level,task,current)))releaseFireControl();
        if((tickCount+getId())%cfg.scanIntervalTicks()==0){
            var chosen=net.jucent.createbattlecreatures.combat.CombatService.targetForTask(level,task,this,enRoute);
            if(chosen==null&&getTarget()!=null)releaseFireControl();else setTarget(chosen);
        }
        boolean highEscort=getTarget()==null&&isPhantom()&&leftRack==net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.ARMOR_PIERCING_BOMB.ordinal()+1;
        if(highEscort)destination=abovePatrolCanopy(level,destination);
        if(enRoute&&(getTarget()!=null||distanceToSqr(destination)<16)){
            if(!data.ledger.arrive(commitment,now)){returnData(port);return;}data.setDirty();
        }
        if(getTarget()!=null){engage(getTarget());return;}
        if(highEscort){flightAim=destination;return;}
        if(shipDeparture(port)||(tickCount+getId())%cfg.navigationIntervalTicks()==0){
            if(distanceToSqr(destination)>2.25)moveLoaded(destination);else getNavigation().stop();
        }
    }
    private Vec3 abovePatrolCanopy(ServerLevel level,Vec3 destination){
        double y=destination.y;
        double width=getBbWidth()/2+.025;
        for(int x=-1;x<=1;x+=2)for(int z=-1;z<=1;z+=2){
            var at=BlockPos.containing(destination.x+x*width,0,destination.z+z*width);
            var chunk=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
            if(chunk!=null)y=Math.max(y,chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,at.getX()&15,at.getZ()&15)+5);
        }
        return new Vec3(destination.x,Math.min(y,level.getMaxBuildHeight()-getBbHeight()-1),destination.z);
    }
    private LivingEntity selfDefenseTarget(){double radius=isParrot()?attackRange():BeeRules.config.defenseRadius();var area=getBoundingBox().inflate(radius,isGuardian()?Math.max(radius,GuardianRules.config.cruiseHeight()+4):radius,radius);return net.jucent.createbattlecreatures.combat.CombatService.chooseTarget((ServerLevel)level(),this,level().getEntitiesOfClass(LivingEntity.class,area,e->enemy(e)&&(!isParrot()||distanceToSqr(e)<=radius*radius&&Interception.flying(e)&&loadedArea(e.getEyePosition(),0))&&hasLineOfSight(e)),getTarget());}
    private void fieldStep(){
        var plan=net.jucent.createbattlecreatures.field.FieldService.plan(this,emergencyReturn);if(plan==null)return;
        boolean moving=net.jucent.createbattlecreatures.field.FieldService.directedMove(this);
        boolean needsResupply=!moving&&!plan.returning()&&!supplied()&&!net.jucent.createbattlecreatures.field.FieldService.awaitingFocusReturn(this);
        returning=plan.returning()||needsResupply;
        if(returning&&!net.jucent.createbattlecreatures.field.FieldService.linked(this)){
            var server=(ServerLevel)level();
            setTarget(null);clearFire();groundPlaced=false;takeoff=false;entityData.set(DOCKED,false);setNoGravity(true);
            var returnPort=recoverHomePort();
            if(home==null){getNavigation().stop();return;}
            Vec3 destination=homeFlightPoint();
            if(destination==null){getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}
            if(needsResupply){net.jucent.createbattlecreatures.field.FlightNotice.automaticReturn(this,false,destination,owner());net.jucent.createbattlecreatures.field.FieldService.command(this,"RECALL",null,null);}
            if(!landing&&tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.transfer(this,destination))return;
            if(returnPort!=null){
                if(landing)landAt(returnPort);else approachPort(returnPort);
            }else{getNavigation().stop();setDeltaMovement(Vec3.ZERO);}
            return;
        }
        groundPlaced=false;takeoff=false;landing=false;noPhysics=false;entityData.set(DOCKED,false);setNoGravity(true);
        if(!plan.available()){setTarget(null);clearFire();getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}
        if(returning){
            setTarget(null);clearFire();
            Vec3 destination=net.jucent.createbattlecreatures.field.FieldService.linked(this)?net.jucent.createbattlecreatures.field.FieldService.returnDestination(plan):home==null?null:homeFlightPoint();
            if(needsResupply&&destination!=null){net.jucent.createbattlecreatures.field.FlightNotice.automaticReturn(this,false,destination,owner());net.jucent.createbattlecreatures.field.FieldService.command(this,"RECALL",null,null);}
            if(destination!=null&&plan.source()!=null&&plan.source().item()!=null&&tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.recallToCarriedBox(this,destination))return;
            if(destination!=null&&tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.transfer(this,destination))return;
            if(net.jucent.createbattlecreatures.field.FieldService.dock(this,plan))return;
            steerField(destination,FlightTravel.speed(this),true);
            return;
        }
        if(net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this)){
            if(plan.focus()==null){setTarget(null);clearFire();return;}
            if(tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.transfer(this,plan.goal()))return;
            if(plan.target()==null&&net.jucent.createbattlecreatures.field.FieldService.entityFocus(this)){
                setTarget(null);clearFire();guardianFocus.reset();guardianRamp.reset();guardianFiring=false;if(isGuardian())guardianBeam(plan.focus(),0,0);
                if(tickCount%BeeRules.config.navigationIntervalTicks()==0&&distanceToSqr(plan.goal())>4)moveLoaded(plan.goal());
                return;
            }
            setTarget(plan.target());engage(new WeaponAim(plan.focus(),plan.focusId(),plan.target()));return;
        }
        if(moving){
            flightAim=null;
            parrotHolding=false;
            if(tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.transfer(this,plan.goal()))return;
            if(distanceToSqr(plan.goal())>.49)steerField(plan.goal(),isParrot()?ParrotRules.config.combatSpeed():Math.min(.65,flightSpeed()*.25),false);
            else {getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);}
            engageWhileMoving(plan.cease()?null:plan.target());
            return;
        }
        boolean cease=plan.cease();
        LivingEntity target=cease?null:plan.target();
        if(target==null&&!cease&&getTarget()!=null&&getTarget().isAlive()&&enemy(getTarget())&&getTarget().distanceToSqr(plan.goal())<96*96&&guardianFocus.holds(getTarget().getUUID(),level().getGameTime()))target=getTarget();
        if(target==null&&!cease&&(tickCount+getId())%BeeRules.config.scanIntervalTicks()==0){target=selfDefenseTarget();if(target!=null&&target.distanceToSqr(plan.goal())>96*96)target=null;}
        if(target==null&&!cease&&getTarget()!=null&&getTarget().isAlive()&&enemy(getTarget())&&getTarget().distanceToSqr(plan.goal())<96*96)target=getTarget();
        setTarget(target);if(target!=null){engage(target);return;}clearFire();
        if(tickCount%5==0&&net.jucent.createbattlecreatures.field.FieldTransit.transfer(this,plan.goal()))return;
        if(isGuardian()&&!plan.cease()){guardianStandby(plan.goal().add(0,-3,0));return;}
        setXRot(net.minecraft.util.Mth.approach(getXRot(),0,8));
        if(distanceToSqr(plan.goal())>2)steerField(plan.goal(),isParrot()?ParrotRules.config.combatSpeed():Math.min(.65,flightSpeed()*.25),true);
        else {getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);}
    }
    private void engageWhileMoving(LivingEntity target){
        double range=attackRange();
        if(target==null||range<=0||!enemy(target)||!isGuardian()&&distanceToSqr(target)>range*range){
            if(getTarget()!=null)releaseFireControl();
            return;
        }
        setTarget(target);
        var aim=new WeaponAim(target.getBoundingBox().getCenter(),target.getUUID(),target);
        if(isGuardian()){engageGuardian(aim,true);return;}
        if(isParrot()){aimInterceptor(aim,ParrotRules.config,(ServerLevel)level(),true);return;}
        if(cooldown>0||!hasLineOfSight(target))return;
        Vec3 delta=aim.point().subtract(getEyePosition());
        float bearing=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
        if(isPhantom()){
            if(mode()==BOMB?delta.y>=-.5||delta.horizontalDistance()>-delta.y:Math.abs(net.minecraft.util.Mth.wrapDegrees(bearing-getYRot()))>45)return;
            int rack=leftRack!=0?leftRack:rightRack;
            if(rack==0)return;
            var kind=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[rack-1];
            Vec3 shot=aircraftShot(aim,kind);
            if(shot!=null&&fireAircraft(kind,shot))cooldown=kind.profile().intervalTicks();
        }else{
            setYRot(bearing);yBodyRot=bearing;yHeadRot=bearing;
            setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
            fire(aim,range);
        }
    }
    public boolean canEngageMoveTarget(LivingEntity target){
        double distance=distanceToSqr(target),range=attackRange();
        if(range<=0||!enemy(target))return false;
        return isGuardian()?GuardianPose.inRange(distance,range)&&(guardianBreaching()||hasLineOfSight(target))
            :distance<=range*range&&hasLineOfSight(target);
    }
    private void guardianStandby(Vec3 anchor){
        if((tickCount+getId())%BeeRules.config.navigationIntervalTicks()!=0)return;
        Vec3 base=anchor.add(0,1,0);
        double y=Math.min(anchor.y+GuardianRules.config.cruiseHeight(),level().getMaxBuildHeight()-getBbHeight()-1);
        if(y<base.y||!loadedArea(base,0)){getNavigation().stop();return;}
        Vec3 hover=new Vec3(base.x,y,base.z);
        var ceiling=level().clip(new ClipContext(base,hover,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        if(ceiling.getType()!=HitResult.Type.MISS)hover=new Vec3(base.x,Math.max(base.y,ceiling.getLocation().y-getBbHeight()-.25),base.z);
        if(distanceToSqr(hover)<=2||!level().noCollision(this,getBoundingBox().move(hover.subtract(position())))){
            getNavigation().stop();setDeltaMovement(Vec3.ZERO);
        }else moveLoaded(hover);
    }
    private void restOnGround(){
        groundPlaced=true;takeoff=false;landing=false;noPhysics=false;flightAim=null;
        entityData.set(DOCKED,true);entityData.set(LANDING_PROGRESS,0f);entityData.set(AIR_PITCH,0f);
        setNoGravity(false);setTarget(null);setXRot(0);getNavigation().stop();
        setSpeed(0);setXxa(0);setYya(0);setZza(0);
        setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
    }
    private static final EntityDataAccessor<Float> AIR_PITCH=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> PAYLOAD=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    public float aircraftPitch(){return entityData.get(AIR_PITCH);}
    private float flightBank,previousFlightBank,clientFlightYaw,clientTurnRate,clientFlightPitch,previousFlightPitch;
    public float flightBank(float partial){return net.minecraft.util.Mth.lerp(partial,previousFlightBank,flightBank);}
    public float aircraftPitch(float partial){return level().isClientSide?net.minecraft.util.Mth.lerp(partial,previousFlightPitch,clientFlightPitch):aircraftPitch();}
    private void tickFlightAttitude(){
        previousFlightBank=flightBank;previousFlightPitch=clientFlightPitch;
        float turn=tickCount<=1?0:net.minecraft.util.Mth.wrapDegrees(getYRot()-clientFlightYaw);clientFlightYaw=getYRot();
        clientTurnRate=net.minecraft.util.Mth.lerp(.25f,clientTurnRate,turn);
        float bank=docked()||docking()||servicing()||isGuardian()&&guardianBeam()!=0?0:net.minecraft.util.Mth.clamp(-clientTurnRate*2.5f,-22,22);
        flightBank=net.minecraft.util.Mth.approach(flightBank,bank,3);
        clientFlightPitch=net.minecraft.util.Mth.approach(clientFlightPitch,aircraftPitch(),4);
    }
    public int payloadKind(){return entityData.get(PAYLOAD);}
    public int shotAnimationTicks;
    public boolean shotRight;
    private static final EntityDataAccessor<Integer> FIRED_KIND=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    public int firedKind(){return entityData.get(FIRED_KIND);}
    private static final EntityDataAccessor<Integer> RIGHT_PAYLOAD=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    public int rightPayloadKind(){return entityData.get(RIGHT_PAYLOAD);}
    private int lastPayloadKind;
    public int visualPayloadKind(){return payloadKind()!=0?payloadKind():shotAnimationTicks>0?lastPayloadKind:0;}
    private int divePhase;
    private Vec3 runStart,runEnd,runEntry,releasePoint,runCenter;
    private boolean piercingPass;
    private boolean flankAttack;
    private Vec3 committedRocketAim;
    private int runTicks;
    private int leftRack,rightRack,reloadTicks,burstTicks;
    private Vec3 flightAim,escapeDirection;
    private void syncPayload(){entityData.set(PAYLOAD,leftRack);entityData.set(RIGHT_PAYLOAD,rightRack);}
    public void reloadAircraft(int elapsedTicks){
        if(!isPhantom()||!assembled()||viewers>0)return;
        if(leftRack!=0||rightRack!=0){reloadTicks=0;syncPayload();return;}
        int slot=ammoSlot();
        if(slot<0){reloadTicks=0;syncPayload();return;}
        var kind=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(cargo.getItem(slot));
        if((reloadTicks+=elapsedTicks)>=kind.profile().reloadTicks()){
            if(leftRack==0)leftRack=kind.ordinal()+1;else rightRack=kind.ordinal()+1;
            cargo.removeItem(slot,1);
            if(mode()==ROCKET){int next=ammoSlot();if(next>=0){var second=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(cargo.getItem(next));rightRack=second.ordinal()+1;cargo.removeItem(next,1);}}reloadTicks=0;
        }
        syncPayload();
    }
    private boolean rocketAiming;
    private static final int ATTACK_STALL_TICKS=100;
    private static final double ATTACK_STALL_DISTANCE_SQR=.75*.75;
    private boolean attackSteering;
    private Vec3 attackProgressAnchor;
    private int attackStallTicks;

    private void checkAttackStall(ServerLevel level,Vec3 before){
        if(!attackSteering||returning||takeoff||landing||!isAlive()){
            attackProgressAnchor=null;attackStallTicks=0;return;
        }

        if(attackProgressAnchor==null)attackProgressAnchor=before;
        if(position().distanceToSqr(attackProgressAnchor)>=ATTACK_STALL_DISTANCE_SQR){
            attackProgressAnchor=position();attackStallTicks=0;return;
        }
        if(++attackStallTicks<ATTACK_STALL_TICKS)return;
        attackProgressAnchor=null;attackStallTicks=0;
        if(diveTarget!=null)CombatService.deferTarget(level,getUUID(),diveTarget);
        boolean field=FieldService.managed(this);
        if(!field){

            var data=BattleData.get(level);data.ledger.resupplyReturns.add(getUUID());data.setDirty();
        }
        retireMission();approachReturn();
        if(field)FieldService.command(this,"RECALL",null,null);
        hullRouting=false;portNavigation.reset();getNavigation().stop();setDeltaMovement(Vec3.ZERO);
    }
    private void steerAircraft(){
        boolean aiming=rocketAiming;rocketAiming=false;
        float aimYaw=getYRot(),aimPitch=getXRot();
        getNavigation().stop();xxa=0;yya=0;zza=0;setSpeed(0);
        Vec3 delta=flightAim.subtract(position());
        if(delta.lengthSqr()<.25){setDeltaMovement(getDeltaMovement().scale(.8));attackSteering=false;return;}
        var homePort=port();var space=navigationSpace(homePort);
        Vec3 probe=position().add(delta.scale(Math.min(1,4/delta.length())));
        if(hullRouting||!space.clear(flightPoint(position()),flightPoint(probe))){
            hullRouting=true;
            if(navigateHull(homePort,flightAim,Math.min(.65,flightSpeed()*.25),false))hullRouting=false;
            if(aiming)setRocketAttitude(aimYaw,aimPitch);
            return;
        }
        float desiredYaw=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
        float heading=net.minecraft.util.Mth.approachDegrees(getYRot(),desiredYaw,10);
        double pitch=Math.atan2(-delta.y,Math.max(.01,delta.horizontalDistance()));
        double speed=Math.max(.12,Math.min(.65,flightSpeed()*.25));
        double error=Math.abs(net.minecraft.util.Mth.wrapDegrees(desiredYaw-getYRot()));
        speed*=Math.max(.25,1-error/180);
        double radians=Math.toRadians(heading+90);
        Vec3 desired=new Vec3(Math.cos(radians)*Math.cos(pitch),-Math.sin(pitch),Math.sin(radians)*Math.cos(pitch)).scale(speed);
        Vec3 velocity=getDeltaMovement().lerp(desired,.18);
        if(!space.clear(flightPoint(position()),flightPoint(position().add(velocity)))){
            velocity=Vec3.ZERO;
            hullRouting=true;
        }
        setDeltaMovement(velocity);
        if(aiming){setRocketAttitude(aimYaw,aimPitch);return;}
        if(velocity.horizontalDistanceSqr()>.00001){float yaw=(float)(Math.toDegrees(Math.atan2(velocity.z,velocity.x))-90);setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;}
        float shownPitch=(float)Math.toDegrees(Math.atan2(-velocity.y,Math.max(.001,velocity.horizontalDistance())));
        setXRot(shownPitch);entityData.set(AIR_PITCH,shownPitch);
    }
    private UUID diveTarget;
    private boolean clearShot(Vec3 from,Vec3 to){return loadedArea(from,0)&&loadedArea(to,0)&&level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;}
    private boolean aircraftCorridor(Vec3 from,Vec3 to){
        if(!loadedArea(from,1)||!loadedArea(to,1))return false;
        int steps=Math.max(1,(int)Math.ceil(from.distanceTo(to)));
        for(int i=0;i<=steps;i++)if(!level().noCollision(this,getBoundingBox().move(from.lerp(to,(double)i/steps).subtract(position()))))return false;
        return true;
    }
    private record WeaponAim(Vec3 point,UUID id,LivingEntity entity){Vec3 velocity(){return entity==null?Vec3.ZERO:entity.getDeltaMovement();}}
    private void deferAttack(LivingEntity target){
        if(target!=null)net.jucent.createbattlecreatures.combat.CombatService.deferTarget((ServerLevel)level(),getUUID(),target.getUUID());
        setTarget(null);diveTarget=null;committedRocketAim=null;burstTicks=0;divePhase=4;
    }
    private boolean piercingPassLeg(net.jucent.createbattlecreatures.combat.ScoutCollision space,Vec3 from,Vec3 to){

        int pieces=Math.max(1,(int)Math.ceil(from.distanceTo(to)/4));
        var previous=flightPoint(from);
        for(int i=1;i<=pieces;i++){
            var next=flightPoint(from.lerp(to,(double)i/pieces));
            if(!space.clear(previous,next))return false;
            previous=next;
        }
        return true;
    }
    private boolean planPiercingPass(WeaponAim target,net.jucent.createbattlecreatures.ordnance.OrdnanceRules.Profile rule){
        var center=target.point();
        var space=navigationSpace(port());
        double leg=Math.min(12,rule.retreatDistance());

        for(int extra:new int[]{0,4,8,12,18,24,28,32}){
            double altitude=Math.max(rule.attackHeight(),rule.cruiseHeight()-2)+extra;
            if(Math.hypot(4,altitude+getEyeHeight()+1)>rule.range())break;
            var release=center.add(escapeDirection.scale(4)).add(0,altitude,0);
            var start=release.add(escapeDirection.scale(leg)).add(0,6,0);
            var end=release.add(escapeDirection.scale(-leg)).add(0,6,0);
            if(!piercingPassLeg(space,start,release)||!piercingPassLeg(space,release,end))continue;
            if(directBombShot(rule,release.add(0,getEyeHeight(),0),center,true)==null)continue;
            releasePoint=release;runStart=start;runEnd=end;divePhase=0;runTicks=0;
            return true;
        }
        return false;
    }
    private boolean planRun(WeaponAim target,net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind){
        var rule=kind.profile();
        Vec3 center=target.point();runCenter=center;
        Vec3 away=position().subtract(center).multiply(1,0,1);
        if(away.lengthSqr()<1)away=Vec3.directionFromRotation(0,getYRot());
        escapeDirection=away.normalize();
        releasePoint=center.add(0,rule.attackHeight(),0);flankAttack=false;runEntry=null;committedRocketAim=null;
        piercingPass=kind==net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.ARMOR_PIERCING_BOMB&&planPiercingPass(target,rule);
        if(piercingPass)return true;
        Vec3 fallbackStart=null,fallbackRelease=null,fallbackEnd=null;
        boolean elevated=false;

        boolean bomb=mode()==BOMB;
        for(int extra:bomb?new int[]{0,6,12,20,28,32}:new int[]{0,4,8,12,20,28,32}){
            double dropHeight=bomb?Math.max(rule.attackHeight(),rule.cruiseHeight()-2)+extra:rule.attackHeight();
            if(bomb&&dropHeight+getEyeHeight()>rule.range())break;
            var release=center.add(0,dropHeight,0);
            double height=bomb?Math.max(rule.cruiseHeight(),dropHeight+2):Math.max(rule.cruiseHeight(),rule.attackHeight()+extra+4);
            var start=center.add(escapeDirection.scale(rule.retreatDistance())).add(0,height,0);
            var end=center.add(escapeDirection.scale(-rule.retreatDistance())).add(0,height,0);
            if(!aircraftCorridor(start,release)||!aircraftCorridor(release,end))continue;
            if(aircraftShotFrom(target,kind,release.add(0,getEyeHeight(),0))!=null){
                releasePoint=release;runStart=start;runEnd=end;elevated=true;break;
            }
            if(fallbackStart==null){fallbackStart=start;fallbackRelease=release;fallbackEnd=end;}
            if(!bomb)break;
        }
        if(!elevated&&fallbackStart!=null){releasePoint=fallbackRelease;runStart=fallbackStart;runEnd=fallbackEnd;elevated=true;}
        if(!elevated){
            var flank=net.jucent.createbattlecreatures.ordnance.AttackGeometry.flank(center,away,rule.retreatDistance(),rule.cruiseHeight(),getEyeHeight(),bomb,this::aircraftCorridor,
                origin->aircraftShotFrom(target,kind,origin)!=null,true);
            if(flank==null){deferAttack(target.entity());runEnd=position().add(escapeDirection.scale(rule.retreatDistance()));return false;}
            flankAttack=true;runEntry=flank.entry();releasePoint=flank.release();escapeDirection=flank.direction();
            runStart=flank.exit();runEnd=flank.exit();
        }
        divePhase=0;runTicks=0;return true;
    }
    private Vec3 aircraftShot(WeaponAim target,net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind){
        return aircraftShotFrom(target,kind,getEyePosition());
    }
    private Vec3 aircraftShotFrom(WeaponAim target,net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind,Vec3 origin){
        var rule=kind.profile();
        boolean piercing=kind==net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.ARMOR_PIERCING_BOMB;
        Vec3 center=target.point();
        if(mode()!=BOMB){
            if(!net.jucent.createbattlecreatures.ordnance.AttackGeometry.rocketReleaseWindow(origin,center,rule))return null;
            if(clearShot(origin,center))return center.subtract(origin);
        }
        else{
            if(origin.y<center.y+.5||origin.distanceToSqr(center)>rule.range()*rule.range())return null;
            Vec3 velocity=directBombShot(rule,origin,center,piercing);
            if(velocity!=null)return velocity;
        }
        return net.jucent.createbattlecreatures.ordnance.AttackGeometry.splashVelocity(origin,center,mode()==BOMB,rule,()->piercing?new net.jucent.createbattlecreatures.ordnance.BombPenetration.Preview((ServerLevel)level(),this)::hit:this::aircraftImpact,
            (impact,point)->clearShot(impact,target.entity()==null?point:target.entity().getEyePosition()));
    }
    private Vec3 directBombShot(net.jucent.createbattlecreatures.ordnance.OrdnanceRules.Profile rule,Vec3 origin,Vec3 center,boolean piercing){
        if(origin.y<center.y+.5||origin.distanceToSqr(center)>rule.range()*rule.range())return null;
        Vec3 velocity=net.jucent.createbattlecreatures.ordnance.AttackGeometry.bombVelocity(origin,center,rule.speed(),rule.gravity(),rule.lifetimeTicks());
        if(velocity==null)return null;
        var trace=piercing?new net.jucent.createbattlecreatures.ordnance.BombPenetration.Preview((ServerLevel)level(),this):null;
        return net.jucent.createbattlecreatures.ordnance.AttackGeometry.clearTrajectory(origin,center,velocity,rule.gravity(),rule.lifetimeTicks(),trace==null?this::clearShot:(from,to)->trace.hit(from,to)==null)?velocity:null;
    }
    private Vec3 committedAircraftShot(WeaponAim target,net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind){
        var rule=kind.profile();var origin=getEyePosition();
        for(Vec3 aim:new Vec3[]{target.point(),runCenter}){
            var offset=aim.subtract(origin);
            if(kind.isBomb()?offset.y>-.5||offset.lengthSqr()>rule.range()*rule.range():
                !net.jucent.createbattlecreatures.ordnance.AttackGeometry.rocketReleaseWindow(origin,aim,rule))continue;
            if(!CombatService.loadedRay((ServerLevel)level(),origin,aim))continue;
            if(!kind.isBomb())return offset;
            var velocity=net.jucent.createbattlecreatures.ordnance.AttackGeometry.bombVelocity(origin,aim,rule.speed(),rule.gravity(),rule.lifetimeTicks());
            return velocity==null?new Vec3(0,-1,0):velocity;
        }
        return null;
    }
    private Vec3 aircraftImpact(Vec3 from,Vec3 to){
        if(!loadedArea(from,0)||!loadedArea(to,0))return from;
        var hit=level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        return hit.getType()==HitResult.Type.MISS?null:hit.getLocation();
    }
    private void engageAircraft(WeaponAim target){
        attackSteering=true;
        int kindId=leftRack!=0?leftRack:rightRack;
        int slot=ammoSlot();
        if(kindId==0&&slot<0)return;
        var kind=kindId!=0?net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[kindId-1]:net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.from(cargo.getItem(slot));
        var rule=kind.profile();Vec3 center=target.point();
        boolean newTarget=!target.id().equals(diveTarget);
        if(newTarget){
            diveTarget=target.id();divePhase=0;runStart=null;runEnd=null;burstTicks=0;
        }
        entityData.set(DOCKED,false);
        if(burstTicks>0){
            flightAim=releasePoint;
            burstTicks--;
            if(kindId!=0&&cooldown==0){
                Vec3 shot=aircraftShot(target,kind);
                if(shot!=null&&fireAircraft(kind,shot))burstTicks=0;
            }
            if(burstTicks==0)divePhase=flankAttack?4:2;
            return;
        }
        if(runStart==null&&!planRun(target,kind))return;
        if(++runTicks>net.jucent.createbattlecreatures.combat.CombatRules.config.attackRunTimeoutTicks()){
            deferAttack(target.entity());flightAim=flankAttack&&runEntry!=null?runEntry:runEnd;return;
        }
        if(divePhase==0){
            flightAim=runStart;
            if(distanceToSqr(runStart)<9&&cooldown==0&&kindId!=0){
                if(center.distanceToSqr(runCenter)>9){runStart=null;return;}
                divePhase=flankAttack?3:1;runTicks=0;
            }
        }else if(divePhase==3){
            flightAim=runEntry;if(distanceToSqr(runEntry)<1)divePhase=1;
        }else if(divePhase==1){
            flightAim=releasePoint;
            double horizontal=position().subtract(center).horizontalDistanceSqr();
            Vec3 aim=center.subtract(getEyePosition());
            double facing=Math.abs(net.minecraft.util.Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(aim.z,aim.x))-90)-getYRot()));
            boolean atRelease=distanceToSqr(releasePoint)<1;
            boolean ready=atRelease||!flankAttack&&!piercingPass&&(mode()==BOMB?horizontal<9:
                net.jucent.createbattlecreatures.ordnance.AttackGeometry.rocketReleaseWindow(getEyePosition(),center,rule)&&facing<35);
            if(piercingPass&&atRelease){
                if(cooldown==0&&kindId!=0){
                    Vec3 origin=getEyePosition();
                    Vec3 shot=directBombShot(rule,origin,center,true);
                    if(shot==null&&center.distanceToSqr(runCenter)<rule.radius()*rule.radius())
                        shot=directBombShot(rule,origin,runCenter,true);
                    if(shot==null)shot=committedAircraftShot(target,kind);
                    if(shot!=null&&fireAircraft(kind,shot))cooldown=rule.intervalTicks();
                }

                flightAim=runEnd;divePhase=2;runTicks=0;
                return;
            }
            if((committedRocketAim!=null||ready)&&cooldown==0&&kindId!=0){
                Vec3 shot=committedRocketAim;
                if(shot==null&&(mode()==ROCKET||atRelease||runTicks%4==0)){
                    shot=aircraftShot(target,kind);
                    if(shot==null&&atRelease)shot=committedAircraftShot(target,kind);
                    if(shot!=null&&atRelease&&mode()==ROCKET)committedRocketAim=shot;
                }
                if(shot!=null&&fireAircraft(kind,shot)){
                    cooldown=rule.intervalTicks();if(mode()==ROCKET&&rightRack!=0){burstTicks=rule.intervalTicks()+8;}else divePhase=flankAttack?4:2;
                    committedRocketAim=null;runTicks=0;
                }
            }
        }else if(divePhase==4&&runEntry!=null){
            flightAim=runEntry;if(distanceToSqr(runEntry)<1)divePhase=2;
        }else{
            flightAim=runEnd;
            if(runEnd!=null&&distanceToSqr(runEnd)<9){runStart=null;runEnd=null;divePhase=0;runTicks=0;}
        }
    }
    private void setRocketAttitude(float yaw,float pitch){
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;setXRot(pitch);entityData.set(AIR_PITCH,pitch);
    }
    private boolean aimRocket(Vec3 direction){
        float pitch=(float)Math.toDegrees(Math.atan2(-direction.y,direction.horizontalDistance()));
        float yaw=direction.horizontalDistanceSqr()<1e-6?getYRot():(float)(Math.toDegrees(Math.atan2(direction.z,direction.x))-90);
        float nextPitch=net.minecraft.util.Mth.approach(getXRot(),pitch,4);
        float nextYaw=net.minecraft.util.Mth.approachDegrees(getYRot(),yaw,8);
        rocketAiming=true;setRocketAttitude(nextYaw,nextPitch);
        return Math.abs(nextPitch-pitch)<.01f&&Math.abs(net.minecraft.util.Mth.wrapDegrees(nextYaw-yaw))<.01f;
    }
    private boolean fireAircraft(net.jucent.createbattlecreatures.ordnance.AircraftAmmunition kind,Vec3 direction){
        boolean left=leftRack==kind.ordinal()+1;
        if(!left&&rightRack!=kind.ordinal()+1)return false;
        if(!kind.isBomb()&&!aimRocket(direction))return false;
        if(!net.jucent.createbattlecreatures.ordnance.AircraftProjectile.launch((ServerLevel)level(),this,kind,getEyePosition(),direction))return false;
        if(left)leftRack=0;else rightRack=0;entityData.set(FIRED_KIND,kind.ordinal()+1);
        entityData.set(BODY_KICK,(float)kind.profile().recoilPitchDegrees());entityData.set(TAIL_KICK,(float)kind.profile().recoilOffset());
        setDeltaMovement(getDeltaMovement().subtract(direction.normalize().scale(kind.profile().recoilVelocity())));
        ((ServerLevel)level()).broadcastEntityEvent(this,(byte)(left?-62:-63));syncPayload();
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,.8f,.8f);net.jucent.createbattlecreatures.field.FieldService.pointAttackDone(this);return true;
    }
    private static final EntityDataAccessor<Integer> GUARDIAN_STAGE=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT),GUARDIAN_HEAD=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT),GUARDIAN_BEAM=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GUARDIAN_LENS=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> GUARDIAN_AIM=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> GUARDIAN_PROGRESS=SynchedEntityData.defineId(MechanicalBee.class,EntityDataSerializers.FLOAT);
    public static java.util.function.Consumer<MechanicalBee> guardianChargeSound=bee->{};
    public int guardianStage(){return entityData.get(GUARDIAN_STAGE);}
    public int guardianBeam(){return entityData.get(GUARDIAN_BEAM);}
    public float guardianProgress(){return entityData.get(GUARDIAN_PROGRESS);}
    public Vec3 guardianAim(){var a=entityData.get(GUARDIAN_AIM);return position().add(a.x,a.y,a.z);}
    public net.jucent.createbattlecreatures.guardian.GuardianPose.Aim guardianPose(float partial){
        if(!restingPose()&&guardianBeam()!=0){
            var a=entityData.get(GUARDIAN_AIM);
            return net.jucent.createbattlecreatures.guardian.GuardianPose.aim(new Vec3(a.x,a.y,a.z),AircraftPose.phase(level().getGameTime()+partial),getYRot());
        }
        return new net.jucent.createbattlecreatures.guardian.GuardianPose.Aim(getViewYRot(partial),restingPose()?0:getViewXRot(partial));
    }
    public GuardianAssembly guardianAssembly(){return new GuardianAssembly(entityData.get(GUARDIAN_HEAD),entityData.get(GUARDIAN_LENS));}
    public void setGuardianAssembly(GuardianAssembly assembly){entityData.set(GUARDIAN_HEAD,assembly.head());entityData.set(GUARDIAN_LENS,assembly.lensType());}
    public boolean guardianBreaching(){return isGuardian()&&guardianAssembly().head()==GuardianAssembly.BREACHING;}
    private final GuardianFocus guardianFocus=new GuardianFocus();
    private final net.jucent.createbattlecreatures.guardian.GuardianBeamRamp guardianRamp=new net.jucent.createbattlecreatures.guardian.GuardianBeamRamp();
    private final GuardianEnergy guardianEnergy=new GuardianEnergy();
    private boolean guardianFiring;
    private UUID guardianChargeTarget;
    private UUID guardianAudibleTarget;
    private long guardianLastAimTick=Long.MIN_VALUE,guardianLockSoundAt;
    private long guardianImpactSoundAt;
    private boolean guardianAlertedTarget;
    private long guardianNextPulse,guardianFlashUntil;
    private void finishGuardianCell(int slot){
        var rest=GuardianBattery.finish(cargo,slot,guardianSpent,new ItemStack(BionicTechMod.UNCHARGED_REDSTONE_ENERGY_CELL.get()));
        if(!rest.isEmpty())spawnAtLocation(rest);
    }
    public void returnGuardianEmpties(SimpleContainer destination){
        if(!isGuardian())return;
        GuardianBattery.returnEmpties(guardianSpent,destination);
    }
    public boolean hasGuardianEmpties(){
        return isGuardian()&&!guardianSpent.isEmpty();
    }
    public int ammoRoom(ItemStack stack){
        if(!isGuardian())return cargo.canAddItem(stack)?stack.getCount():0;
        var loaded=cargo.getItem(0);
        return acceptsAmmo(stack)&&(loaded.isEmpty()||ItemStack.isSameItemSameComponents(stack,loaded))?Math.max(0,GuardianRules.config.capacity()-loaded.getCount()):0;
    }
    private void guardianBeam(Vec3 end,int mode,float progress){
        var d=end.subtract(position());entityData.set(GUARDIAN_AIM,new org.joml.Vector3f((float)d.x,(float)d.y,(float)d.z));entityData.set(GUARDIAN_BEAM,mode);entityData.set(GUARDIAN_PROGRESS,progress);entityData.set(GUARDIAN_STAGE,mode>=3?4:Math.min(4,(int)(progress*4)));
    }
    private boolean guardianFriendlyInRay(Vec3 from,Vec3 to,LivingEntity target){
        return ProjectileUtil.getEntityHitResult(level(),this,from,to,new AABB(from,to).inflate(.2),e->{var body=e instanceof net.neoforged.neoforge.entity.PartEntity<?> part?part.getParent():e;return body instanceof LivingEntity living&&body!=target&&e.isPickable()&&!enemy(living);})!=null;
    }
    private Entity guardianHitTarget(LivingEntity target,Vec3 origin,Vec3 aim){
        Entity hit=target;
        double closest=Double.MAX_VALUE;
        if(target!=null&&target.isMultipartEntity()&&target.getParts()!=null)for(var part:target.getParts()){
            if(!part.isPickable())continue;
            var intersection=part.getBoundingBox().clip(origin,aim);
            if(intersection.isEmpty())continue;
            double distance=origin.distanceToSqr(intersection.get());
            if(distance<closest){hit=part;closest=distance;}
        }
        return hit;
    }
    private void engageGuardian(WeaponAim target){engageGuardian(target,false);}
    private void engageGuardian(WeaponAim target,boolean onRoute){
        var server=(ServerLevel)level();var config=GuardianRules.config;var optics=guardianAssembly();
        Vec3 aim=target.point();
        double phase=AircraftPose.phase(level().getGameTime());
        var pose=net.jucent.createbattlecreatures.guardian.GuardianPose.aim(aim.subtract(position()),phase,getYRot());
        setYRot(pose.yaw());yBodyRot=getYRot();yHeadRot=getYRot();setXRot(pose.pitch());
        Vec3 origin=ComponentTargeting.guardianMuzzle(optics,position(),pose.yaw(),pose.pitch(),false,phase);
        long now=server.getGameTime();
        boolean sustained=optics.head()==GuardianAssembly.SUSTAINED;
        boolean inRange=GuardianPose.inRange(origin.distanceToSqr(aim),config.range())&&net.jucent.createbattlecreatures.combat.CombatService.loadedRay(server,origin,aim);
        if(!inRange){pauseGuardianAim(target,now,onRoute);guardianBeam(aim,0,0);if(!onRoute)repositionGuardian(aim,false);return;}
        if(now>=guardianLockSoundAt&&(!target.id().equals(guardianAudibleTarget)||guardianLastAimTick<now-20)){
            guardianAudibleTarget=target.id();guardianLockSoundAt=now+20;
            guardianVanillaSound(server,origin,SoundEvents.NOTE_BLOCK_PLING.value(),.65f);
        }
        guardianLastAimTick=now;
        var block=level().clip(new ClipContext(origin,target.entity()==null&&guardianBreaching()?aim.add(aim.subtract(origin).normalize().scale(.06)):aim,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));boolean blocked=block.getType()!=HitResult.Type.MISS;
        Vec3 end=blocked?block.getLocation():aim;
        boolean pointBurst=optics.head()==GuardianAssembly.BURST&&target.entity()==null&&end.distanceToSqr(aim)<.04;
        boolean clear=(!blocked||guardianBreaching()||pointBurst)&&(net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this)||!guardianFriendlyInRay(origin,end,target.entity()));
        if(!onRoute){if(!clear)repositionGuardian(aim,true);else{getNavigation().stop();setDeltaMovement(getDeltaMovement().scale(.65));}}
        if(cooldown>0){guardianFocus.reset();guardianFiring=false;guardianChargeTarget=null;return;}
        if(!clear){pauseGuardianAim(target,now,onRoute);guardianBeam(end,guardianFiring?0:1,0);return;}
        if(!target.id().equals(guardianChargeTarget)){
            guardianFocus.reset();guardianRamp.reset();guardianFiring=false;guardianChargeTarget=target.id();
            guardianAlertedTarget=false;
        }
        if(!guardianAlertedTarget&&!blocked&&target.entity() instanceof Mob mob&&enemy(mob)){
            guardianAlertedTarget=true;
            mob.setLastHurtByMob(this);
            if(mob.getTarget()==null)mob.setTarget(this);
        }
        boolean startsBeam=!guardianFiring;
        if(startsBeam){
            boolean ready=guardianFocus.advance(target.id(),true,server.getGameTime(),optics.windup());guardianBeam(end,2,guardianFocus.progress(optics.windup()));
            if(!ready)return;
            if(optics.head()!=GuardianAssembly.BURST&&!guardianEnergy.active()){
                int slot=ammoSlot();if(slot<0)return;
                finishGuardianCell(slot);
                guardianEnergy.begin(optics.head()==GuardianAssembly.SUSTAINED?config.sustainedCellTicks():config.breachingCellTicks());
            }
            guardianFiring=true;guardianNextPulse=server.getGameTime();
        }
        if(optics.head()==GuardianAssembly.BURST){
            int slot=ammoSlot();if(slot<0){guardianFiring=false;guardianBeam(aim,0,0);return;}
            finishGuardianCell(slot);guardianLaserFire(server,origin,1.05f);
            float damage=(float)(config.burstDamage()*optics.damageMultiplier());
            if(target.entity()!=null)guardianHitTarget(target.entity(),origin,aim).hurt(attackDamage(),damage);
            Vec3 impact=blocked?end.add(origin.subtract(end).normalize().scale(.02)):end;
            guardianBurstImpact(server,impact,target.entity(),damage);
            guardianFocus.burst(server,origin,end);
            guardianBeam(end,3,1);guardianFlashUntil=server.getGameTime()+6;cooldown=config.recoveryTicks();guardianFiring=false;net.jucent.createbattlecreatures.field.FieldService.pointAttackDone(this);return;
        }
        double multiplier=sustained&&target.entity()!=null?guardianRamp.advance(target.id(),now,config.sustainedMaxMultiplier()):1;
        guardianBeam(end,4,sustained&&target.entity()!=null?net.jucent.createbattlecreatures.guardian.GuardianBeamRamp.whiteness(multiplier,config.sustainedMaxMultiplier()):0);
        net.jucent.createbattlecreatures.field.FieldService.pointAttackDone(this);
        if(server.getGameTime()<guardianNextPulse)return;
        int pulse=optics.head()==GuardianAssembly.SUSTAINED?config.sustainedPulseTicks():config.breachingPulseTicks();
        boolean broke=false,hit=false;
        if(blocked&&guardianBreaching()){
            if(guardianEnergy.blocks()>=config.maxBlocksPerCell()||!GuardianBreaching.breakBlock(server,this,block.getBlockPos(),block.getDirection())){deferAttack(target.entity());guardianFocus.reset();guardianFiring=false;entityData.set(GUARDIAN_BEAM,0);return;}
            broke=true;
        }else if(target.entity()!=null&&!blocked)hit=guardianHitTarget(target.entity(),origin,aim).hurt(attackDamage(),(float)((sustained?config.sustainedDamage()*multiplier:config.breachingDamage())*optics.damageMultiplier()*Math.min(1,(double)guardianEnergy.remaining()/pulse)));
        if(startsBeam)guardianLaserFire(server,origin,sustained?.95f:.78f);
        if(broke||hit)guardianLaserImpact(server,end,now);
        guardianEnergy.used(pulse,broke);
        guardianNextPulse=server.getGameTime()+pulse;
        if(!guardianEnergy.active()){
            guardianFiring=false;guardianFocus.reset();guardianRamp.reset();cooldown=config.recoveryTicks();entityData.set(GUARDIAN_BEAM,0);
        }
    }
    private void pauseGuardianAim(WeaponAim target,long now,boolean onRoute){
        if(onRoute)guardianFocus.suspend(target.id(),now);else guardianFocus.pause(target.id(),now);
        guardianFiring=guardianAssembly().head()==GuardianAssembly.SUSTAINED&&guardianFiring&&guardianRamp.holds(target.id(),now);
    }
    private void repositionGuardian(Vec3 aim,boolean flank){
        if((tickCount+getId())%BeeRules.config.navigationIntervalTicks()!=0)return;
        Vec3 away=position().subtract(aim).normalize();
        if(away.lengthSqr()<1e-8)away=Vec3.directionFromRotation(0,getYRot()).scale(-1);
        Vec3 side=new Vec3(-away.z,0,away.x).normalize();
        if(side.lengthSqr()<1e-8)side=new Vec3(1,0,0);
        double distance=GuardianPose.standoff(GuardianRules.config.range());
        Vec3[] bearings=flank?new Vec3[]{away.add(side),away.subtract(side),side,side.scale(-1),away.add(0,1,0),away.add(0,-1,0)}:new Vec3[]{away,away.add(side),away.subtract(side),side,side.scale(-1)};
        for(var bearing:bearings){
            if(bearing.lengthSqr()<1e-8)continue;
            Vec3 point=aim.add(bearing.normalize().scale(distance));
            if(point.y<level().getMinBuildHeight()||point.y+getBbHeight()>=level().getMaxBuildHeight()||!loadedArea(point,0)
                ||!level().noCollision(this,getBoundingBox().move(point.subtract(position()))))continue;
            if(flank&&!clearShot(point.add(0,getEyeHeight(),0),aim))continue;
            if(getNavigation().moveTo(point.x,point.y,point.z,flightSpeed()))return;
        }
        getNavigation().stop();
    }
    private void guardianBurstImpact(ServerLevel server,Vec3 impact,LivingEntity direct,float damage){
        final double radius=3;
        server.sendParticles(ParticleTypes.EXPLOSION,impact.x,impact.y,impact.z,1,0,0,0,0);
        guardianVanillaSound(server,impact,SoundEvents.GENERIC_EXPLODE.value(),1f);
        for(var unit:server.getEntitiesOfClass(LivingEntity.class,new AABB(impact,impact).inflate(radius),e->e!=direct&&e!=this&&e.isAlive())){
            Vec3 center=unit.getBoundingBox().getCenter();double distance=center.distanceTo(impact);
            if(distance>=radius||!net.jucent.createbattlecreatures.combat.CombatService.enemy(unit,owner,server,null)||!enemy(unit))continue;
            if(net.jucent.createbattlecreatures.combat.CombatService.loadedRay(server,impact,center)&&server.clip(new ClipContext(impact,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS)
                unit.hurt(attackDamage(),(float)(damage*.5*(1-distance/radius)));
        }
    }
    private void guardianVanillaSound(ServerLevel server,Vec3 at,SoundEvent sound,float pitch){
        if(!isSilent())server.playSound(null,at.x,at.y,at.z,sound,SoundSource.HOSTILE,BionicTechMod.GUARDIAN_SOUND_RANGE/16f,pitch);
    }
    private void guardianLaserFire(ServerLevel server,Vec3 origin,float pitch){
        if(!isSilent())server.playSound(null,origin.x,origin.y,origin.z,BionicTechMod.GUARDIAN_LASER_FIRE.get(),SoundSource.HOSTILE,.9f,pitch*1.17f);
    }
    private void guardianLaserImpact(ServerLevel server,Vec3 impact,long now){
        if(isSilent()||now<guardianImpactSoundAt)return;
        guardianImpactSoundAt=now+36;
        server.playSound(null,impact.x,impact.y,impact.z,BionicTechMod.GUARDIAN_LASER_IMPACT.get(),SoundSource.HOSTILE,.55f,1.34f);
    }
    private void engage(LivingEntity target){engage(new WeaponAim(target.getBoundingBox().getCenter(),target.getUUID(),target));}
    public boolean holdsGuardianTarget(LivingEntity target,long now){return isGuardian()&&target!=null&&enemy(target)&&(guardianFiring||guardianFocus.holds(target.getUUID(),now));}
    private void engage(WeaponAim target){if(isGuardian()){engageGuardian(target);return;}if(isParrot()){engageInterceptor(target);return;}if(isPhantom()){engageAircraft(target);return;}entityData.set(DOCKED,false);getLookControl().setLookAt(target.point().x,target.point().y,target.point().z,30,30);Vec3 aim=target.point().subtract(getEyePosition());float desired=(float)(Math.toDegrees(Math.atan2(aim.z,aim.x))-90);setYRot(net.minecraft.util.Mth.rotLerp(.3f,getYRot(),desired));yBodyRot=getYRot();yHeadRot=getYRot();setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));double range=weaponRange();if(tickCount%BeeRules.config.navigationIntervalTicks()==0){if(distanceToSqr(target.point())>range*range*.65||Math.abs(getY()-target.point().y-BeeRules.config.flightHeight())>1)moveLoaded(target.point().add(0,BeeRules.config.flightHeight(),0));else getNavigation().stop();}if(cooldown==0&&Math.abs(net.minecraft.util.Mth.wrapDegrees(desired-getYRot()))<15&&distanceToSqr(target.point())<range*range&&(target.entity()==null||hasLineOfSight(target.entity())))fire(target,range);}
    private void returnData(BeePortEntity p){if(!p.flightAvailable()){getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}if(emergencyReturn||!supplied())net.jucent.createbattlecreatures.field.FlightNotice.automaticReturn(this,emergencyReturn,p.flightPoint(0,2,0),owner());releaseFireControl();if(level() instanceof ServerLevel sl&&commitment!=null){var data=net.jucent.createbattlecreatures.combat.BattleData.get(sl);data.ledger.withdraw(commitment);data.ledger.finishReturn(commitment);data.setDirty();}commitment=null;redstoneSortie=false;boolean visible=FlightVisibility.observed(level(),position(),getType());if(visible||!p.exitClear(this)||!p.store(this,true)){returning=true;approachPort(p);}}
    private UUID parrotTarget;
    private final BurstFire parrotBurst=new BurstFire();
    private int parrotBlocked,parrotWindup;
    private boolean parrotHolding;
    private float parrotBearing;
    private Vec3 parrotAim,parrotVelocity=Vec3.ZERO;
    private void engageInterceptor(WeaponAim target){
        var c=ParrotRules.config;var sl=(ServerLevel)level();
        boolean forced=net.jucent.createbattlecreatures.field.FieldService.forcedAttack(this);
        if(!forced&&(target.entity()==null||!Interception.flying(target.entity()))){deferAttack(target.entity());return;}
        boolean carriedFocus=forced&&net.jucent.createbattlecreatures.field.FieldService.linked(this);
        var p=port();var station=p==null||p.network==null?null:net.jucent.createbattlecreatures.combat.CombatService.station(sl,p.network);
        Vec3 center=p==null?position():p.worldCenter();
        var promise=commitment==null?null:net.jucent.createbattlecreatures.combat.BattleData.get(sl).ledger.commitments.get(commitment);
        var task=promise==null?null:net.jucent.createbattlecreatures.combat.BattleData.get(sl).ledger.tasks.get(promise.task);
        if(task!=null)center=new Vec3(task.anchor.x(),task.anchor.y(),task.anchor.z());
        if((station!=null&&(!station.inRange(target.point().x,target.point().z)||!station.inRange(getX(),getZ())))
                ||!carriedFocus&&target.point().distanceToSqr(center)>c.pursuitRadius()*c.pursuitRadius()){
            deferAttack(target.entity());getNavigation().stop();setDeltaMovement(getDeltaMovement().scale(.5));return;
        }
        entityData.set(DOCKED,false);setNoGravity(true);
        Vec3 aim=target.point();parrotAim=aim;parrotVelocity=target.velocity();
        Vec3 waypoint=Interception.approach(position(),aim,target.velocity(),(getId()&1)==0?1:-1,c);
        if(station!=null&&!station.inRange(waypoint.x,waypoint.z)||!carriedFocus&&waypoint.distanceToSqr(center)>c.pursuitRadius()*c.pursuitRadius())waypoint=aim;
        if(loadedArea(waypoint,1))flightAim=waypoint;
        aimInterceptor(target,c,sl,false);
    }
    private void aimInterceptor(WeaponAim target,ParrotRules.Config c,ServerLevel sl,boolean onRoute){
        if(!target.id().equals(parrotTarget)){parrotTarget=target.id();parrotBlocked=0;parrotWindup=0;if(!onRoute)getNavigation().stop();}
        Vec3 aim=target.point();
        Vec3 delta=aim.subtract(getEyePosition());float bearing=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
        parrotBearing=bearing;
        float error=net.minecraft.util.Mth.wrapDegrees(bearing-getYRot());
        float headTurn=Interception.headTurn(delta,target.velocity().subtract(getDeltaMovement()));
        float headYaw=net.minecraft.util.Mth.approach(parrotHeadYaw(),net.minecraft.util.Mth.clamp(error,-60,60),headTurn);
        float headPitch=net.minecraft.util.Mth.approach(parrotHeadPitch(),(float)net.minecraft.util.Mth.clamp(-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())),-60,60),headTurn);
        entityData.set(PARROT_HEAD_YAW,headYaw);entityData.set(PARROT_HEAD_PITCH,headPitch);yHeadRot=getYRot()+headYaw;
        boolean visible=clearShot(ComponentTargeting.parrotMuzzle(this),aim)&&(target.entity()==null||hasLineOfSight(target.entity()));
        parrotHolding=!onRoute&&visible&&Interception.holds(Math.sqrt(distanceToSqr(target.point())),c);
        if(!visible){parrotWindup=0;if(!onRoute&&++parrotBlocked>=c.blockedTicks()){deferAttack(target.entity());flightAim=null;getNavigation().stop();}return;}
        parrotBlocked=0;

        if(distanceToSqr(target.point())<=c.range()*c.range()){
            parrotWindup=Math.min(c.windupTicks(),parrotWindup+1);entityData.set(PARROT_MOUTH,(float)parrotWindup/c.windupTicks());
            if(parrotWindup>=c.windupTicks()&&cooldown==0&&Math.abs(error)<c.shotConeDegrees()&&Math.abs(error-headYaw)<10)parrotBurst.tryFire(sl.getGameTime(),c.burstSize(),c.burstPauseTicks(),()->fire(target,c.range()));
        }else parrotWindup=0;
    }
    private boolean steerInterceptor(){
        var c=ParrotRules.config;Vec3 delta=flightAim.subtract(position());
        if(!loadedArea(flightAim,1))return false;
        if(parrotHolding){
            getNavigation().stop();setSpeed(0);setXxa(0);setYya(0);setZza(0);
            if(parrotAim==null){parrotHolding=false;return false;}
            Vec3 desired=Interception.trackingVelocity(position(),parrotAim,parrotVelocity,(getId()&1)==0?1:-1,c);
            Vec3 velocity=Interception.accelerate(getDeltaMovement(),desired,c.acceleration(),c.combatSpeed());
            if(!loadedArea(position().add(velocity.scale(2)),1)||!level().noCollision(this,getBoundingBox().move(velocity.scale(2)))){
                parrotHolding=false;if(tickCount%BeeRules.config.navigationIntervalTicks()==0)moveLoaded(flightAim);return false;
            }
            setDeltaMovement(velocity);setYRot(Interception.turn(getYRot(),parrotBearing,c.turnDegrees()));yBodyRot=getYRot();setXRot(0);return true;
        }
        if(!clearShot(getEyePosition(),flightAim.add(0,getEyeHeight(),0))||horizontalCollision){
            if(tickCount%BeeRules.config.navigationIntervalTicks()==0)moveLoaded(flightAim);
            return false;
        }
        getNavigation().stop();setSpeed(0);setXxa(0);setYya(0);setZza(0);
        float wanted=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
        float heading=Interception.turn(getYRot(),wanted,c.turnDegrees());
        double pitch=Math.atan2(-delta.y,Math.max(.001,delta.horizontalDistance()));pitch=net.minecraft.util.Mth.clamp(pitch,-Math.PI/4,Math.PI/4);
        double speed=c.combatSpeed()*Math.min(1,delta.length()/3);
        Vec3 desired=Vec3.directionFromRotation((float)Math.toDegrees(pitch),heading).scale(speed);
        Vec3 velocity=Interception.accelerate(getDeltaMovement(),desired,c.acceleration(),c.combatSpeed());
        if(!loadedArea(position().add(velocity.scale(2)),1)||!level().noCollision(this,getBoundingBox().move(velocity.scale(2)))){
            setDeltaMovement(getDeltaMovement().scale(.3));if(tickCount%BeeRules.config.navigationIntervalTicks()==0)moveLoaded(flightAim);return false;
        }
        setDeltaMovement(velocity);
        if(velocity.horizontalDistanceSqr()>.00001){float yaw=(float)(Math.toDegrees(Math.atan2(velocity.z,velocity.x))-90);setYRot(yaw);yBodyRot=yaw;}
        setXRot(0);return true;
    }

    private void approachPort(BeePortEntity p){
        groundPlaced=false;setNoGravity(true);entityData.set(DOCKED,false);flightAim=null;
        getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setSpeed(0);setXxa(0);setYya(0);setZza(0);setDeltaMovement(Vec3.ZERO);noPhysics=false;
        if(!p.flightAvailable())return;
        Vec3 above=p.arrivalPoint(this);var space=p.flightSpace(this);

        if(distanceToSqr(above)>100){navigateHull(p,above,FlightTravel.speed(this),true);return;}
        if(!p.requestTraffic(this)){
            navigateHull(p,p.holdingPoint(this),FlightTravel.speed(this),true);return;
        }

        if(distanceToSqr(above)<=16&&space.clearApproach(flightPoint(position()),flightPoint(above))&&space.clearDock(flightPoint(above),flightPoint(p.flightPoint(0,-.2,0)))){
            landing=true;landingTicks=0;captureTicks=0;captureFrom=p.flightFrame().local(position());landingFrom=p.flightFrame().local(above);
            captureDuration=(int)Math.ceil(1.5*position().distanceTo(above)/Math.max(.05,Math.min(.3,FlightTravel.speed(this))));
            landingShip=p.flightFrame().ship();dockingYaw=getYRot();dockingAlign=net.jucent.createbattlecreatures.assembly.DockingAnimation.alignmentTicks(dockRotation(p));noPhysics=true;portPose(p,0);p.pulseDoor();return;
        }
        navigateHull(p,above,FlightTravel.speed(this),true);
    }

    private net.jucent.createbattlecreatures.combat.ScoutCollision navigationSpace(BeePortEntity p){
        return p!=null?p.flightSpace(this):new net.jucent.createbattlecreatures.combat.ScoutCollision((ServerLevel)level(),blockPosition(),List.of(position()),getBbWidth()/2+.025,getBbHeight(),Math.min(.35,getBbWidth()/2));
    }
    public UUID formationFlight(){
        if(!(level() instanceof ServerLevel sl)||commitment==null)return null;
        var c=net.jucent.createbattlecreatures.combat.BattleData.get(sl).ledger.commitments.get(commitment);
        return c!=null&&c.state==net.jucent.createbattlecreatures.combat.BattleLedger.Flight.EN_ROUTE&&c.groupReleased?c.launchGroup:null;
    }
    private boolean navigateHull(BeePortEntity p,Vec3 destination,double speed,boolean inbound){
        getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        setSpeed(0);setXxa(0);setYya(0);setZza(0);setDeltaMovement(Vec3.ZERO);
        var frame=p==null?net.jucent.createbattlecreatures.compat.MovingStructures.frame(level(),blockPosition()):p.flightFrame();
        if(!frame.valid())return false;
        if(!Objects.equals(navigationShip,frame.ship())){portNavigation.reset();navigationShip=frame.ship();}
        var terrain=navigationSpace(p);

        var space=new net.jucent.createbattlecreatures.combat.ScoutNavigation.Space(){
            public void forget(){net.jucent.createbattlecreatures.combat.FormationRoutes.get((ServerLevel)level()).reject(formationFlight());}
            public List<net.jucent.createbattlecreatures.combat.ScoutFlight.Point> shared(net.jucent.createbattlecreatures.combat.ScoutFlight.Point from,net.jucent.createbattlecreatures.combat.ScoutFlight.Point goal,long now){
                if(inbound)return List.of();var shared=net.jucent.createbattlecreatures.combat.FormationRoutes.get((ServerLevel)level()).find(formationFlight(),flightPoint(frame.world(new Vec3(from.x(),from.y(),from.z()))),flightPoint(frame.world(new Vec3(goal.x(),goal.y(),goal.z()))),now,terrain);
                return shared.stream().map(q->flightPoint(frame.local(new Vec3(q.x(),q.y(),q.z())))).toList();
            }
            public void remember(net.jucent.createbattlecreatures.combat.ScoutFlight.Point goal,List<net.jucent.createbattlecreatures.combat.ScoutFlight.Point> route,long now){
                if(!inbound)net.jucent.createbattlecreatures.combat.FormationRoutes.get((ServerLevel)level()).remember(formationFlight(),flightPoint(frame.world(new Vec3(goal.x(),goal.y(),goal.z()))),route.stream().map(q->flightPoint(frame.world(new Vec3(q.x(),q.y(),q.z())))).toList(),now);
            }
            public boolean claimSearch(net.jucent.createbattlecreatures.combat.ScoutNavigation requester,long now){return terrain.claimSearch(requester,now);}
            public double altitude(net.jucent.createbattlecreatures.combat.ScoutFlight.Point point){return frame.world(new Vec3(point.x(),point.y(),point.z())).y;}
            public net.jucent.createbattlecreatures.combat.ScoutFlight.Point atAltitude(net.jucent.createbattlecreatures.combat.ScoutFlight.Point point,double y){var world=frame.world(new Vec3(point.x(),point.y(),point.z()));return flightPoint(frame.local(new Vec3(world.x,y,world.z)));}
            public boolean clear(net.jucent.createbattlecreatures.combat.ScoutFlight.Point from,net.jucent.createbattlecreatures.combat.ScoutFlight.Point to){var a=flightPoint(frame.world(new Vec3(from.x(),from.y(),from.z())));var b=flightPoint(frame.world(new Vec3(to.x(),to.y(),to.z())));return inbound?terrain.clearApproach(a,b):terrain.clear(a,b);}
        };
        portFlight.position=flightPoint(frame.local(position()));portFlight.stage=inbound?net.jucent.createbattlecreatures.combat.ScoutFlight.Stage.RETURNING:net.jucent.createbattlecreatures.combat.ScoutFlight.Stage.OUTBOUND;
        Vec3 before=position(),localBefore=frame.local(before);boolean reached=portNavigation.approach(portFlight,flightPoint(frame.local(destination)),speed,level().getGameTime(),space);
        Vec3 next=frame.world(new Vec3(portFlight.position.x(),portFlight.position.y(),portFlight.position.z()));

        if(inbound?terrain.clearApproach(flightPoint(before),flightPoint(next)):terrain.clear(flightPoint(before),flightPoint(next))){
            setPos(next);var movement=next.subtract(before);FlightTravel.faceTravel(this,movement);
            if(movement.lengthSqr()>.0001)setXRot(net.minecraft.util.Mth.approach(getXRot(),(float)net.minecraft.util.Mth.clamp(-Math.toDegrees(Math.atan2(movement.y,movement.horizontalDistance())),-35,35),4));
        }
        getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        entityData.set(AIR_PITCH,getXRot());
        if(!inbound&&p!=null&&frame.ship()!=null&&takeoffTicks>0&&!returning&&before.distanceToSqr(p.worldCenter())<=64){
            long now=level().getGameTime();

            if(now-departureNavigationTick>2||departureNavigationTick==Long.MIN_VALUE||frame.local(position()).distanceToSqr(localBefore)>.0004||reached)departureNoProgress=0;
            else if(departureNavigationTick!=now&&++departureNoProgress>=100){abortBlockedDeparture(p);return false;}
            departureNavigationTick=now;
        }else departureNoProgress=0;
        return reached;
    }

    private void steerField(Vec3 destination,double speed,boolean slowing){
        var p=port();if(isPhantom()&&p!=null&&p.flightFrame().ship()!=null){navigateHull(p,destination,speed,returning);return;}
        Vec3 delta=destination.subtract(position());double distance=delta.length();
        if(distance<.05){getNavigation().stop();setDeltaMovement(Vec3.ZERO);return;}
        Vec3 step=delta.scale(Math.min(speed,slowing?distance*.25:distance)/distance);
        if(loadedArea(position().add(step),1)&&level().noCollision(this,getBoundingBox().expandTowards(step))){
            getNavigation().stop();
            setSpeed(0);setXxa(0);setYya(0);setZza(0);setDeltaMovement(Vec3.ZERO);
            Vec3 before=position();move(MoverType.SELF,step);
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            FlightTravel.faceTravel(this,position().subtract(before));return;
        }
        if(Math.floorMod(tickCount+getId(),BeeRules.config.navigationIntervalTicks())==0)
            moveLoaded(position().add(delta.scale(Math.min(1,16/distance))));
    }

    public java.util.List<ItemStack> jadeContents(){
        var contents=net.jucent.createbattlecreatures.compat.MachineReadout.cargo(cargo);
        for(int kind:new int[]{leftRack,rightRack})if(kind>0)contents.add(net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[kind-1].stack());
        return contents;
    }
    private void landAt(BeePortEntity p){
        getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);
        var frame=p.flightFrame();if(!p.flightAvailable())return;
        if(!p.requestTraffic(this)){landing=false;noPhysics=false;entityData.set(PORT_POSE,false);entityData.set(LANDING_PROGRESS,0f);return;}
        if(!Objects.equals(landingShip,frame.ship())){landing=false;noPhysics=false;entityData.set(LANDING_PROGRESS,0f);return;}
        p.pulseDoor();noPhysics=true;setNoGravity(true);
        if(captureFrom!=null&&captureTicks<captureDuration){
            var next=frame.transition(captureFrom,landingFrom,net.jucent.createbattlecreatures.assembly.DockingAnimation.smooth((captureTicks+1d)/captureDuration));
            if(!p.flightSpace(this).clearApproach(flightPoint(position()),flightPoint(next))){p.releaseTraffic(this);landing=false;noPhysics=false;entityData.set(PORT_POSE,false);return;}
            var before=position();setPos(next);FlightTravel.faceTravel(this,next.subtract(before));dockingYaw=getYRot();portPose(p,0);captureTicks++;return;
        }
        int duration=net.jucent.createbattlecreatures.combat.CombatRules.config.approachTicks();double elapsed=landingTicks+1,progress=net.jucent.createbattlecreatures.assembly.DockingAnimation.travel(false,elapsed,duration,dockingAlign),smooth=progress;
        if(landingFrom==null)landingFrom=frame.local(position());Vec3 inside=p.getBlockPos().getCenter().add(0,-.2,0);
        Vec3 next=frame.transition(landingFrom,inside,smooth);
        var rotation=net.jucent.createbattlecreatures.assembly.DockingAnimation.attitude(dockRotation(p),dockingYaw,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(false,elapsed,duration,dockingAlign));
        float fold=net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(false,elapsed,duration,dockingAlign);
        if(!p.flightSpace(this).clearAnimation(flightPoint(position()),flightPoint(next),entityData.get(PORT_ROTATION),rotation,landingProgress(),fold)){p.releaseTraffic(this);landing=false;noPhysics=false;entityData.set(PORT_POSE,false);entityData.set(LANDING_PROGRESS,0f);return;}
        landingTicks++;portPose(p,net.jucent.createbattlecreatures.assembly.DockingAnimation.alignment(false,elapsed,duration,dockingAlign));setPos(next);setYRot(p.flightYaw());yBodyRot=getYRot();yHeadRot=getYRot();setXRot(0);entityData.set(LANDING_PROGRESS,net.jucent.createbattlecreatures.assembly.DockingAnimation.fold(false,elapsed,duration,dockingAlign));
        if(progress>=1){setXRot(0);if(p.store(this,false))return;landing=false;noPhysics=false;entityData.set(LANDING_PROGRESS,0f);}
    }

    private boolean loadedArea(Vec3 to,int margin){if(!(level() instanceof ServerLevel sl))return false;int minX=(int)Math.floor(Math.min(getX(),to.x)-margin)>>4,maxX=(int)Math.floor(Math.max(getX(),to.x)+margin)>>4,minZ=(int)Math.floor(Math.min(getZ(),to.z)-margin)>>4,maxZ=(int)Math.floor(Math.max(getZ(),to.z)+margin)>>4;for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)if(sl.getChunkSource().getChunkNow(x,z)==null)return false;return true;}
    private boolean shipDeparture(BeePortEntity port){return port!=null&&port.flightFrame().ship()!=null&&(isPhantom()||takeoffTicks>0&&distanceToSqr(port.worldCenter())<=100);}
    private void moveLoaded(Vec3 to){var homePort=port();if(shipDeparture(homePort)){if(isPhantom())flightAim=to;else navigateHull(homePort,to,FlightTravel.speed(this),false);return;}if(loadedArea(to,0))getNavigation().moveTo(to.x,to.y,to.z,flightSpeed());else getNavigation().stop();}
    private boolean fire(WeaponAim target,double range){
        if(!supplied())return false;
        double pitch=Math.toRadians(getXRot());Vec3 forward=Vec3.directionFromRotation(0,getYRot());
        Vec3 from=position().add(0,.5-.21875*Math.cos(pitch)-.875*Math.sin(pitch),0).add(forward.scale(.875*Math.cos(pitch)-.21875*Math.sin(pitch)));
        if(isParrot())from=ComponentTargeting.parrotMuzzle(this);
        Vec3 direction=target.point().subtract(from).normalize(),end=from.add(direction.scale(isParrot()?Math.min(range,from.distanceTo(target.point())+1):range));if(!loadedArea(end,0)||!loadedArea(from,0))return false;
        if(level().clip(new ClipContext(isParrot()?getEyePosition():position().add(0,.4,0),from,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return false;
        var wall=level().clip(new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));if(wall.getType()!=HitResult.Type.MISS)end=wall.getLocation();
        Vec3 ballisticEnd=end;
        var hit=ProjectileUtil.getEntityHitResult(level(),this,from,end,getBoundingBox().expandTowards(end.subtract(from)).inflate(1),e->e instanceof LivingEntity&&e.isAlive()&&e!=this);
        if(hit!=null&&!enemy(hit.getEntity())){cooldown=3;return false;}
        if(hit!=null)end=hit.getLocation();LivingEntity victim=hit!=null?(LivingEntity)hit.getEntity():null;
        var sl=(ServerLevel)level();
        if(mode()==ITEM){int slot=ammoSlot();var rule=bullet(cargo.getItem(slot));cargo.removeItem(slot,1);cooldown=rule.intervalTicks();end=applyBullet(rule,victim,from,end,ballisticEnd,direction);
            entityData.set(BODY_KICK,(float)BeeRules.config.bodyRecoilDegrees());entityData.set(TAIL_KICK,(float)BeeRules.config.tailCounterDegrees());sl.broadcastEntityEvent(this,(byte)-60);playSound(SoundEvents.CROSSBOW_SHOOT,.7f,1.4f);trace(sl,from,end,0);
        }else{
            var rule=liquid();var fluid=tank.getFluid().copy();tank.drain(rule.amountPerPulse(),FluidAction.EXECUTE);cooldown=rule.intervalTicks();
            if(victim!=null){if(rule.damage()>0)victim.hurt(attackDamage(),(float)rule.damage());if(rule.fireSeconds()>0)victim.igniteForSeconds(rule.fireSeconds());var contents=fluid.getOrDefault(DataComponents.POTION_CONTENTS,PotionContents.EMPTY);var cfg=BeeRules.config;for(var effect:contents.getAllEffects()){var type=effect.getEffect();if(type.value().isInstantenous()){if(cfg.potionInstantStrength()>0)type.value().applyInstantenousEffect(this,this,victim,effect.getAmplifier(),cfg.potionInstantStrength());}else if(cfg.potionDurationScale()>0){int duration=effect.getDuration()<0?cfg.maxPotionDurationTicks():(int)Math.max(1,Math.min(cfg.maxPotionDurationTicks(),effect.getDuration()*cfg.potionDurationScale()));victim.addEffect(new net.minecraft.world.effect.MobEffectInstance(type,duration,effect.getAmplifier(),effect.isAmbient(),effect.isVisible(),effect.showIcon()),this);}}}
            String fluidId=BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString();trace(sl,from,end,fluidId.equals("minecraft:lava")?1:fluidId.equals("create:potion")?3:2);sl.broadcastEntityEvent(this,(byte)-61);
        }
        net.jucent.createbattlecreatures.field.FieldService.pointAttackDone(this);
        return true;
    }
    private Vec3 applyBullet(BeeRules.Bullet rule,LivingEntity victim,Vec3 from,Vec3 impact,Vec3 ballisticEnd,Vec3 direction){
        var server=(ServerLevel)level();
        if(rule.blastRadius()>0){
            Vec3 center=impact.subtract(direction.scale(.05));
            double radius=rule.blastRadius();
            for(var target:server.getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(radius),this::enemy)){
                double distance=target.getBoundingBox().getCenter().distanceTo(center);
                if(distance>=radius||!net.jucent.createbattlecreatures.combat.CombatService.loadedRay(server,center,target.getEyePosition()))continue;
                if(server.clip(new ClipContext(center,target.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)continue;
                if(target.hurt(attackDamage(),(float)(rule.damage()*(1-distance/radius))))
                    target.knockback(rule.knockback(),center.x-target.getX(),center.z-target.getZ());
            }
            server.sendParticles(ParticleTypes.EXPLOSION,center.x,center.y,center.z,1,0,0,0,0);
            server.playSound(null,center.x,center.y,center.z,SoundEvents.GENERIC_EXPLODE,SoundSource.HOSTILE,.7f,1.1f);
            return impact;
        }
        if(rule.maxPierced()>1){
            List<Map.Entry<LivingEntity,Vec3>> hits=new ArrayList<>();
            for(var target:server.getEntitiesOfClass(LivingEntity.class,new AABB(from,ballisticEnd).inflate(1),e->e!=this&&e.isAlive()&&!e.isSpectator()))
                target.getBoundingBox().inflate(.1).clip(from,ballisticEnd).ifPresent(at->hits.add(Map.entry(target,at)));
            hits.sort(Comparator.comparingDouble(entry->entry.getValue().distanceToSqr(from)));
            int pierced=0;
            for(var entry:hits){
                if(!enemy(entry.getKey()))return entry.getValue();
                var target=entry.getKey();
                if(target.hurt(attackDamage(),(float)rule.damage()))target.knockback(rule.knockback(),-direction.x,-direction.z);
                if(++pierced>=rule.maxPierced())return entry.getValue();
            }
            return ballisticEnd;
        }
        if(victim!=null&&victim.hurt(attackDamage(),(float)rule.damage()))victim.knockback(rule.knockback(),-direction.x,-direction.z);
        return impact;
    }
    private net.minecraft.world.damagesource.DamageSource attackDamage(){var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create_battle_creatures","bee_attack"));return new net.minecraft.world.damagesource.DamageSource(registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(key),this,this);}
    private static void trace(ServerLevel sl,Vec3 from,Vec3 end,int type){int count=Math.min(12,Math.max(2,(int)from.distanceTo(end)));for(int i=0;i<count;i++){Vec3 at=from.lerp(end,(double)i/count);sl.sendParticles(type==0?ParticleTypes.CRIT:type==1?ParticleTypes.FALLING_LAVA:type==3?ParticleTypes.EFFECT:ParticleTypes.FALLING_WATER,at.x,at.y,at.z,1,.02,.02,.02,0);}}
    @Override public void tick(){
        if(level().isClientSide){
            previousFold=visualFold;visualFold=landingProgress();if(tickCount==0)previousFold=visualFold;
            var q=portRotation();dockingOrientation.tick(q==null?net.jucent.createbattlecreatures.assembly.DockingAnimation.upright(getYRot()):q);
        }
        if(!level().isClientSide&&(appliedAssemblyRules!=BeeRules.config||isParrot()&&appliedParrotRules!=ParrotRules.config))setAssembly(assembly());
        if(!level().isClientSide&&emergencyReturn&&!docked())setHealth(1);
        if(!level().isClientSide&&!emergencyReturn&&assembled()&&getHealth()<=getMaxHealth()*BeeRules.config.retreatHealthFraction())startEmergencyReturn();
        boolean watchAttack=isPhantom()&&level() instanceof ServerLevel;
        Vec3 before=watchAttack?position():null;
        if(watchAttack)attackSteering=false;
        super.tick();
        if(watchAttack){

            if(flightAim==null)attackSteering=false;
            checkAttackStall((ServerLevel)level(),before);
        }
        if(level().isClientSide&&isGuardian()&&(guardianBeam()==1||guardianBeam()==2)&&!isSilent())guardianChargeSound.accept(this);
        if(isPhantom()){
            if(!level().isClientSide){if(!servicing())reloadAircraft(1);if(flightAim==null||returning||landing||takeoff)entityData.set(AIR_PITCH,getXRot());}
            else {if(payloadKind()!=0)lastPayloadKind=payloadKind();if(shotAnimationTicks>0)shotAnimationTicks--;}
        }
        if(!level().isClientSide){setNoGravity(!AircraftPose.rests(assembled(),servicing(),groundPlaced,takeoff,landing));net.jucent.createbattlecreatures.combat.MachineFlightSounds.aircraft(this);}
        if(level().isClientSide){
            tickFlightAttitude();previousRecoil=recoil;recoilVelocity=BeeRules.recoilVelocity(recoil,recoilVelocity);recoil=BeeRules.recoilStep(recoil,recoilVelocity);if(sprayTicks>0)sprayTicks--;
        }
    }
    @Override public void handleEntityEvent(byte event){if(event==-62||event==-63){shotRight=event==-63;shotAnimationTicks=8;recoilVelocity=BeeRules.recoilKick(recoilVelocity);return;}if(event==-60){recoilVelocity=BeeRules.recoilKick(recoilVelocity);return;}if(event==-61){sprayTicks=6;return;}super.handleEntityEvent(event);}
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        if(net.jucent.createbattlecreatures.assembly.MachineDelivery.active(this))return InteractionResult.FAIL;
        if(!ownedBy(player))return InteractionResult.PASS;ItemStack held=player.getItemInHand(hand);
        if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&(ComponentTargeting.component(player.getOffhandItem())||net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(player.getOffhandItem())))return InteractionResult.PASS;
        if(net.jucent.createbattlecreatures.combat.MachineRecovery.wrench(held)&&!player.isShiftKeyDown())return wrenchInteract(player);
        if(held.getItem() instanceof GuardianComponentItem component)return changeGuardian(player,held,component.head,component.lensType,false);
        if(held.getItem() instanceof AssemblyComponentItem component)return installComponent(player,held,component);
        if(ComponentTargeting.component(held)){if(!level().isClientSide)player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.incompatible"),true);return InteractionResult.sidedSuccess(level().isClientSide);}
        if(player.isShiftKeyDown()&&held.isEmpty()){if(!level().isClientSide)player.displayClientMessage(Component.translatable("create_battle_creatures.message.machine.status",getDisplayName(),isGuardian()?Component.translatable("guardian.create_battle_creatures.head."+guardianAssembly().head()):mode()==ITEM?Component.translatable("create_battle_creatures.message.machine.gun"):mode()==FLUID?Component.translatable("create_battle_creatures.message.machine.sprayer"):Component.translatable("create_battle_creatures.message.machine.no_weapon"),returning?Component.translatable("create_battle_creatures.message.machine.returning"):docked()?Component.translatable("create_battle_creatures.message.machine.docked"):Component.translatable("create_battle_creatures.message.machine.combat")),true);return InteractionResult.sidedSuccess(level().isClientSide);}
        if(mode()==FLUID){if(level().isClientSide)return InteractionResult.SUCCESS;
            if(PotionFluidHandler.isPotionItem(held)){var fluid=PotionFluidHandler.getFluidFromPotionItem(held);if(tank.fill(fluid,FluidAction.SIMULATE)==fluid.getAmount()){tank.fill(fluid,FluidAction.EXECUTE);if(!player.getAbilities().instabuild){held.shrink(1);give(player,new ItemStack(Items.GLASS_BOTTLE));}}return InteractionResult.CONSUME;}
            if(FluidUtil.interactWithFluidHandler(player,hand,tank))return InteractionResult.CONSUME;
            player.displayClientMessage(Component.translatable("create_battle_creatures.message.machine.tank",tank.getFluidAmount(),tank.getCapacity()),true);return InteractionResult.CONSUME;}
        if(isGuardian()){if(!level().isClientSide){refreshMaintenance();if(!cargo.stillValid(player)){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.grounded"),true);return InteractionResult.CONSUME;}player.openMenu(new SimpleMenuProvider((id,inv,p)->new GuardianCargoMenu(id,inv,this),Component.translatable("container.create_battle_creatures.guardian")));}return InteractionResult.sidedSuccess(level().isClientSide); }
        if(mode()==ITEM||isPhantom()){if(!level().isClientSide){if(isPhantom())unloadRacks(player);player.openMenu(new SimpleMenuProvider((id,inv,p)->new net.minecraft.world.inventory.HopperMenu(id,inv,cargo),isGuardian()?Component.translatable("container.create_battle_creatures.guardian"):isParrot()?Component.translatable("container.create_battle_creatures.parrot"):Component.translatable(isPhantom()?"create_battle_creatures.container.phantom":"create_battle_creatures.container.bee")));}return InteractionResult.sidedSuccess(level().isClientSide);}
        if(!level().isClientSide)player.displayClientMessage(Component.translatable(isParrot()?"assembly.create_battle_creatures.install_parrot":"assembly.create_battle_creatures.install_bee"),true);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private static void give(Player p,ItemStack s){if(!s.isEmpty()&&!p.addItem(s))p.drop(s,false);}
    private boolean canModify(){return (isGuardian()?guardianCargoAccessible():(servicing()||docked()&&onGround())&&!takeoff&&!landing&&commitment==null&&!redstoneSortie)&&viewers==0;}
    private boolean guardianCargoAccessible(){
        if(takeoff||landing||commitment!=null||redstoneSortie)return false;
        return servicing()||docked()&&(onGround()||groundPlaced&&level().getBlockCollisions(this,getBoundingBox().move(0,-.0625,0)).iterator().hasNext());
    }
    private InteractionResult wrenchInteract(Player player){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(!servicing()&&!docked()){
            if(emergencyReturn||takeoff||landing||viewers>0){
                player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.service_busy"),true);
                return InteractionResult.CONSUME;
            }
            beginMaintenance();getNavigation().stop();
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            setDeltaMovement(Vec3.ZERO);setXRot(0);
            entityData.set(AIR_PITCH,0f);
            playSound(SoundEvents.IRON_TRAPDOOR_OPEN,.6f,1.2f);
            player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.field_maintenance",BeeRules.config.maintenanceTicks()/20),true);
            return InteractionResult.CONSUME;
        }
        return removeComponent(player);
    }
    private InteractionResult removeComponent(Player player){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        refreshMaintenance();
        if(!canModify()){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.grounded"),true);return InteractionResult.CONSUME;}
        var part=ComponentTargeting.aimed(this,player);
        if(isGuardian()){
            var optics=guardianAssembly();
            if(optics.lens())return changeGuardian(player,ItemStack.EMPTY,0,optics.lensType(),true);
            if(optics.head()!=GuardianAssembly.NONE)return changeGuardian(player,ItemStack.EMPTY,optics.head(),0,true);
            player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.aim_component"),true);return InteractionResult.CONSUME;
        }
        var slot=switch(part){case WEAPON->isPhantom()?AssemblyComponentItem.Slot.PHANTOM_WEAPON:AssemblyComponentItem.Slot.BEE_WEAPON;case ARMOR->AssemblyComponentItem.Slot.ARMOR;case WINGS->AssemblyComponentItem.Slot.WINGS;default->null;};
        if(slot==null){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.aim_component"),true);return InteractionResult.CONSUME;}
        return isGuardian()?InteractionResult.CONSUME:changeComponent(player,ItemStack.EMPTY,slot,0);
    }
    private InteractionResult changeGuardian(Player player,ItemStack held,int value,int lensType,boolean remove){
        if(!isGuardian()){if(!level().isClientSide)player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.incompatible"),true);return InteractionResult.sidedSuccess(level().isClientSide);}
        if(level().isClientSide)return InteractionResult.SUCCESS;refreshMaintenance();
        if(!canModify()){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.grounded"),true);return InteractionResult.CONSUME;}
        var before=guardianAssembly();boolean lens=value==0;
        if(!remove&&lens&&before.head()==GuardianAssembly.NONE){
            player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.guardian_head_required"),true);
            return InteractionResult.CONSUME;
        }
        int old=lens?before.lensType():before.head();int next=remove?0:lens?lensType:value;
        if(old==next){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.unchanged"),true);return InteractionResult.CONSUME;}
        releaseFireControl();setGuardianAssembly(lens?before.withLens(next):before.withHead(next));
        if(!remove&&!player.getAbilities().instabuild)held.shrink(1);
        if(old!=0&&(remove||!player.getAbilities().instabuild))give(player,lens?GuardianComponentItem.lens(old):GuardianComponentItem.stack(old));
        groundPlaced=!servicing()||!assembled();entityData.set(DOCKED,groundPlaced);setNoGravity(!groundPlaced);playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,.6f,1.2f);
        player.displayClientMessage(Component.translatable(assembled()?"assembly.create_battle_creatures.complete":"assembly.create_battle_creatures.incomplete"),true);return InteractionResult.CONSUME;
    }
    private InteractionResult installComponent(Player player,ItemStack held,AssemblyComponentItem component){
        boolean appropriate=!isGuardian()&&(isParrot()?component.slot==AssemblyComponentItem.Slot.BEE_WEAPON&&component.value==ITEM:isPhantom()?component.slot!=AssemblyComponentItem.Slot.BEE_WEAPON:component.slot==AssemblyComponentItem.Slot.BEE_WEAPON);
        if(!appropriate){if(!level().isClientSide)player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.incompatible"),true);return InteractionResult.sidedSuccess(level().isClientSide);}
        if(level().isClientSide)return InteractionResult.SUCCESS;
        refreshMaintenance();
        if(!canModify()){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.grounded"),true);return InteractionResult.CONSUME;}
        return changeComponent(player,held,component.slot,component.value);
    }
    private InteractionResult changeComponent(Player player,ItemStack held,AssemblyComponentItem.Slot slot,int value){
        var previous=assembly();int old=switch(slot){case BEE_WEAPON,PHANTOM_WEAPON->previous.weapon();case ARMOR->previous.armor();case WINGS->previous.wings();};
        if(old==value){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.unchanged"),true);return InteractionResult.CONSUME;}
        boolean weapon=slot==AssemblyComponentItem.Slot.BEE_WEAPON||slot==AssemblyComponentItem.Slot.PHANTOM_WEAPON;
        if(weapon&&(!cargo.isEmpty()||!tank.isEmpty()||leftRack!=0||rightRack!=0)){player.displayClientMessage(Component.translatable("assembly.create_battle_creatures.empty_storage"),true);return InteractionResult.CONSUME;}
        var next=switch(slot){case BEE_WEAPON,PHANTOM_WEAPON->previous.withWeapon(value);case ARMOR->previous.withArmor(value);case WINGS->previous.withWings(value);};
        var previousPort=port();setAssembly(next);
        if(previousPort!=null&&!previousPort.accepts(this)){previousPort.unbind(getUUID());home=null;}
        returning=false;groundPlaced=!servicing()||!assembled();entityData.set(DOCKED,groundPlaced);setNoGravity(!groundPlaced);
        if(value!=0&&!player.getAbilities().instabuild)held.shrink(1);
        if(value==0||!player.getAbilities().instabuild)give(player,AssemblyComponentItem.previous(slot,old));
        playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,.6f,1.2f);
        player.displayClientMessage(Component.translatable(next.complete(isPhantom())?"assembly.create_battle_creatures.complete":"assembly.create_battle_creatures.incomplete"),true);
        return InteractionResult.CONSUME;
    }
    private void unloadRacks(Player player){
        for(int kind:new int[]{leftRack,rightRack})if(kind>0){var item=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.values()[kind-1].stack();var rest=cargo.addItem(item);if(!rest.isEmpty())give(player,rest);}
        leftRack=0;rightRack=0;reloadTicks=0;syncPayload();
    }
    @Override protected void dropCustomDeathLoot(ServerLevel sl,net.minecraft.world.damagesource.DamageSource source,boolean recent){}
    @Override public void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);if(isGuardian()){guardianAssembly().save(tag);guardianEnergy.save(tag);}maintenance.save(tag);tag.putInt("LeftRack",leftRack);tag.putInt("RightRack",rightRack);tag.putInt("RackReload",reloadTicks);tag.putBoolean("MechanicalPhantom",isPhantom());tag.putBoolean("MechanicalParrot",isParrot());if(isGuardian())tag.putBoolean("MechanicalGuardian",true);tag.putLong("IdleUntil",idleUntil);if(commitment!=null)tag.putUUID("Commitment",commitment);tag.putBoolean("Takeoff",takeoff);tag.putBoolean("TakeoffToData",takeoffToData);tag.putInt("TakeoffTicks",takeoffTicks);tag.putInt("DockingAlign",dockingAlign);tag.putFloat("DockingYaw",dockingYaw);if(takeoffShip!=null)tag.putUUID("TakeoffShip",takeoffShip);if(takeoffFrom!=null){tag.putDouble("TakeoffX",takeoffFrom.x);tag.putDouble("TakeoffY",takeoffFrom.y);tag.putDouble("TakeoffZ",takeoffFrom.z);}tag.putBoolean("GroundPlaced",groundPlaced);tag.putBoolean("RedstoneSortie",redstoneSortie);if(owner!=null)tag.putUUID("BeeOwner",owner);rememberHomeNetwork();tag.putBoolean("HomeNetworkKnown",homeNetworkKnown);if(homeNetwork!=null)tag.putUUID("HomeNetwork",homeNetwork);if(home!=null)tag.putLong("BeeHome",home.asLong());assembly().save(tag);tag.put("Cargo",cargo.createTag(registryAccess()));tag.put("Tank",tank.writeToNBT(registryAccess(),new CompoundTag()));tag.putBoolean("Returning",returning);tag.putBoolean("EmergencyReturn",emergencyReturn);}
    @Override public void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);if(isGuardian()){setGuardianAssembly(GuardianAssembly.load(tag));guardianEnergy.load(tag);}maintenance.load(tag);maintenance.limit(level().getGameTime(),BeeRules.config.maintenanceTicks());leftRack=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.validRackId(tag.getInt("LeftRack"));rightRack=net.jucent.createbattlecreatures.ordnance.AircraftAmmunition.validRackId(tag.getInt("RightRack"));syncPayload();reloadTicks=Math.max(0,tag.getInt("RackReload"));idleUntil=tag.getLong("IdleUntil");commitment=tag.hasUUID("Commitment")?tag.getUUID("Commitment"):null;takeoff=tag.getBoolean("Takeoff");takeoffToData=tag.getBoolean("TakeoffToData");takeoffTicks=Math.max(0,tag.getInt("TakeoffTicks"));dockingAlign=Math.max(6,Math.min(26,tag.getInt("DockingAlign")));dockingYaw=tag.contains("DockingYaw")?tag.getFloat("DockingYaw"):getYRot();takeoffShip=tag.hasUUID("TakeoffShip")?tag.getUUID("TakeoffShip"):null;takeoffFrom=tag.contains("TakeoffX")?new Vec3(tag.getDouble("TakeoffX"),tag.getDouble("TakeoffY"),tag.getDouble("TakeoffZ")):null;takeoffEnd=takeoffFrom==null?null:takeoffFrom.add(0,2.5,0);groundPlaced=tag.getBoolean("GroundPlaced");redstoneSortie=tag.getBoolean("RedstoneSortie");owner=tag.hasUUID("BeeOwner")?tag.getUUID("BeeOwner"):null;entityData.set(OWNER,Optional.ofNullable(owner));home=tag.contains("BeeHome")?BlockPos.of(tag.getLong("BeeHome")):null;homeNetworkKnown=tag.getBoolean("HomeNetworkKnown");homeNetwork=tag.hasUUID("HomeNetwork")?tag.getUUID("HomeNetwork"):null;var loadedAssembly=AircraftAssembly.load(tag,isPhantom());setAssembly(isGuardian()?new AircraftAssembly(ITEM,0,0):isParrot()?new AircraftAssembly(loadedAssembly.weapon()==ITEM?ITEM:NONE,0,0):loadedAssembly);if(tag.contains("Health"))setHealth(Math.min(getMaxHealth(),tag.getFloat("Health")));cargo.fromTag(tag.getList("Cargo",Tag.TAG_COMPOUND),registryAccess());tank.readFromNBT(registryAccess(),tag.getCompound("Tank"));tank.setCapacity(BeeRules.config.tankCapacity());if(tank.getFluidAmount()>tank.getCapacity())tank.getFluid().setAmount(tank.getCapacity());returning=tag.getBoolean("Returning");emergencyReturn=tag.getBoolean("EmergencyReturn");entityData.set(SERVICING,servicing());boolean resting=AircraftPose.rests(assembled(),servicing(),groundPlaced,takeoff,landing);entityData.set(DOCKED,resting);setNoGravity(!resting);}
}
