package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class HomeAssignmentPolicyTest {
    private class Fake : HomeAssignmentPolicy.Backend {
        var owner: String? = "stock"; var record: String? = null; var writes = 0
        var changed: String? = "own"; var report = true; var persist = true
        override fun current() = owner
        override fun eligible(component: String) = component in setOf("stock", "own")
        override fun previous() = record
        override fun savePrevious(component: String): Boolean { if (!persist) return false; record = component; return true }
        override fun clearPrevious(): Boolean { record = null; return true }
        override fun set(expected: String, target: String): Boolean { assertEquals(expected, owner); assertNotNull(record); writes++; owner = changed; return report }
    }

    @Test fun trueReadbackNotCommandOutputAndExactRestore() {
        val f = Fake().apply { report = false }
        assertEquals(HomeAssignmentPolicy.Outcome.APPLIED, HomeAssignmentPolicy.assign(f, "stock", "own"))
        assertEquals("stock", f.record)
        f.changed = "stock"
        assertEquals(HomeAssignmentPolicy.Outcome.RESTORED, HomeAssignmentPolicy.restore(f, "stock", "own"))
        assertNull(f.record)
        assertEquals(2, f.writes)
    }

    @Test fun refusalIsNotSuccessAndNoOtherLauncherDisabled() {
        val f = Fake().apply { changed = "stock" }
        assertEquals(HomeAssignmentPolicy.Outcome.UNCHANGED, HomeAssignmentPolicy.assign(f, "stock", "own"))
        assertNull(f.record)
        assertEquals(1, f.writes)
    }

    @Test fun ambiguousReadbackPreservesRecordAndExternalChangeNotOverwritten() {
        val f = Fake().apply { changed = null }
        assertEquals(HomeAssignmentPolicy.Outcome.UNVERIFIED, HomeAssignmentPolicy.assign(f, "stock", "own"))
        assertEquals("stock", f.record)
        f.owner = "other"
        assertEquals(HomeAssignmentPolicy.Outcome.EXTERNAL_CHANGE, HomeAssignmentPolicy.restore(f, "stock", "own"))
        assertEquals(1, f.writes)
        assertEquals("stock", f.record)
    }

    @Test fun noWritesWithoutExactPriorAndDurableRollback() {
        val f = Fake().apply { persist = false }
        assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.assign(f, "stock", "own"))
        assertEquals(HomeAssignmentPolicy.Outcome.EXTERNAL_CHANGE, HomeAssignmentPolicy.assign(f, "other", "own"))
        f.owner = "own"
        assertEquals(HomeAssignmentPolicy.Outcome.ALREADY_SELECTED, HomeAssignmentPolicy.assign(f, "own", "own"))
        assertEquals(0, f.writes)
    }

    // Models the Android 11 ROLE_HOME setter: it changes the package, not the class.
    private class PackageRoleBackend : HomeAssignmentPolicy.Backend {
        val stock = "stock/Main"
        val own = "rftv/Main"
        val candidates = mutableSetOf(stock, own)
        var owner: String? = stock
        var record: String? = null
        var writes = 0
        var introduceAmbiguityAfterWrite = false
        override fun current() = owner
        override fun eligible(component: String) =
            candidates.filter { it.substringBefore('/') == component.substringBefore('/') } == listOf(component)
        override fun previous() = record
        override fun savePrevious(component: String): Boolean { record = component; return true }
        override fun clearPrevious(): Boolean { record = null; return true }
        override fun set(expected: String, target: String): Boolean {
            assertEquals(expected, owner)
            writes++
            owner = candidates.lastOrNull { it.substringBefore('/') == target.substringBefore('/') }
            if (introduceAmbiguityAfterWrite) candidates.add("stock/Another")
            return true
        }
    }

    @Test fun packageRoleWithMultipleHomeActivitiesCannotBeAssignedOrRestored() {
        for (extra in listOf("stock/Another", "rftv/Another")) {
            val f = PackageRoleBackend().apply { candidates.add(extra) }
            assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.assign(f, f.stock, f.own))
            assertNull(f.record)
            assertEquals(0, f.writes)
            f.record = f.stock
            f.owner = f.own
            assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.restore(f, f.stock, f.own))
            assertEquals(f.stock, f.record)
            assertEquals(0, f.writes)
        }
    }

    @Test fun packageRoleReadbackRetainsRecordIfPriorPackageBecomesAmbiguous() {
        val f = PackageRoleBackend().apply { introduceAmbiguityAfterWrite = true }
        assertEquals(HomeAssignmentPolicy.Outcome.UNVERIFIED, HomeAssignmentPolicy.assign(f, f.stock, f.own))
        assertEquals(f.own, f.owner)
        assertEquals(f.stock, f.record)
        assertEquals(1, f.writes)
        assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.restore(f, f.stock, f.own))
        assertEquals(1, f.writes)
    }

    @Test fun returnWithoutJournalUsesExactStockAndChecksReadback() {
        val f = PackageRoleBackend().apply { owner = own }
        assertEquals(HomeAssignmentPolicy.Outcome.RESTORED, HomeAssignmentPolicy.returnWithoutRecord(f, f.stock, f.own))
        assertEquals(f.stock, f.owner)
        assertNull(f.record)
        assertEquals(1, f.writes)
        assertEquals(HomeAssignmentPolicy.Outcome.RESTORED, HomeAssignmentPolicy.returnWithoutRecord(f, f.stock, f.own))
        assertEquals(1, f.writes)
    }

    @Test fun returnWithoutJournalNeverOverridesAnotherHomeOrAmbiguousPackage() {
        val f = PackageRoleBackend().apply { owner = "third/Main" }
        assertEquals(HomeAssignmentPolicy.Outcome.EXTERNAL_CHANGE, HomeAssignmentPolicy.returnWithoutRecord(f, f.stock, f.own))
        f.owner = f.own
        f.candidates.add("stock/Other")
        assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.returnWithoutRecord(f, f.stock, f.own))
        f.candidates.remove("stock/Other")
        f.record = f.stock
        assertEquals(HomeAssignmentPolicy.Outcome.BLOCKED, HomeAssignmentPolicy.returnWithoutRecord(f, f.stock, f.own))
        assertEquals(0, f.writes)
    }

}
