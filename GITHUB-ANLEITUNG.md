# Lenzo QOL auf GitHub hochladen

Diese Anleitung zeigt dir Schritt für Schritt, wie du den Quellcode von Lenzo QOL in ein eigenes GitHub-Repository hochlädst und die fertige Mod als „Release“ anbietest. Du brauchst keine Vorkenntnisse.

Die GitHub-Seite ist auf Englisch. Knöpfe stehen hier deshalb auf Englisch in Anführungszeichen, daneben steht auf Deutsch, was sie tun. Beispiel: „New repository“ (neues Repository anlegen).

**Was du brauchst**

- `lenzo-qol-quellcode-3.7.1.zip` (der Quellcode)
- `lenzo-qol-mod-3.7.1.zip` (darin die fertige Mod `lenzo-qol-3.7.1.jar`)
- für Weg 1 zusätzlich `lenzo-qol-github-upload-3.7.1.zip` (derselbe Quellcode, schon in drei Upload-Runden aufgeteilt)
- einen Browser und eine E-Mail-Adresse

Überall, wo `DEIN-NAME` steht, setzt du deinen GitHub-Benutzernamen ein.

---

## 1. Was ist GitHub, was ist ein Repository?

**GitHub** ist eine Webseite, auf der man Programm-Code speichert, Versionen verwaltet und mit anderen teilt.

Ein **Repository** („Repo“) ist ein Projektordner auf GitHub. Darin liegen alle Dateien, und GitHub merkt sich jede Änderung. Jede gespeicherte Änderung heißt **Commit**. Fertige Versionen zum Herunterladen heißen **Releases**.

---

## 2. Konto anlegen

1. Öffne **github.com** und klick oben rechts auf „Sign up“ (registrieren).
2. Gib E-Mail-Adresse, ein sicheres Passwort und einen Benutzernamen ein. Der Benutzername steht später in der Adresse deines Repos, z. B. `github.com/DEIN-NAME/lenzo-qol`.
3. GitHub schickt dir einen Code per E-Mail. Gib ihn ein, damit die E-Mail-Adresse bestätigt ist.
4. **Zwei-Faktor-Anmeldung einrichten** (GitHub verlangt sie):
    - Klick oben rechts auf dein Profilbild → „Settings“ (Einstellungen) → links „Password and authentication“ (Passwort und Anmeldung).
    - Bei „Two-factor authentication“ auf „Enable two-factor authentication“ (Zwei-Faktor einschalten) klicken.
    - Am einfachsten mit einer App auf dem Handy, z. B. Microsoft Authenticator, Google Authenticator oder GitHub Mobile: QR-Code scannen, die 6-stellige Zahl eingeben.
    - **Wiederherstellungs-Codes („recovery codes“) herunterladen und gut aufheben.** Ohne Handy und ohne diese Codes kommst du nicht mehr in dein Konto.

---

## 3. Repository anlegen

1. Klick oben rechts auf das **„+“** → „New repository“ (neues Repository).
2. **Repository name:** `lenzo-qol`
3. **Description** (Beschreibung, freiwillig): z. B. „Quality-of-Life-Mod für RandyMC.de (Fabric, Minecraft 26.3)“
4. **„Private“ oder „Public“?**
    - „Private“ (privat): Nur du (und wen du einlädst) siehst das Repo.
    - „Public“ (öffentlich): Jeder im Internet kann den Code ansehen und herunterladen.
    - **Empfehlung: erst „Private“.** Umstellen kannst du später jederzeit unter „Settings“ → ganz unten „Change visibility“.
5. **Nichts davon anhaken bzw. alles auf „None“ lassen:** „Add a README file“ (README), „.gitignore“ und „Choose a license“ (Lizenz). README und `.gitignore` sind schon im Zip. Legt GitHub eigene an, gibt es später doppelte Dateien.
6. Klick auf „Create repository“ (Repository anlegen).

**Kurz zur Lizenz** (kannst du auch später hinzufügen):

- **Keine Lizenz:** Du behältst alle Rechte. Andere dürfen den Code ansehen (wenn das Repo öffentlich ist), aber nicht weiterverwenden.
- **MIT-Lizenz:** Andere dürfen fast alles damit machen (auch ändern und weitergeben), solange dein Name und der Lizenztext dabeibleiben.

Später hinzufügen: im Repo „Add file“ → „Create new file“ → Dateiname `LICENSE` eintippen → rechts erscheint „Choose a license template“ (Lizenz-Vorlage wählen).

---

## 4. Weg 1 – im Browser hochladen (ohne Programme)

GitHub nimmt im Browser **höchstens 100 Dateien auf einmal**. Der Quellcode hat **174 Dateien**, allein der Ordner `src/main/java` 117. Deshalb gibt es das Upload-Paket mit drei fertigen Runden.

