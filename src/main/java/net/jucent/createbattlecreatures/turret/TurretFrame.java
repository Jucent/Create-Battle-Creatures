package net.jucent.createbattlecreatures.turret;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class TurretFrame {
    public static final float LID_OPEN=.25f;
    public static final float BARREL_FRAME_OUT=.55f;
    public static int startingParts(float previous,float next,boolean reversed){
        if(next>previous)return (previous<LID_OPEN&&(previous==0||reversed)?1:0)
            | (next>LID_OPEN&&(previous<=LID_OPEN||reversed)?2:0);
        if(next<previous)return (next<LID_OPEN&&(previous>=LID_OPEN||reversed)?1:0)
            | (previous>LID_OPEN&&(previous==1||reversed)?2:0);
        return 0;
    }
    private TurretFrame() {}
    public static Quaternionf rotation(Direction mount) {
        return switch (mount) {
            case UP -> new Quaternionf();
            case DOWN -> new Quaternionf().rotationX((float)Math.PI);
            case NORTH -> new Quaternionf().rotationX((float)-Math.PI/2);
            case SOUTH -> new Quaternionf().rotationX((float)Math.PI/2);
            case EAST -> new Quaternionf().rotationZ((float)-Math.PI/2);
            case WEST -> new Quaternionf().rotationZ((float)Math.PI/2);
        };
    }
    public static Vec3 toWorld(Direction mount, Vec3 v) {
        return switch (mount) {
            case UP -> v;
            case DOWN -> new Vec3(v.x,-v.y,-v.z);
            case NORTH -> new Vec3(v.x,v.z,-v.y);
            case SOUTH -> new Vec3(v.x,-v.z,v.y);
            case EAST -> new Vec3(v.y,-v.x,v.z);
            case WEST -> new Vec3(-v.y,v.x,v.z);
        };
    }
    public static Vec3 toLocal(Direction mount, Vec3 v) {
        return switch (mount) {
            case UP -> v;
            case DOWN -> new Vec3(v.x,-v.y,-v.z);
            case NORTH -> new Vec3(v.x,-v.z,v.y);
            case SOUTH -> new Vec3(v.x,v.z,-v.y);
            case EAST -> new Vec3(-v.y,v.x,v.z);
            case WEST -> new Vec3(v.y,-v.x,v.z);
        };
    }
    public record Aim(float yaw,float pitch) {}
    public static Aim aim(Direction mount,Vec3 target) {
        Vec3 p=toLocal(mount,target);
        return new Aim((float)Math.toDegrees(Math.atan2(-p.x,-p.z)),
            (float)Math.toDegrees(Math.atan2(p.y,Math.max(.00001,p.horizontalDistance()-2/16.0))));
    }
    public static Vec3 direction(Direction mount,float yaw,float pitch) {
        double y=Math.toRadians(yaw),p=Math.toRadians(pitch),c=Math.cos(p);
        return toWorld(mount,new Vec3(-Math.sin(y)*c,Math.sin(p),-Math.cos(y)*c));
    }
    public static Vec3 hinge(Direction mount,float yaw) {
        double y=Math.toRadians(yaw);
        return toWorld(mount,new Vec3(Math.sin(y)*-2/16.0,0,-Math.cos(y)*2/16.0));
    }
    public static Vec3 muzzle(Direction mount,float yaw,float pitch,boolean right) {
        double y=Math.toRadians(yaw),p=Math.toRadians(pitch),x=(right?2:-2)/16.0;
        double z=-2/16.0-12/16.0*Math.cos(p),height=12/16.0*Math.sin(p);
        return toWorld(mount,new Vec3(x*Math.cos(y)+z*Math.sin(y),height,-x*Math.sin(y)+z*Math.cos(y)));
    }
    public static AABB bounds(Direction mount,AABB upright) {
        Vec3 a=toWorld(mount,new Vec3(upright.minX-.5,upright.minY-.5,upright.minZ-.5)).add(.5,.5,.5);
        Vec3 b=toWorld(mount,new Vec3(upright.maxX-.5,upright.maxY-.5,upright.maxZ-.5)).add(.5,.5,.5);
        return new AABB(a,b);
    }
    public static boolean inArc(Aim aim,double min,double max) {return Float.isFinite(aim.pitch)&&aim.pitch>=min&&aim.pitch<=max;}
    public static float approach(float current,float wanted,float step) {
        float delta=(wanted-current)%360;
        if(delta>=180)delta-=360;if(delta<-180)delta+=360;
        return current+Math.max(-step,Math.min(step,delta));
    }
}
