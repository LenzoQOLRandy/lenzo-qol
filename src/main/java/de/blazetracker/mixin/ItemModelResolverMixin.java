package de.blazetracker.mixin;

import de.blazetracker.TextureOverrides;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin {
	/** Ausgeschaltete Server-Texturen und Skins (Skins nur für eigene Items). */
	@ModifyVariable(method = "appendItemLayers", at = @At("HEAD"), argsOnly = true)
	private ItemStack blazetracker$vanillaTexture(ItemStack stack, ItemStackRenderState state, ItemStack original, ItemDisplayContext ctx,
			Level level, ItemOwner owner, int seed) {
		return TextureOverrides.apply(stack, owner);
	}
}
