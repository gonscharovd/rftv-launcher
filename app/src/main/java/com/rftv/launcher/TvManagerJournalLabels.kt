package com.rftv.launcher

internal object TvManagerJournalLabels {
    fun action(code: String): String = when (code) {
        "SNAPSHOT_SAVED", "ENABLE_BEFORE" -> "Исходное состояние сохранено"
        "DISABLED" -> "Отключено"
        "ENABLED" -> "Включено"
        "RESTORED" -> "Восстановлено"
        "ENABLE_ROLLED_BACK", "ROLLBACK_RESTORED" -> "Изменение отменено"
        "DISABLE_FAILED" -> "Отключение не подтверждено"
        "RESTORE_FAILED", "ROLLBACK_FAILED" -> "Восстановление не подтверждено"
        else -> "Операция"
    }

    fun state(code: Int?): String = when (code) {
        0 -> "По умолчанию"
        1 -> "Включено"
        2 -> "Отключено"
        3 -> "Отключено для пользователя"
        4 -> "Отключено до первого запуска"
        null -> "—"
        else -> "Неизвестно"
    }
}
