package de.blazetracker;

import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Crafting-Planer im Inventar: unten eine Suchleiste für alle Items mit Rezept (RandyMC-Wiki),
 * rechts daneben pro Ziel-Item jede Zutat mit „vorhanden / benötigt“.
 */
public final class CraftPlanner {
	private record Hit(int x, int y, int w, int h, String id, boolean remove) {}

	private static final List<Hit> HITS = new ArrayList<>();
	private static String query = "";

	private CraftPlanner() {}

	// ------------------------------------------------------------------ Zählen

	/** Gehört dieser Stack zu dem Wiki-Item? (Server-Modell, sonst Name, sonst normales Minecraft-Item) */
	static boolean matches(ItemStack st, WikiData.WikiItem w) {
		if (st.isEmpty()) return false;
		if (w.model != null) {
			Identifier m = st.get(DataComponents.ITEM_MODEL);
			if (m != null && m.toString().equals(w.model)) return true;
		}
		String plain = ChatFormatting.stripFormatting(st.getHoverName().getString());
		if (plain != null && plain.trim().equalsIgnoreCase(w.name.getString().trim())) return true;
		if (w.model == null && st.get(DataComponents.CUSTOM_NAME) == null) {
			return BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(w.material);
		}
		return false;
	}

	public static int have(Minecraft mc, WikiData.WikiItem w) {
		if (mc.player == null || w == null) return 0;
		Inventory inv = mc.player.getInventory();
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (matches(st, w)) n += st.getCount();
		}
		return n;
	}

	static List<WikiData.WikiItem> suggestions(String q) {
		List<WikiData.WikiItem> out = new ArrayList<>();
		String nq = InventorySearch.normalize(q).trim();
		if (nq.isEmpty()) return out;
		var pat = InventorySearch.pattern(q);
		for (WikiData.WikiItem w : WikiData.items()) {
			WikiData.Detail d = WikiData.detail(w.id);
			if (d == null || d.recipes.isEmpty()) continue;
			String hay = InventorySearch.normalize(w.name.getString() + " " + w.search);
			if (pat.matcher(hay).find()) out.add(w);
			if (out.size() >= 6) break;
		}
		return out;
	}

	// ------------------------------------------------------------------ Oberfläche im Inventar

	public static void register(Minecraft mc, InventoryScreen screen) {
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
		int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos();
		int iw = acc.blazetracker$getImageWidth(), ih = acc.blazetracker$getImageHeight();

		EditBox box = new EditBox(mc.font, lx, ly + ih + 3, iw, 14, Component.literal("Rezept"));
		box.setMaxLength(40);
		box.setHint(Component.literal("Rezept planen… z. B. Siegel 1").withStyle(ChatFormatting.DARK_GRAY));
		box.setValue(query);
		box.setResponder(v -> query = v);
		Screens.getWidgets(screen).add(box);

		ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
			if (!box.isFocused() || event.isEscape()) return true;
			box.keyPressed(event);
			return false;
		});

		ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
			for (Hit h : List.copyOf(HITS)) {
				if (event.x() >= h.x() && event.x() < h.x() + h.w() && event.y() >= h.y() && event.y() < h.y() + h.h()) {
					List<String> t = BlazeConfig.get().craftTargets;
					if (h.remove() && h.id().equals("*")) t.clear();
					else if (h.remove()) t.remove(h.id());
					else if (!t.contains(h.id())) { t.add(h.id()); box.setValue(""); }
					BlazeConfig.get().save();
					return false;
				}
			}
			return true;
		});

		ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
			HITS.clear();
			drawPanel(mc, g, acc.blazetracker$getLeftPos() + iw + 6, acc.blazetracker$getTopPos(), mouseX, mouseY);
			drawSuggestions(mc, g, box, mouseX, mouseY);   // Vorschläge über dem Panel
		});
	}

	private static void drawSuggestions(Minecraft mc, GuiGraphicsExtractor g, EditBox box, int mx, int my) {
		if (!box.isFocused() || query.isBlank()) return;
		var list = suggestions(query);
		int x = box.getX(), y = box.getY() + box.getHeight() + 1, w = box.getWidth();
		if (list.isEmpty()) {
			g.fill(x, y, x + w, y + 14, 0xF0101216);
			g.text(mc.font, "Kein Item mit Rezept gefunden", x + 4, y + 3, 0xFF9AA0AC, false);
			return;
		}
		g.fill(x, y, x + w, y + list.size() * 18 + 2, 0xF0101216);
		g.outline(x, y, w, list.size() * 18 + 2, 0xFF3A404C);
		int ry = y + 1;
		for (var it : list) {
			boolean hov = mx >= x && mx < x + w && my >= ry && my < ry + 18;
			if (hov) g.fill(x + 1, ry, x + w - 1, ry + 18, 0x30FFFFFF);
			g.item(it.stack(), x + 2, ry + 1);
			g.text(mc.font, mc.font.plainSubstrByWidth(it.name.getString(), w - 30).equals(it.name.getString()) ? it.name
					: Component.literal(mc.font.plainSubstrByWidth(it.name.getString(), w - 30)), x + 21, ry + 5, 0xFFFFFFFF, true);
			HITS.add(new Hit(x, ry, w, 18, it.id, false));
			ry += 18;
		}
	}

	/** Alle Zutaten aller Ziele zusammengefasst (jede Zutat nur einmal, Mengen addiert). */
	static java.util.LinkedHashMap<String, Integer> totalNeeds(List<String> targets) {
		java.util.LinkedHashMap<String, Integer> m = new java.util.LinkedHashMap<>();
		for (String id : targets) {
			WikiData.Detail d = WikiData.detail(id);
			if (d == null || d.recipes.isEmpty()) continue;
			WikiData.Recipe r = d.recipes.get(0);
			for (int k = 0; k < r.needIds.size(); k++) {
				String need = r.needIds.get(k);
				if (targets.contains(need)) continue;      // Zwischenstufe, die selbst im Plan steht
				m.merge(need, r.needQty.get(k), Integer::sum);
			}
		}
		return m;
	}

	private static void drawPanel(Minecraft mc, GuiGraphicsExtractor g, int invRight, int invTop, int mx, int my) {
		List<String> targets = BlazeConfig.get().craftTargets;
		if (targets.isEmpty()) return;
		var needs = totalNeeds(targets);
		int w = 170;
		int h = 18 + targets.size() * 19 + 14 + needs.size() * 13 + 4;
		// kleiner zeichnen und immer komplett im Bildschirm halten
		int sw = g.guiWidth(), sh = g.guiHeight();
		float sc = Math.min(0.8f, (sh - 8f) / h);
		int pw = Math.round(w * sc), phh = Math.round(h * sc);
		int x = invRight;
		if (x + pw > sw - 2) {
			AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) mc.gui.screen();
			x = Math.max(2, acc.blazetracker$getLeftPos() - pw - 6);
		}
		int y = Math.max(2, Math.min(invTop, sh - phh - 2));
		float fx = x, fy = y;
		java.util.function.IntUnaryOperator sx = lx -> Math.round(fx + lx * sc), sy = ly -> Math.round(fy + ly * sc);
		int lmx = Math.round((mx - fx) / sc), lmy = Math.round((my - fy) / sc);

		g.pose().pushMatrix();
		g.pose().translate(fx, fy);
		g.pose().scale(sc, sc);
		g.fill(0, 0, w, h, 0xE0101216);
		g.outline(0, 0, w, h, 0xFF3A404C);
		g.text(mc.font, "Crafting-Planer", 5, 5, 0xFFFFAA00, true);
		// ✕ oben rechts: Planer leeren
		boolean hovAll = lmx >= w - 13 && lmx < w - 2 && lmy >= 2 && lmy < 14;
		g.text(mc.font, "✕", w - 11, 5, hovAll ? 0xFFFF5555 : 0xFFDDDDDD, true);
		HITS.add(new Hit(sx.applyAsInt(w - 13), sy.applyAsInt(2), Math.round(12 * sc), Math.round(12 * sc), "*", true));

		int ry = 18;
		// Ziele
		for (String id : targets) {
			WikiData.WikiItem item = WikiData.item(id);
			if (item == null) { ry += 19; continue; }
			g.item(item.stack(), 3, ry);
			String nm = mc.font.plainSubstrByWidth(item.name.getString(), w - 40);
			g.text(mc.font, nm.equals(item.name.getString()) ? item.name : Component.literal(nm), 22, ry + 4, 0xFFFFFFFF, true);
			int rx = w - 13;
			boolean hovX = lmx >= rx && lmx < rx + 10 && lmy >= ry + 2 && lmy < ry + 14;
			g.text(mc.font, "−", rx + 2, ry + 4, hovX ? 0xFFFF5555 : 0xFF9AA0AC, false);
			HITS.add(new Hit(sx.applyAsInt(rx), sy.applyAsInt(ry + 2), Math.round(10 * sc), Math.round(12 * sc), id, true));
			ry += 19;
		}
		// Gesamt: jede Zutat nur einmal, dein Bestand wird nur einmal angerechnet
		g.fill(4, ry + 1, w - 4, ry + 2, 0x40FFFFFF);
		g.text(mc.font, "Du brauchst insgesamt", 5, ry + 4, 0xFF9AA0AC, false);
		ry += 14;
		for (var en : needs.entrySet()) {
			WikiData.WikiItem need = WikiData.item(en.getKey());
			int needQ = en.getValue(), haveQ = have(mc, need);
			boolean ok = haveQ >= needQ;
			g.pose().pushMatrix();
			g.pose().translate(8, ry - 1);
			g.pose().scale(0.75f, 0.75f);
			if (need != null) g.item(need.stack(), 0, 0);
			g.pose().popMatrix();
			String cnt = Fmt.num(Math.min(haveQ, 999_999)) + "/" + Fmt.num(needQ);
			g.text(mc.font, cnt, 23, ry + 2, ok ? 0xFF55FF55 : (haveQ > 0 ? 0xFFFFFF55 : 0xFFFF5555), true);
			Component nm = need != null ? need.name : Component.literal(en.getKey());
			int nx = 27 + mc.font.width(cnt);
			String plain = mc.font.plainSubstrByWidth(nm.getString(), w - 4 - nx);
			g.text(mc.font, plain.equals(nm.getString()) ? nm : Component.literal(plain), nx, ry + 2, 0xFFFFFFFF, true);
			ry += 13;
		}
		g.pose().popMatrix();
	}
}
