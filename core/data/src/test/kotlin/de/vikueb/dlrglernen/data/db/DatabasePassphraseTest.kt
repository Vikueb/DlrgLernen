package de.vikueb.dlrglernen.data.db

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.FakeEncryptor
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DatabasePassphraseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "db.key")
    private var resets = 0

    private fun obtain(encryptor: FakeEncryptor = FakeEncryptor()) = DatabasePassphrase(file, encryptor).obtain { resets++ }

    @Test
    fun createsA32BytePassphraseAndResetsTheDatabaseOnFirstStart() {
        val passphrase = obtain()

        assertThat(passphrase.size).isEqualTo(32)
        assertThat(resets).isEqualTo(1)
    }

    @Test
    fun returnsTheSamePassphraseLater() {
        val first = obtain()

        assertThat(obtain()).isEqualTo(first)
        assertThat(resets).isEqualTo(1)
    }

    @Test
    fun storesOnlyCiphertext() {
        val passphrase = obtain()

        assertThat(file.readBytes()).isNotEqualTo(passphrase)
        assertThat(FakeEncryptor().decrypt(file.readBytes(), "db_passphrase".toByteArray())).isEqualTo(passphrase)
    }

    @Test
    fun replacesAnUndecryptablePassphraseAndResetsTheDatabase() {
        val first = obtain()

        val second = obtain(FakeEncryptor(key = 2))

        assertThat(second).isNotEqualTo(first)
        assertThat(resets).isEqualTo(2)
        assertThat(obtain(FakeEncryptor(key = 2))).isEqualTo(second)
    }

    @Test
    fun generatesRandomPassphrases() {
        val first = obtain()
        file.delete()

        assertThat(obtain()).isNotEqualTo(first)
    }
}
