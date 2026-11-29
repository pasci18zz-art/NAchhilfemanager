# Skizzenblock

Kleine Zeichen-App für das **Galaxy Tab mit S Pen**: Du schreibst oder zeichnest etwas und übergibst
es an **Samsung Notes**, wo es als **echte Stiftstriche** ankommt, nicht als Bild. In Samsung Notes
lassen sich die Striche wie selbst geschriebene auswählen (Lasso), kopieren, in jede andere Notiz
einfügen, verschieben, umfärben und radieren.

| Formen, Pfeile, Koordinatensystem, bearbeitbarer Graph | Formen-Menü |
|---|---|
| ![Tablet](../docs/screenshots/skizze_tablet.png) | ![Formen](../docs/screenshots/skizze_formen.png) |
| **Auswahl mit Aktionsleiste und Kontrollpunkten** | **Stift-Menü** |
| ![Auswahl](../docs/screenshots/skizze_auswahl.png) | ![Stift](../docs/screenshots/skizze_stift.png) |

## Installation

`apk/Skizzenblock-1.1.0.apk` aufs Tablet laden und antippen. Das geht genauso wie beim
Nachhilfemanager, siehe Haupt-README. Die App ist mit demselben Projektschlüssel signiert, ein Update
über die alte Version behält die Skizze.

## Bedienung

Die Leiste oben ist wie in **Samsung Notes** aufgebaut:

- **Titelzeile:** Rückgängig, Wiederholen, **„In Samsung Notes öffnen“**, Menü ⋮ (Als Bild kopieren,
  Teilen, Einfügen, Hintergrund, Hoch-/Querformat, Mit Finger zeichnen, Alles löschen, Hilfe).
- **Werkzeugleiste:** Stift · Textmarker · Radierer · Auswahl (Lasso) · **Formen** (neu), daneben die
  zuletzt benutzten Farben.
- **Werkzeug nochmal antippen** (oder lange drücken) öffnet seine Einstellungen, wie in Samsung Notes:
  - **Stift:** Füller (druckempfindlich), Stift, Bleistift. Größe mit Vorschau, Farbpalette mit
    Farbspektrum. Jede Stiftart merkt sich ihre eigene Farbe und Größe.
  - **Textmarker:** Größe, Farben. Er liegt immer unter der Schrift.
  - **Radierer:** Strich-Radierer oder Bereichs-Radierer, Größe, „Nur Textmarker radieren“, „Alles löschen“.
  - **Auswahl:** Lasso oder Rechteck, „Alles auswählen“, „Einfügen“.
  - **Formen:** Linie, Pfeil, Doppelpfeil, Kurve, Kurvenpfeil, Rechteck, Ellipse, Dreieck, Raute,
    Koordinatensystem. Dazu Linienfarbe und -breite und eine **Füllung** in kräftig, mittel oder hell.
- **S-Pen-Seitentaste gedrückt halten = Radierer.** Finger verschieben und zoomen, Doppeltippen passt
  die Seite ein.

### Zeichnen und halten

Zeichne einen Strich und halte den Stift am Ende kurz still (ca. ½ Sekunde):

- fast gerade → **gerade Linie**. Sie rastet bei 0°, 45° und 90° ein. Wenn du nach dem Halten
  weiterziehst, verlängerst oder drehst du sie.
- Kreis, Ellipse, Rechteck, Dreieck oder Vieleck → **saubere Form**
- offene, gebogene Linie (z. B. eine Parabel) → **glatte Kurve mit Kontrollpunkten**

Mit dem Textmarker wird so eine gerade Markierung daraus.

### Bearbeiten wie in GoodNotes

- Nach dem Zeichnen zeigt eine Form ihre **blauen Kontrollpunkte**. Ziehst du einen Punkt, ändert sich
  die Form: Ecken eines Rechtecks oder Dreiecks, Enden einer Linie oder eines Pfeils, die Breite einer
  Ellipse. Bei einer **Kurve oder einem Graphen** verläuft die Kurve immer glatt durch alle Punkte.
- Mit der **Auswahl** (einkreisen oder antippen): verschieben, an den Ecken skalieren, an den
  Kantenmitten strecken, oben am runden Griff drehen (rastet in 15°-Schritten ein).
- **Aktionsleiste** über der Auswahl: Kopieren, Ausschneiden, Duplizieren, Löschen, Farbe, Füllung,
  Pfeilspitzen (keine, ein Ende, beide Enden), **Punkt +** für Kurven und Vielecke, Nach vorne, Nach hinten.
- **Doppeltippen auf einen Kontrollpunkt** entfernt ihn.

### Nach Samsung Notes übertragen

1. **„In Samsung Notes öffnen“** erzeugt eine Samsung-Notes-Datei (`.sdocx`) und öffnet sie in
   Samsung Notes als neue Notiz. Darin ist alles **echte Stiftstriche**.
