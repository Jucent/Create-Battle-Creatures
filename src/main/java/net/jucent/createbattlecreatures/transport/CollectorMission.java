package net.jucent.createbattlecreatures.transport;

import net.jucent.createbattlecreatures.combat.BattleLedger;
import java.util.UUID;

public final class CollectorMission {
    public final UUID task,commitment;
    public final BattleLedger.Position center;
    public long cleanupUntil=-1;
    public boolean returning;
    public CollectorMission(UUID task,UUID commitment,BattleLedger.Position center){this.task=task;this.commitment=commitment;this.center=center;}
    public static boolean localTripExpired(UUID assignment,int elapsed,int limit){return assignment==null&&elapsed>=limit;}
    public boolean collecting(BattleLedger.Task target,BattleLedger.Commitment flight,boolean permitted,long now,int cleanupTicks){
        if(returning||!permitted||target==null||flight==null||!task.equals(target.id)||!commitment.equals(flight.id)||target.suspendedBy!=null)return false;
        if(target.phase==BattleLedger.Phase.CANCELLED||flight.state==BattleLedger.Flight.EXPIRED||flight.state==BattleLedger.Flight.FINISHED||flight.state==BattleLedger.Flight.SUSPENDED)return false;
        if(target.phase==BattleLedger.Phase.COMPLETE){
            if(cleanupUntil<0)cleanupUntil=now+cleanupTicks;
            return now<cleanupUntil;
        }
        return flight.occupies();
    }
    public static boolean within(double x,double y,double z,BattleLedger.Position center,double radius,double vertical){
        double dx=x-center.x(),dz=z-center.z();
        return dx*dx+dz*dz<=radius*radius&&Math.abs(y-center.y())<=vertical;
    }
}
