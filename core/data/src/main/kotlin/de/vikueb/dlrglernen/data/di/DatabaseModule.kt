package de.vikueb.dlrglernen.data.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.db.DatabasePassphrase
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.security.Encryptor
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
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
    ): DlrgDatabase {
        val passphrase =
            DatabasePassphrase(File(context.noBackupFilesDir, "db.key"), encryptor)
                .obtain { context.deleteDatabase(DlrgDatabase.NAME) }
        System.loadLibrary("sqlcipher")
        return Room
            .databaseBuilder(context, DlrgDatabase::class.java, DlrgDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .build()
    }

    @Provides
    fun deckDao(database: DlrgDatabase) = database.deckDao()

    @Provides
    fun reviewDao(database: DlrgDatabase) = database.reviewDao()

    @Provides
    fun chatDao(database: DlrgDatabase) = database.chatDao()
}
