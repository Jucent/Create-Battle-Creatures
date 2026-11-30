package net.jucent.createbattlecreatures.bee;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.*;

public final class HomePortShape {
    private static final double[][] BOXES={{0,0,0,16,12,16},{2,12,2,14,14,14}};
    private static final VoxelShape[] SHAPES=new VoxelShape[4];
    static {for(int turn=0;turn<4;turn++){VoxelShape shape=Shapes.empty();for(double[] b:BOXES){double x0=b[0],z0=b[2],x1=b[3],z1=b[5];for(int i=0;i<turn;i++){double a=16-z1,c=16-z0;z0=x0;z1=x1;x0=a;x1=c;}shape=Shapes.or(shape,Shapes.box(x0/16,b[1]/16,z0/16,x1/16,b[4]/16,z1/16));}SHAPES[turn]=shape.optimize();}}
    public static VoxelShape get(Direction facing){return SHAPES[switch(facing){case EAST->1;case SOUTH->2;case WEST->3;default->0;}];}
}
