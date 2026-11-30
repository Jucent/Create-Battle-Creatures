package net.jucent.createbattlecreatures.combat;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.Level;
public final class ReconBat extends PathfinderMob {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Float> WINGS=net.minecraft.network.syncher.SynchedEntityData.defineId(ReconBat.class,net.minecraft.network.syncher.EntityDataSerializers.FLOAT);
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder){super.defineSynchedData(builder);builder.define(WINGS,0f);builder.define(PORT_POSE,false);builder.define(PORT_ROTATION,new org.joml.Quaternionf());}
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> PORT_POSE=net.minecraft.network.syncher.SynchedEntityData.defineId(ReconBat.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<org.joml.Quaternionf> PORT_ROTATION=net.minecraft.network.syncher.SynchedEntityData.defineId(ReconBat.class,net.minecraft.network.syncher.EntityDataSerializers.QUATERNION);
    public org.joml.Quaternionf portRotation(){return entityData.get(PORT_POSE)?new org.joml.Quaternionf(entityData.get(PORT_ROTATION)):null;}
    private float previousWings,visualWings;
    private final net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation orientation=new net.jucent.createbattlecreatures.assembly.DockingAnimation.Orientation();
    public org.joml.Quaternionf portRotation(float partial){return entityData.get(PORT_POSE)?orientation.sample(partial):null;}
    public float wingAmount(float partial){return level().isClientSide?net.minecraft.util.Mth.lerp(partial,previousWings,visualWings):wingAmount();}
    public float wingAmount(){return entityData.get(WINGS);}
    public void previewReturn(){if(level().isClientSide)entityData.set(WINGS,1f);}
    public BlockPos stationPos=BlockPos.ZERO;public int slot;public java.util.UUID scoutId;
    public ReconBat(EntityType<? extends ReconBat> t,Level l){super(t,l);setNoAi(true);setNoGravity(true);noPhysics=true;}
    public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.3);}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source){return net.minecraft.sounds.SoundEvents.BAT_HURT;}
    @Override public boolean shouldBeSaved(){return net.jucent.createbattlecreatures.field.FieldService.linked(this)||net.jucent.createbattlecreatures.assembly.MachineDelivery.active(this);}
    public void deliveryWings(){entityData.set(WINGS,1f);}
    @Override public boolean canBeSeenAsEnemy(){return false;}
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        if(!(source.getEntity() instanceof net.minecraft.world.entity.player.Player))return false;
        if(isInvulnerableTo(source)||amount<=0)return false;
        if(net.jucent.createbattlecreatures.field.FieldService.linked(this)&&getHealth()-amount<=getMaxHealth()*net.jucent.createbattlecreatures.bee.BeeRules.config.retreatHealthFraction()){setHealth(1);getPersistentData().putBoolean("FieldEmergency",true);return true;}
        if(level() instanceof ServerLevel server&&server.getBlockEntity(stationPos) instanceof ReconStationEntity station&&getHealth()-amount<=getMaxHealth()*net.jucent.createbattlecreatures.bee.BeeRules.config.retreatHealthFraction()){setHealth(1);station.disableScout(slot);return true;}
        boolean result=super.hurt(source,amount);
        if(isAlive()&&level() instanceof ServerLevel server&&server.getBlockEntity(stationPos) instanceof ReconStationEntity station)
            station.scoutHealth(slot,getHealth());
        return result;
    }
    @Override public void tick(){if(level().isClientSide){previousWings=visualWings;visualWings=wingAmount();if(tickCount==0)previousWings=visualWings;var q=portRotation();orientation.tick(q==null?net.jucent.createbattlecreatures.assembly.DockingAnimation.upright(getYRot()):q);}super.tick();if(level() instanceof ServerLevel)entityData.set(PORT_POSE,false);setNoGravity(true);if(level() instanceof ServerLevel sl){if(net.jucent.createbattlecreatures.assembly.MachineDelivery.tick(sl,this)){deliveryWings();return;}if(net.jucent.createbattlecreatures.field.FieldService.linked(this)){boolean emergency=getPersistentData().getBoolean("FieldEmergency");if(emergency)setHealth(1);entityData.set(WINGS,1f);net.jucent.createbattlecreatures.field.FieldService.passive(this,emergency);yBodyRot=getYRot();MachineFlightSounds.scout(this);return;}if(!sl.hasChunkAt(stationPos)||!(sl.getBlockEntity(stationPos) instanceof ReconStationEntity s)||slot<0||slot>=4||!s.ownsVisual(this)||!s.flying(slot)||!s.hasObservers(slot)){discard();return;}if(s.scoutDisabled(slot))setHealth(1);entityData.set(WINGS,s.wingAmount(slot));var rotation=s.dockingRotation(slot);entityData.set(PORT_POSE,rotation!=null);if(rotation!=null)entityData.set(PORT_ROTATION,rotation);var p=s.scoutPosition(slot);var d=p.subtract(position());if(rotation!=null)setYRot(s.dockingYaw(slot));else if(d.horizontalDistanceSqr()>1e-8)setYRot((float)(Math.toDegrees(Math.atan2(d.z,d.x))-90));yBodyRot=getYRot();setPos(p);if(wingAmount()>.2f)MachineFlightSounds.scout(this);}}
    @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source){return getPersistentData().getBoolean("FieldEmergency")||level().getBlockEntity(stationPos) instanceof ReconStationEntity station&&station.scoutDisabled(slot)||super.isInvulnerableTo(source);}
    @Override public void die(net.minecraft.world.damagesource.DamageSource source){
        if(net.jucent.createbattlecreatures.field.FieldService.linked(this)){setHealth(1);getPersistentData().putBoolean("FieldEmergency",true);return;}
        if(level() instanceof ServerLevel server&&server.hasChunkAt(stationPos)&&server.getBlockEntity(stationPos) instanceof ReconStationEntity station){
            setHealth(1);station.disableScout(slot);return;
        }
        discard();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){super.addAdditionalSaveData(t);t.putLong("Station",stationPos.asLong());t.putInt("Slot",slot);if(scoutId!=null)t.putUUID("ScoutId",scoutId);}
    @Override public void readAdditionalSaveData(CompoundTag t){super.readAdditionalSaveData(t);stationPos=BlockPos.of(t.getLong("Station"));slot=t.getInt("Slot");scoutId=t.hasUUID("ScoutId")?t.getUUID("ScoutId"):null;}
}
