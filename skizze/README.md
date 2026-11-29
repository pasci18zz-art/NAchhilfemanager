# Skizzenblock

Zeichen- und Schreib-App für das **Galaxy Tab mit S Pen**, aufgebaut wie **Samsung Notes**. Was du hier
schreibst oder zeichnest, wird als **echte Stiftstriche** an Samsung Notes übergeben, nicht als Bild.
Dort lässt es sich wie selbst Geschriebenes auswählen, kopieren, verschieben und radieren.

| Werkzeugleiste wie Samsung Notes | Stift-Menü |
|---|---|
| ![Leiste](../docs/screenshots/skizze_tablet.png) | ![Stift](../docs/screenshots/skizze_stift.png) |
| **Formen, Pfeile, Koordinatensystem, bearbeitbarer Graph** | **Auswahl: Breite und Höhe einzeln ändern** |
| ![Formen](../docs/screenshots/skizze_formen.png) | ![Auswahl](../docs/screenshots/skizze_auswahl.png) |
| **Schrift-Assistent** | **Schreibfeld** |
| ![Assistent](../docs/screenshots/skizze_assistent.png) | ![Schreibfeld](../docs/screenshots/skizze_schreibfeld.png) |

## Installation

`apk/Skizzenblock-1.2.0.apk` aufs Tablet laden und antippen. Das geht genauso wie beim
Nachhilfemanager, siehe Haupt-README. Ein Update über eine ältere Version behält die Skizze. Die APK
enthält nur die 64-Bit-ARM-Variante, also für alle aktuellen Galaxy-Tablets und -Smartphones.

## Aufbau

**Titelzeile** (rechts, wie in Samsung Notes): Lesemodus · Seite (Hintergrund und Format) ·
**In Samsung Notes öffnen** · Vollbild · Menü ⋮ (Als Bild kopieren, Teilen, Einfügen, Mit Finger
zeichnen, Formen als Samsung-Formen (Test), Alles löschen, Hilfe).

**Werkzeugleiste:**

| Gruppe | Inhalt |
|---|---|
| Werkzeuge | Stift · Textmarker · Radierer · Auswahl · **Formen** |
| Farben | fünf zuletzt benutzte Farben des aktiven Werkzeugs |
| Stärken | drei Strichstärken |
| Verlauf | Rückgängig · Wiederholen |
| Zusatz | **In Text** · **Schrift-Assistent (A)** · **Schreibfeld** · **Laserpointer** · **Zoom-Sperre** |

**Ein Werkzeug nochmal antippen** (oder lange drücken) öffnet seine Einstellungen, wie in Samsung Notes.

## Werkzeuge

- **Stift:** Füller (druckempfindlich), Kugelschreiber, Bleistift und Pinsel (stark druckempfindlich,
  spitz zulaufend). Dazu Größe mit Vorschau, Farbpalette mit Farbspektrum und **Favoriten**: „+“
  speichert Stiftart, Farbe und Größe, lange drücken entfernt einen Favoriten. Außerdem der Schalter
  „Formen automatisch korrigieren“.
- **Textmarker:** Größe, **Deckkraft**, Farben. Er ist **durchsichtig**, die Schrift darunter bleibt
  lesbar, auch in Samsung Notes.
- **Radierer:** Strich-Radierer oder Bereichs-Radierer, Größe, „Nur Textmarker radieren“, „Formen auch
  radieren“ und „Alles löschen“ (mit Rückfrage). Text und Formen sind normalerweise geschützt.
  S-Pen-Seitentaste gedrückt halten = Radierer.
- **Auswahl:** Lasso oder Rechteck, Alles auswählen, Einfügen. Ausgewähltes lässt sich verschieben,
  an den Ecken skalieren und oben am runden Griff drehen. Die **Kantengriffe** ändern Breite und Höhe
  einzeln. Die Aktionsleiste über der Auswahl bietet Kopieren, Ausschneiden, Duplizieren, Löschen,
  **Stil** (Farbe und Strichstärke), Füllung, Pfeilspitzen, Punkt +, In Text, Begradigen, Nach vorne
  und Nach hinten.
