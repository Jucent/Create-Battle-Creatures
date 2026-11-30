package net.jucent.createbattlecreatures.mixin;

import com.simibubi.create.content.logistics.depot.DepotBehaviour;
import com.simibubi.create.content.logistics.depot.EjectorBlockEntity;
import net.jucent.createbattlecreatures.assembly.MachineDelivery;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=EjectorBlockEntity.class,remap=false)
abstract class EjectorDeliveryMixin {
    @Shadow DepotBehaviour depotBehaviour;
    @Shadow boolean launch;
    @Shadow protected abstract boolean cannotLaunch();
    @Unique private long deliveryRetry;
    @Unique private ItemStack deliveryWaiting=ItemStack.EMPTY;
    @Unique private boolean deliverySent;

    @Inject(method="ejectIfTriggered",at=@At(value="INVOKE",
        target="Lcom/simibubi/create/content/logistics/depot/EjectorBlockEntity;getFacing()Lnet/minecraft/core/Direction;"),cancellable=true)
    private void scheduleDelivery(CallbackInfo callback){
        var ejector=(EjectorBlockEntity)(Object)this;
        if(!(ejector.getLevel() instanceof ServerLevel level)||cannotLaunch())return;
        var stack=depotBehaviour.getHeldItemStack();
        if(!MachineDelivery.ready(stack))return;
        callback.cancel();
        if(!deliveryCoolingDown(level,stack))launch=true;
    }

    @Inject(method="activateDeferred",at=@At("HEAD"),cancellable=true)
    private void deliverMachine(CallbackInfo callback){
        var ejector=(EjectorBlockEntity)(Object)this;
        if(!(ejector.getLevel() instanceof ServerLevel level)||cannotLaunch())return;
        var stack=depotBehaviour.getHeldItemStack();
        if(!MachineDelivery.ready(stack))return;
        if(deliveryCoolingDown(level,stack)){callback.cancel();return;}
        if(!MachineDelivery.launch(level,ejector,stack)){
            deliveryWaiting=stack.copy();deliveryRetry=level.getGameTime()+20;
            callback.cancel();return;
        }
        deliveryWaiting=ItemStack.EMPTY;
        stack.shrink(1);
        if(stack.isEmpty())depotBehaviour.removeHeldItem();
        deliverySent=true;
    }

    @Inject(method="launchItems",at=@At("HEAD"),cancellable=true)
    private void keepDeliverySeparate(CallbackInfo callback){if(deliverySent)callback.cancel();}

    @Inject(method="activateDeferred",at=@At("RETURN"))
    private void finishDelivery(CallbackInfo callback){
        if(!deliverySent)return;
        deliverySent=false;
        var ejector=(EjectorBlockEntity)(Object)this;
        ejector.notifyUpdate();
    }

    @Unique private boolean deliveryCoolingDown(ServerLevel level,ItemStack stack){
        return level.getGameTime()<deliveryRetry&&ItemStack.matches(deliveryWaiting,stack);
    }
}
