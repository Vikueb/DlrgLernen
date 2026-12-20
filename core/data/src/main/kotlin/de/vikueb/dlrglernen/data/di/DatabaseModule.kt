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
import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.KeyLossSignal
import kotlinx.coroutines.Dispatchers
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
        keyLoss: KeyLossSignal,
    ): DlrgDatabase {
        val passphrase =
            DatabasePassphrase(
                keyFile = File(context.noBackupFilesDir, "db.key"),
                databaseFile = context.getDatabasePath(DlrgDatabase.NAME),
                encryptor = encryptor,
                keyLoss = keyLoss,
            ) { context.deleteDatabase(DlrgDatabase.NAME) }.obtain()
        System.loadLibrary("sqlcipher")
        return Room
            .databaseBuilder(context, DlrgDatabase::class.java, DlrgDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(*DlrgDatabase.MIGRATIONS)
            .build()
    }

    @Provides
    fun databaseAccess(database: Lazy<DlrgDatabase>) = DatabaseAccess(database, Dispatchers.IO)
}
