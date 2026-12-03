package net.jucent.createbattlecreatures.ordnance;

import com.mojang.serialization.MapCodec;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class ImpactFire extends BaseFireBlock {
    private static final MapCodec<ImpactFire> CODEC=simpleCodec(ImpactFire::new);
    public ImpactFire(Properties properties){super(properties,1);}
    @Override protected MapCodec<ImpactFire> codec(){return CODEC;}
    @Override protected boolean canBurn(BlockState state){return false;}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState previous,boolean moving){}
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){level.removeBlock(pos,false);}

    static void placePatch(ServerLevel level,Vec3 impact,double radius,int seconds){
        placePatch(level, impact, radius, seconds, 6);
    }

    static void placePatch(ServerLevel level, Vec3 impact, double radius, int seconds, int maxRadius){
        if(seconds<=0)return;
        var fire=BionicTechMod.IMPACT_FIRE.get();var center=BlockPos.containing(impact);
        int reach=(int)Math.ceil(Math.min(maxRadius,radius));
        for(int x=-reach;x<=reach;x++)for(int z=-reach;z<=reach;z++){
            if(x*x+z*z>Math.min(maxRadius*maxRadius,radius*radius))continue;
            var top=center.offset(x,0,z);
            if(!level.hasChunkAt(top)||!level.getWorldBorder().isWithinBounds(top))continue;
            for(int y=0;y>=-4;y--){
                var pos=top.above(y);var below=pos.below();
                if(level.isOutsideBuildHeight(below)||level.isOutsideBuildHeight(pos))break;
                var state=level.getBlockState(pos);
                if(!state.isAir())break;
                var floor=level.getBlockState(below);
                if(floor.isAir())continue;
                if(floor.isFaceSturdy(level,below,Direction.UP)&&level.setBlockAndUpdate(pos,fire.defaultBlockState()))
                    level.scheduleTick(pos,fire,seconds*20);
                break;
            }
        }
    }
    static void igniteNearby(ServerLevel level, Vec3 impact, double radius) {
        if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK)) return;
        var center = BlockPos.containing(impact);
        int reach = (int)Math.ceil(Math.min(4, radius));
        int ignited = 0;
        for (var cursor : BlockPos.withinManhattan(center, reach, reach, reach)) {
            if (cursor.distSqr(center) > Math.min(16, radius * radius) || !level.hasChunkAt(cursor)
                    || level.isOutsideBuildHeight(cursor) || !level.getWorldBorder().isWithinBounds(cursor)
                    || !level.getBlockState(cursor).isAir()) continue;
            for (var direction : Direction.values()) {
                var fuel = cursor.relative(direction);
                if (!level.hasChunkAt(fuel) || !level.getBlockState(fuel).isFlammable(level, fuel, direction.getOpposite())) continue;
                var fire = BaseFireBlock.getState(level, cursor);
                if (fire != null && fire.canSurvive(level, cursor) && level.setBlockAndUpdate(cursor, fire) && ++ignited >= 16) return;
                break;
            }
        }
    }
}
