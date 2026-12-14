package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.List;

/** Box im Inventar: Gesamtwert aller Items aus der Preisliste. */
public final class InventoryValueBox extends HudBox {
	public static final InventoryValueBox INSTANCE = new InventoryValueBox();

	private InventoryValueBox() {}

	@Override
	public String name() {
		return "Inventarwert";
	}

	@Override
	public String key() {
		return "inventory";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().inventoryHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		long value = mc.player != null ? InvSnapshot.value() : 0;
		return List.of(
				List.of(new Seg("Inventarwert", Role.LABEL)),
				List.of(new Seg(Fmt.num(value), Role.VALUE), new Seg(" Gems", Role.MUTED)));
	}
}
