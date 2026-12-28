package de.vikueb.dlrglernen.domain.update

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test

class ReleaseVersionTest {
    @Test
    fun readsGitHubTagsAndTheAppsOwnName() {
        assertThat(ReleaseVersion.parse("v0.4.0")).isEqualTo(ReleaseVersion(0, 4, 0))
        assertThat(ReleaseVersion.parse("0.3.0")).isEqualTo(ReleaseVersion(0, 3, 0))
        assertThat(ReleaseVersion.parse("v12.0.10").toString()).isEqualTo("12.0.10")
    }

    @Test
    fun anythingElseIsNoRelease() {
        listOf("", "v1", "v1.2", "1.2.3.4", "v1.2.3-rc1", "V1.2.3", "v1.2.3 ", "x1.2.3", "v1.2.99999", "v١.٢.٣")
            .forEach { assertThat(ReleaseVersion.parse(it)).isNull() }
    }

    @Test
    fun comparesPartByPart() {
        val versions = listOf("0.10.0", "0.3.1", "1.0.0", "0.3.0", "0.9.9").map { checkNotNull(ReleaseVersion.parse(it)) }

        assertThat(versions.sorted().map(ReleaseVersion::toString))
            .containsExactly("0.3.0", "0.3.1", "0.9.9", "0.10.0", "1.0.0")
            .inOrder()
    }

    @Test
    fun theReleasePageIsBuiltByTheAppNotTakenFromTheResponse() {
        assertThat(ReleaseVersion(0, 4, 0).releasePage).isEqualTo("https://github.com/Vikueb/DlrgLernen/releases/tag/v0.4.0")
    }

    @Test
    fun aCheckChoiceIsReadBackOrUndecided() {
        assertThat(UpdateCheck.entries.map { UpdateCheck.fromStored(it.name) }).isEqualTo(UpdateCheck.entries)
        assertThat(UpdateCheck.fromStored(null)).isEqualTo(UpdateCheck.UNDECIDED)
        assertThat(UpdateCheck.fromStored("SOMETIMES")).isEqualTo(UpdateCheck.UNDECIDED)
    }
}

class AvailableUpdateTest {
    private val installed = ReleaseVersion(0, 3, 0)

    private fun available(
        check: UpdateCheck,
        latest: ReleaseVersion?,
    ) = runBlocking {
        object : AppUpdates {
            override val check = flowOf(check)
            override val latest = flowOf(latest)
            override val dismissed = flowOf<ReleaseVersion?>(null)

            override suspend fun setCheck(check: UpdateCheck) = Unit

            override suspend fun dismiss(version: ReleaseVersion) = Unit

            override suspend fun checkIfDue() = Unit
        }.available(installed).first()
    }

    @Test
    fun onlyANewerReleaseWhileCheckingIsOn() {
        assertThat(available(UpdateCheck.ON, ReleaseVersion(0, 4, 0))).isEqualTo(ReleaseVersion(0, 4, 0))
        assertThat(available(UpdateCheck.ON, installed)).isNull()
        assertThat(available(UpdateCheck.ON, ReleaseVersion(0, 2, 0))).isNull()
        assertThat(available(UpdateCheck.ON, null)).isNull()
        assertThat(available(UpdateCheck.OFF, ReleaseVersion(0, 4, 0))).isNull()
        assertThat(available(UpdateCheck.UNDECIDED, ReleaseVersion(0, 4, 0))).isNull()
    }
}
