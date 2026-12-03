package net.jucent.createbattlecreatures.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.jucent.createbattlecreatures.compat.MovingStructures;
import java.util.List;
import java.util.function.BiPredicate;

public final class TurretTargeting {
    private TurretTargeting() {}
    public record Solution(Vec3 point,TurretFrame.Aim aim,Vec3 muzzle) {}
    public static Vec3 relative(AABB box,Vec3 point){
        return new Vec3((point.x-box.minX)/Math.max(1e-9,box.getXsize()),(point.y-box.minY)/Math.max(1e-9,box.getYsize()),(point.z-box.minZ)/Math.max(1e-9,box.getZsize()));
    }
    public static Vec3 track(AABB box,Vec3 relative){
        return new Vec3(box.minX+box.getXsize()*relative.x,box.minY+box.getYsize()*relative.y,box.minZ+box.getZsize()*relative.z);
    }
    public static List<Vec3> points(AABB box){
        double x=(box.minX+box.maxX)*.5,z=(box.minZ+box.maxZ)*.5,h=box.getYsize();
        return List.of(box.getCenter(),new Vec3(x,box.minY+h*.8,z),new Vec3(x,box.minY+h*.95,z),
            new Vec3(x,box.minY+h*.2,z),
            new Vec3(box.minX+box.getXsize()*.15,box.minY+h*.65,z),
            new Vec3(box.maxX-box.getXsize()*.15,box.minY+h*.65,z),
            new Vec3(x,box.minY+h*.65,box.minZ+box.getZsize()*.15),
            new Vec3(x,box.minY+h*.65,box.maxZ-box.getZsize()*.15));
    }
    public static Solution solve(BlockPos base,Direction mount,AABB box,boolean right,double range,double minPitch,double maxPitch,BiPredicate<Vec3,Vec3> clear){
        var frame=new MovingStructures.Frame(base.getCenter(),0,null,true,true,v->v,v->v);
        return solve(base,mount,box,right,range,minPitch,maxPitch,clear,frame);
    }
    public static TurretFrame.Aim aim(BlockPos base,Direction mount,Vec3 point,MovingStructures.Frame frame){
        return TurretFrame.aim(mount,frame.local(point).subtract(base.getCenter()));
    }
    public static Solution solve(BlockPos base,Direction mount,AABB box,boolean right,double range,double minPitch,double maxPitch,BiPredicate<Vec3,Vec3> clear,MovingStructures.Frame frame){
        if(!frame.valid())return null;
        Vec3 center=base.getCenter();
        for(var point:points(box)){
            var aim=aim(base,mount,point,frame);
            if(!TurretFrame.inArc(aim,minPitch,maxPitch))continue;
            Vec3 muzzle=frame.world(center.add(TurretFrame.muzzle(mount,aim.yaw(),aim.pitch(),right)));
            if(muzzle.distanceToSqr(point)>range*range)continue;
            Vec3 hinge=frame.world(center.add(TurretFrame.hinge(mount,aim.yaw())));
            if(clear.test(hinge,muzzle)&&clear.test(muzzle,point))return new Solution(point,aim,muzzle);
        }
        return null;
    }
    public static Vec3 loadedEnd(Vec3 from,Vec3 to,BiPredicate<Integer,Integer> loaded){
        int x=BlockPos.containing(from).getX()>>4,z=BlockPos.containing(from).getZ()>>4;
        if(!loaded.test(x,z))return from;
        double dx=to.x-from.x,dz=to.z-from.z;
        int sx=dx>0?1:dx<0?-1:0,sz=dz>0?1:dz<0?-1:0;
        double tx=sx==0?Double.POSITIVE_INFINITY:((sx>0?(x+1)*16.0:x*16.0)-from.x)/dx;
        double tz=sz==0?Double.POSITIVE_INFINITY:((sz>0?(z+1)*16.0:z*16.0)-from.z)/dz;
        double stepX=sx==0?Double.POSITIVE_INFINITY:16/Math.abs(dx),stepZ=sz==0?Double.POSITIVE_INFINITY:16/Math.abs(dz);
        while(Math.min(tx,tz)<=1){
            double t=Math.min(tx,tz);
            if(tx<=t+1e-12){x+=sx;tx+=stepX;}
            if(tz<=t+1e-12){z+=sz;tz+=stepZ;}
            if(!loaded.test(x,z))return from.lerp(to,Math.max(0,t-1e-7));
        }
        return to;
    }
}
