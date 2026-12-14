package de.blazetracker.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.blazetracker.BlazeConfig;
import de.blazetracker.BlazeTrackerClient;
import de.blazetracker.HudBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import de.blazetracker.ui.FlatButton;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Bearbeiten-Modus: Anzeigen mit der Maus ziehen, mit dem Mausrad (oder +/-) skalieren.
 * Pfeiltasten verschieben die ausgewählte Anzeige pixelgenau.
 */
public class HudEditScreen extends Screen {
	private static final float SCALE_STEP = HudDragController.SCALE_STEP;
	private static final String HELP = "Ziehen = verschieben (Shift = frei) · Mausrad / +/- = Größe · Pfeiltasten = fein";
	private static final String HELP_SHORT = "Ziehen · Shift = frei · Mausrad = Größe";

	private final Screen parent;
	private HudBox selected;
	private final HudDragController drag = new HudDragController(this::boxes);

	public HudEditScreen(Screen parent) {
		super(Component.literal("HUD bearbeiten"));
		this.parent = parent;
	}

	private List<HudBox> boxes() {
		return BlazeTrackerClient.ALL_BOXES.stream().filter(HudBox::enabled).toList();
	}

	@Override
	protected void init() {
		if (selected == null && !boxes().isEmpty()) selected = boxes().getFirst();
		int cx = this.width / 2;
		int y = this.height - 28;
		addRenderableWidget(new FlatButton(cx - 154, y, 20, 18, "−", b -> { if (selected != null) selected.changeScale(-SCALE_STEP); }));
		addRenderableWidget(new FlatButton(cx - 130, y, 20, 18, "+", b -> { if (selected != null) selected.changeScale(SCALE_STEP); }));
		addRenderableWidget(new FlatButton(cx - 104, y, 100, 18, "Zurücksetzen", b -> {
			for (HudBox box : BlazeTrackerClient.ALL_BOXES) box.resetPos();
			BlazeConfig.get().save();
		}));
		addRenderableWidget(new FlatButton(cx + 4, y, 150, 18, "Fertig", b -> onClose()));
	}

	private HudBox boxAt(double mx, double my) {
		return drag.boxAt(this.minecraft, mx, my, this.width, this.height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			HudBox box = boxAt(event.x(), event.y());
			if (box != null) {
				selected = box;
				drag.start(this.minecraft, box, event.x(), event.y(), this.width, this.height);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		// Einrasten an Rand, Mitte und anderen Anzeigen; Shift = frei
		if (drag.drag(this.minecraft, event.x(), event.y(), this.width, this.height, event.hasShiftDown())) return true;
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (drag.release()) {
			BlazeConfig.get().save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		HudBox box = boxAt(mx, my);
		if (box == null) box = selected;
		if (box != null && scrollY != 0) {
			selected = box;
			box.changeScale(scrollY > 0 ? SCALE_STEP : -SCALE_STEP);
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (selected != null) {
			int[] b = selected.bounds(this.minecraft, this.width, this.height);
			int step = event.hasShiftDown() ? 10 : 1;
			int nx = b[0], ny = b[1];
			if (event.isLeft()) nx -= step;
			else if (event.isRight()) nx += step;
			else if (event.isUp()) ny -= step;
			else if (event.isDown()) ny += step;
			else if (event.key() == InputConstants.KEY_EQUALS || event.key() == InputConstants.KEY_ADD) {
				selected.changeScale(SCALE_STEP); return true;
			} else if (event.key() == InputConstants.KEY_MINUS) {
				selected.changeScale(-SCALE_STEP); return true;
			}
			if (nx != b[0] || ny != b[1]) {
				selected.setPixelPos(this.minecraft, nx, ny, this.width, this.height);
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, this.width, this.height, 0x40000000); // leicht abdunkeln statt Blur
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);

		// Umriss des Inventars als Orientierung (176 × 166, mittig)
		int ix = (this.width - 176) / 2, iy = (this.height - 166) / 2;
		g.fill(ix, iy, ix + 176, iy + 166, 0x30FFFFFF);
		g.outline(ix, iy, 176, 166, 0x80FFFFFF);
		g.centeredText(this.font, Component.literal("§7Inventar"), this.width / 2, iy + 4, 0xFFFFFFFF);

		drag.drawGuides(g, this.width, this.height, 0xA03FE0FF);
		HudBox hover = drag.isDragging() ? drag.dragging() : boxAt(mouseX, mouseY);
		for (HudBox box : boxes()) {
			box.draw(g, this.minecraft, true);
			int[] b = box.bounds(this.minecraft, this.width, this.height);
			int color = box == hover ? 0xFFFFFFFF : box == selected ? UiDraw.accent() : 0xFF777777;
			g.outline(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, color);
		}

		int hw = Math.min(this.width - 8, Math.max(340, this.font.width(HELP) + 16)) / 2;
		UiDraw.round(g, this.width / 2 - hw, 4, hw * 2, 30, UiDraw.argb(0x16181D, 85));
		g.fill(this.width / 2 - hw, 33, this.width / 2 + hw, 34, UiDraw.accent());
		g.centeredText(this.font, Component.literal("Anzeigen bearbeiten"), this.width / 2, 9, UiDraw.accent());
		String help = this.font.width(HELP) <= hw * 2 - 8 ? HELP : HELP_SHORT;
		g.centeredText(this.font, Component.literal(help), this.width / 2, 22, 0xFFDDDDDD);
		if (boxes().isEmpty()) {
			g.centeredText(this.font, Component.literal("§cAlle Anzeigen sind ausgeblendet (Einstellungen: Taste K)"),
					this.width / 2, this.height / 2, 0xFFFFFFFF);
		} else if (selected != null) {
			g.centeredText(this.font, Component.literal(selected.name() + " – Größe: " + Math.round(selected.scale() * 100) + "%"),
					this.width / 2, this.height - 40, 0xFFFFFFFF);
		}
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
