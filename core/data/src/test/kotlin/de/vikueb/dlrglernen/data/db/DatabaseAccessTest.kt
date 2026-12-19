package de.vikueb.dlrglernen.data.db

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.inMemoryDatabase
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
class DatabaseAccessTest {
    private val db = inMemoryDatabase()
    private val openedOn = mutableListOf<String>()
    private val io = Executors.newSingleThreadExecutor { Thread(it, "io") }.asCoroutineDispatcher()
    private val access =
        DatabaseAccess({
            openedOn += // Coroutine debug mode appends " @coroutine#n" to thread names.
                Thread.currentThread().name.substringBefore(" @")
            db
        }, io)

    @Test
    fun opensTheDatabaseOnlyOnTheIoDispatcher() =
        runTest {
            access.read { }
            access.transaction { }
            access.observe { flowOf(1) }.first()

            assertThat(openedOn).containsExactly("io", "io", "io")
            io.close()
            db.close()
        }
}
