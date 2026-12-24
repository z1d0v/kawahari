package io.github.z1d0v.kawahari.dash.link

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KawasakiDeviceMatcherTest {

    @Test
    fun matchesKnownKawasakiAndMySpinDashNames() {
        assertTrue(KawasakiDeviceMatcher.isKawasakiDashName("KAWASAKI_H2SX"))
        assertTrue(KawasakiDeviceMatcher.isKawasakiDashName("Ninja H2 SX SE"))
        assertTrue(KawasakiDeviceMatcher.isKawasakiDashName("ICC_2024"))
        assertTrue(KawasakiDeviceMatcher.isKawasakiDashName("Bosch mySPIN"))
        assertTrue(KawasakiDeviceMatcher.isKawasakiDashName("SPIN_DASH"))
    }

    @Test
    fun rejectsUnrelatedBluetoothAccessories() {
        assertFalse(KawasakiDeviceMatcher.isKawasakiDashName(null))
        assertFalse(KawasakiDeviceMatcher.isKawasakiDashName("   "))
        assertFalse(KawasakiDeviceMatcher.isKawasakiDashName("Cardo Packtalk Edge"))
        assertFalse(KawasakiDeviceMatcher.isKawasakiDashName("Sena 50S"))
        assertFalse(KawasakiDeviceMatcher.isKawasakiDashName("Sony WH-1000XM5"))
    }
}
