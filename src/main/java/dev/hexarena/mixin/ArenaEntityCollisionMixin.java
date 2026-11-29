package dev.hexarena.mixin;
import dev.hexarena.UnitEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
/** Entity push can move the player even if the other entity is unpushable. Both sides must opt out. */
@Mixin(Entity.class)
public class ArenaEntityCollisionMixin {
 @Inject(method="pushAwayFrom",at=@At("HEAD"),cancellable=true)
 private void noArenaPush(Entity other,CallbackInfo ci){if((Object)this instanceof UnitEntity||other instanceof UnitEntity)ci.cancel();}
 @Inject(method="collidesWith",at=@At("HEAD"),cancellable=true)
 private void noArenaCollision(Entity other,CallbackInfoReturnable<Boolean> ci){if((Object)this instanceof UnitEntity||other instanceof UnitEntity)ci.setReturnValue(false);}
}
