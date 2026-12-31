# Suche als Popout: Änderungen zum Gegenprüfen

Arbeitsdokument für diesen Fork, nicht für einen Pull Request gedacht. Beschreibt alle Commits der Tabelle,
verglichen mit dem offiziellen Stand `2da96cd8` (6.0.0).

Alles hier ist ein **Vorschlag zum Ausprobieren**. Abschnitt 4 listet auf, was fehlt oder ungeprüft ist.

## 1. Überblick

| # | Commit | Was | Art |
|---|---|---|---|
| 1 | `88e70514` | Suchquellen laufen parallel, Warte-Anzeige | Technik |
| 2 | `0ccf3a06` | Suche ist ein Overlay, jede Seite kann ihre eigene haben | Aufbau |
| 3 | `8bc39b00` | Suche hat ihre eigene Foto-Auswahl | Fehler |
| 4 | `9d374799` | Geschlossene Suche räumt auf | Leistung |
| 5 | `18b22d60` | KI-Modell nur einmal im RAM, wird bei Speichermangel frei | Leistung |
| 6 | `663533ab` | Hilfe nutzt dieselbe Suche | Aufbau |
| 7 | `698af649` | Runde Lupe überall an derselben Stelle | Aussehen |
| 8 | `e03dc054` | Inseln auf unscharfem Hintergrund, Suchfeld unten | Aussehen |
| 9 | `723f9b72` | Keine Lücke mehr über der Tastatur | Fehler |
| 10 | `c9350387` | Weiche Kanten oben und unten, Auswahlleiste sitzt richtig | Aussehen |
| 11 | `f7f2b28a` | Startseite der Suche passt auf einen Bildschirm | Aussehen |

Nur das Aussehen zurücknehmen: 11, 10, 9 und 8 in dieser Reihenfolge mit `git revert`, danach bei Bedarf 7.
1 bis 6 funktionieren auch ohne den Rest.

## 2. So ist die Suche aufgebaut

- `SearchOverlayController` merkt sich, welche Suche offen ist und zu welcher Seite sie gehört.
- `SearchOverlay` zeichnet sie einmal über allen Seiten, unter dem Foto-Viewer.
- `SearchSheet` (core/ui) ist das Aussehen: Hintergrund, Suchfeld, Inhalt. Fotos, Einstellungen,
  Hilfe und die Web-Vorschau nutzen es gemeinsam.
- `SearchViewModel` führt die Foto-Suche aus und fragt alle `SearchSource` gleichzeitig.

Häufige Aufgaben:

| Aufgabe | Was zu tun ist |
|---|---|
| Seite bekommt eigene Foto-Suche | eine Zeile in der Seite: `ProvideSearch(name, fotos)` |
| Suche von irgendwo öffnen | `Screen.SearchScreen()` aufrufen oder `LocalSearchOverlay` |
| Neues durchsuchbar machen | eine `SearchSource` schreiben und in `SearchViewModel` eintragen |
| Suche ohne Fotos | neuer `SearchKind`, Inhalt in `SearchOverlay` |

## 3. Die Änderungen einzeln

### 1. Suchquellen laufen parallel (`88e70514`)
- **Vorher:** eine lange Funktion, eine Quelle nach der anderen.
- **Jetzt:** Treffer vom Gerät erscheinen sofort, KI und Server kommen dazu. Eine Anzeige sagt, worauf
  noch gewartet wird. Fällt eine Quelle aus, bleiben die anderen Treffer stehen.
- **Prüfen:** `SearchEngineTest`, `NameMatchTest`. Beim Namen zählen jetzt Datei, Album, Ordner, Datum
  und Typ statt des ganzen Objekts als Text. Damit fallen auch zufällige Treffer weg.

### 2. Suche als Overlay (`0ccf3a06`)
- **Vorher:** zwei eigene Seiten (Fotos, Einstellungen).
- **Jetzt:** ein Overlay. Wer aus den Treffern ein Album öffnet und zurückgeht, landet wieder in den Treffern.
- **Prüfen:** `SearchOverlayControllerTest`, `MediaViewerOverlayControllerTest`. `MediaLayer` sagt dem
  Viewer, ob das Foto von der Seite oder aus der Suche kam, damit es an die richtige Stelle zurückfliegt.

