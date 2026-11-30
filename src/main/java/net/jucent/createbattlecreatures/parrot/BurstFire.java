package net.jucent.createbattlecreatures.parrot;

import java.util.function.BooleanSupplier;

public final class BurstFire {
    private int shots;
    private long resumeAt;
    public boolean tryFire(long now,int size,int pauseTicks,BooleanSupplier fire){
        if(now<resumeAt||!fire.getAsBoolean())return false;
        if(++shots>=size){shots=0;resumeAt=now+pauseTicks;}
        return true;
    }
    public void reset(){shots=0;resumeAt=0;}
}
