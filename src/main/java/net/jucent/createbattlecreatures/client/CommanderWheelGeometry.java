package net.jucent.createbattlecreatures.client;

final class CommanderWheelGeometry {
    static final int INNER=50,OUTER=110;
    private static final double STEP=360d/net.jucent.createbattlecreatures.field.FieldPackets.commandModeCount();
    private static final double START=-90-STEP/2;

    static double angle(int sector,double fraction){return Math.toRadians(START+sector*STEP+1+fraction*(STEP-2));}
    static double center(int sector){return angle(sector,.5);}

    static int sector(double dx,double dy,double scale){
        double radius=Math.hypot(dx,dy);
        if(radius<INNER*scale||radius>OUTER*scale)return -1;
        double offset=(Math.toDegrees(Math.atan2(dy,dx))-START+360)%360;
        int sector=(int)(offset/STEP);
        double within=offset-sector*STEP;
        return within>=1&&within<=STEP-1?sector:-1;
    }
}
