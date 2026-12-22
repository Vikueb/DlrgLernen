# Release erstellen (Maintainer)

Der Workflow [`.github/workflows/release.yml`](../.github/workflows/release.yml) baut bei einem Tag `v<Version>` eine
signierte Release-APK. Daraus erstellt er einen **Entwurf** (Draft) eines GitHub-Releases mit diesen Dateien:

- `dlrg-lernen-<Version>.apk`;
- `dlrg-lernen-<Version>.apk.sha256`;
- `dlrg-lernsatz.zip` (Claude-Skill).

Veröffentlicht wird der Entwurf von Hand. Einmalig richtest du Keystore, Environment, Secrets und Variable ein
(Abschnitte 1–4). Danach ist jedes Release Abschnitt 5.

> **Niemals** gehören Keystore, Base64-Text oder Passwörter ins Repository, in ein Issue, in einen Chat, in eine KI
> oder in einen Cloud-Sync-Ordner. Die Beispiele unten enthalten nur Platzhalter.

## 1. Upload-Keystore erstellen (einmalig, offline)

Die App kommt nicht aus dem Play Store. Deshalb gibt es kein Play App Signing: Dieser Schlüssel signiert jede APK
selbst. Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist.

Den Keystore erstellst du auf deinem Rechner, in einem Ordner, der nicht synchronisiert wird und außerhalb des Repos
liegt:

```bash
keytool -genkeypair -v \
  -keystore dlrg-upload.jks -storetype PKCS12 \
  -alias upload -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=DLRG Lernen, O=<Name oder Gliederung>, C=DE"
```

- `-validity 10000` sind gut 27 Jahre. Weniger als 25 Jahre nicht wählen, denn ein abgelaufenes Zertifikat lässt sich
  nicht verlängern.
- Das Passwort fragt `keytool` ab. Gib es nicht mit `-storepass` an, sonst landet es in der Shell-History. Wähle ein
  starkes Passwort, z. B. 6 oder mehr zufällige Wörter oder mindestens 20 zufällige Zeichen aus einem
  Passwortmanager.
- Bei PKCS12 sind Keystore- und Schlüsselpasswort dasselbe. `DLRG_KEY_PASSWORD` ist also gleich
  `DLRG_KEYSTORE_PASSWORD`.
- **Backup:** Lege den Keystore und das Passwort an **zwei getrennten Offline-Orten** ab, z. B. zwei verschlüsselte
  USB-Sticks an verschiedenen Orten. Das Passwort zusätzlich im Passwortmanager. Nicht in Cloud-Speicher, nicht ins
  Repo. Was ohne Backup passiert, steht in Abschnitt 7.

Fingerabdruck des Zertifikats auslesen (brauchst du in Abschnitt 4):

```bash
keytool -list -v -keystore dlrg-upload.jks -alias upload | grep 'SHA256:'
# SHA256: AB:CD:…  ← diesen Wert (mit oder ohne Doppelpunkte) übernehmen
```

## 2. Environment `release` anlegen (einmalig)

GitHub → Repository → **Settings → Environments → New environment** → Name `release`.

- **Deployment branches and tags:** „Selected branches and tags“, Regel hinzufügen: Typ **Tag**, Muster `v*`.
  Dann bekommen nur Tag-Builds die Signing-Secrets. Der Probelauf (Abschnitt 6) und Branches bekommen sie nicht.
- **Required reviewers:** Trage dich ein, falls GitHub es anbietet. Bei privaten Repos gibt es Required Reviewers
  nur mit GitHub Enterprise; auf Free, Pro und Team nur für öffentliche Repos
  ([Doku](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments)). Ohne
  Reviewer schützen dich diese Stellen:
  - Nur Tags `v*` auf einem Commit von `main` mit grüner CI werden gebaut. Der Workflow prüft das.
  - Das Release ist nur ein Entwurf, bis du es veröffentlichst.
  - Optional ein Tag-Ruleset (Abschnitt 2a).
- Environments in privaten Repos gibt es ab **GitHub Pro** (persönliches Konto) bzw. GitHub Team. Auf GitHub Free
  geht das nicht. Dann bleibt als Notlösung, die 4 Secrets als Repository-Secrets anzulegen; der Workflow liest sie
  dann von dort. Das ist schwächer, weil dann jeder Workflow-Lauf darauf zugreifen kann.

Per CLI (statt Web-Oberfläche):

