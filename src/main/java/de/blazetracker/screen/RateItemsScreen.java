package de.blazetracker.screen;

import de.blazetracker.BlazeConfig;
import de.blazetracker.ItemRateTracker;
import de.blazetracker.WikiData;
import de.blazetracker.ui.FlatButton;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Welche Items zeigt der Angel- bzw. Island-Tracker? Klick schaltet ein Item an/aus. */
public class RateItemsScreen extends Screen {
	private static final int W = 320, H = 230, ROW = 18;
	private final Screen parent;
	private final ItemRateTracker tr;
	private final List<Object[]> hits = new ArrayList<>();
	private int x0, y0;

	public RateItemsScreen(Screen parent, ItemRateTracker tr) {
		super(Component.literal(tr.title + ": Items"));
		this.parent = parent;
		this.tr = tr;
	}

	@Override
	protected void init() {
		x0 = (this.width - W) / 2;
		y0 = Math.max(4, (this.height - H) / 2);
		// Schnellwahl: nur eine Insel/Mine
		int n = 11, bw = (W - 20 - (n - 1) * 2) / n;
		for (int i = 0; i < n; i++) {
			int lvl = i;
			addRenderableWidget(new FlatButton(x0 + 10 + i * (bw + 2), y0 + 24, bw, 14, i == 0 ? "Alle" : String.valueOf(i),
					b -> tr.onlyLevel(lvl)));
		}
		addRenderableWidget(new FlatButton(x0 + W - 90, y0 + H - 24, 80, 16, "Fertig", b -> onClose()).primary());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, this.width, this.height, 0x80000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		hits.clear();
		UiDraw.round(g, x0 + 3, y0 + 4, W, H, 0x60000000);
		UiDraw.round(g, x0, y0, W, H, 0xF014161B);
		UiDraw.roundOutline(g, x0, y0, W, H, 0x40FFFFFF);
		g.text(this.font, Component.literal(tr.title + " – angezeigte Items").withStyle(st -> st.withBold(true)), x0 + 10, y0 + 9, UiDraw.TEXT, false);
		String nm = tr == ItemRateTracker.ISLAND ? "Nur Insel:" : "Nur Mine:";
		g.text(this.font, nm + "  ·  Klick = an/aus", x0 + W - 10 - this.font.width(nm + "  ·  Klick = an/aus"), y0 + 9, UiDraw.TEXT_DIM, false);
		List<String> keys = tr.allKeys();
		BlazeConfig.RateData d = tr.data();
		int cols = 2, colW = (W - 24) / cols, y = y0 + 44;
		for (int i = 0; i < keys.size(); i++) {
			String k = keys.get(i);
			int x = x0 + 10 + (i % cols) * (colW + 4), ry = y + (i / cols) * ROW;
			boolean on = !d.hidden.contains(k);
			boolean hov = mx >= x && mx < x + colW && my >= ry && my < ry + ROW - 2;
			UiDraw.round(g, x, ry, colW, ROW - 2, on ? 0x3055FF55 : hov ? 0x26FFFFFF : 0x12FFFFFF);
			ItemStack icon = k.equals(ItemRateTracker.BOOKS) ? new ItemStack(Items.ENCHANTED_BOOK)
					: WikiData.item(k) != null ? WikiData.item(k).stack() : ItemStack.EMPTY;
			g.pose().pushMatrix();
			g.pose().translate(x + 1, ry);
			g.pose().scale(0.875f, 0.875f);
			g.item(icon, 0, 0);
			g.pose().popMatrix();
			int lvl = ItemRateTracker.level(k);
			String label = (lvl > 0 ? lvl + " · " : "") + tr.label(k);
			long cnt = d.counts.getOrDefault(k, 0L);
			g.text(this.font, this.font.plainSubstrByWidth(label, colW - 48), x + 18, ry + 4, on ? 0xFF000000 | tr.color(k) : 0xFF6A707C, false);
			String c = cnt > 0 ? String.valueOf(cnt) : "";
			g.text(this.font, c, x + colW - 16 - this.font.width(c), ry + 4, UiDraw.TEXT_DIM, false);
			g.text(this.font, on ? "✔" : "·", x + colW - 10, ry + 4, on ? 0xFF55FF55 : 0xFF6A707C, false);
			hits.add(new Object[]{new int[]{x, ry, colW, ROW - 2}, k});
		}
		g.text(this.font, "Ausgeblendete Items werden weiter gezählt, nur nicht angezeigt.", x0 + 10, y0 + H - 19, UiDraw.TEXT_DIM, false);
		super.extractRenderState(g, mx, my, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		for (Object[] h : List.copyOf(hits)) {
			int[] r = (int[]) h[0];
			if (event.x() >= r[0] && event.x() < r[0] + r[2] && event.y() >= r[1] && event.y() < r[1] + r[3]) {
				tr.toggleShown((String) h[1]);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		BlazeConfig.get().save();
		this.minecraft.gui.setScreen(parent);
	}
}
