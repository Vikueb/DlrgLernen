package de.vikueb.dlrglernen.data.repository

import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.ExamSettingsEntity
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.exam.ExamSettingsRepository
import de.vikueb.dlrglernen.domain.model.DeckId
import javax.inject.Inject

/**
 * Exam settings in their own table next to the deck: encrypted like all learning data, deleted with the deck by the
 * foreign key, and untouched by deck updates (which only change the deck row).
 */
internal class RoomExamSettingsRepository
    @Inject
    constructor(
        private val db: DatabaseAccess,
    ) : ExamSettingsRepository {
        override suspend fun get(deckId: DeckId): ExamSettings? =
            db.read { examSettingsDao().get(deckId.value) }?.let { ExamSettings(it.questions, it.passPercent) }

        override suspend fun save(
            deckId: DeckId,
            settings: ExamSettings,
        ) = db.transaction {
            // The deck may have been deleted meanwhile; its settings are then not worth keeping.
            if (deckDao().deck(deckId.value) != null) {
                examSettingsDao().upsert(ExamSettingsEntity(deckId.value, settings.questions, settings.passPercent))
            }
        }
    }