```bash
gh api -X PUT repos/Vikueb/DlrgLernen/environments/release \
  -F 'deployment_branch_policy[protected_branches]=false' \
  -F 'deployment_branch_policy[custom_branch_policies]=true'
gh api -X POST repos/Vikueb/DlrgLernen/environments/release/deployment-branch-policies \
  -f name='v*' -f type=tag
```

### 2a. Optional: Tag-Ruleset

**Settings → Rules → Rulesets → New tag ruleset:**

- Ziel: `v*`;
- „Restrict creations“, „Restrict updates“ und „Restrict deletions“ einschalten;
- unter Bypass nur dich (Repository admin) eintragen.

Dann können nur Admins Release-Tags anlegen oder verschieben. Rulesets für private Repos gibt es ebenfalls ab Pro
bzw. Team.

## 3. Secrets anlegen (einmalig, im Environment `release`)

| Secret | Inhalt |
|---|---|
| `DLRG_KEYSTORE_BASE64` | Keystore-Datei als Base64 (eine Zeile) |
| `DLRG_KEYSTORE_PASSWORD` | Keystore-Passwort |
| `DLRG_KEY_ALIAS` | `upload` (bzw. der gewählte Alias) |
| `DLRG_KEY_PASSWORD` | Schlüsselpasswort (bei PKCS12 = Keystore-Passwort) |

Mit der GitHub-CLI, ohne Zwischendatei und ohne Passwort in der History. `gh` fragt die Werte verdeckt ab:

```bash
base64 -w0 dlrg-upload.jks | gh secret set DLRG_KEYSTORE_BASE64 --env release --repo Vikueb/DlrgLernen
gh secret set DLRG_KEYSTORE_PASSWORD --env release --repo Vikueb/DlrgLernen
gh secret set DLRG_KEY_ALIAS --env release --repo Vikueb/DlrgLernen
gh secret set DLRG_KEY_PASSWORD --env release --repo Vikueb/DlrgLernen
```

Oder im Web: **Settings → Environments → release → Environment secrets → Add secret**. Den Base64-Text erzeugst du
dann mit `base64 -w0 dlrg-upload.jks`. Unter macOS heißt der Befehl `base64 -i dlrg-upload.jks`. Kopiere den Text
direkt ins Feld und lösche danach die Zwischenablage.

Der Workflow dekodiert den Keystore nur für den Build in `$RUNNER_TEMP` (Rechte 600) und löscht ihn danach immer.
Die Passwörter bekommt nur der Gradle-Schritt, und zwar ohne Configuration- und Build-Cache.

## 4. Variable `DLRG_CERT_SHA256` anlegen (einmalig)

Das ist der SHA-256-Fingerabdruck des Signaturzertifikats aus Abschnitt 1. Er ist **nicht geheim**, deshalb eine
**Repository-Variable** und kein Secret:

```bash
gh variable set DLRG_CERT_SHA256 --repo Vikueb/DlrgLernen --body 'AB:CD:…'
```

Web: **Settings → Secrets and variables → Actions → Variables → New repository variable**.

Der Workflow vergleicht den Fingerabdruck der fertigen APK mit diesem Wert. Ist die Variable leer oder passt der Wert
nicht, bricht er ab, z. B. wenn jemand den Keystore im Secret ausgetauscht hat. Ändere die Variable nie „damit es
wieder durchläuft“, sondern prüfe zuerst, warum der Wert abweicht.

## 5. Release erstellen (jedes Mal)

1. Version erhöhen: `AppVersion.NAME` in `build-logic/convention/src/main/kotlin/AppRelease.kt` (SemVer; der
   versionCode folgt daraus). Commit, z. B. `build: release 0.2.0`, per PR oder direkt nach `main`.
2. Warten, bis die **CI auf `main` für genau diesen Commit grün** ist.
3. Tag setzen und pushen. Der Tag muss `v` + `AppVersion.NAME` sein, sonst bricht der Workflow ab:

   ```bash
   git switch main && git pull --ff-only
   git tag -a v0.2.0 -m "DLRG Lernen 0.2.0"
   git push origin v0.2.0
   ```

4. **Actions → Release** verfolgen. Falls Required Reviewers aktiv sind, den Lauf mit „Review deployments“ freigeben.
   Der Workflow prüft:
   - Tag passt zur Version;
   - Commit liegt auf `main`;
   - CI ist grün.

   Danach baut er die signierte APK, prüft Signatur und Zertifikat (`apksigner verify --print-certs`) und legt den
   Release-Entwurf an.
