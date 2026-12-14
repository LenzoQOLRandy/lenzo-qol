package de.blazetracker.screen;

import de.blazetracker.Areas;
import de.blazetracker.BlazeConfig;
import de.blazetracker.ItemHighlight;
import de.blazetracker.ui.ColorSwatch;
import de.blazetracker.ui.FlatButton;
import de.blazetracker.ui.FlatSlider;
import de.blazetracker.ui.FlatToggle;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Eine Item-Highlight-Regel bearbeiten: Name, Treffer, Effekt, Ort, Hinweis, Ton. */
public class ItemRuleScreen extends Screen {
	private static final int[] COLORS = {0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xAA55FF, 0xFF55FF, 0xFF77CC};
	private static final int W = 300, H = 255;

	private final Screen parent;
	private final BlazeConfig.HighlightRule r;
	private final List<int[]> fieldBoxes = new ArrayList<>();
	private final List<EditBox> boxes = new ArrayList<>();
	private int x0, y0;

	public ItemRuleScreen(Screen parent, BlazeConfig.HighlightRule r) {
		super(Component.literal("Regel bearbeiten"));
		this.parent = parent;
		this.r = r;
	}

	private BlazeConfig cfg() {
		return BlazeConfig.get();
	}

	private EditBox field(int x, int y, int w, String value, int max, java.util.function.Consumer<String> set) {
		EditBox b = new EditBox(this.font, x + 5, y + 4, w - 10, 10, Component.empty());
		b.setBordered(false);
		b.setMaxLength(max);
		b.setValue(value);
		b.setTextColor(UiDraw.TEXT);
		b.setResponder(v -> { set.accept(v); cfg().save(); });
		fieldBoxes.add(new int[]{x, y, w});
		boxes.add(b);
		return addRenderableWidget(b);
	}

	@Override
	protected void init() {
		fieldBoxes.clear();
		boxes.clear();
		x0 = (this.width - W) / 2;
		y0 = Math.max(4, (this.height - H) / 2);
		int x = x0 + 10, w = W - 20, lw = 62, y = y0 + 26;

		field(x + lw, y, w - lw, r.name, 40, v -> r.name = v.isBlank() ? "Regel" : v);
		y += 19;
		field(x + lw, y, w - lw, r.match, 200, v -> r.match = v);
		y += 19;
		field(x + lw, y, w - lw, r.message, 80, v -> r.message = v);
		y += 22;

		// Effekt
		int t4 = (w - 12) / 4;
		addRenderableWidget(new FlatButton(x, y, t4, 16, () -> Component.literal(switch (r.colorMode == null ? "RGB" : r.colorMode) {
			case "RARITY" -> "Seltenheit";
			case "FIXED" -> "Feste Farbe";
			default -> "Regenbogen";
		}), b -> {
			r.colorMode = switch (r.colorMode == null ? "RGB" : r.colorMode) { case "RGB" -> "RARITY"; case "RARITY" -> "FIXED"; default -> "RGB"; };
			r.rgb = "RGB".equals(r.colorMode);
			cfg().save();
		}));
		addRenderableWidget(new FlatToggle(x + t4 + 4, y, t4, 16, "Rahmen", () -> r.frame, b -> { r.frame = !r.frame; cfg().save(); }));
		addRenderableWidget(new FlatToggle(x + 2 * (t4 + 4), y, t4, 16, "Füllung", () -> r.fill, b -> { r.fill = !r.fill; cfg().save(); }));
		addRenderableWidget(new FlatToggle(x + 3 * (t4 + 4), y, t4, 16, "Punkt", () -> r.dot, b -> { r.dot = !r.dot; cfg().save(); }));
		y += 20;
		int size = 14, gap = (w - lw - COLORS.length * size) / (COLORS.length - 1);
		for (int i = 0; i < COLORS.length; i++) {
			addRenderableWidget(new ColorSwatch(x + lw + i * (size + gap), y + 1, size, COLORS[i], () -> r.color,
					c -> { r.color = c; r.rgb = false; r.colorMode = "FIXED"; cfg().save(); }));
		}
		y += 20;

		// Wo
		int hw = (w - 4) / 2;
		addRenderableWidget(new FlatButton(x, y, hw, 16,
				() -> Component.literal(r.containersOnly ? "Nur in Kisten" : "Kisten + Inventar"),
				b -> { r.containersOnly = !r.containersOnly; cfg().save(); }));
		addRenderableWidget(new FlatButton(x + hw + 4, y, hw, 16, () -> Component.literal("Bereich: " + areaLabel(r.area) + "  ›"), b -> {
			List<String> areas = new ArrayList<>();
			areas.add("ALL");
			for (Areas.Area a : Areas.Area.values()) areas.add(a.name());
			r.area = areas.get((areas.indexOf(r.area) + 1) % areas.size());
			cfg().save();
		}));
		y += 19;
		addRenderableWidget(new FlatToggle(x, y, w, 16, "Trank-Dauer (Minuten) oben im Slot zeigen",
				() -> r.showDuration, b -> { r.showDuration = !r.showDuration; cfg().save(); }));
		y += 22;

		// Ton
		addRenderableWidget(new FlatButton(x, y, w - 64, 16, () -> Component.literal("Ton: " + ItemHighlight.soundLabel(r.sound) + "  ›"), b -> {
			List<String> keys = ItemHighlight.soundKeys();
			r.sound = keys.get((keys.indexOf(r.sound) + 1) % keys.size());
			cfg().save();
		}));
		addRenderableWidget(new FlatButton(x + w - 60, y, 60, 16, "Testen", b -> ItemHighlight.startSound(this.minecraft, r.sound)));
		y += 19;
		addRenderableWidget(new FlatSlider(x, y, w, 16, "Ton wiederholen", 0, 30, r.soundSeconds, v -> { r.soundSeconds = v; cfg().save(); })
				.suffix(" s (0 = einmal)"));
		y += 24;

		addRenderableWidget(new FlatButton(x, y, hw, 18, () -> Component.literal("Löschen").withStyle(st -> st.withColor(0xFF5555)), b -> {
			cfg().highlightRules.remove(r);
			cfg().save();
			onClose();
		}));
		addRenderableWidget(new FlatButton(x + hw + 4, y, hw, 18, "Fertig", b -> onClose()).primary());
	}

