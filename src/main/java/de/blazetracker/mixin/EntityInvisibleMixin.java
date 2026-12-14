package de.blazetracker.mixin;

import de.blazetracker.MobModels;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityInvisibleMixin {
	/** Vanilla-Mobs: unsichtbar gemachte Basis-Mobs der Custom-Modelle wieder zeigen (nur auf dem Client). */
	@Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true)
	private void blazetracker$showBaseMob(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (MobModels.active() && self.level().isClientSide() && MobModels.isMob(self)) cir.setReturnValue(false);
	}
}