1. Entpacke `lenzo-qol-github-upload-3.7.1.zip` (Rechtsklick → „Alle extrahieren…“). Darin sind drei Ordner:

    | Ordner | Dateien | Inhalt |
    |---|---|---|
    | `runde-1` | 57 | Dateien im Hauptordner (README, `.gitignore`, Gradle-Dateien), `gradle/`, `tools/`, `src/main/resources/`, `src/selftest/`, `src/clienttest/` |
    | `runde-2` | 53 | `src/main/java/de/blazetracker/` – alle Unterordner (anim, books, discord, gem, invis, mixin, screen, ui) |
    | `runde-3` | 64 | `src/main/java/de/blazetracker/` – die Java-Dateien direkt in diesem Ordner |

2. Öffne dein neues, leeres Repo auf GitHub. Klick im Kasten „Quick setup“ auf den Link „uploading an existing file“ (vorhandene Dateien hochladen).
    Später, wenn schon Dateien drin sind: oben „Add file“ → „Upload files“.
3. **Runde 1:** Öffne im Explorer den Ordner `runde-1`, markiere **alles darin** (Strg+A) und zieh es in das Browserfenster auf die Fläche „Drag files here…“.
    Wichtig: den **Inhalt** hineinziehen, nicht den Ordner `runde-1` selbst und nicht das Zip.
4. Warte, bis alle Dateien in der Liste stehen. Unten bei „Commit changes“ kannst du eine Nachricht eintragen, z. B. „Lenzo QOL 3.7.1 – Teil 1“. Klick auf „Commit changes“ (Änderungen speichern).
5. **Runde 2 und Runde 3** genauso: wieder auf der Startseite des Repos „Add file“ → „Upload files“, den **Inhalt** von `runde-2` bzw. `runde-3` hineinziehen, „Commit changes“.
    Die Ordner fügen sich auf GitHub von selbst richtig zusammen.
6. **Prüfen:** Auf der Startseite des Repos siehst du jetzt `gradle`, `src`, `tools`, `.gitignore`, `README.md`, `build.gradle` usw. Darunter wird die README angezeigt. In `src/main/java/de/blazetracker` liegen die Unterordner und 64 `.java`-Dateien.

**Mac:** Im Finder sind Dateien mit Punkt am Anfang (`.gitignore`) versteckt. Mit **Cmd+Shift+.** (Punkt) blendest du sie ein, bevor du alles markierst.

---

## 5. Weg 2 – GitHub Desktop (empfohlen für spätere Updates)

Mit GitHub Desktop gibt es keine 100-Dateien-Grenze. Spätere Versionen lädst du mit zwei Klicks hoch.

1. Lade **GitHub Desktop** von **desktop.github.com** herunter, installiere es und melde dich mit deinem GitHub-Konto an („Sign in to GitHub.com“; die Anmeldung läuft über den Browser).
2. „File“ → „Clone repository…“ (Repository auf den PC holen) → Reiter „GitHub.com“ → `DEIN-NAME/lenzo-qol` auswählen. Bei „Local path“ einen Ordner wählen, z. B. `Dokumente\GitHub\lenzo-qol` → „Clone“.
3. Entpacke `lenzo-qol-quellcode-3.7.1.zip`. Kopiere den **Inhalt** des Ordners `lenzo-qol` in den geklonten Ordner. In GitHub Desktop: „Repository“ → „Show in Explorer“ öffnet ihn.
4. Links in GitHub Desktop erscheinen alle neuen Dateien. Unten links bei „Summary“ (Zusammenfassung) z. B. „Lenzo QOL 3.7.1“ eintragen → „Commit to main“ (Änderung speichern).
5. Oben „Push origin“ (zu GitHub hochladen) klicken. Fertig.

---

## 6. Weg 3 – Kommandozeile (freiwillig)

Für alle, die Git schon kennen. Voraussetzung: **Git für Windows** von **git-scm.com** (enthält den „Git Credential Manager“ für die Anmeldung).

Im entpackten Ordner `lenzo-qol` ein Terminal öffnen (Rechtsklick → „In Terminal öffnen“) und nacheinander:

```bash
git init
git add .
git commit -m "Lenzo QOL 3.7.1"
git branch -M main
git remote add origin https://github.com/DEIN-NAME/lenzo-qol.git
git push -u origin main
```

Beim ersten `git push` öffnet sich ein Browserfenster zur Anmeldung. **Dein GitHub-Passwort funktioniert in der Kommandozeile nicht.** Die Anmeldung läuft über den Browser (oder einen „Personal Access Token“).

---

## 7. Release mit der fertigen Mod anlegen

In der README steht: „`lenzo-qol-3.7.1.jar` (unter *Releases*)“. So legst du das Release an:

1. Entpacke `lenzo-qol-mod-3.7.1.zip`. Darin liegt `lenzo-qol-3.7.1.jar`.
2. Auf der Startseite deines Repos rechts bei „Releases“ auf „Create a new release“ (neues Release) klicken. Falls dort schon Releases stehen: „Releases“ → „Draft a new release“.
3. „Choose a tag“ (Versions-Markierung wählen) → `v3.7.1` eintippen → „Create new tag: v3.7.1 on publish“ anklicken.
4. „Release title“ (Titel): `Lenzo QOL 3.7.1`
5. Beschreibung, z. B.: „Entfernt: Login/Logout in der Nähe. Installation: Fabric Loader + Fabric API für 26.3, jar in den mods-Ordner.“
6. Die Datei `lenzo-qol-3.7.1.jar` in das Feld „Attach binaries by dropping them here or selecting them“ (Dateien anhängen) ziehen.
7. „Publish release“ (veröffentlichen) klicken.

