package de.blazetracker;

import de.blazetracker.books.HitSummary;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Trefferzahl („10 Treffer · Kiste 6 · Inventar 4“) und Stufen-Zeile („Tank: 5× I · 5× II | Dornen: 2× III“)
 * über einem offenen Menü. Die Texte werden nur beim Neuzählen gebaut ({@link #set}); pro Bild wird nur gezeichnet.
 */
final class HitLines {
	static final int GREEN = 0xFF55FF55;
	static final int GREY = 0xFFAAAAAA;
	private static final int LEVEL_COLOR = 0xFFE6E6E6;

	private String count = "";
	private int countColor = GREY;
	private String levelFit = "";
	private List<FormattedCharSequence> tip = List.of();

	/** Neue Zählung übernehmen. {@code prefix} z. B. „Buch-Filter: “, {@code maxW} = Platz für die Stufen-Zeile. */
	void set(HitSummary.Result r, String prefix, Font font, int maxW) {
		count = prefix + r.countText();
		countColor = r.total() > 0 ? GREEN : GREY;
		List<String> groups = r.groupTexts();
		levelFit = groups.isEmpty() ? "" : HitSummary.fit(groups, maxW, font::width);
		if (groups.isEmpty()) {
			tip = List.of();
		} else {
			List<FormattedCharSequence> t = new ArrayList<>(groups.size() + 1);
			t.add(Component.literal("Stufen der Treffer").getVisualOrderText());
			for (String gr : groups) t.add(Component.literal(gr).getVisualOrderText());
			tip = List.copyOf(t);
		}
	}

	void clear() {
		count = "";
		levelFit = "";
		tip = List.of();
	}

	boolean isEmpty() {
		return count.isEmpty();
	}

	/**
	 * Zeichnet rechtsbündig an {@code right}: Trefferzahl in Zeile {@code y}, Stufen darüber ({@code y - 10}).
	 * Passt die Stufen-Zeile oben nicht mehr auf den Bildschirm, kommt sie nach {@code belowY}.
	 * Gibt die oberste benutzte Zeile zurück.
	 */
	int draw(GuiGraphicsExtractor g, Font font, int right, int y, int belowY, int mouseX, int mouseY) {
		if (count.isEmpty()) return y + 10;
		int top = y;
		g.text(font, count, right - font.width(count), y, countColor, true);
		if (!levelFit.isEmpty()) {
			int ly = y - 10;
			if (ly < 1) ly = belowY;
			else top = ly;
			int lw = font.width(levelFit);
			int lx = right - lw;
			g.text(font, levelFit, lx, ly, LEVEL_COLOR, true);
			if (mouseX >= lx && mouseX < right && mouseY >= ly - 1 && mouseY < ly + 9 && !tip.isEmpty()) {
				g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
			}
		}
		return top;
	}
}