### 3. Eigene Auswahl (`8bc39b00`)
- **Vorher:** Wer Treffer auswählte, wählte sie auch auf der Seite dahinter aus.
- **Jetzt:** Jede Suche hat ihren eigenen `MediaSelector`.

### 4. Aufräumen beim Schließen (`9d374799`)
- **Vorher:** Die Treffer blieben im RAM, und die Seite wurde weiter beobachtet, bis zur nächsten Suche.
- **Jetzt:** Die Suche endet, sobald sie ausgeblendet ist.
- **Prüfen:** `RunPhotoSearch` in `PhotoSearch.kt`, `SearchViewModel.end`.

### 5. KI-Modell (`18b22d60`)
- **Vorher:** bis zu 174 MB, einmal geladen und nie freigegeben, für Kategorie-Vorschauen sogar doppelt.
- **Jetzt:** ein gemeinsames Exemplar. Meldet Android Speichermangel, wird es freigegeben und bei der
  nächsten KI-Suche neu geladen. Nur kurz die App zu wechseln gibt es nicht frei.
- **Prüfen:** `SearchSessions` in `SearchVisionHelper.kt` zählt, wer das Modell gerade benutzt. Eine
  laufende Suche darf es nie verlieren.

### 6. Hilfe (`663533ab`)
- **Vorher:** eigenes Suchfeld mitten in der Hilfe, fast derselbe Index wie bei den Einstellungen.
- **Jetzt:** dieselbe Popout-Suche. `HelpSearchScope` legt fest, was durchsucht wird und was oben steht.
  In der Hilfe sind das weiterhin auch Schnellaktionen und der Changelog.

### 7. Runde Lupe (`698af649`)
- **Vorher:** Such-Knopf in der oberen Leiste, auf jeder Seite anders gelöst.
- **Jetzt:** dieselbe runde Lupe wie neben den Tabs. Beim Öffnen einer Seite gehen nur die Tabs weg.
- **Weniger Abweichung vom Original:** `GalleryPageTopBar` ist wieder genau wie im Original,
  `CategoryViewScreen` und `PersonDetailScreen` sind es bis auf Aufruf und Import.
- **Kontrovers:** Der Such-Knopf oben in den Einstellungen ist weg. Der Hilfetext dazu ist angepasst.
- **Prüfen:** `showSearchButton` in `AppBar.kt`, `hasOwnSearch` und `open` im Controller.

### 8. Inseln (`e03dc054`)
- **Vorbild:** die Info-Leiste im Foto-Viewer. Sie hat genau einen Blur für die ganze Fläche, alles darauf
  ist nur eine halbtransparente Farbe. Die Suche macht es genauso (`HazeMaterials.thin`).
- **Farbregel:** Hintergrund `surfaceContainerHighest`, Inseln `surface` mit 75 % (`GalleryGlass.island`).
  Dunkel und AMOLED: Hintergrund etwas heller als die Inseln. Hell: etwas dunkler.
- **Suchfeld:** unten, wo die Lupe war. Die Lupe wächst hinein und schrumpft beim Schließen zurück.
- **Tastatur:** Listen bleiben über ihr. Das Fotoraster ignoriert sie, damit es nicht neu berechnet wird.
  Sobald gesucht wurde, geht sie zu.
- **Blur aus:** glatte Farben, nichts scheint durch.
- **Prüfen:** `SearchSheet.kt`, `SearchField.kt`. In `AppBar.kt` ist die Seite jetzt eine eigene
  Blur-Quelle (`pageHazeState`), die nur arbeitet, solange die Suche offen ist.

### 9. Lücke über der Tastatur (`723f9b72`)
- **Gemeldet:** Tastatur offen, Feld leer: über der Tastatur bleibt ein leerer Streifen, etwa so hoch wie sie.
- **Ursache:** Die App sagt Android nicht, was bei offener Tastatur passieren soll. Android schiebt dann das
  ganze Fenster hoch (`ViewRootImpl.scrollToRectOrFocus`). Das Suchfeld bewegt sich aber schon selbst mit.
  Beides zusammen ergibt die Lücke. Beim ersten Buchstaben rechnet Android neu und sie verschwindet.
- **Jetzt:** Solange die Suche zu sehen ist, bleibt das Fenster stehen (`KeepWindowStill` in `SearchOverlay.kt`).
- **Warum nicht im Manifest:** `adjustResize` für die ganze App wäre eine Zeile. Einige Seiten haben aber
  Textfelder, die sich auf das Verschieben verlassen (z. B. Backup-Assistent, Widget-Stil).
