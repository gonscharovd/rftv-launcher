package com.rftv.launcher

import android.app.Activity
import android.app.AlertDialog

/** Read-only preview; the caller owns the revalidation gate and any actual package changes. */
internal object TvRecoveryDialog {
    fun show(
        activity: Activity,
        dark: Boolean,
        technicalUi: Boolean,
        ownedOnly: Boolean,
        candidate: TvManagerPackageController.EnablePlan?,
        onConfirm: (TvManagerPackageController.EnablePlan) -> Unit,
        onDetails: () -> Unit,
        onDismiss: () -> Unit
    ): AlertDialog {
        val plan = candidate?.takeIf {
            it.ownedOnly == ownedOnly && (!ownedOnly || it.ready.values.all { target -> target.operationId != null })
        }
        var confirmInvoked = false
        val dialog = RftvDialogThemePolicy.builder(activity, dark)
            .setTitle(if (technicalUi) {
                if (ownedOnly) "Отменить очистку RFTV" else "Включить все отключённые пакеты"
            } else {
                if (ownedOnly) "Отменить изменения RFTV?" else "Включить отключённые приложения?"
            })
        if (plan == null) {
            dialog.setMessage("Не удалось проверить список приложений. Ничего не изменено.").setPositiveButton("Закрыть", null)
        } else {
            dialog.setMessage(if (technicalUi) {
                "Можно включить: ${plan.ready.size}\n" +
                "Вернуть состояние до RFTV: ${plan.ready.values.count { it.operationId != null }}\n" +
                (if (ownedOnly) "Другие отключённые пакеты не изменятся.\n"
                else "Включить ранее отключённые: ${plan.ready.values.count { it.operationId == null }}\n") +
                "Заблокировано: ${plan.blocked.values.sum()}\n" +
                plan.blocked.entries.joinToString("") { (reason, count) -> "$reason: $count\n" } +
                "Состояние не прочитано: ${plan.unreadable}\n\n" +
                "Для пакетов, отключённых через RFTV, вернётся подтверждённое исходное состояние. " +
                "Красный переключатель в ручной очистке останется заблокирован."
            } else {
                TvManagerPresentation.recoveryPreviewText(ownedOnly,
                    plan.ready.values.count { it.operationId != null },
                    plan.ready.values.count { it.operationId == null },
                    plan.blocked.values.sum() + plan.unreadable)
            })
            if (plan.ready.isEmpty()) dialog.setPositiveButton("Закрыть", null)
            else dialog.setNegativeButton("Отмена", null).setPositiveButton(if (ownedOnly) "Восстановить" else "Включить") { _, _ ->
                if (!confirmInvoked) {
                    confirmInvoked = true
                    onConfirm(plan)
                }
            }
        }
        if (technicalUi || plan == null || plan.blocked.isNotEmpty() || plan.unreadable > 0) {
            dialog.setNeutralButton(if (technicalUi) "Журнал" else "Подробности") { _, _ ->
                onDetails()
            }
        }
        val shown = dialog.create()
        shown.setOnDismissListener {
            onDismiss()
        }
        shown.show()
        // A remote OK immediately after the read-only preview must never
        // accept the broader recovery just because the dialog acquired focus.
        if (plan != null && plan.ready.isNotEmpty()) {
            shown.getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus()
        }
        return shown
    }
}
