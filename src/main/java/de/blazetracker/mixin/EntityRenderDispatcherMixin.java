package de.blazetracker.mixin;

import de.blazetracker.MobModels;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	/** Vanilla-Mobs: Display-Teile von Custom-Mob-Modellen nicht zeichnen. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void blazetracker$hideMobModel(Entity entity, Frustum frustum, double x, double y, double z, float partialTick,
			CallbackInfoReturnable<Boolean> cir) {
		if (MobModels.isHidden(entity)) cir.setReturnValue(false);
	}
}
