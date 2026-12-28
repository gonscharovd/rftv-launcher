package com.rftv.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Shared dashboard UI for both supported screensaver entry points. */
internal class ScreensaverDashboardView(private val context: Context) {
    lateinit var root: FrameLayout
        private set
    lateinit var wallpaper: ImageView
        private set
    private lateinit var clock: TextView
    private lateinit var clockDriftTarget: View
    private var clockDriftPhase = -1
    private lateinit var calendar: LinearLayout
    private var calendarKey = ""
    private val newsVisibleLimit = 6
    private var newsItemHeightDp = 42
    private lateinit var rates: TextView
    private lateinit var ratesCaption: TextView
    private lateinit var weather: TextView
    private lateinit var newsList: LinearLayout

    init {
        buildScreen()
        updateClock()
    }

    fun updateClock() {
        val now = Date()
        val value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        if (clock.text.toString() != value) clock.text = value
        updateCalendar()
        val update = ScreensaverClockDriftPolicy.update(clockDriftPhase,
            Calendar.getInstance().get(Calendar.MINUTE)) ?: return
        clockDriftPhase = update.phase
        clockDriftTarget.animate().cancel()
        val x = dp(update.position.xDp).toFloat()
        val y = dp(update.position.yDp).toFloat()
        if (update.animate) {
            clockDriftTarget.animate().translationX(x).translationY(y)
                .setDuration(ScreensaverClockDriftPolicy.TRANSITION_MS).start()
        } else {
            // First presentation never starts an animation, even for offset (0, 0).
            clockDriftTarget.translationX = x
            clockDriftTarget.translationY = y
        }
    }

    /** Cancel before hiding the view; leave it at the intended burn-in position. */
    fun stopAnimations() {
        if (!::clockDriftTarget.isInitialized) return
        clockDriftTarget.animate().cancel()
        val position = ScreensaverClockDriftPolicy.position(clockDriftPhase)
        clockDriftTarget.translationX = dp(position.xDp).toFloat()
        clockDriftTarget.translationY = dp(position.yDp).toFloat()
        // Re-entry simply snaps to the current quarter-hour without animating.
        clockDriftPhase = -1
    }

    fun renderDashboard(data: ScreensaverDashboardRepository.Snapshot) {
        if (!::weather.isInitialized) return
        weather.setTextIfChanged(if (!RftvWeatherRepository.selectedLocation(context).isConfigured)
            "Выбери город в настройках" else data.weather.ifBlank { "Погодные данные пока недоступны" })
        rates.setTextIfChanged(data.rates.ifBlank { "Курсы ЦБ РФ пока недоступны" })
        ratesCaption.setTextIfChanged(if (data.ratesStale && data.rates.isNotBlank()) {
            "КУРСЫ ЦБ РФ · АРХИВ"
        } else {
            "КУРСЫ ЦБ РФ"
        })
        val combinedNews = ScreensaverDashboardRepository.mergeNewsFeeds(
            listOf(data.russia, data.world),
            limit = newsVisibleLimit
        )
        addNewsItems(newsList, combinedNews, "Новости пока недоступны")
    }

