package de.blazetracker.anim;

import java.util.Random;

/**
 * 3.3: Fester Vorrat von höchstens {@link #MAX} fliegenden Items für die Buch-Animation – ohne Objekte pro Bild
 * (nur float-Felder) und ohne Minecraft-Klassen (Selbsttest). Einheiten: Pixel der GUI und Sekunden,
 * Ursprung = Mitte des Buchs.
 */
public final class Particles {
	public static final int MAX = 64;
	/** Arten: Goldbarren, Goldblock, Diamantblock, Smaragdblock. */
	public static final int KINDS = 4;
	public static final float GRAVITY = 420f;
	/** Mindest-/Höchst-Lebensdauer in Sekunden. */
	public static final float LIFE_MIN = 1.1f, LIFE_MAX = 1.8f;

	public final float[] x = new float[MAX], y = new float[MAX], vx = new float[MAX], vy = new float[MAX];
	public final float[] rot = new float[MAX], vrot = new float[MAX], scale = new float[MAX];
	public final float[] age = new float[MAX], life = new float[MAX];
	public final int[] kind = new int[MAX];
	public final boolean[] alive = new boolean[MAX];
	private final Random rnd;

	public Particles(long seed) {
		rnd = new Random(seed);
	}

	/** Alle weg (neue Animation). */
	public void clear() {
		java.util.Arrays.fill(alive, false);
	}

	/**
	 * {@code n} Items aus der Buchmitte herausschießen, fächerförmig nach oben. {@code speed} skaliert mit der
	 * eingestellten Größe. Ist der Vorrat voll, werden keine weiteren erzeugt.
	 * @return wirklich erzeugt
	 */
	public int burst(int n, float speed) {
		int made = 0;
		for (int i = 0; i < MAX && made < n; i++) {
			if (alive[i]) continue;
			double ang = Math.toRadians(-90 + (rnd.nextDouble() * 2 - 1) * 60);   // nach oben, ±60°
			double v = speed * (230 + rnd.nextDouble() * 170);
			x[i] = (float) ((rnd.nextDouble() * 2 - 1) * 10 * speed);
			y[i] = -4 * speed;
			vx[i] = (float) (Math.cos(ang) * v);
			vy[i] = (float) (Math.sin(ang) * v);
			rot[i] = (float) (rnd.nextDouble() * Math.PI * 2);
			vrot[i] = (float) ((rnd.nextDouble() * 2 - 1) * 9);
			scale[i] = (float) (0.8 + rnd.nextDouble() * 0.7);
			age[i] = 0;
			life[i] = LIFE_MIN + rnd.nextFloat() * (LIFE_MAX - LIFE_MIN);
			// Barren am häufigsten, Smaragd am seltensten
			double k = rnd.nextDouble();
			kind[i] = k < 0.40 ? 0 : k < 0.65 ? 1 : k < 0.87 ? 2 : 3;
			alive[i] = true;
			made++;
		}
		return made;
	}

	/** Weiterrechnen um {@code dt} Sekunden (auf 0,05 s begrenzt, damit ein Ruckler nichts wegschleudert). */
	public void step(float dt, float gravityScale) {
		if (dt <= 0) return;
		dt = Math.min(dt, 0.05f);
		for (int i = 0; i < MAX; i++) {
			if (!alive[i]) continue;
			age[i] += dt;
			if (age[i] >= life[i]) {
				alive[i] = false;
				continue;
			}
			vy[i] += GRAVITY * gravityScale * dt;
			vx[i] *= (float) Math.pow(0.6, dt);   // etwas Luftwiderstand
			x[i] += vx[i] * dt;
			y[i] += vy[i] * dt;
			rot[i] += vrot[i] * dt;
		}
	}

	/** Sichtbarkeit: kurz einblenden, im letzten Drittel ausblenden. */
	public float alpha(int i) {
		float a = age[i] / life[i];
		if (a < 0.08f) return a / 0.08f;
		if (a > 0.66f) return Math.max(0, (1 - a) / 0.34f);
		return 1;
	}

	public int aliveCount() {
		int c = 0;
		for (boolean b : alive) if (b) c++;
		return c;
	}
}
