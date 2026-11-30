package net.jucent.createbattlecreatures.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

public final class TurretRayContext extends ClipContext {
    private final BlockPos self;
    public TurretRayContext(BlockPos self,Vec3 from,Vec3 to){super(from,to,Block.COLLIDER,Fluid.NONE,CollisionContext.empty());this.self=self.immutable();}
    @Override public VoxelShape getBlockShape(BlockState state,BlockGetter world,BlockPos pos){
        return pos.equals(self)?Shapes.empty():super.getBlockShape(state,world,pos);
    }
}
