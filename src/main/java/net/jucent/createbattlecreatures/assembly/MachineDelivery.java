package net.jucent.createbattlecreatures.assembly;

import com.simibubi.create.content.logistics.depot.EjectorBlockEntity;
import java.util.Collection;
import java.util.UUID;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.bee.FlightTravel;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.combat.CombatRules;
import net.jucent.createbattlecreatures.combat.CombatService;
import net.jucent.createbattlecreatures.combat.ReconBat;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.jucent.createbattlecreatures.field.FieldService;
import net.jucent.createbattlecreatures.guardian.GuardianAssembly;
import net.jucent.createbattlecreatures.transport.MechanicalAllay;
import net.jucent.createbattlecreatures.transport.TransportCoordinator;
import net.jucent.createbattlecreatures.transport.TransportStation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid=BionicTechMod.ID)
public final class MachineDelivery {
    private static final String DELIVERY="BattleCreaturesDelivery";
    private static final String OWNER="BattleCreaturesEjectorOwner";
    private static final double SPEED=.4;
    private static final int CATAPULT_TICKS=17;

    @SubscribeEvent public static void placed(BlockEvent.EntityPlaceEvent event){
        if(event.getLevel() instanceof ServerLevel level&&event.getEntity() instanceof Player player
            &&level.getBlockEntity(event.getPos()) instanceof EjectorBlockEntity ejector){
            ejector.getPersistentData().putUUID(OWNER,player.getUUID());ejector.setChanged();
        }
    }

    @SubscribeEvent public static void interacted(PlayerInteractEvent.RightClickBlock event){
        if(event.getLevel() instanceof ServerLevel level
            &&level.getBlockEntity(event.getPos()) instanceof EjectorBlockEntity ejector
            &&!ejector.getPersistentData().hasUUID(OWNER)
            &&event.getEntity().mayUseItemAt(event.getPos(),event.getFace(),event.getItemStack())
            &&level.mayInteract(event.getEntity(),event.getPos())){
            ejector.getPersistentData().putUUID(OWNER,event.getEntity().getUUID());
            ejector.setChanged();
        }
    }

    public static boolean ready(ItemStack stack){
        if(stack.is(BionicTechMod.RECON_BAT_ITEM.get()))return true;
        var kind=MachineAssemblyItems.kind(stack);
        if(kind==null)return false;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
        return switch(kind){
            case ALLAY->true;
            case GUARDIAN->GuardianAssembly.load(data.copyTag()).complete();
            case BEE->AircraftAssembly.load(data.copyTag(),false).complete(false);
            case PARROT->AircraftAssembly.load(data.copyTag(),false).weapon()==AircraftAssembly.GUN;
            case PHANTOM->AssemblyStacks.state(stack).complete(true);
        };
    }

    public static boolean active(Entity entity){return entity.getPersistentData().contains(DELIVERY);}

    public static boolean launch(ServerLevel level,EjectorBlockEntity ejector,ItemStack stack){
        BlockPos launcher=ejector.getBlockPos();
        Vec3 origin=launchOrigin(launcher);
        Direction facing=ejector.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var ownership=ejector.getPersistentData();
        UUID operator=ownership.hasUUID(OWNER)?ownership.getUUID(OWNER):null;
        if(operator==null)return false;
        ItemStack assembled=stack;
        if(!stack.has(DataComponents.CUSTOM_DATA)&&MachineAssemblyItems.kind(stack)==MachineAssembly.Kind.PHANTOM){
            var parts=new CompoundTag();
            AssemblyStacks.state(stack).save(parts);
            assembled=MachineAssemblyItems.withData(stack,parts);
        }
        if(!(FieldService.create(assembled,level) instanceof Mob unit))return false;
        float yaw=facing.toYRot();
        unit.moveTo(origin.x,origin.y,origin.z,yaw,0);
        unit.setYBodyRot(yaw);
        unit.setYHeadRot(yaw);
        if(!level.noCollision(unit)||!clearLaunchPath(level,unit,origin,facing))return false;
        var port=findPort(level,unit,operator,launchPoint(origin,facing,CATAPULT_TICKS));
        if(port==null)return false;
        int bay=-1;
        if(port instanceof BeePortEntity supply&&unit instanceof MechanicalBee aircraft){
            aircraft.bindDelivery(supply.owner(),supply.getBlockPos());
            if(!supply.bind(aircraft))return false;
        }else if(port instanceof TransportStation collector&&unit instanceof MechanicalAllay allay){
            allay.owner=collector.owner;allay.home=collector.getBlockPos();collector.unit=allay.getUUID();collector.setChanged();
        }else if(port instanceof ReconStationEntity scout){
            bay=scout.reserveDelivery(unit.getUUID());if(bay<0)return false;
        }
        var state=new CompoundTag();state.putLong("Port",port.getBlockPos().asLong());state.putUUID("Owner",owner(port));
        state.putInt("Bay",bay);state.putInt("FlightTicks",600);
        state.putLong("Launcher",launcher.asLong());
        state.putInt("LaunchFacing",facing.get2DDataValue());
        state.put("Item",stack.copyWithCount(1).save(level.registryAccess()));state.putBoolean("Invulnerable",unit.isInvulnerable());
        unit.getPersistentData().put(DELIVERY,state);unit.setInvulnerable(true);unit.setNoGravity(true);
        if(stack.has(DataComponents.CUSTOM_NAME))unit.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        if(level.addFreshEntity(unit))return true;
        release(port,unit,bay);return false;
    }

