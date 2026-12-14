package de.blazetracker.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Ein anklickbares Farbfeld. */
public class ColorSwatch extends AbstractButton {
	private final int rgb;
	private final IntSupplier current;
	private final IntConsumer pick;

	public ColorSwatch(int x, int y, int size, int rgb, IntSupplier current, IntConsumer pick) {
		super(x, y, size, size, Component.literal(UiDraw.hex(rgb)));
		this.rgb = rgb;
		this.current = current;
		this.pick = pick;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		pick.accept(rgb);
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		boolean sel = (current.getAsInt() & 0xFFFFFF) == rgb;
		int x = getX(), y = getY(), s = getWidth();
		UiDraw.round(g, x, y, s, s, sel ? 0xFFFFFFFF : (isHoveredOrFocused() ? 0xFFB0B4BC : 0xFF15171C));
		g.fill(x + 2, y + 2, x + s - 2, y + s - 2, UiDraw.opaque(rgb));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
		defaultButtonNarrationText(out);
	}
}
