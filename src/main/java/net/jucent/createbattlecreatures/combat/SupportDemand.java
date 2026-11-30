package net.jucent.createbattlecreatures.combat;
public final class SupportDemand {
    public static int calculate(int enemies,double health,int priority,double enemyWeight,double healthWeight,double mediumMultiplier,int limit){if(priority<=0||enemies<=0||!Double.isFinite(health)||health<0)return 0;double value=enemies*enemyWeight+health*healthWeight;if(priority==1)value*=mediumMultiplier;return (int)Math.max(1,Math.min(limit,Math.ceil(value)));}
}