    private static UUID owner(BlockEntity port){
        if(port instanceof BeePortEntity supply)return supply.owner();
        if(port instanceof TransportStation collector)return collector.owner;
        if(port instanceof ReconStationEntity scout)return scout.owner;
        return null;
    }

    private static Vec3 approach(BlockEntity port){
        return port instanceof TransportStation collector?collector.approach():port.getBlockPos().getCenter().add(0,2,0);
    }

    private static BlockEntity findPort(ServerLevel level,Mob unit,UUID operator,Vec3 launchExit){
        Collection<? extends BlockEntity> ports=unit instanceof MechanicalBee?CombatService.deliveryPorts(level):
            unit instanceof MechanicalAllay?TransportCoordinator.get(level).stations():CombatService.deliveryStations(level);
        double radius=CombatRules.config.homeSearchRadius(),bestDistance=radius*radius;
        BlockEntity best=null;
        for(var port:ports){
            var pos=port.getBlockPos();double distance=pos.distToCenterSqr(unit.position());var owner=owner(port);
            if(distance>bestDistance||owner==null||port.isRemoved()
                ||!level.isPositionEntityTicking(pos)||level.getBlockEntity(pos)!=port||!hasSpace(port,unit))continue;
            Vec3 end=approach(port);
            if(!CombatService.loadedRay(level,launchExit,end)||!clear(level,unit,launchExit,end)
                ||!level.noCollision(unit,unit.getBoundingBox().move(end.subtract(unit.position()))))continue;
            best=port;bestDistance=distance;
        }
        return best;
    }

    private static boolean hasSpace(BlockEntity port,Mob unit){
        if(port instanceof BeePortEntity supply&&unit instanceof MechanicalBee aircraft)return supply.accepts(aircraft)&&supply.canHost(unit.getUUID());
        if(port instanceof TransportStation collector&&unit instanceof MechanicalAllay allay)return collector.accepts(allay);
        return port instanceof ReconStationEntity scout&&unit instanceof ReconBat&&scout.freeDeliveryBay()>=0;
    }

    private static Vec3 launchOrigin(BlockPos launcher){
        return launcher.getCenter().add(0,.55,0);
    }

    private static Vec3 launchPoint(Vec3 origin,Direction facing,int tick){
        double t=(double)tick/CATAPULT_TICKS;
        double start=1-t;
        double forward=3*start*start*t*4.5+3*start*t*t*5.1+t*t*t*6.5;
        double rise=3*t*t-2*t*t*t;
        return origin.add(forward*facing.getStepX(),3.2*rise,forward*facing.getStepZ());
    }

    private static boolean clearLaunchPath(ServerLevel level,Mob unit,Vec3 origin,Direction facing){
        Vec3 previous=origin;
        for(int tick=1;tick<=CATAPULT_TICKS;tick++){
            Vec3 next=launchPoint(origin,facing,tick);
            if(!level.isPositionEntityTicking(BlockPos.containing(next))||!clear(level,unit,previous,next)
                ||!level.noCollision(unit,unit.getBoundingBox().move(next.subtract(origin))))return false;
            previous=next;
        }
        return true;
    }

    private static boolean clear(ServerLevel level,Mob unit,Vec3 start,Vec3 end){
        Vec3 height=new Vec3(0,unit.getBbHeight()*.5,0);
        return level.clip(new ClipContext(start.add(height),end.add(height),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,unit)).getType()==HitResult.Type.MISS;
    }

