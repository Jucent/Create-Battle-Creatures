package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.jucent.createbattlecreatures.assembly.ComponentTargeting;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

public final class GuardianBeamRenderer {
    public static void render(MechanicalBee guardian,float partial,PoseStack pose,MultiBufferSource buffers){
        int mode=guardian.guardianBeam();if(mode==0)return;
        Vec3 origin=ComponentTargeting.guardianMuzzle(guardian,partial).subtract(guardian.position()),end=guardian.guardianAim().subtract(guardian.position());
        if(origin.distanceToSqr(end)<.01||origin.distanceToSqr(end)>10000)return;
        var vertices=buffers.getBuffer(RenderType.lightning());double time=guardian.level().getGameTime()+partial;
        Vec3 axis=end.subtract(origin).normalize(),side=axis.cross(new Vec3(0,1,0)).normalize();if(side.lengthSqr()<.01)side=new Vec3(1,0,0);Vec3 up=side.cross(axis).normalize();
        if(mode<=2){
            double spread=mode==1?2.2:2.2*(1-guardian.guardianProgress());
            for(int i=0;i<6;i++){
                double angle=time*(.055+i*.003)+i*Math.PI/3,noise=Math.sin(time*.11+i*1.7)*.25;
                Vec3 endpoint=end.add(side.scale((Math.cos(angle)+noise)*spread)).add(up.scale(Math.sin(angle*.91+i*.2)*spread));
                tube(pose,vertices,origin,endpoint,.025,mode==1?255:255,mode==1?190:45,mode==1?55:65,180);
            }
        }else{
            float white=mode==4?guardian.guardianProgress():0;
            tube(pose,vertices,origin,end,mode==3?.18:.075,255,blend(38,white),blend(60,white),100);
            tube(pose,vertices,origin,end,mode==3?.055:.026,255,blend(240,white),blend(214,white),245);
            if(mode==3){ring(pose,vertices,end,side,up,.65+Math.sin(time*.5)*.2);ring(pose,vertices,origin,side,up,.32);}
        }
    }
    private static int blend(int base,float white){return Math.round(base+(255-base)*white);}
    private static void ring(PoseStack pose,VertexConsumer vertices,Vec3 center,Vec3 side,Vec3 up,double radius){
        for(int i=0;i<12;i++){double a=i*Math.PI/6,b=(i+.72)*Math.PI/6;tube(pose,vertices,center.add(side.scale(Math.cos(a)*radius)).add(up.scale(Math.sin(a)*radius)),center.add(side.scale(Math.cos(b)*radius)).add(up.scale(Math.sin(b)*radius)),.025,255,160,170,180);}
    }
    private static void tube(PoseStack pose,VertexConsumer out,Vec3 a,Vec3 b,double width,int r,int g,int blue,int alpha){
        Vec3 direction=b.subtract(a).normalize(),side=direction.cross(new Vec3(0,1,0)).normalize();if(side.lengthSqr()<.01)side=new Vec3(1,0,0);Vec3 up=side.cross(direction).normalize();
        for(Vec3 offset:new Vec3[]{side.scale(width),up.scale(width)}){
            Vec3[] corners={a.add(offset),b.add(offset),b.subtract(offset),a.subtract(offset)};
            for(var point:corners)out.addVertex(pose.last(),(float)point.x,(float)point.y,(float)point.z).setColor(r,g,blue,alpha);
            for(int i=3;i>=0;i--){var point=corners[i];out.addVertex(pose.last(),(float)point.x,(float)point.y,(float)point.z).setColor(r,g,blue,alpha);}
        }
    }
}
