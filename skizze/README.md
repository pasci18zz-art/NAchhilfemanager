# Skizzenblock

Zeichen- und Schreib-App für das **Galaxy Tab mit S Pen**, aufgebaut wie **Samsung Notes**. Was du hier
schreibst oder zeichnest, wird als **echte Stiftstriche** an Samsung Notes übergeben, nicht als Bild.
Dort lässt es sich wie selbst Geschriebenes auswählen, kopieren, verschieben und radieren.

| **Startseite: Notizen, Ordner, Cover, Samsung-Datei öffnen** | **Einzelne Seiten an Samsung Notes** |
|---|---|
| ![Startseite](../docs/screenshots/skizze_import.png) | ![Seiten](../docs/screenshots/skizze_seiten_weitergeben.png) |
| **Werkzeugleiste wie Samsung Notes** | **Stift-Menü** |
| ![Leiste](../docs/screenshots/skizze_tablet.png) | ![Stift](../docs/screenshots/skizze_stift.png) |
| **Formen, Pfeile, Koordinatensystem, bearbeitbarer Graph** | **Auswahl: Breite und Höhe einzeln ändern** |
| ![Formen](../docs/screenshots/skizze_formen.png) | ![Auswahl](../docs/screenshots/skizze_auswahl.png) |
| **Schrift-Assistent** | **Schreibfeld** |
| ![Assistent](../docs/screenshots/skizze_assistent.png) | ![Schreibfeld](../docs/screenshots/skizze_schreibfeld.png) |
| **Seiten: 12 Vorlagen, Papierfarbe, Seitenstil** | **Einstellungen im One-UI-Stil** |
| ![Seiten](../docs/screenshots/skizze_seiten.png) | ![Einstellungen](../docs/screenshots/skizze_einstellungen.png) |
| **Werkzeugleiste unten, Menü öffnet darüber** | **Vier feste Farben und Farb-Menü** |
| ![Leiste unten](../docs/screenshots/skizze_leiste_unten.png) | ![Farben](../docs/screenshots/skizze_farben.png) |
| **Stift-Pop-up (Stifttaste beim Schweben)** | **Lineal** |
| ![Stift-Pop-up](../docs/screenshots/skizze_stift_popup.png) | ![Lineal](../docs/screenshots/skizze_lineal.png) |
| **Geodreieck** | **Objekte-Bibliothek** |
| ![Geodreieck](../docs/screenshots/skizze_geodreieck.png) | ![Objekte](../docs/screenshots/skizze_objekte.png) |
| **Notizzettel mit Text und Handschrift** | **Seitenleiste: Vorlage je Seite** |
| ![Notizzettel](../docs/screenshots/skizze_notizzettel.png) | ![Seitenleiste](../docs/screenshots/skizze_seitenleiste.png) |

Skizzenblock ist eine **eigene App** mit eigenem Namen, Logo und eigenen Symbolen. Bedienung, Aufbau, Einstellungen
und Bewegungen sind Samsung Notes nachempfunden, Samsungs Grafiken und Markenzeichen werden nicht verwendet.

## Installation

`apk/Skizzenblock-1.15.0.apk` aufs Tablet laden und antippen. Das geht genauso wie beim
Nachhilfemanager, siehe Haupt-README. Ein Update über eine ältere Version behält die Skizze. Die APK
enthält nur die 64-Bit-ARM-Variante, also für alle aktuellen Galaxy-Tablets und -Smartphones.

## Notizen und Ordner

Wie in Samsung Notes startet die App mit der **Übersicht aller Notizen**:

- Links die **Ordner** (Alle Notizen, eigene Ordner mit Farbe, „Neuer Ordner“; lange drücken = umbenennen,
  Farbe ändern, löschen – die Notizen bleiben dabei erhalten).
- Rechts die Notizen als Karten: mit **Cover** (Farbe + Symbol wie Heft, Chemie, Atom, Mathe, Globus, Musik,
  Sprache, Idee, Herz, Stern) oder mit der Vorschau der ersten Seite.
- **+** unten rechts legt eine neue Notiz im gewählten Ordner an.
- Lange drücken auf eine Karte: Umbenennen, Cover, In Ordner verschieben, Löschen.
- Im Editor führt der Pfeil oben links (oder die Zurück-Taste) zur Übersicht; den Notiznamen oben antippen
  benennt die Notiz um. Der Name wird auch der Titel in Samsung Notes.
