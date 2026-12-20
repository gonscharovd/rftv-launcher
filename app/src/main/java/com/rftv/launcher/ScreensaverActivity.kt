package com.rftv.launcher

import android.content.Intent
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean

/** Full-screen dashboard screensaver. Any remote key dismisses it. */
class ScreensaverActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(4)
    private val refreshing = AtomicBoolean(false)
    private val dashboardRequestGeneration = RequestGeneration()
    private var dashboardFuture: Future<*>? = null
    private var wallpaperFuture: Future<*>? = null
    private val pendingWallpaperLock = Any()
    private val pendingWallpaperBitmaps = PendingResourceRegistry<Bitmap>()
    private val wallpaperRequestGeneration = RequestGeneration()
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var calendar: LinearLayout
    private var calendarKey = ""
    private var newsVisibleLimit = 3
    private lateinit var rates: TextView
    private lateinit var weather: TextView
    private lateinit var russiaList: LinearLayout
    private lateinit var worldList: LinearLayout
    private lateinit var wallpaper: ImageView
    @Volatile private var alive = false
    private var sessionAcquired = false

    private val tick = object : Runnable {
        override fun run() {
            if (!alive) return
            val now = Date()
            clock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            date.text = SimpleDateFormat("EEE, d MMM", Locale("ru")).format(now)
                .replaceFirstChar { it.uppercase() }
            updateCalendar()
            handler.postDelayed(this, 15_000L)
        }
    }

    private val refreshDashboard = object : Runnable {
        override fun run() {
            if (!alive) return
            loadDashboard(force = true)
            handler.postDelayed(this, 15 * 60_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RftvDesignSystem.setLauncherScalePercent(
            getSharedPreferences("rftv_preferences", MODE_PRIVATE).getInt("launcher_scale_percent", 100)
        )
        sessionAcquired = ScreensaverSession.tryAcquire()
        if (!sessionAcquired) {
            finish()
            return
        }
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
        applyScreensaverBrightness()
        buildScreen()
        loadCurrentWallpaper()
        renderDashboard(readCachedDashboard())
    }

    override fun onResume() {
        super.onResume()
        alive = true
        tick.run()
        if (!::wallpaper.isInitialized || (wallpaper.drawable == null && wallpaperFuture?.isDone != false && pendingWallpaperBitmaps.size() == 0)) loadCurrentWallpaper()
        loadDashboard(force = true)
        handler.removeCallbacks(refreshDashboard)
        handler.postDelayed(refreshDashboard, 15 * 60_000L)
    }

    override fun onPause() {
        alive = false
        dashboardRequestGeneration.invalidate()
        wallpaperRequestGeneration.invalidate()
        dashboardFuture?.cancel(true)
        dashboardFuture = null
        wallpaperFuture?.cancel(true)
        wallpaperFuture = null
        drainPendingWallpaperBitmaps()
        refreshing.set(false)
        handler.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onDestroy() {
        alive = false
        dashboardRequestGeneration.invalidate()
        wallpaperRequestGeneration.invalidate()
        handler.removeCallbacksAndMessages(null)
        dashboardFuture?.cancel(true)
        wallpaperFuture?.cancel(true)
        drainPendingWallpaperBitmaps()
        io.shutdownNow()
        if (sessionAcquired) ScreensaverSession.release()
        sessionAcquired = false
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK -> finish()
                KeyEvent.KEYCODE_HOME -> {
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                    finish()
                }
            }
        }
        // Screensaver is passive: only Back/Home dismiss it; OK/DPAD/volume do not.
        return true
    }

    private fun buildScreen() {
        val screenHeightDp = RftvDesignSystem.designScreenHeightUnits(this)
        val topCardHeightDp = if (screenHeightDp < 760) 118 else 142
        val newsCardHeightDp = (screenHeightDp - 80 - topCardHeightDp).coerceIn(220, 620)
        newsVisibleLimit = ((newsCardHeightDp - 72) / 72).coerceIn(2, 4)
        val root = FrameLayout(this).apply {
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
        wallpaper = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Размытые активные обои главного экрана"
        }
        root.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(105, 3, 8, 18), Color.argb(188, 3, 8, 18))
            )
        }, FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(48), dp(34), dp(48), dp(30))
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val clockCard = glassCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
        }
        clock = TextView(this).apply {
            text = "00:00"
            textSize = sp(52f)
            gravity = Gravity.CENTER
            letterSpacing = -0.045f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(12f, 0f, 2f, Color.argb(150, 0, 0, 0))
        }
        date = TextView(this).apply {
            textSize = sp(13f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.argb(220, 255, 255, 255))
            setPadding(0, dp(2), 0, 0)
        }
        val clockColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(4), 0)
        }
        clockColumn.addView(clock, LinearLayout.LayoutParams(-1, -2))
        clockColumn.addView(date, LinearLayout.LayoutParams(-1, -2))
        calendar = LinearLayout(this).apply {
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
        ratesCard.addView(cardCaption("КУРСЫ ЦБ РФ"))
        rates = cardValue("USD  — ₽\nEUR  — ₽").apply { textSize = sp(19f) }
        ratesCard.addView(rates, LinearLayout.LayoutParams(-1, 0, 1f))
        topRow.addView(ratesCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1f).apply {
            rightMargin = dp(12)
        })

        val weatherCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        weatherCard.addView(cardCaption("ПОГОДА · ЧЕЛЯБИНСК"))
        weather = TextView(this).apply {
            text = "Загрузка текущих условий…"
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

        val newsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val russiaCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        russiaCard.addView(sectionHeading("РОССИЯ"))
        val russiaScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        russiaList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        russiaScroll.addView(russiaList)
        russiaCard.addView(russiaScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        newsRow.addView(russiaCard, LinearLayout.LayoutParams(0, 0, 1f).apply {
            height = dp(newsCardHeightDp)
            rightMargin = dp(12)
            topMargin = dp(18)
        })

        val worldCard = glassCard().apply { orientation = LinearLayout.VERTICAL }
        worldCard.addView(sectionHeading("МИР"))
        val worldScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        worldList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        worldScroll.addView(worldList)
        worldCard.addView(worldScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        newsRow.addView(worldCard, LinearLayout.LayoutParams(0, 0, 1f).apply {
            height = dp(newsCardHeightDp)
            leftMargin = dp(12)
            topMargin = dp(18)
        })
        content.addView(newsRow, LinearLayout.LayoutParams(-1, dp(newsCardHeightDp + 18)))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    private fun glassCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = RftvDesignSystem.surface(
            this@ScreensaverActivity,
            Color.argb(72, 226, 239, 255),
            28
        )
        setPadding(dp(22), dp(16), dp(22), dp(16))
        elevation = dp(12).toFloat()
    }

    private fun cardCaption(value: String) = TextView(this).apply {
        text = value
        textSize = sp(11f)
        letterSpacing = 0.15f
        setTextColor(Color.argb(190, 255, 255, 255))
    }

    private fun cardValue(value: String) = TextView(this).apply {
        text = value
        textSize = sp(22f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, 0)
    }

    private fun sectionHeading(value: String) = TextView(this).apply {
        text = value
        textSize = sp(20f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.08f
        setTextColor(Color.WHITE)
        setPadding(dp(4), dp(2), dp(4), dp(12))
    }

    private fun addNewsItems(target: LinearLayout, items: List<String>, unavailable: String) {
        target.removeAllViews()
        val visible = items.filter { it.isNotBlank() }.take(newsVisibleLimit)
        if (visible.isEmpty()) {
            target.addView(newsItem(unavailable))
            return
        }
        visible.forEach { target.addView(newsItem(it)) }
    }

    private fun newsItem(value: String): TextView = TextView(this).apply {
        text = value
        textSize = sp(14f)
        setTextColor(Color.WHITE)
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        setLineSpacing(dp(2).toFloat(), 1f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = RftvDesignSystem.surface(
            this@ScreensaverActivity,
            Color.argb(48, 240, 247, 255),
            18
        )
        val params = LinearLayout.LayoutParams(-1, dp(66))
        params.bottomMargin = dp(6)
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
        calendar.addView(TextView(this).apply {
            text = month
            textSize = sp(10f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.argb(225, 255, 255, 255))
            gravity = Gravity.CENTER
            includeFontPadding = false
        }, LinearLayout.LayoutParams(-1, dp(14)))

        fun addWeek(values: List<String>, header: Boolean, today: Int = -1) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            values.forEach { value ->
                val dayNumber = value.toIntOrNull() ?: -1
                row.addView(TextView(this).apply {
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

    private fun loadCurrentWallpaper() {
        val prefs = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
        val themeMode = prefs.getInt("theme_mode", 2)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val dark = when (themeMode) {
            1 -> true
            0 -> false
            else -> hour >= 19 || hour < 7
        }
        val index = prefs.getInt(if (dark) "wallpaper_dark" else "wallpaper_light", 0).coerceAtLeast(0)
        val directory = File(filesDir, "wallpapers")
        val full = File(directory, WallpaperImageUrls.cacheFileName(dark, index, false))
        val preview = File(directory, WallpaperImageUrls.cacheFileName(dark, index, true))
        val selected = when {
            full.isFile && full.length() > 10_000L -> full
            preview.isFile && preview.length() > 5_000L -> preview
            else -> null
        } ?: return

        val generation = wallpaperRequestGeneration.next()
        wallpaperFuture = io.submit {
            val source = try {
                BitmapFactory.decodeFile(selected.absolutePath, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = 2
                })
            } catch (_: Exception) { null }
            val blurred = source?.let {
                try {
                    GlassBackdrop.createBlurredSnapshot(it, 480, 270, radius = 10, passes = 3)
                } catch (_: Exception) { null }
            }
            source?.recycle()
            if (Thread.currentThread().isInterrupted || !wallpaperRequestGeneration.isCurrent(generation)) {
                blurred?.takeIf { !it.isRecycled }?.recycle()
                return@submit
            }
            val resources = listOfNotNull(blurred)
            synchronized(pendingWallpaperLock) {
                if (!alive || isFinishing || !wallpaperRequestGeneration.isCurrent(generation)) {
                    resources.forEach { if (!it.isRecycled) it.recycle() }
                    return@submit
                }
                // Track ownership before posting. onPause/onDestroy drain this registry
                // under the same lock, so a callback removed during teardown cannot strand
                // a decoded Bitmap between the worker and the main thread.
                if (resources.isNotEmpty() && !pendingWallpaperBitmaps.registerAll(resources)) {
                    resources.forEach { if (!it.isRecycled) it.recycle() }
                    return@submit
                }
                val posted = handler.post {
                    val ownsBitmap = resources.isEmpty() || synchronized(pendingWallpaperLock) {
                        pendingWallpaperBitmaps.takeAll(resources)
                    }
                    if (!ownsBitmap) return@post
                    if (alive && !isFinishing && wallpaperRequestGeneration.isCurrent(generation) && blurred != null) wallpaper.setImageBitmap(blurred)
                    else resources.forEach { if (!it.isRecycled) it.recycle() }
                }
                if (!posted && resources.isNotEmpty() &&
                    pendingWallpaperBitmaps.takeAll(resources)
                ) {
                    resources.forEach { if (!it.isRecycled) it.recycle() }
                }
            }
        }
    }

    private fun drainPendingWallpaperBitmaps() {
        synchronized(pendingWallpaperLock) {
            pendingWallpaperBitmaps.drain().forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    private fun readCachedDashboard(): ScreensaverDashboardRepository.Snapshot =
        ScreensaverDashboardRepository.readCached(this)

    private fun renderDashboard(data: ScreensaverDashboardRepository.Snapshot) {
        if (!::weather.isInitialized) return
        weather.text = data.weather.ifBlank { "Погодные данные пока недоступны" }
        rates.text = data.rates.ifBlank { "Курсы ЦБ РФ пока недоступны" }
        addNewsItems(russiaList, data.russia, "Российская лента пока недоступна")
        addNewsItems(worldList, data.world, "Мировая лента пока недоступна")
    }

    private fun loadDashboard(force: Boolean = false) {
        if (!refreshing.compareAndSet(false, true)) return
        if (!force && ScreensaverDashboardRepository.isFresh(applicationContext)) {
            renderDashboard(readCachedDashboard())
            refreshing.set(false)
            return
        }
        val generation = dashboardRequestGeneration.next()
        // The worker needs only application-scoped data and a weak route back to the UI.
        val appContext = applicationContext
        val requestGeneration = dashboardRequestGeneration
        val refreshState = refreshing
        val mainHandler = handler
        val activityReference = WeakReference(this)
        dashboardFuture = io.submit {
            try {
                val next = ScreensaverDashboardRepository.load(appContext, force)
                if (Thread.currentThread().isInterrupted ||
                    !requestGeneration.isCurrent(generation)
                ) return@submit
                mainHandler.post {
                    val activity = activityReference.get() ?: return@post
                    if (requestGeneration.isCurrent(generation) && activity.alive && !activity.isFinishing) {
                        activity.renderDashboard(next)
                    }
                }
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (error: Exception) {
                android.util.Log.w("RFTVScreensaver", "Dashboard refresh failed", error)
            } finally {
                // A cancelled older request must not clear the in-flight state of its successor.
                if (requestGeneration.isCurrent(generation)) refreshState.set(false)
            }
        }
    }

    private fun applyScreensaverBrightness() {
        val percent = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
            .getInt("screensaver_brightness_percent", ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV)
        val params = window.attributes
        params.screenBrightness = ScreensaverDisplayPolicy.windowBrightness(percent)
        window.attributes = params
    }

    private fun dp(value: Int) = RftvDesignSystem.px(this, value)

    private fun sp(value: Float) = RftvDesignSystem.sp(this, value)

    companion object {
        fun launch(activity: Activity) {
            activity.startActivity(android.content.Intent(activity, ScreensaverActivity::class.java))
        }
    }
}
