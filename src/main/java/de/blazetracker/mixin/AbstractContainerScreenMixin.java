package de.blazetracker.mixin;

import de.blazetracker.ItemLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
	/** Rotes X durchsichtig HINTER das Item zeichnen (vor Icon und Anzahl). */
	@Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V", at = @At("HEAD"))
	private void blazetracker$lockBehind(net.minecraft.client.gui.GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (!de.blazetracker.BlazeConfig.get().lockedSlots.isEmpty() && ItemLock.isLocked(slot)) ItemLock.drawLock(g, slot.x, slot.y);
	}

	/** Gesperrte Slots: kein Anklicken, Verschieben, Tauschen (Zahlentasten) oder Wegwerfen (Q). */
	@Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
			at = @At("HEAD"), cancellable = true)
	private void blazetracker$lockedSlot(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		boolean blocked = ItemLock.isLocked(slot)
				|| (input == ContainerInput.SWAP && ItemLock.isLocked(button));
		if (blocked) {
			if (input == ContainerInput.THROW) ItemLock.dropBlocked(Minecraft.getInstance());
			ci.cancel();
		}
	}
}