- Die bisherige Skizze wird beim ersten Start als „Meine Skizze“ übernommen.
- **Samsung-Notes-Datei öffnen** (oben rechts) übernimmt eine `.sdocx`-Datei als neue, bearbeitbare Notiz
  (siehe „Aus Samsung Notes übernehmen“).

## Aufbau

**Titelzeile:** links das Skizzenblock-Logo, rechts wie in Samsung Notes: Lesemodus · Seite (Vorlage,
Papierfarbe, Seitenstil, Format, Seiten) · **In Samsung Notes öffnen** · Vollbild · Menü ⋮ (Als Bild
kopieren, Teilen, Einfügen, Seite hinzufügen, Seitenvorlage, Mit Finger zeichnen, Alles löschen,
**Einstellungen**, Hilfe).

**Werkzeugleiste** oben (Standard) oder unten, umschaltbar in den Einstellungen. Unten öffnen sich die
Werkzeug-Menüs nach oben.

**Leisten:** Die **Werkzeugleiste** steht fest oben in der weißen Kopfzeile. Darunter schwebt die
**Einstellungsleiste** des gewählten Werkzeugs als abgerundete Pille mit **Frosted Glass** (die Seite darunter
scheint unscharf durch). **Lange drücken und ziehen** verschiebt sie; die Position bleibt gespeichert.

**Werkzeugleiste** (schlicht): Stift · Textmarker · Radierer · Auswahl · Formen | Rückgängig · Wiederholen |
Objekte · Notizzettel · Lineal · **⊕ Weitere Werkzeuge** (Schrift-Assistent, Schreibfeld, Laserpointer,
Zoom-Sperre).

**Einstellungsleiste darunter** (fest, keine herunterklappenden Menüs mehr): zeigt immer die Einstellungen des
gewählten Werkzeugs und gleitet beim Wechsel weich über.

| Werkzeug | Einstellungsleiste |
|---|---|
| Stift | **aktueller Stift** (antippen = Untermenü mit allen Stiftarten) · Stern + **Favoriten als Stifte** in ihrer Farbe · vier feste Farben + Farb-Menü · Größe 0–100 · drei Stufen (lange drücken = aktuelle Größe festlegen) |
| Textmarker | Farben · Größe · Deckkraft · „Gerade Linien“ |
| Radierer | Strich/Bereich · Größe · „Nur Textmarker“ · „Formen auch“ · Alles löschen |
| Auswahl | Lasso/Rechteck · Alles auswählen · Einfügen |
| Formen | alle Formen · Farben · Linienstärke · Füllung |
| Lineal | Lineal ↔ Geodreieck (antippen oder wischen) · **Position sperren** · In die Mitte · Ausblenden |

Die Einstellungsleiste kann oben (Standard) oder unten stehen (Einstellungen).

## Werkzeuge

- **Stift:** Die Stiftarten liegen wie in Samsung Notes in einem **Untermenü** (oben im Stift-Menü auf den
  Stift tippen). **Größe von 0 bis 100.** Füller (druckempfindlich), Kugelschreiber, Bleistift, **Kalligrafie** (Breite hängt von
  der Schreibrichtung ab, wie bei einer schrägen, flachen Spitze) und Pinsel (stark druckempfindlich,
  spitz zulaufend). Dazu Größe mit Vorschau und **Favoriten**: Der **Stern** speichert Stiftart, Farbe
  und Größe, lange drücken entfernt einen Favoriten. **Farbsätze** (Standard, Pastell, Kräftig) lassen
  sich mit den Pfeilen oder durch Wischen wechseln. Dazu kommen das Farbspektrum und die **Pipette**
  (Element antippen übernimmt seine Farbe). Außerdem der Schalter „Formen automatisch korrigieren“.
- **Textmarker:** liegt immer **hinter** Schrift und Formen. Größe 0–100, **Deckkraft**, Farben, Pipette und **„Gerade Linien“** (jeder Strich wird
  gerade, fast waagerechte ganz waagerecht). Er ist **durchsichtig**, die Schrift darunter bleibt
  lesbar, auch in Samsung Notes.
