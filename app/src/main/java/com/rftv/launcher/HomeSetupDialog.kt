package com.rftv.launcher

import android.app.Activity

/** One user entry for native HOME choice and explicit fallback; it grants nothing itself. */
internal object HomeSetupDialog {
    const val TITLE = "Настройка кнопки «Домой»"

    fun show(activity: Activity, dark: Boolean, nativeSelected: Boolean,
             onNative: () -> Unit, onFallback: () -> Unit) {
        val status = if (nativeSelected) "Android сообщает, что RFTV уже выбран." else
            "Сначала выбери RFTV главным экраном в системном окне."
        RftvDialogThemePolicy.builder(activity, dark)
            .setTitle(TITLE)
            .setMessage("$status\n\nНажми «Домой» из другого приложения, чтобы проверить. Если ТВ снова открывает старый экран, вернись сюда и нажми «Home не работает». RFTV не отключает приложения телевизора.")
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Выбрать RFTV") { _, _ -> onNative() }
            .setNeutralButton("Home не работает") { _, _ -> onFallback() }
            .show()
    }
}
