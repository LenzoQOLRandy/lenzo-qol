package de.blazetracker.discord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 3.3: Einstellungen der Discord-Booster-Meldung. Liegen <b>nicht</b> in {@code blazetracker.json}, sondern in
 * {@code config/lenzoqol/discord.json}: So landet die Webhook-URL (wie ein Passwort) nie in Profilen,
 * Waypoint-Paketen, Exporten oder Config-Sicherungen, die man weitergibt.
 */
public final class DiscordSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Modul an (geht nur mit gültiger URL). */
	public boolean enabled = false;
	/** Webhook-URL (geheim). */
	public String webhookUrl = "";
	/** Discord meldete 401/404: Webhook ungültig oder gelöscht → pausiert, bis eine neue URL eingefügt wird. */
	public boolean invalid = false;
	/** @everyone pingen. */
	public boolean ping = true;
	/** Wer den Booster aktiviert hat, mitsenden. */
	public boolean sendPlayer = true;
	/** Booster-Arten an/aus (Schlüssel = {@link BoosterAlert.Kind#name()}). */
	public Map<String, Boolean> kinds = new LinkedHashMap<>();
	/** Mindestabstand je Booster-Art in Minuten (0–30). */
	public int cooldownMinutes = 2;

	public boolean kindOn(BoosterAlert.Kind k) {
		Boolean b = kinds == null ? null : kinds.get(k.name());
		return b == null ? k.defaultOn() : b;
	}

	public void setKind(BoosterAlert.Kind k, boolean on) {
		if (kinds == null) kinds = new LinkedHashMap<>();
		kinds.put(k.name(), on);
	}

	/** Neue URL eingefügt: Pausierung aufheben; ohne gültige URL ist das Modul aus. */
	public void setUrl(String raw) {
		String before = webhookUrl;
		webhookUrl = raw == null ? "" : raw.strip();
		if (!webhookUrl.equals(before)) invalid = false;
		if (BoosterAlert.normalizeUrl(webhookUrl) == null) enabled = false;
	}

	void sanitize() {
		if (webhookUrl == null) webhookUrl = "";
		if (kinds == null) kinds = new LinkedHashMap<>();
		kinds.values().removeIf(java.util.Objects::isNull);
		cooldownMinutes = Math.clamp(cooldownMinutes, 0, 30);
		if (BoosterAlert.normalizeUrl(webhookUrl) == null) enabled = false;
	}

	// ------------------------------------------------------------------ Datei

	public static DiscordSettings load(Path file) {
		DiscordSettings s = null;
		if (file != null && Files.exists(file)) {
			try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				s = GSON.fromJson(r, DiscordSettings.class);
			} catch (Exception e) {
				// nicht lesbar: mit Standardwerten weiter (keine URL im Log)
				s = null;
			}
		}
		if (s == null) s = new DiscordSettings();
		s.sanitize();
		return s;
	}

	/** Speichert atomar; die Datei ist (wo möglich) nur für den eigenen Benutzer lesbar. */
	public void save(Path file) throws IOException {
		sanitize();
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(this), StandardCharsets.UTF_8);
		try {
			Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
		} catch (UnsupportedOperationException | IOException ignored) {
			// Windows: keine POSIX-Rechte
		}
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
