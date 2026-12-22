package com.rftv.launcher

import android.content.Intent
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import java.io.File
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean

/** Full-screen dashboard screensaver. Ordinary remote input dismisses it; system power keys stay with Android. */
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
    private lateinit var dashboardView: ScreensaverDashboardView
    @Volatile private var alive = false
    private var sessionAcquired = false

    private val tick = object : Runnable {
        override fun run() {
            if (!alive) return
            dashboardView.updateClock()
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
        renderDashboard(readCachedDashboard())
    }

    override fun onResume() {
        super.onResume()
        // A rejected session calls finish() in onCreate, before building the view.
        // Android may still deliver onResume; never start workers or touch that view.
        if (!sessionAcquired || isFinishing || !::dashboardView.isInitialized) return
        alive = true
        tick.run()
        if (dashboardView.wallpaper.drawable == null && wallpaperFuture?.isDone != false && pendingWallpaperBitmaps.size() == 0) loadCurrentWallpaper()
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
        if (::dashboardView.isInitialized) {
            dashboardView.wallpaper.setImageDrawable(null)
            dashboardView.root.removeAllViews()
        }
        io.shutdownNow()
        if (sessionAcquired) ScreensaverSession.release()
        sessionAcquired = false
        super.onDestroy()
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
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
            finish()
        }
        // Every ordinary remote button dismisses the passive screensaver.
        return true
    }

    private fun buildScreen() {
        dashboardView = ScreensaverDashboardView(this)
        setContentView(dashboardView.root)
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
                    if (alive && !isFinishing && wallpaperRequestGeneration.isCurrent(generation) && blurred != null) dashboardView.wallpaper.setImageBitmap(blurred)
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
        if (::dashboardView.isInitialized) dashboardView.renderDashboard(data)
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

    companion object {
        fun launch(activity: Activity) {
            activity.startActivity(android.content.Intent(activity, ScreensaverActivity::class.java))
        }
    }
}