- **Radierer:** Strich-Radierer oder Bereichs-Radierer, Größe, „Nur Textmarker radieren“, „Formen auch
  radieren“ und „Alles löschen“ (mit Rückfrage). Text und Formen sind normalerweise geschützt.
  S-Pen-Seitentaste gedrückt halten = Radierer.
- **Auswahl:** Lasso oder Rechteck, Alles auswählen, Einfügen. Ausgewähltes lässt sich verschieben,
  an den Ecken skalieren und oben am runden Griff drehen. Die **Kantengriffe** ändern Breite und Höhe
  einzeln. Die Aktionsleiste über der Auswahl bietet Kopieren, Ausschneiden, Duplizieren, Löschen,
  **Stil ändern** (Farbe und Strichstärke), Füllung, Pfeilspitzen, Punkt +, **Begradigen**, Nach vorne und
  Nach hinten. Ein **Fingertipp** neben die Auswahl beendet sie.
- **Pfeile** haben eine **ausgefüllte Spitze**, deren Größe immer proportional zur Strichstärke ist.
- **Formen:** Linie, Pfeil, Doppelpfeil, Kurve, Kurvenpfeil, Rechteck, Ellipse, Dreieck, Raute,
  Koordinatensystem. Dazu Linienfarbe und -breite und eine **Füllung mit Deckkraft**. Füllungen sind
  standardmäßig durchsichtig, Linien und Text darunter bleiben sichtbar.
- **Laserpointer:** Ein farbiger Punkt mit kurzer Spur zeigt auf Dinge. Es wird nichts gespeichert.
- **Zoom-Sperre:** Finger verschieben und zoomen die Seite nicht mehr.
- **Lesemodus:** Nichts lässt sich versehentlich verändern.

## Schreibgefühl

- **Schnelles Schreiben** (Standard an): Der entstehende Strich wird direkt in den angezeigten Bildpuffer
  gezeichnet (androidx.graphics „Front Buffer“). Für Bleistift und Textmarker sagt eine
  Bewegungsvorhersage (androidx „Motion Prediction“) das nächste Stück voraus. Beides verkürzt die
  Verzögerung zwischen Stiftspitze und Strich. Flackert etwas, lässt es sich in den Einstellungen
  ausschalten.
- **Stiftvorschau:** Schwebt der S Pen über der Seite, zeigt ein Punkt Farbe und Größe des Stifts bzw.
  den Radierkreis (S-Pen-Taste gedrückt = Radierer).
- Ein Finger verschiebt, **zwei Finger zoomen und verschieben gleichzeitig**. Hebt man einen Finger ab, geht
  das Verschieben mit dem anderen nahtlos weiter. Loslassen in der Bewegung lässt die Seite **auslaufen**
  wie in Samsung Notes. Mit Zoom-Sperre verschieben nur zwei Finger, ohne Zoom. Kein Doppeltipp-Zoom (ein
  versehentlicher Doppeltipp mit dem Handballen ließ die Seite sonst nach oben springen).
- Ändert sich die Größe der Zeichenfläche (Tastatur, Systemleisten im Vollbild, Drehen), bleiben Ausschnitt und
  Zoom stehen.
- **Zoom von 50 % bis 600 %** wie in Samsung Notes, beim Zoomen zeigt eine Anzeige oben den Prozentwert.
- Der Strich läuft schon beim Schreiben als glatte Kurve (wie der fertige Strich), ohne Ecken.
- **Füller, Pinsel, Kalligrafie:** Der Strich ist eine Fläche mit fließender Breite statt vieler Stücke – keine
  Stufen mehr. Der Stiftdruck wird geglättet, damit die Breite nicht zittert. Für Samsung Notes werden die
  Breitenstufen feiner aufgeteilt als vorher.
- Der Radierer prüft nur noch Striche in seiner Nähe und rechnet nichts neu – er läuft auch auf vollen
  Seiten flüssig. „Nur Textmarker radieren“ gilt auch für die S-Pen-Taste.
- Handballen werden ignoriert.

## Stift-Pop-up

S Pen über der Seite schweben lassen und die **Stifttaste kurz drücken**: Über der Stiftspitze springt ein kleines
Glas-Pop-up auf – in einer Zeile die Favoriten-Stifte (ohne Favoriten: Kugelschreiber, Füller, Bleistift), Stift,
Textmarker, Radierer, Auswahl, Rückgängig und die vier Farben. Antippen wählt und schließt. Abschaltbar in den
Einstellungen.