Bei einem privaten Repo sehen nur du und eingeladene Personen das Release.

---

## 8. Spätere Versionen hochladen

- **Mit GitHub Desktop (Weg 2):** Den Inhalt des neuen Quellcode-Zips in den Repo-Ordner kopieren und alte Dateien überschreiben. **Dateien, die es in der neuen Version nicht mehr gibt, im Ordner löschen.** Dann Summary „Lenzo QOL 3.8.0“ → „Commit to main“ → „Push origin“. GitHub Desktop erkennt gelöschte Dateien von selbst.
- **Im Browser (Weg 1):** Geänderte Dateien wieder per „Add file“ → „Upload files“ hochladen. Gleichnamige Dateien werden ersetzt. Gelöschte Dateien musst du auf GitHub von Hand löschen: Datei öffnen → „…“ oben rechts → „Delete file“.
- Danach ein neues Release (Abschnitt 7) mit Tag `v3.8.0` und der neuen jar.

---

## 9. Was du nie hochladen darfst

- **`config/lenzoqol/discord.json`** – darin steht deine **Discord-Webhook-URL**. Wer sie hat, kann in deinen Discord-Kanal schreiben.
- `config/blazetracker.json` und alle anderen eigenen Einstellungen, Profile und Sicherungen.
- deinen **Minecraft- bzw. NoRisk-Ordner** (`.minecraft`, Saves, Logs, Screenshots).
- `build/`, `.gradle/`, `run/`, Logs (`*.log`) und Zips.

Die mitgelieferte `.gitignore` schützt dich bei Weg 2 und 3 davor: GitHub Desktop und Git ignorieren diese Dateien. **Im Browser (Weg 1) gibt es diesen Schutz nicht.** Zieh dort nur den Inhalt der Upload-Runden hinein.

Falls doch einmal eine Webhook-URL hochgeladen wurde: In Discord unter Kanal-Einstellungen → „Integrationen“ → „Webhooks“ den Webhook **löschen** und einen neuen anlegen. Nur die Datei auf GitHub zu löschen reicht nicht, denn alte Versionen bleiben im Verlauf.

---

## 10. Freiwillig: Mod selbst bauen

1. **Java 25 (JDK)** installieren, z. B. „Eclipse Temurin 25“ von **adoptium.net**. Beim Installieren „Set JAVA_HOME variable“ anhaken.
2. Im entpackten Ordner `lenzo-qol` ein Terminal öffnen und ausführen:
    - Windows: `gradlew.bat build`
    - Mac/Linux: `./gradlew build`
3. Beim ersten Mal lädt Gradle Minecraft und Fabric herunter. Das dauert einige Minuten.
4. Die fertige Mod liegt danach in `build/libs/lenzo-qol-3.7.1.jar`.

---

## 11. Hilfe bei Problemen

- **„Yowza, that's a lot of files“ oder Upload bricht ab:** Mehr als 100 Dateien auf einmal. Nimm die Runden aus dem Upload-Paket (Abschnitt 4).
- **„File too large“ / Datei zu groß:** Im Browser geht höchstens 25 MB pro Datei. Keine Datei im Quellcode ist so groß. Wenn die Meldung kommt, hast du wahrscheinlich ein Zip oder den `build`-Ordner erwischt.
- **„Secret detected“ / „Push cannot contain secrets“:** GitHub hat etwas gefunden, das wie ein Passwort oder eine Webhook-URL aussieht.
  - Im Quellcode stehen nur **erfundene Test-Adressen** (z. B. `…/webhooks/123456789/GeheimerSchluessel_xyz`). Wenn GitHub eine davon meldet, kannst du bei der Meldung „It's used in tests“ (wird für Tests benutzt) wählen und erlauben.
  - Meldet GitHub dagegen eine **echte** URL (z. B. aus `discord.json`), brich ab und nimm die Datei heraus.
- **Alles liegt in einem Unterordner** (z. B. `lenzo-qol/lenzo-qol/src` oder `runde-1/...`): Du hast den Ordner statt seines Inhalts hineingezogen. Am einfachsten: Repo unter „Settings“ → ganz unten „Delete this repository“ löschen, neu anlegen und den **Inhalt** hochladen.
- **Zwei-Faktor-Code wird nicht angenommen:** Uhrzeit am Handy prüfen (automatisch stellen lassen). Die Zahl gilt nur etwa 30 Sekunden. Notfalls einen der Wiederherstellungs-Codes benutzen.
- **GitHub Desktop: „Push origin“ fehlt:** Erst unten „Commit to main“ klicken. Danach erscheint oben „Push origin“.
