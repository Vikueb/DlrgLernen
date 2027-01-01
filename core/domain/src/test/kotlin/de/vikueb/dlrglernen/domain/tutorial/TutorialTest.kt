package de.vikueb.dlrglernen.domain.tutorial

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TutorialTest {
    @Test
    fun anUnknownStoredStatusIsNone() {
        TutorialStatus.entries.forEach { assertThat(TutorialStatus.fromStored(it.name)).isEqualTo(it) }
        assertThat(TutorialStatus.fromStored(null)).isNull()
        assertThat(TutorialStatus.fromStored("LATER")).isNull()
    }
}