Samsungs eigenes Menü auf der Stifttaste („Air Command“) gehört zum System. Öffnet sich das statt des
Pop-ups, in den Galaxy-Einstellungen unter **Erweiterte Funktionen → S Pen → Air Command** „Mit Stifttaste
öffnen“ ausschalten.

## Objekte-Bibliothek

Wie die „Elemente“ in GoodNotes: Häufig gebrauchte Zeichnungen (Atommodell, Koordinatensystem, Pfeil-Schema,
Stempel …) einmal speichern und immer wieder einfügen – auch in anderen Skizzen.

- **Speichern:** Mit der Auswahl etwas markieren → in der Aktionsleiste **„Als Objekt speichern“** → Name.
  Oder im Objekte-Menü „+ Auswahl speichern“.
- **Einfügen:** Symbol **Objekte** in der Leiste → Objekt antippen. Es erscheint in der Mitte der sichtbaren
  Seite, ist gleich ausgewählt und lässt sich verschieben, drehen und in Breite und Höhe ziehen.
- **Lange drücken** auf ein Objekt: umbenennen oder löschen. Zuletzt benutzte Objekte stehen vorn.
- Eingefügte Objekte sind normale Striche und Formen und kommen ganz normal nach Samsung Notes.

## Notizzettel

Symbol **Notizzettel** in der Leiste: Ein farbiger Zettel erscheint in der Mitte, dazu ein Fenster für Text
und Farbe (sechs Zettelfarben). Auf den Zettel kannst du außerdem mit dem Stift schreiben oder zeichnen.

- Zettel antippen (Auswahl): Alles, was darauf liegt, gehört dazu – verschieben, drehen und skalieren geht
  zusammen. In der Aktionsleiste: **„Notizzettel bearbeiten“** für Text und Farbe.
- **In Samsung Notes** kommt der Zettel als farbige Fläche mit Rahmen, Text und deiner Handschrift an.
  Ein echter Samsung-Notizzettel ist nicht möglich: Eine Beispielnotiz zeigte, dass Samsung Notizzettel
  nicht als eigenes Objekt in der Notizdatei speichert (der Text stand dort als normaler Notiztext).

## Lineal und Geodreieck

Symbol **Lineal** in der Leiste → Aus · Lineal · Geodreieck. Beide liegen wie echte Zeichengeräte auf der
Seite (Lineal 30 cm mit mm-Skala, Geodreieck 16 cm mit cm-Skala und Winkelskala) und zoomen mit.

- **Ein Finger** auf dem Gerät verschiebt es, **zwei Finger** drehen es. Bei 0°, 15°, 30° … rastet es mit
  kurzer Vibration ein. Der Winkel steht auf dem Gerät.
- **Stift an einer Kante ansetzen** (auf dem Gerät oder knapp daneben): Der Strich läuft genau an der Kante
  entlang, auf der Außenseite. Beim Geodreieck gehen alle drei Kanten.
- Lineal und Geodreieck werden nicht exportiert.

## Seiten

- **Seitenleiste** (Seiten-Symbol oben rechts): alle Seiten als Vorschau in einer Spalte links. Antippen springt
  zur Seite und wählt sie aus, lange drücken wählt mehrere. Unten: Seite dahinter einfügen, nach oben/unten
  schieben, löschen und **„Vorlage & Papier“** – die Vorlage gilt dann **nur für die gewählten Seiten**
  (ohne Auswahl für alle). So hat jede Seite ihre eigene Vorlage, auch eigene Bild-Vorlagen.
- **Mehrere Seiten** untereinander. „+ Seite hinzufügen“ steht unter der letzten Seite, im Seiten-Menü
  und im Menü ⋮. „Entfernen“ löscht die letzte Seite (mit Rückfrage, wenn etwas darauf steht).
- **Seitenstil** wie in Samsung Notes: **Einzelne Seiten** (mit Abstand) oder **Endlos scrollen** (eine
  durchgehende Seite, die beim Weiterschreiben unten von selbst wächst).
- **12 Seitenvorlagen:** Leer, Kariert, Liniert, Punkte, Kariert fein, Liniert eng, Mit Rand, Cornell,
  Notenlinien, Millimeter, Iso-Punkte, Checkliste. Die Vorlage ist nur Hilfe in dieser App.
