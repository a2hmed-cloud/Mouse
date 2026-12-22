package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.airfinger.data.CapabilityInspector
import com.example.airfinger.model.SupportStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AirFingerRobolectricTest {

    @Test
    fun appName_matchesAirFinger() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("AIRFINGER", context.getString(R.string.app_name))
    }

    @Test
    fun capabilityInspector_reportsThreeHonestTiers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val caps = CapabilityInspector.inspect(context)

        assertEquals(3, caps.tiers.size)
        // Tier 1: Hardware OS mouse must NEVER claim to work with normal permissions
        assertEquals(SupportStatus.RESTRICTED, caps.tiers[0].status)
        assertFalse(caps.tiers[0].normalPermissionsOk)

        // Tier 2: Accessibility touch simulation IS supported with normal user opt-in
        assertEquals(SupportStatus.SUPPORTED, caps.tiers[1].status)
        assertTrue(caps.tiers[1].normalPermissionsOk)

        // Tier 3: Bluetooth HID / privileged solutions must NOT claim local loopback under normal perms
        assertFalse(caps.tiers[2].normalPermissionsOk)
    }
}
