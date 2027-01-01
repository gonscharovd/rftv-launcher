package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.os.Build

/** Internal app-private rollback record, independent of cleanup journal. */
internal class HomeAssignmentController(context: Context, private val bridge: LocalAdbShellBridge) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("rftv_home_assignment", Context.MODE_PRIVATE)
    val own = ComponentName(app, MainActivity::class.java).flattenToString()
    fun previous(): String? = prefs.getString("previous", null)
    fun sameFirmware() = prefs.getString("firmware", "") == Build.FINGERPRINT
    fun current(): String? = bridge.readHomeOwner()
    fun label(value: String): String = runCatching {
        val component = requireNotNull(ComponentName.unflattenFromString(value))
        val info = app.packageManager.getActivityInfo(component, 0)
        info.loadLabel(app.packageManager).toString().ifBlank { component.packageName }
    }.getOrElse { value }

    private val backend = object : HomeAssignmentPolicy.Backend {
        override fun current() = bridge.readHomeOwner()
        override fun eligible(component: String) = bridge.isHomeCandidate(component)
        override fun previous() = this@HomeAssignmentController.previous()
        override fun savePrevious(component: String) =
            prefs.edit().putString("previous", component).putString("firmware", Build.FINGERPRINT).commit()
        override fun clearPrevious() = prefs.edit().remove("previous").remove("firmware").commit()
        override fun set(expected: String, target: String) = bridge.setVerifiedHome(expected, target)
    }

    fun assign(expected: String): HomeAssignmentPolicy.Outcome =
        HomeAssignmentPolicy.assign(backend, expected, own)
    fun restore(expected: String): HomeAssignmentPolicy.Outcome =
        if (!sameFirmware()) HomeAssignmentPolicy.Outcome.BLOCKED
        else HomeAssignmentPolicy.restore(backend, expected, own)
    fun returnToStock(expected: String): HomeAssignmentPolicy.Outcome {
        val candidate = ComponentName.unflattenFromString(expected) ?: return HomeAssignmentPolicy.Outcome.BLOCKED
        if (HomeCompatibility.stockCandidates(app).none { it.component == candidate }) return HomeAssignmentPolicy.Outcome.BLOCKED
        val previous = previous()
        return if (previous != null) {
            if (previous != expected || !sameFirmware()) HomeAssignmentPolicy.Outcome.BLOCKED
            else restore(expected)
        } else HomeAssignmentPolicy.returnWithoutRecord(backend, expected, own)
    }

    /** Retire only our own stale HOME rollback record after a verified stock return. */
    fun reconcileStockReturn(expected: ComponentName): Boolean =
        if (HomeCompatibility.resolvedStockHome(app)?.component == expected)
            backend.clearPrevious() else false

}
