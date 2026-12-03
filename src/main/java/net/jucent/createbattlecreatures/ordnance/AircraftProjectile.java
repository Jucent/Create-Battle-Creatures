package net.jucent.createbattlecreatures.ordnance;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.combat.CombatService;
import net.jucent.createbattlecreatures.combat.ReconBat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class AircraftProjectile extends Projectile implements ItemSupplier {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(
        AircraftProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GRAVITY = SynchedEntityData.defineId(
        AircraftProjectile.class, EntityDataSerializers.FLOAT);
    private int age;
    private int penetratedBlocks;
    private boolean impacted;
    private java.util.UUID controller;
    private boolean forcedAttack;

    public AircraftProjectile(EntityType<? extends AircraftProjectile> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static boolean launch(ServerLevel level, Entity owner, AircraftAmmunition kind,
                                 Vec3 origin, Vec3 direction) {
        if (direction.lengthSqr() < .0001 || !level.hasChunkAt(BlockPos.containing(origin))) return false;
        var projectile = BionicTechMod.AIRCRAFT_PROJECTILE.get().create(level);
        if (projectile == null) return false;
        projectile.entityData.set(KIND, kind.ordinal());
        projectile.entityData.set(GRAVITY, (float) kind.profile().gravity());
        if (owner instanceof MechanicalBee bee) {projectile.controller = bee.owner();projectile.forcedAttack=net.jucent.createbattlecreatures.field.FieldService.forcedAttack(bee);}
        projectile.setOwner(owner);
        projectile.setPos(origin);
        projectile.setDeltaMovement(direction.normalize().scale(kind.profile().speed()));
        return level.addFreshEntity(projectile);
    }

    public AircraftAmmunition kind() {
        return AircraftAmmunition.values()[entityData.get(KIND)];
    }

    private boolean scriptedPreview;
    public void preview(AircraftAmmunition kind,Vec3 heading){
        if(!level().isClientSide)return;
        scriptedPreview=true;
        entityData.set(KIND,kind.ordinal());
        setDeltaMovement(heading);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(GRAVITY, .06f);
    }

    @Override public ItemStack getItem() {
        return kind().stack();
    }

    @Override public void tick() {
        if(scriptedPreview)return;
        super.tick();
        var movement = getDeltaMovement();
        var next = position().add(movement);
        if (!level().isClientSide) {
            var server = (ServerLevel) level();
            if (++age > kind().profile().lifetimeTicks()
                    || !CombatService.loadedRay(server, position(), next)) {
                discard();
                return;
            }
            var hit = kind() == AircraftAmmunition.ARMOR_PIERCING_BOMB && movement.y < 0 && penetratedBlocks < BombPenetration.MAX_BLOCKS
                ? piercingHit(server, next) : ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                impact(server, hit.getLocation());
                return;
            }
        } else if (!kind().isBomb()) {
            level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0, 0, 0);
        }
        setPos(next);
        setDeltaMovement(movement.add(0, -entityData.get(GRAVITY), 0));
        ProjectileUtil.rotateTowardsMovement(this, .3f);
    }

    private HitResult piercingHit(ServerLevel level, Vec3 next) {
        Vec3 from = position();
        while (true) {
            var block = BombPenetration.clip(level, this, from, next, java.util.Set.of());
            var end = block.getType() == HitResult.Type.BLOCK ? block.getLocation() : next;
            var entity = ProjectileUtil.getEntityHitResult(level, this, from, end,
                getBoundingBox().expandTowards(getDeltaMovement()).inflate(1), this::canHitEntity);
            if (entity != null) return entity;
            if (block.getType() == HitResult.Type.MISS || penetratedBlocks >= BombPenetration.MAX_BLOCKS
                    || !BombPenetration.breakThrough(level, getOwner() == null ? this : getOwner(), block)) return block;
            penetratedBlocks++;
        }
    }

    @Override protected boolean canHitEntity(Entity entity) {
        if(forcedAttack)return entity!=getOwner()&&super.canHitEntity(entity)&&entity instanceof LivingEntity&&entity.isAlive()&&!entity.isSpectator();
        return super.canHitEntity(entity) && entity instanceof LivingEntity
            && !(entity instanceof MechanicalBee) && !(entity instanceof ReconBat)
            && !(entity instanceof Player) && !(entity instanceof TamableAnimal pet && pet.isTame());
    }

    private boolean damageable(LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || !canHitEntity(target)) return false;
        if(forcedAttack)return true;
        if (getOwner() instanceof MechanicalBee bee) return bee.enemy(target);
        if (controller != null && level() instanceof ServerLevel server) {
            return CombatService.enemy(target, controller, server, null);
        }
        return !target.isAlliedTo(getOwner() == null ? this : getOwner());
    }

    private void impact(ServerLevel server, Vec3 location) {
        if (impacted) return;
        impacted = true;
        var ammunition = kind();
        var profile = ammunition.profile();
        Vec3 center = location.subtract(getDeltaMovement().normalize().scale(.05));
        var source = server.damageSources().explosion(this, getOwner());
        for (var target : server.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(profile.radius()), this::damageable)) {
            double distance = target.getBoundingBox().getCenter().distanceTo(center);
            if (distance >= profile.radius() || !CombatService.loadedRay(server, center, target.getEyePosition())) continue;
            if (server.clip(new ClipContext(center, target.getEyePosition(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
            float damage = ammunition.blastDamage(profile, distance);
            if (target.hurt(source, damage)) {
                target.knockback(profile.knockback(), center.x - target.getX(), center.z - target.getZ());
                if (profile.fireSeconds() > 0) target.igniteForSeconds(profile.fireSeconds());
            }
        }
        server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        if (profile.fireSeconds() > 0) {
            server.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 36,
                profile.radius() * .4, .3, profile.radius() * .4, .04);
        }
        server.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE,
            SoundSource.HOSTILE, 1.5f, .9f + random.nextFloat() * .2f);
        if (profile.terrainDamage()) {
            var calculator = new net.minecraft.world.level.ExplosionDamageCalculator() {
                @Override public boolean shouldDamageEntity(net.minecraft.world.level.Explosion explosion, Entity entity) {
                    return false;
                }
                @Override public float getKnockbackMultiplier(Entity entity) {
                    return 0;
                }
            };
            server.explode(this, source, calculator, center, (float) (profile.radius() / 2),
                !kind().hasFirePatch()&&profile.fireSeconds()>0, Level.ExplosionInteraction.MOB);
        }
        if (kind() == AircraftAmmunition.INCENDIARY_BOMB) {
            if (profile.fireSeconds() > 0 && net.neoforged.neoforge.event.EventHooks.canEntityGrief(server, getOwner() == null ? this : getOwner()))
                ImpactFire.igniteNearby(server, center, profile.radius());
            ImpactFire.placePatch(server, center, profile.radius(), profile.fireSeconds(), 8);
        } else if (kind().hasFirePatch()) ImpactFire.placePatch(server,center,profile.radius(),profile.fireSeconds());
        discard();
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Ammunition", kind().name());
        tag.putInt("FlightAge", age);
        if (penetratedBlocks > 0) tag.putInt("PenetratedBlocks", penetratedBlocks);
        tag.putFloat("FlightGravity", entityData.get(GRAVITY));
        tag.putBoolean("ForcedAttack",forcedAttack);
        if (controller != null) tag.putUUID("Controller", controller);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        try {
            entityData.set(KIND, AircraftAmmunition.valueOf(tag.getString("Ammunition")).ordinal());
        } catch (IllegalArgumentException exception) {
            entityData.set(KIND, 0);
        }
        age = Math.max(0, tag.getInt("FlightAge"));
        penetratedBlocks = Math.clamp(tag.getInt("PenetratedBlocks"), 0, BombPenetration.MAX_BLOCKS);
        float gravity = tag.contains("FlightGravity") ? tag.getFloat("FlightGravity") : (float) kind().profile().gravity();
        entityData.set(GRAVITY, Float.isFinite(gravity) ? Math.max(0, Math.min(.2f, gravity)) : .06f);
        controller = tag.hasUUID("Controller") ? tag.getUUID("Controller") : null;
        forcedAttack=tag.getBoolean("ForcedAttack");
    }
}
