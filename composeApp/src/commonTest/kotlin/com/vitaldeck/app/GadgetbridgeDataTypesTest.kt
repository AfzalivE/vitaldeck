package com.vitaldeck.app

import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import kotlin.test.Test
import kotlin.test.assertEquals

class GadgetbridgeDataTypesTest {

    @Test
    fun workoutsOnlyMatchesOfficialHexFlag() {
        assertEquals(
            "0x00000002",
            GadgetbridgeDataType.toHexBitmask(setOf(GadgetbridgeDataType.WORKOUTS))
        )
    }

    @Test
    fun combinedBitmaskMatchesGadgetbridgeRecordedDataTypes() {
        val combined = setOf(
            GadgetbridgeDataType.ACTIVITY,
            GadgetbridgeDataType.WORKOUTS,
            GadgetbridgeDataType.SPO2,
            GadgetbridgeDataType.STRESS,
            GadgetbridgeDataType.HEART_RATE,
            GadgetbridgeDataType.SLEEP_RESPIRATORY_RATE
        )
        // 0x1 | 0x2 | 0x20 | 0x40 | 0x80 | 0x200 = 0x2E3
        assertEquals("0x000002E3", GadgetbridgeDataType.toHexBitmask(combined))
    }

    @Test
    fun emptySetFallsBackToActivityFlag() {
        assertEquals("0x00000001", GadgetbridgeDataType.toHexBitmask(emptySet()))
    }
}
