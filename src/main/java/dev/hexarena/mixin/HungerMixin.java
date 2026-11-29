package dev.hexarena.mixin;

import dev.hexarena.*;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Disable natural regeneration only for active arena participants. */
@Mixin(HungerManager.class)
public class HungerMixin {
    @Redirect(method="update",at=@At(value="INVOKE",target="Lnet/minecraft/world/GameRules;getBoolean(Lnet/minecraft/world/GameRules$Key;)Z"))
    private boolean arenaRegeneration(GameRules rules,GameRules.Key<GameRules.BooleanRule> key,PlayerEntity player) {
        ArenaGame game=HexArena.game(player.getServer());
        if(key==GameRules.NATURAL_REGENERATION&&game!=null&&game.engaged()&&game.players.containsKey(player.getUuid())&&game.players.get(player.getUuid()).playing)return false;
        return rules.getBoolean(key);
    }
}
