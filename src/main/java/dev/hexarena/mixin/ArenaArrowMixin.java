package dev.hexarena.mixin;
import dev.hexarena.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Skip friendly models before arrow hit resolution, so rejected friendly damage never bounces the arrow. */
@Mixin(PersistentProjectileEntity.class)
public class ArenaArrowMixin {
 @Inject(method="canHit(Lnet/minecraft/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
 private void passFriendlyModels(Entity target,CallbackInfoReturnable<Boolean> ci){
  var arrow=(PersistentProjectileEntity)(Object)this;
  if(!(target instanceof UnitEntity unit)||!(arrow.getOwner() instanceof PlayerEntity player))return;
  if(unit.kind().equals("relic")||unit.kind().equals("cannon")){ci.setReturnValue(false);return;}
  ArenaGame game=HexArena.game(player.getServer());
  boolean friendly=game!=null?game.activeUnit(unit)&&unit.team().equals(game.team(player))
      :player.getWorld().isClient&&player.getScoreboardTeam()!=null&&player.getScoreboardTeam().getName().equals("hex_"+unit.team());
  if(friendly)ci.setReturnValue(false);
 }
}
