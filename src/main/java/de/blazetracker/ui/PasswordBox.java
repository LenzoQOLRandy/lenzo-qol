package de.blazetracker.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.Arrays;

/**
 * Textfeld für Passwörter: zeigt „*“ statt der Zeichen (Auge-Knopf schaltet um), lässt sich nicht kopieren oder
 * ausschneiden und wird vom Sprecher nicht vorgelesen. Der Inhalt wird nie gespeichert; {@link #takePassword()}
 * gibt ihn als char[] heraus und leert das Feld.
 */
public final class PasswordBox extends EditBox {
	private boolean masked = true;
	/** Während des Zeichnens steht kurz die Maske im Feld – dabei keine Änderungen melden. */
	private boolean swapping;
	private java.util.function.Consumer<String> userResponder = s -> {};
	private final Font boxFont;
	private final String label;
	/** 3.3: verdeckt und nicht ausgewählt → statt Sternen diesen Text zeigen (z. B. „…/webhooks/1234…/••••••“). */
	private java.util.function.UnaryOperator<String> maskedDisplay;

	public PasswordBox(Font font, int x, int y, int w, int h) {
		this(font, x, y, w, h, "Passwort");
	}

	public PasswordBox(Font font, int x, int y, int w, int h, String label) {
		super(font, x, y, w, h, Component.literal(label));
		this.boxFont = font;
		this.label = label;
		setMaxLength(64);
		super.setResponder(v -> { if (!swapping) userResponder.accept(v); });
	}

	/** Anzeige im verdeckten Zustand, solange das Feld nicht ausgewählt ist (null = Sterne). */
	public void setMaskedDisplay(java.util.function.UnaryOperator<String> display) {
		maskedDisplay = display;
	}

	@Override
	public void setResponder(java.util.function.Consumer<String> responder) {
		userResponder = responder == null ? s -> {} : responder;
	}

	public boolean masked() {
		return masked;
	}

	public void setMasked(boolean m) {
		masked = m;
	}

	public void toggleMasked() {
		masked = !masked;
	}

	/** Passwort herausnehmen (Feld wird geleert). */
	public char[] takePassword() {
		char[] pw = getValue().toCharArray();
		setValue("");
		return pw;
	}

	public int length() {
		return getValue().length();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// verdeckt: nicht kopieren/ausschneiden (sonst landet das Passwort in der Zwischenablage)
		if (masked && (event.isCopy() || event.isCut())) return true;
		return super.keyPressed(event);
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		String real = getValue();
		if (!masked || real.isEmpty()) {
			super.extractWidgetRenderState(g, mouseX, mouseY, delta);
			return;
		}
		if (maskedDisplay != null && !isFocused()) {
			if (!isVisible()) return;
			String shown = boxFont.plainSubstrByWidth(maskedDisplay.apply(real), getWidth());
			g.text(boxFont, shown, getX(), getY(), 0xFFB4BCC8, false);
			return;
		}
		// Für das Zeichnen kurz die Maske (gleiche Länge) einsetzen: Cursor und Markierung stimmen so mit der Maske überein
		int cursor = getCursorPosition();
		int highlight = highlightPos();
		swapping = true;
		try {
			char[] mask = new char[real.length()];
			Arrays.fill(mask, '*');
			setValue(new String(mask));
			setCursorPosition(cursor);
			setHighlightPos(highlight);
			super.extractWidgetRenderState(g, mouseX, mouseY, delta);
		} finally {
			setValue(real);
			setCursorPosition(cursor);
			setHighlightPos(highlight);
			swapping = false;
		}
	}

	/** Markierungs-Ende (EditBox hat dafür keinen Getter). */
	private int highlightPos() {
		return ((de.blazetracker.mixin.EditBoxAccessor) (Object) this).blazetracker$getHighlightPos();
	}

	@Override
	public void updateWidgetNarration(NarrationElementOutput out) {
		out.add(NarratedElementType.TITLE, Component.literal(label + "-Feld"));
	}
}
