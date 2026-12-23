package com.rftv.launcher

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TvManagerCorruptStoreTest {
    @Test
    fun wrongPreferenceTypeFailsClosedInsteadOfCrashingManagerWorker() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("rftv_tv_manager_operations", Context.MODE_PRIVATE)
        val key = "active_snapshots"
        val original = preferences.all[key]
        try {
            check(preferences.edit().putInt(key, 123).commit())
            val store = TvManagerOperationStore(context)
            assertEquals(TvManagerOperationStore.IntegrityStatus.INVALID, store.integrityStatus())
            assertFalse(store.integrityVerified())
        } finally {
            val edit = preferences.edit()
            when (original) {
                null -> edit.remove(key)
                is String -> edit.putString(key, original)
                is Int -> edit.putInt(key, original)
                is Long -> edit.putLong(key, original)
                is Boolean -> edit.putBoolean(key, original)
                is Float -> edit.putFloat(key, original)
                is Set<*> -> edit.putStringSet(key, original.filterIsInstance<String>().toSet())
            }
            check(edit.commit())
        }
    }
}
