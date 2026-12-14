# Lenzo QOL

Quality-of-Life-Mod für den Minecraft-Server **RandyMC**.
Fabric · Minecraft **26.3** · aktuelle Version **3.7.1**

Reine Client-Mod: Sie liest nur, was du ohnehin siehst (Bossleiste, Scoreboard, Chat, Tooltips und Menüs, die du selbst öffnest). Sie klickt nichts automatisch, öffnet keine Menüs von selbst und sendet keine Pakete an den Minecraft-Server und keine Chat-Nachrichten. Skins und Texturen sind rein optisch.

Die Mod hat genau zwei Netzwerk-Verbindungen, beide nur auf deinen Wunsch:

1. Die **Discord-Booster-Meldung** (ab 3.3): Sie ist aus, bis du selbst eine Webhook-URL einträgst und das Modul anschaltest. Dann sendet sie nur an `discord.com` (bzw. `discordapp.com`), nur an die eingetragene URL und nur den Booster-Text (Booster-Art, wer aktiviert hat, Dauer) – keine IP, keine Koordinaten, kein Inventar. Die URL steht nie im Log, in Crash-Reports oder Fehlermeldungen.
2. **Wiki-Daten aktualisieren** (Tab WIKI): Nur wenn du den Knopf drückst, lädt die Mod die öffentlichen Wiki-Seiten `https://randymc.de/wiki/items/<id>.md` und `https://randymc.de/wiki/enchants.md` (Kennung „lenzo-qol-mod/<Version>“) und speichert sie in `config/lenzoqol/wiki/`. Das sind nur normale Seitenabrufe, es werden keine Daten über dich oder dein Spiel gesendet. Ohne Klick bleibt es bei den eingebauten Wiki-Daten.

Sonst baut die Mod keine Verbindung auf. Die **Discord-Erinnerung** ist nur lokal: Die Zeile erscheint nur in deinem eigenen Chat, an den Server geht nichts. Die **Gem-Ziel-Leiste** (ab 3.5) liest nur das Scoreboard, das du rechts sowieso siehst, und ist rein optisch – keine neue Netzwerk-Verbindung.

## Installation

