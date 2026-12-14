package de.blazetracker.mixin;

import de.blazetracker.ItemLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	/** Q / Strg+Q mit gesperrtem Slot in der Hand. */
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void blazetracker$noDrop(LocalPlayer player, boolean fullStack, CallbackInfo ci) {
		if (ItemLock.isLocked(player.getInventory().getSelectedSlot())) {
			ItemLock.dropBlocked(Minecraft.getInstance());
			ci.cancel();
		}
	}

	@Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void blazetracker$noBreakStart(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (ItemLock.blockUse(mc.player)) {
			ItemLock.warn(mc);
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void blazetracker$noBreakContinue(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (ItemLock.blockUse(mc.player)) {
			ItemLock.warn(mc);
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "attack", at = @At("HEAD"), cancellable = true)
	private void blazetracker$noAttack(Player player, Entity target, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (ItemLock.blockUse(mc.player)) {
			ItemLock.warn(mc);
			ci.cancel();
		}
	}
}
