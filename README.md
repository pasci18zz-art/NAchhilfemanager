# Nachhilfemanager

Dein persönliches digitales Kursheft für Nachhilfe und Förderkurse – eine native Android-App
(Kotlin, Jetpack Compose) mit Liquid-Glass-Design, optimiert für das **Samsung Galaxy Tab S10+
mit S Pen**. Alles läuft **vollständig offline**: Die App hat nicht einmal die Berechtigung, ins
Internet zu gehen.

| Kurs-Dashboard (hell) | Kurs-Dashboard (dunkel) |
|---|---|
| ![Dashboard](docs/screenshots/dashboard_light.png) | ![Dashboard dunkel](docs/screenshots/dashboard_dark.png) |
| **Kalender** | **Fächer** |
| ![Kalender](docs/screenshots/calendar.png) | ![Fächer](docs/screenshots/subjects.png) |
| **PDF-Reader mit S-Pen-Notizen** | **Smartphone (S23 FE)** |
| ![Reader](docs/screenshots/reader.png) | ![Smartphone](docs/screenshots/phone.png) |

> **Neu im Repository: [Skizzenblock](skizze/README.md).** Eine eigene kleine App
> (`apk/Skizzenblock-1.10.0.apk`), in der du mit dem S Pen zeichnest oder schreibst und das Ergebnis als
> **echte, bearbeitbare Stiftstriche** an Samsung Notes übergibst.

---

## Installation auf dem Tablet

1. Die Datei **`apk/Nachhilfemanager-1.0.0.apk`** aus diesem Repository auf das Tablet laden
   (z. B. auf GitHub öffnen → „Download raw file“, oder per USB/Cloud übertragen).
2. In **Samsung Dateien** auf die APK tippen.
3. Beim ersten Mal fragt Android, ob die App (z. B. „Eigene Dateien“ oder der Browser)
   „unbekannte Apps installieren“ darf → **Zulassen**, zurück, **Installieren**.
4. Fertig – die App heißt **Nachhilfemanager**.

**Updates:** Eine neuere APK einfach genauso installieren. Da alle Versionen mit demselben
Schlüssel signiert sind (siehe unten), bleiben alle Daten erhalten. Vor größeren Updates trotzdem
ein Backup anlegen (Einstellungen → Datensicherung).

---

## Funktionen

### Kurse & Schüler
- Beliebig viele Kurse mit Name, Beschreibung, eigener **Farbe**, **Symbol** und dekorativem
  **Titelbild** (Kreise, Wellen, Punkte, Streifen).
- Die Kursfarbe färbt die ganze Oberfläche ein; der Kurswechsel ist animiert.
- Beim Start öffnet sich automatisch der **zuletzt geöffnete Kurs**; ohne Kurse erscheint ein
  gestalteter Willkommensbildschirm.
- Kurs wechseln: Kursliste links (Tablet quer), „Kurs wechseln“-Auswahl oder Kursverwaltung.
- Schüler je Kurs anlegen, umbenennen (mit Kurzbeschreibung), entfernen.
- Kurs-Dashboard: nächster Termin, letzte Stunde, Statistik, Schüler, Fächer, zuletzt verwendete
  PDFs, anstehende Termine.

### Fächer
- Frei anlegen, umbenennen, löschen; Farbe (Palette + freier Farbton) und Symbol (38 Symbole,
  u. a. Taschenrechner, Atom, Reagenzglas, Buch) frei wählbar.
- Beim ersten Start werden 8 Beispielfächer angelegt – frei änder- und löschbar.
- Fach-Detailseite mit Terminen, **behandelten Themen** und Materialien.

### Termine & Unterrichtsdokumentation
- Termin in wenigen Schritten anlegen (Datum/Uhrzeit über die nativen Android-Auswahldialoge,
  Dauer-Chips, Fach, Schüler, Thema).
- **Unterrichtsprotokoll**: Datum, Uhrzeit, Kurs, Schüler, Fach, Status, Thema,
  „Was wurde gemacht?“, Anmerkungen, zugeordnete PDFs.
- **Automatisches Speichern** beim Tippen (kein Speichern-Knopf), zusätzlich sofortiges Sichern
  beim Verlassen, beim Sperren des Tablets und beim Wechsel in den Hintergrund.
- Status: Geplant / Abgeschlossen / Ausgefallen – mit unterschiedlicher Darstellung und
  Schnell-Abhaken in jeder Liste.
- **Duplizieren** für regelmäßige Stunden (+1 Woche, +2 Wochen, beliebiges Datum, optional mit PDFs).
- Löschen eines Termins entfernt **keine** PDF-Dateien – sie bleiben in den Materialien.
- Kalender: **Monat**, **Woche** (Zeitraster), **Tag** (mit Tagesübersicht) und **Liste**;
  kursübergreifend oder pro Kurs gefiltert; Fachfarben; Tippen auf eine freie Zeit im Raster legt
  dort einen Termin an.
