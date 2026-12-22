package com.rftv.launcher

import android.content.Intent
import android.service.dreams.DreamService
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import java.io.File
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
    private val dashboardExecutor = Executors.newSingleThreadExecutor()
    private val wallpaperExecutor = Executors.newSingleThreadExecutor()
    private val dashboardRequestGeneration = RequestGeneration()
    private val wallpaperRequestGeneration = RequestGeneration()
    private val pendingWallpaperLock = Any()
    private val pendingWallpaperBitmaps = PendingResourceRegistry<Bitmap>()
    private var dashboardFuture: Future<*>? = null
    private var wallpaperFuture: Future<*>? = null
    private var dashboardView: ScreensaverDashboardView? = null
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
            val delay = (60_000L - (System.currentTimeMillis() % 60_000L)).coerceAtLeast(1_000L)
            handler.postDelayed(this, delay)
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
        dashboardRequestGeneration.invalidate()
        wallpaperRequestGeneration.invalidate()
        handler.removeCallbacksAndMessages(null)
        dashboardFuture?.cancel(true)
        dashboardFuture = null
        wallpaperFuture?.cancel(true)
        wallpaperFuture = null
        drainPendingWallpaperBitmaps()
        releaseScreenResources()
        if (sessionAcquired) ScreensaverSession.release()
        sessionAcquired = false
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        dreaming = false
        dashboardRequestGeneration.invalidate()
        wallpaperRequestGeneration.invalidate()
        handler.removeCallbacksAndMessages(null)
        dashboardFuture?.cancel(true)
        dashboardFuture = null
        wallpaperFuture?.cancel(true)
        wallpaperFuture = null
        drainPendingWallpaperBitmaps()
        releaseScreenResources()
        dashboardExecutor.shutdownNow()
        wallpaperExecutor.shutdownNow()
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
        dashboardView?.let { dashboard ->
            dashboard.wallpaper.setImageDrawable(null)
            dashboard.root.removeAllViews()
        }
        dashboardView = null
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
        if (!ScreensaverDismissPolicy.shouldDismiss(event.keyCode)) {
            return super.dispatchKeyEvent(event)
        }
        if (ScreensaverDismissPolicy.shouldDelegateVolume(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) finish()
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (event.keyCode == KeyEvent.KEYCODE_HOME) {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
            finish()
        }
        return true
    }

    private fun buildScreen() {
        val dashboard = ScreensaverDashboardView(this)
        dashboardView = dashboard
        setContentView(dashboard.root)
        dashboard.updateClock()
    }

    private fun updateClock() {
        dashboardView?.updateClock()
    }

    private fun renderDashboard(data: ScreensaverDashboardRepository.Snapshot) {
        dashboardView?.renderDashboard(data)
    }

    private fun refreshOnlineContent(refreshWallpaper: Boolean, forceDashboard: Boolean = false) {
        // The local wallpaper must never wait for the weather/news/rates network path.
        // Each stream has its own lifecycle generation and can complete independently.
        if (refreshWallpaper) refreshLocalWallpaper()
        renderDashboard(ScreensaverDashboardRepository.readCached(this))
        if (!forceDashboard) return
        dashboardFuture?.cancel(true)
        val generation = dashboardRequestGeneration.next()
        dashboardFuture = dashboardExecutor.submit {
            try {
                val dashboard = ScreensaverDashboardRepository.load(applicationContext, force = true)
                if (Thread.currentThread().isInterrupted || !dashboardRequestGeneration.isCurrent(generation)) return@submit
                handler.post {
                    if (dreaming && dashboardRequestGeneration.isCurrent(generation)) renderDashboard(dashboard)
                }
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (error: Exception) {
                android.util.Log.w("RFTVDream", "Dashboard refresh failed", error)
            }
        }
    }

    private fun refreshLocalWallpaper() {
        wallpaperFuture?.cancel(true)
        val generation = wallpaperRequestGeneration.next()
        wallpaperFuture = wallpaperExecutor.submit {
            val file = activeHomeWallpaperFile() ?: return@submit
            val source = try {
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = 2
                })
            } catch (error: Exception) {
                android.util.Log.w("RFTVDream", "Wallpaper decode failed", error)
                null
            } ?: return@submit
            val blurred = try {
                GlassBackdrop.createBlurredSnapshot(source, 480, 270, radius = 10, passes = 3)
            } catch (error: Exception) {
                android.util.Log.w("RFTVDream", "Wallpaper blur failed", error)
                null
            } finally {
                source.recycle()
            } ?: return@submit
            if (Thread.currentThread().isInterrupted || !wallpaperRequestGeneration.isCurrent(generation)) {
                if (!blurred.isRecycled) blurred.recycle()
                return@submit
            }
            postWallpaperResult(blurred, generation)
        }
    }

    /**
     * Tracks a decoded image until its main-thread delivery either transfers ownership
     * to the ImageView or the dream stops and drains undelivered resources.
     * Generation checks prevent a stopped dream's worker from updating a later session.
     */
    private fun postWallpaperResult(bitmap: Bitmap, generation: Int) {
        synchronized(pendingWallpaperLock) {
            if (!dreaming || !wallpaperRequestGeneration.isCurrent(generation)) {
                if (!bitmap.isRecycled) bitmap.recycle()
                return
            }
            val resources = listOf(bitmap)
            if (!pendingWallpaperBitmaps.registerAll(resources)) return
            val posted = handler.post {
                val ownsBitmap = synchronized(pendingWallpaperLock) {
                    pendingWallpaperBitmaps.takeAll(resources)
                }
                if (!ownsBitmap) return@post
                val view = dashboardView
                if (!dreaming || !wallpaperRequestGeneration.isCurrent(generation) || view == null) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    return@post
                }
                // The old drawable may still be in the renderer; let View ownership end naturally.
                view.wallpaper.setImageBitmap(bitmap)
            }
            if (!posted && pendingWallpaperBitmaps.takeAll(resources) && !bitmap.isRecycled) {
                bitmap.recycle()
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
