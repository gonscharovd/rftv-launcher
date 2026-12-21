package com.rftv.launcher.tvmanager

import com.rftv.launcher.FocusBounds
import com.rftv.launcher.RftvDesignSystem
import com.rftv.launcher.SettingsFocusDirection
import com.rftv.launcher.SettingsFocusNavigationPolicy

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * TV Manager's three-mode entry surface. Package inventory and mutations stay in
 * MainActivity's existing background executor/controller until their workflows
 * are moved behind this view boundary.
 */
internal class TvManagerScreen(
    private val context: android.content.Context,
    private val darkTheme: Boolean,
    private val deviceTitle: String,
    private val deviceSummary: String,
    private val connectionStatus: String,
    private val storeIntegrityVerified: Boolean,
    private val onConnect: () -> Unit,
    private val onAutomatic: () -> Unit,
    private val onManual: () -> Unit,
    private val onDisabled: () -> Unit,
    private val onBack: () -> Unit
) {
    fun build(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }
        root.addView(text(
            "ЦЕНТР УПРАВЛЕНИЯ ТВ",
            18f,
            RftvDesignSystem.primaryText(darkTheme),
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ), LinearLayout.LayoutParams(-1, dp(34)))
        root.addView(text(
            "$deviceTitle\n$deviceSummary",
            13f,
            RftvDesignSystem.secondaryText(darkTheme),
            Typeface.create("sans-serif", Typeface.NORMAL)
        ), LinearLayout.LayoutParams(-1, dp(54)))

        root.addView(info(
            if (storeIntegrityVerified) "Журнал и snapshots проверены"
            else "Операции заблокированы: журнал недоступен",
            if (storeIntegrityVerified) 0xFF55B982.toInt()
            else RftvDesignSystem.ColorTokens.RISK_CRITICAL
        ), LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(8) })

        val tiles = mutableListOf<View>()
        fun addTile(title: String, description: String, action: () -> Unit) {
            val tile = tile(title, description, action)
            tiles += tile
            root.addView(tile, LinearLayout.LayoutParams(-1, dp(78)).apply {
                bottomMargin = dp(8)
            })
        }
        addTile(
            "Автоочистка",
            "Только зелёные пакеты, подтверждённые для точной модели и прошивки",
            onAutomatic
        )
        addTile(
            "Ручное отключение",
            "Полный список пакетов со светофором, поиском и предупреждениями",
            onManual
        )
        addTile(
            "Отключённые пакеты",
            "Восстановление только изменений, сохранённых RFTV",
            onDisabled
        )

        root.addView(text(
            connectionStatus,
            12f,
            RftvDesignSystem.secondaryText(darkTheme),
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ), LinearLayout.LayoutParams(-1, dp(42)))
        addTile(
            "Подключить локальный ADB",
            "Android 11+: сопряжение по Wi‑Fi · Android 7–10: проверка 127.0.0.1:5555",
            onConnect
        )
        val back = tile("Назад", "Вернуться в настройки", onBack)
        root.addView(back, LinearLayout.LayoutParams(-1, dp(54)).apply {
            topMargin = dp(4)
        })
        root.post { tiles.firstOrNull()?.requestFocus() }
        return root
    }

    private fun tile(title: String, description: String, action: () -> Unit): View {
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            background = RftvDesignSystem.interactiveSurface(
                context, false, RftvDesignSystem.Radius.CONTROL, darkTheme
            )
            addView(text(title, 15f, RftvDesignSystem.primaryText(darkTheme),
                Typeface.create("sans-serif-medium", Typeface.NORMAL)))
            addView(text(description, 11f, RftvDesignSystem.secondaryText(darkTheme),
                Typeface.create("sans-serif", Typeface.NORMAL)))
            setOnFocusChangeListener { target, focused ->
                target.background = RftvDesignSystem.interactiveSurface(
                    context, focused, RftvDesignSystem.Radius.CONTROL, darkTheme
                )
            }
            setOnClickListener { action() }
        }
        view.setOnKeyListener { current, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val direction = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> SettingsFocusDirection.UP
                KeyEvent.KEYCODE_DPAD_DOWN -> SettingsFocusDirection.DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> SettingsFocusDirection.LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> SettingsFocusDirection.RIGHT
                else -> return@setOnKeyListener false
            }
            val candidates = (current.parent as? android.view.ViewGroup)?.let { parent ->
                (0 until parent.childCount).mapNotNull { parent.getChildAt(it) }
                    .filter { it.isFocusable }
            } ?: return@setOnKeyListener false
            val locations = candidates.map { candidate ->
                val xy = IntArray(2)
                candidate.getLocationOnScreen(xy)
                FocusBounds(xy[0], xy[1], xy[0] + candidate.width, xy[1] + candidate.height)
            }
            val currentIndex = candidates.indexOf(current)
            val next = SettingsFocusNavigationPolicy.nearestIndex(currentIndex, locations, direction)
            if (next != null) candidates[next].requestFocus() else false
        }
        return view
    }

    private fun info(value: String, color: Int): View = TextView(context).apply {
        text = value
        textSize = sp(12f)
        setTextColor(color)
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(dp(14), 0, dp(14), 0)
        background = RftvDesignSystem.surface(context, Color.argb(42, 255, 255, 255),
            RftvDesignSystem.Radius.CONTROL)
    }

    private fun text(value: String, size: Float, color: Int, typeface: Typeface): TextView =
        TextView(context).apply {
            text = value
            textSize = sp(size)
            setTextColor(color)
            this.typeface = typeface
            maxLines = 2
            includeFontPadding = false
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

    private fun dp(value: Int) = RftvDesignSystem.px(context, value)
    private fun sp(value: Float) = RftvDesignSystem.sp(context, value)
}
