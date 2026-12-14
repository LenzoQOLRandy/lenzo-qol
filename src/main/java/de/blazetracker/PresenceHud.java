package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Zweites Chatfenster: Gegner/Teammates online gekommen bzw. offline gegangen. */
public final class PresenceHud extends HudBox {
	public static final PresenceHud INSTANCE = new PresenceHud();

	private PresenceHud() {}

	@Override
	public String name() {
		return "Meldungen";
	}

	@Override
	public String key() {
		return "presence";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().presenceHud;
	}

	/** Nur zeigen, wenn es Meldungen gibt (im Bearbeiten-Modus immer). */
	@Override
	public boolean visible() {
		return enabled() && !PresenceFeed.entries().isEmpty();
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg("Meldungen", Role.LABEL)));
		var es = PresenceFeed.entries();
		if (es.isEmpty()) {
			l.add(List.of(new Seg("Noch nichts – hier erscheinen Gegner/Teammates", Role.MUTED)));
			return l;
		}
		for (var e : es) {
			List<Seg> line = new ArrayList<>();
			line.add(new Seg(e.time() + " ", Role.MUTED));
			line.add(new Seg(e.enemy() ? "⚔ " : "🛡 ", Role.MUTED, e.color()));
			line.add(new Seg(e.name(), Role.VALUE, e.color()));
			line.add(new Seg(e.online() ? " ist online gekommen" : " ist offline gegangen", e.online() ? Role.SUCCESS : Role.MUTED));
			l.add(line);
		}
		return l;
	}
}
