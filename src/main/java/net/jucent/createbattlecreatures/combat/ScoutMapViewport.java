package net.jucent.createbattlecreatures.combat;

public final class ScoutMapViewport {
    public double x,z,zoom=1;
    public void reset(){x=z=0;zoom=1;}
    public double half(double radius){return radius/zoom;}
    public double worldX(double pixel,double size,double radius){return x+(pixel/size*2-1)*half(radius);}
    public double halfZ(double width,double height,double radius){return half(radius)*height/width;}
    public double worldZ(double pixel,double size,double radius){return worldZ(pixel,size,size,radius);}
    public double worldZ(double pixel,double width,double height,double radius){return z+(pixel/height*2-1)*halfZ(width,height,radius);}
    public double pixelX(double world,double size,double radius){return ((world-x)/half(radius)+1)*size/2;}
    public double pixelZ(double world,double size,double radius){return pixelZ(world,size,size,radius);}
    public double pixelZ(double world,double width,double height,double radius){return ((world-z)/halfZ(width,height,radius)+1)*height/2;}
    public void pan(double dx,double dz,double size,double radius){pan(dx,dz,size,size,radius);}
    public void pan(double dx,double dz,double width,double height,double radius){x-=dx/width*2*half(radius);z-=dz/height*2*halfZ(width,height,radius);clamp(width,height,radius);}
    public void zoom(double factor,double px,double pz,double size,double radius){
        zoom(factor,px,pz,size,size,radius);
    }
    public void zoom(double factor,double px,double pz,double width,double height,double radius){
        double wx=worldX(px,width,radius),wz=worldZ(pz,width,height,radius);
        zoom=Math.max(1,Math.min(8,zoom*factor));
        x=wx-(px/width*2-1)*half(radius);z=wz-(pz/height*2-1)*halfZ(width,height,radius);clamp(width,height,radius);
    }
    private void clamp(double width,double height,double radius){double limitX=Math.max(0,radius-half(radius)),limitZ=Math.max(0,radius-halfZ(width,height,radius));x=Math.max(-limitX,Math.min(limitX,x));z=Math.max(-limitZ,Math.min(limitZ,z));}
}
