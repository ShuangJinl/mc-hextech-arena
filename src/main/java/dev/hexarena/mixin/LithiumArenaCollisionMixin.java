package dev.hexarena.mixin;
import dev.hexarena.UnitEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;
/** Lithium's class-group shortcut can skip EntityView's runtime collision predicate.
 * UnitEntity overrides isCollidable, which places it in the possibly-hard entity class group.
 * Remove only our units from physics candidates, never from raycast/attack queries. */
@Pseudo
@Mixin(targets="me.jellysquid.mods.lithium.common.world.WorldHelper",remap=false)
public class LithiumArenaCollisionMixin {
 @Inject(method={"getEntitiesForCollision","getOtherEntitiesForCollision"},at=@At("RETURN"),cancellable=true,remap=false)
 private static void skipArenaPhysics(CallbackInfoReturnable<List<Entity>> ci){
  List<Entity> entities=ci.getReturnValue();
  if(entities.stream().anyMatch(e->e instanceof UnitEntity))ci.setReturnValue(entities.stream().filter(e->!(e instanceof UnitEntity)).toList());
 }
}
