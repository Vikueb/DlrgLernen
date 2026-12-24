package de.vikueb.dlrglernen.ui.incoming

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.MainActivity
import de.vikueb.dlrglernen.ui.importing.FileTypes
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The intent filters of the manifest and [FileTypes] are one list: every offered type opens the app, no other. */
@RunWith(RobolectricTestRunner::class)
class OpenAndShareManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun opens(
        action: String,
        type: String,
    ): Boolean {
        val intent = Intent(action).setPackage(context.packageName)
        if (action == Intent.ACTION_VIEW) {
            intent.setDataAndType(Uri.parse("content://files.example/1"), type)
        } else {
            intent.setType(type).putExtra(Intent.EXTRA_STREAM, Uri.parse("content://files.example/1"))
        }
        return context.packageManager
            .queryIntentActivities(intent, 0)
            .any { it.activityInfo.name == MainActivity::class.java.name }
    }

    @Test
    fun everyOpenableTypeOpensTheAppForViewAndShare() {
        assertThat(
            FileTypes.OPENABLE,
        ).containsExactly("application/json", "application/pdf", "text/plain", "text/markdown", "text/x-markdown")
        FileTypes.OPENABLE.forEach {
            assertThat(opens(Intent.ACTION_VIEW, it)).isTrue()
            assertThat(opens(Intent.ACTION_SEND, it)).isTrue()
        }
    }

    @Test
    fun otherTypesDoNotOfferTheApp() {
        listOf("application/octet-stream", "image/png", "text/html", "application/zip").forEach {
            assertThat(opens(Intent.ACTION_VIEW, it)).isFalse()
            assertThat(opens(Intent.ACTION_SEND, it)).isFalse()
        }
        assertThat(opens(Intent.ACTION_SEND_MULTIPLE, "application/pdf")).isFalse()
    }

    @Test
    fun theMainActivityIsTheOnlyExportedComponentOfTheAppAndHasNoTaskAffinity() {
        val flags =
            PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        // androidx libraries add their own components (e.g. the profile installer); the app adds only MainActivity.
        val exported =
            (info.activities.orEmpty().toList() + info.services.orEmpty() + info.providers.orEmpty() + info.receivers.orEmpty())
                .filter { it.exported && it.name.startsWith("de.vikueb") }
                .map { it.name }
        assertThat(exported).containsExactly(MainActivity::class.java.name)
        assertThat(info.activities!!.single { it.name == MainActivity::class.java.name }.taskAffinity).isAnyOf(null, "")
    }

    @Test
    fun thePickersOfferTheSameTypes() {
        assertThat(FileTypes.DECK_FILE.toList()).containsAtLeast("application/json", "text/plain")
        assertThat(FileTypes.DOCUMENT.toList()).containsExactly("application/pdf", "text/plain", "text/markdown", "text/x-markdown")
        assertThat(
            FileTypes.OPENABLE,
        ).containsExactlyElementsIn((FileTypes.DECK_FILE + FileTypes.DOCUMENT).toSet() - "application/octet-stream")
    }
}
