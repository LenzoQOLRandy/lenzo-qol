package de.blazetracker.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/** Schieberegler 0..100 % im flachen Stil. */
public class FlatSlider extends AbstractSliderButton {
	private final String name;
	private final int min, max;
	private final IntConsumer apply;
	private String suffix = "%";

	public FlatSlider suffix(String s) {
		this.suffix = s;
		updateMessage();
		return this;
	}

	/** Text statt Zahl beim kleinsten Wert, z. B. „immer“ für 0 m. */
	private String zeroText;

	public FlatSlider zeroText(String s) {
		this.zeroText = s;
		updateMessage();
		return this;
	}

	/** Eigene Anzeige des Werts, z. B. Zehntelsekunden als „3,5 s“. */
	private java.util.function.IntFunction<String> format;

	public FlatSlider format(java.util.function.IntFunction<String> f) {
		this.format = f;
		updateMessage();
		return this;
	}

	public FlatSlider(int x, int y, int w, int h, String name, int min, int max, int current, IntConsumer apply) {
		super(x, y, w, h, Component.empty(), (current - min) / (double) (max - min));
		this.name = name;
		this.min = min;
		this.max = max;
		this.apply = apply;
		updateMessage();
	}

	private int intValue() {
		return (int) Math.round(min + value * (max - min));
	}

	@Override
	protected void updateMessage() {
		String v = zeroText != null && intValue() == min ? zeroText
				: format != null ? format.apply(intValue()) : intValue() + (suffix == null ? "%" : suffix);
		setMessage(Component.literal((name.isEmpty() ? "" : name + ": ") + v));
	}

	@Override
	protected void applyValue() {
		apply.accept(intValue());
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		UiDraw.round2(g, x, y, w, h, isHoveredOrFocused() ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE);
		UiDraw.round2Outline(g, x, y, w, h, isHoveredOrFocused() ? UiDraw.alpha(UiDraw.accent(), 0x60) : UiDraw.BORDER);
		int fillW = (int) Math.round(value * (w - 2));
		if (fillW > 0) UiDraw.round(g, x + 1, y + 1, Math.max(fillW, 3), h - 2, UiDraw.accentDim());
		int kx = x + 1 + (int) Math.round(value * (w - 6));
		UiDraw.round(g, kx, y + 1, 4, h - 2, UiDraw.accent());
		g.centeredText(Minecraft.getInstance().font, getMessage(), x + w / 2, y + (h - 8) / 2, UiDraw.TEXT);
	}
}
