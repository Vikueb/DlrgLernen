# DLRG Lernen

Eine Android-App zum Lernen mit Karteikarten für DLRG-Lehrgänge. Die App plant für dich, welche Karten du wann
wiederholst, und weist auf Inhalte hin, die nicht mehr dem aktuellen Stand entsprechen. Wenn du möchtest, kannst du
mit einem eigenen API-Schlüssel eine AI (Claude von Anthropic, Google Gemini oder GPT von OpenAI) zu einzelnen Karten befragen oder aus deinen
Unterlagen neue Karten erstellen lassen. Das ist freiwillig: Ohne Schlüssel funktioniert alles andere, auch offline.

> Kein offizielles Angebot der DLRG; nicht von der DLRG geprüft oder autorisiert. Die App ist eine Lernhilfe, ihre
> Inhalte ersetzen keine Ausbildung. Im Notfall 112.

| Decks | Lernen mit Hinweis | Karten | Statistik |
|---|---|---|---|
| ![Deck-Übersicht](docs/screenshots/decks_light.png) | ![Lernmodus mit Hinweis](docs/screenshots/study_light.png) | ![Kartenliste](docs/screenshots/browser_light.png) | ![Statistik](docs/screenshots/stats_light.png) |

| Frage zur Karte | Einstellungen | Deck importieren | Aus Dokument erstellen |
|---|---|---|---|
| ![Chat zu einer Karte](docs/screenshots/chat_light.png) | ![Einstellungen](docs/screenshots/settings_light.png) | ![Import](docs/screenshots/import_light.png) | ![Karten aus Dokument erstellen](docs/screenshots/generate_light.png) |

| Lernoptionen | Trotzdem üben | Prüfungssimulation | Prüfungsergebnis |
|---|---|---|---|
| ![Lernoptionen eines Decks](docs/screenshots/deck_options_light.png) | ![Übungsmodus](docs/screenshots/practice_light.png) | ![Frage der Prüfungssimulation](docs/screenshots/exam_light.png) | ![Ergebnis mit falschen Antworten](docs/screenshots/exam_result_light.png) |

Alle Bilder, auch im dunklen Design: [`docs/screenshots/`](docs/screenshots/).

