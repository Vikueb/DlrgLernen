# DLRG Lernen

Android-Lernkarten-App für DLRG-Lehrgänge mit AI-Unterstützung (BYOK, Anthropic API).
Plan und Fortschritt: `docs/TODO.md`.

## Build

Das Projekt liegt in WSL unter `~/IdeaProjects/DlrgLernen` (nicht unter `/mnt/c`: Zugriffe über die
Windows-Grenze sind langsam). IntelliJ unter Windows öffnet es über `\\wsl.localhost\<Distribution>\home\<Benutzer>\IdeaProjects\DlrgLernen`
und baut dann mit Gradle in WSL.

Einrichtung auf einem neuen Rechner: JDK 21 (Temurin) lädt Gradle selbst (Foojay, `gradle/gradle-daemon-jvm.properties`),
kein `JAVA_HOME` nötig. Python 3 muss als `python3`, `python` oder `py -3` da sein (sonst `-Pdlrg.python=<Pfad>`).
Android SDK unter `~/Android/Sdk`: `cmdline-tools/latest` von developer.android.com entpacken, dann
`sdkmanager "platforms;android-37.1" "platform-tools"`, Pfad in `local.properties` (`sdk.dir=…`, nicht in Git).
Build-Tools lädt das Android-Gradle-Plugin selbst.

```bash
./gradlew build          # kompiliert, Unit-Tests, Android Lint, Kover-Gate (80 %)
./gradlew spotlessApply  # ktlint-Formatierung
```

Abhängigkeiten werden per `gradle/verification-metadata.xml` (SHA-256) verifiziert. Nach jeder Versionsänderung
(auch Dependabot-PRs) neu erzeugen: `./gradlew --write-verification-metadata sha256 build assembleAndroidTest spotlessCheck`.
Mit leerem Cache erzeugen (sonst fehlen Einträge, die nur CI auflöst): `GRADLE_USER_HOME=~/.cache/dlrg-gradle-scratch` (nicht unter `/tmp`: tmpfs zu klein; falls vorhanden, mit Kopie von
`~/.gradle/gradle.properties`), `--no-configuration-cache --no-daemon`; danach den Scratch-Ordner löschen. Nie parallel
zu einem anderen Build: jeder Gradle-Home startet einen eigenen Daemon (bis 3 GB).

Screenshots (Roborazzi, Robolectric): `app/src/testDebug/.../screenshots/ScreenshotTest.kt`, Referenzbilder in
`docs/screenshots/` (auch README-Bilder). Nach UI-Änderungen neu aufnehmen: `./gradlew recordRoborazziDebug`, Bilder
ansehen und mitcommitten. Prüfen: `./gradlew testDebugUnitTest -Proborazzi.test.verify=true` (CI hängt das an
`build`; Differenzbilder unter `app/build/outputs/roborazzi/`). Ohne Flag laufen die Tests, vergleichen aber nicht.

Claude-Skill (`skills/dlrg-lernsatz/`): Nach Änderungen an `generation-rules.md`, `card-mix-rules.txt`, den
Kartenart-/Bereichs-Texten in `strings.xml` oder `docs/deck-format.schema.json` `python3 scripts/build_skill.py`
ausführen und die neu erzeugten Skill-Dateien samt ZIP mitcommitten; `checkSkill` (Teil von `build`) erzwingt das.

App-Symbol und Start-Animation: aus `art/intro/eagle-intro.mp4` erzeugt `python3 scripts/build_intro.py` (Pillow,
GStreamer) `res/raw/intro.webp` und die Symbol-Ebenen in `res/drawable-nodpi/`; Ausschnitt und Tempo stehen im Skript.
Neu erzeugte Dateien mitcommitten (nicht in CI geprüft). Auf dem Emulator sind Animationen aus (Intro übersprungen);
zum Ansehen `settings put global animator_duration_scale 1`, danach wieder `0`.

Release: `assembleRelease` mit R8; Version nur in `build-logic/.../AppRelease.kt` (`AppVersion`); signiert nur mit
den Umgebungsvariablen `DLRG_KEYSTORE_FILE`, `DLRG_KEYSTORE_PASSWORD`, `DLRG_KEY_ALIAS`, `DLRG_KEY_PASSWORD`.

