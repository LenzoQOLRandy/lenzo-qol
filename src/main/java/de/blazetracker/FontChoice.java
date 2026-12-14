package de.blazetracker;

import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Auswählbare Schriftarten für die Overlays. */
public enum FontChoice {
	MINECRAFT("Minecraft", null),
	MODERN("Modern", Identifier.fromNamespaceAndPath("blazetracker", "modern")),
	MONO("Mono", Identifier.fromNamespaceAndPath("blazetracker", "mono")),
	UNIFONT("Unifont", Identifier.withDefaultNamespace("uniform"));

	public final String label;
	public final FontDescription font;

	FontChoice(String label, Identifier id) {
		this.label = label;
		this.font = id == null ? null : new FontDescription.Resource(id);
	}

	public static FontChoice current() {
		return values()[BlazeConfig.get().style.font];
	}
}
