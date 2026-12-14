package de.blazetracker.books;

import java.util.function.ToIntFunction;

/** Wo die Buch-Stufe im 16×16-Slot steht und wie groß sie ist. Ohne Minecraft testbar. */
public final class SlotLayout {
    private SlotLayout() {
    }

    /** Kleines „+“ hinter der Zahl, wenn das Buch mehrere Verzauberungen hat. */
    public static final float PLUS_SCALE = 0.6F;
    /** Breite eines Slots in Pixeln. */
    public static final int SLOT = 16;
    /** Kleinste Schrift, damit die Zahl lesbar bleibt. */
    public static final float MIN_SCALE = 0.5F;

    /** Position relativ zur linken oberen Ecke des Slots und Skalierung. */
    public record Placement(float x, float y, float scale, float width) {
    }

    /** Breite von Zahl plus kleinem „+“ in Pixeln bei Größe 1. */
    public static float textWidth(String text, boolean several, ToIntFunction<String> width) {
        return width.applyAsInt(text) + (several ? (width.applyAsInt("+") - 1) * PLUS_SCALE : 0);
    }

    /**
     * Unten rechts wie die Stapelanzahl; steht dort schon eine Anzahl, oben links. Zu breite Zahlen
     * (z. B. „VIII“) werden kleiner gezeichnet (erst 0,75, notfalls weniger), damit sie immer in den Slot passen.
     */
    public static Placement place(String text, boolean several, boolean countShown, ToIntFunction<String> width) {
        float w = textWidth(text, several, width);
        float scale = 1.0F;
        if (w > SLOT) scale = w * 0.75F <= SLOT ? 0.75F : Math.max(MIN_SCALE, SLOT / w);
        float drawnW = w * scale;
        float drawnH = 8 * scale;
        if (countShown) return new Placement(0.0F, 0.0F, scale, drawnW);
        // Wie die Vanilla-Stapelanzahl: rechte Kante bei x+17, Unterkante bei y+17.
        return new Placement(17.0F - drawnW, 17.0F - drawnH, scale, drawnW);
    }
}
