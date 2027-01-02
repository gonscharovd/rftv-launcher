package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceImportPolicyTest {
    private val source = AppearanceBackupCodec.Appearance(1, 75, 4, 3,
        setOf(4, 6), setOf(1, 3), 10,
        listOf("com.missing.first", "com.present.a", "com.hidden.middle", "com.present.b"), false, 3)
    private val available = setOf("com.present.a", "com.present.b", "com.present.other")

    @Test fun filtersWithoutReorderingAndAdjustsPositionAcrossMissingApps() {
        val result = AppearanceImportPolicy.plan(source, available, true, true, Int.MAX_VALUE)
        assertEquals(listOf("com.present.a", "com.present.b"), result.dock)
        assertTrue(result.inputSupported)
        assertFalse(result.inputEnabled)
        assertEquals(1, result.inputPosition)
        assertEquals(source, result.value)
    }

    @Test fun preservesEndSentinelAndCurrentInputWhenUnsupported() {
        val atEnd = source.copy(inputShortcutPosition = Int.MAX_VALUE, inputShortcutEnabled = true)
        val supported = AppearanceImportPolicy.plan(atEnd, available, true, false, 0)
        assertTrue(supported.inputEnabled)
        assertEquals(Int.MAX_VALUE, supported.inputPosition)
        val unsupported = AppearanceImportPolicy.plan(source, available, false, true, 7)
        assertFalse(unsupported.inputSupported)
        assertTrue(unsupported.inputEnabled)
        assertEquals(7, unsupported.inputPosition)
        assertEquals(supported.dock, unsupported.dock)
    }

    @Test fun emptyImportAndNoMatchingAppsAreDistinctFromUnknownInventoryAtCaller() {
        val empty = AppearanceImportPolicy.plan(source.copy(dockPackages = emptyList()), available, true, true, 0)
        assertTrue(empty.dock.isEmpty())
        assertEquals(0, empty.inputPosition)
        val missing = AppearanceImportPolicy.plan(source, emptySet(), true, false, 0)
        assertTrue(missing.dock.isEmpty())
        assertEquals(4, missing.value.dockPackages.size)
        assertEquals(0, missing.inputPosition)
    }
}
