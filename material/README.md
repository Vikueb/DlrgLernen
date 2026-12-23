# Lehrgangsmaterial

Ablage für die Unterlagen, aus denen die mitgelieferten Lernsätze entstehen: `material/<bereich>/<lehrgang>/`
(Ablauf: [`docs/adding-courses.md`](../docs/adding-courses.md)).

Die Unterlagen selbst (z. B. die Teilnehmerunterlagen der DLRG als PDF) sind **nicht im Repository**: Die Rechte daran
liegen bei ihren Inhabern, das Repo ist öffentlich. Sie liegen nur lokal beim Maintainer; `.gitignore` schließt
`material/**/*.pdf` aus. Nach dem Erstellen der Karten werden sie nicht mehr gebraucht.

Lokal erwartete Datei (für die Suchqualitäts-Tests, ohne sie werden diese übersprungen):

- `material/sanitaetswesen/san-a/TeilnehmerunterlageSan_A_2021.pdf` – Teilnehmerunterlage Sanitätsausbildung A
  (DLRG, 2021). Genutzt von `SanAGoldenSetTest` (`:core:domain`, braucht `pdftotext`) und `SanAHandbookOnDeviceTest`
  (Gerätetest).
