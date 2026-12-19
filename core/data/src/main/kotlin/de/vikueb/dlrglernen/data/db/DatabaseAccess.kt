package de.vikueb.dlrglernen.data.db

import androidx.room.withTransaction
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Gives repositories the database, opened lazily on [ioDispatcher]: opening it derives the SQLCipher key via the
 * Android Keystore, which must never happen on the caller's (main) thread.
 */
internal class DatabaseAccess(
    private val database: Lazy<DlrgDatabase>,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun <T> read(block: suspend DlrgDatabase.() -> T): T = withContext(ioDispatcher) { database.get().block() }

    suspend fun <T> transaction(block: suspend DlrgDatabase.() -> T): T =
        withContext(ioDispatcher) {
            val db = database.get()
            db.withTransaction { db.block() }
        }

    fun <T> observe(block: DlrgDatabase.() -> Flow<T>): Flow<T> = flow { emitAll(database.get().block()) }.flowOn(ioDispatcher)
}
