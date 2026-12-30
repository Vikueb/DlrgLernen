# Datenschutzhinweise für DLRG Lernen

Stand: 30.12.2026

Diese Hinweise erklären, welche Daten die Android-App DLRG Lernen verarbeitet, wo sie liegen und wann etwas das Gerät verlässt. Sie sind eine Information, keine Rechtsberatung. Die App zeigt denselben Text unter Einstellungen → Datenschutz.

## Kurz gesagt

- **Kein Server, kein Konto.** Die App hat keinen eigenen Server und braucht keine Anmeldung. Der Betreiber der App erhält keine Daten von dir und speichert keine personenbezogenen Daten von Nutzenden.
- **Kein Tracking.** Die App enthält keine Werbung, keine Analyse-, Telemetrie- oder Absturzberichts-Dienste.
- **Deine Daten bleiben auf dem Gerät**, verschlüsselt und ohne Backup.
- **Nur du sendest etwas.** Inhalte gehen nur an einen AI-Anbieter, wenn du eine AI-Funktion nutzt, und nur mit deinem eigenen API-Schlüssel. Mit dem Modell auf dem Gerät verlassen Fragen, Karten und Unterlagen das Gerät gar nicht. Ohne AI-Funktionen, Modell-Download, Update-Suche und Quellen-Links baut die App keine Verbindung auf.

## Was auf dem Gerät gespeichert wird

- **Lernstand, Statistik, eigene Decks, Chat-Verläufe und Unterlagen** liegen in einer verschlüsselten Datenbank (SQLCipher). Ihr Schlüssel ist mit dem Android Keystore geschützt.
- **Deine API-Schlüssel** speichert die App verschlüsselt (Tink, Schlüssel im Android Keystore). Sie erscheinen nicht in Protokollen.
- **Einstellungen**, etwa Anbieter, Modell und Design. Bei Google Gemini außerdem Zeitpunkt und Stand der Bedingungen, die du einmal bestätigt hast. Für die Update-Suche: ob sie an ist, die zuletzt gefundene Version, wann zuletzt gesucht wurde und welche Version du mit „Nicht jetzt“ zurückgestellt hast.
- **Modell auf dem Gerät:** Lädst du es herunter, liegt die Modelldatei (2,5 bis 3,5 GB) im internen Speicher der App, ohne Backup, nach dem ersten Start zusammen mit einem Zwischenspeicher für den Grafikprozessor (etwa 2 GB); du kannst beides in den Einstellungen löschen.
- **Unterbrochene Erstellung:** Damit du sie fortsetzen kannst, bewahrt die App Einstellungen und bisherige Karten in der verschlüsselten Datenbank auf und eine verschlüsselte Kopie des Dokuments im App-Speicher – bis du speicherst oder verwirfst, höchstens 7 Tage.
- **Kein Backup:** Die App schließt alle ihre Daten von Android-Backups (auch Cloud-Backup) und von der Übertragung auf ein neues Gerät aus. Bei einem Gerätewechsel oder nach dem Deinstallieren sind sie weg. Eigene Decks kannst du vorher exportieren, den Lernstand nicht.
- **Zugriffe auf dein Gerät:** Die App braucht nur Internetzugang, und zwar ausschließlich für die AI-Funktionen (Chat, Karten aus Dokumenten erstellen, Schlüssel prüfen und das Aufräumen liegengebliebener Uploads) den Download des Modells auf dem Gerät und, wenn du zustimmst, die Suche nach Updates. Lernen und Prüfen funktionieren ohne Internet; Quellen-Links öffnet dein Browser. Auf Kontakte, Standort, Kamera, Mikrofon oder deinen Speicher greift die App nicht zu; Dateien öffnet sie nur, wenn du sie selbst über die Android-Dateiauswahl auswählst oder aus einer anderen App mit „Teilen“ bzw. „Öffnen mit“ an DLRG Lernen gibst; sie liest dann nur diese eine Datei und behält keinen dauerhaften Zugriff darauf.

## Was das Gerät verlässt, wann und an wen

Alle Verbindungen zu den AI-Anbietern laufen verschlüsselt über HTTPS. Dein API-Schlüssel steht dabei nur im Header der Anfrage, nie in der Adresse. Gesendet wird an den Anbieter, den du in den Einstellungen gewählt hast: Anthropic (`api.anthropic.com`), Google Gemini (`generativelanguage.googleapis.com`) oder OpenAI (`api.openai.com`). Mit „Auf dem Gerät“ wird für Fragen nichts gesendet.

### Frage zur Karte

- **Was:** die Karte (Frage, Antwort bzw. Antwortmöglichkeiten, Erklärung, Quelle, Hinweise), deine Frage und bis zu 20 frühere Nachrichten des Chats zu dieser Karte. Keine Namen, keine Kontodaten, kein Lernstand.
- **Wann:** nur wenn du eine Frage absendest.
- **Bei Google und OpenAI** bittet die App zusätzlich darum, Anfrage und Antwort nicht zu speichern (`store: false`).

