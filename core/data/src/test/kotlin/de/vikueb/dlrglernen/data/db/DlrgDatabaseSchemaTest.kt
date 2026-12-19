package de.vikueb.dlrglernen.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DlrgDatabaseSchemaTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), DlrgDatabase::class.java)

    @Test
    fun exportedSchemaMatchesTheEntities() {
        helper.createDatabase(NAME, 1).close()

        helper.runMigrationsAndValidate(NAME, 1, true).close()
    }

    private companion object {
        const val NAME = "schema-test.db"
    }
}
