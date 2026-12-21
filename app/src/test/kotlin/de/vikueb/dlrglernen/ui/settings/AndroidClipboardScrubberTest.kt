package de.vikueb.dlrglernen.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AndroidClipboardScrubberTest {
    private val context = RuntimeEnvironment.getApplication()
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    private val scrubber = AndroidClipboardScrubber(context)
    private val secret = "sk-ant-test-000"

    private fun copy(text: String) = clipboard.setPrimaryClip(ClipData.newPlainText("copied", text))

    private fun clipText() =
        clipboard.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.text
            ?.toString()

    @Test
    fun theCopiedSecretIsCleared() {
        copy(" $secret\n")
        assertThat(scrubber.clearIfHolds(secret)).isTrue()
        assertThat(clipText().orEmpty()).isEmpty()
    }

    @Test
    @Config(sdk = [27])
    fun beforeAndroid9TheSecretIsOverwrittenWithAnEmptyClip() {
        copy(secret)
        assertThat(scrubber.clearIfHolds(secret)).isTrue()
        assertThat(clipText().orEmpty()).isEmpty()
    }

    @Test
    fun otherClipboardContentIsLeftAlone() {
        listOf("Einkaufsliste", "$secret-and-more", "sk-ant-test-001").forEach {
            copy(it)
            assertThat(scrubber.clearIfHolds(secret)).isFalse()
            assertThat(clipText()).isEqualTo(it)
        }
    }

    @Test
    fun anEmptyClipboardIsNothingToClear() {
        assertThat(scrubber.clearIfHolds(secret)).isFalse()
    }
}
