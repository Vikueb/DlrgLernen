package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OnDeviceModelTest {
    private val gib = 1L shl 30

    @Test
    fun aDeviceWithEightGigabytesGetsTheLargerModel() {
        // An 8 GB phone reports about 7.3 GiB.
        assertThat(OnDeviceModel.forDevice(totalMemoryBytes = (7.3 * gib).toLong(), runtimeAvailable = true)).isEqualTo(OnDeviceModel.E4B)
    }

    @Test
    fun aDeviceWithSixGigabytesGetsTheSmallerModel() {
        assertThat(OnDeviceModel.forDevice((5.5 * gib).toLong(), runtimeAvailable = true)).isEqualTo(OnDeviceModel.E2B)
    }

    @Test
    fun aDeviceWithLessMemoryOrWithoutTheRuntimeGetsNone() {
        assertThat(OnDeviceModel.forDevice((3.6 * gib).toLong(), runtimeAvailable = true)).isNull()
        assertThat(OnDeviceModel.forDevice(12 * gib, runtimeAvailable = false)).isNull()
    }

    @Test
    fun theLargerModelFallsBackToTheSmallerOne() {
        assertThat(OnDeviceModel.E4B.smaller).isEqualTo(OnDeviceModel.E2B)
        assertThat(OnDeviceModel.E2B.smaller).isNull()
    }

    @Test
    fun everyModelIsPinnedToARevisionAndAChecksum() {
        OnDeviceModel.entries.forEach {
            assertThat(it.url).startsWith("https://huggingface.co/litert-community/")
            assertThat(it.url).containsMatch("/resolve/[0-9a-f]{40}/")
            assertThat(it.url).endsWith("/${it.fileName}")
            assertThat(it.sha256).matches("[0-9a-f]{64}")
            assertThat(it.bytes).isGreaterThan(1_000_000_000L)
        }
    }

    @Test
    fun storedNamesAreStable() {
        assertThat(OnDeviceModel.entries.map { it.name }).containsExactly("E4B", "E2B")
        assertThat(OnDeviceModel.fromStored("E2B")).isEqualTo(OnDeviceModel.E2B)
        assertThat(OnDeviceModel.fromStored("E9B")).isNull()
    }
}