- **Eigene Vorlagen:** Im Seiten-Menü unter „Eigene Vorlagen“ → „Hinzufügen“ ein Bild oder eine PDF wählen
  (erste Seite). So kommen auch **Vorlagen aus Samsung Notes** herein: dort eine leere Seite mit der Vorlage
  als PDF teilen und hier hinzufügen. Lange drücken entfernt eine eigene Vorlage. Eigene Vorlagen sind nur
  in dieser App sichtbar und werden nicht nach Samsung Notes übertragen.
- **Papierfarbe:** sechs helle Farben. Sie wird auch an Samsung Notes übergeben.
- **Vorlage mitnehmen** (Einstellungen, Standard an): Kariert, liniert, Rand, Cornell, Millimeter und
  Notenlinien kommen als dünne, helle Hilfslinien nach Samsung Notes, je Richtung **ein** Strich, damit
  man sie dort mit einem Griff auswählen oder löschen kann. Punktraster und Checkliste lassen sich so nicht
  übertragen. Samsungs eigene Vorlagen kann die Datei nicht setzen.
- Hoch- oder Querformat. Beim Wechsel bleibt jedes Element auf seiner Seite.
- **Einzelne Seiten weitergeben:** In der Seitenleiste eine oder mehrere Seiten wählen. Dann erscheinen
  **„Seite an Samsung Notes“** (nur diese Seiten als eigene Notiz) und **„Als Bild kopieren“**.

## Einstellungen

Menü ⋮ → **Einstellungen** (aufgebaut wie die One-UI-Einstellungen): Schnelles Schreiben, Stiftvorschau,
Mit Finger zeichnen, Formen automatisch korrigieren, Gerade Textmarker-Linien, Seitenstil, Papierfarbe,
Position der Werkzeugleiste, Hinweis nach dem Öffnen in Samsung Notes, Formen als Samsung-Formen (Test)
und Infos zur App.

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
- **Schreibfeld:** Ein großes Feld unten zum bequemen Schreiben. Nach einer kurzen Pause wird das
  Geschriebene verkleinert an die blaue Markierung auf der Seite übertragen. Seite antippen setzt die
  Position. Dazu gibt es Leerzeichen und Neue Zeile.

## Nach Samsung Notes übertragen

1. **In Samsung Notes öffnen** (Blatt-mit-Pfeil-Symbol oben) erzeugt eine Samsung-Notes-Datei
   (`.sdocx`) und öffnet sie dort als neue Notiz. Jede Seite wird eine eigene Seite in Samsung Notes
   (leere Seiten am Ende fallen weg), mit der gewählten Papierfarbe.
2. In Samsung Notes mit dem Lasso auswählen, kopieren und in die Ziel-Notiz einfügen.

Jede übertragene Skizze liegt zusätzlich unter **Download/Skizzenblock**. Falls Samsung Notes sich
nicht direkt öffnen lässt: In **Eigene Dateien** in diesen Ordner gehen und die Datei antippen.

| In der App | In Samsung Notes |
|---|---|
| Kugelschreiber | Stift (InkPen2), gleiche Breite |
| Füller, Pinsel, Kalligrafie | Stift-Striche in Stücken mit je eigener Breite |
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

## Aus Samsung Notes übernehmen

Samsung-Notes-Dateien (`.sdocx`) lassen sich hier öffnen und weiterbearbeiten:

- In Samsung Notes die Notiz **teilen** → „Samsung Notes-Datei“ → **Skizzenblock** wählen, oder
- eine `.sdocx` in „Eigene Dateien“ mit **„Öffnen mit“ → Skizzenblock** öffnen, oder
- auf der Startseite **„Samsung-Notes-Datei öffnen“** antippen und die Datei wählen.

Samsung Notes speichert Notizen nicht als Dateien, darum erscheinen sie in der Dateiauswahl erst, nachdem
man sie über „Teilen“ oder „Speichern“ als Samsung-Notes-Datei abgelegt hat. Während des Öffnens erscheint
„Samsung-Notes-Datei wird geöffnet …“; klappt es nicht, sagt ein Dialog, woran es lag.

Daraus wird eine neue Notiz (Name = Dateiname). Jede Samsung-Seite wird eine Seite, die Seitenbreite wird
auf die App umgerechnet. Übernommen werden die **handschriftlichen Striche** mit Farbe und Breite, so nah
an Samsung Notes wie bekannt:

