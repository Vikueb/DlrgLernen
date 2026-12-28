package de.vikueb.dlrglernen.lab

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MeasurementTest {
    private val metrics =
        RunMetrics(
            engine = "Gemma GPU",
            question = 2,
            loadSeconds = 7.25,
            firstTokenSeconds = 0.8,
            prefillTokens = 312,
            prefillPerSecond = 401.5,
            decodeTokens = 180,
            decodePerSecond = 12.34,
            peakMemoryMb = 1450,
            batteryCelsius = 31.5,
        )

    @Test
    fun `a csv row has one value per header column`() {
        assertThat(metrics.toCsvRow().split(",")).hasSize(CSV_HEADER.split(",").size)
    }

    @Test
    fun `a csv row rounds the rates to one decimal`() {
        assertThat(metrics.toCsvRow()).isEqualTo("Gemma GPU,2,7.3,0.8,312,401.5,180,12.3,1450,31.5")
    }

    @Test
    fun `the peak memory is read from VmHWM in megabytes`() {
        val status = "Name:\tllmlab\nVmPeak:\t 9000000 kB\nVmHWM:\t 1536000 kB\nVmRSS:\t 1200000 kB\n"

        assertThat(peakResidentMb(status)).isEqualTo(1500)
    }

    @Test
    fun `the peak memory is unknown without VmHWM`() {
        assertThat(peakResidentMb("Name:\tllmlab\n")).isNull()
    }

    @Test
    fun `every Gemini Nano status has a label`() {
        assertThat((0..3).map(::nanoStatusLabel))
            .containsExactly("nicht verfügbar", "herunterladbar", "wird geladen", "verfügbar")
            .inOrder()
    }

    @Test
    fun `an unknown Gemini Nano status shows its number`() {
        assertThat(nanoStatusLabel(7)).isEqualTo("unbekannt (7)")
    }
}
