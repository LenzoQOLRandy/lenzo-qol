package de.blazetracker.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.blazetracker.UserPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(HumanoidArmorLayer.class)
public class HumanoidArmorLayerMixin {
	/** Rüstungs-Skin („vanilla:…“ / Island 10) und/oder Nur-Glanz, z. B. Lederrüstung sieht am eigenen Körper wie Netherite aus.
	 *  Nur am eigenen Spieler und nur auf einer Zeichen-Kopie – das echte Item bleibt unverändert. */
	@ModifyVariable(method = "renderArmorPiece", at = @At("HEAD"), argsOnly = true)
	private ItemStack blazetracker$armorSkin(ItemStack stack, PoseStack ps, SubmitNodeCollector collector, ItemStack original,
			EquipmentSlot slot, int light, HumanoidRenderState state) {
		if (stack.isEmpty()) return stack;
		var target = UserPack.armorEquippable(stack.getItem());
		boolean glint = UserPack.glint(stack);
		if (target == null && !glint) return stack;
		var mc = Minecraft.getInstance();
		if (mc.player == null || !ItemStack.matches(stack, mc.player.getItemBySlot(slot))) return stack;   // nur eigene Rüstung
		return UserPack.armorRenderCopy(stack, target, glint);
	}
}
