package de.vikueb.dlrglernen.ui.incoming

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IncomingIntentTest {
    private val content = "content://files.example/document/7"

    @Test
    fun theLauncherStartCarriesNoFile() {
        assertThat(incomingFile(Intent(Intent.ACTION_MAIN))).isEqualTo(IncomingIntent.None)
        assertThat(incomingFile(null)).isEqualTo(IncomingIntent.None)
    }

    @Test
    fun openWithGivesTheDataUri() {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(content), "application/pdf")
        assertThat(incomingFile(intent)).isEqualTo(IncomingIntent.File(content))
    }

    @Test
    fun shareGivesTheStreamExtra() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, Uri.parse(content))
        assertThat(incomingFile(intent)).isEqualTo(IncomingIntent.File(content))
    }

    @Test
    fun shareWithOnlyClipDataGivesItsFirstUri() {
        val intent = Intent(Intent.ACTION_SEND).setType("application/json")
        intent.clipData = ClipData.newRawUri(null, Uri.parse(content))
        assertThat(incomingFile(intent)).isEqualTo(IncomingIntent.File(content))
    }

    @Test
    fun anythingButAContentUriIsRejected() {
        listOf(
            "file:///sdcard/deck.json",
            "file:///data/data/de.vikueb.dlrglernen/databases/dlrg.db",
            "https://example.org/a.pdf",
            "dlrg-job:resume",
        ).forEach {
            assertThat(incomingFile(Intent(Intent.ACTION_VIEW, Uri.parse(it)))).isEqualTo(IncomingIntent.Rejected)
            val shared = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse(it))
            assertThat(incomingFile(shared)).isEqualTo(IncomingIntent.Rejected)
        }
    }

    @Test
    fun aShareOrViewWithoutAFileIsRejected() {
        assertThat(incomingFile(Intent(Intent.ACTION_VIEW))).isEqualTo(IncomingIntent.Rejected)
        assertThat(incomingFile(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "Hallo"))).isEqualTo(IncomingIntent.Rejected)
        assertThat(incomingFile(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, "content://not/a/uri/extra")))
            .isEqualTo(IncomingIntent.Rejected)
        assertThat(incomingFile(Intent(Intent.ACTION_SEND_MULTIPLE))).isEqualTo(IncomingIntent.Rejected)
    }
}
