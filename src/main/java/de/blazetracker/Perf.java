package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

/** Leistungsmodus: weniger Updates, keine Partikel, einfachere Leucht-Linien. */
public final class Perf {
	private Perf() {}

	public static boolean low() {
		return BlazeConfig.get().performanceMode;
	}

	/** Update-Intervall in Ticks; im Leistungsmodus doppelt so lang. */
	public static int interval(int ticks) {
		return low() ? ticks * 2 : ticks;
	}

	/** Partikel erlaubt? (Leistungsmodus aus und Spiel-Einstellung nicht „Minimal“) */
	public static boolean particles() {
		if (low()) return false;
		return Minecraft.getInstance().options.particles().get() != ParticleStatus.MINIMAL;
	}

	/** Transparente Glow-Ebene unter Leucht-Linien zeichnen? */
	public static boolean glow() {
		return !low();
	}
}
