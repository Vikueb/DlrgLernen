package de.vikueb.dlrglernen.ui.navigation

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import org.junit.Test

class RoutesTest {
    @Test
    fun practiceCardsTravelAsTextAndInvalidIdsAreDropped() {
        val route = PracticeRoute("san-a", listOf(CardId("k01.001"), CardId("k02-3")))
        assertThat(route.cardIds).isEqualTo("k01.001,k02-3")
        assertThat(route.cards).containsExactly(CardId("k01.001"), CardId("k02-3")).inOrder()

        assertThat(PracticeRoute("san-a").cards).isEmpty()
        assertThat(PracticeRoute("san-a", cardIds = "a,../b,,c").cards).containsExactly(CardId("a"), CardId("c")).inOrder()
    }
}
