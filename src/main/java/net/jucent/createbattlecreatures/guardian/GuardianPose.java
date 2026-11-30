package net.jucent.createbattlecreatures.guardian;

import net.jucent.createbattlecreatures.assembly.AircraftPose;
import net.minecraft.world.phys.Vec3;

public final class GuardianPose {
    public record Aim(float yaw,float pitch) {}
    public static boolean inRange(double distanceSquared,double range){
        double min=minRange(range);
        return distanceSquared>=min*min&&distanceSquared<=range*range;
    }
    private static double minRange(double range){return Math.min(6,range*.5);}
    public static double standoff(double range){return Math.min(range*.8,Math.max(minRange(range)+2,range*.55));}
    public static Aim aim(Vec3 relativeTarget,double phase,float fallbackYaw){
        var direction=relativeTarget.subtract(0,(8.15+AircraftPose.bob(false,phase))/16,0);
        float yaw=direction.horizontalDistanceSqr()<1e-10?fallbackYaw:(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
        return new Aim(yaw,(float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())));
    }
    public static double tailYaw(String name,boolean resting,double phase){
        if(resting)return 0;
        if(name.startsWith("tail_0_"))return Math.sin(phase*.18)*10;
        if(name.startsWith("tail_1_"))return Math.sin(phase*.18-.55)*15;
        if(name.startsWith("tail_2_"))return Math.sin(phase*.18-1.1)*20;
        return 0;
    }
}
