package de.blazetracker.mixin;

import de.blazetracker.BlazeConfig;
import de.blazetracker.ItemLock;
import de.blazetracker.books.BookLevelOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {
	/** Hotbar: rotes X des Item-Locks hinter das Item zeichnen. */
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void blazetracker$lockBehind(GuiGraphicsExtractor g, int x, int y, DeltaTracker delta, Player player, ItemStack stack, int seed, CallbackInfo ci) {
		BookLevelOverlay.drawingHotbar = true;   // „Buch-Stufe in der Hotbar“
		if (BlazeConfig.get().lockedSlots.isEmpty() || stack.isEmpty() || player == null) return;
		Inventory inv = player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i) == stack) {
				if (ItemLock.isLocked(i)) ItemLock.drawLock(g, x, y);
				return;
			}
		}
		if (inv.getItem(40) == stack && ItemLock.isLocked(40)) ItemLock.drawLock(g, x, y);
	}

	@Inject(method = "extractSlot", at = @At("RETURN"))
	private void blazetracker$slotEnd(GuiGraphicsExtractor g, int x, int y, DeltaTracker delta, Player player, ItemStack stack, int seed, CallbackInfo ci) {
		BookLevelOverlay.drawingHotbar = false;
	}
}
