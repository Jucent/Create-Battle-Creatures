package net.jucent.createbattlecreatures.guardian;

import net.minecraft.nbt.CompoundTag;

public record GuardianAssembly(int head, int lensType) {
    public static final int NONE=0, BURST=1, SUSTAINED=2, BREACHING=3;
    public static final int NO_LENS=0, REDSTONE=1, AMETHYST=2, EMERALD=3;
    public GuardianAssembly { head=Math.max(0,Math.min(3,head));lensType=Math.max(0,Math.min(3,lensType)); }
    public GuardianAssembly(int head,boolean lens){this(head,lens?AMETHYST:NO_LENS);}
    public static GuardianAssembly load(CompoundTag tag){
        int head=tag.contains("GuardianAssemblyVersion")?tag.getInt("GuardianHead"):tag.getBoolean("MechanicalGuardian")?BURST:NONE;
        int lens=tag.getInt("GuardianAssemblyVersion")>=2?tag.getInt("GuardianLensType"):tag.getBoolean("GuardianLens")?AMETHYST:head!=NONE?REDSTONE:NO_LENS;
        return new GuardianAssembly(head,lens);
    }
    public void save(CompoundTag tag){tag.putInt("GuardianAssemblyVersion",2);tag.putInt("GuardianHead",head);tag.putInt("GuardianLensType",lensType);tag.remove("GuardianLens");}
    public boolean lens(){return lensType!=NO_LENS;}
    public boolean complete(){return head!=NONE&&lens();}
    public boolean removeHeadFirst(){return !lens()&&head!=NONE;}
    public GuardianAssembly withHead(int value){return new GuardianAssembly(value,lensType);}
    public GuardianAssembly withLens(int value){return new GuardianAssembly(head,value);}
    public String model(){return "guardian_"+switch(head){case BURST->"burst";case SUSTAINED->"sustained";case BREACHING->"breaching";default->"bare";}+switch(lensType){case REDSTONE->"_redstone";case AMETHYST->"_amethyst";case EMERALD->"_emerald";default->"";};}
    public int windup(){return Math.max(1,(int)Math.ceil(GuardianRules.config.chargeTicks()*switch(lensType){case AMETHYST->GuardianRules.config.lensChargeMultiplier();case EMERALD->GuardianRules.config.emeraldChargeMultiplier();default->1;}));}
    public double damageMultiplier(){return lensType==EMERALD?GuardianRules.config.emeraldDamageMultiplier():1;}
}
