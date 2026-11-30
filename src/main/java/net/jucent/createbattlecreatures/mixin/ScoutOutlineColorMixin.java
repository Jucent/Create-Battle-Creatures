package net.jucent.createbattlecreatures.mixin;

import net.jucent.createbattlecreatures.client.TargetMarks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class ScoutOutlineColorMixin {
    @Inject(method="getTeamColor",at=@At("HEAD"),cancellable=true)
    private void bionicTech$scoutColor(CallbackInfoReturnable<Integer> result){
        var entity=(Entity)(Object)this;
        if(!entity.level().isClientSide)return;
        int color=TargetMarks.color(entity);
        if(color>=0)result.setReturnValue(color);
    }
}
