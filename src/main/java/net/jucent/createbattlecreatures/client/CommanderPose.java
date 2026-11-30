package net.jucent.createbattlecreatures.client;

import java.util.UUID;

public final class CommanderPose {
    private UUID controller;
    private int slot=-1;
    private float previous,current;

    public void tick(UUID held,int heldSlot,boolean active){
        if(held==null){reset();return;}
        if(!held.equals(controller)||heldSlot!=slot){reset();controller=held;slot=heldSlot;}
        previous=current;
        current+=( (active?1f:0f)-current)*.25f;
        if(Math.abs(current-(active?1f:0f))<.001f)current=active?1f:0f;
    }
    public float value(UUID held,int heldSlot,float partial){
        if(held==null||!held.equals(controller)||heldSlot!=slot)return 0;
        return previous+(current-previous)*Math.max(0,Math.min(1,partial));
    }
    public void reset(){controller=null;slot=-1;previous=current=0;}
}