- **Formen:** Linie, Pfeil, Doppelpfeil, Kurve, Kurvenpfeil, Rechteck, Ellipse, Dreieck, Raute,
  Koordinatensystem. Dazu Linienfarbe und -breite und eine **Füllung mit Deckkraft**. Füllungen sind
  standardmäßig durchsichtig, Linien und Text darunter bleiben sichtbar.
- **Laserpointer:** Ein farbiger Punkt mit kurzer Spur zeigt auf Dinge. Es wird nichts gespeichert.
- **Zoom-Sperre:** Finger verschieben und zoomen die Seite nicht mehr.
- **Lesemodus:** Nichts lässt sich versehentlich verändern.

## Zeichnen und halten, Formen bearbeiten

Zeichne und halte den Stift am Ende kurz still (ca. ½ Sekunde):

- fast gerade → **gerade Linie**. Sie rastet bei 0°, 45° und 90° ein, weiterziehen verlängert oder
  dreht sie.
- Kreis, Ellipse, Rechteck, Dreieck oder Vieleck → **saubere Form**
- Linie mit Haken am Ende → **Pfeil**; ein **„V“ an ein Linienende** gezeichnet → Pfeilspitze an dieser Linie
- gebogene Linie (z. B. ein Graph) → **glatte Kurve mit Kontrollpunkten**

Formen zeigen **blaue Punkte**. Ziehst du einen Punkt, ändert sich die Form; eine Kurve läuft dabei
immer glatt durch alle Punkte. Mit dem Stift greifst du einen Punkt nur, wenn du sehr nah an ihm
ansetzt, sonst zeichnest du normal. **Doppeltippen** auf einen Punkt entfernt ihn, „Punkt +“ fügt
einen hinzu.

## Schrift-Assistent und Text

- **Begradigen:** Schräge Zeilen werden gerade gerückt, Wörter auf eine gemeinsame Grundlinie gesetzt.
  Vorher erscheint eine **Vorschau** (Vorher/Nachher), die du übernimmst oder abbrichst. Es gilt für die
  Auswahl, sonst für die ganze Seite. Die Handschrift selbst bleibt erhalten.
- **Schreibhilfe:** Hilfslinien (Ober-, Mittel- und Grundlinie) beim Schreiben. Auf Wunsch wird eine
  Zeile automatisch begradigt, sobald du in der nächsten weiterschreibst.
- **In Text:** Echte Handschrifterkennung (Google ML Kit, **Deutsch**). Das Fenster zeigt die
  Handschrift und den erkannten Text, den du noch korrigieren kannst:
  - **Kopieren:** In Samsung Notes einfügen ergibt dort **echten Text**.
  - **Als Text einfügen:** Die Handschrift wird hier durch Text in einer einstrichigen Schrift ersetzt.
    Sie kommt in Samsung Notes als saubere Striche an.

  Das Erkennungsmodell (ca. 20 MB) wird **beim ersten Mal aus dem Internet geladen**, danach geht es offline.
- **Schreibfeld:** Ein großes Feld unten zum bequemen Schreiben. Nach einer kurzen Pause wird das
  Geschriebene verkleinert an die blaue Markierung auf der Seite übertragen. Seite antippen setzt die
  Position. Dazu gibt es Leerzeichen und Neue Zeile.

## Nach Samsung Notes übertragen

1. **In Samsung Notes öffnen** (Blatt-mit-Pfeil-Symbol oben) erzeugt eine Samsung-Notes-Datei
   (`.sdocx`) und öffnet sie dort als neue Notiz.
2. In Samsung Notes mit dem Lasso auswählen, kopieren und in die Ziel-Notiz einfügen.

