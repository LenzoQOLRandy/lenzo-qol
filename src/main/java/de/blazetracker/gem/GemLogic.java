package de.blazetracker.gem;

/**
 * 3.5: Was nach einer Scoreboard-Lesung passiert – ohne Minecraft-Klassen (Selbsttest mit Test-Uhr):
 * Anstieg mit Animation, Abnahme ohne Regen, Anstiege innerhalb von 1 s zusammenfassen, Meilensteine
 * (25/50/75/90 %) und „Ziel erreicht“ je einmal pro Ziel.
 */
public final class GemLogic {
	/** Meilensteine in Prozent; der letzte ist „Ziel erreicht“. */
	public static final int[] MILESTONES = {25, 50, 75, 90, 100};
	public static final int GOAL_BIT = 1 << (MILESTONES.length - 1);
	/** Anstiege innerhalb dieser Zeit ergeben einen „+“-Text mit Summe. */
	public static final long MERGE_MS = 1000;

	public enum Result { NONE, FIRST, GAIN, LOSS }

	public final GemTracker tracker = new GemTracker();
	private long goal;
	private int doneMask;

	// ---- Ergebnis der letzten Lesung (gilt bis zur nächsten)
	private long gain;
	private boolean merged;
	private int milestone = -1;
	private boolean goalReached;

	// ---- „+X“-Text
	private long plusSum;
	private long plusFirstAt = -1, plusLastAt = -1;

	/** Ziel setzen (Menü, Laden): keine Animation; gefeierte Meilensteine gehören zum Ziel. */
	public void setGoal(long goal, int doneMask) {
		this.goal = Math.max(0, goal);
		this.doneMask = doneMask;
	}

	public long goal() {
		return goal;
	}

	/** Gefeierte Meilensteine (Bit i = {@link #MILESTONES}[i]); zum Speichern in der Config. */
	public int doneMask() {
		return doneMask;
	}

	/** Eine Lesung (siehe {@link GemTracker#update}). */
	public Result update(long now, long reading, Object ctx) {
		gain = 0;
		merged = false;
		milestone = -1;
		goalReached = false;
		GemTracker.Event e = tracker.update(now, reading, ctx);
		switch (e) {
			case NONE -> {
				return Result.NONE;
			}
			case FIRST -> {
				dropBelowGoal();
				return Result.FIRST;
			}
			case LOSS -> {
				dropBelowGoal();
				return Result.LOSS;
			}
			default -> { }
		}
		long from = tracker.from(), to = tracker.to();
		gain = to - from;
		// „+“-Text: innerhalb von 1 s nach dem letzten Anstieg zusammenfassen
		if (plusLastAt >= 0 && now - plusLastAt <= MERGE_MS) {
			plusSum += gain;
			merged = true;
		} else {
			plusSum = gain;
			plusFirstAt = now;
		}
		plusLastAt = now;
		if (goal > 0) {
			double a = (double) from / goal, b = (double) to / goal;
			for (int i = 0; i < MILESTONES.length; i++) {
				double m = MILESTONES[i] / 100.0;
				int bit = 1 << i;
				if (a < m && b >= m) {
					if ((doneMask & bit) == 0) milestone = MILESTONES[i];
					doneMask |= bit;
				}
			}
			if (milestone == 100) goalReached = true;
		}
		return Result.GAIN;
	}

	/** Unter 100 % gefallen: „Ziel erreicht“ darf beim nächsten Erreichen wieder feiern. */
	private void dropBelowGoal() {
		if (goal > 0 && tracker.value() >= 0 && tracker.value() < goal) doneMask &= ~GOAL_BIT;
	}

	/** Gewinn dieser Lesung (0 = kein Anstieg). */
	public long gain() {
		return gain;
	}

	/** Dieser Anstieg wurde in einen laufenden „+“-Text eingerechnet (kein neuer Ton). */
	public boolean merged() {
		return merged;
	}

	/** Neu überschrittener Meilenstein in Prozent (höchster, falls mehrere), sonst -1. 100 = Ziel erreicht. */
	public int milestone() {
		return milestone;
	}

	public boolean goalReached() {
		return goalReached;
	}

	/** Summe im „+“-Text. */
	public long plusSum() {
		return plusSum;
	}

	public long plusFirstAt() {
		return plusFirstAt;
	}

	public long plusLastAt() {
		return plusLastAt;
	}
}
