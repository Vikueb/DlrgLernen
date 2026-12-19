package de.vikueb.dlrglernen.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PreferencesKeyLossSignalTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("key_loss", Context.MODE_PRIVATE)

    @Test
    fun keepsReportedLossesUntilAcknowledged() {
        PreferencesKeyLossSignal(prefs).run {
            assertThat(losses.value).isEmpty()
            report(KeyLoss.KEYSET)
            report(KeyLoss.DATABASE)
            assertThat(losses.value).containsExactly(KeyLoss.KEYSET, KeyLoss.DATABASE)
        }

        val restarted = PreferencesKeyLossSignal(prefs)
        assertThat(restarted.losses.value).containsExactly(KeyLoss.KEYSET, KeyLoss.DATABASE)
        restarted.acknowledge()

        assertThat(restarted.losses.value).isEmpty()
        assertThat(PreferencesKeyLossSignal(prefs).losses.value).isEmpty()
    }
}