Jede übertragene Skizze liegt zusätzlich unter **Download/Skizzenblock**. Falls Samsung Notes sich
nicht direkt öffnen lässt: In **Eigene Dateien** in diesen Ordner gehen und die Datei antippen.

| In der App | In Samsung Notes |
|---|---|
| Kugelschreiber | Stift (InkPen2), gleiche Breite |
| Füller, Pinsel | Stift-Striche in Stücken mit je eigener Breite |
| Bleistift | Bleistift (Pencil2) |
| Textmarker | **Textmarker (Marker3), durchsichtig** |
| Form, Pfeil, Doppelpfeil, Kurve | **ein** Strich je Form; Pfeilspitzen gehören zum selben Strich |
| Koordinatensystem | zwei Striche (je Achse mit Teilstrichen und Pfeil) |
| durchsichtige Füllung | durchsichtige Textmarker-Fläche |
| deckende Füllung | dichte Strichfläche |
| Text | Striche in der einstrichigen Schrift |

**Formen als Samsung-Formen (Test)** im Menü ⋮ markiert den Umriss jeder Form so, wie Samsung Notes
seine eigenen automatisch korrigierten Formen speichert (`extra_key_stroke_shape`). Vielleicht lassen
sie sich dann in Samsung Notes wie Formen frei in Breite und Höhe ziehen. Das ist **nicht geprüft**:
Probiere zuerst die Testnotizen aus (siehe unten). Öffnet sich die markierte Variante nicht oder
verhält sie sich nicht anders, lass den Schalter aus.

Die Kontrollpunkte gibt es nur in dieser App. In Samsung Notes sind Formen Striche.

## Grenzen

- **Nicht auf einem echten Gerät getestet.** Geprüft wurde mit automatisierten Tests: Dateiformat und
  Prüfsummen, Vergleich mit Byte-Beispielen aus echten Samsung-Notes-Dateien, Formerkennung, Füllung,
  Text, Bedienung mit simuliertem S Pen inklusive Halten, Auswahl, Radierer, Laser, Zoom-Sperre,
  Lesemodus und Schreibfeld, dazu Bildschirmfotos.
- **Neu und unsicher:** Wie Samsung Notes den Textmarker (Marker3) und als Form markierte Striche
  darstellt, beruht auf dem rekonstruierten Dateiformat. Die Feldanordnung stimmt mit Samsungs
  Beispieldateien überein, gezeigt wurde es auf einem Gerät aber nicht.
- Die Symbole sind eigene, im Stil von Samsung Notes gezeichnet. Samsungs Grafiken dürfen nicht
  verwendet werden.
- Tastatur-Text, Bilder und KI-Funktionen von Samsung Notes gibt es nicht. Sie wären durchgestrichen
  bzw. lassen sich nicht als Striche übertragen.
- Berechtigungen: Internet und Hintergrund-Download nur für das einmalige Laden des
  Erkennungsmodells (ML Kit).

## Testnotizen

Die Tests erzeugen `skizze/build/screens/Test-Striche.sdocx` und `Test-Formobjekte.sdocx` (gleicher
Inhalt, einmal mit Form-Markierung). Zum Prüfen auf dem Tablet in „Eigene Dateien“ antippen.

## Bauen und testen

```bash
./gradlew :skizze:assembleRelease
```

```bash
./gradlew :skizze:testDebugUnitTest -Proborazzi.test.record=true
```

## Lizenzen

- Samsung-Notes-Writer: Kotlin-Portierung von [drawconvert](https://github.com/AZP3001/drawconvert)
  (MIT), siehe `src/main/assets/licenses/drawconvert-MIT.txt`.
- Einstrichige Schrift „EMS Readability“ (SIL Open Font License), siehe
  `src/main/assets/licenses/EMS-Readability-OFL.txt`.
- Handschrifterkennung: Google ML Kit Digital Ink Recognition.
