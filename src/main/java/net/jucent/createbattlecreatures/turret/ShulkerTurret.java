package net.jucent.createbattlecreatures.turret;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.combat.*;
import net.jucent.createbattlecreatures.compat.MovingStructures;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.*;

public final class ShulkerTurret extends BlockEntity {
    public UUID owner,network;
    private UUID unit=UUID.randomUUID();
    public boolean recovering;
    private LivingEntity target;
    private Vec3 aimPoint;
    private Vec3 aimRelative;
    private MovingStructures.Frame firingFrame;
    private MovingStructures.RaySpace firingRays;
    public boolean powered;
    private long holdUntil,nextShot;
    private int supplyCursor;
    public float yaw,pitch,open,previousYaw,previousPitch,previousOpen;
    private int coverDirection;
    public long shotAt=-1000;
    public boolean rightBarrel;
    private float goalYaw,goalPitch,goalOpen;
    private int interpolationTicks;
    private boolean receivedVisual;
    private float sentYaw,sentPitch,sentOpen;
    public final ItemStackHandler ammunition=new ItemStackHandler(1){
        @Override public boolean isItemValid(int slot,ItemStack stack){return BeeAmmo.rule(stack)!=null;}
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    public ShulkerTurret(BlockPos pos,BlockState state){super(BionicTechMod.SHULKER_TURRET_TYPE.get(),pos,state);}
    public Direction mount(){return getBlockState().getValue(ShulkerTurretBlock.FACING);}
    public Direction supplyFace(){return mount().getOpposite();}
    public Vec3 worldCenter(){return MovingStructures.frame(level,worldPosition).center();}
    private MovingStructures.Frame frame(){return firingFrame==null?MovingStructures.frame(level,worldPosition):firingFrame;}
    public boolean mayOperate(Player player){return owner==null||net.jucent.createbattlecreatures.bee.BeeRules.mayOperate(owner,player.getUUID());}
    public void resetIdentity(){unit=UUID.randomUUID();nextShot=0;resetAim();}
    public void resetAim(){
        if(level instanceof ServerLevel server)CombatService.releaseTarget(server,unit);
        target=null;aimPoint=null;holdUntil=0;yaw=pitch=open=0;previousYaw=previousPitch=previousOpen=0;coverDirection=0;sync();
    }
    @Override public void onLoad(){super.onLoad();NetworkMembers.loaded(this);}
    @Override public void setRemoved(){if(level instanceof ServerLevel server)CombatService.releaseTarget(server,unit);super.setRemoved();}
    public void writeFrequency(ItemStack item){
        if(network==null||level==null)return;
        var tag=new CompoundTag();tag.putUUID("BattleStation",network);tag.putString("BattleDimension",level.dimension().location().toString());tag.putString("BattleAddress",network.toString().substring(0,8));
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }
    public Component status(){return Component.translatable("turret.create_battle_creatures.status",
        Component.translatable(powered?"turret.create_battle_creatures.active":"turret.create_battle_creatures.standby"),
        ammunition.getStackInSlot(0).getCount(),Component.translatable(network==null?"turret.create_battle_creatures.local":"turret.create_battle_creatures.network"));}
    private ReconStationEntity station(){
        if(!(level instanceof ServerLevel server)||network==null)return null;
        var station=CombatService.station(server,network);
        Vec3 center=frame().center();
        return frame().valid()&&station!=null&&station.enabled&&station.inRange(center.x,center.z)?station:null;
    }
    private boolean enemy(LivingEntity entity){
        var station=station();
        return level instanceof ServerLevel server&&CombatService.enemy(entity,owner,server,station==null?null:station.filterRules());
    }
    private double range(BeeRules.Bullet bullet){return Math.min(TurretRules.config.maximumRange(),bullet.range());}
    private boolean reachable(LivingEntity entity,BeeRules.Bullet bullet){
        if(!enemy(entity))return false;
        return solution(entity,bullet,(a,b)->true)!=null;
    }
    private TurretTargeting.Solution solution(LivingEntity entity,BeeRules.Bullet bullet,java.util.function.BiPredicate<Vec3,Vec3> visibility){
        return TurretTargeting.solve(worldPosition,mount(),entity.getBoundingBox(),rightBarrel,range(bullet),TurretRules.config.minimumElevation(),TurretRules.config.maximumElevation(),visibility,frame());
    }
    private boolean clear(ServerLevel server,Vec3 from,Vec3 to){
        return TurretTargeting.loadedEnd(from,to,server::hasChunk).distanceToSqr(to)<1e-12&&rays(server).hit(from,to)==null;
    }
    private MovingStructures.RaySpace rays(ServerLevel server){
        if(firingRays==null)firingRays=MovingStructures.turretRays(server,worldPosition,frame().center(),TurretRules.config.maximumRange());
        return firingRays;
    }
    private void selectTarget(ServerLevel server,BeeRules.Bullet bullet){
        var cfg=TurretRules.config;var candidates=new ArrayList<LivingEntity>();
        double radius=Math.min(cfg.detectionRange(),range(bullet));
        Vec3 center=frame().center();
        server.getEntities(EntityTypeTest.forClass(LivingEntity.class),new AABB(center,center).inflate(radius),e->e.getBoundingBox().getCenter().distanceToSqr(center)<=radius*radius&&reachable(e,bullet),candidates,cfg.candidateLimit());
        var station=station();
        if(station!=null)outer:for(var task:BattleData.get(server).ledger.tasks.values()){
            if(!task.network.equals(network)||!task.open()||task.awaitingScout||task.phase!=BattleLedger.Phase.ACTIVE)continue;
            for(var mark:task.targets.values()){
                if(candidates.size()>=cfg.candidateLimit())break outer;
                if(server.getGameTime()-mark.seenAt>=CombatRules.config.targetTtlTicks())continue;
                if(server.getEntity(mark.id) instanceof LivingEntity living&&station.inRange(living.getX(),living.getZ())&&reachable(living,bullet)&&!candidates.contains(living))candidates.add(living);
            }
        }
        var board=new ArrayList<TargetAllocation.Candidate>();
        var solutions=new HashMap<UUID,TurretTargeting.Solution>();
        for(var entity:candidates){
            var solution=solution(entity,bullet,(a,b)->clear(server,a,b));
            if(solution!=null){solutions.put(entity.getUUID(),solution);board.add(new TargetAllocation.Candidate(entity.getUUID(),entity.getHealth()+entity.getAbsorptionAmount(),center.distanceToSqr(solution.point()),true));}
        }
        target=CombatService.chooseTarget(server,unit,target,board,bullet.damage()*cfg.damageMultiplier(),cfg.scanTicks()*3);
        var selected=target==null?null:solutions.get(target.getUUID());
        aimPoint=selected==null?null:selected.point();
        aimRelative=aimPoint==null?null:TurretTargeting.relative(target.getBoundingBox(),aimPoint);
        if(target!=null)holdUntil=server.getGameTime()+cfg.idleHoldTicks();
    }
    private void supply(ServerLevel server){
        var current=ammunition.getStackInSlot(0);
        if(!current.isEmpty()&&current.getCount()>=Math.min(ammunition.getSlotLimit(0),current.getMaxStackSize()))return;
        BlockPos source=worldPosition.relative(supplyFace());
        if(MovingStructures.loadedChunk(server,source)==null)return;
        var handler=server.getCapability(Capabilities.ItemHandler.BLOCK,source,mount());
        if(handler==null||handler.getSlots()==0)return;
        int slots=handler.getSlots(),budget=Math.min(slots,TurretRules.config.supplySlotsPerPoll());
        for(int i=0;i<budget;i++){
            int slot=Math.floorMod(supplyCursor++,slots);
            ItemStack offered=handler.extractItem(slot,TurretRules.config.transferPerPoll(),true);
            if(offered.isEmpty()||BeeAmmo.rule(offered)==null)continue;
            int accepted=offered.getCount()-ammunition.insertItem(0,offered,true).getCount();
            if(accepted<=0)continue;
            ItemStack extracted=handler.extractItem(slot,accepted,false);
            var remainder=ammunition.insertItem(0,extracted,false);
            if(!remainder.isEmpty()){
                remainder=handler.insertItem(slot,remainder,false);
                if(!remainder.isEmpty())net.minecraft.world.level.block.Block.popResource(server,worldPosition,remainder);
            }
            break;
        }
    }
    public void tick(){
        if(level==null)return;
        previousYaw=yaw;previousPitch=pitch;previousOpen=open;
        if(!(level instanceof ServerLevel server)){
            if(interpolationTicks>0){yaw=TurretFrame.approach(yaw,goalYaw,Math.abs(TurretFrame.approach(yaw,goalYaw,360)-yaw)/interpolationTicks);pitch+=(goalPitch-pitch)/interpolationTicks;open+=(goalOpen-open)/interpolationTicks;interpolationTicks--;}
            return;
        }
        firingFrame=MovingStructures.frame(level,worldPosition);firingRays=null;
        var cfg=TurretRules.config;long now=server.getGameTime(),offset=Math.floorMod(worldPosition.asLong()^(worldPosition.asLong()>>>32),1200);
        if((now+offset)%cfg.supplyTicks()==0)supply(server);
        BeeRules.Bullet bullet=BeeAmmo.rule(ammunition.getStackInSlot(0));
        boolean active=frame().valid()&&(server.hasNeighborSignal(worldPosition)||station()!=null);
        if(powered!=active){powered=active;sync();}
        boolean enabled=powered&&bullet!=null;
        if(!enabled){if(target!=null)CombatService.releaseTarget(server,unit);target=null;aimPoint=null;holdUntil=0;}
        else {
            if(target!=null&&!reachable(target,bullet)){target=null;aimPoint=null;CombatService.releaseTarget(server,unit);}
            if((now+offset)%cfg.scanTicks()==0)selectTarget(server,bullet);
        }
        boolean wanted=enabled&&(target!=null||now<holdUntil);
        if(wanted){
            moveCover(server,Math.min(1,open+1f/cfg.deployTicks()));
            if(target!=null){
                if(aimRelative!=null)aimPoint=TurretTargeting.track(target.getBoundingBox(),aimRelative);
                if(aimPoint==null||!TurretFrame.inArc(TurretTargeting.aim(worldPosition,mount(),aimPoint,frame()),cfg.minimumElevation(),cfg.maximumElevation())){
                    var solution=solution(target,bullet,(a,b)->true);aimPoint=solution==null?null:solution.point();
                    aimRelative=aimPoint==null?null:TurretTargeting.relative(target.getBoundingBox(),aimPoint);
                }
                if(aimPoint==null)return;
                var aim=TurretTargeting.aim(worldPosition,mount(),aimPoint,frame());
                yaw=TurretFrame.approach(yaw,aim.yaw(),(float)cfg.yawDegreesPerTick());
                pitch=TurretFrame.approach(pitch,open>=1?aim.pitch():0,(float)cfg.pitchDegreesPerTick());
                if(open>=1&&now>=nextShot&&Math.abs(TurretFrame.approach(yaw,aim.yaw(),360)-yaw)<=cfg.aimToleranceDegrees()&&Math.abs(pitch-aim.pitch())<=cfg.aimToleranceDegrees())fire(server,bullet);
            }
        }else {
            pitch=TurretFrame.approach(pitch,0,(float)cfg.pitchDegreesPerTick());
            if(Math.abs(pitch)<.01)moveCover(server,Math.max(0,open-1f/cfg.retractTicks()));
        }
        if(yaw>360||yaw<-360){float correction=(float)(Math.floor(yaw/360)*360);yaw-=correction;previousYaw-=correction;}
        if((now&3)==0&&(Math.abs(yaw-sentYaw)>.05||Math.abs(pitch-sentPitch)>.05||open!=sentOpen))sync();
    }
    private void moveCover(ServerLevel server,float nextOpen){
        int direction=Float.compare(nextOpen,open);
        if(direction==0)return;
        int parts=TurretFrame.startingParts(open,nextOpen,direction!=coverDirection);
        open=nextOpen;
        coverDirection=direction;
        if(parts==0)return;
        sync();
        boolean opening=direction>0;
        Vec3 center=frame().center();
        if((parts&1)!=0)server.playSound(null,center.x,center.y,center.z,opening?SoundEvents.SHULKER_OPEN:SoundEvents.SHULKER_CLOSE,SoundSource.BLOCKS,.58f,opening?.86f:.8f);
        if((parts&2)!=0)server.playSound(null,center.x,center.y,center.z,opening?SoundEvents.PISTON_EXTEND:SoundEvents.PISTON_CONTRACT,SoundSource.BLOCKS,.28f,opening?1.18f:1.1f);
    }
    private void fire(ServerLevel server,BeeRules.Bullet bullet){
        if(target==null||aimPoint==null)return;
        Vec3 from=frame().world(worldPosition.getCenter().add(TurretFrame.muzzle(mount(),yaw,pitch,rightBarrel)));
        if(from.distanceToSqr(aimPoint)>range(bullet)*range(bullet)||!clear(server,frame().world(worldPosition.getCenter().add(TurretFrame.hinge(mount(),yaw))),from))return;
        Vec3 direction=aimPoint.subtract(from).normalize();
        Vec3 end=TurretTargeting.loadedEnd(from,from.add(direction.scale(range(bullet))),server::hasChunk);
        var wall=rays(server).hit(from,end);
        if(wall!=null)end=wall;
        var hits=new ArrayList<Map.Entry<LivingEntity,Vec3>>();
        var along=new ArrayList<LivingEntity>();
        server.getEntities(EntityTypeTest.forClass(LivingEntity.class),new AABB(from,end).inflate(.3),e->e.isAlive()&&!e.isSpectator(),along,TurretRules.config.candidateLimit());
        Vec3 terminal=end;
        for(var entity:along)entity.getBoundingBox().inflate(.1).clip(from,terminal).ifPresent(at->hits.add(Map.entry(entity,at)));
        hits.sort(Comparator.comparingDouble(e->from.distanceToSqr(e.getValue())));
        if(!hits.isEmpty()&&!enemy(hits.getFirst().getKey()))return;
        if(hits.stream().noneMatch(hit->enemy(hit.getKey())))return;
        ammunition.extractItem(0,1,false);nextShot=server.getGameTime()+bullet.intervalTicks();shotAt=server.getGameTime();
        DamageSource damage=new DamageSource(server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"turret_attack"))),from);
        if(bullet.blastRadius()>0){
            end=hits.getFirst().getValue();Vec3 impact=end.subtract(direction.scale(.05));double radius=bullet.blastRadius();
            for(var victim:server.getEntitiesOfClass(LivingEntity.class,new AABB(impact,impact).inflate(radius),this::enemy)){
                double distance=impact.distanceTo(victim.getBoundingBox().getCenter());
                if(distance<radius&&clear(server,impact,victim.getEyePosition()))hit(victim,damage,bullet.damage()*(1-distance/radius),bullet.knockback(),direction);
            }
            server.sendParticles(ParticleTypes.EXPLOSION,impact.x,impact.y,impact.z,1,0,0,0,0);
            server.playSound(null,BlockPos.containing(impact),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,.7f,1.1f);
        }else {
            int count=0;
            for(var entry:hits){end=entry.getValue();if(!enemy(entry.getKey()))break;hit(entry.getKey(),damage,bullet.damage(),bullet.knockback(),direction);if(++count>=bullet.maxPierced())break;}
        }
        for(int i=0,n=Math.min(12,Math.max(2,(int)from.distanceTo(end)));i<n;i++){Vec3 at=from.lerp(end,(double)i/n);server.sendParticles(ParticleTypes.CRIT,at.x,at.y,at.z,1,.01,.01,.01,0);}
        server.playSound(null,from.x,from.y,from.z,SoundEvents.CROSSBOW_SHOOT,SoundSource.BLOCKS,.7f,1.15f);
        rightBarrel=!rightBarrel;sync();
    }
    private void hit(LivingEntity victim,DamageSource damage,double amount,double knockback,Vec3 direction){
        if(victim.hurt(damage,(float)(amount*TurretRules.config.damageMultiplier())))victim.knockback(knockback,-direction.x,-direction.z);
    }
    public void sync(){setChanged();sentYaw=yaw;sentPitch=pitch;sentOpen=open;if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.saveAdditional(tag,registries);tag.putUUID("Unit",unit);if(owner!=null)tag.putUUID("Owner",owner);if(network!=null)tag.putUUID("Network",network);
        tag.put("Ammunition",ammunition.serializeNBT(registries));tag.putFloat("Yaw",yaw);tag.putFloat("Pitch",pitch);tag.putFloat("Open",open);
        tag.putLong("NextShot",nextShot);tag.putBoolean("Right",rightBarrel);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.loadAdditional(tag,registries);unit=tag.hasUUID("Unit")?tag.getUUID("Unit"):UUID.randomUUID();owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;network=tag.hasUUID("Network")?tag.getUUID("Network"):null;
        if(tag.contains("Ammunition"))ammunition.deserializeNBT(registries,tag.getCompound("Ammunition"));
        yaw=Float.isFinite(tag.getFloat("Yaw"))?tag.getFloat("Yaw")%360:0;
        pitch=Float.isFinite(tag.getFloat("Pitch"))?net.minecraft.util.Mth.clamp(tag.getFloat("Pitch"),0,42):0;open=Float.isFinite(tag.getFloat("Open"))?net.minecraft.util.Mth.clamp(tag.getFloat("Open"),0,1):0;
        previousYaw=yaw;previousPitch=pitch;previousOpen=open;nextShot=tag.getLong("NextShot");rightBarrel=tag.getBoolean("Right");target=null;aimPoint=aimRelative=null;holdUntil=0;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var tag=new CompoundTag();tag.putFloat("Yaw",yaw);tag.putFloat("Pitch",pitch);tag.putFloat("Open",open);tag.putLong("Shot",shotAt);tag.putBoolean("Right",rightBarrel);tag.putBoolean("Powered",powered);if(network!=null)tag.putUUID("Network",network);return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries){
        goalYaw=tag.getFloat("Yaw");goalPitch=tag.getFloat("Pitch");goalOpen=tag.getFloat("Open");shotAt=tag.getLong("Shot");rightBarrel=tag.getBoolean("Right");powered=tag.getBoolean("Powered");network=tag.hasUUID("Network")?tag.getUUID("Network"):null;
        if(!receivedVisual){yaw=previousYaw=goalYaw;pitch=previousPitch=goalPitch;open=previousOpen=goalOpen;receivedVisual=true;}
        interpolationTicks=4;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){handleUpdateTag(packet.getTag(),registries);}
}