    private static void moveAlongFlight(Mob unit,Vec3 next){
        Vec3 step=next.subtract(unit.position());
        FlightTravel.faceTravel(unit,step);
        if(unit instanceof MechanicalBee aircraft&&aircraft.isPhantom()){
            float pitch=(float)-Math.toDegrees(Math.atan2(step.y,step.horizontalDistance()));
            unit.setXRot(Mth.approach(unit.getXRot(),Mth.clamp(pitch,-36,30),8));
        }
        unit.setPos(next.x,next.y,next.z);
    }

    public static boolean tick(ServerLevel level,Mob unit){
        if(!active(unit))return false;
        var state=unit.getPersistentData().getCompound(DELIVERY);
        var pos=BlockPos.of(state.getLong("Port"));int bay=state.getInt("Bay");
        unit.setDeltaMovement(Vec3.ZERO);
        if(!level.hasChunkAt(pos))return true;
        var port=level.getBlockEntity(pos);
        if(!state.getUUID("Owner").equals(owner(port))||!holdsReservation(port,unit,bay)||state.getInt("FlightTicks")<=0){
            recover(level,port,unit,state);return true;
        }
        if(!level.isPositionEntityTicking(pos))return true;
        state.putInt("FlightTicks",state.getInt("FlightTicks")-1);
        int launchTick=state.getInt("LaunchTick");
        if(state.contains("Launcher")&&launchTick<CATAPULT_TICKS){
            Vec3 next=launchPoint(launchOrigin(BlockPos.of(state.getLong("Launcher"))),
                Direction.from2DDataValue(state.getInt("LaunchFacing")),launchTick+1);
            if(!level.isPositionEntityTicking(BlockPos.containing(next)))return true;
            if(!clear(level,unit,unit.position(),next)||!level.noCollision(unit,unit.getBoundingBox().move(next.subtract(unit.position())))){
                recover(level,port,unit,state);return true;
            }
            moveAlongFlight(unit,next);
            state.putInt("LaunchTick",launchTick+1);
            return true;
        }
        Vec3 delta=approach(port).subtract(unit.position());
        if(delta.lengthSqr()<=SPEED*SPEED){
            unit.getPersistentData().remove(DELIVERY);unit.setInvulnerable(state.getBoolean("Invulnerable"));
            boolean docked=false;
            if(port instanceof BeePortEntity supply&&unit instanceof MechanicalBee aircraft){docked=supply.store(aircraft,false);if(docked)supply.pulseDoor();}
            else if(port instanceof TransportStation collector&&unit instanceof MechanicalAllay allay)docked=collector.park(allay);
            else if(port instanceof ReconStationEntity scout&&unit instanceof ReconBat){
                docked=scout.finishDelivery(bay,unit.getUUID(),ItemStack.parseOptional(level.registryAccess(),state.getCompound("Item")));
                if(docked)unit.discard();
            }
            if(!docked)recover(level,port,unit,state);
            return true;
        }
        Vec3 step=delta.normalize().scale(SPEED),next=unit.position().add(step);
        if(!level.isPositionEntityTicking(BlockPos.containing(next)))return true;
        if(!level.noCollision(unit,unit.getBoundingBox().move(step))){recover(level,port,unit,state);return true;}
        moveAlongFlight(unit,next);
        return true;
    }

    private static boolean holdsReservation(BlockEntity port,Mob unit,int bay){
        UUID id=unit.getUUID();
        if(port instanceof BeePortEntity supply)return supply.bound(id);
        if(port instanceof TransportStation collector)return id.equals(collector.unit);
        return port instanceof ReconStationEntity scout&&scout.holdsDelivery(bay,id);
    }

    private static void recover(ServerLevel level,BlockEntity port,Mob unit,CompoundTag state){
        var item=ItemStack.parseOptional(level.registryAccess(),state.getCompound("Item"));
        var dropped=new net.minecraft.world.entity.item.ItemEntity(level,unit.getX(),unit.getY(),unit.getZ(),item);
        dropped.setDefaultPickUpDelay();
        if(!level.addFreshEntity(dropped)){unit.getPersistentData().put(DELIVERY,state);unit.setInvulnerable(true);return;}
        release(port,unit,state.getInt("Bay"));unit.discard();
    }

    private static void release(BlockEntity port,Mob unit,int bay){
        if(port instanceof BeePortEntity supply)supply.unbind(unit.getUUID());
        else if(port instanceof TransportStation collector)collector.release(unit.getUUID());
        else if(port instanceof ReconStationEntity scout)scout.releaseDelivery(bay,unit.getUUID());
    }
}