- **Stift:** Samsung macht ihn beim schnellen Schreiben bis auf etwa die Hälfte schmaler (gemessen, nicht
  der Druck zählt, sondern das Tempo). Das wird aus den Zeitstempeln nachgebildet.
- **Bleistift:** mit Samsungs hellerem Ton (die Körnung deckt höchstens ~73 %).
- **Textmarker:** mit Samsungs Durchsichtigkeit. **Pinsel/Füller:** mit Druck. **Schrägfeder:** Kalligrafie.
- **Papier:** Samsungs Papier-Datei (PDF/Bild) wird als eigene Vorlage übernommen, die Seiten sehen also aus
  wie dort.
- Sehr dicht abgetastete Striche werden unsichtbar ausgedünnt, damit lange Notizen flüssig bleiben.

**Nicht** übernommen werden bisher **Bilder**, getippter Text, Sprachaufnahmen und Samsungs eigene Formen.
Wie Samsung Bilder in der Datei ablegt, ist nicht dokumentiert. Dafür braucht es eine Beispieldatei.

**Als Bilder speichern** (Menü ⋮ oder Seitenleiste): Seiten als PNG in die Galerie (Bilder › Skizzenblock),
mit Papier und Vorlage.

**Kopieren und in Samsung Notes einfügen:** Samsung Notes kopiert seine eigenen Striche in einem internen,
nicht dokumentierten Format. Von anderen Apps nimmt es (soweit bekannt) nur Bilder und Text an. Darum geht als bearbeitbare Striche nur der Weg über die Datei („In Samsung Notes öffnen“ bzw. „Seite an
Samsung Notes“). Dort per Lasso auswählen, kopieren und in die Ziel-Notiz einfügen. „Als Bild kopieren“
fügt die Seiten direkt ein, aber als Bild.

## Grenzen

- **Nicht auf einem echten Gerät getestet.** Geprüft wurde mit automatisierten Tests: Dateiformat und
  Prüfsummen, Vergleich mit Byte-Beispielen aus echten Samsung-Notes-Dateien, Formerkennung, Füllung,
  Text, Bedienung mit simuliertem S Pen inklusive Halten, Auswahl, Radierer, Laser, Zoom-Sperre,
  Lesemodus und Schreibfeld, dazu Bildschirmfotos.
- **Neu und unsicher:** Wie Samsung Notes den Textmarker (Marker3) und als Form markierte Striche
  darstellt, beruht auf dem rekonstruierten Dateiformat. Die Feldanordnung stimmt mit Samsungs
  Beispieldateien überein, gezeigt wurde es auf einem Gerät aber nicht. Dasselbe gilt für **mehrere
  Seiten** und die **Papierfarbe** in der Datei.
- **Schnelles Schreiben** nutzt eine Grafik-Schnittstelle, die es in Tests ohne Gerät nicht gibt. Dort
  wurde nur der normale Weg geprüft. Bei Problemen in den Einstellungen ausschalten.
- Die Symbole sind eigene, im Stil von Samsung Notes gezeichnet. Samsungs Grafiken dürfen nicht
  verwendet werden.
- **Import aus Samsung Notes** wurde nur mit selbst erzeugten Dateien und zwei echten Samsung-Dateien
  **ohne** Handschrift geprüft. Wie zuverlässig echte Handschrift aus Samsung Notes (andere Stifte, ältere
  Dateiversionen) gelesen wird, ist offen. Unbekannte Inhalte werden übersprungen statt abzustürzen.
- Tastatur-Text, Bilder und KI-Funktionen von Samsung Notes gibt es nicht. Sie wären durchgestrichen
  bzw. lassen sich nicht als Striche übertragen.
- Keine Berechtigungen, kein Internet. Die Handschrifterkennung wurde entfernt.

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

- Schnelles Schreiben: AndroidX Graphics (Low Latency) und AndroidX Input Motion Prediction.
- Samsung-Notes-Writer: Kotlin-Portierung von [drawconvert](https://github.com/AZP3001/drawconvert)
  (MIT), siehe `src/main/assets/licenses/drawconvert-MIT.txt`.
- Einstrichige Schrift „EMS Readability“ (SIL Open Font License), siehe
  `src/main/assets/licenses/EMS-Readability-OFL.txt`.