- **Geprüft:** im Android-14-Emulator einmal mit und einmal ohne die Korrektur. Ohne ist die Lücke da, mit ihr
  weg. Nach dem Schließen gilt wieder die alte Einstellung.

### 10. Weiche Kanten (`c9350387`)
- **Vorher:** Inhalt wurde unter der Statusleiste hart abgeschnitten und lief unten voll sichtbar hinter dem Feld durch.
- **Jetzt:** Er löst sich oben und unten in den unscharfen Hintergrund auf, auch bei offener Tastatur.
  Das steht einmal in `SearchSheet` (`dissolvingEnds`) und gilt für Fotos, Einstellungen und Hilfe.
- **Mit behoben:** Die Auswahlleiste in den Treffern lag zu tief, in der Gestenleiste. Sie hat jetzt einen
  eigenen Platz im `SearchSheet` (`overlay`).

### 11. Kompaktere Startseite (`f7f2b28a`)
- **Dateitypen, Modi und Gruppen** waren drei Abschnitte mit großen Kacheln. Jetzt eine Reihe Chips mit Anzahl.
- **Kategorien und Orte** hatten zwei verschiedene Karten. Jetzt eine gemeinsame, kleinere (`SearchPhotoCard`)
  mit dem Namen auf dem Foto.
- **Preis dafür:** Weiter hinten liegende Typen sieht man erst nach seitlichem Wischen.
- Die Texte `special_modes` und `media_groupings` werden nicht mehr benutzt. Sie sind noch da, weil es sie in
  vielen Sprachen gibt.

## 4. Was fehlt oder ungeprüft ist

**Im Android-14-Emulator angesehen:** Suche öffnen, tippen, suchen, Treffer auswählen, schließen.

**Auf einem echten Gerät noch zu prüfen (sonst nur Web-Vorschau oder nur kompiliert)**
- Wie sich 9 bis 11 anfühlen, vor allem die Bewegung mit der Tastatur. Der Emulator war dafür zu langsam.
- Tablet mit seitlicher Leiste, klassische Navigationsleiste, Glas-Effekt, Blur aus.
- Suche über einen Server (Immich usw.).
- Wie flüssig der Blur auf schwachen Geräten läuft.

**Ohne automatischen Test**
- Aufräumen beim Schließen (4) und das Zählen beim KI-Modell (5). Dafür bräuchte es eine Mock-Bibliothek
  oder ein echtes Gerät, beides gibt es hier nicht.
- Tastatur und Fenster (9). Von Hand im Emulator geprüft.
- Das Verhalten der Lupe in `AppBar.kt`. Getestet ist nur, welche Suche sie öffnet.

**Bewusst weggelassen**
- Unterseiten der Einstellungen haben keine Lupe, nur die Übersicht und die Hilfe.
- Keine eigene Suche in Papierkorb, privatem Ordner, Cloud-Archiv und alten Kategorien.
- Der Umschalter „Fotos / Einstellungen / Hilfe“ aus dem Mockup.
- Neue Texte gibt es nur auf Englisch.

**Könnte stören, bitte darauf achten**
- Überschriften liegen direkt auf dem Blur. Über hellen Fotos im dunklen Theme könnten sie schlecht lesbar sein.
- In den Treffern liegen Sortierleiste und Suchfeld übereinander und brauchen unten viel Platz.
- Bei wenigen Treffern stehen die Fotos oben und das Suchfeld unten, dazwischen ist es leer.
- Die Startseite der Suche baut sich vom Suchfeld aus nach oben auf. Hat sie wenig Inhalt, ist oben Platz.
- Auf Tablets sitzt der Knopf an der Seite, das Feld aber unten.

## 5. Vor einem Pull Request

1. Zuerst den Hauptentwickler fragen, ob er die Suche als Popout überhaupt möchte.
2. Klein anfangen: 1, 4 und 5 bringen auch ohne neues Aussehen etwas. 4 baut auf 2 auf und müsste dafür
   angepasst werden.
3. `0ccf3a06` in drei Teile zerlegen: Zähler der Startseite, Overlay, Suche pro Seite.
4. Die Nachricht von `88e70514` neu schreiben. Dort steht noch „nicht kompiliert“, das stimmt nicht mehr.
5. Dieses Dokument entfernen.
