package de.blazetracker.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("hoveredSlot")
	Slot blazetracker$getHoveredSlot();

	@Accessor("leftPos")
	int blazetracker$getLeftPos();

	@Accessor("topPos")
	int blazetracker$getTopPos();

	@Accessor("imageWidth")
	int blazetracker$getImageWidth();

	@Accessor("imageHeight")
	int blazetracker$getImageHeight();
}
