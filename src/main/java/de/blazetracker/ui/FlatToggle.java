package de.blazetracker.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Schalter mit Text links und „Pille“ rechts. */
public class FlatToggle extends FlatButton {
	private final BooleanSupplier state;
	private final String text;

	public FlatToggle(int x, int y, int w, int h, String text, BooleanSupplier state, Consumer<FlatButton> toggle) {
		super(x, y, w, h, () -> Component.literal(text), toggle);
		this.state = state;
		this.text = text;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		UiDraw.round2(g, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused() ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE);
		UiDraw.round2Outline(g, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused() ? UiDraw.alpha(UiDraw.accent(), 0x60) : UiDraw.BORDER);
		var font = Minecraft.getInstance().font;
		// Text kürzen, damit er nie unter den Schalter läuft
		int room = getWidth() - 6 - 18 - 9;
		String shown = font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(0, room - font.width("…"))) + "…";
		g.text(font, shown, getX() + 6, getY() + (getHeight() - 8) / 2, UiDraw.TEXT, false);

		boolean on = state.getAsBoolean();
		int pw = 18, ph = 10;
		int px = getX() + getWidth() - pw - 5, py = getY() + (getHeight() - ph) / 2;
		UiDraw.round(g, px, py, pw, ph, on ? UiDraw.accent() : 0xFF4A505C);
		int kx = on ? px + pw - ph + 1 : px + 1;
		UiDraw.round(g, kx, py + 1, ph - 2, ph - 2, 0xFFFFFFFF);
	}
}
