package net.jucent.createbattlecreatures.bee;

import net.minecraft.world.phys.Vec3;

public final class PortApproach {
    private PortApproach(){}
    public static boolean align(Vec3 position,Vec3 above){return position.subtract(above).horizontalDistanceSqr()<2.25&&Math.abs(position.y-above.y)<2;}
}
