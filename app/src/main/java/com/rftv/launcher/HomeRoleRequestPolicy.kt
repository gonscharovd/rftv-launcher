package com.rftv.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build

/** Explicit, optional system consent on Android 10+. No HOME role is changed here. */
internal object HomeRoleRequestPolicy {
    fun requestIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            val roles = context.getSystemService(RoleManager::class.java) ?: return null
            val role = RoleManager.ROLE_HOME
            if (!roles.isRoleAvailable(role) || roles.isRoleHeld(role)) return null
            roles.createRequestRoleIntent(role)
        }.getOrNull()
    }
}
