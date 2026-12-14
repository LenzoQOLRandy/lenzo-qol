package de.blazetracker;

import java.text.NumberFormat;
import java.util.Locale;

public final class Fmt {
	private static final NumberFormat NF = NumberFormat.getIntegerInstance(Locale.GERMANY);

	private Fmt() {}

	public static String num(long v) {
		return NF.format(v);
	}

	/** Zahl mit deutschem Komma, höchstens {@code maxDec} Nachkommastellen, ohne Nullen am Ende (35,4 · 80 · 2,42). */
	public static String dec(double v, int maxDec) {
		java.math.BigDecimal b = java.math.BigDecimal.valueOf(v).setScale(maxDec, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
		if (b.scale() < 0) b = b.setScale(0);
		String s = b.toPlainString();
		int dot = s.indexOf('.');
		String ip = dot < 0 ? s : s.substring(0, dot);
		boolean neg = ip.startsWith("-");
		long iv = Math.abs(Long.parseLong(ip.isEmpty() || ip.equals("-") ? "0" : ip));
		return (neg ? "-" : "") + NF.format(iv) + (dot < 0 ? "" : "," + s.substring(dot + 1));
	}

	/** Prozent im deutschen Format: „35,4 %“. */
	public static String pct(double v) {
		return dec(v, 1) + " %";
	}

	/** Zeit als „1:42“ (bzw. „1:02:05“ ab einer Stunde). */
	public static String clock(long ms) {
		long s = Math.max(0, ms) / 1000;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	/** Längere Dauer als „1 h 05 min“ bzw. „39 min“ (unter einer Minute „< 1 min“). */
	public static String hm(long ms) {
		long m = Math.max(0, ms) / 60_000;
		if (m < 1) return "< 1 min";
		if (m < 60) return m + " min";
		if (m >= 100 * 60) return (m / 60) + " h";
		return String.format("%d h %02d min", m / 60, m % 60);
	}

	public static String duration(long ms) {
		long s = ms / 1000;
		return String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
	}
}
