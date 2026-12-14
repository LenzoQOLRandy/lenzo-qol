package de.blazetracker.mixin;

import de.blazetracker.UserPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
	/**
	 * Helm-Skins mit 3D-Modell (Island-10-Krone): Für den eigenen Helm meldet „ist Rüstung“ nein,
	 * dann zeichnet Minecraft das Item-Modell auf dem Kopf – das Modell tauscht der Skin-Changer aus.
	 */
	@Redirect(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;shouldRender(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;)Z"))
	private boolean blazetracker$helmetModel(ItemStack stack, EquipmentSlot slot) {
		if (slot == EquipmentSlot.HEAD && UserPack.helmetAsModel(stack)) {
			var p = Minecraft.getInstance().player;
			if (p != null && stack == p.getItemBySlot(EquipmentSlot.HEAD)) return false;
		}
		return HumanoidArmorLayer.shouldRender(stack, slot);
	}
}