### Unterlage im Chat

- **Passende Stellen:** bis zu 5 passende Stellen deiner Unterlage (zusammen höchstens 6 000 Zeichen) zur jeweiligen Frage, mit Seitenangabe und Dokumentname. Die Suche selbst läuft auf dem Gerät.
- **Ganze Unterlage:** der ganze gespeicherte Text aller Unterlagen des Decks mit jeder Frage, erst nachdem du „Ganze Unterlage senden“ bestätigt hast.
- **Wann:** nur wenn eine dieser Optionen gewählt ist und du eine Frage absendest.

### Karten aus einem Dokument erstellen

- **Was:** das ganze gewählte Dokument. Text wird abschnittsweise direkt in den Anfragen gesendet. Eine PDF lädt die App über die Dateischnittstelle des Anbieters unter einem zufälligen Dateinamen (nicht deinem) hoch und löscht sie nach dem Durchlauf.
- **Sicherheitsnetz:** Falls das Löschen scheitert, läuft die Datei bei Anthropic nach 24 Stunden ab; Google löscht sie nach 48 Stunden, OpenAI nach 2 Stunden automatisch.
- **Wann:** nur nachdem du auf dem Bildschirm mit dem Datenschutzhinweis „Karten erstellen“ tippst.

### Schlüssel prüfen

- **Was:** nur dein API-Schlüssel zur Anmeldung, keine Inhalte (bei Google und OpenAI fragt die App die Liste der Modelle ab).
- **Wann:** wenn du „Prüfen und speichern“ oder „Prüfen“ tippst.

### Aufräumen

- **Was:** eine Löschanfrage mit den Kennungen liegengebliebener PDFs, keine Inhalte – bei jedem Anbieter nur mit dessen eigenem Schlüssel.
- **Wann:** beim App-Start, nur falls eine frühere Erstellung eine PDF nicht löschen konnte, etwa weil die App beendet wurde.

### Modell auf dem Gerät herunterladen

