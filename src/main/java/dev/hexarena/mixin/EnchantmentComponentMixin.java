package dev.hexarena.mixin;

import net.minecraft.component.type.ItemEnchantmentsComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** High levels must survive actual item save/load and networking, not just display text. */
@Mixin(ItemEnchantmentsComponent.class)
public class EnchantmentComponentMixin {
    @ModifyConstant(method={"<init>","<clinit>"},constant=@Constant(intValue=255))
    private static int unlimitedCodec(int original){return Integer.MAX_VALUE;}
}
