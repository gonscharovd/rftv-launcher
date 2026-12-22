package com.rftv.launcher.tvmanager

import com.rftv.launcher.FocusBounds
import com.rftv.launcher.RftvDesignSystem
import com.rftv.launcher.SettingsFocusDirection
import com.rftv.launcher.SettingsFocusNavigationPolicy

import android.graphics.Color
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * TV Manager home surface. It performs no package changes on entry; each of the
 * three destinations starts only the read-only scan or operation requested by the user.
 */
internal class TvManagerScreen(
    private val context: android.content.Context,
    private val darkTheme: Boolean,
    private val deviceTitle: String,
    private val connectionStatus: String,
    private val storeIntegrityVerified: Boolean,
    private val storeRestoreAvailable: Boolean,
    private val onAutomatic: () -> Unit,
    private val onManual: () -> Unit,
    private val onData: () -> Unit
) {
    fun build(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }
        root.addView(text(
            "TV MANAGER",
            18f,
            RftvDesignSystem.primaryText(darkTheme),
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ), LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(text(
            deviceTitle,
            13f,
            RftvDesignSystem.secondaryText(darkTheme),
            Typeface.create("sans-serif", Typeface.NORMAL)
        ), LinearLayout.LayoutParams(-1, dp(34)))

        root.addView(info(
            "Локальный ADB: $connectionStatus",
            if (connectionStatus.contains("подключ", true) &&
                !connectionStatus.contains("не подключ", true)) 0xFF55B982.toInt()
            else RftvDesignSystem.secondaryText(darkTheme)
        ), LinearLayout.LayoutParams(-1, dp(48)).apply {
            bottomMargin = dp(8)
        })

        val storeStatus = when {
            storeIntegrityVerified -> "Журнал и snapshots проверены"
            storeRestoreAvailable -> "Старые операции: доступно только восстановление"
            else -> "Операции заблокированы: проверка не пройдена"
        }
        val storeStatusColor = when {
            storeIntegrityVerified -> 0xFF55B982.toInt()
            storeRestoreAvailable -> RftvDesignSystem.secondaryText(darkTheme)
            else -> RftvDesignSystem.ColorTokens.RISK_CRITICAL
        }
        root.addView(info(storeStatus, storeStatusColor), LinearLayout.LayoutParams(-1, dp(44)).apply {
            bottomMargin = dp(12)
        })

        val tiles = mutableListOf<View>()
        fun addTile(title: String, description: String, action: () -> Unit) {
            val tile = tile(title, description, action)
            tiles += tile
            root.addView(tile, LinearLayout.LayoutParams(-1, dp(78)).apply {
                bottomMargin = dp(8)
            })
        }

        addTile(
            "Автоматическая очистка",
            "Проверить, есть ли зелёные пакеты для этой модели ТВ",
            onAutomatic
        )
        addTile(
            "Ручная очистка",
            "Полный список пакетов со светофором и статусом",
            onManual
        )
        addTile(
            "Данные по ТВ",
            "Характеристики устройства, ADB и восстановление пакетов",
            onData
        )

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
