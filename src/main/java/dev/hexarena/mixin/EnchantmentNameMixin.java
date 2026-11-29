package dev.hexarena.mixin;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Enchantment.class)
public class EnchantmentNameMixin {
    @Inject(method="getName",at=@At("HEAD"),cancellable=true)
    private static void numericHighLevels(RegistryEntry<Enchantment> enchantment,int level,CallbackInfoReturnable<Text> ci){if(level>10)ci.setReturnValue(enchantment.value().description().copy().append(" "+level).formatted(Formatting.GRAY));}
}
