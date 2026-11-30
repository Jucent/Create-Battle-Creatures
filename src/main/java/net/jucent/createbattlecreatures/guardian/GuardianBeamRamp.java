package net.jucent.createbattlecreatures.guardian;

import java.util.UUID;

public final class GuardianBeamRamp {
    public static final int RAMP_TICKS=160;
    private UUID target;
    private long lastTick;
    private int ticks;

    public void reset(){target=null;ticks=0;}
    public boolean holds(UUID id,long now){return id.equals(target)&&now-lastTick<=GuardianFocus.OCCLUSION_GRACE+1;}

    public double advance(UUID id,long now,double max){
        if(!holds(id,now)){target=id;ticks=0;}
        else if(now>lastTick&&ticks<RAMP_TICKS)ticks++;
        lastTick=now;
        return ticks>=RAMP_TICKS?max:Math.pow(max,(double)ticks/RAMP_TICKS);
    }

    public static float whiteness(double multiplier,double max){
        return max<=1?1:(float)Math.min(1,Math.log(multiplier)/Math.log(max));
    }
}
