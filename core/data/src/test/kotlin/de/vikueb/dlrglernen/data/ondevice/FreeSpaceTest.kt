package de.vikueb.dlrglernen.data.ondevice

import android.os.storage.StorageManager
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.UUID

class FreeSpaceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val storage = mockk<StorageManager>()
    private val volume = UUID.randomUUID()

    @Test
    fun countsWhatTheSystemCanFreeOnTheVolume() {
        val dir = folder.root
        every { storage.getUuidForPath(dir) } returns volume
        every { storage.getAllocatableBytes(volume) } returns 9_000_000_000

        assertThat(storage.allocatableBytes(dir)).isEqualTo(9_000_000_000)
    }

    @Test
    fun aVolumeUnknownToTheSystemFallsBackToItsUnusedSpace() {
        // A fixed value: the real one changes while other tests write files.
        val dir =
            object : File(folder.root.path) {
                override fun getUsableSpace() = 5_000_000_000
            }
        every { storage.getUuidForPath(dir) } throws IOException("unknown volume")

        assertThat(storage.allocatableBytes(dir)).isEqualTo(5_000_000_000)
    }
}