- Chronologische Terminliste je Kurs mit Statusfilter.

### PDFs & Materialien
- Import über die Dateiauswahl (Mehrfachauswahl), über **„Teilen“** aus anderen Apps
  (z. B. Samsung Dateien) oder **„Öffnen mit“** – einzeln oder mehrere.
- Dateien werden sofort **dauerhaft in den App-Speicher kopiert** (funktioniert auch, wenn das
  Original danach gelöscht/verschoben wird).
- **Keine Duplikate**: identische Dateien (SHA-256) werden erkannt und wiederverwendet.
- Zuordnung zu Kursen (Kursmaterial), Terminen und Fächern; zentrale Materialübersicht mit
  Filter nach Kurs/Fach und Ordnung nach Zuletzt/Kurs/Fach/Termin/Name.
- Umbenennen, Exportieren, Teilen, endgültig löschen (mit Hinweis auf bestehende Verwendungen).
- PDF-Speicherverwaltung: Belegung, ungenutzte PDFs aufräumen, Vorschau-Cache leeren.

### PDF-Reader mit S Pen
- Vertikales Scrollen, Fling, Pinch-Zoom (0,5×–6×), Doppeltipp-Zoom, **gestochen scharfe
  Darstellung auch bei starkem Zoom** (Ausschnitt-Rendering).
- Seitenübersicht mit Vorschaubildern, Seitenanzeige, **Vollbildmodus**.
- Mehrere PDFs eines Termins als **Tabs** im Reader.
- Werkzeuge: **Stift** (druckempfindlich), **Marker** (transparent, Multiply – Schrift bleibt
  lesbar; optional gerade Markierungen), **Linie** zum Unterstreichen, **Radierer**,
  Farben, Strichstärken, **Rückgängig/Wiederholen**, „Notizen dieser Seite löschen“.
- **S-Pen-Seitentaste gedrückt halten = Radierer** (wie in Samsung Notes).
- Standardmäßig zeichnet **nur der S Pen**, Finger scrollen/zoomen (abschaltbar);
  Handflächen-Erkennung: liegt die Hand zuerst auf, schreibt der Stift trotzdem.
- Ungepufferte Stifteingabe inkl. aller Zwischenpunkte für möglichst geringe Latenz.
- Notizen werden **automatisch und atomar gespeichert** (nach jedem Strich, beim
  Dokumentwechsel, Verlassen, Sperren). Speicherung in PDF-Punkt-Koordinaten → exakt an derselben
  Stelle, unabhängig von Zoom oder Gerät.
- **Export als normale PDF** mit eingebetteten Notizen als Vektorpfade (Original bleibt
  unverändert); bei defekten PDFs automatischer Bild-Fallback.

### Datensicherung
- **Backup erstellen**: eine ZIP-Datei mit allen Kursen, Schülern, Fächern, Terminen,
  Dokumentationen, PDFs, Notizen und Einstellungen – Speicherort frei wählbar
  (SD-Karte, USB-Stick, Computer …).
- **Backup importieren**: Vorschau (Datum, Anzahl Kurse/Termine/PDFs) und deutliche Warnung vor
  dem Überschreiben; Wiederherstellung transaktional (erst alles entpacken und prüfen, dann
  ersetzen).
- Android-Cloud-Backup ist bewusst deaktiviert.

### Design
- Liquid-/Frosted-Glass mit **echter Hintergrundunschärfe** (RenderEffect über die Bibliothek
  Haze), Lichtkanten, Glanzreflexen und weichen Schatten; Dialoge und Sheets nutzen die
  systemweite Fenster-Unschärfe von Android 12+.
- Schwebende Glas-Navigationsleiste mit gleitendem Indikator, animierten Symbolen und zentralem
  Plus-Knopf (Schnellaktionen: Termin, PDF-Import, Kurs, Fach).
- Federnde Animationen, animierte Übergänge, dezente Haptik (abschaltbar).
- Hell, Dunkel (Nachthimmel) oder System; Option „Glas-Effekte reduziert“ für mehr Akkulaufzeit.
- Schrift: Plus Jakarta Sans. Layouts für Tablet quer/hoch und Smartphone.
- Im Reader ist das Glas bewusst zurückhaltend (ohne Unschärfe), damit Dokumente gut lesbar sind.

### Datenschutz
- Keine Internet-Berechtigung, keine Konten, keine Cloud, keine Werbung, kein Tracking.
- Einzige Berechtigung: Vibration (Haptik). Daten liegen im geschützten App-Speicher.

