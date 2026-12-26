package de.vikueb.dlrglernen.lab

/**
 * The instruction for the card chat in the mode "Nur Karte", shortened for a small model. The real questions for
 * the quality check (9.4) come from the San A deck; these are fixed so that speed runs are comparable.
 */
const val SYSTEM_INSTRUCTION =
    "Du bist Lernhelfer für einen DLRG-Sanitätslehrgang (San A). Antworte auf Deutsch, kurz und sachlich, " +
        "in höchstens fünf Sätzen. Wenn du dir nicht sicher bist, sag das, statt etwas zu erfinden."

val LAB_QUESTIONS =
    listOf(
        "Lernkarte: „Woran erkennst du einen Schock?“ Antwort: „Blässe, kalter Schweiß, schneller flacher Puls, " +
            "Unruhe.“ Frage: Warum ist der Puls beim Schock schnell?",
        "Lernkarte: „Wie lagerst du eine bewusstlose Person mit normaler Atmung?“ Antwort: „Stabile Seitenlage.“ " +
            "Frage: Warum genau diese Lage, und was muss ich danach weiter beobachten?",
        "Lernkarte: „Was gehört zum Notruf?“ Antwort: „Wo, was, wie viele, welche Verletzungen, warten auf " +
            "Rückfragen.“ Frage: Warum soll ich auf Rückfragen warten?",
    )