2. In Samsung Notes mit dem Lasso alles einkreisen, kopieren und in die Ziel-Notiz einfügen.

Jede übertragene Skizze liegt zusätzlich unter **Download/Skizzenblock**. Falls Samsung Notes sich
nicht direkt öffnen lässt: In **Eigene Dateien** in diesen Ordner gehen und die Datei antippen.

So kommen die Elemente in Samsung Notes an:

| In der App | In Samsung Notes |
|---|---|
| Stift | Stift (InkPen2), gleiche Breite |
| Füller | Stift-Striche in Stücken mit je eigener Breite (Samsungs Stift kennt keine Druckbreite) |
| Bleistift | Bleistift (Pencil2) |
| Textmarker | heller Stift-Strich, unter allen anderen Strichen |
| Formen, Pfeile, Achsen | Stift-Striche (Umriss, Pfeilspitzen, Teilstriche) |
| Füllung | dichte Schlangenlinie aus Stift-Strichen plus Randstreifen, wirkt wie eine Fläche |

Die **Kontrollpunkte gibt es nur in dieser App.** In Samsung Notes sind Formen normale Striche, die
sich verschieben, umfärben und radieren lassen. Willst du eine Form später noch über ihre Punkte
ändern, bearbeite sie hier und übertrage sie neu.

Weitere Wege:
- **Als Bild kopieren** (Menü ⋮): Die Skizze kommt als PNG in die Zwischenablage. In Samsung Notes
  ist das dann ein **Bild**.
- **Teilen** (Menü ⋮): Schickt die `.sdocx`-Datei an eine beliebige App.

Die Skizze wird nach jeder Änderung automatisch gespeichert. Der karierte, linierte oder gepunktete
Hintergrund ist nur eine Hilfe in dieser App und wird nicht übertragen.

## Warum nicht direkt über die Zwischenablage?

Samsung Notes legt beim Kopieren von Strichen ein eigenes, nicht dokumentiertes Format in die
Zwischenablage, das andere Apps nicht erzeugen können. Was andere Apps dort hineinlegen, kommt in
Samsung Notes nur als Bild oder Text an. Der einzige Weg zu echten Strichen ist eine
Samsung-Notes-Datei. Deren Format ist ebenfalls nicht offiziell dokumentiert, wurde aber aus echten
Notizen rekonstruiert:
[drawconvert](https://github.com/AZP3001/drawconvert) (MIT) hat damit erzeugte Dateien auf einem
Galaxy-Gerät geprüft. Der Writer dieser App (`sdocx/SdocxWriter.kt`) ist eine Kotlin-Portierung davon.
Die Lizenz liegt unter `src/main/assets/licenses/drawconvert-MIT.txt`.

Technische Eckdaten:
- Striche werden als Samsung-Notes-Stift **InkPen2** (Bleistift: **Pencil2**) geschrieben, in Seiteneinheiten
  (Standardseite 720 × 1018), mit Punktabstand ≤ 2 Einheiten und allen SHA-256-Prüfsummen, die
  Samsung Notes erwartet.
- InkPen2 ignoriert den Druck und wird bei schnellen Bewegungen schmaler. Die Zeitstempel werden
  deshalb so geschrieben, dass jeder Strich auf ganzer Länge seine volle Breite behält. In der App
  zeichnet der Stift ebenfalls mit konstanter Breite, und Samsung Notes zeigt die Striche genauso an.

## Grenzen

- **Nicht auf einem echten Gerät getestet.** Geprüft wurde mit automatisierten Tests:
  Dateistruktur, Prüfsummenkette, Vergleich mit Byte-Beispielen aus echten Samsung-Notes-Dateien,
  Formerkennung, Füllung, Bedienung mit simuliertem S Pen inklusive Halten, Kontrollpunkte, Auswahl,
  Radierer, und Bildschirmfotos. Ob eine künftige Samsung-Notes-Version das Format ändert, lässt
  sich nicht vorhersagen.
- Welchen Dateityp Samsung Notes beim direkten Öffnen erwartet, ist nicht dokumentiert. Die App
  probiert die üblichen Typen durch und weicht sonst auf **Download/Skizzenblock** aus (siehe oben).
- Die Leiste ist im Aufbau Samsung Notes nachempfunden. Symbole und Grafiken sind eigene, weil
  Samsungs Grafiken nicht verwendet werden dürfen.
- Text per Tastatur, Bilder und mehrere Seiten gibt es nicht, weil sie sich nicht als Striche nach
  Samsung Notes übertragen lassen.
- Der Bereichs-Radierer entfernt Formen immer ganz.

## Bauen und testen

```bash
./gradlew :skizze:assembleRelease
```

```bash
./gradlew :skizze:testDebugUnitTest -Proborazzi.test.record=true
```

Die Bildschirmfotos und eine Beispiel-Notiz (`Testskizze.sdocx`) landen in `skizze/build/screens/`.
