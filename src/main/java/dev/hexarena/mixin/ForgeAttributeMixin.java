package dev.hexarena.mixin;

import net.minecraft.entity.attribute.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClampedEntityAttribute.class)
public class ForgeAttributeMixin {
    @Inject(method="clamp",at=@At("RETURN"),cancellable=true)
    private void allowStacking(double value,CallbackInfoReturnable<Double> ci){
        Object self=this;
        if((self==EntityAttributes.GENERIC_MAX_HEALTH.value()||self==EntityAttributes.GENERIC_ATTACK_DAMAGE.value()||self==EntityAttributes.GENERIC_ATTACK_SPEED.value()||self==EntityAttributes.GENERIC_SCALE.value()||self==EntityAttributes.GENERIC_MOVEMENT_SPEED.value())&&Double.isFinite(value)&&value>ci.getReturnValue())ci.setReturnValue(Math.min(value,Float.MAX_VALUE));
    }
}
