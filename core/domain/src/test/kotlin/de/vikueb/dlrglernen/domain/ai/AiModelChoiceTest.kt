package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AiModelChoiceTest {
    @Test
    fun storedNamesAreStable() {
        assertThat(AiModelChoice.entries.map { it.name }).containsExactly("BALANCED", "THOROUGH", "FAST")
    }

    @Test
    fun parsesStoredNamesAndFallsBackToTheDefault() {
        assertThat(AiModelChoice.fromStored("FAST")).isEqualTo(AiModelChoice.FAST)
        assertThat(AiModelChoice.fromStored(null)).isEqualTo(AiModelChoice.DEFAULT)
        assertThat(AiModelChoice.fromStored("GPT")).isEqualTo(AiModelChoice.DEFAULT)
    }

    @Test
    fun defaultIsTheBalancedModel() {
        assertThat(AiModelChoice.DEFAULT).isEqualTo(AiModelChoice.BALANCED)
    }
}