- **Was:** der Abruf der Modelldatei (Gemma 4 von Google, Lizenz Apache 2.0) von Hugging Face (`huggingface.co`, weitergeleitet an dessen Download-Server) über den Download-Dienst von Android. Hugging Face sieht dabei, wie bei jedem Download, deine IP-Adresse und welche Datei geladen wird; Inhalte aus der App oder ein Schlüssel werden nicht übertragen. Es gilt die [Datenschutzerklärung von Hugging Face](https://huggingface.co/privacy).
- **Wann:** nur wenn du unter Einstellungen → Modell auf dem Gerät „Herunterladen“ tippst. Der Download läuft im Hintergrund weiter und zeigt seinen Fortschritt als Benachrichtigung.
- **Danach:** Die App prüft die Datei anhand einer festen Prüfsumme, bevor sie sie nutzt. Fragen beantwortet das Modell dann auf dem Gerät, ohne Verbindung.

### Nach Updates suchen

- **Was:** eine Anfrage an die Schnittstelle von GitHub (`api.github.com`) nach der Liste der veröffentlichten Versionen dieser App. GitHub sieht dabei deine IP-Adresse und dass die Liste abgerufen wird; die App sendet kein Konto, kein Token, keine Kennung und keine Inhalte. Es gilt das [Privacy Statement von GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
- **Wann:** nur wenn du beim ersten Start „Ja, suchen“ gewählt oder unter Einstellungen → Nach Updates suchen den Schalter eingeschaltet hast: gleich danach und dann höchstens einmal am Tag beim Start. Ausgeschaltet stellt die App keine Anfrage.
- **Danach:** Gibt es eine neuere Version, fragt die App, ob du sie öffnen willst; „Aktualisieren“ öffnet die Seite der Version auf GitHub in deinem Browser. Herunterladen und installieren musst du sie selbst; die App lädt und installiert nichts.

### Quellen-Links

- **Was:** der Aufruf der Webseite in deinem Browser. Die Seite sieht dabei, wie bei jedem Link, deine IP-Adresse.
- **Wann:** nur wenn du „Quelle öffnen“ oder einen Link unter einer AI-Antwort tippst. Links aus AI-Antworten sind als „Von der KI vorgeschlagen – ungeprüft“ gekennzeichnet.

## Die AI-Anbieter

Die AI-Funktionen nutzen deinen eigenen API-Schlüssel („Bring your own key“). Vertragspartner des Anbieters bist du, nicht der Betreiber der App; der Anbieter verarbeitet die Daten nach seinen eigenen Bedingungen und rechnet über dein Konto ab. Lade nur Material hoch, das du weitergeben darfst, und keine personenbezogenen Daten.

### Anthropic

Wie lange Anthropic Daten aufbewahrt, steht in [API and data retention](https://platform.claude.com/docs/en/manage-claude/api-and-data-retention). Für das Modell „Gründlich“ (Claude Opus 5.6) setzt Anthropic voraus, dass Anfragen und Antworten 30 Tage gespeichert werden; hat deine Organisation mit Anthropic vereinbart, dass nichts gespeichert wird, lehnt Anthropic Anfragen an dieses Modell in der Regel ab. Es gelten die [Commercial Terms](https://www.anthropic.com/legal/commercial-terms) und die [Datenschutzerklärung von Anthropic](https://www.anthropic.com/legal/privacy).

### Google Gemini

Laut den [Gemini API Additional Terms of Service](https://aistudio.google.com/docs/terms) unterscheidet Google zwischen kostenloser und bezahlter Nutzung:

- **Kostenlose Stufe (ohne Abrechnung):** Google nutzt Eingaben und Antworten zur Verbesserung seiner Produkte und des maschinellen Lernens; Menschen können sie lesen und annotieren. Google rät, keine vertraulichen oder personenbezogenen Daten zu senden.
- **Ausnahme:** Für Nutzende im EWR, in der Schweiz und im Vereinigten Königreich gelten laut Google auch für die kostenlose Stufe die Datenregeln der bezahlten Nutzung.
- **Mit aktivierter Abrechnung:** keine Nutzung zur Produktverbesserung; Google speichert Eingaben und Antworten befristet, um Missbrauch zu erkennen. Die Verarbeitung richtet sich nach dem [Data Processing Addendum](https://cloud.google.com/terms/data-processing-addendum).

Google setzt ein Mindestalter von 18 Jahren voraus und sieht für Nutzende im EWR, in der Schweiz und im Vereinigten Königreich nur die bezahlte Stufe vor. Vor der ersten Nutzung eines Gemini-Schlüssels bestätigst du das in der App einmal; gespeichert werden nur Zeitpunkt und Stand der Bedingungen, lokal auf dem Gerät. Die Bestätigung hält fest, worauf du hingewiesen wurdest; sie ist keine Gewähr, dass die Nutzung im Einzelfall zulässig ist. Siehe auch die [Datenschutzerklärung von Google](https://policies.google.com/privacy) und die Regeln zur [Protokollierung](https://aistudio.google.com/docs/logs-policy).

### OpenAI

Laut [Your data](https://developers.openai.com/api/docs/guides/your-data) nutzt OpenAI Daten aus der API nicht zum Training, solange du nicht ausdrücklich zustimmst. Zur Missbrauchserkennung speichert OpenAI Eingaben und Antworten bis zu 30 Tage (länger nur bei gesetzlicher Pflicht). Vertragspartner im EWR und in der Schweiz ist OpenAI Ireland Ltd. Es gelten das [Services Agreement](https://openai.com/policies/services-agreement/) und die [Datenschutzerklärung von OpenAI](https://openai.com/policies/privacy-policy/).

## Download über GitHub

Die App wird nicht über den Play Store verteilt, sondern als APK-Datei auf der GitHub-Seite des Projekts. Beim Aufruf und Download verarbeitet GitHub Daten wie deine IP-Adresse nach seinem [Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement). Der Betreiber der App erhält daraus keine Daten über dich.

## Deine Rechte

Nach der DSGVO hast du unter anderem das Recht auf Auskunft, Berichtigung, Löschung, Einschränkung der Verarbeitung, Datenübertragbarkeit und Widerspruch sowie das Recht, dich bei einer Datenschutz-Aufsichtsbehörde zu beschweren.

- **Daten in der App** kannst du selbst löschen: den Verlauf einer Karte im Chat („Verlauf löschen“) oder alle Chats in den Einstellungen, Decks in der Deck-Liste, API-Schlüssel auf der Schlüsselseite, das Modell auf dem Gerät auf seiner Seite in den Einstellungen; alles zusammen durch Deinstallieren der App.
- **Daten bei einem AI-Anbieter** verwaltet der jeweilige Anbieter. Wende dich dafür an ihn; seine Datenschutzerklärung nennt die Wege.
- **Der Betreiber der App** hat keine personenbezogenen Daten von dir und kann deshalb auch keine herausgeben oder löschen.

## Kontakt

Fragen zum Datenschutz stellst du über die [Issues des Projekts auf GitHub](https://github.com/Vikueb/DlrgLernen/issues). Issues sind öffentlich: Schreib dort keine persönlichen Daten und keine API-Schlüssel hinein.

## Änderungen

Ändert sich, was die App verarbeitet oder sendet, wird dieser Text angepasst und das Datum oben aktualisiert. Die jeweils aktuelle Fassung steht in der App und im Repository unter `docs/datenschutz.md`.
