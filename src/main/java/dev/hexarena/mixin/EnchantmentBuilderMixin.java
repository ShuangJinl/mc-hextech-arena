package dev.hexarena.mixin;

import net.minecraft.component.type.ItemEnchantmentsComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ItemEnchantmentsComponent.Builder.class)
public class EnchantmentBuilderMixin {
    @ModifyConstant(method={"set","add"},constant=@Constant(intValue=255))
    private int unlimitedLevel(int original){return Integer.MAX_VALUE;}
}
