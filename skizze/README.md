# Skizzenblock

Kleine Zeichen-App für das **Galaxy Tab mit S Pen**: Du schreibst oder zeichnest etwas und übergibst
es an **Samsung Notes**, wo es als **echte Stiftstriche** ankommt, nicht als Bild. In Samsung Notes
lassen sich die Striche wie selbst geschriebene auswählen (Lasso), kopieren, in jede andere Notiz
einfügen, verschieben, umfärben und radieren.

| Tablet quer | Smartphone |
|---|---|
| ![Tablet](../docs/screenshots/skizze_tablet.png) | ![Smartphone](../docs/screenshots/skizze_phone.png) |

## Installation

`apk/Skizzenblock-1.0.0.apk` aufs Tablet laden und antippen. Das geht genauso wie beim
Nachhilfemanager, siehe Haupt-README. Die App ist mit demselben Projektschlüssel signiert.

## So funktioniert's

1. **Zeichnen:** Der S Pen schreibt. Finger verschieben und zoomen, Doppeltippen passt die Seite ein.
   **Seitentaste gedrückt halten = Radierer.** Werkzeuge: Stift, gerade Linie, Strich-Radierer,
   8 Farben, 5 Strichbreiten, Rückgängig/Wiederholen.
2. **„In Samsung Notes öffnen“:** Die App erzeugt eine Samsung-Notes-Datei (`.sdocx`) und öffnet sie
   direkt in Samsung Notes. Sie wird dort als neue Notiz angelegt.
3. **In eine andere Notiz übernehmen:** In Samsung Notes das Auswahl-Werkzeug (Lasso) nehmen, die
   Striche einkreisen, „Kopieren“ wählen und in der Ziel-Notiz „Einfügen“.

Jede übertragene Skizze liegt zusätzlich unter **Download/Skizzenblock**. Falls Samsung Notes sich
nicht direkt öffnen lässt: In **Eigene Dateien** in diesen Ordner gehen und die Datei antippen.

Weitere Wege:
- **Als Bild kopieren:** Die Skizze kommt als PNG mit transparentem Hintergrund in die
  Zwischenablage. In Samsung Notes ist das dann ein **Bild**, also keine einzeln bearbeitbaren Striche.
- **Teilen:** Schickt die `.sdocx`-Datei an eine beliebige App, z. B. an Drive oder per Mail.

Die Skizze wird nach jedem Strich automatisch gespeichert. Der karierte, linierte oder gepunktete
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
- Striche werden als Samsung-Notes-Stift **InkPen2** geschrieben, in Seiteneinheiten
  (Standardseite 720 × 1018), mit Punktabstand ≤ 2 Einheiten und allen SHA-256-Prüfsummen, die
  Samsung Notes erwartet.
- InkPen2 ignoriert den Druck und wird bei schnellen Bewegungen schmaler. Die Zeitstempel werden
  deshalb so geschrieben, dass jeder Strich auf ganzer Länge seine volle Breite behält. In der App
  zeichnet der Stift ebenfalls mit konstanter Breite, und Samsung Notes zeigt die Striche genauso an.

## Grenzen

- **Nicht auf einem echten Gerät getestet.** Geprüft wurde mit automatisierten Tests:
  Dateistruktur, Prüfsummenkette, Vergleich mit Byte-Beispielen aus echten Samsung-Notes-Dateien,
  Bedienung mit simuliertem S Pen und Bildschirmfotos. Ob eine künftige Samsung-Notes-Version das
  Format ändert, lässt sich nicht vorhersagen.
- Welchen Dateityp Samsung Notes beim direkten Öffnen erwartet, ist nicht dokumentiert. Die App
  probiert die üblichen Typen durch und weicht sonst auf **Download/Skizzenblock** aus (siehe oben).
- Nur der normale Stift. Textmarker, Bleistift und andere Samsung-Stifte werden nicht erzeugt.
- Eine Seite pro Skizze, Hoch- oder Querformat.

## Bauen und testen

```bash
./gradlew :skizze:assembleRelease
```

```bash
./gradlew :skizze:testDebugUnitTest -Proborazzi.test.record=true
```

Die Bildschirmfotos und eine Beispiel-Notiz (`Testskizze.sdocx`) landen in `skizze/build/screens/`.
