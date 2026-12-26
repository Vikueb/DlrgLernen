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

/** One item of the quality check: a card of the San A deck and a follow-up question a learner might ask. */
data class QualityItem(
    val cardId: String,
    val question: String,
)

/** 20 cards across the chapters of San A (9.4); each is asked once with the card only and once with passages. */
val QUALITY_SET =
    listOf(
        QualityItem("san-a.k01.002", "Ist ein verstauchter Knöchel schon ein Notfall im Sinne dieser Definition?"),
        QualityItem("san-a.k01.012", "Warum kommt der Eigenschutz vor der Hilfe für den Patienten?"),
        QualityItem("san-a.k02.008", "Warum atmet man nach langem Luftanhalten irgendwann automatisch wieder?"),
        QualityItem("san-a.k03.002", "Wie lange prüfe ich die Atmung, und worauf achte ich dabei genau?"),
        QualityItem("san-a.k03.008", "Wie finde ich beim Patienten die passende Größe?"),
        QualityItem("san-a.k04.005", "Was bringt das Aufstützen der Arme genau?"),
        QualityItem("san-a.k04.012", "Warum hilft das Atmen in einen Beutel?"),
        QualityItem("san-a.k05.003", "Was zählt alles zu den Lebenszeichen?"),
        QualityItem("san-a.k05.012", "Darf ich als Laie so ein Gerät überhaupt benutzen?"),
        QualityItem("san-a.k06.005", "Zeigen Frauen andere Anzeichen als Männer?"),
        QualityItem("san-a.k06.012", "Warum ist die Haut kalt und blass?"),
        QualityItem("san-a.k07.008", "Warum soll ich das Gelenk nicht wieder einrenken?"),
        QualityItem("san-a.k07.012", "Warum darf eine Kältekompresse nicht direkt auf die Haut?"),
        QualityItem("san-a.k08.003", "Muss ich den Notruf wählen, wenn die Ausfälle schon wieder weg sind?"),
        QualityItem("san-a.k09.003", "Warum ist ein Stich im Mund gefährlicher als am Arm?"),
        QualityItem("san-a.k09.008", "Warum soll die Kleidung hell sein?"),
        QualityItem("san-a.k10.003", "Wie unterscheide ich einen Hitzschlag von einer Hitzeerschöpfung?"),
        QualityItem("san-a.k10.008", "Warum nur den Kopf kühlen und nicht den ganzen Körper?"),
        QualityItem("san-a.k11.005", "Wann darf ich den Rautekgriff anwenden und wann nicht?"),
        QualityItem("san-a.k12.008", "Warum nur bei unmittelbarer Gefahr?"),
    )
