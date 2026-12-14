package de.blazetracker.books;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Trefferzahl und Stufen-Übersicht für Suchfeld und Buch-Filter, z. B.
 * „10 Treffer · Kiste 6 · Inventar 4“ und „Tank: 5× I · 5× II | Dornen: 2× III“. Ohne Minecraft testbar.
 */
public final class HitSummary {
    private HitSummary() {
    }

    /** Eine Verzauberung auf einem Treffer, Name wie im Spiel angezeigt (z. B. „Tank“). */
    public record Ench(String name, int level) {
    }

    /** Ein markierter Slot. */
    public record Hit(boolean inContainer, int count, int maxStack, List<Ench> enchants) {
        public Hit {
            enchants = enchants == null ? List.of() : List.copyOf(enchants);
        }
    }

    /** Stufen einer Verzauberung: Stufe → Anzahl, aufsteigend sortiert. */
    public record Group(String name, TreeMap<Integer, Integer> levels, int total) {
        /** „Tank: 5× I · 5× II“ */
        public String text() {
            StringBuilder sb = new StringBuilder(name).append(": ");
            boolean first = true;
            for (Map.Entry<Integer, Integer> e : levels.entrySet()) {
                if (!first) sb.append(" · ");
                sb.append(e.getValue()).append("× ").append(Roman.level(e.getKey()));
                first = false;
            }
            return sb.toString();
        }
    }

    public record Result(int total, int container, int inventory, long pieces, boolean stackable, List<Group> groups) {
        public static final Result EMPTY = new Result(0, 0, 0, 0, false, List.of());

        /** „10 Treffer · Kiste 6 · Inventar 4 · 140 Stück“ */
        public String countText() {
            StringBuilder sb = new StringBuilder(format(total)).append(" Treffer");
            if (container > 0 && inventory > 0) {
                sb.append(" · Kiste ").append(format(container)).append(" · Inventar ").append(format(inventory));
            }
            if (stackable && pieces > total) sb.append(" · ").append(format(pieces)).append(" Stück");
            return sb.toString();
        }

        public List<String> groupTexts() {
            List<String> out = new ArrayList<>(groups.size());
            for (Group g : groups) out.add(g.text());
            return out;
        }
    }

    /**
     * Zählt die Treffer. {@code matchesSearch} sagt, ob eine Verzauberung zur Suche passt; passt auf einem
     * Buch keine (es wurde z. B. über die Kategorie gefunden), zählen alle seine Verzauberungen.
     * Ein Buch mit mehreren passenden Verzauberungen zählt bei jeder mit.
     */
    public static Result summarize(List<Hit> hits, Predicate<String> matchesSearch) {
        if (hits == null || hits.isEmpty()) return Result.EMPTY;
        int container = 0;
        int inventory = 0;
        long pieces = 0;
        boolean stackable = false;
        Map<String, TreeMap<Integer, Integer>> byName = new LinkedHashMap<>();
        Map<String, String> display = new LinkedHashMap<>();
        for (Hit h : hits) {
            if (h.inContainer()) container++;
            else inventory++;
            pieces += Math.max(0, h.count());
            if (h.maxStack() > 1) stackable = true;
            List<Ench> use = new ArrayList<>();
            for (Ench e : h.enchants()) if (matchesSearch == null || matchesSearch.test(e.name())) use.add(e);
            if (use.isEmpty()) use = h.enchants();
            int times = Math.max(1, h.count());
            for (Ench e : use) {
                if (e.name() == null || e.name().isBlank() || e.level() <= 0) continue;
                String key = e.name().strip().toLowerCase(Locale.ROOT);
                display.putIfAbsent(key, e.name().strip());
                byName.computeIfAbsent(key, k -> new TreeMap<>()).merge(e.level(), times, Integer::sum);
            }
        }
        List<Group> groups = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Integer, Integer>> e : byName.entrySet()) {
            int total = 0;
            for (int n : e.getValue().values()) total += n;
            groups.add(new Group(display.get(e.getKey()), e.getValue(), total));
        }
        groups.sort(Comparator.comparingInt(Group::total).reversed().thenComparing(g -> g.name().toLowerCase(Locale.ROOT)));
        return new Result(hits.size(), container, inventory, pieces, stackable, List.copyOf(groups));
    }

    public static final String SEPARATOR = " | ";
    public static final String MORE = " …";

    /**
     * So viele Gruppen, wie in {@code maxWidth} passen, dann „…“. Passt nicht einmal die erste ganz,
     * wird sie nach Stufen gekürzt.
     */
    public static String fit(List<String> groups, int maxWidth, ToIntFunction<String> width) {
        if (groups == null || groups.isEmpty()) return "";
        String all = String.join(SEPARATOR, groups);
        if (width.applyAsInt(all) <= maxWidth) return all;
        int moreW = width.applyAsInt(MORE);
        String shown = "";
        for (String g : groups) {
            String cand = shown.isEmpty() ? g : shown + SEPARATOR + g;
            if (width.applyAsInt(cand) + moreW > maxWidth) break;
            shown = cand;
        }
        if (!shown.isEmpty()) return shown + MORE;
        // Erste Gruppe zu lang: Stufen von hinten weglassen.
        String first = groups.getFirst();
        String[] parts = first.split(" · ");
        for (int n = parts.length - 1; n >= 1; n--) {
            String cand = String.join(" · ", java.util.Arrays.copyOf(parts, n));
            if (width.applyAsInt(cand) + moreW <= maxWidth) return cand + MORE;
        }
        return "…";
    }

    static String format(long v) {
        return String.format(Locale.GERMANY, "%,d", v);
    }
}
