package com.rftv.launcher

/** Wording only. Classifier and controller remain the authority for operations. */
internal object TvManagerPresentation {
    fun automaticStatus(scanFailed: Boolean, exactProfile: Boolean, access: Boolean, count: Int): String = when {
        scanFailed -> "Проверка недоступна. Только просмотр."
        !exactProfile -> "Нет проверенного списка для этой прошивки"
        !access -> "Список найден. Для проверки нужен доступ."
        count == 0 -> "Нет приложений, которые сейчас можно отключить"
        else -> "Можно отключить приложений: $count"
    }

    fun rowStatus(status: PackageTrafficLightPolicy.Status, protected: Boolean, variant: Boolean,
                  access: Boolean, editable: Boolean, storeBlocked: Boolean, disabled: Boolean): String = when {
        protected -> "Защита системы"
        status == PackageTrafficLightPolicy.Status.RED -> "Изменение заблокировано · i"
        storeBlocked -> "Журнал недоступен · i"
        !access -> "Нужен доступ"
        !editable -> "Изменение заблокировано · i"
        disabled -> "Можно включить"
        status == PackageTrafficLightPolicy.Status.GREEN -> "Проверен для этой прошивки"
        variant -> "Эта прошивка · с предупреждением"
        else -> "Похожие ТВ · с предупреждением"
    }

    fun evidenceCaution(variant: Boolean): String =
        if (variant) "Есть отчёт владельца для этой прошивки. Автоматическое отключение не подтверждено. Связанные функции могут перестать работать."
        else "На этой прошивке результат неизвестен. Связанные функции могут перестать работать."

    fun yellowWarning(variant: Boolean): String =
        (if (variant) "Есть отчёт владельца об отключении на этой прошивке, но это не гарантия безопасности."
        else "Отключение проверяли на других ТВ, но не на этой прошивке.") +
            " Приложение и связанные функции могут перестать работать.\n\nRFTV сохранит исходное состояние. Подробнее о проверках — в кнопке i."
}
