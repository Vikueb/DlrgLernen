package de.vikueb.dlrglernen.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.FakeEncryptor
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.security.PreferencesKeyLossSignal
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.KeyStoreException
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
class DatabasePassphraseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val keyFile get() = File(folder.root, "db.key")
    private val databaseFile get() = File(folder.root, "dlrg.db")
    private val keyLoss =
        PreferencesKeyLossSignal(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("loss", Context.MODE_PRIVATE))
    private var deletes = 0
    private var deleteSucceeds = true

    private val jobFolder get() = File(folder.root, "generation")

    private fun obtain(encryptor: FakeEncryptor = FakeEncryptor()) =
        DatabasePassphrase(keyFile, databaseFile, encryptor, keyLoss, belonging = listOf(jobFolder)) {
            deletes++
            databaseFile.delete() && deleteSucceeds
        }.obtain()

    private fun createDatabase() = databaseFile.writeText("encrypted pages")

    @Test
    fun createsARandomRawKeySilentlyOnFirstStart() {
        val key = obtain().decodeToString()

        assertThat(key).matches("x'[0-9a-f]{64}'")
        assertThat(deletes).isEqualTo(0)
        assertThat(keyLoss.losses.value).isEmpty()
        keyFile.delete()
        assertThat(obtain().decodeToString()).isNotEqualTo(key)
    }

    @Test
    fun returnsTheSameKeyLater() {
        val first = obtain()
        createDatabase()

        assertThat(obtain()).isEqualTo(first)
        assertThat(deletes).isEqualTo(0)
    }

    @Test
    fun storesOnlyCiphertext() {
        val rawKey = obtain().decodeToString().removeSurrounding("x'", "'").hexToByteArray()

        assertThat(Collections.indexOfSubList(keyFile.readBytes().toList(), rawKey.toList())).isEqualTo(-1)
    }

    @Test
    fun resetsTheDatabaseAndSignalsWhenTheKeyFileCannotBeDecrypted() {
        val first = obtain()
        createDatabase()

        val second = obtain(FakeEncryptor(key = 2))

        assertThat(second).isNotEqualTo(first)
        assertThat(databaseFile.exists()).isFalse()
        assertThat(keyLoss.losses.value).containsExactly(KeyLoss.DATABASE)
        assertThat(obtain(FakeEncryptor(key = 2))).isEqualTo(second)
    }

    @Test
    fun resetsTheDatabaseAndSignalsWhenTheKeyFileIsMissing() {
        createDatabase()

        obtain()

        assertThat(deletes).isEqualTo(1)
        assertThat(keyLoss.losses.value).containsExactly(KeyLoss.DATABASE)
    }

    @Test
    fun failsIfTheLostDatabaseCannotBeDeleted() {
        createDatabase()
        deleteSucceeds = false

        assertThat(runCatching { obtain() }.isFailure).isTrue()
        assertThat(keyFile.exists()).isFalse()
    }

    @Test
    fun keepsKeyAndDatabaseOnOtherErrors() {
        val first = obtain()
        createDatabase()
        val unavailable = FakeEncryptor().apply { failure = KeyStoreException("busy") }

        assertThat(runCatching { obtain(unavailable) }.exceptionOrNull()).isInstanceOf(KeyStoreException::class.java)
        assertThat(databaseFile.exists()).isTrue()
        assertThat(keyLoss.losses.value).isEmpty()
        assertThat(obtain()).isEqualTo(first)
    }

    @Test
    fun aLostDatabaseTakesTheDataBelongingToItAlong() {
        obtain()
        createDatabase()
        File(jobFolder, "document.bin").apply { parentFile?.mkdirs() }.writeText("encrypted document")
        obtain()
        assertThat(jobFolder.exists()).isTrue()

        obtain(FakeEncryptor(key = 2))

        assertThat(jobFolder.exists()).isFalse()
    }
}
