package de.blazetracker.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Auge-Knopf neben einem Passwort-Feld: zeigt bzw. verdeckt das Passwort. Das Auge ist aus Pixeln gezeichnet. */
public class EyeButton extends FlatButton {
	private final PasswordBox box;

	public EyeButton(int x, int y, PasswordBox box) {
		super(x, y, 18, 16, () -> Component.empty(), b -> box.toggleMasked());
		this.box = box;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractContents(g, mouseX, mouseY, delta);
		int cx = getX() + getWidth() / 2, cy = getY() + getHeight() / 2;
		int c = box.masked() ? UiDraw.TEXT_DIM : UiDraw.TEXT;
		// Lidform
		g.fill(cx - 2, cy - 3, cx + 3, cy - 2, c);
		g.fill(cx - 4, cy - 2, cx - 2, cy - 1, c);
		g.fill(cx + 3, cy - 2, cx + 5, cy - 1, c);
		g.fill(cx - 5, cy - 1, cx - 4, cy + 1, c);
		g.fill(cx + 5, cy - 1, cx + 6, cy + 1, c);
		g.fill(cx - 4, cy + 1, cx - 2, cy + 2, c);
		g.fill(cx + 3, cy + 1, cx + 5, cy + 2, c);
		g.fill(cx - 2, cy + 2, cx + 3, cy + 3, c);
		// Pupille
		g.fill(cx - 1, cy - 1, cx + 2, cy + 2, c);
		// verdeckt: durchgestrichen
		if (box.masked()) {
			for (int i = -4; i <= 4; i++) g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, 0xFFFF7070);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
		out.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE,
				Component.literal(box.masked() ? "Passwort anzeigen" : "Passwort verbergen"));
	}
}
