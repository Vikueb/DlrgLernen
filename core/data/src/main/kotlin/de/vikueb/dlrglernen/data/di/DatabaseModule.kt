package de.vikueb.dlrglernen.data.di

import android.content.Context
import androidx.room.Room
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.DatabasePassphrase
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.data.repository.EncryptedJobDocument
import de.vikueb.dlrglernen.data.repository.RoomGenerationJobStore
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.security.StreamEncryptor
import kotlinx.coroutines.Dispatchers
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.time.Clock
import javax.inject.Singleton

/** SQLCipher wiring; unit tests use an in-memory Room database instead (no SQLCipher native library there). */
@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
        encryptor: Encryptor,
        keyLoss: KeyLossSignal,
    ): DlrgDatabase {
        val passphrase =
            DatabasePassphrase(
                keyFile = File(context.noBackupFilesDir, "db.key"),
                databaseFile = context.getDatabasePath(DlrgDatabase.NAME),
                encryptor = encryptor,
                keyLoss = keyLoss,
                belonging = listOf(jobFolder(context)),
            ) { context.deleteDatabase(DlrgDatabase.NAME) }.obtain()
        System.loadLibrary("sqlcipher")
        return Room
            .databaseBuilder(context, DlrgDatabase::class.java, DlrgDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(*DlrgDatabase.MIGRATIONS)
            .build()
    }

    /** The document of a resumable generation lives encrypted next to the database, excluded from backups. */
    @Provides
    @Singleton
    fun generationJobStore(
        @ApplicationContext context: Context,
        access: DatabaseAccess,
        encryptor: StreamEncryptor,
        clock: Clock,
    ): GenerationJobStore =
        RoomGenerationJobStore(
            access,
            EncryptedJobDocument(File(jobFolder(context), "document.bin"), encryptor),
            clock,
            Dispatchers.IO,
        )

    @Provides
    fun databaseAccess(database: Lazy<DlrgDatabase>) = DatabaseAccess(database, Dispatchers.IO)
}

/** The folder of the resumable generation job's document, next to the database whose key it shares. */
private fun jobFolder(context: Context) = File(context.noBackupFilesDir, "generation")
