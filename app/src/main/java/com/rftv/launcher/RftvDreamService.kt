package com.rftv.launcher

import android.content.Intent
import android.service.dreams.DreamService
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * RFTV ambient screensaver.
 *
 * Android/StarOS must expose Android DreamService in its system settings.
 * The user selects RFTV once in Settings > Display > Screen saver.
 */
class RftvDreamService : DreamService() {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val pendingWallpaperLock = Any()
    private val pendingWallpaperBitmaps = PendingResourceRegistry<Bitmap>()
    private var refreshFuture: Future<*>? = null
    private var root: FrameLayout? = null
    private var wallpaper: ImageView? = null
    private var clock: TextView? = null
    private var date: TextView? = null
    private var calendar: LinearLayout? = null
    private var calendarKey = ""
    private var newsVisibleLimit = 3
    private var ratesText: TextView? = null
    private var weatherText: TextView? = null
    private var russiaText: LinearLayout? = null
    private var worldText: LinearLayout? = null
    private var lastHourKey = -1L
    private var lastDashboardRefreshAt = 0L
    @Volatile private var dreaming = false
    private var sessionAcquired = false

    private val refreshTask = object : Runnable {
        override fun run() {
            val hourKey = System.currentTimeMillis() / 3_600_000L
            updateClock()
            val wallpaperChanged = hourKey != lastHourKey
            val dashboardStale = lastDashboardRefreshAt == 0L ||
                System.currentTimeMillis() - lastDashboardRefreshAt >= 15 * 60_000L
            if (wallpaperChanged || dashboardStale) {
                val forceDashboard = lastDashboardRefreshAt == 0L || dashboardStale
                lastHourKey = hourKey
                lastDashboardRefreshAt = System.currentTimeMillis()
                refreshOnlineContent(refreshWallpaper = wallpaperChanged, forceDashboard = forceDashboard)
            }
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        RftvDesignSystem.setLauncherScalePercent(
            getSharedPreferences("rftv_preferences", MODE_PRIVATE).getInt("launcher_scale_percent", 100)
        )
        sessionAcquired = ScreensaverSession.tryAcquire()
        if (!sessionAcquired) {
            finish()
            return
        }
        dreaming = true
        // A DreamService can be started more than once in the same hour.
        // Force a refresh so a newly created view is never left blank.
        lastHourKey = -1L
        isFullscreen = true
        isInteractive = true
        lastDashboardRefreshAt = 0L
        applyScreensaverBrightness()
        window?.decorView?.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        buildScreen()
        updateClock()
        refreshTask.run()
    }

    override fun onDreamingStopped() {
        dreaming = false
        handler.removeCallbacksAndMessages(null)
        refreshFuture?.cancel(true)
        refreshFuture = null
        drainPendingWallpaperBitmaps()
        releaseScreenResources()
        if (sessionAcquired) ScreensaverSession.release()
        sessionAcquired = false
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        dreaming = false
        handler.removeCallbacksAndMessages(null)
        refreshFuture?.cancel(true)
        refreshFuture = null
        drainPendingWallpaperBitmaps()
        releaseScreenResources()
        executor.shutdownNow()
        if (sessionAcquired) ScreensaverSession.release()
        sessionAcquired = false
        super.onDestroy()
    }

    /**
     * Drop the stopped dream's view/bitmap references. DreamService instances may be
     * reused between sessions, so relying on service destruction retains the last
     * wallpaper snapshot for an unnecessary amount of time.
     */
    private fun releaseScreenResources() {
        val image = wallpaper
        // Detach the drawable and its view instead of recycling immediately: the
        // renderer may still hold the previous frame until the next traversal.
        image?.setImageDrawable(null)
        if (image != null) root?.removeView(image)
        wallpaper = null

        root?.removeAllViews()
        root = null
        clock = null
        date = null
        calendar = null
        calendarKey = ""
        ratesText = null
        weatherText = null
        russiaText = null
        worldText = null
    }

    private fun applyScreensaverBrightness() {
        val percent = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
            .getInt("screensaver_brightness_percent", ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV)
        val dreamWindow = window ?: return
        val params = dreamWindow.attributes
        params.screenBrightness = ScreensaverDisplayPolicy.windowBrightness(percent)
        dreamWindow.attributes = params
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK -> finish()
                KeyEvent.KEYCODE_HOME -> {
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                    finish()
                }
            }
        }
        return true
    }

    private fun buildScreen() {
        val screenHeightDp = RftvDesignSystem.designScreenHeightUnits(this)
        val topCardHeightDp = if (screenHeightDp < 760) 118 else 142
        val newsCardHeightDp = (screenHeightDp - 80 - topCardHeightDp).coerceIn(220, 620)
        newsVisibleLimit = ((newsCardHeightDp - 72) / 72).coerceIn(2, 4)
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(12, 20, 32))
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(12, 20, 32))
            contentDescription = "Размытые активные обои главного экрана"
        }
        frame.addView(image, FrameLayout.LayoutParams(-1, -1))
        frame.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(95, 3, 8, 18), Color.argb(190, 3, 8, 18))
            )
        }, FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(34), dp(48), dp(30))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val clockCard = glassCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
        }
        val time = TextView(this).apply {
            text = "00:00"
            textSize = sp(52f)
            gravity = Gravity.CENTER
            letterSpacing = -0.045f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(12f, 0f, 2f, Color.argb(150, 0, 0, 0))
        }
        val day = TextView(this).apply {
            textSize = sp(13f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.argb(220, 255, 255, 255))
        }
        val clockColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(4), 0)
        }
        clockColumn.addView(time, LinearLayout.LayoutParams(-1, -2))
        clockColumn.addView(day, LinearLayout.LayoutParams(-1, -2))
        val monthCalendar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, 0, 0)
        }
        calendar = monthCalendar
        clockCard.addView(clockColumn, LinearLayout.LayoutParams(0, -1, 1f))
        clockCard.addView(monthCalendar, LinearLayout.LayoutParams(0, -1, 1f))
        top.addView(clockCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1.45f).apply { rightMargin = dp(12) })

        val ratesCard = glassCard()
        ratesCard.addView(cardCaption("КУРСЫ ЦБ РФ"))
        val rates = cardValue("USD — ₽\nEUR — ₽").apply { textSize = sp(19f) }
        ratesCard.addView(rates, LinearLayout.LayoutParams(-1, 0, 1f))
        top.addView(ratesCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1f).apply { rightMargin = dp(12) })

        val weatherCard = glassCard()
        weatherCard.addView(cardCaption("ПОГОДА · ЧЕЛЯБИНСК"))
        val weather = TextView(this).apply {
            text = "Загружаем текущие условия…"
            textSize = sp(15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        }
        weatherCard.addView(weather, LinearLayout.LayoutParams(-1, 0, 1f))
        top.addView(weatherCard, LinearLayout.LayoutParams(0, dp(topCardHeightDp), 1f))
        content.addView(top, LinearLayout.LayoutParams(-1, dp(topCardHeightDp)))

        val news = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val ruCard = glassCard()
        ruCard.addView(newsHeading("РОССИЯ"))
        val ruScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false }
        val ru = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ruScroll.addView(ru)
        ruCard.addView(ruScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        news.addView(ruCard, LinearLayout.LayoutParams(0, dp(newsCardHeightDp), 1f).apply {
            rightMargin = dp(12); topMargin = dp(18)
        })

        val worldCard = glassCard()
        worldCard.addView(newsHeading("МИР"))
        val worldScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false }
        val world = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        worldScroll.addView(world)
        worldCard.addView(worldScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        news.addView(worldCard, LinearLayout.LayoutParams(0, dp(newsCardHeightDp), 1f).apply {
            leftMargin = dp(12); topMargin = dp(18)
        })
        content.addView(news, LinearLayout.LayoutParams(-1, dp(newsCardHeightDp + 18)))

        frame.addView(content, FrameLayout.LayoutParams(-1, -1))
        root = frame
        wallpaper = image
        clock = time
        date = day
        ratesText = rates
        weatherText = weather
        russiaText = ru
        worldText = world
        setContentView(frame)
        updateCalendar()
    }

    private fun glassCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = RftvDesignSystem.surface(this@RftvDreamService, Color.argb(72, 226, 239, 255), 28)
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
        textSize = sp(19f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, 0)
    }

    private fun newsHeading(value: String) = TextView(this).apply {
        text = value
        textSize = sp(20f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.08f
        setTextColor(Color.WHITE)
        setPadding(dp(4), dp(2), dp(4), dp(12))
    }

    private fun addNewsItems(target: LinearLayout?, items: List<String>, unavailable: String) {
        target ?: return
        target.removeAllViews()
        val visible = items.filter { it.isNotBlank() }.take(newsVisibleLimit)
        (if (visible.isEmpty()) listOf(unavailable) else visible).forEach { headline ->
            target.addView(TextView(this).apply {
                text = headline
                textSize = sp(14f)
                setTextColor(Color.WHITE)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                includeFontPadding = false
                gravity = Gravity.CENTER_VERTICAL
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = RftvDesignSystem.surface(this@RftvDreamService, Color.argb(48, 240, 247, 255), 18)
            }, LinearLayout.LayoutParams(-1, dp(66)).apply { bottomMargin = dp(6) })
        }
    }

    private fun dp(value: Int): Int = RftvDesignSystem.px(this, value)

    private fun sp(value: Float): Float = RftvDesignSystem.sp(this, value)

    private fun updateClock() {
        val now = Date()
        clock?.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        date?.text = SimpleDateFormat("EEE, d MMM", Locale("ru"))
            .format(now).replaceFirstChar { it.uppercase() }
        updateCalendar()
    }

    private fun renderDashboard(data: ScreensaverDashboardRepository.Snapshot) {
        ratesText?.text = data.rates.ifBlank { "Курсы ЦБ РФ пока недоступны" }
        weatherText?.text = data.weather.ifBlank { "Погодные данные пока недоступны" }
        addNewsItems(russiaText, data.russia, "Российская лента пока недоступна")
        addNewsItems(worldText, data.world, "Мировая лента пока недоступна")
    }


    private fun updateCalendar() {
        val target = calendar ?: return
        val now = java.util.Calendar.getInstance()
        val key = "${now.get(java.util.Calendar.YEAR)}-${now.get(java.util.Calendar.MONTH)}-${now.get(java.util.Calendar.DAY_OF_MONTH)}"
        if (key == calendarKey) return
        calendarKey = key
        target.removeAllViews()
        val month = SimpleDateFormat("LLLL yyyy", Locale("ru")).format(now.time)
            .replaceFirstChar { it.uppercase() }.uppercase(Locale("ru"))
        target.addView(TextView(this).apply {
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
            target.addView(row, LinearLayout.LayoutParams(-1, dp(if (header) 11 else 10)))
        }
        addWeek(listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС"), header = true)
        val first = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            firstDayOfWeek = java.util.Calendar.MONDAY
        }
        val offset = (first.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
        val count = first.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val rows = (offset + count + 6) / 7
        for (week in 0 until rows) {
            val values = (0 until 7).map { column ->
                val day = week * 7 + column - offset + 1
                if (day in 1..count) day.toString() else ""
            }
            addWeek(values, header = false, today = now.get(java.util.Calendar.DAY_OF_MONTH))
        }
    }

    private fun refreshOnlineContent(refreshWallpaper: Boolean, forceDashboard: Boolean = false) {
        // Show the last successful values immediately, then refresh stale sources.
        renderDashboard(ScreensaverDashboardRepository.readCached(this))
        refreshFuture?.cancel(true)
        refreshFuture = executor.submit {
            val dashboard = ScreensaverDashboardRepository.load(applicationContext, force = forceDashboard)
            if (!dreaming || Thread.currentThread().isInterrupted) return@submit
            val imageFile = if (refreshWallpaper) activeHomeWallpaperFile() else null
            val blurred = imageFile?.let { file ->
                val source = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = 2
                })
                source?.let {
                    val result = try {
                        GlassBackdrop.createBlurredSnapshot(it, 480, 270, radius = 10, passes = 3)
                    } catch (error: Exception) {
                        android.util.Log.w("RFTVDream", "Wallpaper blur failed", error)
                        null
                    }
                    it.recycle()
                    result
                }
            }
            postRefreshResult(blurred, dashboard)
        }
    }

    /**
     * Tracks a decoded image until its main-thread delivery either transfers ownership
     * to the ImageView or the dream stops and drains undelivered resources.
     */
    private fun postRefreshResult(
        bitmap: Bitmap?,
        dashboard: ScreensaverDashboardRepository.Snapshot
    ) {
        synchronized(pendingWallpaperLock) {
            if (!dreaming) {
                bitmap?.takeIf { !it.isRecycled }?.recycle()
                return
            }
            val resources = listOfNotNull(bitmap)
            // A failed registration means another delivery already owns this identity.
            // Leave it to that owner rather than recycling a resource it may still use.
            if (resources.isNotEmpty() && !pendingWallpaperBitmaps.registerAll(resources)) return
            val posted = handler.post {
                val ownsBitmap = resources.isEmpty() || synchronized(pendingWallpaperLock) {
                    pendingWallpaperBitmaps.takeAll(resources)
                }
                if (!ownsBitmap) return@post
                if (!dreaming) {
                    resources.forEach { if (!it.isRecycled) it.recycle() }
                    return@post
                }
                if (bitmap != null) {
                    // Replacing the drawable drops View ownership of the old bitmap.
                    // Do not recycle it here: the renderer may still be using its last frame.
                    wallpaper?.setImageBitmap(bitmap)
                }
                renderDashboard(dashboard)
            }
            if (!posted && resources.isNotEmpty() &&
                pendingWallpaperBitmaps.takeAll(resources)
            ) {
                resources.forEach { if (!it.isRecycled) it.recycle() }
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

    private fun activeHomeWallpaperFile(): File? {
        val prefs = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
        val mode = prefs.getInt("theme_mode", 2)
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val dark = when (mode) {
            1 -> true
            0 -> false
            else -> hour >= 19 || hour < 7
        }
        val index = prefs.getInt(if (dark) "wallpaper_dark" else "wallpaper_light", 0).coerceAtLeast(0)
        val directory = File(filesDir, "wallpapers")
        val full = File(directory, WallpaperImageUrls.cacheFileName(dark, index, false))
        val preview = File(directory, WallpaperImageUrls.cacheFileName(dark, index, true))
        return when {
            full.isFile && full.length() > 10_000L -> full
            preview.isFile && preview.length() > 5_000L -> preview
            else -> null
        }
    }



}
