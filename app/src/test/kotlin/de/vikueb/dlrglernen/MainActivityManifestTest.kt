package de.vikueb.dlrglernen

import android.content.ComponentName
import android.view.WindowManager
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MainActivityManifestTest {
    @Test
    fun theKeyboardResizesTheWindowSoTheChatInputStaysVisible() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertThat(info.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
            .isEqualTo(ADJUST_RESIZE)
    }

    @Test
    fun theActivityHasNoTaskAffinitySoNoOtherAppCanHijackItsTask() {
        // taskAffinity="" (null at runtime): a malicious app declaring our package as its affinity cannot slip its
        // activities into our task (StrandHogg-style task hijacking).
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertThat(info.taskAffinity).isNull()
    }

    private companion object {
        /** `SOFT_INPUT_ADJUST_RESIZE`: deprecated in the SDK (warnings are errors) but still what `adjustResize` sets. */
        const val ADJUST_RESIZE = 0x10
    }
}
