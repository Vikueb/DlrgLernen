package de.vikueb.dlrglernen.data.update

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.settings.DataStoreAiSettings
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

class DefaultAppUpdatesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var now = Instant.parse("2026-12-28T10:00:00Z")
    private var answer: () -> ReleaseVersion? = { ReleaseVersion(0, 4, 0) }
    private var asked = 0

    private fun TestScope.updates() =
        DefaultAppUpdates(
            DataStoreAiSettings.preferences(backgroundScope) { File(folder.root, "app_settings.preferences_pb") },
            newest = {
                asked++
                answer()
            },
            now = { now },
            io = Dispatchers.Unconfined,
        )

    @Test
    fun nothingIsAskedBeforeTheUserAgrees() =
        runTest {
            val updates = updates()
            assertThat(updates.check.first()).isEqualTo(UpdateCheck.UNDECIDED)

            updates.checkIfDue()
            updates.setCheck(UpdateCheck.OFF)
            updates.checkIfDue()

            assertThat(asked).isEqualTo(0)
            assertThat(updates.latest.first()).isNull()
        }

    @Test
    fun onceOnItAsksAtMostOnceADay() =
        runTest {
            val updates = updates()
            updates.setCheck(UpdateCheck.ON)

            updates.checkIfDue()
            assertThat(updates.latest.first()).isEqualTo(ReleaseVersion(0, 4, 0))
            now += Duration.ofHours(23)
            updates.checkIfDue()
            assertThat(asked).isEqualTo(1)

            answer = { ReleaseVersion(0, 5, 0) }
            now += Duration.ofHours(1)
            updates.checkIfDue()
            assertThat(asked).isEqualTo(2)
            assertThat(updates.latest.first()).isEqualTo(ReleaseVersion(0, 5, 0))
        }

    @Test
    fun aClockSetBackDoesNotBlockTheCheck() =
        runTest {
            val updates = updates()
            updates.setCheck(UpdateCheck.ON)
            updates.checkIfDue()

            now -= Duration.ofDays(3)
            updates.checkIfDue()

            assertThat(asked).isEqualTo(2)
        }

    @Test
    fun aFailedCheckKeepsTheLastResultAndTriesAgainAtTheNextStart() =
        runTest {
            val updates = updates()
            updates.setCheck(UpdateCheck.ON)
            updates.checkIfDue()

            now += Duration.ofDays(1)
            answer = { throw IOException("offline") }
            updates.checkIfDue()
            assertThat(updates.latest.first()).isEqualTo(ReleaseVersion(0, 4, 0))

            answer = { ReleaseVersion(0, 4, 1) }
            updates.checkIfDue()
            assertThat(asked).isEqualTo(3)
            assertThat(updates.latest.first()).isEqualTo(ReleaseVersion(0, 4, 1))
        }

    @Test
    fun notNowIsRememberedPerVersion() =
        runTest {
            val updates = updates()
            assertThat(updates.dismissed.first()).isNull()

            updates.dismiss(ReleaseVersion(0, 4, 0))

            assertThat(updates.dismissed.first()).isEqualTo(ReleaseVersion(0, 4, 0))
        }

    @Test
    fun turningItOffForgetsWhatWasFound() =
        runTest {
            val updates = updates()
            updates.setCheck(UpdateCheck.ON)
            updates.checkIfDue()

            updates.setCheck(UpdateCheck.OFF)

            assertThat(updates.check.first()).isEqualTo(UpdateCheck.OFF)
            assertThat(updates.latest.first()).isNull()
        }
}
