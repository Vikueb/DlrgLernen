# F.28 Karten durch Wischen beantworten

Gilt für den Lernmodus und „Trotzdem üben“ (dort ohne Einfluss auf den Lernplan).

## Bewertung (`answerRating`, `:core:domain`)

| Antwort | FSRS |
|---|---|
| links / „Nicht gewusst“ | AGAIN |
| rechts / „Gewusst“, Bedenkzeit unter 40 s | GOOD |
| rechts / „Gewusst“, Bedenkzeit ab 40 s | HARD |

- Falsch ist nie HARD: Für FSRS heißt HARD „gewusst, aber mit Mühe“, die Abstände würden zu lang.
- EASY wird nicht mehr vergeben: Eine schnelle Antwort kann auch an einer kurzen Frage liegen. Folge: Eine neue Karte
  kommt in der ersten Sitzung immer ein zweites Mal. Alte EASY-Bewertungen bleiben gültig.
- Bedenkzeit (`AnswerTimer`): vom Erscheinen der Frage bis „Antwort zeigen“ bzw. „Prüfen“, nur solange der Bildschirm
  sichtbar ist. Wird nicht gespeichert.
- Multiple Choice: Eine falsche Auswahl kann nur „nicht gewusst“ sein, eine richtige beides (geraten).

## Geste (`SwipeToAnswer`)

- Erst nach dem Aufdecken und nicht, während gespeichert wird. Senkrechtes Scrollen bleibt.
- Die Karte folgt dem Finger und färbt sich zunehmend grün (`KnownColors`) bzw. rot (`error`), dazu Symbol und Text
  („Gewusst“ / „Nicht gewusst“): nie nur über Farbe.
- Gewertet wird beim Loslassen ab einem Drittel der Breite (höchstens 200 dp), unabhängig vom Tempo; sonst federt sie
  zurück. Schlägt das Speichern fehl, kommt sie zurück.
- Ein Wisch direkt vom Bildschirmrand ist die Zurück-Geste von Android; sie wird nicht blockiert.
- „Gewusst“ ist auch als Knopf grün: Das DLRG-Rot eines Hauptknopfs sähe nach „nicht gewusst“ aus.
- Die Knöpfe (`AnswerBar`) bleiben für TalkBack, Schalterzugriff und zum Entdecken.

## Aufdecken durch Wischen nach oben (F.32, `SwipeToReveal`)

- Nach oben wischen entspricht „Antwort zeigen“ bzw. „Prüfen“ (erst mit einer Auswahl). Antippen der Karte bleibt.
- Scrollen geht vor: Nur ein Wisch, der am Ende der Karte beginnt, deckt auf. Wer eine lange Karte liest und über das
  Ende hinaus wischt, deckt sie nicht versehentlich auf.
- Die Karte folgt dem Finger gebremst, damit die Frage sichtbar bleibt; unten erscheint „↑ Antwort zeigen“ / „↑ Prüfen“. Gewertet wird beim Loslassen ab 96 dp.

## Einfärben und Zurückwischen (F.33)

- Beim Wischen nach oben färbt sich die Karte zunehmend blau (`secondary`, DLRG-Blau), der Hinweis ebenso: Aufdecken
  ist keine Antwort, Grün und Rot bleiben „Gewusst“/„Nicht gewusst“, Gelb den Hinweisen vorbehalten.
- Nach unten wischen dreht eine aufgedeckte Frage/Antwort-Karte zurück, oben erscheint „↓ Frage zeigen“ (gleiche
  Schwelle, gleiche Färbung). Scrollen geht vor: Nur ein Wisch, der am Anfang der Karte beginnt, zählt.
- Multiple Choice nicht: Nach „Prüfen“ ist die Lösung zu sehen, eine neue Auswahl wäre keine Prüfung mehr.
- Die Bedenkzeit vom ersten Aufdecken bleibt (`Studying.answerSeen`); Bewerten geht erst nach erneutem Aufdecken.
- Nicht während gespeichert wird, nicht bei „Nur Knöpfe“. Für TalkBack gibt es keinen Knopf dafür: Aufdecken geht dort
  nur über den Knopf, versehentliches Aufdecken durch Wischen kommt nicht vor.
- Das Tutorial zeigt bei einer zurückgedrehten Karte wieder den Text zur Frage (`StudyMoment.TURNED_BACK`), wertet
  sie aber nicht als neue Karte: Weiter geht es erst nach dem Bewerten.

## Antwortweise wählen (F.29)

- Gilt seit F.32 auch fürs Aufdecken.

- `AnswerInput` (`AnswerSettings`, DataStore `app_settings`): BOTH (Standard), SWIPE, BUTTONS; ohne Wert wurde noch nicht
  gefragt.
- Die Frage kommt beim ersten Aufdecken im Lernen oder Üben: Dann geht es ums Antworten, und die Bedenkzeit läuft nicht
  mehr. Wegklicken speichert den Standard. Lässt sich die Wahl nicht speichern, gilt sie für die Sitzung.
- SWIPE ersetzt die Knöpfe durch einen Hinweis. Mit TalkBack (Touch-Erkundung) bleiben die Knöpfe, sonst ließe sich
  keine Karte beantworten.

## Rückgängig

Nach jeder Antwort Snackbar „Als „Gewusst“ gewertet“ mit „Rückgängig“ (nur die letzte Antwort, auch vom Abschluss aus).
`ReviewRepository.undoLastReview` löscht den Log-Eintrag und stellt den vorherigen Stand in einer Transaktion her, also
stimmen auch Tageslimit und Statistik. Die Karte erscheint wieder aufgedeckt.
