package net.jucent.createbattlecreatures.assembly;

public final class AircraftPose {
    private AircraftPose(){}
    public static double phase(double time){return time*Math.PI*.8;}
    public static double wingAngle(boolean phantom,boolean resting,double phase,float landing){
        return resting?15:Math.sin(phase*(phantom?.2:1))*(phantom?8:25)*(1-landing);
    }
    public static double bob(boolean resting,double phase){return resting?0:Math.sin(phase/8)*.2;}
    public static boolean rests(boolean assembled,boolean servicing,boolean groundPlaced,boolean takeoff,boolean landing){
        return !takeoff&&!landing&&!(servicing&&assembled)&&(groundPlaced||!assembled);
    }
}
