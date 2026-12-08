package com.vivek.reclaim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryGuideAndSilenceTest {
    @Test
    fun brandOf_recognisesTheMainPhoneMakers() {
        assertEquals(PhoneBrand.VIVO, BatteryGuide.brandOf("vivo", "vivo"))
        assertEquals(PhoneBrand.VIVO, BatteryGuide.brandOf("vivo", "iQOO"))
        assertEquals(PhoneBrand.XIAOMI, BatteryGuide.brandOf("Xiaomi", "Redmi"))
        assertEquals(PhoneBrand.XIAOMI, BatteryGuide.brandOf("Xiaomi", "POCO"))
        assertEquals(PhoneBrand.SAMSUNG, BatteryGuide.brandOf("samsung", "samsung"))
        assertEquals(PhoneBrand.OPPO, BatteryGuide.brandOf("OPPO", "realme"))
        assertEquals(PhoneBrand.OPPO, BatteryGuide.brandOf("OnePlus", null))
        assertEquals(PhoneBrand.HUAWEI, BatteryGuide.brandOf("HUAWEI", "HONOR"))
        assertEquals(PhoneBrand.OTHER, BatteryGuide.brandOf("Google", "google"))
        assertEquals(PhoneBrand.OTHER, BatteryGuide.brandOf(null, null))
    }

    @Test
    fun everyBrandHasAGuideWithSteps() {
        PhoneBrand.entries.forEach { assertTrue(BatteryGuide.guideFor(it).steps.isNotEmpty()) }
        assertTrue(BatteryGuide.common.isNotEmpty())
    }

    @Test
    fun dndSnapshot_roundTrips() {
        val s = DndSnapshot(interruptionFilter = 1, priorityCategories = 12, callSenders = 2, messageSenders = 1, suppressedVisualEffects = 5)
        assertEquals(s, DndSnapshot.decode(s.encode()))
    }

    @Test
    fun dndSnapshot_rejectsBrokenText() {
        assertNull(DndSnapshot.decode(null))
        assertNull(DndSnapshot.decode(""))
        assertNull(DndSnapshot.decode("1|2|3"))
        assertNull(DndSnapshot.decode("a|b|c|d|e"))
    }
}
