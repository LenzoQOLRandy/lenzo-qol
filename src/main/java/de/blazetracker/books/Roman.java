package de.blazetracker.books;

import java.util.Locale;

/** Römische Zahlen für Verzauberungs-Stufen. I–X als römische Zahl, alles darüber als Ziffern. */
public final class Roman {
    private static final String[] SMALL = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private Roman() {
    }

    /** Anzeige einer Stufe: 1–10 römisch, sonst arabisch (auch 0 und negative Werte). */
    public static String level(int level) {
        return level >= 1 && level <= 10 ? SMALL[level] : Integer.toString(level);
    }

    /** Römische Schreibweise für 1–3999. */
    public static String toRoman(int n) {
        if (n < 1 || n > 3999) throw new IllegalArgumentException("Außerhalb 1–3999: " + n);
        if (n <= 10) return SMALL[n];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < VALUES.length; i++) {
            while (n >= VALUES[i]) {
                sb.append(SYMBOLS[i]);
                n -= VALUES[i];
            }
        }
        return sb.toString();
    }

    /**
     * Liest eine Stufe: römisch (auch klein geschrieben) oder Ziffern. Gibt -1 zurück, wenn es keine
     * gültige Zahl ist. Nur kanonische Schreibweisen zählen („IIII“ ist keine Stufe).
     */
    public static int parse(String s) {
        if (s == null) return -1;
        String t = s.strip();
        if (t.isEmpty() || t.length() > 15) return -1;
        boolean digits = true;
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) < '0' || t.charAt(i) > '9') {
                digits = false;
                break;
            }
        }
        if (digits) {
            if (t.length() > 6) return -1;
            return Integer.parseInt(t);
        }
        String u = t.toUpperCase(Locale.ROOT);
        int total = 0;
        int i = 0;
        for (int k = 0; k < VALUES.length && i < u.length(); k++) {
            while (u.startsWith(SYMBOLS[k], i)) {
                total += VALUES[k];
                i += SYMBOLS[k].length();
            }
        }
        if (i != u.length() || total < 1 || total > 3999) return -1;
        return toRoman(total).equals(u) ? total : -1;
    }
}
