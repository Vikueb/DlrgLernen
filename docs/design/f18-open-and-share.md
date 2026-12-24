# F.18 Dateien per „Teilen“ und „Öffnen mit“ öffnen

Stand: 24.12.2026

## Ziel

Eine Deck-Datei (JSON) oder ein Dokument (PDF, TXT, MD) lässt sich aus einer anderen App an DLRG Lernen teilen
(`ACTION_SEND`, eine Datei) oder im Dateimanager mit „Öffnen mit“ öffnen (`ACTION_VIEW`). Die App nutzt danach
dieselben Abläufe wie „+“ → „Deck-Datei importieren“ / „Deck aus Dokument erstellen“ bzw. „Unterlage hinzufügen“.

## Verhalten

1. **Annahme** (`IncomingFileIntent`): nur `ACTION_VIEW` mit `data` oder `ACTION_SEND` mit `EXTRA_STREAM`
   (als `Uri`-Extra oder als erstes `ClipData`-Element), nur Schema `content`. Alles andere (`file://`, `http`,
   fehlende Daten, `ACTION_SEND_MULTIPLE`) → Hinweis „Diese Datei kann DLRG Lernen nicht öffnen.“ Der Launcher-Start
   (`MAIN`) wird ignoriert.
2. **Erkennung nach Inhalt** (`ContentIncomingFileClassifier`, höchstens 1 KiB gelesen): `%PDF-` → Dokument;
   NUL-Bytes oder leer → nicht unterstützt; erstes Zeichen nach BOM und Leerraum `{` → Deck-Datei; sonst Text →
   Dokument. MIME-Typ und Name des Absenders werden nicht ausgewertet. Grenzen (Größe, Seiten, UTF-8) prüfen danach
   die bestehenden Leser (`DeckFileReader` über den Import, `SourceReader`).
3. **Deck-Datei** → direkt der Import-Bildschirm (`ImportRoute`) mit Vorschau und Erweitern/Ersetzen/Updaten.
4. **Dokument** → Dialog „Datei öffnen“: „Deck aus Dokument erstellen“ (öffnet `GenerateRoute` mit der Datei) oder
   „Als Unterlage zu einem Deck hinzufügen“ (Deck-Auswahl, dann `DeckDocuments.add` wie im Deck-Menü, inkl. der
   PDF-Regel ab Android 15; Ergebnis im Dialog mit denselben Texten wie die Snackbar der Deck-Liste) oder „Abbrechen“.
5. **Unterbrochene Erstellung (Nachtrag 24.12.):** Es kann nur eine Erstellung geben. Ist eine gespeichert, erklärt
   der Dialog das mit ihren Angaben („Es gibt eine unterbrochene Erstellung („Titel“, 2 von 5 Abschnitten fertig). Es kann
   immer nur eine Erstellung geben.“; ist der Speicher nicht lesbar, ein allgemeiner Satz) und bietet statt
   „Deck aus Dokument erstellen“ (keine ausgegrauten Knöpfe, sie scheitern an der Kontrastprüfung):
   - „Unterbrochene fortsetzen“: die geteilte Datei wird nicht verwendet, es öffnet sich der bestehende
     Fortsetzen-Ablauf (`GenerateRoute(dlrg-job:resume)`).
   - „Unterbrochene verwerfen und neu beginnen“: erst die bestehende Rückfrage „Erstellung verwerfen?“ (gleicher Text
     wie in der Deck-Liste), dann `GenerationJobStore.discard()` und der Erstellen-Bildschirm mit der Datei. Schlägt das
     Verwerfen fehl, eine Meldung, nichts wird geöffnet.
   - „Als Unterlage zu einem Deck hinzufügen“ und „Abbrechen“ wie bisher.
   Schritt und URI liegen im `SavedStateHandle`: Nach Prozesstod kommt die Rückfrage wieder bzw. – wenn schon verworfen
   wurde – öffnet sich der Erstellen-Bildschirm.
   **Läuft gerade eine Erstellung** (Erstellen-Bildschirm im Back-Stack), gibt es nur den Hinweis „Es läuft schon eine
   Erstellung. Schließe sie zuerst.“ und kein Verwerfen: Die laufende Erstellung gehört dem `GenerateViewModel`, das
   während des Laufs Fortschritt schreibt; ein Verwerfen von außen würde mit diesen Schreibvorgängen konkurrieren, und
   einen sicheren Abbruch von außen gibt es nicht. Abbrechen geht im Erstellen-Bildschirm selbst.
6. **Kalt-, Warmstart, Prozesstod:** `MainActivity` übergibt den Intent in `onCreate` (nur ohne gespeicherten Zustand)
   und in `onNewIntent` an `IncomingFileViewModel` (Launch-Modus bleibt `standard`: Dateimanager starten meist eine
   eigene Instanz in ihrem Task, deren Zustand von einer offenen App-Instanz getrennt ist; `onNewIntent` greift, wenn
   der Absender `SINGLE_TOP` setzt); dessen Zustand (Phase + URI) liegt im `SavedStateHandle`. Der
   Dialog liegt über dem aktuellen Bildschirm, Import und Erstellen öffnen sich darüber; Zurück führt zum vorherigen
   Bildschirm (Lernen, Erstellung usw. bleiben erhalten). Eine neue Datei ersetzt eine noch offene Rückfrage.

## Bedrohungsmodell

| Bedrohung | Maßnahme |
|---|---|
| Fremde App schickt `file://` oder eine URI auf private Dateien | nur `content://`; die bestehenden Leser lehnen anderes ebenfalls ab |
| Gefälschter MIME-Typ oder Dateiname | Erkennung nach Inhalt; Name nur bereinigt angezeigt (bestehende Leser), nie geloggt |
| Riesige oder kaputte Datei (DoS) | Klassifizierung liest höchstens 1 KiB; danach die bestehenden begrenzten Leser |
| Intent steuert Navigation (z. B. `dlrg-job:resume`, beliebige Routen) | nur zwei feste Ziele (`ImportRoute`, `GenerateRoute`) mit einer `content://`-URI; keine Extras werden als Route gelesen |
| Unbemerkte AI-Anfrage | Ankunft sendet nichts; Erstellen startet erst nach „Karten erstellen“ im normalen Ablauf, Unterlagen bleiben lokal |
| Überschreiben einer unterbrochenen Erstellung | nur nach ausdrücklicher Rückfrage „Erstellung verwerfen?“; laufende Erstellung nie (Punkt 5) |
| Dauerhafter Zugriff | kein `takePersistableUriPermission`, keine Speicher-Berechtigung; gelesen wird innerhalb der Intent-Freigabe (PDF als private Kopie wie bisher) |
| Weitere exportierte Komponenten | nur `MainActivity` mit `MAIN`/`VIEW`/`SEND`-Filtern, `taskAffinity=""` bleibt |

Bekannte Grenze: Nach Prozesstod bleibt die URI-Freigabe an der Activity-Instanz erhalten; widerruft der Absender sie
vorher, melden die Leser „nicht lesbar“.

## Intent-Filter

MIME-Typen aus `FileTypes` (eine Quelle für Picker und Filter, Abgleich per Robolectric-Test gegen das Manifest):
`application/json`, `application/pdf`, `text/plain`, `text/markdown`, `text/x-markdown`. Bewusst nicht
`application/octet-stream` (der Picker bietet ihn an, weil manche Apps JSON so melden), sonst stünde die App bei jeder
unbekannten Datei in „Öffnen mit“.
