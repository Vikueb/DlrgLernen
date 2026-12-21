package de.vikueb.dlrglernen.domain.model

/**
 * The DLRG field a deck belongs to, used to group the deck list. A fixed list: decks with a missing or unknown
 * category (e.g. from a newer app version) belong to [SONSTIGES]. Names are stored in the database and files;
 * the declaration order is the order of the deck list, with [SONSTIGES] last.
 */
enum class DeckCategory {
    SCHWIMMEN,
    RETTUNGSSCHWIMMEN,
    SANITAETSWESEN,
    EINSATZ,
    VERWALTUNG,
    SONSTIGES,
}
