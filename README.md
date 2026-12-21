# DLRG Lernen

Android-Lernkarten-App für DLRG-Lehrgänge. Mitgelieferte Lernsätze aus den Lehrgangsunterlagen, Lernen mit
Wiederholungsplan (FSRS), Hinweise auf veraltete Inhalte mit geprüften Quellen und – optional, mit eigenem
Anthropic-API-Key – Fragen an Claude zu einzelnen Karten.

> Die App ersetzt keine Ausbildung. Im Notfall 112.

## Stand

| Bereich | Status |
|---|---|
| Lernsatz-Übersicht, Lernmodus (Karteikarte, Multiple Choice), Kartenbrowser, Statistik | fertig |
| Lernsatz Sanitätsausbildung A (434 Karten, 31 Leitlinien-Hinweise mit Quellen-Links) | fertig |
| AI-Chat zu Karten (BYOK, Claude) | fertig |
| Eigenes Material hochladen (PDF/TXT/MD/JSON), Erweitern/Ersetzen/Updaten | fertig |
| Bereiche (Sanitätswesen, Rettungsschwimmen, …) mit Filter in der Übersicht | fertig |
| Release (R8, Versionierung, Signierung) | in Arbeit |

| Übersicht | Lernmodus mit Hinweis | Kartenbrowser | Statistik |
|---|---|---|---|
| ![Übersicht](docs/screenshots/decks_light.png) | ![Lernmodus](docs/screenshots/study_light.png) | ![Browser](docs/screenshots/browser_light.png) | ![Statistik](docs/screenshots/stats_dark.png) |

Alle Screenshots (hell/dunkel) in [`docs/screenshots/`](docs/screenshots/); sie werden von Screenshot-Tests
erzeugt und in CI gegen diese Referenzen geprüft.

Plan, Fortschritt und Sicherheitskonzept: [`docs/TODO.md`](docs/TODO.md).

Ohne API-Key ist alles außer den AI-Funktionen nutzbar, auch offline.

## Build

Voraussetzungen: JDK 21, Android SDK mit Plattform 37.1 (`compileSdk 37`, `compileSdkMinor 1`).

```bash
./gradlew build          # kompiliert, Unit-Tests, Android Lint, Kover-Gate (80 %)
./gradlew spotlessApply  # ktlint-Formatierung
./gradlew installDebug   # auf Gerät/Emulator installieren
```

### Release-Build

`./gradlew assembleRelease` (läuft auch in `build`) baut mit R8 (Minify + Resource-Shrinking). Version: nur in
`build-logic/convention/src/main/kotlin/AppRelease.kt` (`AppVersion.NAME`, SemVer; versionCode =
Major · 10 000 + Minor · 100 + Patch). Signiert wird nur, wenn die Umgebungsvariablen `DLRG_KEYSTORE_FILE`,
`DLRG_KEYSTORE_PASSWORD`, `DLRG_KEY_ALIAS` und `DLRG_KEY_PASSWORD` gesetzt sind (CI-Secrets); sonst entsteht
`app-release-unsigned.apk`. Keystore und Passwörter gehören nie ins Repository.

Abhängigkeiten werden per SHA-256 verifiziert (`gradle/verification-metadata.xml`). Hinweise zum Neuerzeugen,
zu Gerätetests und zum Speicherbudget stehen in [`CLAUDE.md`](CLAUDE.md).

## Module

| Modul | Inhalt |
|---|---|
| `:app` | Compose-UI (Material 3), Navigation, Hilt-Wiring |
| `:core:domain` | reines Kotlin: Modelle, FSRS, Lernplanung, Merge-Strategien, Lernsatz-Format, AI-Port |
| `:core:data` | Room + SQLCipher, Repositories, mitgelieferte Lernsätze |
| `:core:ai` | Anbindung an die Anthropic-API (Streaming, Prompts, Fehler-Mapping) |
| `:core:security` | Android Keystore, verschlüsselte Speicherung des API-Keys |

Gemeinsame Build-Logik liegt in `build-logic/` (Convention Plugins).

## Lernsätze

- Format und JSON-Schema: [`docs/deck-format.md`](docs/deck-format.md),
  [`docs/deck-format.schema.json`](docs/deck-format.schema.json)
- Mitgelieferte Lernsätze: `app/src/main/assets/decks/`
- Neuen Lehrgang ergänzen: [`docs/adding-courses.md`](docs/adding-courses.md)
- Geprüfte Quellen-Links der Hinweise: [`docs/sources/`](docs/sources/), eingetragen mit `scripts/add_flag_links.py`

Hochgeladene Inhalte und AI-Antworten werden als nicht vertrauenswürdige Daten behandelt und vor dem Speichern
validiert.

## Datenschutz und Sicherheit

- Lernstand und Chats liegen nur auf dem Gerät, in einer verschlüsselten Datenbank (SQLCipher); keine Backups.
- Der API-Key wird mit einem Schlüssel aus dem Android Keystore verschlüsselt und nie protokolliert.
- Bei AI-Fragen werden Karteninhalt und Frage an Anthropic gesendet; sonst gibt es keine Netzwerkzugriffe außer
  dem Öffnen von Quellen-Links im Browser.
