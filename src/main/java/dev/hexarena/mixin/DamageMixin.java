package dev.hexarena.mixin;

import dev.hexarena.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.21.0 Fabric has no AFTER_DAMAGE event. Observe successful vanilla damage. */
@Mixin(LivingEntity.class)
public class DamageMixin {
    @Unique private float arenaHealthBefore;
    @Inject(method="damage",at=@At("HEAD"))
    private void arenaBefore(DamageSource source,float amount,CallbackInfoReturnable<Boolean> ci) {
        LivingEntity self=(LivingEntity)(Object)this;arenaHealthBefore=self.getHealth()+self.getAbsorptionAmount();
    }
    @Inject(method="damage",at=@At("RETURN"))
    private void arenaAfter(DamageSource source,float amount,CallbackInfoReturnable<Boolean> ci) {
        LivingEntity self=(LivingEntity)(Object)this;ArenaGame game=HexArena.game(self.getServer());
        if(game!=null&&ci.getReturnValue())game.afterDamage(self,source,Math.max(0,arenaHealthBefore-self.getHealth()-self.getAbsorptionAmount()),false);
    }
    @Redirect(method="damage",at=@At(value="INVOKE",target="Lnet/minecraft/entity/LivingEntity;takeKnockback(DDD)V"))
    private void noMinionPlayerKnockback(LivingEntity victim,double strength,double x,double z,DamageSource source,float amount){
        if(victim instanceof net.minecraft.entity.player.PlayerEntity&&source.getAttacker() instanceof UnitEntity minion&&minion.minion())return;
        victim.takeKnockback(strength,x,z);
    }
    @Inject(method="modifyAppliedDamage",at=@At("RETURN"),cancellable=true)
    private void forgeProtection(DamageSource source,float amount,CallbackInfoReturnable<Float> ci){
        if((Object)this instanceof net.minecraft.server.network.ServerPlayerEntity player)ci.setReturnValue(ForgeEnchantments.extendProtection(player,source,ci.getReturnValue()));
    }
}
