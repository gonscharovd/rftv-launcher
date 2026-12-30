package com.rftv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

class OtaInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = handle(context, intent, OtaInstallReceiptStore(context))

    internal fun handle(context: Context, intent: Intent, receipts: OtaInstallReceiptStore) {
        if (!intent.hasExtra(PackageInstaller.EXTRA_STATUS)) return
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val action = intent.action
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (!receipts.transition(id, action, OtaInstallState.CONFIRMATION)) return
                try {
                    @Suppress("DEPRECATION")
                    val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        ?: throw IllegalStateException("Нет системного окна подтверждения")
                    confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmation)
                } catch (_: Exception) {
                    receipts.transition(id, action, OtaInstallState.CONFIRMATION_UNAVAILABLE)
                    Toast.makeText(context, "Не удалось открыть системное подтверждение установки", Toast.LENGTH_LONG).show()
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (receipts.transition(id, action, OtaInstallState.SUCCEEDED)) {
                    Toast.makeText(context, "Системный установщик завершил обновление", Toast.LENGTH_LONG).show()
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                if (receipts.transition(id, action, OtaInstallState.ABORTED)) {
                    Toast.makeText(context, "Установка обновления прервана", Toast.LENGTH_LONG).show()
                }
            }
            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> {
                if (receipts.transition(id, action, OtaInstallState.FAILED)) {
                    Toast.makeText(context, "Не удалось установить обновление", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
