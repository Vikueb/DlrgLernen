package de.vikueb.dlrglernen.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        ReviewStateEntity::class,
        ReviewLogEntity::class,
        ChatMessageEntity::class,
        SourceDocumentEntity::class,
        SourcePassageEntity::class,
        GenerationJobEntity::class,
        GenerationJobCardEntity::class,
        ExamSettingsEntity::class,
    ],
    version = DlrgDatabase.VERSION,
)
@TypeConverters(Converters::class)
internal abstract class DlrgDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao

    abstract fun reviewDao(): ReviewDao

    abstract fun chatDao(): ChatDao

    abstract fun sourceDocumentDao(): SourceDocumentDao

    abstract fun generationJobDao(): GenerationJobDao

    abstract fun examSettingsDao(): ExamSettingsDao

    companion object {
        const val NAME = "dlrg.db"
        const val VERSION = 7

        /** Every schema change since the first release; destructive migration is never allowed. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
    }
}