**Inhalt:** [Funktionen](#funktionen) · [Installation](#installation) ·
[AI-Funktionen und API-Schlüssel](#ai-funktionen-und-api-schlüssel) · [Datenschutz](#datenschutz) ·
[Hinweis und Haftung](#hinweis-und-haftung) · [Lizenz](#lizenz) · [Für Entwickler](#für-entwickler)

## Funktionen

**Lernen mit Wiederholungsplan.** Du siehst die Frage, tippst auf „Antwort zeigen“ und bewertest dich mit
„Nochmal“, „Schwer“, „Gut“ oder „Einfach“. Daraus berechnet die App, wann die Karte wieder dran ist (Verfahren FSRS):
Schwierige Karten kommen bald wieder, sichere erst nach Tagen oder Wochen. Neben Frage-Antwort-Karten gibt es
Multiple-Choice-Karten, bei denen du deine Auswahl mit „Prüfen“ kontrollierst. Unter „Statistik“ siehst du, wie viel
du gelernt hast, deine Serie (Tage in Folge) und was in den nächsten 7 Tagen fällig wird.

**Trotzdem üben und Prüfungssimulation.** Ist ein Deck für heute erledigt, übst du mit „Trotzdem üben“ weiter: in
Runden zu 20 Karten, zuerst die, die dir zuletzt schwergefallen sind, mit „Gewusst“ / „Nicht gewusst“. Unter
„Lernoptionen“ an jedem Deck kannst du außerdem nur die Multiple-Choice-Fragen lernen oder üben und eine
Prüfungssimulation starten: 10, 20, 30 oder alle Multiple-Choice-Fragen in zufälliger Reihenfolge, ohne Rückmeldung,
mit Auswertung am Ende („24 von 30 richtig (80 %)“) und den falschen Antworten samt Lösung. Bei Fragen mit mehreren
richtigen Antworten zählt nur die genau richtige Auswahl. Üben und Prüfungen ändern deinen Wiederholungsplan nicht
und zählen nicht in der Statistik.

**Mitgeliefert: Sanitätsausbildung A.** 434 Karten (davon 125 Multiple Choice) auf Grundlage der
Teilnehmerunterlage „Sanitätsausbildung A“ (3. Auflage, Oktober 2021), mit Kapitel und Seite als Quelle an jeder
Karte. Weitere Lehrgänge können später dazukommen; mitgelieferte Decks werden mit App-Updates aktualisiert, dein
Lernstand bleibt dabei erhalten.

**Fragen zur Unterlage.** Hänge an ein Deck deine Unterlage an (Deck-Menü „Unterlage hinzufügen“: PDF ab Android 15,
Text- oder Markdown-Datei; beim Erstellen aus einem Dokument wird es automatisch behalten). Im Chat zur Karte wählst
du dann über dem Eingabefeld, was mitgeht: „Nur Karte“ (Voreinstellung), „Passende Stellen“ (die App sucht sie auf dem
Gerät, auch über gängige Abkürzungen und Synonyme wie „Reanimation“ für „HLW“, und unter der Antwort steht, welche verwendet wurden: „Verwendete Stellen: S. 22, S. 23“) oder „Ganze
Unterlage“ (die ganze Unterlage geht mit jeder Frage mit; vorher zeigt die App die geschätzten Kosten). Eine Zeile
darunter sagt, was die Wahl an der Antwort ändert; eine zweite, kleinere Zeile sagt, was an welchen Anbieter geht. Keine
der Optionen sucht im Internet. Die
Teilnehmerunterlage San A liegt der App nicht bei: Hänge deine eigene PDF an.

**Hinweise auf veraltete Inhalte.** Wo die Unterlage nicht mehr dem aktuellen Stand entspricht (z. B. nach den
ERC-Leitlinien 2025), bleibt die Karte unverändert, bekommt aber einen gelben Hinweis mit Begründung und Quelle. Über
„Quelle öffnen“ öffnest du die Leitlinie oder Studie im Browser. In San A sind 29 Karten so markiert. Diese Hinweise
wurden mit AI-Hilfe erstellt; ihre Quellen-Links wurden geprüft. Hinweise ohne Quellen-Link (z. B. aus „Aus Dokument
erstellen“) tragen den Zusatz „Automatisch erstellt – bitte mit aktuellen Leitlinien prüfen.“ In
der Kartenliste („Karten“) findest du sie über den Filter „Mit Hinweis“.

**Eigene Decks importieren und exportieren.** Über „+“ (Deck hinzufügen) oben rechts → „Deck-Datei importieren“ lädst du eine
Deck-Datei (JSON), z. B. von deiner Ausbildungsgruppe. Über das Menü an einem Deck (⋮) → „Exportieren“ speicherst du
ein Deck als Datei, um es weiterzugeben. Exportiert werden nur die Karten mit ihren Hinweisen, nicht dein Lernstand
und nicht deine Chats. Eigene Decks kannst du dort auch umbenennen, einem anderen Bereich zuordnen oder löschen.

**Erweitern, Updaten, Ersetzen.** Importierst du eine Datei zu einem Deck, das du schon hast, fragt die App nach:

- **Erweitern** – fügt nur Karten hinzu, die dein Deck noch nicht hat. Alles andere bleibt unverändert.
- **Updaten** – übernimmt geänderte Inhalte und neue Karten aus der Datei. Dein Lernstand und deine Chats bleiben;
  Karten, die in der Datei fehlen, werden archiviert (ausgeblendet, nicht gelöscht).
- **Ersetzen** – löscht die bisherigen Karten samt Lernstand und Chats und legt die Karten der Datei neu an.

Vor dem Zusammenführen zeigt die App, wie viele Karten neu, aktualisiert oder archiviert würden.

**Fragen zur Karte (AI, optional).** Beim Lernen (Sprechblasen-Symbol oben rechts) oder in der Kartenansicht
(„Frage zur Karte“) kannst du nachfragen, z. B. „Erklär mir das genauer“ oder „Ist das noch aktuell?“. Weicht etwas
von aktuellen Leitlinien ab, hebt die App den Abschnitt als „Mögliche Abweichung von aktuellen Leitlinien“ hervor.
Der Verlauf bleibt pro Karte gespeichert und lässt sich löschen.

**Deck aus Dokument erstellen (AI, optional).** Über „+“ (Deck hinzufügen) oben rechts → „Aus Dokument erstellen“ wählst du eine PDF
(bis 150 Seiten, 32 MB) oder eine Text-/Markdown-Datei. Die AI erstellt daraus Karten und markiert veraltete Inhalte.
Unter „Kartenart“ wählst du, wie viele davon Multiple Choice werden: gemischt (etwa ein Drittel), überwiegend wie in
der Prüfung, nur Multiple Choice oder nur Frage/Antwort.
Bevor du speicherst, prüfst du jede Karte und kannst sie bearbeiten oder abwählen. Die Karten landen in einem neuen
Deck oder werden einem vorhandenen hinzugefügt. Es erstellt der in den Einstellungen gewählte Anbieter (Anthropic,
Google Gemini oder OpenAI) mit dessen Modellen, Preisen und Datenschutzhinweisen; in der kostenlosen Stufe von Google können die
Limits die Erstellung unterbrechen. Bei „Zu viele Anfragen“, Überlastung oder fehlender Verbindung wartet die App
von selbst kurz (bis zu dreimal je Anfrage) und versucht es erneut; danach kannst du jederzeit „Erneut versuchen“.
Die Karten kommen abschnittsweise: Ein kleines Dokument ist nur ein Abschnitt, seine Karten erscheinen daher alle am
Ende.
Bricht die Erstellung ab oder schließt du die App, bietet die Deck-Liste „Erstellung unterbrochen“ an: „Fortsetzen“
macht am selben Abschnitt mit den bisherigen Karten weiter (die Schätzung zeigt nur die restlichen Abschnitte),
„Verwerfen“ löscht alles. Eine unterbrochene Erstellung verfällt nach 7 Tagen.

## Installation

**Derzeit gibt es noch keine veröffentlichte Version.** Sobald es eine gibt, steht die APK-Datei auf der
GitHub-Seite des Projekts unter „Releases“.

- Voraussetzung: Android 8.0 oder neuer.
- Die App kommt nicht aus dem Play Store. Beim Öffnen der APK fragt Android, ob du die Installation aus dieser Quelle
  (z. B. deinem Browser oder Dateimanager) erlauben willst – „Installation aus unbekannten Quellen“ bzw.
  „Unbekannte Apps installieren“. Erlaube das nur für diesen Vorgang und lade die APK nur von der Projektseite.
- **Updates** installierst du genauso, über die alte Version drüber. Das klappt nur mit einer APK aus derselben Quelle:
  Jede Version ist digital signiert, und Android nimmt ein Update nur an, wenn die Signatur zur installierten App passt.
  So kann niemand eine veränderte App als Update unterschieben. Eine Kopie aus einer anderen Quelle müsstest du erst
  deinstallieren – dabei gehen Lernstand und eigene Decks verloren.

## AI-Funktionen und API-Schlüssel

Die AI-Funktionen sind **freiwillig**. Lernen, Statistik, Hinweise, Import und Export funktionieren ohne Schlüssel und
ohne Internet. Nur „Frage zur Karte“ und „Aus Dokument erstellen“ brauchen einen API-Schlüssel. Du nutzt deinen
eigenen Schlüssel und bezahlst die Nutzung direkt beim Anbieter; die App selbst kostet nichts und verdient daran
nichts.

**Anbieter:** Unter „Einstellungen“ → „Anbieter“ wählst du, wer antwortet. Für jeden Anbieter speichert die App einen
eigenen Schlüssel und ein eigenes Modell; beim Wechsel bleibt der andere Schlüssel erhalten.

| Anbieter | Frage zur Karte | Aus Dokument erstellen | Schlüssel von |
|---|---|---|---|
| Anthropic (Claude) – Voreinstellung | ja | ja | [platform.claude.com](https://platform.claude.com/) |
| Google Gemini | ja | ja | [aistudio.google.com](https://aistudio.google.com/apikey) |
| OpenAI (GPT) – noch nicht mit einem echten Schlüssel getestet | ja | ja | [platform.openai.com](https://platform.openai.com/api-keys) |

**Schlüssel von Anthropic besorgen**

1. In der Claude Console von Anthropic anmelden oder ein Konto anlegen:
   [platform.claude.com](https://platform.claude.com/) (früher console.anthropic.com).
2. Guthaben aufladen (die API wird im Voraus bezahlt). Wichtig: Ein Claude-Abo (Pro oder Max) für claude.ai enthält
   keine API-Nutzung; das API-Guthaben ist davon getrennt.
3. Auf der Seite „API keys“ mit „Create key“ einen Schlüssel anlegen und kopieren. Er beginnt mit `sk-ant-` und wird nur einmal angezeigt.

**Schlüssel von Google Gemini besorgen**

1. In [Google AI Studio](https://aistudio.google.com/apikey) mit einem eigenen Google-Konto anmelden. Laut den
   Bedingungen von Google nur für Volljährige. Gib deinen Schlüssel nicht an andere weiter (z. B. Kursteilnehmende):
   Alles, was damit gefragt wird, läuft über dein Konto.
2. Auf der Seite „API Keys“ mit „Create API key“ einen Schlüssel anlegen und kopieren. Er beginnt mit `AIza` oder
   `AQ.`. Ein neuer Schlüssel ist manchmal erst nach etwa einer Minute aktiv.
3. Beim ersten Gemini-Schlüssel bestätigst du in der App einmal per Häkchen: mindestens 18 Jahre alt, eigener
   Schlüssel, die [Nutzungsbedingungen der Gemini API](https://aistudio.google.com/docs/terms) gelesen, und dir ist
   bekannt, dass Google für Nutzende im EWR, in der Schweiz und im Vereinigten Königreich nur die kostenpflichtige Stufe
   vorsieht und anderswo in der kostenlosen Stufe deine Eingaben zur Verbesserung seiner Dienste nutzen und von
   Menschen lesen lassen kann. Ohne Häkchen speichert die App den Schlüssel nicht; wer schon einen Schlüssel hinterlegt
   hat, wird vor der nächsten Frage bzw. Erstellung einmal gefragt. Löschst du den Schlüssel, fragt die App beim
   nächsten wieder. Die App speichert dazu nur Zeitpunkt und Stand der Bedingungen auf dem Gerät. Die Bestätigung
   hält fest, worauf du hingewiesen wurdest; sie ist keine Rechtsberatung und ersetzt keine eigene Prüfung.
4. Ohne Abrechnung nutzt du die kostenlose Stufe mit niedrigen Limits (siehe [Rate limits](https://aistudio.google.com/docs/rate-limits)). Für das Modell
   „Gründlich“ und für bessere Datenschutzbedingungen (siehe [Datenschutz](#datenschutz)) aktivierst du in AI Studio
   die Abrechnung über ein Google-Cloud-Konto.

**Schlüssel von OpenAI besorgen**

1. Auf der [OpenAI-Plattform](https://platform.openai.com/) anmelden oder ein Konto anlegen. Ein ChatGPT-Abo (Plus,
   Pro) enthält keine API-Nutzung; die API wird getrennt abgerechnet. Laut den
   [Nutzungsbedingungen](https://openai.com/policies/terms-of-use/) ab 13 Jahren (oder dem Mindestalter deines
   Landes), unter 18 nur mit Zustimmung der Eltern. Gib deinen Schlüssel nicht an andere weiter (z. B.
   Kursteilnehmende).
2. Unter [Billing](https://platform.openai.com/settings/organization/billing/overview) Guthaben aufladen (die API wird
   im Voraus bezahlt). Ohne Guthaben lehnt OpenAI Anfragen ab.
3. Auf der Seite [API keys](https://platform.openai.com/api-keys) mit „Create new secret key“ einen Schlüssel anlegen
   und kopieren. Er beginnt mit `sk-` (meist `sk-proj-`) und wird nur einmal angezeigt. Bei den Berechtigungen am
   besten „All“; bei „Restricted“ braucht die App mindestens Lesen für die Modelle und Schreiben für Responses (zum
   Erstellen aus Dokumenten auch für Files). Darf der Schlüssel die Modellliste nicht lesen, speichert die App ihn
   ungeprüft. Admin-Schlüssel (`sk-admin-`) nimmt die App nicht an: Sie verwalten die ganze Organisation.

Die Anbindung an OpenAI ist bisher nur gegen einen nachgebauten Server getestet, noch nicht mit einem echten Schlüssel.

**Schlüssel eintragen:** In der App „Einstellungen“ → „AI-Assistent“ den Anbieter wählen, dann „API-Schlüssel für …“,
Schlüssel einfügen und „Prüfen und speichern“ tippen. Beim Prüfen fragt die App beim Anbieter nach, ob der Schlüssel
funktioniert. Der
Schlüssel wird verschlüsselt und nur auf diesem Gerät gespeichert (mit einem Schlüssel aus dem Android Keystore). Nach
dem Speichern zeigt die App nur noch die letzten Zeichen, und er wird nicht protokolliert. Steht der Schlüssel noch in der Zwischenablage, leert die App sie nach dem Speichern. Auf derselben Seite kannst du ihn ersetzen oder löschen.

**Modell wählen:** Unter „Einstellungen“ → „Modell“, getrennt für jeden Anbieter:

| Auswahl | Anthropic | Google Gemini | OpenAI | Beschreibung in der App |
|---|---|---|---|---|
| Ausgewogen – Voreinstellung | Sonnet | Gemini Helium | GPT-6.2 Sol | Gute Erklärungen, zügig. Mittlere Kosten. |
| Gründlich | Opus | Gemini 4 Neon (nur mit Abrechnung) | GPT-6.3 Astra | Für knifflige Fragen. Höchste Kosten. |
| Schnell | Haiku | Gemini 3.5 Flash-Lite | GPT-6 Luna | Kurze Antworten, sehr schnell. Geringste Kosten. |

**Kosten:** Anthropic rechnet jede Anfrage in US-Dollar über dein Konto ab; die Höhe hängt vom Modell und von der
Textmenge ab. Beim Chat wird mit jeder Frage auch der bisherige Verlauf der Karte mitgeschickt (bis zu 20 Nachrichten),
lange Chats kosten pro Frage also mehr. Vor dem Erstellen aus einem Dokument zeigt die App eine grobe Schätzung als
Euro-Spanne. Zur Größenordnung, nach dieser Schätzung (Preise Stand Dezember 2026): eine PDF mit 20 Seiten etwa
0,30–0,90 € mit Sonnet, eine PDF mit 80 Seiten etwa 1,30–3,70 € mit Sonnet und etwa das Doppelte mit Opus. Die
tatsächlichen Kosten können abweichen. Mit „Passende Stellen“ kommen je Frage bis zu ≈ 2 400 Tokens an
Stellen hinzu, die neu berechnet werden; Karte und bisheriger Verlauf kommen bei Anthropic weiter aus dem Cache, wenn
du innerhalb von 5 Minuten weiterfragst. „Ganze Unterlage“ mit der San-A-Unterlage (≈ 166 000 Zeichen) kostet
nach der Schätzung der App mit Sonnet etwa 0,20–0,50 € für die erste Frage und höchstens etwa 0,10 € für jede weitere,
solange du innerhalb einer Stunde weiterfragst (Anthropic hält die Unterlage so lange im Cache). Wechselst du danach
Anbieter oder Modell oder ändert sich die Unterlage, fragt die App vor dem Senden erneut. Bei Google kostet jede Frage
den vollen Preis. Die App rechnet mit 2,5 Zeichen je Token.

Bei Google Gemini ist die kostenlose Stufe gratis, aber begrenzt. Mit Abrechnung kostet eine Million Token laut
[Preisliste](https://aistudio.google.com/docs/pricing) (Stand Dezember 2026) Eingabe/Ausgabe 0,30/2,50 US-Dollar
(Flash-Lite), 1,50/7,50 (Helium) und 3,00/15,00 (4 Neon). Eine Chat-Frage kostet damit meist Bruchteile eines Cents bis
wenige Cent. Beim Erstellen aus einem Dokument rechnet die App mit etwa 560 Token je PDF-Seite. Googles
[automatischer Cache](https://aistudio.google.com/docs/caching) kann die weiteren Abschnitte verbilligen, garantiert
das aber nicht; die Obergrenze der Schätzung rechnet deshalb damit, dass er nie greift (ab 12. Januar 2027 kostet das
Schreiben in den Cache bei Helium und 4 Neon das 1,25-Fache; die Schätzung rechnet schon damit). Mit Helium: eine PDF
mit 20 Seiten etwa 0,10–0,30 €, mit 80 Seiten etwa 0,40–1,50 €. In der kostenlosen Stufe kostet es nichts.

Bei OpenAI kostet eine Million Token laut [Preisliste](https://developers.openai.com/api/docs/pricing) (Stand
Dezember 2026) Eingabe/Ausgabe 0,10/0,50 US-Dollar (Luna), 2,00/10,00 (Sol) und 8,00/40,00 (Astra); ab 272 000 Token
in einer Anfrage gilt ein höherer Preis. Abgerechnet wird vom vorab gekauften Guthaben. Beim Erstellen aus einem
Dokument schickt OpenAI Text und Bild jeder PDF-Seite. Wie viele Token eine Seite kostet, gibt OpenAI nicht an; die
App rechnet mit 1 400 (unteres Ende) bis 4 000 Token je Seite (oberes Ende). **Große PDFs kosten bei OpenAI
überproportional mehr:** Ab etwa 70 Seiten kann jede Anfrage über 272 000 Token liegen und den doppelten
Langkontext-Preis kosten. Der [Cache](https://developers.openai.com/api/docs/guides/prompt-caching) kann die weiteren
Abschnitte verbilligen, garantiert das aber nicht; die Obergrenze der Schätzung rechnet damit, dass er nie greift.
Mit Sol: eine PDF mit 40 Seiten etwa 0,30–1,90 €, mit 100 Seiten etwa 0,80–16,60 €. Im Chat cacht die App nur bei
„Ganze Unterlage“: Weitere Fragen sind dann günstiger, solange du innerhalb von 30 Minuten weiterfragst; kurze Chats
zahlen keinen Aufschlag fürs Cachen.

**Tipp:** Lade nur ein kleines Guthaben auf und lege in den Einstellungen der Claude Console ein Ausgabenlimit fest.
Dann kann auch ein Fehler oder ein verlorener Schlüssel nicht mehr kosten als dieses Limit. Einen Schlüssel, der in
falsche Hände geraten ist, löschst du in der Console. Bei Google legst du ein Budget in der Google-Cloud-Abrechnung
fest, und Google empfiehlt, den Schlüssel in AI Studio auf die Gemini API zu beschränken. Bei OpenAI setzt du
Ausgabenlimits unter [Limits](https://platform.openai.com/settings/organization/limits) und löschst einen verlorenen
Schlüssel auf der Seite „API keys“.

## Lernsatz mit Claude erstellen (ohne API-Key)

Aus eigenen Lehrgangsunterlagen (PDF oder Text) kannst du auch außerhalb der App mit Claude einen Lernsatz erstellen –
über dein Claude-Abo, ohne API-Schlüssel. Dafür gibt es den Skill „dlrg-lernsatz“. Claude hält sich an dieselben
Regeln wie „Aus Dokument erstellen“ in der App, markiert veraltete Inhalte (z. B. nach den ERC-Leitlinien 2025) mit
Hinweisen und nur selbst geprüften Quellen-Links und prüft die Datei mit denselben Regeln wie der Import, bevor du sie
bekommst. Die Unterlage geht dabei an Anthropic, unter den Bedingungen deines Claude-Kontos.

**Skill besorgen:** die Datei `dlrg-lernsatz.zip`. Sobald es eine veröffentlichte Version gibt, hängt sie unter
„Releases“ neben der APK. Bis dahin finden Mitwirkende sie im Repository unter
[`skills/dlrg-lernsatz.zip`](skills/dlrg-lernsatz.zip).

**claude.ai**
1. In den Einstellungen unter „Funktionen“ die Codeausführung einschalten („Code execution and file creation“ bzw.
   „Dateien erstellen und bearbeiten“). Ohne sie funktionieren Skills nicht.
2. Die ZIP-Datei unverändert (nicht entpackt) als Skill hochladen und einschalten. Wo das Menü liegt, hängt von der
   Oberfläche ab („Anpassen“ → „Skills“ oder „Plugins“ → „Hinzufügen“); Anleitung:
   [Using Skills in Claude](https://support.claude.com/en/articles/12512180-using-skills-in-claude).

**Claude Code:** `unzip dlrg-lernsatz.zip -d ~/.claude/skills/`, danach `/dlrg-lernsatz` aufrufen.

**So geht's**
1. Unterlage hochladen und z. B. schreiben: „Erstelle daraus einen DLRG-Lernsatz.“
2. Claude fragt nach Titel, Bereich und Kartenart (dieselbe Auswahl wie in der App) und liefert eine Datei
   `<name>.json`.
3. In der App: „+“ (Deck hinzufügen) oben rechts → „Deck-Datei importieren“ → Datei wählen. Für eine neue Fassung eines vorhandenen
   Lernsatzes beim Import „Updaten“ wählen – Lernstand und Chats bleiben erhalten.

Die App prüft jede Datei beim Import noch einmal. Lernsätze aus Teilnehmerunterlagen sind nur für dein eigenes
Lernen gedacht.

## Datenschutz

- **Kein Konto, kein Tracking.** Die App braucht keine Anmeldung und enthält keine Werbung, keine Analyse- und keine
  Absturzberichts-Dienste.
- **Deine Daten bleiben auf dem Gerät.** Lernstand, Statistik, eigene Decks und Chat-Verläufe liegen in einer
  verschlüsselten Datenbank auf deinem Gerät. Die App schließt alle ihre Daten von Android-Backups (auch Cloud-Backup)
  und von der Übertragung auf ein neues Gerät aus. Das heißt auch: Bei einem Gerätewechsel oder nach dem
  Deinstallieren sind sie weg. Eigene Decks kannst du vorher exportieren, den Lernstand nicht.
- **Unterbrochene Erstellung.** Damit du sie fortsetzen kannst, bewahrt die App Einstellungen und bisherige Karten in
  der verschlüsselten Datenbank auf und eine Kopie des Dokuments verschlüsselt (eigener Schlüssel, geschützt im
  Android Keystore) im App-Speicher – bis du speicherst oder verwirfst, höchstens 7 Tage. Auch das Löschen des
  API-Schlüssels lässt sie stehen; verwerfen kannst du sie in der Deck-Liste.

**Was verlässt das Gerät, wann, an wen** (Verbindungen zu Anthropic, Google und OpenAI laufen nur verschlüsselt über HTTPS;
der Schlüssel steht dabei nur im Header, nie in der Adresse):

| Was | Wann | An wen |
|---|---|---|
| **Frage zur Karte:** die Karte (Frage, Antwort bzw. Antwortmöglichkeiten, Erklärung, Quelle, Hinweise), deine Frage und bis zu 20 frühere Nachrichten des Chats zu dieser Karte. Keine Namen, keine Kontodaten, kein Lernstand. | Nur wenn du eine Frage absendest. | Anthropic (`api.anthropic.com`) |
| **Aus Dokument erstellen:** das ganze gewählte Dokument. Eine PDF wird über die Dateischnittstelle von Anthropic unter einem zufälligen Dateinamen (nicht deinem) hochgeladen und nach dem Durchlauf gelöscht; als Sicherheitsnetz läuft sie nach 24 Stunden ab. Text wird abschnittsweise direkt in den Anfragen gesendet. | Nur nachdem du auf dem Bildschirm mit dem Datenschutzhinweis „Karten erstellen“ tippst. | Anthropic (`api.anthropic.com`) |
| **Unterlage im Chat:** mit „Passende Stellen“ bis zu 5 passende Stellen deiner Unterlage (zusammen höchstens 6 000 Zeichen) zur jeweiligen Frage, mit Seitenangabe und Dokumentname. Bei „Ganze Unterlage“ der ganze gespeicherte Text aller Unterlagen des Decks mit jeder Frage. Die Suche selbst läuft auf dem Gerät. | Nur wenn „Passende Stellen“ gewählt ist bzw. nachdem du „Ganze Unterlage senden“ bestätigt hast, und du eine Frage absendest. | Der gewählte Anbieter (Anthropic, Google oder OpenAI) |
| **Schlüssel prüfen:** nur dein API-Schlüssel zur Anmeldung, keine Inhalte. | Wenn du „Prüfen und speichern“ oder „Prüfen“ tippst. | Anthropic (`api.anthropic.com`) |
| **Frage zur Karte mit Google Gemini:** dieselben Inhalte wie bei Anthropic. Die App bittet Google per Anfrage, sie nicht in den Protokollen deines Projekts zu speichern (`store: false`). | Nur wenn Google Gemini als Anbieter gewählt ist und du eine Frage absendest. | Google (`generativelanguage.googleapis.com`) |
| **Schlüssel prüfen bei Google:** nur dein API-Schlüssel, keine Inhalte (die App fragt die Liste der Modelle ab). | Wenn Google Gemini gewählt ist und du „Prüfen und speichern“ oder „Prüfen“ tippst. | Google (`generativelanguage.googleapis.com`) |
| **Aus Dokument erstellen mit Google Gemini:** das ganze gewählte Dokument. Eine PDF wird über die Dateischnittstelle von Google ([Files API](https://aistudio.google.com/docs/files)) unter einem zufälligen Dateinamen (nicht deinem) hochgeladen, nur an `generativelanguage.googleapis.com`, und nach dem Durchlauf gelöscht; als Sicherheitsnetz löscht Google sie nach 48 Stunden automatisch. Text wird abschnittsweise direkt in den Anfragen gesendet. Die Anfragen bitten Google, sie nicht zu protokollieren (`store: false`). In der kostenlosen Stufe gilt die Datennutzung unten. | Nur wenn Google Gemini gewählt ist und du auf dem Bildschirm mit dem Datenschutzhinweis „Karten erstellen“ tippst. | Google (`generativelanguage.googleapis.com`) |
| **Frage zur Karte mit OpenAI:** dieselben Inhalte wie bei Anthropic. Die App bittet OpenAI per Anfrage, Anfrage und Antwort nicht zu speichern (`store: false`). | Nur wenn OpenAI als Anbieter gewählt ist und du eine Frage absendest. | OpenAI (`api.openai.com`) |
| **Schlüssel prüfen bei OpenAI:** nur dein API-Schlüssel, keine Inhalte (die App fragt die Liste der Modelle ab). | Wenn OpenAI gewählt ist und du „Prüfen und speichern“ oder „Prüfen“ tippst. | OpenAI (`api.openai.com`) |
| **Aus Dokument erstellen mit OpenAI:** das ganze gewählte Dokument. Eine PDF wird über die Dateischnittstelle von OpenAI unter einem zufälligen Dateinamen (nicht deinem) hochgeladen und nach dem Durchlauf gelöscht; als Sicherheitsnetz löscht OpenAI sie nach 2 Stunden automatisch. Text wird abschnittsweise direkt in den Anfragen gesendet (`store: false`). | Nur wenn OpenAI gewählt ist und du auf dem Bildschirm mit dem Datenschutzhinweis „Karten erstellen“ tippst. | OpenAI (`api.openai.com`) |
| **Aufräumen:** eine Löschanfrage mit den Kennungen liegengebliebener PDFs, keine Inhalte – bei jedem Anbieter nur mit dessen eigenem Schlüssel. | Beim App-Start, nur falls eine frühere Erstellung eine PDF nicht löschen konnte (z. B. weil die App beendet wurde). | Der Anbieter, bei dem die PDF liegt (Anthropic, Google oder OpenAI) |
| **Quellen-Links:** der Aufruf der Webseite. Die Seite sieht dabei, wie bei jedem Link, deine IP-Adresse. | Nur wenn du „Quelle öffnen“ oder einen Link unter einer AI-Antwort tippst; der Link öffnet sich in deinem Browser. Links aus AI-Antworten sind als „Von der KI vorgeschlagen – ungeprüft“ gekennzeichnet; Links auf Seiten, die sich als Anthropic, Claude, Gemini, AI Studio, OpenAI oder ChatGPT ausgeben, zeigt die App nicht an. | Die verlinkte Webseite (z. B. doi.org, erc.edu) |

**Sonst nichts:** keine Analyse, keine Absturzberichte, kein Cloud-Backup. Ohne AI-Funktionen und Quellen-Links baut
die App keine Verbindung auf.

Lade nur Material hoch, das du weitergeben darfst, und keine personenbezogenen Daten. Anthropic verarbeitet die Daten
nach seinen eigenen Bedingungen, abgerechnet über dein eigenes Anthropic-Konto. Wie lange Anthropic Daten aufbewahrt,
steht in [API and data retention](https://platform.claude.com/docs/en/manage-claude/api-and-data-retention) und in der
[Datenschutzerklärung von Anthropic](https://www.anthropic.com/legal/privacy).

**Google Gemini** unterscheidet laut den [Gemini API Additional Terms of Service](https://aistudio.google.com/docs/terms)
zwischen kostenloser und bezahlter Nutzung:

| | Kostenlose Stufe (ohne Abrechnung) | Mit aktivierter Abrechnung |
|---|---|---|
| Nutzung zur Produktverbesserung | Ja: Google nutzt Eingaben und Antworten zur Verbesserung seiner Produkte und des maschinellen Lernens. | Nein. |
| Menschliche Prüfung | Ja: Menschen können Eingaben und Antworten lesen und annotieren. Google rät, keine vertraulichen oder personenbezogenen Daten zu senden. | Keine Nutzung zur Produktverbesserung; Google speichert Eingaben und Antworten nur befristet, um Missbrauch zu erkennen. |
| Ausnahme | Im EWR, in der Schweiz und im Vereinigten Königreich gelten laut Google auch für die kostenlose Stufe die Bedingungen der bezahlten Nutzung. | – |
| Weitere Bedingungen | – | Verarbeitung nach Googles [Data Processing Addendum](https://cloud.google.com/terms/data-processing-addendum). |

Für die Weitergabe an andere verlangt Google die bezahlte Stufe: Laut den Bedingungen dürfen API-Clients, die
Nutzerinnen und Nutzern im EWR, in der Schweiz oder im Vereinigten Königreich zur Verfügung gestellt werden, nur die
bezahlten Dienste verwenden („You may use only Paid Services when making API Clients available to users in the
European Economic Area, Switzerland, or the United Kingdom“). Außerdem setzt Google ein Mindestalter von 18 Jahren
voraus. Die App lässt die kostenlose Stufe zu, verlangt aber vor der ersten Nutzung eines Gemini-Schlüssels eine
einmalige Bestätigung (siehe [AI-Funktionen und API-Schlüssel](#ai-funktionen-und-api-schlüssel)); gespeichert werden nur Zeitpunkt
und Stand der Bedingungen, lokal auf dem Gerät. Die App bewertet die Bedingungen nicht rechtlich, und die Bestätigung
ist keine Gewähr, dass die Nutzung im Einzelfall zulässig ist.

Dazu kommen die [Datenschutzerklärung von Google](https://policies.google.com/privacy) und die Regeln zur
[Protokollierung](https://aistudio.google.com/docs/logs-policy). Die App zeigt den Hinweis zur Datennutzung bei der
Auswahl von Google Gemini und auf der Schlüsselseite.

**OpenAI** nutzt laut [Your data](https://developers.openai.com/api/docs/guides/your-data) Daten aus der API nicht zum
Training, solange du nicht ausdrücklich zustimmst. Zur Missbrauchserkennung speichert OpenAI Eingaben und Antworten
bis zu 30 Tage (länger nur bei gesetzlicher Pflicht); hochgeladene Dateien bleiben bis zum Löschen gespeichert (die App
löscht sie gleich nach dem Durchlauf, spätestens nach 2 Stunden laufen sie ab). Vertragspartner im EWR und in der
Schweiz ist OpenAI Ireland Ltd. Es gelten das [Services Agreement](https://openai.com/policies/services-agreement/)
und die [Datenschutzerklärung von OpenAI](https://openai.com/policies/privacy-policy/). Die App zeigt den Hinweis zur
Datennutzung bei der Auswahl von OpenAI und auf der Schlüsselseite.

Die App fordert nur die Berechtigung „Internet“ an. Dateien wählst du selbst über die Android-Dateiauswahl aus; die
App hat keinen allgemeinen Zugriff auf deinen Speicher.

## Hinweis und Haftung

- DLRG Lernen ist eine **Lernhilfe** und ersetzt keine Ausbildung, Prüfung oder ärztliche Beratung. Medizinische Inhalte
  musst du in der Ausbildung praktisch lernen und üben.
- **Maßgeblich sind die Lehrgangsunterlagen, die aktuellen Leitlinien und deine Ausbilder.** Bei Widersprüchen gilt,
  was in deinem Lehrgang vermittelt wird.
- **AI kann sich irren.** Antworten im Chat, mit AI erstellte Karten und die Hinweise können falsch oder
  unvollständig sein. Prüfe sie mit deinem Lehrgangsmaterial.
- Die App ist **kein offizielles Angebot der DLRG** und wurde von ihr weder geprüft noch autorisiert.
- Im Notfall: **112**.

## Lizenz

- **Code:** [GNU General Public License v3.0](LICENSE) (GPL-3.0).
- **Lernsätze und Kartentexte** (`app/src/main/assets/decks/*.json`, auch die Hinweise mit ihren Quellenangaben):
  [Creative Commons Namensnennung – Weitergabe unter gleichen Bedingungen 4.0 International](LICENSES/CC-BY-SA-4.0.txt)
  (CC BY-SA 4.0).
- **Quellmaterial** wie die Teilnehmerunterlagen der DLRG ist nicht Teil des Repositorys und steht nicht unter diesen
  Lizenzen; die Rechte daran liegen bei ihren Inhabern. Leitlinien und Studien, auf die Hinweise verlinken, gehören
  ihren Herausgebern.

---

## Für Entwickler

Plan, Fortschritt und Sicherheitskonzept: [`docs/TODO.md`](docs/TODO.md). Arbeitsregeln (TDD, Speicherbudget,
Gerätetests, Dependency-Verification): [`CLAUDE.md`](CLAUDE.md).

### Stand

| Bereich | Status |
|---|---|
| Deck-Übersicht mit Bereichen, Lernmodus (Karteikarte, Multiple Choice), Kartenbrowser, Statistik | fertig |
| Deck Sanitätsausbildung A (434 Karten, 31 Hinweise mit Quellen-Links) | fertig |
| AI-Chat zu Karten (BYOK, Claude, Gemini oder OpenAI; OpenAI noch ungetestet mit echtem Schlüssel) | fertig |
| Import (JSON), Erweitern/Ersetzen/Updaten, Export, Erstellen aus PDF/TXT/MD (Claude, Gemini oder OpenAI) | fertig |
| Release (R8, Versionierung, Signierung) | in Arbeit |

### Build

Voraussetzungen: JDK 21, Android SDK mit Plattform 37.1 (`compileSdk 37`, `compileSdkMinor 1`).

```bash
./gradlew build          # kompiliert, Unit-Tests, Android Lint, Kover-Gate (80 %)
./gradlew spotlessApply  # ktlint-Formatierung
./gradlew installDebug   # auf Gerät/Emulator installieren
```

Screenshots in [`docs/screenshots/`](docs/screenshots/) entstehen per Screenshot-Tests (Roborazzi) und werden in CI
gegen diese Referenzen geprüft; Details in [`CLAUDE.md`](CLAUDE.md).

### Release-Build

`./gradlew assembleRelease` (läuft auch in `build`) baut mit R8 (Minify + Resource-Shrinking). Version: nur in
`build-logic/convention/src/main/kotlin/AppRelease.kt` (`AppVersion.NAME`, SemVer; versionCode =
Major · 10 000 + Minor · 100 + Patch). Signiert wird nur, wenn die Umgebungsvariablen `DLRG_KEYSTORE_FILE`,
`DLRG_KEYSTORE_PASSWORD`, `DLRG_KEY_ALIAS` und `DLRG_KEY_PASSWORD` gesetzt sind (CI-Secrets); sonst entsteht
`app-release-unsigned.apk`. Keystore und Passwörter gehören nie ins Repository. Releases (signierte APK als
Entwurf per Tag `v<Version>`, Einrichtung von Keystore und Secrets): [`docs/release.md`](docs/release.md).

### Module

| Modul | Inhalt |
|---|---|
| `:app` | Compose-UI (Material 3), Navigation, Hilt-Wiring |
| `:core:domain` | reines Kotlin: Modelle, FSRS, Lernplanung, Merge-Strategien, Deck-Format, AI-Port |
| `:core:data` | Room + SQLCipher, Repositories, mitgelieferte Decks |
| `:core:ai` | Anbindung an die Anthropic-API (Streaming, Prompts, Structured Outputs, Fehler-Mapping) und an die Gemini- und OpenAI-API (Chat und Kartenerstellung über REST/SSE mit OkHttp, Files API; OpenAI über die Responses API) |
| `:core:security` | Android Keystore, verschlüsselte Speicherung eines API-Keys pro Anbieter |

Gemeinsame Build-Logik liegt in `build-logic/` (Convention Plugins).

### Decks (Lernsätze)

- Format und JSON-Schema: [`docs/deck-format.md`](docs/deck-format.md),
  [`docs/deck-format.schema.json`](docs/deck-format.schema.json)
- Mitgelieferte Decks: `app/src/main/assets/decks/`
- Neuen Lehrgang ergänzen: [`docs/adding-courses.md`](docs/adding-courses.md)
- Claude-Skill zum Erstellen von Lernsätzen: [`skills/dlrg-lernsatz/`](skills/dlrg-lernsatz/), Aufbau und Pflege in
  [`docs/design/skill-deck-creation.md`](docs/design/skill-deck-creation.md)
- Geprüfte Quellen-Links der Hinweise: [`docs/sources/`](docs/sources/), eingetragen mit `scripts/add_flag_links.py`
- Design-Spezifikationen: [`docs/design/`](docs/design/)

Hochgeladene Inhalte und AI-Antworten werden als nicht vertrauenswürdige Daten behandelt und vor dem Speichern
validiert.