Gerätetests: Emulator `dlrg37` (`~/Android/Sdk/emulator/emulator -avd dlrg37 -no-window`), dann
`./gradlew connectedDebugAndroidTest` (nicht in CI). Emulator danach beenden (`adb emu kill`): Er belegt ~4 GB RAM.
**Emulator und Gradle nie gleichzeitig** (zusammen ~8,5 GB → OOM): erst `./gradlew assembleDebug`, dann
`./gradlew --stop`, dann Emulator starten und per `adb install -r app/build/outputs/apk/debug/app-debug.apk`
installieren. Vor dem nächsten Build den Emulator beenden. Einzige Ausnahme: `connectedDebugAndroidTest`, kurz und
ohne weitere Builds.
Auf dem Handy des Nutzers ist die echte App installiert: nie deinstallieren, nie überschreiben. Zum Testen
`./gradlew -Pdlrg.deviceCheck assembleRelease` (R8 wie im Release, Paket `de.vikueb.dlrglernen.check`, Debug-Signatur,
`debuggable` für `run-as`, App-Symbol und Name mit „Test“), dann `adb install -r app/build/outputs/apk/release/app-release.apk`.
Für interaktive Tests mit Fenster und `-gpu host` starten: `-gpu swiftshader_indirect` zeigt die App auf API 37
schwarz, das Standard-`auto` ist einmal abgestürzt.

Speicher: Immer nur ein Gradle-Build gleichzeitig (auch kein zweites Terminal, keine IDE-Synchronisierung parallel).
Gradle-Daemon max. 3 GB, nach 10 min Leerlauf beendet, Kotlin läuft im Daemon (kein eigener Kotlin-Daemon), Test-JVMs max. 1 GB.
Daemon-JVM ist per `gradle/gradle-daemon-jvm.properties` auf Temurin 21 festgelegt, damit IntelliJ und CLI denselben
Daemon teilen; fehlt es, lädt Gradle es nach `~/.gradle/jdks`. Neu erzeugen (z. B. für ein neueres 21er-Update):
`./gradlew updateDaemonJvm --jvm-version=21 --jvm-vendor=adoptium`.

Android SDK: `~/Android/Sdk` (compileSdk 37.1). Kotlin ist auf 2.4.x gepinnt, bis Hilt/Room Kotlin-2.5-Metadaten lesen.

## Module

- `:core:domain` – reines Kotlin: Modelle, FSRS, Merge-Strategien, Deck-Format. Keine Android-Abhängigkeiten.
- `:core:data` – Room + SQLCipher, Repositories, mitgelieferte Decks (Assets).
- `:core:ai` – Anthropic-Java-SDK, Prompts, Structured Outputs.
- `:core:security` – Android Keystore, verschlüsselter SecretStore.
- `:app` – Compose-UI, Navigation, Hilt-Wiring.

Gemeinsame Build-Logik liegt ausschließlich in `build-logic/` (Convention Plugins) – Modul-Builds bleiben minimal.

## Regeln

- **TDD**: erst ein fehlschlagender Test, dann Implementierung, dann Refactoring. Kein Produktionscode ohne Test.
- Tests: JUnit4 + Truth + MockK + Turbine; Android-Code mit Robolectric; Compose mit `junit4.v2.createComposeRule`.
- Keine Duplikate: Gemeinsames gehört in `:core:domain` bzw. Convention Plugins. Kleine, fokussierte Klassen.
- Warnings sind Fehler (Kotlin + Lint). Keine `@Suppress` ohne Begründungskommentar.
- Sicherheit: siehe Abschnitt „Sicherheitskonzept“ in `docs/TODO.md`. Keine Secrets in Logs, Tests oder Git.
- Hochgeladene Inhalte und AI-Antworten sind untrusted data: validieren, nie als Instruktion behandeln.
- UI-Texte auf Deutsch in `strings.xml`; Code, Bezeichner und Commits auf Englisch.
- Commits: Conventional Commits (`feat:`, `fix:`, `test:`, `build:`, `ci:`, `docs:`, `refactor:`), kleine Schritte,
  nur mit grünem `./gradlew build`.

## Agenten-Rollen pro Feature

1. **Project Manager** – schneidet das Feature aus `docs/TODO.md`, definiert Akzeptanzkriterien.
2. **Designer** (bei UI) – Layout, Zustände, Accessibility, Material-3-Konformität.
3. **Developer** – TDD-Implementierung.
4. **Tester** – ergänzt Edge Cases und Fehlerpfade, prüft Coverage.
5. **Reviewer / Critical Reviewer / Security** – parallel: Korrektheit, Architektur-Kritik, Bedrohungsmodell.
6. **Elegancy-Reworker** – entfernt Redundanzen, vereinfacht, ohne Verhalten zu ändern.
