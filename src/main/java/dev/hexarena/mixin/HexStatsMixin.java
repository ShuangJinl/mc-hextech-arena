package dev.hexarena.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** Arena owns scaled XP; partner keeps its KDA, kill feed and respawn hooks. */
@Mixin(value=com.hexmayhem.game.HexStats.class,remap=false)
public class HexStatsMixin {
    @ModifyConstant(method="onPlayerDeath",constant=@Constant(intValue=40))
    private static int noDuplicateKillExperience(int original){return 0;}
    @ModifyConstant(method="onPlayerDeath",constant=@Constant(intValue=15))
    private static int noDuplicateAssistExperience(int original){return 0;}
}
