package de.blazetracker;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * „Besuchte Spots ausblenden“ (bis 3.1 „Leere Spots ausblenden“), ohne Minecraft testbar.
 * <ul>
 *   <li>Näher als der Radius an einem Spot → der Spot ist für die eingestellte Zeit weg.</li>
 *   <li>„Gilt für: Alle Spots“ – egal ob dort eine Kiste steht; „Nur ohne Kiste“ – wie in 3.1 nur leere Spots
 *       (wird die Kiste beim Danebenstehen leer geräumt, verschwindet er in dem Moment).</li>
 *   <li>„Nur in der Warzone“: außerhalb wird nichts neu ausgeblendet.</li>
 *   <li>Nach Ablauf der Zeit ist der Spot wieder da, auch wenn man noch daneben steht. Erneut ausgeblendet wird er
 *       erst, wenn man den Umkreis verlässt und wieder hineinkommt.</li>
 *   <li>Spawnt eine neue Kiste am Spot, ist er sofort wieder da.</li>
 * </ul>
 * @param <K> Waypoint (Vergleich über Identität)
 */
public final class WaypointHide<K> {
	/** Einstellungen für einen Durchlauf. */
	public record Settings(boolean enabled, double radius, int seconds, boolean allSpots, boolean areaOk) {}

	private final Map<K, Long> hiddenUntil = new IdentityHashMap<>();
	/** Bei diesem Besuch schon ausgeblendet. */
	private final Set<K> triggered = Collections.newSetFromMap(new IdentityHashMap<>());

	public void clear() {
		hiddenUntil.clear();
		triggered.clear();
	}

	public boolean isEmpty() {
		return hiddenUntil.isEmpty() && triggered.isEmpty();
	}

	/** Abgelaufene Ausblendungen entfernen. */
	public void expire(long now) {
		if (!hiddenUntil.isEmpty()) hiddenUntil.values().removeIf(t -> t <= now);
	}

	/**
	 * Einen Spot prüfen.
	 * @param distance Entfernung in Blöcken, negativ = unbekannt
	 * @param chest 1 = Kiste da, 0 = keine Kiste, -1 = Chunk nicht geladen
	 * @param visible Waypoint ist eingeschaltet
	 * @return true, wenn der Spot gerade eben ausgeblendet wurde (dann springt die Route weiter)
	 */
	public boolean update(K p, double distance, int chest, boolean visible, Settings s, long now) {
		if (!s.enabled()) return false;
		if (distance < 0 || distance >= s.radius()) {
			triggered.remove(p);            // Umkreis verlassen: beim nächsten Hineinkommen wieder ausblenden
			return false;
		}
		if (!s.allSpots()) {
			// 3.1: nur leere Spots. Steht eine Kiste da, ist er sichtbar und wird erst beim Leerräumen ausgeblendet.
			if (chest == 1) {
				hiddenUntil.remove(p);
				triggered.remove(p);
				return false;
			}
			if (chest != 0) return false;
		}
		if (!visible || !s.areaOk() || !triggered.add(p)) return false;
		hiddenUntil.put(p, now + s.seconds() * 1000L);
		return true;
	}

	/**
	 * Am Spot ist gerade eine Kiste aufgetaucht.
	 * @param newChest der Spot war vorher geladen und leer (echte neue Kiste, nicht nur erstmals gesehen)
	 */
	public void chestAppeared(K p, boolean newChest, boolean allSpots) {
		if (allSpots) {
			// Neue Kiste → sofort wieder zeigen; bei diesem Besuch nicht erneut ausblenden
			if (newChest) hiddenUntil.remove(p);
		} else {
			hiddenUntil.remove(p);
			triggered.remove(p);
		}
	}

	/** Restzeit in Sekunden (aufgerundet), 0 = sichtbar. */
	public int secondsLeft(K p, long now) {
		if (hiddenUntil.isEmpty()) return 0;
		Long t = hiddenUntil.get(p);
		long left = t == null ? 0 : t - now;
		return left <= 0 ? 0 : (int) ((left + 999) / 1000);
	}

	public boolean hidden(K p, long now) {
		return secondsLeft(p, now) > 0;
	}

	/** „0:42“ */
	public static String clock(int seconds) {
		int s = Math.max(0, seconds);
		return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
	}
}
