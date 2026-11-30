package net.jucent.createbattlecreatures.combat;

import java.util.function.IntPredicate;

public final class ScoutMaintenance {
    private ScoutMaintenance() {}
    public static int nextBay(IntPredicate docked){for(int i=3;i>=0;i--)if(docked.test(i))return i;return -1;}
    public static boolean tick(ScoutFlight flight,net.jucent.createbattlecreatures.assembly.MaintenanceSession lease,long now,
                               ScoutFlight.Point above,ScoutFlight.Point bay,int approachTicks,double speed){
        return tick(flight,lease,now,above,bay,approachTicks,speed,flight::advanceTransition,flight::approach);
    }
    public static boolean tick(ScoutFlight flight,net.jucent.createbattlecreatures.assembly.MaintenanceSession lease,long now,
                               ScoutFlight.Point above,ScoutFlight.Point bay,int approachTicks,double speed,
                               java.util.function.BooleanSupplier advance,java.util.function.BiPredicate<ScoutFlight.Point,Double> travel){
        if(!lease.active(now)||flight.stage==ScoutFlight.Stage.RETURNING)flight.returnTo(above,bay,approachTicks);
        if(flight.stage==ScoutFlight.Stage.TAKEOFF){if(advance.getAsBoolean())flight.stage=ScoutFlight.Stage.PATROL;return true;}
        if(flight.stage==ScoutFlight.Stage.RETURNING){if(travel.test(above,speed)){flight.transition(ScoutFlight.Stage.LANDING,bay,approachTicks);return true;}}
        else if(flight.stage==ScoutFlight.Stage.LANDING){if(advance.getAsBoolean()){flight.stage=ScoutFlight.Stage.DOCKED;lease.end();}return true;}
        else if(flight.stage==ScoutFlight.Stage.DOCKED)lease.end();
        return false;
    }
}
