package de.blazetracker.screen;

import de.blazetracker.BlazeConfig;
import de.blazetracker.Waypoints;
import de.blazetracker.ui.ColorSwatch;
import de.blazetracker.ui.FlatButton;
import de.blazetracker.ui.FlatToggle;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Einen Waypoint bearbeiten: Name (Namensschild), Schild an/aus, sichtbar, Farbe, löschen. */
public class WaypointEditScreen extends Screen {
	private static final int[] COLORS = {0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xAA55FF, 0xFF77CC, 0xAAAAAA};
	private static final int W = 240, H = 156;

	private final Screen parent;
	private final BlazeConfig.Waypoint wp;
	private EditBox name;
	private int x0, y0;

	public WaypointEditScreen(Screen parent, BlazeConfig.Waypoint wp) {
		super(Component.literal("Waypoint bearbeiten"));
		this.parent = parent;
		this.wp = wp;
	}

	@Override
	protected void init() {
		x0 = (this.width - W) / 2;
		y0 = (this.height - H) / 2;
		int x = x0 + 12, w = W - 24, y = y0 + 34;

		name = new EditBox(this.font, x + 5, y + 4, w - 10, 10, Component.literal("Name"));
		name.setBordered(false);
		name.setMaxLength(32);
		name.setValue(wp.name);
		name.setTextColor(UiDraw.TEXT);
		name.setResponder(v -> { wp.name = v.isBlank() ? "Kiste" : v; BlazeConfig.get().save(); });
		addRenderableWidget(name);
		setInitialFocus(name);
		y += 22;

		int hw = (w - 4) / 2;
		addRenderableWidget(new FlatToggle(x, y, hw, 16, "Namensschild", () -> wp.showLabel,
				b -> { wp.showLabel = !wp.showLabel; BlazeConfig.get().save(); }));
		addRenderableWidget(new FlatToggle(x + hw + 4, y, hw, 16, "Waypoint sichtbar", () -> wp.visible,
				b -> { wp.visible = !wp.visible; BlazeConfig.get().save(); }));
		y += 24;

		int size = 14, gap = (w - COLORS.length * size) / (COLORS.length - 1);
		for (int i = 0; i < COLORS.length; i++) {
			addRenderableWidget(new ColorSwatch(x + i * (size + gap), y + 10, size, COLORS[i], () -> wp.color,
					c -> { wp.color = c; BlazeConfig.get().save(); }));
		}
		y += 34;

		addRenderableWidget(new FlatButton(x, y, hw, 18, () -> Component.literal("Löschen").withStyle(st -> st.withColor(0xFF5555)), b -> {
			BlazeConfig.get().waypoints.remove(wp);
			BlazeConfig.get().save();
			onClose();
		}));
		addRenderableWidget(new FlatButton(x + hw + 4, y, hw, 18, "Fertig", b -> onClose()).primary());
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
		g.text(this.font, Component.literal("Waypoint bearbeiten").withStyle(st -> st.withBold(true)), x0 + 12, y0 + 10, UiDraw.TEXT, false);
		String info = wp.x + " " + wp.y + " " + wp.z + (Waypoints.hasChest(wp) ? "  ·  Kiste da ✔" : "");
		g.text(this.font, info, x0 + 12, y0 + 21, Waypoints.hasChest(wp) ? 0xFF55FF55 : UiDraw.TEXT_DIM, false);
		// Namensfeld
		int fx = x0 + 12, fy = y0 + 34, fw = W - 24;
		UiDraw.round(g, fx, fy, fw, 16, 0xFF0F1115);
		UiDraw.roundOutline(g, fx, fy, fw, 16, name != null && name.isFocused() ? UiDraw.accent() : 0xFF343A46);
		g.text(this.font, "Farbe", x0 + 12, y0 + 80, UiDraw.TEXT_DIM, false);
		super.extractRenderState(g, mouseX, mouseY, delta);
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