    private fun buildScreen() {
        val screenHeightDp = RftvDesignSystem.designScreenHeightUnits(context)
        val topCardHeightDp = if (screenHeightDp < 760) 118 else 142
        root = FrameLayout(context).apply {
            setBackground(
                GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        RftvDesignSystem.ColorTokens.SCREENSAVER_GRADIENT_START,
                        RftvDesignSystem.ColorTokens.SCREENSAVER_GRADIENT_MID,
                        RftvDesignSystem.ColorTokens.SCREENSAVER_GRADIENT_END
                    )
                )
            )
            isFocusableInTouchMode = true
        }
        wallpaper = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Размытые активные обои главного экрана"
        }
        root.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(52, 3, 8, 18), Color.argb(94, 3, 8, 18))
            )
        }, FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(48), dp(34), dp(48), dp(30))
        }
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val clockCard = glassCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
        }
        clock = TextView(context).apply {
            text = "00:00"
            textSize = sp(52f)
            gravity = Gravity.CENTER
            letterSpacing = -0.045f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(12f, 0f, 2f, Color.argb(150, 0, 0, 0))
        }
        val clockColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(2), 0)
        }
        clockColumn.addView(clock, LinearLayout.LayoutParams(-1, -1))
        clockDriftTarget = clockColumn
        calendar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, 0, 0)
        }
        clockCard.addView(clockColumn, LinearLayout.LayoutParams(0, -1, 1f))
        clockCard.addView(calendar, LinearLayout.LayoutParams(0, -1, 1f))
        topRow.addView(clockCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1.45f).apply {
            rightMargin = dp(12)
        })
        updateCalendar()

        val ratesCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        ratesCaption = cardCaption("КУРСЫ ЦБ РФ").apply {
            tag = "screensaver-rates-caption"
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        ratesCard.addView(ratesCaption)
        rates = cardValue("USD  — ₽\nEUR  — ₽").apply {
            tag = "screensaver-rates-value"
            textSize = sp(19f)
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        ratesCard.addView(rates, LinearLayout.LayoutParams(-1, 0, 1f))
        topRow.addView(ratesCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1f).apply {
            rightMargin = dp(12)
        })

        val weatherCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        weatherCard.addView(cardCaption("ПОГОДА · " + RftvWeatherRepository.shortPlace(RftvWeatherRepository.selectedLocation(context).name).uppercase(Locale("ru"))))
        weather = TextView(context).apply {
            tag = "screensaver-weather-value"
            text = if (RftvWeatherRepository.selectedLocation(context).isConfigured) "Загрузка текущих условий…"
                else "Выбери город в настройках"
            textSize = sp(15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        }
        weatherCard.addView(weather, LinearLayout.LayoutParams(-1, 0, 1f))
        topRow.addView(weatherCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1f))
        content.addView(topRow, LinearLayout.LayoutParams(-1, dp(topCardHeightDp)))

        val newsCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        newsCard.addView(sectionHeading("НОВОСТИ"))
        val newsScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        newsList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "screensaver-news-list"
        }
        newsScroll.addView(newsList)
        newsCard.addView(newsScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val newsCardHeightDp = (screenHeightDp - 34 - topCardHeightDp - 18 - 30).coerceAtLeast(220)
        // Leave room for the card's vertical padding and the NEWS heading so the last row
        // is fully visible instead of being clipped at the bottom on 720p TV layouts.
        newsItemHeightDp = ((newsCardHeightDp - 70 - newsVisibleLimit * 3) / newsVisibleLimit).coerceAtLeast(32)
        content.addView(newsCard, LinearLayout.LayoutParams(-1, dp(newsCardHeightDp)).apply {
            topMargin = dp(18)
        })
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        val percent = context.getSharedPreferences("rftv_preferences", Context.MODE_PRIVATE)
            .getInt("screensaver_brightness_percent", ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV)
        val dim = ScreensaverDisplayPolicy.dimFallbackAlpha(
            percent, android.os.Build.MANUFACTURER, android.os.Build.BRAND, android.os.Build.VERSION.SDK_INT
        )
        if (dim > 0) root.addView(View(context).apply {
            tag = "screensaver-visual-dim"
            setBackgroundColor(Color.argb(dim, 0, 0, 0))
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(-1, -1))
    }

    private fun glassCard(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = RftvDesignSystem.surface(
            context,
            Color.argb(72, 226, 239, 255),
            28
        )
        setPadding(dp(22), dp(16), dp(22), dp(16))
        elevation = dp(12).toFloat()
    }

    private fun cardCaption(value: String) = TextView(context).apply {
        text = value
        textSize = sp(11f)
        letterSpacing = 0.15f
        setTextColor(Color.argb(190, 255, 255, 255))
    }

    private fun cardValue(value: String) = TextView(context).apply {
        text = value
        textSize = sp(22f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, 0)
    }

    private fun sectionHeading(value: String) = TextView(context).apply {
        text = value
        textSize = sp(20f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.08f
        setTextColor(Color.WHITE)
        setPadding(dp(4), dp(2), dp(4), dp(12))
    }

    private fun TextView.setTextIfChanged(value: String) {
        if (text.toString() != value) text = value
    }

    private fun addNewsItems(target: LinearLayout, items: List<String>, unavailable: String) {
        val visible = items.filter { it.isNotBlank() }.take(newsVisibleLimit).ifEmpty { listOf(unavailable) }
        // Cached and network snapshots frequently have identical headlines.
        // Reuse attached rows and their backgrounds; avoid a full relayout,
        // flicker or scroll reset merely because the refresh timestamp changed.
        while (target.childCount > visible.size) target.removeViewAt(target.childCount - 1)
        visible.forEachIndexed { index, value ->
            val existing = target.getChildAt(index) as? TextView
            if (existing != null) existing.setTextIfChanged(value)
            else target.addView(newsItem(value), index)
        }
    }

    private fun newsItem(value: String): TextView = TextView(context).apply {
        text = value
        textSize = sp(12f)
        setTextColor(Color.WHITE)
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        setLineSpacing(dp(2).toFloat(), 1f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(3), dp(10), dp(3))
        background = RftvDesignSystem.surface(
            context,
            Color.argb(48, 240, 247, 255),
            18
        )
        val params = LinearLayout.LayoutParams(-1, dp(newsItemHeightDp))
        params.bottomMargin = dp(3)
        layoutParams = params
    }


    private fun updateCalendar() {
        if (!::calendar.isInitialized) return
        val now = Calendar.getInstance()
        val key = "${now.get(Calendar.YEAR)}-${now.get(Calendar.MONTH)}-${now.get(Calendar.DAY_OF_MONTH)}"
        if (key == calendarKey) return
        calendarKey = key
        calendar.removeAllViews()

        val month = SimpleDateFormat("LLLL yyyy", Locale("ru")).format(now.time)
            .replaceFirstChar { it.uppercase() }.uppercase(Locale("ru"))
        calendar.addView(TextView(context).apply {
            text = month
            textSize = sp(10f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.argb(225, 255, 255, 255))
            gravity = Gravity.CENTER
            includeFontPadding = false
        }, LinearLayout.LayoutParams(-1, dp(14)))

        fun addWeek(values: List<String>, header: Boolean, today: Int = -1) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            values.forEach { value ->
                val dayNumber = value.toIntOrNull() ?: -1
                row.addView(TextView(context).apply {
                    text = value
                    textSize = sp(if (header) 8f else 9f)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setTextColor(when {
                        header -> Color.argb(145, 255, 255, 255)
                        dayNumber == today -> Color.WHITE
                        value.isBlank() -> Color.TRANSPARENT
                        else -> Color.argb(205, 255, 255, 255)
                    })
                    if (!header && dayNumber == today) {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.argb(105, 255, 255, 255))
                        }
                        typeface = Typeface.DEFAULT_BOLD
                    }
                }, LinearLayout.LayoutParams(0, -1, 1f))
            }
            calendar.addView(row, LinearLayout.LayoutParams(-1, dp(if (header) 11 else 10)))
        }

        addWeek(listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС"), header = true)
        val first = (now.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            firstDayOfWeek = Calendar.MONDAY
        }
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val count = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val rows = (offset + count + 6) / 7
        for (week in 0 until rows) {
            val values = (0 until 7).map { column ->
                val day = week * 7 + column - offset + 1
                if (day in 1..count) day.toString() else ""
            }
            addWeek(values, header = false, today = now.get(Calendar.DAY_OF_MONTH))
        }
    }


    private fun dp(value: Int) = RftvDesignSystem.px(context, value)
    private fun sp(value: Float) = RftvDesignSystem.sp(context, value)
}
