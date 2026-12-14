package de.blazetracker.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Eintrag in der Seitenleiste: Icon + Text, gewählter Eintrag mit Akzent-Balken. */
public class NavButton extends FlatButton {
	private final ItemStack icon;
	private final String text;
	private final BooleanSupplier sel;

	public NavButton(int x, int y, int w, int h, String text, ItemStack icon, BooleanSupplier selected, Consumer<FlatButton> action) {
		super(x, y, w, h, () -> Component.literal(text), action);
		this.icon = icon;
		this.text = text;
		this.sel = selected;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		boolean s = sel.getAsBoolean();
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		if (s) {
			UiDraw.round(g, x, y, w, h, 0x26FFFFFF);
			g.fill(x, y + 3, x + 2, y + h - 3, UiDraw.accent());
		} else if (isHoveredOrFocused()) {
			UiDraw.round(g, x, y, w, h, 0x12FFFFFF);
		}
		g.item(icon, x + 6, y + (h - 16) / 2);
		var font = Minecraft.getInstance().font;
		g.text(font, text, x + 27, y + (h - 8) / 2, s ? UiDraw.TEXT : UiDraw.TEXT_DIM, false);
	}
}