1. [Fabric Loader](https://fabricmc.net/use/) (0.20.1 oder neuer) für Minecraft 26.3 installieren.
2. **Fabric API** für 26.3 und `lenzo-qol-3.7.1.jar` (unter *Releases*) in den `mods`-Ordner legen.
3. Spiel starten, **K** öffnet das Menü.

Beim Update einfach die alte jar ersetzen: Session, Zähler, Waypoints und Einstellungen in `config/blazetracker.json` laufen weiter. Vor jeder neuen Version legt der Mod eine Sicherung `config/blazetracker-backup-vor-<version>.json` an (für dieses Update also `blazetracker-backup-vor-3.7.1.json`).

## Tasten

Alle Tasten lassen sich unter *Optionen → Steuerung → Lenzo QOL* ändern.

| Taste | Funktion |
|---|---|
| K | Menü öffnen |
| J | Anzeigen verschieben und skalieren (Editor) |
| G | Kisten-Waypoint setzen / entfernen (schleichen + G: bearbeiten) |
| B | Erz-Highlight an / aus |
| L | Slot sperren / entsperren (rotes X hinter dem Item) |
| O | Skin des Items in der Hand wechseln |
| H | Server-Textur eines Items aus / an |
| U | Mining-Session zurücksetzen |
| F7 | Vanilla-Mobs: Custom-Mob-Modelle aus / an (mit echten Hitboxen) |
| frei belegbar | Mining-Session pausieren, Wellen-Session pausieren, nächste Kiste der Route überspringen, Item unter der Maus zum Item-Highlight hinzufügen |

**Im Menü:** Strg+F = Suche, Tab = nächste Kategorie, Esc = eine Ebene zurück (auf der obersten Ebene: Menü schließen), Mausrad = scrollen.

**Im Chat und im Esc-Menü:** Anzeigen direkt mit der Maus verschieben (linke Maustaste ziehen, Shift = ohne Einrasten), Mausrad = Größe, ✕ = im aktuellen Bereich ausblenden (Strg+Z = rückgängig), Rechtsklick = Einstellungsseite der Anzeige. Abschaltbar unter *HUD → HUD im Chat/Esc-Menü bearbeiten*.

## Das Menü (Taste K)

Glas-Panel im Stil des NoRisk Clients mit RandyMC-Logo. Links die Kategorien, oben die Tabs und die Suche („Suchen…“, findet auch Unter-Seiten und springt direkt hin), in der Mitte die Module als Karten. Ein Klick auf eine Karte schaltet das Modul an/aus (grüner Streifen + „AN“), der Knopf „…“ öffnet die Einstellungsseite mit Brotkrumen-Zeile (z. B. „Mining › Werkzeug › Haltbarkeit“) und Unter-Tabs. ☀ schaltet zwischen hellem und dunklem Panel um. Das Menü merkt sich Kategorie, Tab und Scroll-Position. Neue Karten tragen ein **NEU**-Abzeichen, bis du sie einmal geöffnet hast.

**Tabs oben**

| Tab | Inhalt |
|---|---|
| MODS | Karten der gewählten Kategorie |
| HUD | Alle Anzeigen mit AN/AUS, „Position bearbeiten“ (J), „Ausgeblendete wieder einblenden“, „HUD im Chat/Esc-Menü bearbeiten“, Aussehen je Anzeige |
| WAYPOINTS | Waypoints, Route, Aussehen und Teilen (Export/Import) |
| PROFILE | Einstellungen als Profil exportieren/importieren, eigene Profile, automatische Backups mit „Wiederherstellen“ |
| WIKI | Enchants mit aufklappbaren Wahrscheinlichkeiten, Item-Katalog mit Rezepten und Fundorten |

**Kategorien links**

| Kategorie | Karten |
|---|---|
| PvE | Wellen-Tracker · Island-Tracker · **Buch-Animation** · PvE-XP · Vanilla-Mobs |
| PvP | Team & Gegner (Team, Gegner, Namensschilder, Tab-Liste, Meldungen) · Kisten-Filter (Item-Highlight, Buch-Filter, Case-Sperre) · Case-Tracker · Kisten-Spots (Waypoints, Route, Aussehen, Teilen) · Chest-Booster (Status, Verlauf) |
| Mining | **Gem-Ziel** (Ziel, Anzeige, Animation) · Mining-Session · Werkzeug (Haltbarkeit, Tool-Schutz) · Erz-Highlight · Mining-XP |
| Fishing | Angel-Tracker · Fishing-XP |
| QoL | **Discord** (Booster-Meldung, Erinnerung) · Inventar (Suche mit Trefferzahl, Buch-Stufe, Item-Lock, Inventarwert, Itemwert im Tooltip, Crafting-Planer) · Booster-Timer · Kit-Timer · Skill Tree · Bereiche |
| Optik | Skins · Werkzeug-Aussehen · Server-Texturen · HUD-Aussehen · Leistungsmodus |

### Wo ist was hin? (2.x → 3.0)

| Bisher | Jetzt |
|---|---|
| Tool-Schutz im Item-Lock | Mining › Werkzeug › Tool-Schutz |
| Case-Sperre | PvP › Kisten-Filter › Case-Sperre |
| Waypoints, Route | PvP › Kisten-Spots (und Tab WAYPOINTS) |
| Positionen der Anzeigen | Tab HUD |
| Enchants, Item-Katalog | Tab WIKI |
| Partikel-Modifier, Logout-Spots, Login/Logout in der Nähe, Kisten-Leuchten, Invis-Raketen | entfernt (zuletzt 3.7.1) |

## Funktionen

**Neu in 3.7.1**
- **Entfernt: „Kisten-Leuchten“.** In der Warzone leuchten Kisten und Enderkisten nicht mehr mit RGB-Rahmen, und am Boden um die Kisten gibt es keine Feuerpartikel mehr. Die Seite PvP › Kisten-Spots › Kisten-Leuchten ist weg. Waypoints, Route, Aussehen und Teilen bleiben.
- **Entfernt: „Invis-Raketen“.** Bei Invis-Partikeln steigen keine Feuerwerksraketen mehr auf. Die Karte PvP › Invis-Raketen ist weg.
- Beim Update fallen die alten Einstellungen dazu aus `blazetracker.json` weg. In der Sicherung `blazetracker-backup-vor-3.7.1.json` sind sie noch drin. Alte Profile lassen sich weiter importieren, die alten Werte werden dabei übergangen.

**Neu in 3.7**
- **Entfernt: „Login/Logout in der Nähe“.** Die Mod schreibt nicht mehr in den Chat, wenn sich in der Warzone jemand in deiner Nähe aus- oder einloggt („… hat sich in deiner Nähe ausgeloggt“). Mit weg sind der Ton, die Anzeige „Login/Logout in der Nähe“ und die Menü-Seite PvP › Team & Gegner › In der Nähe.
- Beim Update werden die alten Einstellungen dazu aus `blazetracker.json` gelöscht. In der Sicherung `blazetracker-backup-vor-3.7.0.json` sind sie noch drin. Alte Profile lassen sich weiter importieren, die alten Werte werden dabei übergangen.
- **Bleibt:** „Meldungen“ (PvP › Team & Gegner › Meldungen: Gegner und Teammates gehen online/offline, im zweiten Chatfenster) und die Übersichten mit `/team`, `/meinteam` und `/gegner`.

**Version 3.6:** brachte die Invis-Raketen. Sie sind seit 3.7.1 wieder entfernt.

**Neu in 3.5**
- **Gem-Ziel-Leiste** (Mining › Gem-Ziel): Trag den Preis deiner nächsten Mine ein, dann steht oben in der Mitte eine Leiste mit „45,0 Mio / 121,4 Mio“ im Balken, darunter groß „37,1 %“ und klein „noch 76,4 Mio“. Die Gems liest die Mod aus der Zeile mit „Gems“ im Scoreboard rechts – nur das, was du sowieso siehst. Es geht nichts an den Server, es wird nichts geklickt.
- **Einrichten:** K › Mining › Gem-Ziel › Ziel › **Mine-Preis**. Der erste gültige Preis schaltet die Leiste an. Der Name ist optional (z. B. „Mine Stufe 8“, höchstens 24 Zeichen) und steht über der Leiste und im Banner („Mine Stufe 8 ist bezahlbar!“). Unter **Nächste Ziele** kannst du weitere Preise vormerken; „Nächstes Ziel“ holt das erste davon – nie automatisch.
- **Eingabe:** `121,4 Mio`, `121,4mio`, `121.4M`, `121,4m`, `121.400.000`, `121400000` und `121 400 000` sind alle 121.400.000 Gems. Auch `1,2 Mrd`, `1.2B`, `1,2 Milliarden`, `500k` und `500 Tsd` gehen. Unter dem Feld steht sofort, was ankommt („= 121.400.000 Gems (121,4 Mio)“). Unlesbares steht rot da („Nicht lesbar – z. B. 121,4 Mio“), und das alte Ziel bleibt.
- **Wenn die Gems steigen:** Die Zahl zählt in 1,2 s hoch, die Leiste füllt sich mit Funken an der Kante und ploppt kurz auf. „+2,4 Mio“ steigt in Gold auf, und unten aus der Leiste regnen Goldbarren, Smaragde und Diamanten (selten Gold-, Smaragd- und Diamantblöcke), drehen sich und glitzern. Je mehr Gewinn, desto mehr: bei 1 % etwa 15 Items, ab 10 % etwa 60 über die ganze Breite, höchstens 80. Dazu klimpert es (XP-Kugel + Amethyst); je größer der Gewinn, desto höher der Ton. Mehrere Anstiege innerhalb von 1 s werden zu einem „+“ zusammengefasst, und es läuft immer nur ein Ton.
- **Meilensteine:** Bei 25, 50, 75 und 90 % gibt es je Ziel einmal ein Banner „50 % erreicht!“ mit doppeltem Regen und drehenden Lichtstrahlen. Bei 100 % kommt „ZIEL ERREICHT!“ mit großem Regen über die ganze Breite und festlichem Ton (Level-up + Glocke). Danach ist die Leiste voll (nie mehr als 100 %), pulsiert golden und zeigt „Ziel erreicht!“ mit „+X über dem Ziel“. Gefeiert wird erst wieder bei einem neuen Ziel oder wenn du unter 100 % gefallen bist.
- **Ruhig, wo es sein soll:**
  - Beim Einloggen, bei Welt- oder Server-Wechsel, beim Zurückkommen aus der Lobby, beim Ändern des Ziels und beim Laden wird nichts gefeiert – die Leiste springt direkt.
  - Ein neuer Wert gilt erst, wenn er zweimal gleich im Scoreboard steht (mindestens 0,5 s), ein unplausibler Sprung erst nach 3 s.
  - Sinkt der Wert, geht die Leiste in 0,6 s ruhig zurück, ohne Regen. Ein rotes „−X“ ist optional.
  - Fehlt die Gems-Zeile, zeigt die Leiste den letzten Wert grau mit „zuletzt“.
- **Anpassen:**
  - **Anzeige:** Größe 50–250 % (Regler oder Mausrad über der Leiste), verschiebbar mit J. Farbschemata Gold, Smaragd, Diamant, Regenbogen oder eigene Farbe. Zahl, Prozent, „noch …“ und Überschrift lassen sich einzeln abschalten, die Sichtbarkeit je Bereich einstellen. Oben mittig rutscht die Leiste weich unter Bossleisten.
  - **Animation:** Animation, Regen, Ton und Meilensteine einzeln abschaltbar; dazu Menge (Wenig/Normal/Viel), Fallhöhe (Kurz/Halb/Ganzer Bildschirm) und Lautstärke. Eigene Töne: `gems.ogg` und `goal.ogg` in `config/lenzoqol/sounds/`.
  - **Vorschau:** „▶ +1 % testen“, „▶ +10 % testen“, „▶ Meilenstein testen“ und „▶ Ziel erreicht testen“ ändern nie deinen echten Stand.
- **Diagnose:** Auf der Seite *Ziel* steht unter „Scoreboard“, was gelesen wird, z. B. „Scoreboard: ‚Gems: 45.312.884‘ → 45,3 Mio“. Findet die Mod keine passende Zeile, steht dort „Keine Zeile mit ‚Gems‘ gefunden“ und darunter die Zeilen, die sie im Scoreboard sieht.
- Die Bildschirmmitte (Fadenkreuz) bleibt frei. Bei offener Kiste oder offenem Inventar läuft die Leiste weiter und der Regen ist halb so stark („Regen auch über Menüs“ schaltet ihn dort ganz ab). F1 blendet alles aus, die Werte werden trotzdem übernommen. Im Leistungsmodus höchstens 20 Items, ohne Glanz-Streifen und Strahlen.

**Neu in 3.4**
- **Tränke im Item-Highlight:** Drei neue Regeln „Trank: Stärke“, „Trank: Speed“ und „Trank: Feuerresistenz“ (QoL › Item-Highlight). Solche Tränke leuchten in Kisten (Stärke rot, Speed hellblau, Feuerresistenz orange), und oben im Slot steht, wie lange der Trank geht – z. B. `1m`, `3m`, `8m`, `16m` (gelesen aus dem Trank selbst, also die Zeit, die im Tooltip blau hinter dem Effekt steht; auch Splash-Tränke und Server-Tränke mit „Stärke (12:00)“ in der Beschreibung).
- Jede Trank-Regel lässt sich einzeln an- und ausschalten, umfärben oder löschen; „+ Tränke“ holt gelöschte zurück. Im Regel-Fenster gibt es dafür den Schalter **„Trank-Dauer (Minuten) oben im Slot zeigen“** – der geht auch für eigene Regeln. Treffer gehen über den Effekt: `effect:minecraft:speed` (mehrere mit „;“).
- Die Trank-Regeln sind still (kein Hinweis, kein Ton) und verdecken keinen Case-Alarm. Beim Update werden sie einmal hinten an deine Regeln angehängt; deine eigenen Regeln bleiben unverändert.

**Neu in 3.3**
- **Gruppen-Modul entfernt:** Die Gruppe (PvP › Gruppe, HUD-Box „Gruppe“, Einladungs-Klicks im Chat, Ports 25597–25599) ist komplett raus. Alte Gruppen-Einstellungen werden beim Update aus der Config gelöscht (die Sicherung `blazetracker-backup-vor-3.3.0.json` hat sie noch).
- **Buch-Stufe in der Farbe des Buchs:** Die römische Zahl im Slot hat jetzt die Schriftfarbe, in der die Verzauberung auf dem Buch steht (z. B. Löwenherz II in Aqua → „II“ in Aqua). Einstellbar unter Inventar › Buch-Stufe › **Farbe der Zahl**: *Wie das Buch* (Standard), *Seltenheitsfarbe* oder *Weiß*. Sehr dunkle Farben bekommen eine helle Kontur. Wer in 3.2 „Immer weiß“ an hatte, behält Weiß.
- **Discord-Booster-Meldung** (QoL › Discord › Booster-Meldung): Zündet jemand auf RandyMC einen Booster („Booster » Name hat einen Doppel-XP Booster aktiviert!“), schickt die Mod eine Meldung mit @everyone in deinen Discord-Kanal – Absender „Lenzo“, mit Booster-Art, wer, Dauer und Endzeit. Je Booster-Art an/aus, @everyone und Name abschaltbar, Mindestabstand je Art (Standard 2 Min, gleiche Zeile innerhalb von 60 s nur einmal), „Test senden“, „Zeile prüfen“ und Verlauf der letzten 10. Gelesen werden nur Server-Zeilen, die mit „Booster »“ beginnen – Spieler-Chat löst nie etwas aus. Anleitung unten unter *Discord-Booster-Meldung einrichten*.
- **Discord-Erinnerung** (QoL › Discord › Erinnerung): Alle 30 Minuten Spielzeit (5–120 einstellbar) steht in deinem eigenen Chat „Komm auf unseren Discord: https://discord.gg/RandyMC“ – der Link ist klickbar. Nur lokal, es wird nichts gesendet. Wartet, solange eine Kiste oder ein Menü offen ist.
- **Buch-Animation** (PvE › Buch-Animation): Bekommst du auf den Islands ein **Löwenherz**- oder **Seelenschild**-Buch (jede Stufe, weitere Insel-Bücher wählbar), kommt ein Bass-Drop, ein Buch ploppt auf, klappt auf und blättert, Goldbarren, Gold-, Diamant- und Smaragdblöcke fliegen heraus und darüber steht „+ II Löwenherz“ in der Farbe des Buchs. Ton (Bass-Drop, die Töne vom Item-Highlight oder eigene .ogg), Lautstärke, Dauer 2–6 s, Größe, Menge der Items, Abdunkeln und „Auch außerhalb der Islands“ einstellbar; Knopf „Vorschau“. Rein optisch: Die Kiste bleibt bedienbar, F1 blendet sie aus, im Leistungsmodus weniger Items.

**Neu in 3.2**
- **Besuchte Spots in der Warzone ausblenden:** Kommst du näher als 10 Blöcke an einen Kisten-Waypoint, ist er für 60 Sekunden weg – jetzt auch, wenn dort noch eine Kiste steht (die Route springt sofort zur nächsten). Einstellbar unter Kisten-Spots › Waypoints › „Besuchte Spots ausblenden“: **Gilt für** (Alle Spots / Nur ohne Kiste wie in 3.1), **Nur in der Warzone**, **Näher als** (2–32 Blöcke), **Weg für** (10–300 s). In der Liste steht „weg 0:42“. Wer in 3.1 den Standard von 5 Blöcken hatte, bekommt automatisch 10; selbst eingestellte Werte bleiben.
- **Trefferzahl bei Suche und Buch-Filter:** Über dem Suchfeld steht z. B. „10 Treffer · Kiste 6 · Inventar 4“ (bei Stapeln „· 140 Stück“), darüber die Stufen der gefundenen Bücher: „Tank: 5× I · 5× II | Dornen: 2× III“. Ist die Zeile zu lang, endet sie mit „…“ und zeigt beim Drüberfahren alles. Der Buch-Filter zeigt in Kisten „Buch-Filter: 3 Treffer“. Gezählt wird nur, wenn sich etwas ändert (höchstens 4× pro Sekunde).
- **Buch-Stufe im Slot:** Verzauberte Bücher zeigen ihre Stufe als römische Zahl (I–X) unten rechts im Slot (bei mehreren Büchern im Slot oben links), in Seltenheitsfarbe oder weiß, auf Wunsch auch in der Hotbar. Inventar › Buch-Stufe.
- **Gruppe (PvP › Gruppe)** – *in 3.3 wieder entfernt*: Mates in der Warzone sehen – eigene Gruppe auf deinem PC mit Passwort, Einladungscode für Discord/Chat, Suche im Heimnetz und in einer Lobby-Liste. Mitglieder leuchten in der Gruppenfarbe, sonst Markierung mit Kopf, Name und Entfernung, Pfeile am Bildschirmrand und eine HUD-Box „Gruppe“.

**Neu in 3.1**
- **Leere Kisten-Spots verschwinden kurz** (seit 3.2 „Besuchte Spots ausblenden“, siehe oben): Kommst du näher als 5 Blöcke an einen Waypoint und dort steht keine Kiste (oder du hast sie gerade leer geräumt), verschwindet der Waypoint für 60 Sekunden und taucht dann wieder auf. Spawnt in der Zeit eine Kiste, ist er sofort wieder da (grün). Die Route-Pfeile springen gleich zur nächsten Kiste. Schalter und beide Werte (2–16 Blöcke, 10–300 s) unter Waypoints › „Leere Spots ausblenden“; in der Liste steht „leer 42 s“.
- **Skins glitzern lassen:** In der Skin-Liste schaltet der Knopf **✦** je Item den Verzauberungs-Glanz an, z. B. Holzschwert mit Diamant-Skin + Glanz. Nur Optik: Das Item bekommt keine echte Verzauberung und keinen Tooltip, und es glitzert nur bei dir (in der Hand anderer Spieler sieht man das echte Item). Geht auch für Rüstung am eigenen Körper.
- **Waypoints im Mod mitliefern:** Waypoints › Teilen › „Alle Welten – für den Mod“ kopiert alle Waypoints aller Welten samt Routen (Code `LQWB1:` + Datei `config/lenzoqol/exports/alle-waypoints-….json`). Eingebaut in den Mod (`src/main/resources/blazetracker/mitgelieferte-waypoints.json`) bekommt sie jeder, der den Mod installiert, beim ersten Start automatisch. Eigene Waypoints bleiben, nichts wird doppelt angelegt, und einmal gelöschte mitgelieferte Waypoints kommen auch mit neuen Versionen nicht wieder.

**Neu in 3.0**
- **Wellen-Tracker** (Islands): erkennt Wellen über die Bossleiste, Anzeige mit aktueller Welle, Zeit, Runs; Statistik je Session und gesamt (bester/letzter/Ø Run, Ø je Welle, Runs/h, Wartezeit), Verlauf der letzten Runs; pausierbar, Chat-Meldung und Ton bei neuer Bestzeit
- **Skill-XP** (PvE, Mining, Fishing): XP/h, Zeit bis zum Level-Up, Ziel-Level mit Restzeit, eine Zeile je Skill in einer gemeinsamen Anzeige
- **Waypoints teilen:** als Code (Zwischenablage) oder Datei exportieren, beim Import Vorschau mit „Hinzufügen“ oder „Alle ersetzen“
- **Profile:** Einstellungen bereichsweise als Code/Datei exportieren und importieren, eigene Profile speichern, automatische Backups wiederherstellen
- **Werkzeug-Aussehen:** Material je Werkzeug-Art optisch tauschen (z. B. alle Holz-Spitzhacken als Netherite), optional auch für Server-Items
- **HUD im Chat und Esc-Menü bearbeiten** wie beim NoRisk Client
- **Wiki-Enchants:** aufklappbare Zeilen mit Auslösechance je Stufe, „Deine Stufe“ für das Item in der Hand, Chance auch im Item-Tooltip (abschaltbar)

**Anzeigen (HUD)** – verschiebbar, skalierbar; pro Anzeige Schrift, Größe, Farben (Titel, Werte, gedimmt, Erfolg, Warnung, Zeit), Hintergrund, Rahmen, Innenabstand
- Mining-Session: Gems pro Stunde **aufgeschlüsselt nach Erz**, Session-Gems, Schatzkisten, Zeit; pausierbar
- Haltbarkeit: Restzeit des Werkzeugs und „Reparatur ausgelöst“
- Booster-Timer, Chest-Booster-Box, Chest-Booster-Verlauf (wer die letzten 10 gezündet hat, mit Uhrzeit), Kit-Timer, Inventarwert
- Case-Tracker: Cases je Seltenheit + Total, darunter geöffnete Kisten/Enderkisten in der Warzone und Cases pro Kiste
- Angel-Tracker (Angelmine) und Island-Tracker (Island, inkl. Bücher aus der Belohnungskiste): Items pro Stunde je Sorte
- Wellen-Tracker und Skill-XP (siehe oben)
- Meldungen: zweites Chatfenster für Gegner / Teammates online und offline
- Leistungsmodus für schwache PCs (schaltet auch Menü-Animationen ab)

**Items & Inventar**
- Item-Highlight: Regeln für beliebige Items (Item-ID, Name oder Modell) – RGB oder feste Farbe, Hinweis und eigener Ton (jede `.ogg` in `config/lenzoqol/sounds/`), z. B. Alarm bei Legendärer Case
- Inventar-Suche mit Buch-Kategorien (Bogen, Angel, Spitzhacke, Rüstung, Schwert …; „Erfahrung angel“ / „Erfahrung picke“), Crafting-Planer mit „Du brauchst insgesamt“ (Rezepte aktuell aus dem Wiki, im Spiel aktualisierbar)
- Buch-Filter (nur Warzone): Bücher aus dem Wiki (mit Seltenheit) anklicken, sie leuchten in Kisten hellgrün
- Item-Lock mit Tool-Schutz, Skill Tree (gemaxte Skills grün), Skins (eingebaute Island-10-Ausrüstung für Holzschwert + Lederrüstung inkl. 3D-Krone am Kopf, eigene PNGs oder Aussehen echter Items), Itemwert, Handels-Wert, Server-Texturen ausschalten

**Welt**
- Erz-Highlight mit Preis (Farbe und Größe einstellbar), pro Block Haken „☑ Ton“ = Alarm-Ton beim Abbauen
- Kisten-Waypoints mit Strahl, Name und Entfernung; grüner Strahl, wenn dort eine Kiste steht
- Automatische Route mit grünen Pfeilen zur nächsten Kiste, Reihenfolge im Menü bearbeitbar
- Vanilla-Mobs (F7): Custom-Mob-Modelle des Servers ausblenden, echte Mobs und ihre Hitboxen zeigen
- Case-Sperre: Kiste erst schließbar, wenn alle Cases raus sind (Smiley entsperrt)
- Bereiche: Mine, Angelmine, Island, Plotwelt, Warzone – Anzeigen pro Bereich

**Spieler**
- Gegner-Teams und eigenes Team mit Farben, `/gegner` und `/team`, AFK in der Tab-Liste ans Ende, Booster-Restzeiten

**Wiki im Spiel**
- 48 Enchants in 8 Gruppen (inkl. Special: Siegel, Sockel, Rune, Erhalt) mit Chancen je Stufe, über 1.500 Items mit Rezepten, Fundorten und Seltenheit

## Discord-Booster-Meldung einrichten

1. **Webhook anlegen:** In Discord beim gewünschten Kanal auf ⚙ *Kanal bearbeiten* › *Integrationen* › *Webhooks* › *Neuer Webhook* › *Webhook-URL kopieren*. Dafür brauchst du auf dem Server das Recht „Webhooks verwalten“.
2. **Eintragen:** Im Spiel K › QoL › Discord › Booster-Meldung › **Einfügen** (nimmt die URL aus der Zwischenablage). Angenommen werden nur Adressen der Form `https://discord.com/api/webhooks/<Zahl>/<Schlüssel>` (auch `discordapp.com`, `ptb.`/`canary.`). Im Feld steht danach nur der Anfang der URL, der Rest ist verdeckt.
3. **Anschalten** und **Test senden** – im Kanal erscheint „Test von Lenzo QOL – die Booster-Meldung funktioniert.“ (ohne @everyone).
4. Damit @everyone wirklich alle pingt, braucht der Webhook im Kanal das Recht „@everyone erwähnen“. Sonst kommt die Meldung ohne Ping an.

**Gut zu wissen**
- Gesendet wird nur, solange du mit Lenzo QOL auf **RandyMC.de** online bist. Spielen mehrere aus dem Kanal mit der Mod, sendet jeder – stellt es dann am besten nur bei einem an.
- Die URL ist wie ein Passwort: Wer sie hat, kann in den Kanal schreiben. Sie liegt getrennt in `config/lenzoqol/discord.json` (nur für deinen Benutzer lesbar), nie in `blazetracker.json`, Profilen, Exporten oder Waypoint-Paketen, und sie steht nie im Log. Wurde der Webhook in Discord gelöscht (Fehler 401/404), sendet das Modul nichts mehr, bis du eine neue URL einfügst oder „Test senden“ wieder klappt, und sagt es dir einmal im Chat. Bei zu vielen Meldungen (429) wartet die Mod, was Discord sagt, und versucht es einmal neu.
- Mit **Zeile prüfen** kannst du eine Chat-Zeile einfügen und sehen, ob sie erkannt würde – dabei wird nichts gesendet.

## Selbst bauen

Benötigt **Java 25**.

```bash
./gradlew build
```

Die fertige Datei liegt danach in `build/libs/`. Rezepte gegen das Wiki prüfen: `python3 tools/check_recipes.py`.

**Selbsttests ohne Spiel** (Bücher, römische Zahlen und Buchfarbe; Waypoints ausblenden; Config-Migration 3.2.0 → 3.7.1 (auch: Reste von „In der Nähe“, Kisten-Leuchten und Invis-Raketen raus, alte Profile weiter importierbar); Trank-Dauer und Trank-Regeln; Gem-Ziel: Zahlen lesen und eingeben, stabiles Übernehmen aus dem Scoreboard, Zusammenfassen, Meilensteine, Regen-Menge; Booster-Erkennung inkl. Fake-Zeilen, Webhook-JSON, URL-Prüfung und Senden an einen lokalen Test-Server mit 204/429/401/Zeitüberschreitung; Erinnerungs-Uhr; Auslöser, Zeitablauf und Partikel der Buch-Animation):

```bash
./gradlew selbsttest
```

**Client-Test im Spiel** (baut eine Testwelt, prüft Waypoint bei 8/12 Blöcken, Trefferzahl, Buch-Stufe in Buchfarbe, Booster-Meldung an einen lokalen Test-Webhook, Erinnerung, Buch-Animation, Trank-Kiste mit Minuten (1–16 Min), Gem-Ziel-Leiste mit echtem Scoreboard und Bossleiste (Anstieg, Meilenstein, Ziel erreicht, Abnahme, F1, offene Kiste), „In der Nähe“, Kisten-Leuchten und Invis-Raketen sind komplett weg (Menü, Anzeigen, Suche, keine Chatzeile in der Warzone) und alle Menüseiten bei GUI-Größe 2/3/4/Auto und 1920×1080 / 1280×720; Screenshots in `run-test/screenshots/`):

```bash
./gradlew runClientTest
```

Die Test-Klassen liegen in `src/selftest` und `src/clienttest` und kommen nicht ins Mod-Jar.

## Dateien

- Einstellungen und Zähler: `config/blazetracker.json` (+ Sicherungen `blazetracker-backup-vor-*.json`)
- Preisliste: `config/blazetracker-preise.json`
- Discord-Webhook: `config/lenzoqol/discord.json` (getrennt, nicht in Profilen)
- Eigene Töne: `config/lenzoqol/sounds/` (z. B. `bassdrop.ogg` ersetzt den Bass-Drop der Buch-Animation)
- Skins, Sounds, aktualisierte Rezepte: `config/lenzoqol/`
- Profile, Exporte, Backups: `config/lenzoqol/profiles/`, `config/lenzoqol/exports/`, `config/lenzoqol/backups/`

Schriftarten: DejaVu Sans und JetBrains Mono, Lizenzen in `src/main/resources/assets/blazetracker/font/`.
