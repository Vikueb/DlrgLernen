package de.vikueb.dlrglernen.data.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * [AppUpdates] in the app's plain DataStore (versions and a time, nothing personal). [newest] asks GitHub
 * ([GitHubReleases.newest]); it runs on [io] at most once per [INTERVAL], and only while checking is on.
 */
internal class DefaultAppUpdates(
    private val preferences: DataStore<Preferences>,
    private val newest: () -> ReleaseVersion?,
    private val now: () -> Instant,
    private val io: CoroutineDispatcher,
) : AppUpdates {
    private val stored = preferences.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val check: Flow<UpdateCheck> = stored.map { UpdateCheck.fromStored(it[CHECK]) }.distinctUntilChanged()

    override val latest: Flow<ReleaseVersion?> = stored.map { it.version(LATEST) }.distinctUntilChanged()

    override val dismissed: Flow<ReleaseVersion?> = stored.map { it.version(DISMISSED) }.distinctUntilChanged()

    override suspend fun setCheck(check: UpdateCheck) {
        preferences.edit {
            it[CHECK] = check.name
            // Off forgets what was found, so nothing stale is offered; on again checks at the next start.
            if (check != UpdateCheck.ON) it.forget()
        }
    }

    override suspend fun dismiss(version: ReleaseVersion) {
        preferences.edit { it[DISMISSED] = version.toString() }
    }

    override suspend fun checkIfDue() {
        val current = stored.first()
        if (UpdateCheck.fromStored(current[CHECK]) != UpdateCheck.ON) return
        val last = current[CHECKED_AT]?.let(Instant::ofEpochMilli)
        val time = now()
        // A clock set back (last check "in the future") must not block checks for days.
        if (last != null && !last.isAfter(time) && Duration.between(last, time) < INTERVAL) return
        val found =
            try {
                withContext(io) { newest() }
            } catch (_: IOException) {
                return
            }
        preferences.edit {
            if (found == null) it.remove(LATEST) else it[LATEST] = found.toString()
            it[CHECKED_AT] = time.toEpochMilli()
        }
    }

    private fun Preferences.version(key: Preferences.Key<String>) = this[key]?.let(ReleaseVersion::parse)

    private fun MutablePreferences.forget() {
        remove(LATEST)
        remove(CHECKED_AT)
    }

    private companion object {
        val INTERVAL: Duration = Duration.ofDays(1)
        val CHECK = stringPreferencesKey("update_check")
        val LATEST = stringPreferencesKey("update_latest")
        val DISMISSED = stringPreferencesKey("update_dismissed")
        val CHECKED_AT = longPreferencesKey("update_checked_at")
    }
}