	private static String areaLabel(String a) {
		if (a == null || a.equals("ALL")) return "Überall";
		try { return Areas.Area.valueOf(a).label; } catch (IllegalArgumentException e) { return a; }
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, this.width, this.height, 0x80000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		UiDraw.round(g, x0 + 3, y0 + 4, W, H, 0x60000000);
		UiDraw.round(g, x0, y0, W, H, 0xF014161B);
		UiDraw.roundOutline(g, x0, y0, W, H, 0x40FFFFFF);
		g.text(this.font, Component.literal("Item-Highlight: Regel").withStyle(st -> st.withBold(true)), x0 + 10, y0 + 9, UiDraw.TEXT, false);
		int x = x0 + 10, y = y0 + 26;
		g.text(this.font, "Name", x + 2, y + 4, UiDraw.TEXT_DIM, false);
		g.text(this.font, "Treffer", x + 2, y + 23, UiDraw.TEXT_DIM, false);
		g.text(this.font, "Hinweis", x + 2, y + 42, UiDraw.TEXT_DIM, false);
		g.text(this.font, "Farbe", x + 2, y + 86, UiDraw.TEXT_DIM, false);
		for (int i = 0; i < fieldBoxes.size(); i++) {
			int[] f = fieldBoxes.get(i);
			UiDraw.round(g, f[0], f[1], f[2], 16, 0xFF0F1115);
			UiDraw.roundOutline(g, f[0], f[1], f[2], 16, boxes.get(i).isFocused() ? UiDraw.accent() : 0xFF343A46);
		}
		g.text(this.font, "Farbe: Regenbogen / Seltenheit (Farbe des Namens) / feste Farbe · {n} = Anzahl",
				x0 + 10, y0 + H - 12, 0xFF6A707C, false);
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		cfg().save();
		this.minecraft.gui.setScreen(parent);
	}
}
