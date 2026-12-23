package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.testing.FakeGenerationJobStore
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class StartupCleanupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theStartDeletesPrivateCopiesAndLeftoverUploads() {
        val copy = File(context.cacheDir, "import/left.pdf").apply { parentFile?.mkdirs() }.apply { writeText("%PDF-") }
        var cleaned = 0

        // runTest waits for the coroutine the cleanup launches in its scope.
        val jobs =
            object : FakeGenerationJobStore() {
                var read = 0

                override suspend fun job() = super.job().also { read++ }
            }
        runTest { StartupCleanup(context, { cleaned++ }, jobs, this).start() }

        assertThat(copy.exists()).isFalse()
        assertThat(cleaned).isEqualTo(1)
        // Reading the job drops it if it has expired.
        assertThat(jobs.read).isEqualTo(1)
    }
}
