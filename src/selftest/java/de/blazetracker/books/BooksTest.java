package de.blazetracker.books;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;

/** Tests für Trefferzahl, Stufen-Übersicht, römische Zahlen und Platz im Slot. */
public final class BooksTest {
    private static int checks;
    private static final List<String> FAILED = new ArrayList<>();

    static void check(boolean ok, String what) {
        checks++;
        System.out.println((ok ? "ok   " : "FEHLER: ") + what);
        if (!ok) FAILED.add(what);
    }

    /** Breiten wie in der Minecraft-Schrift (Zeichen + 1 Pixel Abstand). */
    static final ToIntFunction<String> MC_WIDTH = s -> {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            w += switch (c) {
                case 'I', 'i', '!', '.', ',', ':', ';', '|', '\'' -> 2;
                case 'l' -> 3;
                case ' ', 't', '[', ']' -> 4;
                case 'f', 'k', '<', '>', '(', ')', '{', '}', '*' -> 5;
                case '×' -> 6;
                case '…' -> 8;
                case '·' -> 2;
                default -> 6;
            };
        }
        return w;
    };

    public static void main(String[] args) {
        roman();
        slot();
        hits();
        bookColor();
        System.out.println();
        System.out.println(checks + " Prüfungen");
        if (FAILED.isEmpty()) {
            System.out.println("ALLE TESTS OK");
        } else {
            System.out.println("FEHLGESCHLAGEN: " + FAILED.size());
            System.exit(1);
        }
    }

    static void roman() {
        System.out.println("== Römische Zahlen");
        String[] want = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        boolean all = true;
        for (int i = 1; i <= 10; i++) all &= Roman.level(i).equals(want[i - 1]) && Roman.parse(want[i - 1]) == i;
        check(all, "I–X schreiben und lesen");
        check(Roman.level(11).equals("11") && Roman.level(255).equals("255") && Roman.level(0).equals("0"), "Über X: Ziffern als Ausweichlösung");
        check(Roman.parse("iv") == 4 && Roman.parse(" XII ") == 12 && Roman.parse("12") == 12, "Klein geschrieben, mit Leerzeichen, Ziffern");
        check(Roman.parse("IIII") == -1 && Roman.parse("VX") == -1 && Roman.parse("Tank") == -1 && Roman.parse("") == -1,
                "Ungültige Schreibweisen werden abgelehnt");
        boolean round = true;
        for (int i = 1; i < 4000; i++) round &= Roman.parse(Roman.toRoman(i)) == i;
        check(round, "1–3999 hin und zurück");
    }

    static void slot() {
        System.out.println("== Platz im Slot");
        // Echte Breiten der Minecraft-Schrift für diese Zeichen: I = 4, V = 6, X = 6, + = 6.
        ToIntFunction<String> mc = s -> {
            int w = 0;
            for (char c : s.toCharArray()) w += c == 'I' ? 4 : 6;
            return w;
        };
        SlotLayout.Placement p = SlotLayout.place("VIII", false, false, mc);
        check(p.scale() == 0.75F && p.width() <= 16 && p.x() >= 0, "„VIII“ wird auf 0,75 verkleinert und passt in 16 px (" + p.width() + " px)");
        p = SlotLayout.place("V", false, false, mc);
        check(p.scale() == 1.0F && p.x() == 17 - 6 && p.y() == 9, "„V“ unten rechts wie die Stapelanzahl");
        p = SlotLayout.place("III", true, false, mc);
        check(p.width() <= 16 && p.x() >= 1, "„III+“ passt");
        p = SlotLayout.place("VIII", true, false, mc);
        check(p.width() <= 16, "„VIII+“ passt (" + p.width() + " px)");
        p = SlotLayout.place("II", false, true, mc);
        check(p.x() == 0 && p.y() == 0, "Gestapelte Bücher: Stufe oben links");
        p = SlotLayout.place("255", true, false, mc);
        check(p.width() <= 16 + 0.01 && p.scale() >= SlotLayout.MIN_SCALE, "Auch „255+“ passt (Ziffern)");
    }

    static HitSummary.Hit book(boolean chest, String name, int level) {
        return new HitSummary.Hit(chest, 1, 1, List.of(new HitSummary.Ench(name, level)));
    }

    static void hits() {
        System.out.println("== Trefferzahl und Stufen");
        List<HitSummary.Hit> inv = new ArrayList<>();
        for (int i = 0; i < 5; i++) inv.add(book(true, "Tank", 1));
        for (int i = 0; i < 5; i++) inv.add(book(i < 1, "Tank", 2));
        for (int i = 0; i < 2; i++) inv.add(book(false, "Dornen", 3));
        List<HitSummary.Hit> tankHits = inv.subList(0, 10);
        HitSummary.Result r = HitSummary.summarize(tankHits, n -> n.toLowerCase(Locale.ROOT).contains("tank"));
        check(r.countText().startsWith("10 Treffer"), "10 Treffer (" + r.countText() + ")");
        check(r.groupTexts().equals(List.of("Tank: 5× I · 5× II")), "„Tank: 5× I · 5× II“ (" + r.groupTexts() + ")");
        check(r.countText().equals("10 Treffer · Kiste 6 · Inventar 4"), "Getrennt nach Kiste und Inventar");

        HitSummary.Result both = HitSummary.summarize(inv, n -> true);
        check(String.join(" | ", both.groupTexts()).equals("Tank: 5× I · 5× II | Dornen: 2× III"),
                "Mehrere Verzauberungen: eine Gruppe je Verzauberung");
        check(both.total() == 12, "12 Treffer insgesamt");

        HitSummary.Hit multi = new HitSummary.Hit(true, 1, 1, List.of(new HitSummary.Ench("Tank", 2), new HitSummary.Ench("Dornen", 1)));
        HitSummary.Result m = HitSummary.summarize(List.of(multi), n -> true);
        check(m.groups().size() == 2 && m.total() == 1, "Buch mit zwei passenden Verzauberungen zählt bei beiden mit");
        HitSummary.Result only = HitSummary.summarize(List.of(multi), n -> n.equals("Tank"));
        check(only.groupTexts().equals(List.of("Tank: 1× II")), "Nur die passende Verzauberung, wenn die Suche eine trifft");
        HitSummary.Result cat = HitSummary.summarize(List.of(multi), n -> false);
        check(cat.groups().size() == 2, "Über Kategorie gefunden: alle Verzauberungen des Buchs");

        List<HitSummary.Hit> stacks = List.of(new HitSummary.Hit(false, 64, 64, List.of()), new HitSummary.Hit(false, 64, 64, List.of()),
                new HitSummary.Hit(false, 12, 64, List.of()));
        HitSummary.Result st = HitSummary.summarize(stacks, null);
        check(st.countText().equals("3 Treffer · 140 Stück"), "Gestapelte Items: „3 Treffer · 140 Stück“");
        HitSummary.Result big = HitSummary.summarize(List.of(new HitSummary.Hit(true, 1234, 9999, List.of())), null);
        check(big.countText().equals("1 Treffer · 1.234 Stück"), "Deutsches Zahlenformat (1.234)");
        check(HitSummary.summarize(List.of(), null).countText().equals("0 Treffer"), "0 Treffer");

        List<String> groups = List.of("Tank: 5× I · 5× II", "Dornen: 2× III", "Schärfe: 1× V");
        String full = HitSummary.fit(groups, 1000, MC_WIDTH);
        check(full.equals("Tank: 5× I · 5× II | Dornen: 2× III | Schärfe: 1× V"), "Genug Platz: alles");
        int w2 = MC_WIDTH.applyAsInt("Tank: 5× I · 5× II | Dornen: 2× III …");
        String cut = HitSummary.fit(groups, w2, MC_WIDTH);
        check(cut.equals("Tank: 5× I · 5× II | Dornen: 2× III …"), "Wenig Platz: so viele Gruppen wie passen, dann „…“ (" + cut + ")");
        String tiny = HitSummary.fit(groups, MC_WIDTH.applyAsInt("Tank: 5× I …"), MC_WIDTH);
        check(tiny.equals("Tank: 5× I …"), "Sehr wenig Platz: erste Gruppe gekürzt (" + tiny + ")");
        check(MC_WIDTH.applyAsInt(HitSummary.fit(groups, 30, MC_WIDTH)) <= 30, "Nie breiter als der Platz");
    }

    /** 3.3: Farbe der Zahl = Schriftfarbe des Buchs. */
    static void bookColor() {
        System.out.println("== Buchfarbe");
        net.minecraft.network.chat.MutableComponent aqua = net.minecraft.network.chat.Component.literal("Löwenherz II")
                .withStyle(net.minecraft.ChatFormatting.AQUA);
        check(BookColor.firstLetterColor(aqua, "Löwenherz") == 0x55FFFF, "Aqua-Buch → Aqua");
        var gold = net.minecraft.network.chat.Component.literal("§6Löwenherz §7II");
        check(BookColor.firstLetterColor(gold, "Löwenherz") == 0xFFAA00, "§6 im Text (Server-Lore) → Gold");
        var mixed = net.minecraft.network.chat.Component.literal("» ").withStyle(net.minecraft.ChatFormatting.DARK_GRAY)
                .append(net.minecraft.network.chat.Component.literal("Seelenschild").withStyle(s -> s.withColor(0xAA00AA)))
                .append(net.minecraft.network.chat.Component.literal(" III").withStyle(net.minecraft.ChatFormatting.GRAY));
        check(BookColor.firstLetterColor(mixed, "Seelenschild") == 0xAA00AA, "Farbe des ersten Buchstabens vom Namen (nicht vom „»“ davor)");
        check(BookColor.firstLetterColor(net.minecraft.network.chat.Component.literal("§zLöwenherz"), "Löwenherz") == BookColor.NONE,
                "Ungültiger §-Code zählt als Text, keine Farbe");
        check(BookColor.firstLetterColor(net.minecraft.network.chat.Component.literal("Löwenherz"), "Löwenherz") == BookColor.NONE, "Ohne Farbe → keine");
        check(BookColor.firstColor(net.minecraft.network.chat.Component.literal("§1§lBollwerk")) == 0x0000AA, "§1 fett → Dunkelblau");
        check(BookColor.pick(BookColor.Mode.BOOK, 0x55FFFF, 0xFFAA00) == 0x55FFFF
                && BookColor.pick(BookColor.Mode.BOOK, -1, 0xFFAA00) == 0xFFAA00
                && BookColor.pick(BookColor.Mode.BOOK, -1, -1) == 0xFFFFFF, "„Wie das Buch“: Schrift, sonst Seltenheit, sonst weiß");
        check(BookColor.pick(BookColor.Mode.RARITY, 0x55FFFF, 0xFFAA00) == 0xFFAA00 && BookColor.pick(BookColor.Mode.WHITE, 0x55FFFF, 0xFFAA00) == 0xFFFFFF,
                "„Seltenheitsfarbe“ und „Weiß“");
        check(BookColor.isDark(0x0000AA) && BookColor.isDark(0x000000) && BookColor.isDark(0x555555) && BookColor.isDark(0xAA00AA)
                && !BookColor.isDark(0x55FFFF) && !BookColor.isDark(0xFFAA00) && !BookColor.isDark(0x55FF55) && !BookColor.isDark(0xFF55FF)
                && !BookColor.isDark(-1), "Kontur für dunkle Farben (§0, §1, §8, §5 Lila) – nicht für Aqua, Gold, Grün, Pink");
        check(BookColor.Mode.of("white") == BookColor.Mode.WHITE && BookColor.Mode.of("quatsch") == BookColor.Mode.BOOK
                && BookColor.Mode.WHITE.next() == BookColor.Mode.BOOK, "Modus lesen und weiterschalten");
    }
}
