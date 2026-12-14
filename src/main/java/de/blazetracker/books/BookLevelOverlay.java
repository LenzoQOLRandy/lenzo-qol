package de.blazetracker.books;

import de.blazetracker.BlazeConfig;
import de.blazetracker.BookLevels;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * Buch-Stufe als römische Zahl im Slot (unten rechts, bei Stapeln oben links). Nur Optik: Am Item ändert
 * sich nichts. Die Stufe kommt aus {@link BookLevels} (je ItemStack gemerkt), es wird kein Tooltip gebaut.
 */
public final class BookLevelOverlay {
	private BookLevelOverlay() {}

	/** Wird von der Hotbar-Mixin gesetzt, solange ein Hotbar-Slot gezeichnet wird. */
	public static boolean drawingHotbar;

	/** Aus der Mixin am Ende von {@code GuiGraphicsExtractor.itemDecorations} aufgerufen. */
	public static void draw(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y, String countText) {
		if (stack == null || stack.isEmpty()) return;
		BlazeConfig cfg = BlazeConfig.get();
		if (!cfg.bookLevelShow || (drawingHotbar && !cfg.bookLevelHotbar)) return;
		BookLevels.Data d = BookLevels.of(stack);
		if (d.maxLevel() <= 0) return;
		String text = Roman.level(d.maxLevel());
		boolean countShown = stack.getCount() != 1 || countText != null;
		int rgb = BookColor.pick(BookColor.Mode.of(cfg.bookLevelColor), d.textColor(), d.color());
		SlotLayout.Placement p = SlotLayout.place(text, d.several(), countShown, font::width);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + p.x(), y + p.y());
		pose.scale(p.scale(), p.scale());
		drawText(g, font, text, rgb);
		if (d.several()) {
			pose.translate(font.width(text) - 1, -1);
			pose.scale(SlotLayout.PLUS_SCALE, SlotLayout.PLUS_SCALE);
			drawText(g, font, "+", rgb);
		}
		pose.popMatrix();
	}

	/**
	 * Text in der Buchfarbe, 1:1 übernommen. Normal mit Schatten; sehr dunkle Farben (z. B. §0, §1, §8) bekommen
	 * statt des Schattens eine helle 1-px-Kontur, damit sie auf dem grauen Slot lesbar bleiben.
	 */
	public static void drawText(GuiGraphicsExtractor g, Font font, String text, int rgb) {
		int color = 0xFF000000 | rgb;
		if (BookColor.isDark(rgb)) {
			int halo = 0xD0E8E8E8;
			g.text(font, text, -1, 0, halo, false);
			g.text(font, text, 1, 0, halo, false);
			g.text(font, text, 0, -1, halo, false);
			g.text(font, text, 0, 1, halo, false);
			g.text(font, text, 0, 0, color, false);
		} else {
			g.text(font, text, 0, 0, color, true);
		}
	}
}