5. Den **Entwurf prüfen** (Releases → Draft):
   - Titel;
   - Release Notes: aus den Commit-Betreffs seit dem letzten Tag erzeugt; kürzen und ergänzen, z. B. um Hinweise
     für Nutzer;
   - die drei Dateien;
   - die SHA-256 von APK und Zertifikat im Text;
   - am besten die APK herunterladen und auf einem Gerät oder Emulator über die vorige Version installieren. Das
     Update muss ohne Deinstallation klappen.
6. **Publish release** klicken. Danach im README unter „Installation“ den Satz „Derzeit gibt es noch keine
   veröffentlichte Version“ durch den Link auf die Releases-Seite ersetzen (nur beim ersten Release).

Schlägt ein Lauf fehl, behebe die Ursache und starte den Lauf neu (Re-run). Das Tag bleibt dasselbe. Muss der Code
geändert werden, lösche das Tag, erhöhe die Version und fange bei Schritt 1 neu an. Ein einmal veröffentlichtes Tag
wird nie verschoben.

## 6. Probelauf ohne Secrets

**Actions → Release → Run workflow** (Branch `main`) baut eine **unsignierte** APK und legt sie nur als
Workflow-Artefakt `release-apk` ab (7 Tage). Dabei werden keine Secrets gelesen und kein Release erstellt. So lässt
sich der Workflow testen, bevor Keystore und Secrets existieren.

## 7. Wenn der Keystore verloren geht

Ohne den Keystore (oder sein Passwort) kann niemand mehr ein Update signieren, das Android über die installierte App
annimmt. Dann gilt:

- Mit einem neuen Keystore muss **jeder Nutzer die App deinstallieren und neu installieren**. Dabei gehen Lernstand,
  eigene Lernsätze und gespeicherte API-Keys verloren. Eigene Lernsätze lassen sich vorher exportieren.
- `DLRG_CERT_SHA256` ändern und in den Release Notes deutlich erklären, warum sich der Fingerabdruck geändert hat.
  Sonst sehen Nutzer darin zu Recht eine Warnung.

Deshalb: zwei Offline-Backups, regelmäßig prüfen, dass sie lesbar sind (`keytool -list -keystore …`).

Wurde der Keystore **gestohlen** oder ist er öffentlich geworden: Secrets sofort löschen. Dann gilt dasselbe wie bei
Verlust: neuer Keystore, Neuinstallation für alle, Hinweis an die Nutzer.

## 8. Wie Nutzer eine APK prüfen

Im Release-Text stehen zwei Werte: die SHA-256-Prüfsumme der APK und der SHA-256-Fingerabdruck des
Signaturzertifikats.

- **Prüfsumme der Datei:**
  - Linux/macOS: `sha256sum -c dlrg-lernen-<Version>.apk.sha256`, bzw. `shasum -a 256 dlrg-lernen-<Version>.apk`
    und mit dem Release-Text vergleichen.
  - Windows (PowerShell): `Get-FileHash dlrg-lernen-<Version>.apk -Algorithm SHA256`.
- **Signaturzertifikat** (mit den Android-SDK-Build-Tools):
  `apksigner verify --print-certs dlrg-lernen-<Version>.apk`. Die Zeile
  `Signer #1 certificate SHA-256 digest` muss bei **jeder** Version denselben Wert haben, und zwar den aus dem
  Release-Text.

Ohne Werkzeuge schützt Android selbst: Ein Update mit fremder Signatur wird nicht über die installierte App
installiert.

## Hinweise zum Workflow

- **Build-Gate:** Der Release-Workflow wiederholt nicht `./gradlew build` (Tests, Lint, Coverage, Screenshots,
  Gitleaks). Er verlangt stattdessen eine erfolgreiche CI (`ci.yml`) auf genau dem getaggten Commit und baut selbst
  nur `:app:assembleRelease`.
- **Kein Gradle-Cache im Release-Build.** Abhängigkeiten werden wie immer über `gradle/verification-metadata.xml`
  geprüft, der Gradle-Wrapper per Wrapper-Validation.
- **Alle Actions sind per Commit-SHA gepinnt.** Dependabot aktualisiert sie.
- **Build-Provenance-Attestation** (`actions/attest`) ist nicht eingebaut. Sie gibt es für private Repos nur mit
  GitHub Enterprise Cloud ([README von attest-build-provenance](https://github.com/actions/attest-build-provenance)).
  Wird das Repo öffentlich, kann man im Publish-Job `actions/attest` mit `id-token: write` und
  `attestations: write` ergänzen.
