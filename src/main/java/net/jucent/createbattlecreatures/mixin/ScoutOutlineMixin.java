package net.jucent.createbattlecreatures.mixin;

import net.jucent.createbattlecreatures.client.TargetMarks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class ScoutOutlineMixin {
    @Inject(method="shouldEntityAppearGlowing",at=@At("HEAD"),cancellable=true)
    private void bionicTech$scoutGlow(Entity entity,CallbackInfoReturnable<Boolean> result){
        if(TargetMarks.color(entity)>=0)result.setReturnValue(true);
    }
}
