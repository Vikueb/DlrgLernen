package de.vikueb.dlrglernen.data.ondevice

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import org.junit.Test

class DeviceFitTest {
    private val twelveGb = 11L shl 30

    @Test
    fun sixtyFourBitDevicesRunTheRuntime() {
        assertThat(deviceModel(twelveGb, listOf("arm64-v8a", "armeabi-v7a"))).isEqualTo(OnDeviceModel.E4B)
        assertThat(deviceModel(twelveGb, listOf("x86_64", "x86"))).isEqualTo(OnDeviceModel.E4B)
    }

    @Test
    fun thirtyTwoBitDevicesDoNot() {
        assertThat(deviceModel(twelveGb, listOf("armeabi-v7a"))).isNull()
    }
}
