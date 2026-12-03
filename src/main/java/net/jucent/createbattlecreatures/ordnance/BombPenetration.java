package net.jucent.createbattlecreatures.ordnance;

import java.util.HashSet;
import java.util.Set;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.CombatService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.EventHooks;

public final class BombPenetration {
    static final int MAX_BLOCKS = 5;
    private static final TagKey<net.minecraft.world.level.block.Block> LIGHT_BLOCKS = TagKey.create(
        Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID, "bomb_penetrable"));

    private BombPenetration() {}

    static BlockHitResult clip(ServerLevel level, Entity entity, Vec3 from, Vec3 to, Set<BlockPos> ignored) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity) {
            @Override public VoxelShape getBlockShape(BlockState state, BlockGetter world, BlockPos pos) {
                return ignored.contains(pos) ? Shapes.empty() : super.getBlockShape(state, world, pos);
            }
        });
    }

    private static boolean eligible(ServerLevel level, Entity actor, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !BlockPos.containing(hit.getLocation()).closerThan(pos, 2)) return false;
        var state = level.getBlockState(pos);
        if (!state.is(LIGHT_BLOCKS) || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || !state.canEntityDestroy(level, pos, actor)) return false;
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= 2;
    }

    static boolean breakThrough(ServerLevel level, Entity actor, BlockHitResult hit) {
        if (!eligible(level, actor, hit) || !EventHooks.canEntityGrief(level, actor)) return false;
        var pos = hit.getBlockPos();
        return (!(actor instanceof LivingEntity living)
                || EventHooks.onEntityDestroyBlock(living, pos, level.getBlockState(pos)))
            && level.destroyBlock(pos, false, actor);
    }

    public static final class Preview {
        private final ServerLevel level;
        private final Entity actor;
        private final Set<BlockPos> ignored = new HashSet<>();
        private Boolean canGrief;

        public Preview(ServerLevel level, Entity actor) {
            this.level = level;
            this.actor = actor;
        }

        public Vec3 hit(Vec3 from, Vec3 to) {
            if (!CombatService.loadedRay(level, from, to)) return from;
            while (true) {
                var hit = clip(level, actor, from, to, ignored);
                if (hit.getType() == HitResult.Type.MISS) return null;
                if (to.y >= from.y || ignored.size() >= MAX_BLOCKS || !eligible(level, actor, hit)) return hit.getLocation();
                if (canGrief == null) canGrief = EventHooks.canEntityGrief(level, actor);
                if (!canGrief || !ignored.add(hit.getBlockPos().immutable())) return hit.getLocation();
            }
        }
    }
}
