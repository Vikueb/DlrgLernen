# Automatische Accessibility-Checks (F.15)

Anlass: Der TalkBack-Test im Emulator (API 37, Maus und Tastatur) war unzuverlässig: ein Berechtigungsdialog von
TalkBack blockierte die Eingabe, Zwei-Finger-Scrollen geht mit der Maus nicht, und Alt+Pfeil schien „Aus Dokument
erstellen“ nicht zu scrollen. Ersatz: automatische Checks im normalen Build (ohne Emulator) plus ein TalkBack-Test
auf einem echten Gerät (offen).

## Werkzeug

Geprüft (Stand 12/2026):

- **Compose `ui-test-junit4-accessibility`** (`enableAccessibilityChecks()`, `tryPerformAccessibilityChecks()`), seit
  Compose 1.8: <https://developer.android.com/develop/ui/compose/accessibility/testing>. In 1.13.1 schreibt
  `enableAccessibilityChecks` unter Robolectric nur die Warnung „Accessibility checks are currently not supported by
  Robolectric“ ins Log; ein Probelauf mit einem `IconButton` ohne Beschriftung lief grün. Nur auf Gerät/Emulator
  brauchbar, also nicht für CI.
- **Roborazzi `roborazzi-accessibility-check`** (`checkRoboAccessibility`, `RoborazziATFAccessibilityChecker`):
  <https://github.com/takahirom/roborazzi/blob/main/roborazzi-accessibility-check/README.md>. Nutzt Googles
  Accessibility Test Framework (ATF 4.1.1, <https://github.com/google/Accessibility-Test-Framework-for-Android>)
  auf der Robolectric-Ansicht samt Bild (für Kontraste). Der Probelauf mit dem unbeschrifteten `IconButton` schlug
  wie erwartet mit `SpeakableTextPresentCheck` fehl.

**Entscheidung: Roborazzi.** Läuft auf Robolectric im bestehenden `ScreenshotTest`, also in `./gradlew build` und CI,
und verwendet dieselbe Roborazzi-Version wie die Screenshots.

## Umsetzung

- `ScreenshotTest` rendert jeden Zustand über `createComposeRule` und prüft ihn nach jeder Aufnahme mit
  `AccessibilityChecks` (hell und dunkel). Die Bilder blieben dabei pixelgleich.
- Preset `AccessibilityCheckPreset.LATEST`, Fehler ab **Warning** (Kontrast ist bei ATF eine Warnung); INFO-Ergebnisse
  (z. B. gleicher Text in Fortschrittsbalken und Überschrift) brechen nicht ab.
- `AccessibilityChecksTest` prüft das Gate selbst: ein unbeschrifteter `IconButton` muss fehlschlagen, ein
  `OutlinedTextField` muss in beiden Themes bestehen.
- Grenzen: Geprüft wird nur, was im Fenster des Tests liegt; Bottom Sheets und Dialoge sind eigene Fenster (das
  Sheet „Lernoptionen“ ist deshalb als Inhalt aufgenommen). Was außerhalb des Bildes liegt, hat keinen Kontrast-Check;
  dafür gibt es die hohen Varianten (`generate_gemini`, `deck_options` …).

## Befunde und Behebung

| Check | Wo | Behebung |
|---|---|---|
| TextContrastCheck 4,22:1 | Textknöpfe (`primary` `#E30613`) auf `surfaceContainer`: Deck-Karten, Chat-Leiste | `primary` hell → `#C8000F` (siehe `phase3-ui.md` 1.1) |
| TextContrastCheck 3,78:1 | Textknöpfe auf `secondaryContainer`: Banner „Erstellung unterbrochen“ | dto. (jetzt 4,69:1) |
| DuplicateSpeakableTextCheck | „Karten“, „Lernoptionen“ (und „Lernen“) auf jeder Deck-Karte | Knöpfe werden mit Deck gelesen: „Lernen: San A“ (sichtbare Beschriftung zuerst, Voice Access findet sie weiter) |
| SpeakableTextPresentCheck | 1-dp-Statusknoten im Chat (Live-Region) mit leerer Beschreibung im Ruhezustand | ohne Status keine Beschreibung |
| TextContrastCheck 3,87–4,37:1 | `OutlinedTextField` (Titel, Bereich, Chat-Eingabe) | **Fehlalarm, gezielt unterdrückt**: ATF schätzt die Textfarbe als häufigste Nicht-Hintergrundfarbe, das ist der Rahmen (`outline`); der Text ist `onSurface` (> 13:1). Unterdrückt nur `TextContrastCheck` auf `EditText` mit geschätzter Vordergrundfarbe = `outline` (`AccessibilityChecks.kt`) |

Keine Befunde zu Touch-Zielen (< 48 dp), Beschriftungen von Symbolen, Klick-Zielen ohne Rolle oder Fokus-Reihenfolge.

## Erreichbarkeit langer Seiten

Compose-Tests (Robolectric) zeigen für lange Seiten, dass das letzte Bedienelement im Semantikbaum liegt (TalkBack
erreicht es also linear), in einem scrollbaren Container steckt und `performScrollTo()` es sichtbar macht:
„Karten erstellen“ (Setup), Chat-Eingabe und „Senden“ (feste Leiste unter der Liste, nicht in ihr; die erste
Nachricht lässt sich zurückscrollen), Ende der Deck-Liste (Knöpfe des letzten von 12 Decks und Hinweis-Text; die
`LazyColumn` bietet `ScrollToIndex`), Einstellungen („Dunkel“ und Hinweis-Text) – jeweils mit 200 % Schrift. Alle
bestanden ohne Änderung.

Prüfung des `verticalScroll` in „Aus Dokument erstellen“: kein verschachteltes Scrollen, kein eigenes `focusable`,
keine feste untere Leiste im Setup (nur in der Prüfung, dort über `Scaffold`-Padding). **Gefunden:** Der `Scaffold`
nutzte die Standard-Insets ohne Tastatur. Bei Edge-to-Edge verkleinert `adjustResize` das Fenster nicht mehr; mit
offener Tastatur (Titel bearbeiten) lag das Ende der Spalte unter der Tastatur, „Karten erstellen“ ließ sich nicht
darüber scrollen. Jetzt `contentWindowInsets = WindowInsets.safeDrawing` wie im Chat (Test mit simulierter
Tastatur, `GenerateScreenTest`). Ob das Alt+Pfeil-Verhalten im Emulator daran lag, ist offen; TalkBack auf echtem
Gerät prüfen. Gleiches Muster, nicht geändert: API-Schlüssel (Eingabefeld oben, darunter nur Hinweise) und
Kartenbrowser (Suche oben, Liste darunter) – bei Bedarf ebenso `safeDrawing`.

## Bottom Sheets (F.16)

Material 3 beschriftet den Scrim von `ModalBottomSheet` mit `close_sheet` aus Compose UI (privat); die deutsche
Übersetzung lautet „Tabelle schließen“. Eine API für das Label gibt es nicht (ohne Scrim fehlen Abdunkeln und
Schließen per Tippen daneben). Die App überschreibt die Ressource in `values-de` (die `values-de` einer Bibliothek
schlägt sonst die deutschen Standardtexte der App) und in `values` mit „Menü schließen“;
`tools:ignore="PrivateResource,UnusedResources"` am Eintrag und `MissingTranslation` für die nur deutsche
`values/strings.xml`, jeweils begründet. Test: `DecksScreenTest` mit `qualifiers = "de"`. Der Ziehpunkt heißt
korrekt „Ziehpunkt“, seine Aktionen „Ansicht am unteren Rand schließen/maximieren“; unverändert.