---

## Projekt bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK (Plattform 36). Am einfachsten mit
**Android Studio** öffnen und „Run“ drücken. Per Kommandozeile:

```bash
./gradlew assembleRelease
```

```bash
./gradlew assembleDebug
```

Ergebnisse:
- Release: `app/build/outputs/apk/release/app-release.apk` (≈ 11 MB, optimiert mit R8)
- Debug: `app/build/outputs/apk/debug/app-debug.apk` (≈ 80 MB, installiert sich als separate
  App „Nachhilfe (Debug)“ mit eigenen Daten)

Tests (Unit- und Robolectric-Tests inkl. simulierter S-Pen-Eingaben und Bildschirmfotos):

```bash
./gradlew testDebugUnitTest -Proborazzi.test.record=true
```

Die Bildschirmfotos landen in `app/build/screens/`.

### Signatur
Beide Varianten werden mit dem Projektschlüssel `keystore/debug.keystore` signiert. So lassen sich
neue Versionen – egal wo sie gebaut wurden – **ohne Deinstallation und ohne Datenverlust** über die
alte installieren. Der Schlüssel liegt bewusst im Repository und ist daher **nicht geheim**.
Für mehr Sicherheit kann ein eigener Schlüssel verwendet werden: `keystore.properties` im
Projektordner anlegen (wird nicht eingecheckt):

```properties
storeFile=pfad/zu/meinem.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Achtung: Ein Wechsel des Schlüssels erfordert einmalig eine Neuinstallation – vorher ein Backup
erstellen und danach wieder importieren.

---

## Technik

| Bereich | Lösung |
|---|---|
| Sprache / UI | Kotlin 2.3, Jetpack Compose (BOM 2026.03), Material 3 nur als technische Basis |
| Architektur | MVVM, Repositories, manuelle Dependency Injection (`AppContainer`) |
| Datenbank | Room 2.8 (KSP), Schema-Export in `app/schemas` |
| Einstellungen | DataStore Preferences |
| Navigation | Navigation Compose mit typsicheren Routen |
| Glas-Effekt | Haze 1.7 (Apache 2.0) + Fenster-Blur von Android 12+ |
| PDF-Anzeige | Android `PdfRenderer` (PDFium), eigene Reader-View |
| Notizen | eigenes kompaktes Binärformat, `AtomicFile` |
| PDF-Export | PdfBox-Android (Apache 2.0) |
| Backup | ZIP mit JSON (kotlinx.serialization) + Dateien |

Alle Bibliotheken sind kostenlos und Open Source (Apache 2.0 bzw. SIL OFL für die Schrift).

```
app/src/main/java/de/nachhilfemanager/app/
├── data/        Datenbank (Room), Repositories, Dateispeicher, Notizformat, Backup, Einstellungen
├── di/          AppContainer
└── ui/
    ├── theme/       Farben, Typografie, Symbole
    ├── components/  Glas-Bausteine, Buttons, Sheets, Dialoge, Auswahlfelder
    ├── navigation/  Routen, Glas-Navigationsleiste
    ├── reader/      PDF-Reader (View, Rendering, Notizen, Export)
    └── screens/     Dashboard, Kurse, Termine, Kalender, Fächer, Materialien, Einstellungen, Import
```

---

## Bekannte Einschränkungen

- **Nicht auf einem echten Gerät getestet:** Die Entwicklungsumgebung hatte kein Tablet und keinen
  Emulator. Geprüft wurde mit automatisierten Tests (Datenbank, Backup-Rundlauf, PDF-Export,
  Reader-Bedienung mit simuliertem S Pen inkl. Radieren per Seitentaste, Bedienablauf über die
  Oberfläche) und gerenderten Bildschirmfotos. Die PDF-Darstellung über PDFium und die
  tatsächliche Stift-Latenz konnten nur auf dem Gerät selbst beurteilt werden.
- Der Radierer entfernt **ganze Striche** (wie der Strich-Radierer in Samsung Notes), keine
  Teilstücke.
- Markieren erfolgt freihand bzw. als gerade Linie – eine Textauswahl-basierte Markierung gibt es
  nicht.
- Für die Stifteingabe wird ungepufferte Ereignisauslieferung genutzt; „Front-Buffer“-Rendering
  und Bewegungsvorhersage (noch niedrigere Latenz) sind nicht umgesetzt.
- Passwortgeschützte PDFs können vom Android-PdfRenderer nicht geöffnet werden.
- Wiederkehrende Termine werden über „Duplizieren“ angelegt, nicht als automatische Serie.
- Systemweite Unschärfe hinter Dialogen ist im Energiesparmodus abgeschaltet (dann wird
  abgedunkelt).
