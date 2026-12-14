package de.blazetracker.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.blazetracker.Areas;
import de.blazetracker.BlazeConfig;
import de.blazetracker.BlazeTrackerClient;
import de.blazetracker.HudBox;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Anzeigen direkt im Chat (T, /) und im Esc-Menü bearbeiten: Hover = türkiser Rahmen + rotes ✕,
 * Ziehen = verschieben (mit Einrasten), Mausrad = Größe, ✕ = im aktuellen Bereich ausblenden (Strg+Z = rückgängig),
 * Rechtsklick = Einstellungsseite der Anzeige. Klicks werden nur über einer Anzeige abgefangen.
 */
public final class HudInScreens {
	private static final int CYAN = 0xFF3FE0FF;
	private static final int RED = 0xFFE5484D;
	private static final long UNDO_MS = 5000;

	private static final List<HudBox> VISIBLE = new ArrayList<>();
	private static final HudDragController CTRL = new HudDragController(() -> VISIBLE);

	private static String undoKey;
	private static Areas.Area undoArea;
	private static Boolean undoPrev;
	private static long undoUntil;

	private HudInScreens() {}

	private static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		return BlazeConfig.get().hudEditInScreens && mc.player != null && !mc.gui.hud.isHidden();
	}

	/** Sichtbare Anzeigen neu sammeln (ohne neue Liste pro Bild). */
	private static void refresh() {
		VISIBLE.clear();
		for (HudBox b : BlazeTrackerClient.HUD_BOXES) if (b.visible()) VISIBLE.add(b);
	}

	public static void register(Minecraft mc, Screen screen) {
		if (!(screen instanceof ChatScreen) && !(screen instanceof PauseScreen)) return;
		boolean pause = screen instanceof PauseScreen;

		ScreenMouseEvents.allowMouseClick(screen).register((s, ev) -> !click(mc, s, ev));
		ScreenMouseEvents.allowMouseDrag(screen).register((s, ev, dx, dy) ->
				!(CTRL.isDragging() && CTRL.drag(mc, ev.x(), ev.y(), s.width, s.height, ev.hasShiftDown())));
		ScreenMouseEvents.allowMouseRelease(screen).register((s, ev) -> !CTRL.release());
		ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> {
			if (!active() || overWidget(s, mx, my)) return true;
			refresh();
			return !CTRL.scroll(CTRL.boxAt(mc, mx, my, s.width, s.height), sy);
		});
		ScreenKeyboardEvents.allowKeyPress(screen).register((s, ev) -> {
			if (ev.key() == InputConstants.KEY_Z && (ev.hasControlDown() || ev.hasControlDownWithQuirk()) && undo(mc)) return false;
			return true;
		});
		ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(mc, s, g, mx, my, pause));
		ScreenEvents.remove(screen).register(s -> CTRL.release());
	}

	/** Liegt ein Knopf/Eingabefeld des Screens unter der Maus? Die haben Vorrang. */
	private static boolean overWidget(Screen s, double mx, double my) {
		for (GuiEventListener c : s.children()) if (c.isMouseOver(mx, my)) return true;
		return false;
	}

	private static int[] closeRect(int[] b) {
		return new int[]{b[0] + b[2] - 9, b[1] + 1, 8, 8};
	}

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] - 1 && mx < r[0] + r[2] + 1 && my >= r[1] - 1 && my < r[1] + r[3] + 1;
	}

	/** true = Klick gehört der Anzeige (Screen bekommt ihn nicht). */
	private static boolean click(Minecraft mc, Screen s, MouseButtonEvent ev) {
		if (!active() || overWidget(s, ev.x(), ev.y())) return false;
		refresh();
		HudBox box = CTRL.boxAt(mc, ev.x(), ev.y(), s.width, s.height);
		if (box == null) return false;
		int[] b = box.bounds(mc, s.width, s.height);
		if (ev.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (in(closeRect(b), ev.x(), ev.y())) {
				hide(mc, box);
				return true;
			}
			CTRL.start(mc, box, ev.x(), ev.y(), s.width, s.height);
			return true;
		}
		if (ev.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			SettingsScreen.openFor(box.key(), s instanceof PauseScreen ? s : null);
			return true;
		}
		return false;
	}

	private static void hide(Minecraft mc, HudBox box) {
		Areas.Area area = Areas.current();
		var m = BlazeConfig.get().areaVisible.get(area.name());
		undoPrev = m == null ? null : m.get(box.key());
		undoKey = box.key();
		undoArea = area;
		undoUntil = System.currentTimeMillis() + UNDO_MS;
		Areas.set(area, box.key(), false);
		if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Anzeige ausgeblendet – Wiederherstellen im Menü (K) › HUD")
				.withStyle(ChatFormatting.YELLOW));
	}

	private static boolean undo(Minecraft mc) {
		if (undoKey == null || System.currentTimeMillis() > undoUntil) return false;
		var m = BlazeConfig.get().areaVisible.computeIfAbsent(undoArea.name(), k -> new java.util.HashMap<>());
		if (undoPrev == null) m.remove(undoKey);
		else m.put(undoKey, undoPrev);
		BlazeConfig.get().save();
		undoKey = null;
		if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Anzeige wieder eingeblendet").withStyle(ChatFormatting.GREEN));
		return true;
	}

	private static void draw(Minecraft mc, Screen s, GuiGraphicsExtractor g, int mx, int my, boolean pause) {
		if (!active()) return;
		refresh();
		if (VISIBLE.isEmpty()) return;
		// Im Esc-Menü liegt die Unschärfe über dem HUD → Anzeigen scharf darüber zeichnen
		if (pause) for (HudBox box : VISIBLE) box.draw(g, mc, false);
		CTRL.drawGuides(g, s.width, s.height, 0xA03FE0FF);
		HudBox hover = CTRL.isDragging() ? CTRL.dragging() : (overWidget(s, mx, my) ? null : CTRL.boxAt(mc, mx, my, s.width, s.height));
		if (hover == null) return;
		int[] b = hover.bounds(mc, s.width, s.height);
		g.outline(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, CYAN);
		if (CTRL.isDragging()) return;
		int[] c = closeRect(b);
		boolean hot = in(c, mx, my);
		g.fill(c[0], c[1], c[0] + c[2], c[1] + c[3], hot ? 0xFFFF6B6F : RED);
		// ✕ aus zwei Diagonalen (passt immer in 8×8, unabhängig von der Schrift)
		for (int i = 1; i < 7; i++) {
			g.fill(c[0] + i, c[1] + i, c[0] + i + 1, c[1] + i + 1, 0xFFFFFFFF);
			g.fill(c[0] + 7 - i, c[1] + i, c[0] + 8 - i, c[1] + i + 1, 0xFFFFFFFF);
		}
		if (hot) g.setComponentTooltipForNextFrame(mc.font, List.of(Component.literal("Im Bereich „" + Areas.current().label + "“ ausblenden")), mx, my);
		// kleines Namensschild über der Anzeige (Rechtsklick = Einstellungen)
		String label = hover.name() + " · " + Math.round(hover.scale() * 100) + " %";
		int ly = b[1] >= 11 ? b[1] - 10 : b[1] + b[3] + 2;
		int lw = mc.font.width(label);
		g.fill(b[0] - 1, ly - 1, b[0] + lw + 2, ly + 9, 0xC00F1419);
		g.text(mc.font, label, b[0] + 1, ly, CYAN, false);
	}
}
