package net.jucent.createbattlecreatures.ordnance;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.DroneItemData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class PhantomItem extends Item {
    private final int loadout;

    public PhantomItem(Properties properties, int loadout) {
        super(properties);
        this.loadout = loadout;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
            java.util.List<Component> lines, TooltipFlag flag) {
        net.jucent.createbattlecreatures.assembly.AssemblyStacks.tooltip(stack,lines,true);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var aircraft = BionicTechMod.PHANTOM_TYPE.get().create(level);
        if (aircraft == null) return InteractionResult.FAIL;
        var saved = context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!saved.isEmpty()) aircraft.load(DroneItemData.portable(saved));
        if(saved.isEmpty()&&loadout!=0)aircraft.setAircraftLoadout(loadout);
        var pos = context.getClickedPos().relative(context.getClickedFace());
        var at=net.jucent.createbattlecreatures.compat.MovingStructures.world(level,new net.minecraft.world.phys.Vec3(pos.getX()+.5,pos.getY()+.05,pos.getZ()+.5));aircraft.moveTo(at.x,at.y,at.z,player.getYRot(),0);
        aircraft.placeBy(player);
        if (!level.noCollision(aircraft) || !level.addFreshEntity(aircraft)) {
            player.displayClientMessage(Component.translatable("tooltip.create_battle_creatures.phantom.no_space"), true);
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
        player.displayClientMessage(Component.translatable(aircraft.assembled()?"assembly.create_battle_creatures.complete":"assembly.create_battle_creatures.incomplete"),true);
        return InteractionResult.CONSUME;
    }
}
