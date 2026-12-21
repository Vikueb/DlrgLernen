package de.vikueb.dlrglernen.ui.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.DeckCategory
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryLabelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun everyCategoryHasItsOwnGermanLabel() {
        val labels = DeckCategory.entries.map { context.getString(it.label) }

        assertThat(labels)
            .containsExactly("Schwimmen", "Rettungsschwimmen", "Sanitätswesen", "Einsatz", "Verwaltung", "Sonstiges")
            .inOrder()
    }
}
