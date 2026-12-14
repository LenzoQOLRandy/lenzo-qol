package de.blazetracker.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Flacher Knopf im modernen Stil. */
public class FlatButton extends AbstractButton {
	protected final Supplier<Component> label;
	private final Consumer<FlatButton> action;
	private BooleanSupplier selected = () -> false;
	private boolean primary;

	public FlatButton(int x, int y, int w, int h, Supplier<Component> label, Consumer<FlatButton> action) {
		super(x, y, w, h, label.get());
		this.label = label;
		this.action = action;
	}

	public FlatButton(int x, int y, int w, int h, String label, Consumer<FlatButton> action) {
		this(x, y, w, h, () -> Component.literal(label), action);
	}

	/** Hervorgehobener Haupt-Knopf (Akzentfarbe). */
	public FlatButton primary() {
		this.primary = true;
		return this;
	}

	public FlatButton selected(BooleanSupplier s) {
		this.selected = s;
		return this;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		action.accept(this);
		setMessage(label.get());
	}

	protected int background() {
		if (primary) return isHoveredOrFocused() ? UiDraw.accent() : UiDraw.accentDim();
		if (selected.getAsBoolean()) return UiDraw.accentDim();
		return isHoveredOrFocused() ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		UiDraw.round2(g, x, y, w, h, background());
		if (primary) {
			UiDraw.round2Outline(g, x, y, w, h, UiDraw.accent());
		} else if (selected.getAsBoolean()) {
			UiDraw.round2Outline(g, x, y, w, h, UiDraw.alpha(UiDraw.accent(), 0xB0));
		} else if (isHoveredOrFocused()) {
			UiDraw.round2Outline(g, x, y, w, h, UiDraw.alpha(UiDraw.accent(), 0x60));
		} else {
			UiDraw.round2Outline(g, x, y, w, h, UiDraw.BORDER);
		}
		var font = Minecraft.getInstance().font;
		Component text = label.get();
		int tw = font.width(text);
		if (tw > w - 4 && w > 8) {
			// Zu lang: etwas kleiner schreiben statt über den Rand laufen
			float sc = Math.max(0.6f, (w - 4) / (float) tw);
			g.pose().pushMatrix();
			g.pose().translate(x + w / 2f, y + h / 2f);
			g.pose().scale(sc, sc);
			g.centeredText(font, text, 0, -4, active ? UiDraw.TEXT : UiDraw.TEXT_DIM);
			g.pose().popMatrix();
		} else {
			g.centeredText(font, text, x + w / 2, y + (h - 8) / 2, active ? UiDraw.TEXT : UiDraw.TEXT_DIM);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
		defaultButtonNarrationText(out);
	}
}
