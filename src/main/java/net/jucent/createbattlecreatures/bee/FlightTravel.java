package net.jucent.createbattlecreatures.bee;

import net.jucent.createbattlecreatures.combat.CombatService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class FlightTravel {
    private FlightTravel(){}

    public static void faceTravel(Mob unit,Vec3 movement){
        if(movement.horizontalDistanceSqr()<.0004)return;
        float yaw=Mth.approachDegrees(unit.getYRot(),(float)Math.toDegrees(Math.atan2(movement.z,movement.x))-90,18);
        unit.setYRot(yaw);unit.yBodyRot=yaw;unit.yHeadRot=yaw;
    }

    public static double speed(net.minecraft.world.entity.Entity unit){
        if(unit instanceof MechanicalBee bee)return aircraftSpeed(bee.flightSpeed());
        if(unit instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay)return allaySpeed();
        return .22;
    }

    public static double aircraftSpeed(double flightSpeed){return net.jucent.createbattlecreatures.combat.CombatRules.config.travelBlocksPerTick()*flightSpeed;}

    public static double allaySpeed(){return net.jucent.createbattlecreatures.transport.TransportRules.config.speed();}

    public static long duration(Vec3 start,Vec3 end,double speed){return Math.max(1,(long)Math.ceil(start.distanceTo(end)/Math.max(.01,speed)));}

    public static double progress(long now,long due,double duration){return Math.max(0,Math.min(1,1-(due-now)/Math.max(1,duration)));}

    public static boolean physicalRoute(ServerLevel level,Vec3 start,Vec3 end){return level.isPositionEntityTicking(BlockPos.containing(end))&&CombatService.loadedRay(level,start,end);}

    public static boolean canResume(ServerLevel level,Vec3 point,Vec3 end,EntityType<?> type,boolean due){
        return level.isPositionEntityTicking(BlockPos.containing(point))&&FlightVisibility.observed(level,point,type)&&(due||physicalRoute(level,point,end));
    }
}
