package com.rftv.launcher


import android.app.Activity
import android.Manifest
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.pm.PackageInstaller
import android.os.Build
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import android.widget.GridLayout
import android.graphics.Typeface
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import java.io.File
import java.io.FileOutputStream
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import java.util.WeakHashMap
import java.lang.ref.WeakReference
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * RFTV Launcher visual prototype.
 * Target device: Android 9 / API 28 / ARMv7 / low-memory Android TV.
 *
 * Liquid Glass uses a cached, downsampled backdrop snapshot blur on legacy Android.
 * Blur is generated asynchronously when an overlay opens, never on every frame.
 */
class MainActivity : Activity() {

    private data class TvApp(
        val label: String,
        val packageName: String,
        val icon: android.graphics.drawable.Drawable,
        val launchIntent: Intent
    )

    private data class AppListMetadata(
        val firstInstallTime: Long,
        val apkSizeBytes: Long
    )

    private data class OverlayPerfMetrics(
        val overlay: String,
        val openedAt: Long,
        val openCount: Int,
        val javaHeapBeforeBytes: Long,
        val nativeHeapBeforeBytes: Long,
        val diagnosticRecord: OverlayDiagnosticRecord,
        var captureMs: Long = 0L,
        var buildMs: Long = 0L,
        var layoutMs: Long = 0L,
        var screenshotWidthPx: Int = 0,
        var screenshotHeightPx: Int = 0,
        var screenshotBitmapBytes: Int = 0
    )

    private val weatherLocationPermissionRequest = 7401
    private var locationListenerReference: android.location.LocationListener? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var root: FrameLayout
    private lateinit var dock: FrameLayout
    private lateinit var dockContent: LinearLayout
    private var dockTooltip: TextView? = null
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var homeWeatherText: TextView
    private lateinit var wallpaperView: ImageView
    private var lastAppliedWallpaperKey: String? = null
    // Selected preference and displayed pixels may temporarily differ while recovering.
    private var requestedWallpaperKey: String? = null
    private var lastHomeDarkTheme: Boolean? = null
    // Isolate the hour source so Android instrumentation can exercise both
    // automatic theme boundaries without changing the device clock.
    internal var homeThemeHourProvider: () -> Int = {
        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    }
    @Volatile private var tvManagerShellService: ITvManagerShellService? = null
    private val localAdbShellBridge by lazy { LocalAdbShellBridge(this) }
    @Volatile private var tvManagerShellUid: Int = -1
    @Volatile private var tvManagerAccessMode = PackageOperationPolicy.AccessMode.NONE
    private var tvManagerFocusPackage: String? = null
    private var tvManagerInventoryGeneration: Int = 0
    private var tvManagerAdbInFlight = false

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var activityDestroyed = false
    private val pendingBlurBitmaps = ConcurrentHashMap<Bitmap, Boolean>()
    // Same one-worker serial executor, now with removable queued FutureTasks.
    private val wallpaperExecutor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue())
    private val homeWallpaperTasks = LatestTaskSlot(wallpaperExecutor)
    private val thumbnailTaskLock = Any()
    private val thumbnailTasks = WeakHashMap<ImageView, LatestTaskSlot>()
    private val pendingWallpaperDeliveryLock = Any()
    private val pendingWallpaperBitmaps = PendingResourceRegistry<Bitmap>()
    // Keep one worker, but allow each visual target to replace its own stale queued blur.
    private val glassBlurExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()
    )
    private val overlayBlurTasks = LatestTaskSlot(glassBlurExecutor)
    private val dockBlurTasks = LatestTaskSlot(glassBlurExecutor)
    private val homeBlurTasks = LatestTaskSlot(glassBlurExecutor)
    private val glassBackdropColorFilter by lazy(LazyThreadSafetyMode.NONE) {
        android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
            setSaturation(1.18f)
            postConcat(android.graphics.ColorMatrix(floatArrayOf(
                1.04f, 0f, 0f, 0f, 6f,
                0f, 1.04f, 0f, 0f, 6f,
                0f, 0f, 1.04f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f
            )))
        })
    }
    // Reuse the existing two-worker icon pool for package inventory; no extra pool is created.
    private val appIconExecutor = ThreadPoolExecutor(
        2, 2, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()
    )
    private val appCatalogLoadTasks by lazy(LazyThreadSafetyMode.NONE) {
        LatestRequestTask<List<TvApp>>(appIconExecutor, Executor { command ->
            handler.post(command)
            Unit
        })
    }
    private var pendingAppCatalogCompletion: (() -> Unit)? = null
    private val appIconCache = object : LruCache<String, Bitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val appIconRequests = ConcurrentHashMap<String, Any>()
    private val appIconRequestLock = Any()
    private var glassBackdropBitmap: Bitmap? = null
    private var overlayBlurBitmap: Bitmap? = null
    private var overlayBlurGeneration = 0
    private var catalogFocusedPackage: String? = null
    private var catalogLaunchPending = false
    private var returnFocusToCatalogButton = false
    private var glassBackdropCacheKey: String? = null
    private var glassBackdropLoadingKey: String? = null
    private var activeGlassBackdropView: ImageView? = null
    private var activeGlassBackdropKey: String? = null
    private var homeDockBackdropView: ImageView? = null
    private var dockGlassBackdropBitmap: Bitmap? = null
    private var dockBackdropGeneration = 0
    private var dockBackdropRequestKey: DockBackdropKey? = null
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private var otaCheckFuture: Future<*>? = null
    private var otaReleaseFuture: Future<*>? = null
    private var otaDownloadFuture: Future<*>? = null
    private val otaConnection = AtomicReference<HttpURLConnection?>()
    private val tvManagerExecutor = Executors.newSingleThreadExecutor()
    private val tvManagerAdbExecutor = Executors.newSingleThreadExecutor()
    private val tvManagerController by lazy {
        TvManagerPackageController(
            this,
            serviceProvider = { tvManagerShellService },
            serviceUidProvider = { tvManagerShellUid },
            serviceAccessModeProvider = { tvManagerAccessMode }
        )
    }
    private val packageRefreshTask = Runnable { refreshInstalledAppsAfterPackageChange() }
    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val changedPackage = intent?.data?.schemeSpecificPart
            changedPackage?.let {
                synchronized(appIconRequestLock) {
                    appIconCache.remove(it)
                    appIconRequests.remove(it)
                    appIconCache.remove("$it@42")
                    appIconRequests.remove("$it@42")
                }
            }
            if (!PackageChangePolicy.shouldRefresh(
                    intent?.action,
                    changedPackage,
                    packageName,
                    intent?.getBooleanExtra(Intent.EXTRA_REPLACING, false) == true
                )) return
            handler.removeCallbacks(packageRefreshTask)
            // Package replacement emits multiple broadcasts; coalesce them so
            // the catalog is rebuilt once after PackageManager settles.
            handler.postDelayed(packageRefreshTask, 350L)
        }
    }
    // Failure state is bounded and scoped per image key; clock ticks respect cooldown.
    private val wallpaperLoadingKeys = ConcurrentHashMap.newKeySet<String>()
    private val wallpaperRetryPolicy = WallpaperRetryPolicy()
    private val wallpaperFallbackAttempted = ConcurrentHashMap.newKeySet<String>()
    private val installedApps = mutableListOf<TvApp>()
    // Do not focus the temporary All Apps-only Dock before the async package inventory arrives.
    private var appCatalogLoaded = false
    private var userInteractedBeforeAppCatalogLoad = false
    private val dockConfirmGesture = DockConfirmGesture()
    private data class DockPress(val keyCode: Int, val downTime: Long, val target: View)
    private var dockPress: DockPress? = null
    private val dockLongPressTask = Runnable { dockPress?.let(::openDockLongPress) }
    private var pendingDockDialogFocusTag: String? = null
    private data class DockActionsModal(
        val overlay: FrameLayout,
        val actions: List<View>,
        val returnFocusTag: String,
        val underlyingAccessibility: Map<View, Int>,
        var confirmDownTime: Long? = null,
        var confirmTarget: View? = null
    )
    private var dockActionsModal: DockActionsModal? = null
    internal val activeDockActionsOverlay: View?
        get() = dockActionsModal?.overlay
    private var controlCenterReturnFocus: View? = null
    private var controlCenterReturnFocusTag: String? = null
    private var controlCenterDockPreviousVisibility: Int? = null
    private var controlCenterWallpaperRefreshPending = false
    private var controlCenterFocusRestoreTag: String? = null
    private var page = "home"
    private var activePanelTitle = ""
    private val panelBackStack = java.util.ArrayDeque<() -> Unit>()
    private var settingsNavigationActive = false
    private var settingsHubVisible = false
    private var settingsSelectedIndex = 0
    private var settingsReturnFocusTag: String? = null
    private var settingsSidebarScrollY = 0
    private var settingsDetailScrollY = 0
    private var settingsSidebarView: View? = null
    private var settingsShellView: View? = null
    private var settingsHeaderTextView: TextView? = null
    private var settingsBrandTextView: TextView? = null
    private var settingsCaptionTextView: TextView? = null
    private var settingsDetailRefresh: (() -> Unit)? = null
    private var settingsContentColumnView: View? = null
    private var settingsEntryFocusView: View? = null
    private var settingsDetailFocusListener: ViewTreeObserver.OnGlobalFocusChangeListener? = null
    private val settingsNavViews = mutableListOf<View>()
    private var packageReceiverRegistered = false
    private var themeMode = 2 // 0 light, 1 dark, 2 automatic
    private var wallpaperLight = 0
    private var wallpaperDark = 0
    private var lightCarousel = false
    private var darkCarousel = false
    private var lightCarouselEnabledWallpapers: MutableSet<Int> = (0 until 10).toMutableSet()
    private var darkCarouselEnabledWallpapers: MutableSet<Int> = (0 until 10).toMutableSet()
    private var carouselIntervalMinutes = 5
    private var launcherScalePercent = 100
    private val dockWidthPercent = 76
    private var dockTileCount = 3
    private val dockHeightDp = RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT
    private var wallpaperBitmapSelectionKey: String? = null
    private var dockReorderPackage: String? = null
    private var dockReorderOriginalOrder: List<String> = emptyList()
    private var dockReorderHint: TextView? = null
    private var screensaverTimeoutMinutes = 15
    private var screensaverMode = ScreensaverDisplayPolicy.DEFAULT_MODE
    private var screensaverBrightnessPercent = ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV
    private var screensaverModeStatusView: TextView? = null
    private var appDetailsPendingRefresh = false
    private var appDetailsReturnFocusPackage: String? = null
    private var appListGeneration = 0
    private var otaStatusView: TextView? = null
    private var otaUpdateButtonView: TextView? = null
    private var otaProgressView: android.widget.ProgressBar? = null
    private val idleScreensaverTask = object : Runnable {
        override fun run() {
            if (page == "home" && screensaverTimeoutMinutes > 0 &&
                ScreensaverDisplayPolicy.shouldLaunchManualActivity(screensaverMode, isRftvDreamSelected()) &&
                root.findViewWithTag<View>("rftv-control-center") == null
            ) showScreensaver()
        }
    }
    private var otaStatus = "Обновления ещё не проверялись"
    private var otaProgress = 0
    private var otaInProgress = false
    private var otaInstallerPreparationInProgress = false
    private var otaCheckInProgress = false
    private val favoritePackages = mutableListOf<String>()
    private val hiddenPackages = mutableSetOf<String>()


    // Fallback palettes remain available while the first photograph is being cached.
    private val lightWallpapers = listOf(
        intArrayOf(Color.rgb(104,184,215), Color.rgb(60,145,166), Color.rgb(237,204,151)),
        intArrayOf(Color.rgb(110,177,211), Color.rgb(126,190,157), Color.rgb(242,219,165)),
        intArrayOf(Color.rgb(194,213,226), Color.rgb(95,164,195), Color.rgb(238,198,153)),
        intArrayOf(Color.rgb(247,190,132), Color.rgb(221,132,111), Color.rgb(106,133,165)),
        intArrayOf(Color.rgb(158,205,220), Color.rgb(103,169,183), Color.rgb(214,224,193)),
        intArrayOf(Color.rgb(229,211,177), Color.rgb(172,188,169), Color.rgb(94,143,157)),
        intArrayOf(Color.rgb(185,215,235), Color.rgb(116,169,204), Color.rgb(231,222,196)),
        intArrayOf(Color.rgb(242,204,168), Color.rgb(205,158,145), Color.rgb(125,150,164)),
        intArrayOf(Color.rgb(177,216,192), Color.rgb(102,171,153), Color.rgb(231,219,177)),
        intArrayOf(Color.rgb(216,222,228), Color.rgb(147,183,202), Color.rgb(233,205,166))
    )

    private val darkWallpapers = listOf(
        intArrayOf(Color.rgb(8,20,48), Color.rgb(34,54,94), Color.rgb(111,78,119)),
        intArrayOf(Color.rgb(9,25,38), Color.rgb(24,67,82), Color.rgb(73,94,116)),
        intArrayOf(Color.rgb(24,23,48), Color.rgb(57,48,92), Color.rgb(135,74,103)),
        intArrayOf(Color.rgb(8,18,34), Color.rgb(27,52,77), Color.rgb(77,92,117)),
        intArrayOf(Color.rgb(24,19,42), Color.rgb(62,42,79), Color.rgb(124,67,94)),
        intArrayOf(Color.rgb(5,29,39), Color.rgb(15,62,72), Color.rgb(48,92,99)),
        intArrayOf(Color.rgb(17,24,57), Color.rgb(39,53,104), Color.rgb(87,83,132)),
        intArrayOf(Color.rgb(34,24,28), Color.rgb(79,43,52), Color.rgb(139,77,78)),
        intArrayOf(Color.rgb(10,30,27), Color.rgb(26,65,54), Color.rgb(76,104,79)),
        intArrayOf(Color.rgb(19,27,44), Color.rgb(47,65,88), Color.rgb(101,105,122))
    )

    private val carouselTask = object : Runnable {
        override fun run() {
            if (page == "home") {
                if (isDarkTheme() && (darkCarousel || wallpaperDark !in darkCarouselEnabledWallpapers)) {
                    wallpaperDark = WallpaperCarouselPolicy.nextEnabledIndex(
                        wallpaperDark, darkCarouselEnabledWallpapers, darkWallpapers.size
                    )
                    prefs.edit().putInt("wallpaper_dark", wallpaperDark).apply()
                    applyWallpaper()
                } else if (!isDarkTheme() && (lightCarousel || wallpaperLight !in lightCarouselEnabledWallpapers)) {
                    wallpaperLight = WallpaperCarouselPolicy.nextEnabledIndex(
                        wallpaperLight, lightCarouselEnabledWallpapers, lightWallpapers.size
                    )
                    prefs.edit().putInt("wallpaper_light", wallpaperLight).apply()
                    applyWallpaper()
                }
            }
            handler.postDelayed(this, carouselIntervalMinutes * 60_000L)
        }
    }

    private val homeWeatherTask = object : Runnable {
        override fun run() {
            if (page != "home" || isFinishing) return
            refreshHomeWeather()
            handler.postDelayed(this, 15 * 60_000L)
        }
    }

    private val clockTask = object : Runnable {
        override fun run() {
            if (page == "home" && ::clockText.isInitialized) {
                val now = Date()
                clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
                dateText.text = SimpleDateFormat("EEEE\nd MMMM", Locale.getDefault())
                    .format(now).replaceFirstChar { it.uppercase() }
                refreshHomeThemeForClock()
            }
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
        themeMode = prefs.getInt("theme_mode", 2)
        wallpaperLight = prefs.getInt("wallpaper_light", 0)
        wallpaperDark = prefs.getInt("wallpaper_dark", 0)
        lightCarousel = prefs.getBoolean("wallpaper_light_carousel", false)
        darkCarousel = prefs.getBoolean("wallpaper_dark_carousel", false)
        lightCarouselEnabledWallpapers = WallpaperCarouselPolicy.initialEnabledIndices(
            prefs.getStringSet("wallpaper_light_carousel_items", null), lightCarousel, wallpaperLight, lightWallpapers.size
        ).toMutableSet()
        darkCarouselEnabledWallpapers = WallpaperCarouselPolicy.initialEnabledIndices(
            prefs.getStringSet("wallpaper_dark_carousel_items", null), darkCarousel, wallpaperDark, darkWallpapers.size
        ).toMutableSet()
        lightCarousel = lightCarouselEnabledWallpapers.size > 1
        darkCarousel = darkCarouselEnabledWallpapers.size > 1
        carouselIntervalMinutes = prefs.getInt("wallpaper_interval", 5).let { saved ->
            WallpaperCarouselPolicy.INTERVAL_OPTIONS_MINUTES.minByOrNull { kotlin.math.abs(it - saved) } ?: 5
        }
        // Legacy per-Dock dimensions remain stored for backward compatibility but are
        // no longer read: Dock geometry is adaptive and follows the shared widget height.
        launcherScalePercent = prefs.getInt("launcher_scale_percent", 100).coerceIn(90, 110)
        RftvDesignSystem.setLauncherScalePercent(launcherScalePercent)
        screensaverTimeoutMinutes = prefs.getInt("screensaver_timeout_minutes", 15).coerceIn(0, 60)
        screensaverMode = ScreensaverDisplayPolicy.normalizeMode(
            prefs.getString("screensaver_mode", ScreensaverDisplayPolicy.DEFAULT_MODE)
        )
        screensaverBrightnessPercent = prefs.getInt(
            "screensaver_brightness_percent", ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV
        ).let { saved -> ScreensaverDisplayPolicy.BRIGHTNESS_OPTIONS.minByOrNull { kotlin.math.abs(it - saved) } ?: -1 }
        favoritePackages.addAll(prefs.getString("favorite_packages_order", "").orEmpty().split("|").filter { it.isNotBlank() })
        hiddenPackages.addAll(prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet())

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        loadInstalledApps()
        showHome()
        registerPackageChangeReceiver()
    }

    private fun registerPackageChangeReceiver() {
        if (packageReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction("android.intent.action.PACKAGE_FULLY_REMOVED")
            addDataScheme("package")
        }
        registerReceiver(packageChangeReceiver, filter)
        packageReceiverRegistered = true
    }

    private fun refreshInstalledAppsAfterPackageChange() {
        loadInstalledApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // HOME/launcher relaunch always returns to the RFTV start page.
        showHome()
    }

    override fun onResume() {
        super.onResume()
        if (returningFromAdbSettings) {
            returningFromAdbSettings = false
            if (page == "panel" && root.findViewWithTag<View>("tv-adb-connect") != null) {
                if (activePanelTitle == "ADB и разрешения") showTvAdb()
                adbFeedback = ""
                connectTvManagerAdb()
            }
        }
        val shouldRestoreCatalogReturn = CatalogReturnPolicy.shouldReturnHomeAfterAppLaunch(
            launchPending = catalogLaunchPending,
            page = page,
            activePanelTitle = activePanelTitle
        )
        catalogLaunchPending = false
        if (shouldRestoreCatalogReturn) {
            returnFocusToCatalogButton = true
            showHome()
            return
        }
        if (appDetailsPendingRefresh) {
            appDetailsPendingRefresh = false
            loadInstalledApps {
                val returnPackage = appDetailsReturnFocusPackage
                appDetailsReturnFocusPackage = null
                if (page == "home" && ::dockContent.isInitialized) {
                    dockContent.post {
                        val target = returnPackage?.let { dockContent.findViewWithTag<View>(it) }
                        if (target?.requestFocus() != true) focusFirstApp()
                    }
                }
            }
        }
        screensaverModeStatusView?.text = currentScreensaverSummary()
        if (page == "home") {
            startClock()
            resetIdleScreensaverTimer()
            handler.removeCallbacks(homeWeatherTask)
            handler.postDelayed(homeWeatherTask, 15 * 60_000L)
        }
        if (prefs.getBoolean("ota_install_pending_permission", false)) {
            val identity = runCatching {
                OtaArtifactIdentity(
                    prefs.getString("ota_pending_tag", "").orEmpty(),
                    prefs.getString("ota_pending_sha256", "").orEmpty(),
                    prefs.getLong("ota_pending_size", 0L)
                )
            }.getOrNull()
            clearPendingOtaPermission()
            if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) {
                if (identity != null && pendingOtaApk().isFile) {
                    otaStatus = "Разрешение получено · повторно проверяем APK"
                    installOta(pendingOtaApk(), identity)
                } else {
                    otaStatus = "Проверенный APK не найден. Запусти загрузку обновления повторно."
                }
            } else {
                otaStatus = "Разрешение на установку не предоставлено. Обновление отменено."
            }
            otaStatusView?.text = otaStatus
        }
    }

    override fun onPause() {
        super.onPause()
        cancelDockPress()
        dismissDockActionsOverlay(restoreFocus = true)
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(carouselTask)
        handler.removeCallbacks(idleScreensaverTask)
        handler.removeCallbacks(homeWeatherTask)
    }

    override fun onDestroy() {
        activityDestroyed = true
        cancelDockPress()
        dismissDockActionsOverlay(restoreFocus = false)
        clearSettingsViewReferences()
        tvManagerInventoryGeneration++
        settingsDetailRefresh = null
        settingsShellView = null
        settingsHeaderTextView = null
        settingsBrandTextView = null
        settingsCaptionTextView = null
        settingsSidebarView = null
        settingsContentColumnView = null
        settingsEntryFocusView = null
        settingsNavViews.clear()
        locationListenerReference?.let { listener ->
            try {
                (getSystemService(LOCATION_SERVICE) as? android.location.LocationManager)?.removeUpdates(listener)
            } catch (_: Exception) { }
            locationListenerReference = null
        }
        handler.removeCallbacksAndMessages(null)
        tvManagerAdbExecutor.shutdownNow()
        localAdbShellBridge.disconnect()
        tvManagerShellService = null
        tvManagerShellUid = -1
        tvManagerAccessMode = PackageOperationPolicy.AccessMode.NONE
        if (packageReceiverRegistered) {
            try { unregisterReceiver(packageChangeReceiver) } catch (_: IllegalArgumentException) { }
            packageReceiverRegistered = false
        }
        cancelThumbnailTasks()
        homeWallpaperTasks.cancel()
        // Drop every ImageView's drawable reference before releasing its backing Bitmap.
        // The views may still be attached to the outgoing Activity window during onDestroy.
        activeGlassBackdropView?.setImageDrawable(null)
        homeDockBackdropView?.setImageDrawable(null)
        activeGlassBackdropView = null
        homeDockBackdropView = null
        wallpaperExecutor.shutdownNow()
        synchronized(pendingWallpaperDeliveryLock) {
            pendingWallpaperBitmaps.drain().forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
        }
        appCatalogLoadTasks.close()
        pendingAppCatalogCompletion = null
        synchronized(appIconRequestLock) {
            appIconRequests.clear()
            appIconCache.evictAll()
        }
        appIconExecutor.shutdownNow()
        overlayBlurTasks.cancel()
        dockBlurTasks.cancel()
        homeBlurTasks.cancel()
        pendingBlurBitmaps.keys.toList().forEach { bitmap ->
            if (pendingBlurBitmaps.remove(bitmap) != null && !bitmap.isRecycled) bitmap.recycle()
        }
        glassBlurExecutor.shutdownNow()
        overlayBlurBitmap?.takeIf { !it.isRecycled }?.recycle()
        overlayBlurBitmap = null
        glassBackdropBitmap?.takeIf { !it.isRecycled }?.recycle()
        glassBackdropBitmap = null
        dockBackdropGeneration++
        dockGlassBackdropBitmap?.takeIf { !it.isRecycled }?.recycle()
        dockGlassBackdropBitmap = null
        otaCheckFuture?.cancel(true)
        otaReleaseFuture?.cancel(true)
        otaDownloadFuture?.cancel(true)
        otaCheckFuture = null
        otaReleaseFuture = null
        otaDownloadFuture = null
        otaConnection.getAndSet(null)?.disconnect()
        otaStatusView = null
        otaUpdateButtonView = null
        otaProgressView = null
        networkExecutor.shutdownNow()
        tvManagerExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (!appCatalogLoaded) userInteractedBeforeAppCatalogLoad = true
        resetIdleScreensaverTimer()
    }

    private fun resetIdleScreensaverTimer() {
        handler.removeCallbacks(idleScreensaverTask)
        if (screensaverTimeoutMinutes > 0 && page == "home" && !isFinishing &&
            ScreensaverDisplayPolicy.shouldLaunchManualActivity(screensaverMode, isRftvDreamSelected())
        ) handler.postDelayed(idleScreensaverTask, screensaverTimeoutMinutes * 60_000L)
    }

    private fun navigateToNestedPanel(parent: () -> Unit, open: () -> Unit) {
        panelBackStack.addLast(parent)
        open()
    }

    private fun navigateBack() {
        if (dockReorderPackage != null) {
            finishDockReorder(save = false)
            return
        }
        if (page == "home") {
            if (root.findViewWithTag<View>("rftv-control-center") != null) closeControlCenter()
            return
        }
        if (page == "panel" && !panelBackStack.isEmpty()) {
            panelBackStack.removeLast().invoke()
            return
        }
        if (page == "panel" && settingsNavigationActive && !settingsHubVisible) {
            showLauncherSettings()
            return
        }
        if (page == "panel" && activePanelTitle == "Каталог приложений") {
            returnFocusToCatalogButton = true
        }
        showHome()
    }

    override fun onBackPressed() {
        navigateBack()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isDockConfirmKey = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            event.keyCode == KeyEvent.KEYCODE_ENTER
        if (isDockConfirmKey && dockConfirmGesture.consume(event.keyCode, event.downTime, event.action == KeyEvent.ACTION_UP)) {
            return true
        }
        // A Dock action modal lives inside this Activity window. Its focus and
        // key sequence must not escape to the underlying Home controls.
        dockActionsModal?.let { return handleDockActionsModalKey(it, event) }
        if (isDockConfirmKey && handleDockConfirm(event)) return true
        if (!isDockConfirmKey && event.action == KeyEvent.ACTION_DOWN) cancelDockPress()
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_HOME) {
                if (dockReorderPackage != null) finishDockReorder(save = false)
                showHome()
                return true
            }
            if (dockReorderPackage != null) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BACK -> { finishDockReorder(save = false); return true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { moveDockReorder(-1); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { moveDockReorder(1); return true }
                    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> { finishDockReorder(save = true); return true }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
                }
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                navigateBack()
                return true
            }

            // Weather has no visible controls by design. Its focused ScrollView must
            // receive vertical DPAD so the forecast remains reachable on shorter TVs.
            if (page == "panel" && activePanelTitle == "Погода" && currentFocus is ScrollView &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
            ) return super.dispatchKeyEvent(event)

            if (page == "panel" && settingsNavigationActive && settingsHubVisible) {
                val focused = currentFocus
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT &&
                    focused != null && settingsSidebarView?.let { isDescendantOf(focused, it) } == true
                ) {
                    if (settingsEntryFocusView?.requestFocus() != true) {
                        settingsNavViews.getOrNull(settingsSelectedIndex)?.requestFocus()
                    }
                    return true
                }
                if (focused != null &&
                    settingsContentColumnView?.let { isDescendantOf(focused, it) } == true
                ) {
                    val focusDirection = when (event.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> SettingsFocusDirection.LEFT
                        KeyEvent.KEYCODE_DPAD_RIGHT -> SettingsFocusDirection.RIGHT
                        KeyEvent.KEYCODE_DPAD_UP -> SettingsFocusDirection.UP
                        KeyEvent.KEYCODE_DPAD_DOWN -> SettingsFocusDirection.DOWN
                        else -> null
                    }
                    if (focusDirection != null) {
                        val moved = moveSettingsFocusWithinDetail(focused, focusDirection)
                        if (!moved && focusDirection == SettingsFocusDirection.LEFT) {
                            if (!scrollFocusedViewport(focused, View.FOCUS_LEFT)) {
                                settingsNavViews.getOrNull(settingsSelectedIndex)?.requestFocus()
                            }
                        } else if (!moved && focusDirection == SettingsFocusDirection.UP) {
                            scrollFocusedViewport(focused, View.FOCUS_UP)
                        } else if (!moved && focusDirection == SettingsFocusDirection.DOWN) {
                            scrollFocusedViewport(focused, View.FOCUS_DOWN)
                        } else if (!moved && focusDirection == SettingsFocusDirection.RIGHT) {
                            scrollFocusedViewport(focused, View.FOCUS_RIGHT)
                        }
                        return true
                    }
                }
            }

            val direction = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
                else -> View.NO_ID
            }

            if (direction != View.NO_ID) {
                if (page == "home") {
                    val controlCenter = root.findViewWithTag<View>("rftv-control-center")
                    if (controlCenter != null) {
                        moveFocusWithin(controlCenter, direction)
                        return true
                    }

                } else if (page == "panel") {
                    moveFocusWithin(root, direction)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun cancelDockPress() {
        handler.removeCallbacks(dockLongPressTask)
        dockPress?.target?.isPressed = false
        dockPress = null
    }

    private fun dockPressTargetIsCurrent(press: DockPress): Boolean =
        !activityDestroyed && page == "home" && dockReorderPackage == null &&
            dockActionsModal == null && hasWindowFocus() &&
            press.target.isAttachedToWindow && press.target === currentFocus &&
            ::dockContent.isInitialized && isDescendantOf(press.target, dockContent)

    private fun openDockLongPress(press: DockPress) {
        if (dockPress !== press) return
        val valid = dockPressTargetIsCurrent(press)
        cancelDockPress()
        // Consume the remainder even if the tile was removed or focus changed.
        dockConfirmGesture.begin(press.keyCode, press.downTime)
        if (valid) press.target.performLongClick()
    }

    private fun handleDockConfirm(event: KeyEvent): Boolean {
        val existing = dockPress
        if (existing != null && existing.keyCode == event.keyCode &&
            existing.downTime == event.downTime) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.isLongPress || event.repeatCount > 0) openDockLongPress(existing)
                KeyEvent.ACTION_UP -> {
                    val click = !event.isCanceled && dockPressTargetIsCurrent(existing)
                    cancelDockPress()
                    if (click) existing.target.performClick()
                }
            }
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return false
        cancelDockPress()
        val target = currentFocus ?: return false
        if (page != "home" || dockReorderPackage != null || dockActionsModal != null ||
            !::dockContent.isInitialized || !isDescendantOf(target, dockContent) ||
            !target.isLongClickable || !target.isEnabled) return false
        // Own both edges of the key: never start Android's competing View long-click timer.
        onUserInteraction()
        val press = DockPress(event.keyCode, event.downTime, target)
        dockPress = press
        target.isPressed = true
        handler.postDelayed(dockLongPressTask, android.view.ViewConfiguration.getLongPressTimeout().toLong())
        return true
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelDockPress()
        // A fresh gesture is identified by its downTime, not window focus. Never
        // clear the consumed gesture merely because the dialog gained/lost focus.
        if (hasWindowFocus) {
            if (pendingDockDialogFocusTag != null && ::root.isInitialized) {
                root.post { restorePendingDockDialogFocus() }
            }
        }
    }

    private fun restorePendingDockDialogFocus() {
        val tag = pendingDockDialogFocusTag ?: return
        if (page != "home" || isFinishing || isDestroyed || !hasWindowFocus() ||
            !::dockContent.isInitialized
        ) {
            if (page != "home" || isFinishing || isDestroyed) pendingDockDialogFocusTag = null
            return
        }
        val target = dockContent.findViewWithTag<View>(tag)
        if (target != null && target.isShown && target.isFocusable && target.requestFocus()) {
            pendingDockDialogFocusTag = null
            return
        }
        focusFirstApp()
        pendingDockDialogFocusTag = null
    }

    private fun moveFocusWithin(container: View, direction: Int) {
        val focused = currentFocus
        // The catalog grid has explicit non-wrapping neighbours. In particular, a
        // self neighbour is a boundary, not a request to scroll away from focus.
        if (page == "panel" && activePanelTitle == "Каталог приложений" && focused?.parent is GridLayout) {
            val nextId = when (direction) {
                View.FOCUS_LEFT -> focused.nextFocusLeftId
                View.FOCUS_RIGHT -> focused.nextFocusRightId
                View.FOCUS_UP -> focused.nextFocusUpId
                View.FOCUS_DOWN -> focused.nextFocusDownId
                else -> View.NO_ID
            }
            val target = if (nextId == View.NO_ID) focused else container.findViewById<View>(nextId) ?: focused
            if (target.parent === focused.parent && target.requestFocus()) {
                target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
            }
            return
        }
        if (focused == null || !isDescendantOf(focused, container)) {
            requestFirstFocusable(container)
            return
        }
        val next = focused.focusSearch(direction)
        if (next != null && next !== focused && isDescendantOf(next, container) && next.requestFocus()) return
        scrollFocusedViewport(focused, direction)
        // Consume boundary movement so focus cannot escape the active surface.
    }

    private fun scrollFocusedViewport(focused: View, direction: Int): Boolean {
        if (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) {
            var viewport: ScrollView? = focused as? ScrollView
            var ancestor: View? = focused
            while (viewport == null && ancestor != null) {
                ancestor = ancestor.parent as? View
                if (ancestor is ScrollView) viewport = ancestor
            }
            val scroll = viewport ?: return false
            val content = scroll.getChildAt(0) ?: return false
            val maximum = (content.height - scroll.height).coerceAtLeast(0)
            if (maximum == 0) return false
            val step = (scroll.height * 0.68f).toInt().coerceAtLeast(dp(48))
            val delta = if (direction == View.FOCUS_DOWN) step else -step
            val nextY = (scroll.scrollY + delta).coerceIn(0, maximum)
            if (nextY == scroll.scrollY) return false
            scroll.scrollTo(0, nextY)
            return true
        }
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) {
            var viewport: HorizontalScrollView? = focused as? HorizontalScrollView
            var ancestor: View? = focused
            while (viewport == null && ancestor != null) {
                ancestor = ancestor.parent as? View
                if (ancestor is HorizontalScrollView) viewport = ancestor
            }
            val scroll = viewport ?: return false
            val content = scroll.getChildAt(0) ?: return false
            val maximum = (content.width - scroll.width).coerceAtLeast(0)
            if (maximum == 0) return false
            val step = (scroll.width * 0.68f).toInt().coerceAtLeast(dp(48))
            val delta = if (direction == View.FOCUS_RIGHT) step else -step
            val nextX = (scroll.scrollX + delta).coerceIn(0, maximum)
            if (nextX == scroll.scrollX) return false
            scroll.scrollTo(nextX, 0)
            return true
        }
        return false
    }

    private fun moveSettingsFocusWithinDetail(
        focused: View,
        direction: SettingsFocusDirection
    ): Boolean {
        val container = settingsContentColumnView ?: return false
        val androidDirection = when (direction) {
            SettingsFocusDirection.LEFT -> View.FOCUS_LEFT
            SettingsFocusDirection.RIGHT -> View.FOCUS_RIGHT
            SettingsFocusDirection.UP -> View.FOCUS_UP
            SettingsFocusDirection.DOWN -> View.FOCUS_DOWN
        }
        val targets = mutableListOf<View>()
        fun collect(view: View) {
            val isScrollContainer = view is ScrollView || view is HorizontalScrollView
            if (view !== container && !isScrollContainer && view.isFocusable && view.isEnabled &&
                view.visibility == View.VISIBLE && view.isShown
            ) targets += view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) collect(view.getChildAt(index))
            }
        }
        collect(container)
        val currentIndex = targets.indexOf(focused)
        val policyTarget = if (currentIndex >= 0) {
            val bounds = targets.map { view ->
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                FocusBounds(location[0], location[1], location[0] + view.width, location[1] + view.height)
            }
            SettingsFocusNavigationPolicy.nearestIndex(currentIndex, bounds, direction)
                ?.let { targets.getOrNull(it) }
        } else null
        val target = policyTarget ?: focused.focusSearch(androidDirection)?.takeIf {
            it !== focused && it !is ScrollView && it !is HorizontalScrollView &&
                isDescendantOf(it, container) && it.isFocusable && it.isEnabled &&
                it.visibility == View.VISIBLE && it.isShown
        } ?: return false

        var ancestor: View? = target
        while (ancestor != null && ancestor !== container) {
            when (ancestor) {
                is ScrollView -> {
                    val rect = Rect(0, 0, target.width, target.height)
                    ancestor.offsetDescendantRectToMyCoords(target, rect)
                    val top = ancestor.scrollY + dp(12)
                    val bottom = ancestor.scrollY + ancestor.height - dp(12)
                    when {
                        rect.top < top -> ancestor.scrollTo(0, (rect.top - dp(12)).coerceAtLeast(0))
                        rect.bottom > bottom -> ancestor.scrollTo(0, (rect.bottom - ancestor.height + dp(12)).coerceAtLeast(0))
                    }
                }
                is HorizontalScrollView -> {
                    val rect = Rect(0, 0, target.width, target.height)
                    ancestor.offsetDescendantRectToMyCoords(target, rect)
                    val left = ancestor.scrollX + dp(12)
                    val right = ancestor.scrollX + ancestor.width - dp(12)
                    when {
                        rect.left < left -> ancestor.scrollTo((rect.left - dp(12)).coerceAtLeast(0), 0)
                        rect.right > right -> ancestor.scrollTo((rect.right - ancestor.width + dp(12)).coerceAtLeast(0), 0)
                    }
                }
            }
            ancestor = ancestor.parent as? View
        }
        if (!target.requestFocus()) {
            target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
            return target.requestFocus()
        }
        target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
        return true
    }

    private fun isDescendantOf(view: View, container: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === container) return true
            current = current.parent as? View
        }
        return false
    }

    private fun requestFirstFocusable(container: View): Boolean {
        if (container.visibility != View.VISIBLE || !container.isEnabled) return false
        if (container.isFocusable && container.requestFocus()) return true
        if (container is ViewGroup) {
            for (index in 0 until container.childCount) {
                if (requestFirstFocusable(container.getChildAt(index))) return true
            }
        }
        return false
    }

    private fun loadInstalledApps(onLoaded: (() -> Unit)? = null) {
        if (activityDestroyed) return
        if (onLoaded != null) pendingAppCatalogCompletion = onLoaded

        // PackageManager and app resource reads use only the application context on a worker.
        val appContext = applicationContext
        val appPackageManager = appContext.packageManager
        val ownPackageName = appContext.packageName
        val loader = AppCatalogLoader(object : AppCatalogLoader.Source<
            ApplicationInfo, android.graphics.drawable.Drawable, Intent
        > {
            override fun installedApplications(): List<ApplicationInfo> =
                appPackageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                    .filter { it.packageName != ownPackageName }

            override fun packageName(application: ApplicationInfo): String = application.packageName

            override fun launchIntent(application: ApplicationInfo): Intent? =
                appPackageManager.getLeanbackLaunchIntentForPackage(application.packageName)
                    ?: appPackageManager.getLaunchIntentForPackage(application.packageName)

            override fun label(application: ApplicationInfo): String =
                appPackageManager.getApplicationLabel(application).toString()

            override fun icon(application: ApplicationInfo): android.graphics.drawable.Drawable =
                appPackageManager.getApplicationIcon(application)
        })

        val activityReference = WeakReference(this)
        appCatalogLoadTasks.submit(
            load = {
                loader.load().map { entry ->
                    TvApp(
                        entry.label,
                        entry.packageName,
                        entry.icon ?: (appPackageManager.defaultActivityIcon.constantState
                            ?.newDrawable(appContext.resources)?.mutate()
                            ?: appPackageManager.defaultActivityIcon),
                        entry.launchIntent
                    )
                }
            },
            onResult = { loadedApps ->
                activityReference.get()?.applyInstalledAppsResult(loadedApps)
            },
            onFailure = { error ->
                activityReference.get()?.onInstalledAppsLoadFailure(error)
            }
        )
    }

    private fun applyInstalledAppsResult(loadedApps: List<TvApp>) {
        if (activityDestroyed) return

        // Capture the current focus at delivery time, not request time: the user may
        // navigate while PackageManager is reading the inventory.
        val previousApps = installedApps.toList()
        val previousAvailable = previousApps.map { it.packageName }.toSet()
        val previousFavoriteOrder = favoritePackages.toList()
        val previousDockOrder = favoritePackages.filter {
            it !in hiddenPackages && it in previousAvailable
        }
        val previousCatalogOrder = previousApps.filter { it.packageName !in hiddenPackages }
            .map { it.packageName }
        val focusedView = currentFocus
        val focusedPackage = if (page == "panel" && activePanelTitle == "Все приложения") {
            appDetailsReturnFocusPackage ?: (focusedView?.tag as? String)
        } else focusedView?.tag as? String
        val wasHome = page == "home"
        // Android may assign default focus to the placeholder All Apps tile before
        // PackageManager finishes. Prefer the first favorite unless the user already
        // interacted with Home while the initial inventory was loading.
        val shouldFocusInitialDock = AppCatalogPolicy.shouldFocusInitialDock(
            wasHome = wasHome,
            previousInventoryEmpty = previousApps.isEmpty(),
            userInteractedBeforeLoad = userInteractedBeforeAppCatalogLoad
        )
        val focusWasInDock = wasHome && focusedView != null &&
            ::dockContent.isInitialized && isDescendantOf(focusedView, dockContent)
        val catalogWasVisible = page == "panel" && activePanelTitle == "Каталог приложений"
        val installedAppsWereVisible = page == "panel" && activePanelTitle == "Все приложения"
        val hiddenAppsWereVisible = page == "panel" && activePanelTitle == "Скрытые приложения"
        val previousCatalogFocus = catalogFocusedPackage ?: focusedPackage

        installedApps.clear()
        installedApps.addAll(loadedApps)
        appCatalogLoaded = true
        val available = installedApps.map { it.packageName }.toSet()
        favoritePackages.clear()
        favoritePackages.addAll(
            AppCatalogPolicy.retainedFavorites(previousFavoriteOrder, hiddenPackages, available)
        )
        hiddenPackages.retainAll(available)
        if (AppCatalogPolicy.shouldSeedDefaultFavorites(
                favoritesEmpty = favoritePackages.isEmpty(),
                initialized = prefs.getBoolean("favorites_initialized", false)
            )) {
            installedApps.filter { it.packageName !in hiddenPackages }.take(7)
                .forEach { favoritePackages.add(it.packageName) }
        }
        persistAppLists()

        if (wasHome && ::dockContent.isInitialized) {
            buildDockContent()
            if (shouldFocusInitialDock) {
                // The temporary All Apps-only row may already hold programmatic default
                // focus. That is not user navigation: once the first inventory arrives,
                // move to the first favorite. onUserInteraction() disables this path as
                // soon as the user actually operates the Home screen during loading.
                dockContent.post { focusFirstApp() }
            } else if (focusWasInDock) {
                // Preserve an intentional Dock selection across asynchronous catalog
                // refreshes, including a user-selected All Apps tile.
                dockContent.post {
                    val availableDockOrder = favoritePackages.filter { it !in hiddenPackages }
                    val targetTag = if (focusedPackage == CatalogReturnPolicy.ALL_APPS_DOCK_TAG) {
                        CatalogReturnPolicy.ALL_APPS_DOCK_TAG
                    } else {
                        AppCatalogPolicy.resolveFocusPackage(
                            focusedPackage, previousDockOrder, availableDockOrder
                        )
                    }
                    val target = targetTag?.let { dockContent.findViewWithTag<View>(it) }
                    if (target?.requestFocus() != true) focusFirstApp()
                }
            }
        } else if (catalogWasVisible) {
            val availableCatalogOrder = installedApps.filter { it.packageName !in hiddenPackages }
                .map { it.packageName }
            catalogFocusedPackage = AppCatalogPolicy.resolveFocusPackage(
                previousCatalogFocus, previousCatalogOrder, availableCatalogOrder
            )
            showAppCatalog()
        } else if (installedAppsWereVisible) {
            showInstalledAppsTable(focusedPackage)
        } else if (hiddenAppsWereVisible) {
            showHiddenAppsPage()
        }

        val completion = pendingAppCatalogCompletion
        pendingAppCatalogCompletion = null
        completion?.invoke()
    }

    private fun onInstalledAppsLoadFailure(error: Exception) {
        pendingAppCatalogCompletion = null
        if (!activityDestroyed) {
            android.util.Log.w("RFTVApps", "Installed app inventory refresh failed; retaining previous catalog", error)
            if (!appCatalogLoaded) {
                appCatalogLoaded = true
                if (AppCatalogPolicy.shouldFocusInitialDock(
                        wasHome = page == "home",
                        previousInventoryEmpty = true,
                        userInteractedBeforeLoad = userInteractedBeforeAppCatalogLoad
                    ) && ::dockContent.isInitialized
                ) {
                    dockContent.post { focusFirstApp() }
                }
            }
        }
    }

    private fun isDarkTheme(): Boolean {
        if (themeMode == 1) return true
        if (themeMode == 0) return false
        val hour = homeThemeHourProvider()
        return hour >= 19 || hour < 7
    }

    internal fun refreshHomeThemeForClock() {
        if (page != "home" || !::root.isInitialized || !::wallpaperView.isInitialized) return
        val dark = isDarkTheme()
        if (lastHomeDarkTheme == dark) {
            applyWallpaper()
            return
        }
        val center = root.findViewWithTag<View>("rftv-control-center")
        if (center != null) {
            controlCenterFocusRestoreTag = (currentFocus?.tag as? String)
                ?: controlCenterFocusRestoreTag
            // Follow the same stale-backdrop rule as the explicit theme control.
            controlCenterWallpaperRefreshPending = true
            wallpaperView.setImageDrawable(null)
            wallpaperBitmapSelectionKey = null
            invalidateDockGlassBackdrop()
        }
        applyWallpaper()
        refreshHomeThemeSurfaces()
        if (center != null) showControlCenter()
    }

    private fun refreshHomeThemeSurfaces() {
        val dark = isDarkTheme()
        lastHomeDarkTheme = dark
        if (::dock.isInitialized) {
            val dockMaterial = RftvDesignSystem.dockSurface(this, dark)
            dock.background = RftvDesignSystem.dockOutlineSurface(this)
            if (dock.childCount > 1) dock.getChildAt(1).background = dockMaterial
        }
        // Retheme the real focused tile in place. Rebuilding the Dock would
        // detach its View, lose focus or invalidate an in-progress OK gesture.
        if (::dockContent.isInitialized) {
            val scroll = dockContent.getChildAt(0) as? HorizontalScrollView
            val row = scroll?.getChildAt(0) as? ViewGroup
            if (row != null) for (index in 0 until row.childCount) {
                val tile = row.getChildAt(index)
                val frame = tile.findViewWithTag<View>("rftv-app-icon-frame")
                if (frame != null) setAppIconFocused(frame, tile.isFocused)
                val iconGroup = (tile as? ViewGroup)?.getChildAt(0) as? ViewGroup
                (iconGroup?.getChildAt(0) as? RftvControlIconView)?.setTint(
                    if (tile.isFocused) RftvDesignSystem.focusedText(dark)
                    else RftvDesignSystem.primaryText(dark)
                )
            }
        }
        val colors = RftvDesignSystem.homeWeatherPillColors(dark)
        val weatherPill = root.findViewWithTag<View>("rftv-home-weather-pill")
        val weatherFocused = weatherPill?.isFocused == true
        weatherPill?.background =
            RftvDesignSystem.homeActionSurface(this, focused = weatherFocused, dark = dark)
        val weatherTextColor = if (weatherFocused) colors.focusedText else colors.restingText
        if (::homeWeatherText.isInitialized) homeWeatherText.setTextColor(weatherTextColor)
        root.findViewWithTag<RftvControlIconView>("rftv-home-weather-icon")?.setTint(weatherTextColor)
        root.findViewWithTag<TextView>("rftv-control-center-trigger")?.let { button ->
            button.background = RftvDesignSystem.homeActionSurface(this, focused = button.isFocused, dark = dark)
            button.setTextColor(if (button.isFocused) colors.focusedText else colors.restingText)
        }
        dockTooltip?.let { tooltip ->
            val tooltipColors = RftvDesignSystem.dockTooltipColors(dark)
            tooltip.background = DockTooltipDrawable(this, tooltip.paint.measureText(tooltip.text?.toString().orEmpty()), tooltipColors)
            tooltip.setTextColor(tooltipColors.text)
        }
        dockReorderHint?.let { hint ->
            hint.setTextColor(RftvDesignSystem.primaryText(dark))
            hint.background = RftvDesignSystem.cardSurface(this, dark)
        }
        dockActionsModal?.let { modal ->
            val panel = modal.overlay.getChildAt(0) as? ViewGroup
            panel?.background = getDrawable(if (dark) R.drawable.rftv_dialog_glass else R.drawable.rftv_dialog_glass_light)
            (panel?.getChildAt(0) as? TextView)?.setTextColor(RftvDesignSystem.primaryText(dark))
            modal.actions.forEach { action ->
                action.background = RftvDesignSystem.interactiveSurface(this, action.isFocused, RftvDesignSystem.Radius.BUTTON, dark)
                (action as? TextView)?.setTextColor(
                    if (action.isFocused) RftvDesignSystem.focusedText(dark) else RftvDesignSystem.primaryText(dark)
                )
            }
        }
    }

    private fun applyWallpaper() {
        if (!::wallpaperView.isInitialized) return
        val dark = isDarkTheme()
        val palette = if (dark) darkWallpapers else lightWallpapers
        val index = (if (dark) wallpaperDark else wallpaperLight).coerceIn(0, palette.lastIndex)
        val selectionKey = WallpaperImageUrls.selectionKey(dark, index)
        if (wallpaperBitmapSelectionKey == selectionKey && wallpaperView.drawable != null) {
            if (requestedWallpaperKey != selectionKey) {
                requestedWallpaperKey = selectionKey
                homeWallpaperTasks.cancel()
                wallpaperView.tag = WallpaperImageUrls.cacheKey(dark, index, false)
            }
            lastAppliedWallpaperKey = selectionKey
            setActiveGlassBackdropKey(selectionKey)
            wallpaperView.visibility = View.VISIBLE
            (wallpaperView.drawable as? BitmapDrawable)?.bitmap?.let(::refreshDockGlassBackdrop)
            refreshGlassBackdrop()
            return
        }
        if (requestedWallpaperKey != selectionKey) {
            requestedWallpaperKey = selectionKey
            homeWallpaperTasks.cancel()
            invalidateDockGlassBackdrop()
            wallpaperBitmapSelectionKey = null
            lastAppliedWallpaperKey = selectionKey
            setActiveGlassBackdropKey(selectionKey)
            // Invalidate any result for the old selection, even if the new key is cooling down.
            wallpaperView.tag = WallpaperImageUrls.cacheKey(dark, index, false)
            wallpaperFallbackAttempted.remove(selectionKey)
            wallpaperView.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (dark) intArrayOf(0xFF080B11.toInt(), 0xFF141923.toInt(), 0xFF090C12.toInt())
                else intArrayOf(0xFF20252D.toInt(), 0xFF303943.toInt(), 0xFF171C23.toInt())
            )
        }
        wallpaperView.visibility = View.VISIBLE
        loadPhoto(index, dark, wallpaperView)
        refreshGlassBackdrop()
    }

    private fun loadPhoto(index: Int, dark: Boolean, target: ImageView, thumbnail: Boolean = false) {
        val photos = if (dark) WallpaperCatalog.darkPhotos else WallpaperCatalog.lightPhotos
        val safeIndex = index.coerceIn(0, photos.lastIndex)
        val photo = photos[safeIndex]
        val isHomeTarget = target === wallpaperView
        val tag = WallpaperImageUrls.cacheKey(dark, safeIndex, thumbnail)
        if (target.tag == tag && target.drawable != null &&
            (target !== wallpaperView || wallpaperBitmapSelectionKey == WallpaperImageUrls.selectionKey(dark, safeIndex))
        ) return
        // A cooldown must not retag the ImageView and reject an in-flight temporary
        // fallback. The Home selection itself invalidates stale requests in applyWallpaper.
        if (!wallpaperRetryPolicy.canAttempt(tag, SystemClock.elapsedRealtime())) return
        // Keep the currently visible wallpaper until the next cached/downloaded
        // image is ready. This avoids a blank frame when the user changes photos.
        target.tag = tag
        val requestKey = "$tag@${System.identityHashCode(target)}"
        if (!wallpaperLoadingKeys.add(requestKey)) return
        val activeConnection = AtomicReference<HttpURLConnection?>()
        val taskSlot = if (target === wallpaperView) homeWallpaperTasks else synchronized(thumbnailTaskLock) {
            thumbnailTasks[target] ?: LatestTaskSlot(wallpaperExecutor).also { thumbnailTasks[target] = it }
        }

        val directory = File(filesDir, "wallpapers")
        val fullFile = File(directory, WallpaperImageUrls.cacheFileName(dark, safeIndex, false))
        val previewFile = File(directory, WallpaperImageUrls.cacheFileName(dark, safeIndex, true))
        val fullUrl = photo.imageUrl
        val previewUrl = WallpaperImageUrls.thumbnailUrl(photo.imageUrl)

        fun decode(file: File, sampleSize: Int): Bitmap? {
            if (!file.exists() || file.length() <= 10_000L) return null
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                inSampleSize = sampleSize
            }
            return BitmapFactory.decodeFile(file.absolutePath, options)
        }

        fun fetch(file: File, address: String, maxBytes: Long, sampleSize: Int): Bitmap? {
            decode(file, sampleSize)?.let { return it }
            if (file.exists()) file.delete()

            var connection: HttpURLConnection? = null
            var tempFile: File? = null
            try {
                connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    useCaches = true
                    setRequestProperty("User-Agent", "RFTV-Launcher/0.7")
                    setRequestProperty("Accept", "image/jpeg,image/*;q=0.8,*/*;q=0.5")
                }
                activeConnection.set(connection)
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Wallpaper request cancelled")
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Wallpaper HTTP ${connection.responseCode}")
                }
                val contentType = connection.contentType.orEmpty()
                if (contentType.isNotBlank() && !contentType.startsWith("image/", ignoreCase = true)) {
                    throw IllegalStateException("Wallpaper returned non-image content: $contentType")
                }
                val part = File(directory, file.name + ".part")
                tempFile = part
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("Wallpaper request cancelled")
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > maxBytes) throw IllegalStateException("Wallpaper exceeds size limit")
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (part.length() <= 10_000L) throw IllegalStateException("Wallpaper response is empty")
                if (file.exists()) file.delete()
                if (!part.renameTo(file)) throw IllegalStateException("Could not commit wallpaper cache")
                return decode(file, sampleSize) ?: run {
                    file.delete()
                    throw IllegalStateException("Wallpaper bitmap decode failed: $address")
                }
            } finally {
                tempFile?.takeIf { it.exists() }?.delete()
                activeConnection.compareAndSet(connection, null)
                connection?.disconnect()
            }
        }

        fun finish(bitmap: Bitmap?, completed: Boolean, failure: Boolean = false) {
            if (Thread.currentThread().isInterrupted) {
                bitmap?.takeIf { !it.isRecycled }?.recycle()
                return
            }
            postWallpaperBitmaps(listOfNotNull(bitmap)) {
                if (completed) wallpaperLoadingKeys.remove(requestKey)
                if (target.tag != tag || (isHomeTarget && target !== wallpaperView)) {
                    bitmap?.recycle()
                    return@postWallpaperBitmaps
                }
                if (bitmap != null) {
                    wallpaperRetryPolicy.recordSuccess(tag)
                    if (target === wallpaperView) {
                        val displayedKey = WallpaperImageUrls.selectionKey(dark, safeIndex)
                        // Blur keys follow the actually visible image. A fallback is not the
                        // user's wallpaper selection and must never mutate preferences.
                        lastAppliedWallpaperKey = displayedKey
                        setActiveGlassBackdropKey(displayedKey)
                        if (displayedKey == requestedWallpaperKey) {
                            wallpaperFallbackAttempted.remove(displayedKey)
                            prefs.edit().remove("wallpaper_last_error").apply()
                        }
                    }
                    if (!thumbnail && target === wallpaperView && target.drawable == null) {
                        target.alpha = 0f
                        target.setImageBitmap(bitmap)
                        target.animate().alpha(1f)
                            .setDuration(RftvDesignSystem.Motion.HOME_FADE_DURATION_MS)
                            .start()
                    } else {
                        target.setImageBitmap(bitmap)
                    }
                    target.contentDescription = "${photo.title} — ${photo.author}"
                    if (target === wallpaperView) {
                        wallpaperBitmapSelectionKey = WallpaperImageUrls.selectionKey(dark, safeIndex)
                        if (page == "home") refreshDockGlassBackdrop(bitmap)
                        refreshGlassBackdrop()
                        if (completed && controlCenterWallpaperRefreshPending) {
                            val controlCenterOpen = page == "home" &&
                                root.findViewWithTag<View>("rftv-control-center") != null
                            controlCenterWallpaperRefreshPending = false
                            if (controlCenterOpen) {
                                handler.post {
                                    if (!activityDestroyed && page == "home" &&
                                        root.findViewWithTag<View>("rftv-control-center") != null
                                    ) showControlCenter()
                                }
                            } else {
                                controlCenterFocusRestoreTag = null
                            }
                        }
                    }
                } else if (failure) {
                    wallpaperRetryPolicy.recordFailure(tag, SystemClock.elapsedRealtime())
                    target.contentDescription = "Не удалось загрузить обои: ${photo.title}"
                    if (target === wallpaperView && page == "home") {
                        val selectedIndex = (if (dark) wallpaperDark else wallpaperLight).coerceIn(0, photos.lastIndex)
                        val selectedKey = WallpaperImageUrls.selectionKey(dark, selectedIndex)
                        if (safeIndex == selectedIndex && requestedWallpaperKey == selectedKey &&
                            target.drawable == null && wallpaperFallbackAttempted.add(selectedKey)) {
                            android.util.Log.w("RFTVWallpaper", "Primary wallpaper failed; showing temporary fallback. selected=$selectedKey")
                            loadPhoto((safeIndex + 1) % photos.size, dark, target)
                        } else if (safeIndex == selectedIndex && wallpaperRetryPolicy.isExhausted(tag)) {
                            android.util.Log.e("RFTVWallpaper", "Wallpaper retries exhausted; keeping preference. selected=$selectedKey")
                            Toast.makeText(this, "Не удалось загрузить выбранные обои. Попробуйте выбрать их повторно.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }

        taskSlot.submit(
            onDiscardBeforeStart = { wallpaperLoadingKeys.remove(requestKey) },
            onCancel = {
                wallpaperLoadingKeys.remove(requestKey)
                activeConnection.getAndSet(null)?.disconnect()
            }
        ) {
            var previewShown = false
            try {
                directory.mkdirs()
                if (thumbnail) {
                    // Derive picker thumbnails from the bundled full image. No second
                    // network request and no blank thumbnails on an offline TV.
                    val cachedThumbSource = decode(fullFile, 4)
                    if (cachedThumbSource != null) {
                        finish(cachedThumbSource, completed = true)
                        return@submit
                    }
                    if (restoreBundledWallpaper(fullFile, dark, safeIndex)) {
                        val bundledPreview = decode(fullFile, 4)
                        if (bundledPreview != null) {
                            finish(bundledPreview, completed = true)
                            return@submit
                        }
                    }
                    val preview = fetch(previewFile, previewUrl, 8L * 1024L * 1024L, 1)
                    finish(preview, completed = true, failure = preview == null)
                } else {
                    // The full-resolution photograph is packaged in the APK and copied
                    // into the same cache used by the carousel and screensaver.
                    val cachedFull = decode(fullFile, 2)
                    if (cachedFull != null) {
                        finish(cachedFull, completed = true)
                        return@submit
                    }
                    if (restoreBundledWallpaper(fullFile, dark, safeIndex)) {
                        val bundled = decode(fullFile, 2)
                        if (bundled != null) {
                            finish(bundled, completed = true)
                            return@submit
                        }
                    }

                    val cachedPreview = decode(previewFile, 1)
                    if (cachedPreview != null) {
                        previewShown = true
                        finish(cachedPreview, completed = false)
                    }
                    val full = try {
                        fetch(fullFile, fullUrl, 24L * 1024L * 1024L, 2)
                    } catch (error: Exception) {
                        if (error is InterruptedException || Thread.currentThread().isInterrupted) throw error
                        android.util.Log.w("RFTVWallpaper", "Full wallpaper fallback failed for ${photo.imageUrl}", error)
                        prefs.edit().putString("wallpaper_last_error", error.message ?: error.javaClass.simpleName).apply()
                        null
                    }
                    finish(full, completed = true, failure = full == null && !previewShown)
                }
            } catch (error: Exception) {
                if (error is InterruptedException || Thread.currentThread().isInterrupted) {
                    Thread.currentThread().interrupt()
                    return@submit
                }
                android.util.Log.w("RFTVWallpaper", "Wallpaper load failed for ${photo.imageUrl}", error)
                prefs.edit().putString("wallpaper_last_error", error.message ?: error.javaClass.simpleName).apply()
                finish(null, completed = true, failure = !previewShown)
            }
        }
    }

    private fun cancelThumbnailTasks() {
        val pending = synchronized(thumbnailTaskLock) {
            thumbnailTasks.values.toList().also { thumbnailTasks.clear() }
        }
        pending.forEach { it.cancel() }
    }

    private fun postWallpaperBitmaps(bitmaps: List<Bitmap>, action: () -> Unit) {
        synchronized(pendingWallpaperDeliveryLock) {
            if (activityDestroyed || !pendingWallpaperBitmaps.registerAll(bitmaps)) {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                return
            }
            val posted = handler.post {
                val ownsResources = synchronized(pendingWallpaperDeliveryLock) {
                    pendingWallpaperBitmaps.takeAll(bitmaps)
                }
                if (!ownsResources) return@post
                if (activityDestroyed) {
                    bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    return@post
                }
                action()
            }
            if (!posted && pendingWallpaperBitmaps.takeAll(bitmaps)) {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    /**
     * Restores a packaged photograph to the normal on-device wallpaper cache.
     * The build downloads and verifies the 20 real Unsplash photos once; playback
     * on the TV is then offline-safe and no longer depends on the TV's DNS/TLS path.
     */
    private fun restoreBundledWallpaper(file: File, dark: Boolean, index: Int): Boolean {
        val part = File(file.parentFile, file.name + ".asset.part")
        return try {
            assets.open(WallpaperImageUrls.assetPath(dark, index)).use { input ->
                FileOutputStream(part).use { output -> input.copyTo(output) }
            }
            if (part.length() <= 10_000L) throw IllegalStateException("Bundled wallpaper asset is empty")
            if (file.exists()) file.delete()
            if (!part.renameTo(file)) throw IllegalStateException("Could not restore bundled wallpaper")
            true
        } catch (error: Exception) {
            part.delete()
            android.util.Log.w("RFTVWallpaper", "Bundled wallpaper unavailable: ${WallpaperImageUrls.assetPath(dark, index)}", error)
            false
        }
    }

    private fun showHome() {
        dismissDockActionsOverlay(restoreFocus = false)
        clearSettingsViewReferences()
        panelBackStack.clear()
        cancelThumbnailTasks()
        homeWallpaperTasks.cancel()
        activeGlassBackdropView = null
        setActiveGlassBackdropKey(null)
        invalidateDockGlassBackdrop()
        homeDockBackdropView = null
        wallpaperBitmapSelectionKey = null
        dockTooltip = null
        screensaverModeStatusView = null
        otaStatusView = null
        otaUpdateButtonView = null
        settingsNavigationActive = false
        settingsHubVisible = false
        settingsSelectedIndex = 0
        settingsReturnFocusTag = null
        settingsSidebarScrollY = 0
        settingsDetailScrollY = 0
        page = "home"
        activePanelTitle = ""
        releaseOverlayBackdrop()
        root = FrameLayout(this).apply {
            setBackgroundColor(RftvDesignSystem.ColorTokens.HOME_BACKDROP)
            clipChildren = false
            clipToPadding = false
            isFocusableInTouchMode = true
        }

        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(RftvDesignSystem.ColorTokens.WALLPAPER_FALLBACK)
            contentDescription = "Фотографические обои RFTV"
        }
        lastAppliedWallpaperKey = null
        requestedWallpaperKey = null
        root.addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
        // A restrained edge gradient keeps white tvOS-style typography readable without
        // tinting the photograph into a flat blue background.
        root.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(RftvDesignSystem.ColorTokens.HOME_EDGE_GRADIENT_TOP, RftvDesignSystem.ColorTokens.HOME_EDGE_GRADIENT_UPPER_MID, RftvDesignSystem.ColorTokens.HOME_EDGE_GRADIENT_LOWER_MID, RftvDesignSystem.ColorTokens.HOME_EDGE_GRADIENT_BOTTOM)
            )
            isFocusable = false
        }, FrameLayout.LayoutParams(-1, -1))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(RftvDesignSystem.Spacing.HOME_TOP_HORIZONTAL_INSET), dp(RftvDesignSystem.Spacing.HOME_TOP_INSET), dp(RftvDesignSystem.Spacing.HOME_TOP_HORIZONTAL_INSET), 0)
            clipChildren = false
            clipToPadding = false
        }

        val weatherPillColors = RftvDesignSystem.homeWeatherPillColors(isDarkTheme())
        val weatherIcon = RftvControlIconView(this, "weather").apply {
            tag = "rftv-home-weather-icon"
            setTint(weatherPillColors.restingText)
        }
        val weatherPill = LinearLayout(this).apply {
            tag = "rftv-home-weather-pill"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = RftvDesignSystem.homeActionSurface(
                this@MainActivity, focused = false, dark = isDarkTheme()
            )
            setPadding(dp(18), dp(8), dp(22), dp(8))
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            contentDescription = "Погода. OK — прогноз"
            setOnClickListener { showWeather() }
            setOnFocusChangeListener { view, focused ->
                val colors = RftvDesignSystem.homeWeatherPillColors(isDarkTheme())
                view.background = RftvDesignSystem.homeActionSurface(
                    this@MainActivity, focused, isDarkTheme()
                )
                val textColor = if (focused) colors.focusedText else colors.restingText
                homeWeatherText.setTextColor(textColor)
                weatherIcon.setTint(textColor)
                RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
            }
        }
        homeWeatherText = TextView(this).apply {
            text = RftvWeatherRepository.selectedLocation(this@MainActivity).name + "\nПолучаем погоду…"
            textSize = sp(RftvDesignSystem.Size.HOME_WEATHER_TEXT_SP)
            setTextColor(weatherPillColors.restingText)
            // Match the Home clock face; the glass pill needs almost no text halo.
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.01f
            includeFontPadding = false
            maxWidth = dp(220)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setShadowLayer(dp(1).toFloat(), 0f, dp(1).toFloat(),
                RftvDesignSystem.ColorTokens.HOME_WEATHER_SHADOW)
            isFocusable = false
        }
        weatherPill.addView(weatherIcon, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            rightMargin = dp(12)
        })
        weatherPill.addView(homeWeatherText, LinearLayout.LayoutParams(-2, -2))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(weatherPill, LinearLayout.LayoutParams(-2, dp(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT)).apply {
            rightMargin = dp(12)
        })
        top.addView(homeGlassActionButton("⚙") { showControlCenter() }.apply {
            tag = "rftv-control-center-trigger"
        }, LinearLayout.LayoutParams(dp(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT),
            dp(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT)))
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        // Compact iOS-inspired clock lockup: light system sans-serif, with weekday/date
        // in a two-line column. Keep it in the upper-left safe area, clear of top actions.
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = false
            clipChildren = false
            clipToPadding = false
        }
        clockText = TextView(this).apply {
            tag = "rftv-home-clock"
            text = "09:41"
            textSize = sp(RftvDesignSystem.Size.HOME_CLOCK_TEXT_SP)
            letterSpacing = -0.035f
            setTextColor(0xFFF9FBFF.toInt())
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            includeFontPadding = false
            // Keep the digits crisp over photography without a heavy halo.
            setShadowLayer(dp(4).toFloat(), 0f, dp(1).toFloat(), 0x88000000.toInt())
        }
        dateText = TextView(this).apply {
            textSize = sp(RftvDesignSystem.Size.HOME_DATE_TEXT_SP)
            letterSpacing = 0.015f
            setTextColor(RftvDesignSystem.ColorTokens.HOME_DATE_TEXT)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            includeFontPadding = false
            maxLines = 2
            setLineSpacing(dp(2).toFloat(), 1f)
            setShadowLayer(4f, 0f, dp(1).toFloat(), RftvDesignSystem.ColorTokens.HOME_DATE_SHADOW)
        }
        timeRow.addView(clockText, LinearLayout.LayoutParams(-2, -2))
        timeRow.addView(dateText, LinearLayout.LayoutParams(-2, -2).apply {
            marginStart = dp(RftvDesignSystem.Spacing.HOME_CLOCK_DATE_GAP)
        })
        // Clock/date share the weather pill's top alignment and 66-unit height.
        top.removeViewAt(0)
        top.addView(timeRow, 0, LinearLayout.LayoutParams(0, dp(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT), 1f))
        top.bringToFront()
        applyWallpaper()

        dock = FrameLayout(this).apply {
            background = RftvDesignSystem.dockOutlineSurface(this@MainActivity)
            clipChildren = false
            clipToPadding = false
            // Clip the full-size translucent backdrop layers to the shared rounded outline.
            clipToOutline = true
            elevation = dp(20).toFloat()
        }
        homeDockBackdropView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            colorFilter = glassBackdropColorFilter
            isFocusable = false
            contentDescription = "Размытое стекло Dock"
        }
        dock.addView(homeDockBackdropView, FrameLayout.LayoutParams(-1, -1))
        // One translucent surface sits over the blurred photo. A second tint layer made
        // the Dock visually denser than the Home weather/settings pills despite matching alpha.
        dock.addView(View(this).apply {
            background = RftvDesignSystem.dockSurface(this@MainActivity, isDarkTheme())
            isFocusable = false
            isClickable = false
        }, FrameLayout.LayoutParams(-1, -1))
        dockContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        buildDockContent()
        dock.addView(dockContent, FrameLayout.LayoutParams(-1, dp(dockHeightDp), Gravity.CENTER))

        val dockParams = FrameLayout.LayoutParams(
            calculateDockWidthPx(dockTileCount),
            dp(dockHeightDp),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            bottomMargin = dp(RftvDesignSystem.Spacing.DOCK_BOTTOM_INSET)
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        root.addView(dock, dockParams)
        dock.addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (view === dock && (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom)) {
                refreshDockGlassBackdrop()
            }
        }
        dock.post { refreshDockGlassBackdrop() }
        dockTooltip = TextView(this).apply {
            textSize = sp(RftvDesignSystem.Size.TOOLTIP_TEXT_SP)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val tooltipColors = RftvDesignSystem.dockTooltipColors(isDarkTheme())
            setTextColor(tooltipColors.text)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            maxWidth = dp(340)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = DockTooltipDrawable(this@MainActivity, 0f, tooltipColors)
            elevation = dp(26).toFloat()
            visibility = View.INVISIBLE
            alpha = 0f
            isFocusable = false
        }
        root.addView(dockTooltip, FrameLayout.LayoutParams(dp(340), dp(31), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(dockHeightDp + RftvDesignSystem.Spacing.DOCK_BOTTOM_INSET + 5)
        })

        setContentView(root)
        lastHomeDarkTheme = isDarkTheme()
        startClock()
        refreshHomeWeather()
        handler.removeCallbacks(homeWeatherTask)
        handler.postDelayed(homeWeatherTask, 15 * 60_000L)
        if (returnFocusToCatalogButton) {
            returnFocusToCatalogButton = false
            val allApps = root.findViewWithTag<View>(CatalogReturnPolicy.ALL_APPS_DOCK_TAG)
            if (allApps?.requestFocus() != true) focusFirstApp()
        } else {
            focusFirstApp()
        }
    }

    private fun startClock() {
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(carouselTask)
        clockTask.run()
        handler.postDelayed(carouselTask, carouselIntervalMinutes * 60_000L)
    }

    private fun calculateDockWidthPx(tileCount: Int): Int {
        val screenWidthDp = RftvDesignSystem.designScreenWidthUnits(this)
        val widthDp = DockWidthPolicy.widthDp(
            tileCount = tileCount,
            screenWidthDp = screenWidthDp,
            maxWidthPercent = dockWidthPercent
        )
        return dp(widthDp)
    }

    private fun updateDockWidth(tileCount: Int) {
        if (!::dock.isInitialized) return
        val params = dock.layoutParams as? FrameLayout.LayoutParams ?: return
        val width = calculateDockWidthPx(tileCount)
        if (params.width != width) {
            params.width = width
            dock.layoutParams = params
            dock.post { refreshDockGlassBackdrop() }
        }
    }

    private fun buildDockContent() {
        dockContent.removeAllViews()
        val visibleApps = installedApps.filter { it.packageName !in hiddenPackages }
        val visibleByPackage = visibleApps.associateBy { it.packageName }
        // Dock membership and ordering are explicit: removing the final app leaves
        // the All Apps entry instead of silently repopulating the Dock.
        val firstRow = favoritePackages.mapNotNull { visibleByPackage[it] }
        dockTileCount = firstRow.size + 1
        dockContent.addView(buildAppRow(firstRow), LinearLayout.LayoutParams(-1, dp(dockHeightDp)))
        dock.post { updateDockWidth(dockTileCount) }
    }

    private fun buildAppRow(items: List<TvApp>): HorizontalScrollView {
        val tileWidth = dp(RftvDesignSystem.Size.DOCK_TILE_WIDTH)
        val tileHeight = dp(dockHeightDp)
        val iconSizeDp = minOf(
            48,
            (dockHeightDp - 18).coerceAtLeast(36)
        )
        val iconSize = dp(iconSizeDp)
        val tileGap = dp(RftvDesignSystem.Spacing.DOCK_TILE_GAP)
        val edgeInset = dp(RftvDesignSystem.Spacing.DOCK_EDGE_INSET)
        val dockTiles = mutableListOf<View>()
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            clipChildren = false
            clipToPadding = false
            setPadding(edgeInset, 0, edgeInset, 0)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }

        fun addTile(label: String, packageName: String?, drawable: android.graphics.drawable.Drawable?, glyph: String? = null) {
            val glyphView = glyph?.let {
                RftvControlIconView(this, it).apply {
                    setTint(RftvDesignSystem.primaryText(isDarkTheme()))
                }
            }
            val appImage = if (glyphView == null) ImageView(this).apply {
                setImageDrawable(drawable)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = appIconImageMask()
                clipToOutline = true
            } else null
            val iconView: View = glyphView ?: createAppIconFrame(appImage!!)
            val tileContent = FrameLayout(this).apply {
                isFocusable = false
                addView(iconView, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
            }
            val tile = FrameLayout(this).apply {
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                contentDescription = label
                tag = packageName ?: CatalogReturnPolicy.ALL_APPS_DOCK_TAG
                setPadding(
                    dp(RftvDesignSystem.Size.DOCK_TILE_PADDING_HORIZONTAL),
                    dp(RftvDesignSystem.Size.DOCK_TILE_PADDING_TOP),
                    dp(RftvDesignSystem.Size.DOCK_TILE_PADDING_HORIZONTAL),
                    dp(RftvDesignSystem.Size.DOCK_TILE_PADDING_BOTTOM)
                )
                setBackgroundColor(Color.TRANSPARENT)
                clipChildren = false
                clipToPadding = false
                clipToOutline = true
                setOnFocusChangeListener { view, focused ->
                    if (appImage != null && iconView is FrameLayout) setAppIconFocused(iconView, focused)
                    glyphView?.setTint(
                        if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                        else RftvDesignSystem.primaryText(isDarkTheme())
                    )
                    val floating = packageName != null && packageName == dockReorderPackage
                    view.animate().scaleX(if (focused || floating) RftvDesignSystem.Size.DOCK_FOCUS_SCALE else 1f)
                        .scaleY(if (focused || floating) RftvDesignSystem.Size.DOCK_FOCUS_SCALE else 1f)
                        .translationY(if (floating) -dp(12).toFloat() else if (focused) -dp(3).toFloat() else 0f)
                        .setDuration(RftvDesignSystem.Motion.DOCK_FOCUS_DURATION_MS).start()
                    view.elevation = if (focused || floating) dp(RftvDesignSystem.Elevation.FOCUSED_TILE_DP).toFloat() else 0f
                    // App names are shown only in the floating tooltip for the focused tile.
                    updateDockTooltip(label, focused && dockReorderPackage == null, view)
                }
                setOnClickListener { packageName?.let(::launchApp) ?: showAppCatalog() }
                if (packageName != null) {
                    setOnLongClickListener {
                        val app = items.firstOrNull { it.packageName == packageName }
                        if (app != null) showDockAppActions(app)
                        true
                    }
                    if (packageName == dockReorderPackage) {
                        scaleX = RftvDesignSystem.Size.DOCK_FOCUS_SCALE
                        scaleY = RftvDesignSystem.Size.DOCK_FOCUS_SCALE
                        translationY = -dp(12).toFloat()
                        elevation = dp(RftvDesignSystem.Elevation.FOCUSED_TILE_DP).toFloat()
                    }
                }
            }
            tile.addView(tileContent, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
            tile.id = View.generateViewId()
            dockTiles += tile
            row.addView(tile, LinearLayout.LayoutParams(tileWidth, tileHeight).apply {
                leftMargin = tileGap / 2
                rightMargin = tileGap / 2
            })
        }

        items.forEach { app -> addTile(app.label, app.packageName, app.icon) }
        addTile("Все приложения", null, null, "apps")
        dockTiles.forEachIndexed { index, tile ->
            tile.nextFocusLeftId = dockTiles.getOrNull(index - 1)?.id ?: tile.id
            tile.nextFocusRightId = dockTiles.getOrNull(index + 1)?.id ?: tile.id
        }
        scroll.addView(row, ViewGroup.LayoutParams(-2, tileHeight))
        return scroll
    }

    private fun updateDockTooltip(label: String, visible: Boolean, anchor: View? = null) {
        val tooltip = dockTooltip ?: return
        tooltip.animate().cancel()
        if (visible) {
            tooltip.text = label
            val tooltipColors = RftvDesignSystem.dockTooltipColors(isDarkTheme())
            tooltip.setTextColor(tooltipColors.text)
            tooltip.background = DockTooltipDrawable(this, tooltip.paint.measureText(label), tooltipColors)
            tooltip.visibility = View.VISIBLE
            tooltip.alpha = 1f
            tooltip.post {
                if (tooltip.visibility != View.VISIBLE || anchor?.isShown != true) return@post
                val rootLocation = IntArray(2)
                val anchorLocation = IntArray(2)
                root.getLocationOnScreen(rootLocation)
                anchor.getLocationOnScreen(anchorLocation)
                val centerX = anchorLocation[0] - rootLocation[0] + anchor.width / 2f
                val halfTooltip = tooltip.width / 2f
                val minCenter = halfTooltip + dp(8)
                val maxCenter = root.width - halfTooltip - dp(8)
                tooltip.translationX = centerX.coerceIn(minCenter, maxCenter) - root.width / 2f
            }
        } else {
            tooltip.animate().alpha(0f).setDuration(90L).withEndAction {
                if (tooltip.alpha == 0f) tooltip.visibility = View.INVISIBLE
            }.start()
        }
    }

    private fun focusFirstApp() {
        if (!appCatalogLoaded || !::dockContent.isInitialized) return
        val rowScroll = dockContent.getChildAt(0) as? HorizontalScrollView ?: return
        val row = rowScroll.getChildAt(0) as? LinearLayout ?: return
        row.getChildAt(0)?.requestFocus()
    }

    private fun showDockAppActions(app: TvApp) {
        if (dockActionsModal != null || !::root.isInitialized || page != "home") return
        // A real AlertDialog was visible with the correct local View focus but
        // repeatedly failed to acquire WindowManager input focus on Android 9.
        // Keep this modal in the existing Home window, with the same glass
        // materials and actions. No input handoff between two windows is needed.
        val modalOverlay = FrameLayout(this).apply {
            tag = "rftv-dock-actions-modal"
            setBackgroundColor(0x66000000)
            elevation = dp(100).toFloat()
            isClickable = true
            setOnClickListener { dismissDockActionsOverlay(restoreFocus = true) }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(if (isDarkTheme()) R.drawable.rftv_dialog_glass else R.drawable.rftv_dialog_glass_light)
            setPadding(dp(20), dp(16), dp(20), dp(16))
            isClickable = true
        }
        panel.addView(TextView(this).apply {
            text = app.label
            textSize = sp(RftvDesignSystem.Size.SECTION_TITLE_SP)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), dp(8))
        }, LinearLayout.LayoutParams(-1, -2))
        val actions: List<View> = listOf(
            glassButton("Переместить") {
                dismissDockActionsOverlay(restoreFocus = false)
                startDockReorder(app)
            },
            glassButton("Убрать из избранного") {
                dismissDockActionsOverlay(restoreFocus = false)
                favoritePackages.remove(app.packageName)
                persistAppLists()
                buildDockContent()
                dockContent.post { focusFirstApp() }
            },
            glassButton("Настройки приложения") {
                dismissDockActionsOverlay(restoreFocus = false)
                openAppDetails(app)
            },
            glassButton("Отмена") { dismissDockActionsOverlay(restoreFocus = true) }
        )
        actions.forEach { action ->
            action.id = View.generateViewId()
            action.isFocusable = true
            action.isFocusableInTouchMode = true
            action.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        actions.forEachIndexed { index, action ->
            action.nextFocusUpId = actions[(index - 1).coerceAtLeast(0)].id
            action.nextFocusDownId = actions[(index + 1).coerceAtMost(actions.lastIndex)].id
            action.nextFocusLeftId = action.id
            action.nextFocusRightId = action.id
            // Labels must measure their actual font height (OEM TV font scaling
            // can exceed the nominal design height). Keep the focus outline inside
            // the measured bounds instead of scaling a clipped button.
            (action as TextView).apply {
                minHeight = dp(48)
                setPadding(dp(18), dp(8), dp(18), dp(8))
                setOnFocusChangeListener { view, focused ->
                    view.background = RftvDesignSystem.interactiveSurface(
                        this@MainActivity, focused, RftvDesignSystem.Radius.BUTTON, isDarkTheme())
                    setTextColor(if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                        else RftvDesignSystem.primaryText(isDarkTheme()))
                }
            }
            panel.addView(action, LinearLayout.LayoutParams(-1, -2).apply {
                if (index < actions.lastIndex) bottomMargin = dp(8)
            })
        }
        // Keep accessibility and touch input inside the modal while it is open.
        val underlyingAccessibility = (0 until root.childCount).map { root.getChildAt(it) }
            .associateWith { it.importantForAccessibility }
        underlyingAccessibility.keys.forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        val width = root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val inset = (width * .06f).toInt()
        val panelWidth = (width * .64f).toInt().coerceIn(1, (width - 2 * inset).coerceAtLeast(1))
        val scroll = ScrollView(this).apply {
            tag = "rftv-dock-actions-scroll"
            isFocusable = false
            isFocusableInTouchMode = false
            isVerticalScrollBarEnabled = false
            isSmoothScrollingEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(panel, FrameLayout.LayoutParams(-1, -2))
        }
        modalOverlay.addView(scroll, FrameLayout.LayoutParams(panelWidth, -2, Gravity.CENTER).apply {
            val verticalInset = ((root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) * .06f).toInt()
            topMargin = verticalInset
            bottomMargin = verticalInset
        })
        val modal = DockActionsModal(modalOverlay, actions, app.packageName, underlyingAccessibility)
        dockActionsModal = modal
        root.addView(modalOverlay, FrameLayout.LayoutParams(-1, -1))
        actions.first().requestFocus()
        modalOverlay.post {
            if (dockActionsModal === modal && currentFocus !in actions) actions.first().requestFocus()
        }
    }

    private fun dismissDockActionsOverlay(restoreFocus: Boolean) {
        val modal = dockActionsModal ?: return
        dockActionsModal = null
        (modal.overlay.parent as? ViewGroup)?.removeView(modal.overlay)
        modal.underlyingAccessibility.forEach { (view, previous) ->
            view.importantForAccessibility = previous
        }
        if (restoreFocus && !activityDestroyed && page == "home") {
            pendingDockDialogFocusTag = modal.returnFocusTag
            if (::root.isInitialized) root.post { restorePendingDockDialogFocus() }
        } else {
            pendingDockDialogFocusTag = null
        }
    }

    private fun handleDockActionsModalKey(modal: DockActionsModal, event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) onUserInteraction()
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    modal.confirmDownTime = event.downTime
                    modal.confirmTarget = currentFocus?.takeIf { it in modal.actions }
                } else if (event.action == KeyEvent.ACTION_UP) {
                    val target = modal.confirmTarget
                    val activate = modal.confirmDownTime == event.downTime && !event.isCanceled &&
                        target != null && target === currentFocus
                    modal.confirmDownTime = null
                    modal.confirmTarget = null
                    if (activate) target?.performClick()
                }
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    dismissDockActionsOverlay(restoreFocus = true)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val index = modal.actions.indexOf(currentFocus)
                    val next = if (index < 0) 0 else
                        (index + if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1)
                            .coerceIn(0, modal.actions.lastIndex)
                    modal.actions[next].requestFocus()
                    val bounds = android.graphics.Rect()
                    modal.actions[next].getDrawingRect(bounds)
                    modal.actions[next].requestRectangleOnScreen(bounds, true)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
            KeyEvent.KEYCODE_HOME -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    dismissDockActionsOverlay(restoreFocus = false)
                    showHome()
                }
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun startDockReorder(app: TvApp) {
        if (app.packageName !in favoritePackages) return
        dockReorderOriginalOrder = favoritePackages.toList()
        dockReorderPackage = app.packageName
        if (dockReorderHint == null) {
            dockReorderHint = TextView(this).apply {
                textSize = sp(14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(8), dp(18), dp(8))
                background = RftvDesignSystem.cardSurface(this@MainActivity, isDarkTheme())
                isFocusable = false
            }
        }
        dockReorderHint?.let { hint ->
            (hint.parent as? ViewGroup)?.removeView(hint)
            root.addView(hint, FrameLayout.LayoutParams(-2, dp(42), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(dockHeightDp + RftvDesignSystem.Spacing.DOCK_BOTTOM_INSET + 10)
            })
        }
        updateDockReorderHint()
        buildDockContent()
        dockContent.post {
            val target = dockContent.findViewWithTag<View>(app.packageName)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun updateDockReorderHint() {
        val packageId = dockReorderPackage ?: return
        val position = favoritePackages.indexOf(packageId) + 1
        dockReorderHint?.text = "Перемещение · $position из ${favoritePackages.size} · ◀ ▶ · OK сохранить · Назад отменить"
    }

    private fun moveDockReorder(delta: Int) {
        val packageId = dockReorderPackage ?: return
        val from = favoritePackages.indexOf(packageId)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, favoritePackages.lastIndex)
        if (to == from) return
        favoritePackages.removeAt(from)
        favoritePackages.add(to, packageId)
        buildDockContent()
        updateDockReorderHint()
        dockContent.post {
            val target = dockContent.findViewWithTag<View>(packageId)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun finishDockReorder(save: Boolean) {
        val packageId = dockReorderPackage ?: return
        if (save) {
            persistAppLists()
        } else {
            favoritePackages.clear()
            favoritePackages.addAll(dockReorderOriginalOrder)
        }
        dockReorderPackage = null
        dockReorderOriginalOrder = emptyList()
        dockReorderHint?.let { (it.parent as? ViewGroup)?.removeView(it) }
        buildDockContent()
        dockContent.post {
            val target = dockContent.findViewWithTag<View>(packageId)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun refreshHomeWeather() {
        if (!::homeWeatherText.isInitialized) return
        val cached = RftvWeatherRepository.cached(this)
        homeWeatherText.text = cached?.summary ?: (RftvWeatherRepository.selectedLocation(this).name + "\nПолучаем погоду…")
        networkExecutor.execute {
            val result = try {
                RftvWeatherRepository.load(this@MainActivity, force = false)
            } catch (error: Exception) {
                android.util.Log.w("RFTVWeather", "All weather providers failed", error)
                null
            }
            handler.post {
                if (!isFinishing && page == "home" && ::homeWeatherText.isInitialized) {
                    homeWeatherText.text = result?.summary ?: cached?.summary
                        ?: (RftvWeatherRepository.selectedLocation(this@MainActivity).name + "\nПогода временно недоступна")
                }
            }
        }
    }

    private fun showWeather() {
        showPanel("Погода", fullScreen = true, showHeader = false) { body ->
            val darkTheme = isDarkTheme()
            val primary = RftvDesignSystem.primaryText(darkTheme)
            val secondary = RftvDesignSystem.secondaryText(darkTheme)
            val hero = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = RftvDesignSystem.cardSurface(this@MainActivity, darkTheme)
                setPadding(dp(24), dp(20), dp(24), dp(20))
                minimumHeight = dp(150)
            }
            val weatherIcon = RftvWeatherIconView(this, 3, primary)
            hero.addView(weatherIcon, LinearLayout.LayoutParams(dp(96), dp(96)).apply {
                rightMargin = dp(24)
            })

            val currentColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val placeText = TextView(this).apply {
                text = RftvWeatherRepository.selectedLocation(this@MainActivity).name
                textSize = sp(18f)
                setTextColor(secondary)
            }
            val temperatureText = TextView(this).apply {
                text = "—°"
                textSize = sp(68f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                setTextColor(primary)
                includeFontPadding = false
            }
            val conditionText = TextView(this).apply {
                text = "Получаем текущие условия…"
                textSize = sp(20f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(primary)
                maxLines = 2
            }
            currentColumn.addView(placeText)
            currentColumn.addView(temperatureText)
            currentColumn.addView(conditionText)
            hero.addView(currentColumn, LinearLayout.LayoutParams(0, -2, 1.25f))

            val metricsColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), 0, 0, 0)
            }
            fun metricLine(label: String): TextView = TextView(this).apply {
                text = label
                textSize = sp(17f)
                setTextColor(secondary)
                setPadding(0, dp(5), 0, dp(5))
                maxLines = 1
            }
            val feelsText = metricLine("Ощущается: —°")
            val humidityText = metricLine("Влажность: —%")
            val windText = metricLine("Ветер: —")
            metricsColumn.addView(feelsText)
            metricsColumn.addView(humidityText)
            metricsColumn.addView(windText)
            hero.addView(metricsColumn, LinearLayout.LayoutParams(0, -2, 1f))
            body.addView(hero, LinearLayout.LayoutParams(-1, -2))

            body.addView(sectionLabel("ПРОГНОЗ НА 5 ДНЕЙ"))
            val forecastRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                clipChildren = false
            }
            body.addView(forecastRow, LinearLayout.LayoutParams(-1, -2))

            val statusText = TextView(this).apply {
                text = "Данные погоды загружаются…"
                textSize = sp(13f)
                setTextColor(secondary)
                setPadding(dp(4), dp(12), dp(4), 0)
            }
            body.addView(statusText, LinearLayout.LayoutParams(-1, -2))

            fun render(snapshot: RftvWeatherRepository.Snapshot) {
                placeText.text = snapshot.place
                temperatureText.text = "${snapshot.temperature}°"
                conditionText.text = RftvWeatherRepository.weatherDescription(snapshot.code)
                weatherIcon.setWeatherCode(snapshot.code)
                feelsText.text = "Ощущается: ${snapshot.feelsLike}°"
                humidityText.text = "Влажность: ${snapshot.humidity}%"
                windText.text = "Ветер: ${snapshot.wind} ${snapshot.windUnit}"

                forecastRow.removeAllViews()
                snapshot.days.take(5).forEachIndexed { index, day ->
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        background = RftvDesignSystem.cardSurface(this@MainActivity, darkTheme)
                        minimumHeight = dp(168)
                        clipChildren = false
                        setPadding(dp(8), dp(12), dp(8), dp(12))
                    }
                    val dayName = TextView(this).apply {
                        text = if (index == 0) "СЕГОДНЯ" else day.label.substringBefore(",").uppercase(Locale.getDefault())
                        textSize = sp(13f)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(secondary)
                        gravity = Gravity.CENTER
                        maxLines = 1
                    }
                    val dateText = TextView(this).apply {
                        text = day.label.substringAfter(",", day.label).trim()
                        textSize = sp(12f)
                        setTextColor(secondary)
                        gravity = Gravity.CENTER
                        maxLines = 1
                    }
                    val dayIcon = RftvWeatherIconView(this, day.code, primary)
                    val condition = TextView(this).apply {
                        text = RftvWeatherRepository.weatherDescription(day.code)
                        textSize = sp(13f)
                        setTextColor(primary)
                        gravity = Gravity.CENTER
                        maxLines = 2
                    }
                    val temperatures = TextView(this).apply {
                        text = "${day.maximum}°   ${day.minimum}°"
                        textSize = sp(16f)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(primary)
                        gravity = Gravity.CENTER
                    }
                    card.addView(dayName, LinearLayout.LayoutParams(-1, -2))
                    card.addView(dateText, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
                    card.addView(dayIcon, LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                        topMargin = dp(8)
                        bottomMargin = dp(8)
                    })
                    card.addView(condition, LinearLayout.LayoutParams(-1, dp(36)))
                    card.addView(temperatures, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                    forecastRow.addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        if (index > 0) leftMargin = dp(10)
                    })
                }
                val updated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(snapshot.fetchedAt))
                statusText.text = "Обновлено в $updated · ${snapshot.provider}"
            }

            val cached = RftvWeatherRepository.cached(this)
            if (cached != null) {
                render(cached)
            } else {
                statusText.text = "Получаем прогноз из погодных источников…"
            }

            networkExecutor.execute {
                val result = try {
                    RftvWeatherRepository.load(this@MainActivity, force = false)
                } catch (error: Exception) {
                    android.util.Log.w("RFTVWeather", "Forecast refresh failed", error)
                    null
                }
                handler.post {
                    if (isFinishing || page != "panel" || activePanelTitle != "Погода") return@post
                    if (result != null) {
                        render(result)
                    } else if (cached == null) {
                        conditionText.text = "Погода временно недоступна"
                        statusText.text = "Нет подключения. Последние сохранённые данные появятся автоматически, когда сеть восстановится."
                    } else {
                        statusText.text = "Нет сети · показаны последние сохранённые данные"
                    }
                }
            }
        }
    }

    private fun persistAppLists() {
        prefs.edit()
            .putString("favorite_packages_order", favoritePackages.joinToString("|"))
            .putStringSet("hidden_packages", hiddenPackages.toSet())
            .putBoolean("favorites_initialized", true)
            .apply()
    }

    private fun openAppDetails(app: TvApp) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", app.packageName, null)
        }
        try {
            appDetailsReturnFocusPackage = currentFocus?.tag as? String
            appDetailsPendingRefresh = true
            startActivity(intent)
        } catch (detailsError: Exception) {
            try {
                appDetailsPendingRefresh = true
                startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
            } catch (fallbackError: Exception) {
                appDetailsPendingRefresh = false
                appDetailsReturnFocusPackage = null
                Toast.makeText(this, "Настройки приложений недоступны", Toast.LENGTH_SHORT).show()
                Log.w("RFTVApps", "Unable to open app details for ${app.packageName}", detailsError)
                Log.w("RFTVApps", "Unable to open application settings fallback", fallbackError)
            }
        }
    }

    private fun showAppActions(app: TvApp) {
        val returnToPanel = page == "panel"
        val returnPanelTitle = activePanelTitle
        val previouslyFocusedPackage = currentFocus?.tag as? String
        val isFavorite = app.packageName in favoritePackages
        val actions = arrayOf(
            if (isFavorite) "Убрать из избранного" else "Добавить в избранное",
            "Скрыть приложение",
            "Настройки приложения"
        )
        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
            .setTitle(app.label)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        if (isFavorite) favoritePackages.remove(app.packageName)
                        else favoritePackages.add(app.packageName)
                        persistAppLists()
                        if (returnToPanel && returnPanelTitle == "Все приложения") {
                            showInstalledAppsTable(app.packageName)
                        } else if (returnToPanel) {
                            showAppCatalog()
                        } else {
                            buildDockContent()
                            dockContent.post {
                                val target = previouslyFocusedPackage?.let {
                                    dockContent.findViewWithTag<View>(it)
                                } ?: dockContent.findViewWithTag<View>(app.packageName)
                                if (target?.requestFocus() != true) focusFirstApp()
                            }
                        }
                    }
                    1 -> {
                        favoritePackages.remove(app.packageName)
                        hiddenPackages.add(app.packageName)
                        persistAppLists()
                        if (returnToPanel && returnPanelTitle == "Все приложения") {
                            showInstalledAppsTable()
                        } else if (returnToPanel) {
                            showAppCatalog()
                        } else {
                            buildDockContent()
                            dockContent.post { focusFirstApp() }
                        }
                    }
                    2 -> openAppDetails(app)
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showHiddenApps(body: LinearLayout) {
        val hidden = installedApps.filter { it.packageName in hiddenPackages }
        if (hidden.isEmpty()) {
            body.addView(infoCard("Скрытых приложений нет", "Список пуст", "Нажми на значок, чтобы вернуть приложение в каталог."))
            return
        }
        val columns = minOf(6, hidden.size)
        val grid = GridLayout(this).apply {
            columnCount = columns
            orientation = GridLayout.HORIZONTAL
            useDefaultMargins = false
            alignmentMode = GridLayout.ALIGN_BOUNDS
            setPadding(dp(4), dp(4), dp(4), dp(4))
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val tiles = mutableListOf<View>()
        hidden.forEachIndexed { index, app ->
            val icon = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = app.label
                isFocusable = false
                background = appIconImageMask()
                clipToOutline = true
            }
            val iconFrame = createAppIconFrame(icon)
            val tile = FrameLayout(this).apply {
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = app.packageName
                contentDescription = "Вернуть приложение: ${app.label}"
                setBackgroundColor(Color.TRANSPARENT)
                setOnFocusChangeListener { view, focused ->
                    setAppIconFocused(iconFrame, focused)
                    RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
                }
                setOnClickListener { launchApp(app.packageName) }
                setOnLongClickListener {
                    val nextPackage = hidden.getOrNull(index + 1)?.packageName
                        ?: hidden.getOrNull(index - 1)?.packageName
                    AlertDialog.Builder(ContextThemeWrapper(this@MainActivity, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                        .setTitle(app.label)
                        .setItems(arrayOf("Вернуть в общий список")) { _, _ ->
                            hiddenPackages.remove(app.packageName)
                            persistAppLists()
                            showHiddenAppsPage(nextPackage)
                        }
                        .setNegativeButton("Отмена", null)
                        .show()
                    true
                }
            }
            tile.id = View.generateViewId()
            tiles += tile
            tile.addView(iconFrame, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
            grid.addView(tile, GridLayout.LayoutParams(
                GridLayout.spec(index / columns),
                GridLayout.spec(index % columns)
            ).apply {
                width = dp(92)
                height = dp(88)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            })
            icon.tag = "rftv-app-icon:${app.packageName}"
            loadCatalogIcon(app.packageName, icon)
        }
        tiles.forEachIndexed { index, tile ->
            val column = index % columns
            tile.nextFocusLeftId = tiles.getOrNull(if (column > 0) index - 1 else index)?.id ?: tile.id
            tile.nextFocusRightId = tiles.getOrNull(if (column < columns - 1 && index + 1 < tiles.size) index + 1 else index)?.id ?: tile.id
            tile.nextFocusUpId = tiles.getOrNull(index - columns)?.id ?: tile.id
            tile.nextFocusDownId = tiles.getOrNull(index + columns)?.id ?: tile.id
        }
        body.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }

    private fun showHiddenAppsPage(focusPackage: String? = null) {
        // Keep the original compact panel size; only suppress the duplicate subsection title.
        showPanel("Скрытые приложения", showHeader = false) { body -> showHiddenApps(body) }
        if (focusPackage != null) {
            root.post {
                val target = root.findViewWithTag<View>(focusPackage)
                if (target?.requestFocus() != true) requestFirstFocusable(root)
            }
        }
    }

    private fun showControlCenter() {
        if (page != "home") return
        val restoreFocusTag = controlCenterFocusRestoreTag ?: (currentFocus?.tag as? String)
        val existingOverlay = root.findViewWithTag<View>("rftv-control-center")
        if (existingOverlay != null) root.removeView(existingOverlay)
        val perf = beginOverlayPerf("control_center")
        val backdropSnapshot = captureBackdropSnapshot(perf)
        releaseOverlayBackdrop()
        val buildStartedAt = SystemClock.elapsedRealtime()
        if (existingOverlay == null) {
            controlCenterReturnFocus = currentFocus
                ?.takeIf { it.tag != "rftv-control-center-trigger" }
                ?: root.findViewWithTag("rftv-control-center-trigger")
            controlCenterReturnFocusTag = controlCenterReturnFocus?.tag as? String
            controlCenterDockPreviousVisibility = dock.visibility
        }
        // Control Center is a dedicated full-screen mode: the Home Dock must not
        // remain visible beneath or behind the overlay.
        dock.visibility = View.GONE

        val darkTheme = isDarkTheme()
        val overlay = FrameLayout(this).apply {
            tag = "rftv-control-center"
            setBackgroundColor(Color.TRANSPARENT)
            isFocusable = false
            isFocusableInTouchMode = false
        }
        addGlassBackdrop(overlay, backdropSnapshot, perf)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = RftvDesignSystem.glassSurface(
                this@MainActivity,
                if (darkTheme) intArrayOf(RftvDesignSystem.ColorTokens.CONTROL_CENTER_GRADIENT_START,
                    RftvDesignSystem.ColorTokens.CONTROL_CENTER_GRADIENT_MID,
                    RftvDesignSystem.ColorTokens.CONTROL_CENTER_GRADIENT_END)
                else intArrayOf(RftvDesignSystem.ColorTokens.LIGHT_SETTINGS_SHELL_START,
                    RftvDesignSystem.ColorTokens.LIGHT_PANEL_GRADIENT_START,
                    RftvDesignSystem.ColorTokens.LIGHT_SETTINGS_SHELL_END),
                RftvDesignSystem.Radius.CONTROL_CENTER_PANEL,
                if (darkTheme) RftvDesignSystem.ColorTokens.CONTROL_CENTER_STROKE
                else RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_STROKE
            )
            setPadding(0, 0, 0, 0)
            elevation = dp(RftvDesignSystem.Elevation.CONTROL_CENTER_DP).toFloat()
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            clipChildren = false
        }
        val header = TextView(this).apply {
            text = "Пункт управления"
            textSize = sp(RftvDesignSystem.Size.CONTROL_CENTER_HEADER_TEXT_SIZE_SP)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(RftvDesignSystem.primaryText(darkTheme))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(RftvDesignSystem.Spacing.CONTROL_CENTER_HEADER_HORIZONTAL_PADDING), 0,
                dp(RftvDesignSystem.Spacing.CONTROL_CENTER_HEADER_HORIZONTAL_PADDING),
                dp(RftvDesignSystem.Spacing.CONTROL_CENTER_HEADER_BOTTOM_PADDING))
        }
        card.addView(header, LinearLayout.LayoutParams(-1, dp(RftvDesignSystem.Size.CONTROL_CENTER_HEADER_HEIGHT)))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isFocusable = false
            isVerticalScrollBarEnabled = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            clipToPadding = false
            setPadding(dp(RftvDesignSystem.Spacing.CONTROL_CENTER_PADDING), 0,
                dp(RftvDesignSystem.Spacing.CONTROL_CENTER_PADDING), 0)
            clipChildren = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            clipChildren = false
        }

        fun makeTile(icon: String, title: String, subtitle: String, metricPercent: Int? = null, action: () -> Unit): LinearLayout {
            val iconView = RftvControlIconView(this@MainActivity, icon).apply {
                setTint(if (darkTheme) RftvDesignSystem.ColorTokens.CONTROL_CENTER_ICON
                    else RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_ICON)
            }
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(RftvDesignSystem.Spacing.CONTROL_CENTER_TILE_PADDING_START), 0,
                    dp(RftvDesignSystem.Spacing.CONTROL_CENTER_TILE_PADDING_END), 0)
                background = RftvDesignSystem.glassSurface(
                    this@MainActivity,
                    if (darkTheme) intArrayOf(RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_START,
                        RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_END)
                    else intArrayOf(RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_START,
                        RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_END),
                    RftvDesignSystem.Radius.CONTROL_CENTER_TILE,
                    if (darkTheme) RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_DARK
                    else RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_LIGHT
                )
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                contentDescription = if (subtitle.isBlank()) title.replace("\n", " ") else "$title. $subtitle"
                tag = "control-center-$icon"
                setOnFocusChangeListener { view, focused ->
                    view.background = RftvDesignSystem.glassSurface(
                        this@MainActivity,
                        if (focused) intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT)
                        else if (darkTheme) intArrayOf(RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_START,
                            RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_END)
                        else intArrayOf(RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_START,
                            RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_END),
                        RftvDesignSystem.Radius.CONTROL_CENTER_TILE,
                        if (focused) RftvDesignSystem.focusOutlineColor(darkTheme)
                        else if (darkTheme) RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_DARK
                        else RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_LIGHT,
                        if (focused) RftvDesignSystem.Size.FOCUS_OUTLINE_STROKE else 1
                    )
                    iconView.setTint(if (focused) RftvDesignSystem.controlCenterFocusedText(darkTheme)
                        else if (darkTheme) RftvDesignSystem.ColorTokens.CONTROL_CENTER_ICON else RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_ICON)
                    val labels = (view as LinearLayout).getChildAt(1) as LinearLayout
                    for (i in 0 until labels.childCount) {
                        val child = labels.getChildAt(i)
                        if (child is TextView) child.setTextColor(
                            if (focused) RftvDesignSystem.controlCenterFocusedText(darkTheme)
                            else when (child.tag) {
                                "subtitle" -> RftvDesignSystem.secondaryText(darkTheme)
                                "metric" -> if (darkTheme) RftvDesignSystem.ColorTokens.TEXT_PRIMARY else RftvDesignSystem.primaryText(darkTheme)
                                else -> RftvDesignSystem.primaryText(darkTheme)
                            }
                        )
                    }
                    RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.CONTROL_CENTER_FOCUS_SCALE)
                }
                setOnClickListener { action() }
            }
            tile.addView(iconView, LinearLayout.LayoutParams(
                dp(RftvDesignSystem.Size.CONTROL_CENTER_TILE_ICON_SIZE),
                dp(RftvDesignSystem.Size.CONTROL_CENTER_TILE_ICON_SIZE)
            ).apply { rightMargin = dp(RftvDesignSystem.Spacing.CONTROL_CENTER_ICON_LABEL_GAP) })
            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            labels.addView(TextView(this).apply {
                text = title
                textSize = sp(RftvDesignSystem.Size.CONTROL_CENTER_TILE_TITLE_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(RftvDesignSystem.primaryText(darkTheme))
                maxLines = if (title.contains("\n") || title == "Настройки ТВ") 2 else 1
                includeFontPadding = false
                ellipsize = android.text.TextUtils.TruncateAt.END
                tag = if (metricPercent != null) "metric" else null
            })
            if (subtitle.isNotBlank()) {
                labels.addView(TextView(this).apply {
                    text = subtitle
                    textSize = sp(RftvDesignSystem.Size.CONTROL_CENTER_TILE_SUBTITLE_SP)
                    setTextColor(RftvDesignSystem.secondaryText(darkTheme))
                    tag = "subtitle"
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }
            if (metricPercent != null) {
                val progress = android.widget.ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = metricPercent.coerceIn(0, 100)
                    progressTintList = android.content.res.ColorStateList.valueOf(RftvDesignSystem.ColorTokens.CONTROL_CENTER_METRIC_PROGRESS)
                    progressBackgroundTintList = android.content.res.ColorStateList.valueOf(RftvDesignSystem.ColorTokens.CONTROL_CENTER_METRIC_TRACK)
                }
                labels.addView(progress, LinearLayout.LayoutParams(-1, dp(4)).apply { topMargin = dp(4) })
            }
            tile.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            return tile
        }

        val wifi = makeTile("wifi", "Wi-Fi", "Сеть и подключение") { openSettings(Settings.ACTION_WIFI_SETTINGS) }
        val bluetooth = makeTile("bluetooth", "Bluetooth", "Устройства") { openBluetoothPairing() }
        val themeLabels = arrayOf("Светлая", "Тёмная", "Авто")
        val theme = makeTile("theme", "Тема", themeLabels[themeMode.coerceIn(0, 2)]) {
            val wasDark = isDarkTheme()
            themeMode = (themeMode + 1) % 3
            prefs.edit().putInt("theme_mode", themeMode).apply()
            if (wasDark != isDarkTheme()) {
                // Avoid capturing the previous theme's wallpaper in the next glass snapshot.
                controlCenterWallpaperRefreshPending = true
                controlCenterFocusRestoreTag = "control-center-theme"
                wallpaperView.setImageDrawable(null)
                wallpaperBitmapSelectionKey = null
                invalidateDockGlassBackdrop()
            }
            applyWallpaper()
            refreshHomeThemeSurfaces()
            showControlCenter()
        }.apply { tag = "control-center-theme" }
        val ramInfo = readRamUsage()
        val ram = makeTile("memory", "RAM · ${ramInfo.first}%", ramInfo.second, ramInfo.first) {
            // Refresh the metric without forcing a stop-the-world GC on a low-power TV.
            // The stable tag lets showControlCenter restore focus to this tile after rebuilding.
            controlCenterFocusRestoreTag = "control-center-ram"
            handler.postDelayed({
                if (root.findViewWithTag<View>("rftv-control-center") != null) showControlCenter()
            }, 500)
        }.apply { tag = "control-center-ram" }
        val saver = makeTile("clock", "Заставка", "") { showScreensaver() }
        val launcherSettings = makeTile("settings", "Настройки\nлаунчера", "") { showLauncherSettings() }
        val tvSettings = makeTile("tv", "Настройки ТВ", "") { openSettings(Settings.ACTION_SETTINGS) }
        val inputSources = makeTile("input", "Источник\nсигнала", "") { showInputSources() }

        fun addPair(left: View, right: View) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val tileHeight = dp(RftvDesignSystem.Size.CONTROL_CENTER_COMPACT_TILE_HEIGHT)
            val columnGap = RftvDesignSystem.Spacing.CONTROL_CENTER_COLUMN_GAP
            row.addView(left, LinearLayout.LayoutParams(0, tileHeight, 1f).apply {
                rightMargin = dp(columnGap / 2)
            })
            row.addView(right, LinearLayout.LayoutParams(0, tileHeight, 1f).apply {
                leftMargin = dp((columnGap + 1) / 2)
            })
            content.addView(row, LinearLayout.LayoutParams(-1, tileHeight).apply {
                bottomMargin = dp(RftvDesignSystem.Size.CONTROL_CENTER_TILE_BOTTOM_GAP)
            })
        }
        addPair(wifi, bluetooth)
        addPair(theme, ram)
        addPair(saver, inputSources)
        addPair(tvSettings, launcherSettings)

        val focusRows = listOf(listOf(wifi, bluetooth), listOf(theme, ram),
            listOf(saver, inputSources), listOf(tvSettings, launcherSettings))
        focusRows.flatten().forEach { it.id = View.generateViewId() }
        focusRows.forEachIndexed { rowIndex, row ->
            row.forEachIndexed { columnIndex, view ->
                val upperRow = focusRows.getOrNull(rowIndex - 1)
                val lowerRow = focusRows.getOrNull(rowIndex + 1)
                view.nextFocusLeftId = row.getOrNull(columnIndex - 1)?.id ?: view.id
                view.nextFocusRightId = row.getOrNull(columnIndex + 1)?.id ?: view.id
                view.nextFocusUpId = upperRow?.getOrNull(columnIndex.coerceAtMost((upperRow.size - 1).coerceAtLeast(0)))?.id ?: view.id
                view.nextFocusDownId = lowerRow?.getOrNull(columnIndex.coerceAtMost((lowerRow.size - 1).coerceAtLeast(0)))?.id ?: view.id
            }
        }

        scroll.addView(content)
        card.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        card.alpha = 0f
        card.translationX = dp(18).toFloat()
        val controlCenterTop = dp(36)
        // The Dock is hidden while this mode is active, so use the full available
        // vertical space instead of reserving a phantom Dock clearance.
        val controlCenterBottomInset = dp(24)
        val availableControlCenterHeight =
            (resources.displayMetrics.heightPixels - controlCenterTop - controlCenterBottomInset).coerceAtLeast(dp(320))
        // Keep the panel visually compact; it should not stretch into an oversized
        // empty column on tall displays.
        val controlCenterHeight = minOf(availableControlCenterHeight, dp(480))
        val screenWidthDp = RftvDesignSystem.designScreenWidthUnits(this)
        val controlCenterRightInset = dp(RftvDesignSystem.Spacing.CONTROL_CENTER_RIGHT_INSET)
        val desiredControlCenterWidth = dp(RftvDesignSystem.controlCenterWidthDp(screenWidthDp))
        val availableControlCenterWidth = (resources.displayMetrics.widthPixels - controlCenterRightInset * 2)
            .coerceAtLeast(dp(240))
        val controlCenterWidth = minOf(desiredControlCenterWidth, availableControlCenterWidth)
        overlay.addView(card, FrameLayout.LayoutParams(
            controlCenterWidth,
            controlCenterHeight, Gravity.TOP or Gravity.RIGHT
        ).apply { rightMargin = controlCenterRightInset; topMargin = controlCenterTop })
        perf.buildMs = SystemClock.elapsedRealtime() - buildStartedAt
        val layoutStartedAt = SystemClock.elapsedRealtime()
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        recordOverlayLayout(perf, overlay, layoutStartedAt)
        overlay.post { logOverlayOpen(perf) }
        card.animate().alpha(1f).translationX(0f)
            .setDuration(RftvDesignSystem.Motion.CONTROL_CENTER_REVEAL_DURATION_MS).start()
        overlay.post {
            val restoreTarget = restoreFocusTag?.let { overlay.findViewWithTag<View>(it) }
            if (restoreTarget?.requestFocus() == true) {
                if (controlCenterFocusRestoreTag == restoreFocusTag) controlCenterFocusRestoreTag = null
            } else {
                wifi.requestFocus()
            }
        }
    }

    private fun showInputSources() {
        val manager = getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val candidates = try {
            manager?.tvInputList.orEmpty().mapNotNull { input ->
                val uri = if (input.isPassthroughInput) {
                    TvContract.buildChannelUriForPassthroughInput(input.id)
                } else {
                    TvContract.buildChannelsUriForInput(input.id)
                }
                val mimeType = if (input.isPassthroughInput) {
                    "vnd.android.cursor.item/channel"
                } else {
                    "vnd.android.cursor.dir/channel"
                }
                val viewIntent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
                val resolved = packageManager.resolveActivity(
                    viewIntent, PackageManager.MATCH_DEFAULT_ONLY
                ) ?: return@mapNotNull null
                val handlerPackage = resolved.activityInfo
                    ?.takeIf {
                        it.packageName.isNotBlank() &&
                            it.packageName != "android" &&
                            !it.name.endsWith("ResolverActivity")
                    }?.packageName ?: return@mapNotNull null
                val title = input.loadLabel(this@MainActivity)?.toString()?.trim()
                    ?.takeIf { it.isNotBlank() } ?: when (input.type) {
                        TvInputInfo.TYPE_TUNER -> "Эфир / антенна"
                        TvInputInfo.TYPE_HDMI -> "HDMI"
                        else -> "ТВ-вход"
                    }
                val typeLabel = when (input.type) {
                    TvInputInfo.TYPE_TUNER -> "Эфир / антенна"
                    TvInputInfo.TYPE_HDMI -> "HDMI"
                    TvInputInfo.TYPE_COMPOSITE,
                    TvInputInfo.TYPE_COMPONENT,
                    TvInputInfo.TYPE_SVIDEO,
                    TvInputInfo.TYPE_SCART -> "AV"
                    else -> "Вход телевизора"
                }
                val state = try {
                    manager?.getInputState(input.id) ?: TvInputManager.INPUT_STATE_DISCONNECTED
                } catch (_: Exception) {
                    TvInputManager.INPUT_STATE_DISCONNECTED
                }
                val connected = state == TvInputManager.INPUT_STATE_CONNECTED ||
                    state == TvInputManager.INPUT_STATE_CONNECTED_STANDBY
                TvInputSourceCandidate(
                    inputId = input.id,
                    title = title,
                    subtitle = if (connected) typeLabel else "$typeLabel · не подключён",
                    uri = uri.toString(),
                    mimeType = mimeType,
                    handlerPackage = handlerPackage,
                    connected = connected
                )
            }
        } catch (error: Exception) {
            Log.w("RFTVInputs", "Unable to enumerate TV inputs", error)
            emptyList()
        }
        val sources = TvInputSourcePolicy.selectable(candidates)
        if (sources.isEmpty()) {
            Toast.makeText(this, "Нет доступных источников сигнала", Toast.LENGTH_LONG).show()
            return
        }
        val sourceLabels = sources.map { it.title }.toTypedArray()
        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
            .setTitle("Источник сигнала")
            .setItems(sourceLabels) { _, selectedIndex ->
                val source = sources.getOrNull(selectedIndex) ?: return@setItems
                try {
                    startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(Uri.parse(source.uri), source.mimeType)
                            .setPackage(source.handlerPackage)
                    )
                } catch (error: Exception) {
                    Log.w("RFTVInputs", "Unable to open input ${source.inputId}", error)
                    Toast.makeText(this, "Не удалось открыть источник сигнала", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun readRamUsage(): Pair<Int, String> {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        val total = memory.totalMem.coerceAtLeast(1L)
        val used = (total - memory.availMem).coerceAtLeast(0L)
        val percent = ((used * 100L) / total).toInt().coerceIn(0, 100)
        val usedGb = String.format(Locale.getDefault(), "%.1f", used / 1024.0 / 1024.0 / 1024.0)
        val totalGb = String.format(Locale.getDefault(), "%.1f", total / 1024.0 / 1024.0 / 1024.0)
        return percent to "$usedGb / $totalGb ГБ"
    }

    private fun openBluetoothPairing() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Настройки Bluetooth недоступны", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun isRftvDreamSelected(): Boolean {
        val configured = try {
            Settings.Secure.getString(contentResolver, "screensaver_components").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val expected = ComponentName(this, RftvDreamService::class.java)
        val preferredComponent = configured.split(':').firstOrNull()?.trim().orEmpty()
        return ComponentName.unflattenFromString(preferredComponent) == expected
    }

    private fun currentScreensaverSummary(): String {
        val enabled = try {
            Settings.Secure.getInt(contentResolver, "screensaver_enabled", 0) == 1
        } catch (_: Exception) {
            null
        }
        val configured = try {
            Settings.Secure.getString(contentResolver, "screensaver_components").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val systemState = when {
            enabled == false -> "Android DreamService выключен; заставка ТВ может управляться прошивкой отдельно"
            enabled == true && isRftvDreamSelected() -> "В Android выбрана заставка RFTV"
            enabled == true && configured.isNotBlank() -> "В Android выбрана системная заставка"
            else -> "Состояние Android DreamService не сообщает прошивка телевизора"
        }
        val modeLabel = if (screensaverMode == ScreensaverDisplayPolicy.MODE_SYSTEM) {
            "Режим: заставка телевизора"
        } else {
            "Режим: заставка RFTV"
        }
        return "$modeLabel\n$systemState"
    }

    private fun selectScreensaverMode(mode: String) {
        screensaverMode = ScreensaverDisplayPolicy.normalizeMode(mode)
        prefs.edit().putString("screensaver_mode", screensaverMode).apply()
        settingsDetailScrollY = settingsContentColumnView
            ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")?.scrollY ?: settingsDetailScrollY
        settingsReturnFocusTag = "screensaver-mode-$screensaverMode"
        refreshSettingsDetail()
        val instruction = if (screensaverMode == ScreensaverDisplayPolicy.MODE_LAUNCHER) {
            "В системных настройках выбери «RFTV Экран ожидания». Если прошивка не позволяет выбрать его, отключи системную заставку, чтобы не было двух экранов ожидания."
        } else {
            "В системных настройках выбери заставку телевизора. Автозапуск заставки RFTV будет остановлен."
        }
        Toast.makeText(this, instruction, Toast.LENGTH_LONG).show()
        openScreensaverSystemSettings()
    }

    private fun openScreensaverSystemSettings() {
        val intents = listOf(
            Intent("android.settings.DREAM_SETTINGS"),
            Intent(Settings.ACTION_DISPLAY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Some OEM firmware does not expose Android Dream settings.
            }
        }
        Toast.makeText(this, "Настройки заставки недоступны в прошивке телевизора", Toast.LENGTH_LONG).show()
    }

    private fun showScreensaver() {
        ScreensaverActivity.launch(this)
    }

    private fun closeControlCenter() {
        controlCenterWallpaperRefreshPending = false
        controlCenterFocusRestoreTag = null
        val overlay = root.findViewWithTag<View>("rftv-control-center") ?: return
        root.removeView(overlay)
        releaseOverlayBackdrop()
        if (::dock.isInitialized) {
            dock.visibility = controlCenterDockPreviousVisibility ?: View.VISIBLE
        }
        controlCenterDockPreviousVisibility = null
        dock.post { refreshDockGlassBackdrop() }
        val previous = controlCenterReturnFocus
        val previousTag = controlCenterReturnFocusTag
        controlCenterReturnFocus = null
        controlCenterReturnFocusTag = null
        root.post {
            val taggedFallback = previousTag?.let { root.findViewWithTag<View>(it) }
            val target = previous?.takeIf {
                it.parent != null && it.isShown && it.isFocusable
            } ?: taggedFallback ?: root.findViewWithTag("rftv-control-center-trigger")
            if (target?.requestFocus() != true) {
                root.findViewWithTag<View>("rftv-control-center-trigger")?.requestFocus()
            }
        }
    }


    private fun addSystemSettings(body: LinearLayout) {
        val selected = RftvWeatherRepository.selectedLocation(this)
        body.addView(sectionLabel("ПОГОДА"))
        body.addView(infoCard("ТЕКУЩИЙ ГОРОД", selected.name,
            "Погода на главном экране и в заставке использует выбранные координаты."))
        body.addView(controlTile("Выбрать город", "Найти населённый пункт вручную") {
            showWeatherCitySearchDialog()
        }.apply { tag = "system-weather-city" },
            LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(8) })
        body.addView(controlTile("Определить местоположение", "Разовый запрос координат по разрешению Android") {
            requestWeatherLocationPermission()
        }.apply { tag = "system-weather-location" },
            LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(8) })
        body.addView(controlTile("Обновить погоду", "Загрузить данные для выбранного города") {
            refreshSelectedWeather()
        }.apply { tag = "system-weather-refresh" },
            LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(14) })

        body.addView(sectionLabel("ЛАУНЧЕР ПО УМОЛЧАНИЮ"))
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeApps = try {
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { resolve ->
                    val info = resolve.activityInfo ?: return@mapNotNull null
                    val label = try { resolve.loadLabel(packageManager).toString() } catch (_: Exception) { info.packageName }
                    label + " · " + info.packageName
                }.distinct().sorted()
        } catch (error: Exception) {
            Log.w("RFTVSettings", "Unable to enumerate HOME activities", error)
            emptyList()
        }
        body.addView(infoCard("НАЙДЕННЫЕ HOME-ПРИЛОЖЕНИЯ",
            if (homeApps.isEmpty()) "Список недоступен" else "Найдено: " + homeApps.size,
            if (homeApps.isEmpty()) "Прошивка не предоставила список HOME-приложений."
            else homeApps.joinToString("\\n")))
        body.addView(controlTile("Открыть системный выбор лаунчера",
            "Подтверждение выполняется средствами Android/прошивки") {
            openHomeLauncherSettings()
        }.apply { tag = "system-home-picker" },
            LinearLayout.LayoutParams(-1, dp(64)))
        body.addView(TextView(this).apply {
            text = "RFTV не назначает себя лаунчером программно. Если StarOS не предоставляет системный экран выбора, назначение нужно выполнить в настройках телевизора."
            textSize = sp(13f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(4), dp(12), dp(4), 0)
            isFocusable = false
        })
    }

    private fun showWeatherCitySearchDialog() {
        val input = android.widget.EditText(this).apply {
            hint = "Например, Екатеринбург"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        }
        val dialog = AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
            .setTitle("Выбрать город")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Найти", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = input.text?.toString()?.trim().orEmpty()
                if (query.length < 2) {
                    input.error = "Введи название города"
                    return@setOnClickListener
                }
                dialog.dismiss()
                val appContext = applicationContext
                networkExecutor.execute {
                    val results = try { RftvWeatherRepository.searchLocations(appContext, query) }
                    catch (error: Exception) {
                        Log.w("RFTVWeather", "City search failed", error)
                        emptyList()
                    }
                    handler.post {
                        if (activityDestroyed || isFinishing) return@post
                        if (results.isEmpty()) {
                            Toast.makeText(this, "Город не найден или нет подключения", Toast.LENGTH_LONG).show()
                            return@post
                        }
                        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                            .setTitle("Выбери населённый пункт")
                            .setItems(results.map { it.name }.toTypedArray()) { _, index ->
                                results.getOrNull(index)?.let { applyWeatherLocation(it) }
                            }
                            .setNegativeButton("Отмена", null)
                            .show()
                    }
                }
            }
        }
        dialog.show()
        input.requestFocus()
    }

    private fun requestWeatherLocationPermission() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            requestPermissions(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ), weatherLocationPermissionRequest)
        } else requestCurrentWeatherLocation()
    }

    private fun requestCurrentWeatherLocation() {
        val manager = getSystemService(LOCATION_SERVICE) as? android.location.LocationManager
        if (manager == null) {
            Toast.makeText(this, "Служба местоположения недоступна", Toast.LENGTH_LONG).show()
            return
        }
        locationListenerReference?.let { previous ->
            try { manager.removeUpdates(previous) } catch (_: Exception) { }
            locationListenerReference = null
        }
        val hasFineLocation = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = if (hasFineLocation) listOf(
            android.location.LocationManager.NETWORK_PROVIDER,
            android.location.LocationManager.GPS_PROVIDER
        ) else listOf(android.location.LocationManager.NETWORK_PROVIDER)
        val provider = providers.firstOrNull {
            try { manager.isProviderEnabled(it) } catch (_: Exception) { false }
        }
        if (provider == null) {
            Toast.makeText(this, "Включи определение местоположения в настройках ТВ", Toast.LENGTH_LONG).show()
            return
        }
        val lastKnown = try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
        if (lastKnown != null && System.currentTimeMillis() - lastKnown.time in 0..1_800_000L) {
            saveDetectedWeatherLocation(lastKnown)
            return
        }
        var timeout: Runnable? = null
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: android.location.Location) {
                timeout?.let { handler.removeCallbacks(it) }
                try { manager.removeUpdates(this) } catch (_: Exception) { }
                if (locationListenerReference === this) locationListenerReference = null
                saveDetectedWeatherLocation(location)
            }
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(providerName: String?, status: Int, extras: android.os.Bundle?) = Unit
            override fun onProviderEnabled(providerName: String) = Unit
            override fun onProviderDisabled(providerName: String) = Unit
        }
        timeout = Runnable {
            try { manager.removeUpdates(listener) } catch (_: Exception) { }
            if (locationListenerReference === listener) locationListenerReference = null
            Toast.makeText(this, "Не удалось получить координаты. Выбери город вручную.", Toast.LENGTH_LONG).show()
        }
        locationListenerReference = listener
        try {
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            timeout?.let { handler.postDelayed(it, 15_000L) }
            Toast.makeText(this, "Определяем местоположение…", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            timeout?.let { handler.removeCallbacks(it) }
            try { manager.removeUpdates(listener) } catch (_: Exception) { }
            locationListenerReference = null
            Log.w("RFTVWeather", "Location request failed", error)
            Toast.makeText(this, "Не удалось определить местоположение. Выбери город вручную.", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveDetectedWeatherLocation(location: android.location.Location) {
        val appContext = applicationContext
        networkExecutor.execute {
            val city = try {
                @Suppress("DEPRECATION")
                android.location.Geocoder(appContext, Locale("ru"))
                    .getFromLocation(location.latitude, location.longitude, 1)
                    ?.firstOrNull()
                    ?.let { it.locality ?: it.subLocality ?: it.subAdminArea ?: it.adminArea }
            } catch (error: Exception) {
                Log.w("RFTVWeather", "Reverse geocoding failed", error)
                null
            }
            val selected = RftvWeatherRepository.Location(
                city?.takeIf { it.isNotBlank() } ?: "Моё местоположение",
                location.latitude,
                location.longitude,
                java.util.TimeZone.getDefault().id
            )
            saveWeatherLocationAndRefresh(selected)
        }
    }

    private fun applyWeatherLocation(location: RftvWeatherRepository.Location) {
        saveWeatherLocationAndRefresh(location)
    }

    private fun saveWeatherLocationAndRefresh(location: RftvWeatherRepository.Location) {
        val appContext = applicationContext
        networkExecutor.execute {
            val saved = RftvWeatherRepository.setLocation(appContext, location)
            if (saved) ScreensaverDashboardRepository.invalidateWeather(appContext)
            val snapshot = if (saved) try {
                RftvWeatherRepository.load(appContext, force = true)
            } catch (error: Exception) {
                Log.w("RFTVWeather", "Weather refresh after location change failed", error)
                null
            } else null
            handler.post {
                if (activityDestroyed || isFinishing) return@post
                if (!saved) {
                    Toast.makeText(this, "Не удалось сохранить город", Toast.LENGTH_LONG).show()
                    return@post
                }
                homeWeatherTextSafeUpdate(snapshot, location.name)
                Toast.makeText(this, "Город погоды: " + location.name, Toast.LENGTH_SHORT).show()
                if (settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 4) {
                    settingsReturnFocusTag = "system-weather-city"
                    refreshSettingsDetail()
                }
            }
        }
    }

    private fun homeWeatherTextSafeUpdate(snapshot: RftvWeatherRepository.Snapshot?, fallbackName: String) {
        if (::homeWeatherText.isInitialized) {
            homeWeatherText.text = snapshot?.summary ?: (fallbackName + "\nПогода временно недоступна")
        }
    }

    private fun refreshSelectedWeather() {
        val appContext = applicationContext
        networkExecutor.execute {
            val result = try { RftvWeatherRepository.load(appContext, force = true) }
            catch (error: Exception) {
                Log.w("RFTVWeather", "Manual weather refresh failed", error)
                null
            }
            handler.post {
                if (activityDestroyed || isFinishing) return@post
                homeWeatherTextSafeUpdate(result, RftvWeatherRepository.selectedLocation(this).name)
                Toast.makeText(this, if (result != null) "Погода обновлена" else "Не удалось обновить погоду", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openHomeLauncherSettings() {
        val candidates = listOf(
            Intent("android.settings.HOME_SETTINGS"),
            Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                if (packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                    startActivity(intent)
                    return
                }
            } catch (error: Exception) {
                Log.w("RFTVSettings", "HOME settings intent unavailable", error)
            }
        }
        Toast.makeText(this, "Системный выбор лаунчера недоступен в прошивке. Открой настройки ТВ вручную.", Toast.LENGTH_LONG).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != weatherLocationPermissionRequest) return
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) requestCurrentWeatherLocation()
        else Toast.makeText(this, "Разрешение не предоставлено. Можно выбрать город вручную.", Toast.LENGTH_LONG).show()
    }

    private fun addAboutSystemSettings(body: LinearLayout) {
        val installedInfo = packageManager.getPackageInfo(packageName, 0)
        val installedVersion = installedInfo.versionName ?: "неизвестно"
        val installedCode = if (Build.VERSION.SDK_INT >= 28) installedInfo.longVersionCode else installedInfo.versionCode.toLong()
        body.addView(infoCard(
            "RFTV LAUNCHER",
            "Версия $installedVersion · build $installedCode",
            "Android TV · package $packageName"
        ))
        val status = TextView(this).apply {
            text = otaStatus
            textSize = sp(RftvDesignSystem.Size.OTA_STATUS_SP)
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isFocusable = false
        }
        body.addView(status)
        val progress = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            this.progress = otaProgress
        }
        body.addView(progress, LinearLayout.LayoutParams(-1, dp(12)).apply { bottomMargin = dp(12) })
        val updateButton = glassButton("Скачать и установить обновление") {
            downloadLatestAndInstall(status, progress)
        }.apply {
            isEnabled = false
            alpha = 0.55f
        }
        otaStatusView = status
        otaUpdateButtonView = updateButton
        otaProgressView = progress
        body.addView(updateButton, LinearLayout.LayoutParams(-1, dp(54)))
        body.addView(glassButton("Проверить обновления") {
            checkForUpdates(status, updateButton)
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        body.addView(glassButton("Открыть релизы GitHub") {
            val releases = "https://github.com/gonscharovd/rftv-launcher/releases"
            val url = prefs.getString("ota_release_url", null)?.takeIf { it.startsWith("$releases/tag/") } ?: releases
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: RuntimeException) {
                status.text = "ТВ не смог открыть браузер. Проверить обновления можно прямо здесь."
            }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        checkForUpdates(status, updateButton)
    }

    private fun postOtaCallback(action: () -> Unit) {
        handler.post {
            if (activityDestroyed || isFinishing || isDestroyed) return@post
            action()
        }
    }

    private fun readOtaArtifact(release: org.json.JSONObject): Pair<String, OtaArtifactIdentity> {
        if (release.optBoolean("draft", true) || release.optBoolean("prerelease", true)) {
            throw IllegalStateException("GitHub не вернул стабильный релиз")
        }
        val assets = release.optJSONArray("assets")
            ?: throw IllegalStateException("В релизе отсутствует список файлов")
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            if (asset.optString("name") != "app-release.apk") continue
            val url = asset.optString("browser_download_url")
                .takeIf { it.startsWith("https://") }
                ?: throw IllegalStateException("Некорректный адрес APK")
            val digest = asset.optString("digest")
                .takeIf { it.startsWith("sha256:") }
                ?.removePrefix("sha256:")
                ?.lowercase(Locale.ROOT)
                ?: throw IllegalStateException("GitHub не предоставил SHA-256 APK")
            return url to OtaArtifactIdentity(
                release.optString("tag_name"), digest, asset.optLong("size", 0L)
            )
        }
        throw IllegalStateException("В стабильном релизе нет app-release.apk")
    }

    private fun checkForUpdates(statusView: TextView, updateButton: TextView) {
        if (otaCheckInProgress || otaInProgress || otaInstallerPreparationInProgress) {
            statusView.text = otaStatus
            updateButton.isEnabled = false
            updateButton.alpha = 0.55f
            return
        }
        otaStatusView = statusView
        otaUpdateButtonView = updateButton
        otaCheckInProgress = true
        otaStatus = "Проверяем последний стабильный релиз GitHub…"
        statusView.text = otaStatus
        updateButton.isEnabled = false
        updateButton.alpha = 0.55f
        val installedVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
        otaCheckFuture = networkExecutor.submit {
            var connection: java.net.HttpURLConnection? = null
            try {
                connection = (URL("https://api.github.com/repos/gonscharovd/rftv-launcher/releases/latest")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "RFTV-Launcher")
                }
                otaConnection.set(connection)
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("GitHub HTTP ${connection.responseCode}")
                }
                val release = org.json.JSONObject(OtaArtifactIdentity.readReleaseMetadata(connection.inputStream))
                val (verifiedUrl, identity) = readOtaArtifact(release)
                val tag = identity.tag
                val verifiedDigest = identity.sha256
                val releaseUrl = release.optString("html_url",
                    "https://github.com/gonscharovd/rftv-launcher/releases")
                val notes = release.optString("body", "").take(3000)
                val comparison = ReleaseVersionPolicy.compare(tag, installedVersion)
                prefs.edit()
                    .putString("ota_url", verifiedUrl)
                    .putString("ota_sha256", verifiedDigest)
                    .putString("ota_asset_name", "app-release.apk")
                    .putString("ota_release_url", releaseUrl)
                    .putString("ota_tag", tag)
                    .putString("ota_changelog", notes)
                    .apply()
                postOtaCallback {
                    otaCheckInProgress = false
                    otaStatus = if (comparison > 0) {
                        "Доступно обновление $tag"
                    } else {
                        "Установлена последняя версия $installedVersion"
                    }
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 3) {
                        (otaStatusView ?: statusView).text = otaStatus
                        val activeButton = otaUpdateButtonView ?: updateButton
                        activeButton.text = if (comparison > 0) "Скачать и установить $tag" else "Обновлений нет"
                        activeButton.isEnabled = comparison > 0
                        activeButton.alpha = if (comparison > 0) 1f else 0.55f
                    }
                }
            } catch (error: Exception) {
                postOtaCallback {
                    otaCheckInProgress = false
                    otaStatus = "Не удалось проверить обновления: ${error.message ?: "ошибка сети"}"
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 3) {
                        (otaStatusView ?: statusView).text = otaStatus
                        val activeButton = otaUpdateButtonView ?: updateButton
                        activeButton.isEnabled = false
                        activeButton.alpha = 0.55f
                    }
                }
            } finally {
                otaConnection.compareAndSet(connection, null)
                connection?.disconnect()
            }
        }
    }
    private fun downloadLatestAndInstall(
        statusView: TextView,
        progressView: android.widget.ProgressBar
    ) {
        if (otaInProgress || otaInstallerPreparationInProgress) {
            statusView.text = "Обновление уже выполняется."
            return
        }
        otaStatusView = statusView
        otaProgressView = progressView
        otaInProgress = true
        otaProgress = 0
        otaStatus = "Ищем последний стабильный релиз GitHub…"
        statusView.text = otaStatus
        progressView.progress = 0

        otaReleaseFuture = networkExecutor.submit {
            var connection: java.net.HttpURLConnection? = null
            try {
                connection = (URL("https://api.github.com/repos/gonscharovd/rftv-launcher/releases/latest")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "RFTV-Launcher")
                }
                otaConnection.set(connection)
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("GitHub HTTP ${connection.responseCode}")
                }
                val release = org.json.JSONObject(OtaArtifactIdentity.readReleaseMetadata(connection.inputStream))
                val (verifiedApkUrl, identity) = readOtaArtifact(release)
                val tag = identity.tag
                val verifiedDigest = identity.sha256
                val releaseUrl = release.optString("html_url",
                    "https://github.com/gonscharovd/rftv-launcher/releases")
                val notes = release.optString("body", "").take(3000)
                prefs.edit()
                    .putString("ota_url", verifiedApkUrl)
                    .putString("ota_sha256", verifiedDigest)
                    .putString("ota_asset_name", "app-release.apk")
                    .putString("ota_release_url", releaseUrl)
                    .putString("ota_tag", tag)
                    .putString("ota_changelog", notes)
                    .apply()
                postOtaCallback {
                    otaStatus = "Найден стабильный релиз $tag · загружаем APK…"
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 3) {
                        (otaStatusView ?: statusView).text = otaStatus
                    }
                    downloadOta(verifiedApkUrl, identity) { value, message ->
                        otaProgress = value
                        otaStatus = message
                        if (page == "panel" && settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 3) {
                            (otaStatusView ?: statusView).text = message
                            (otaProgressView ?: progressView).progress = value
                        }
                    }
                }
            } catch (error: Exception) {
                postOtaCallback {
                    otaInProgress = false
                    otaStatus = "Не удалось начать обновление: ${error.message ?: "ошибка сети"}"
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible && settingsSelectedIndex == 3) {
                        (otaStatusView ?: statusView).text = otaStatus
                    }
                }
            } finally {
                otaConnection.compareAndSet(connection, null)
                connection?.disconnect()
            }
        }
    }
    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApk(apk: File, identity: OtaArtifactIdentity) {
        if (!apk.isFile || apk.length() != identity.size) {
            throw IllegalStateException("Размер APK не совпадает с GitHub Release")
        }
        if (!identity.matchesFile(apk.length(), sha256(apk))) {
            throw IllegalStateException("SHA-256 не совпадает с GitHub Release. Обновление отменено.")
        }
        // Android 9 can return signingInfo=null for APK archives even when the
        // archive is correctly signed. Request both modern and legacy metadata.
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val candidate = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IllegalStateException("APK повреждён или не содержит корректный Android manifest")
        if (candidate.packageName != packageName) {
            throw IllegalStateException("Неверный package name: ${candidate.packageName}")
        }
        if (!identity.matchesVersion(candidate.versionName)) {
            throw IllegalStateException("Версия APK не совпадает с тегом GitHub Release")
        }
        val minSdk = candidate.applicationInfo?.minSdkVersion
            ?: throw IllegalStateException("Не удалось прочитать минимальную версию Android")
        if (minSdk > Build.VERSION.SDK_INT) {
            throw IllegalStateException("APK требует Android API $minSdk")
        }
        val installed = packageManager.getPackageInfo(packageName, flags)
        val candidateCode = if (Build.VERSION.SDK_INT >= 28) candidate.longVersionCode else candidate.versionCode.toLong()
        val installedCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
        if (candidateCode <= installedCode) {
            throw IllegalStateException("versionCode обновления ($candidateCode) должен быть больше установленного ($installedCode)")
        }

        @Suppress("DEPRECATION")
        fun certificateDigests(info: android.content.pm.PackageInfo, source: String): Set<String> {
            // Prefer SigningInfo, but fall back to PackageInfo.signatures. Some
            // Android 9 PackageParser paths populate only the legacy field.
            val modern = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else null
            val signatures = modern?.takeIf { it.isNotEmpty() }
                ?: info.signatures?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Не удалось прочитать сертификат $source (SigningInfo и signatures пусты)")
            if (signatures.isEmpty()) throw IllegalStateException("$source не имеет сертификата подписи")
            return signatures.map {
                java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte) }
            }.toSet()
        }
        if (certificateDigests(candidate, "скачанного APK") != certificateDigests(installed, "установленного приложения")) {
            throw IllegalStateException("Сертификат APK не совпадает с установленным приложением. Обновление отменено.")
        }

        java.util.zip.ZipFile(apk).use { zip ->
            val entries = zip.entries()
            val nativeAbis = mutableSetOf<String>()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    nativeAbis.add(name.removePrefix("lib/").substringBefore('/'))
                }
            }
            if (!OtaArtifactIdentity.supportsDeviceAbi(nativeAbis, Build.SUPPORTED_ABIS.toSet())) {
                throw IllegalStateException("APK не содержит native-библиотеки для ABI этого устройства")
            }
        }
    }

    private fun downloadOta(address: String, identity: OtaArtifactIdentity, update: (Int, String) -> Unit) {
        if (otaDownloadFuture?.isDone == false) {
            update(otaProgress, otaStatus)
            return
        }
        otaStatus = "Загрузка обновления…"
        otaProgress = 0
        otaDownloadFuture = networkExecutor.submit {
            var connection: java.net.HttpURLConnection? = null
            val apk = pendingOtaApk()
            val directory = apk.parentFile ?: filesDir
            val temporary = File(directory, "rftv-update.apk.part")
            var lastPercent = -1
            try {
                apk.delete()
                temporary.delete()
                connection = (URL(address).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "RFTV-Launcher")
                }
                otaConnection.set(connection)
                connection.connect()
                if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
                val total = identity.size
                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var received = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException("OTA download cancelled")
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            received += count
                            if (received > identity.size) throw IllegalStateException("Загрузка превышает размер APK в GitHub Release")
                            output.write(buffer, 0, count)
                            val percent = (received * 100 / total).toInt().coerceIn(0, 99)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                val message = "Загрузка OTA: ${if (percent > 0) "$percent%" else "получено ${received / 1024} КБ"}"
                                postOtaCallback { update(percent, message) }
                            }
                        }
                    }
                }
                verifyDownloadedApk(temporary, identity)
                if (!temporary.renameTo(apk)) throw IllegalStateException("Не удалось сохранить проверенный APK")
                postOtaCallback {
                    otaProgress = 100
                    otaStatus = "Проверки пройдены · запускаем системный установщик"
                    update(100, otaStatus)
                    installOta(apk, identity)
                }
            } catch (error: Exception) {
                temporary.delete()
                apk.delete()
                postOtaCallback {
                    otaStatus = "OTA отменено: ${error.message ?: "проверка или загрузка не удалась"}"
                    update(otaProgress, otaStatus)
                }
            } finally {
                otaConnection.compareAndSet(connection, null)
                connection?.disconnect()
                postOtaCallback { otaInProgress = false }
            }
        }
    }
    private fun pendingOtaApk(): File =
        File(filesDir, "rftv-update.apk")

    private fun clearPendingOtaPermission() {
        prefs.edit().remove("ota_install_pending_permission")
            .remove("ota_pending_tag").remove("ota_pending_sha256").remove("ota_pending_size").apply()
    }

    private fun installOta(apk: File, identity: OtaArtifactIdentity) {
        if (otaInstallerPreparationInProgress) return
        // Permission checks and the system permission screen must remain on the UI thread.
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            prefs.edit().putBoolean("ota_install_pending_permission", true)
                .putString("ota_pending_tag", identity.tag)
                .putString("ota_pending_sha256", identity.sha256)
                .putLong("ota_pending_size", identity.size).apply()
            otaStatus = "Разреши установку неизвестных приложений для RFTV. После возврата установка продолжится автоматически."
            otaStatusView?.text = otaStatus
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                clearPendingOtaPermission()
                otaStatus = "На этой прошивке не удалось открыть разрешение на установку."
                otaStatusView?.text = otaStatus
            }
            return
        }
        clearPendingOtaPermission()
        otaInstallerPreparationInProgress = true
        otaStatus = "Подготавливаем установку обновления…"
        otaStatusView?.text = otaStatus
        networkExecutor.submit {
            var uncommittedSessionId: Int? = null
            try {
                // Recheck the exact downloaded artifact immediately before staging,
                // including the path resumed after granting installation permission.
                verifyDownloadedApk(apk, identity)
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(packageName)
                params.setSize(identity.size)
                val sessionId = installer.createSession(params)
                uncommittedSessionId = sessionId
                installer.openSession(sessionId).use { session ->
                    apk.inputStream().use { input ->
                        session.openWrite("rftv-update", 0, apk.length()).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val callback = Intent(applicationContext, OtaInstallReceiver::class.java)
                    val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(applicationContext, sessionId, callback, pendingFlags)
                    session.commit(pending.intentSender)
                }
                uncommittedSessionId = null
                postOtaCallback {
                    otaInstallerPreparationInProgress = false
                    otaStatus = "Пакет передан установщику Android"
                    otaStatusView?.text = otaStatus
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible) refreshSettingsDetail()
                }
            } catch (error: Exception) {
                uncommittedSessionId?.let { id ->
                    runCatching { packageManager.packageInstaller.abandonSession(id) }
                }
                postOtaCallback {
                    otaInstallerPreparationInProgress = false
                    otaStatus = "Не удалось запустить установку: ${error.message ?: "ошибка"}"
                    otaStatusView?.text = otaStatus
                    if (page == "panel" && settingsNavigationActive && settingsHubVisible) refreshSettingsDetail()
                }
            }
        }
    }
    private fun showLauncherSettings() {
        settingsDetailFocusListener?.let { listener ->
            if (::root.isInitialized && root.viewTreeObserver.isAlive) {
                root.viewTreeObserver.removeOnGlobalFocusChangeListener(listener)
            }
        }
        settingsDetailFocusListener = null
        settingsDetailRefresh = null
        settingsShellView = null
        settingsHeaderTextView = null
        settingsBrandTextView = null
        settingsCaptionTextView = null
        otaStatusView = null
        otaUpdateButtonView = null
        otaProgressView = null
        panelBackStack.clear()
        // Hide Control Center before capture so the Settings backdrop contains the Home wallpaper,
        // not a screenshot of the panel that is being replaced.
        root.findViewWithTag<View>("rftv-control-center")?.visibility = View.GONE
        val settingsBackdropSnapshot = captureBackdropSnapshot()
        homeDockBackdropView = null
        dockBackdropGeneration++
        releaseOverlayBackdrop()
        settingsNavigationActive = true
        settingsHubVisible = true
        page = "panel"
        activePanelTitle = "Настройки RFTV"
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(carouselTask)
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
        }
        addGlassBackdrop(root, settingsBackdropSnapshot)
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = RftvDesignSystem.settingsShellSurface(this@MainActivity, isDarkTheme())
            setPadding(dp(44), dp(28), dp(48), dp(22))
            elevation = dp(RftvDesignSystem.Elevation.PANEL_DP).toFloat()
        }
        settingsShellView = shell
        val sidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            background = RftvDesignSystem.settingsSidebarSurface(this@MainActivity, isDarkTheme())
            setPadding(0, 0, 0, 0)
        }
        val brandTitle = TextView(this).apply {
            text = "RFTV"; textSize = sp(RftvDesignSystem.Size.SETTINGS_BRAND_TEXT_SP); typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme())); setPadding(dp(10), dp(4), dp(10), dp(2))
        }
        settingsBrandTextView = brandTitle
        sidebar.addView(brandTitle)
        val sidebarCaption = TextView(this).apply {
            text = "НАСТРОЙКИ"; textSize = sp(RftvDesignSystem.Size.SETTINGS_CAPTION_TEXT_SP); letterSpacing = .14f
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme())); setPadding(dp(10), 0, dp(10), dp(18))
        }
        settingsCaptionTextView = sidebarCaption
        sidebar.addView(sidebarCaption)
        // The navigation list must scroll independently on compact TV panels;
        // otherwise the last sections can be clipped on high-density 720p TVs.
        val navigationScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            clipChildren = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val navigationList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
            clipChildren = false
            clipToPadding = false
        }
        navigationScroll.addView(navigationList)
        sidebar.addView(navigationScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        settingsSidebarView = sidebar
        val contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, 0, 0, 0)
        }
        settingsContentColumnView = contentColumn
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val settingsHeaderTitle = TextView(this).apply {
            text = "Настройки"; textSize = sp(RftvDesignSystem.Size.SETTINGS_HEADER_TEXT_SP); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        }
        settingsHeaderTextView = settingsHeaderTitle
        header.addView(settingsHeaderTitle, LinearLayout.LayoutParams(0, -2, 1f))
        contentColumn.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(16); topMargin = dp(14); bottomMargin = dp(12)
        })
        val detailScroll = ScrollView(this).apply {
            tag = "rftv-settings-detail-scroll"
            clipToPadding = false
            clipChildren = false
        }
        val detail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(18), dp(8), dp(18), dp(28))
        }
        detailScroll.addView(detail)
        contentColumn.addView(detailScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val sections = listOf(
            "Внешний вид" to "Тема, обои, Dock и заставка",
            "Приложения" to "Все приложения и скрытые",
            "TV Manager" to "Данные, настройки и очистка пакетов",
            "О лаунчере" to "Версия и OTA-обновления",
            "Система" to "Погода и лаунчер по умолчанию"
        )
        val navItems = mutableListOf<LinearLayout>()
        settingsNavViews.clear()
        settingsEntryFocusView = null
        var selectedIndex = settingsSelectedIndex
        fun findFirstFocusable(view: View): View? {
            if (view.isFocusable && view.isEnabled && view.visibility == View.VISIBLE) return view
            if (view is ViewGroup) {
                for (childIndex in 0 until view.childCount) {
                    val found = findFirstFocusable(view.getChildAt(childIndex))
                    if (found != null) return found
                }
            }
            return null
        }

        fun nestedSettingsTile(
            returnTag: String,
            title: String,
            subtitle: String,
            action: () -> Unit
        ): View = controlTile(title, subtitle) {
            settingsReturnFocusTag = returnTag
            settingsSidebarScrollY = navigationScroll.scrollY
            settingsDetailScrollY = detailScroll.scrollY
            settingsHubVisible = false
            action()
        }.apply {
            tag = returnTag
        }

        fun refreshNavigation() {
            navItems.forEachIndexed { index, item ->
                val focused = item.hasFocus()
                val selected = index == selectedIndex
                item.background = RftvDesignSystem.settingsNavigationSurface(this, focused, selected, isDarkTheme())
                val iconBox = item.getChildAt(0) as FrameLayout
                val icon = iconBox.getChildAt(0) as RftvControlIconView
                val label = item.getChildAt(1) as TextView
                iconBox.background = RftvDesignSystem.settingsNavIconSurface(this, focused, isDarkTheme())
                icon.setTint(RftvDesignSystem.settingsNavigationTextColor(isDarkTheme(), focused, selected, icon = true))
                label.setTextColor(RftvDesignSystem.settingsNavigationTextColor(isDarkTheme(), focused, selected, icon = false))
            }
        }
        fun renderSection(index: Int) {
            if (selectedIndex != index) {
                settingsReturnFocusTag = null
                settingsDetailScrollY = 0
                detailScroll.scrollTo(0, 0)
            }
            selectedIndex = index.coerceIn(0, sections.lastIndex)
            settingsSelectedIndex = selectedIndex
            refreshNavigation()
            detail.removeAllViews()
            header.visibility = View.GONE
            when (selectedIndex) {
                0 -> addWallpaperSettings(detail)
                1 -> {
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_APP_CATALOG,
                        "Все приложения",
                        "Установленные приложения, дата установки и размер APK"
                    ) { showInstalledAppsTable() }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_HIDDEN_APPS,
                        "Скрытые приложения",
                        "Восстановить приложения, скрытые из Dock и каталога"
                    ) { showHiddenAppsPage() }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
                }
                2 -> {
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_DEVICE_INFO,
                        "Данные о ТВ",
                        "Модель, прошивка, CPU, память, экран и приложения"
                    ) { showTvDeviceInfo() }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS,
                        "Настройки менеджера",
                        "Получить доступ, проверить журнал и восстановить приложения"
                    ) { showTvManagerSettings() }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_CLEANUP,
                        "Автоматическая очистка",
                        "Проверенные приложения для этой прошивки"
                    ) { showTvAutomaticCleanup() }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_DISABLED,
                        "Ручная очистка",
                        "Все приложения, их назначение и доступные действия"
                    ) { showTvManualCleanup() }, LinearLayout.LayoutParams(-1, dp(68)))
                }
                3 -> addAboutSystemSettings(detail)
                else -> addSystemSettings(detail)
            }
            val firstRight = findFirstFocusable(detail)
            settingsEntryFocusView = firstRight
            if (firstRight != null) {
                if (firstRight.id == View.NO_ID) firstRight.id = View.generateViewId()
                navItems.forEach { it.nextFocusRightId = firstRight.id }
                firstRight.nextFocusLeftId = navItems.getOrNull(selectedIndex)?.id ?: View.NO_ID
                firstRight.nextFocusUpId = firstRight.id
            }
        }
        settingsDetailRefresh = { renderSection(settingsSelectedIndex) }
        sections.forEachIndexed { index, section ->
            val item = LinearLayout(this).apply {
                id = View.generateViewId()
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                minimumHeight = dp(RftvDesignSystem.Size.SETTINGS_NAV_ITEM_HEIGHT)
                setPadding(dp(10), dp(8), dp(16), dp(8))
                background = RftvDesignSystem.settingsNavigationSurface(this@MainActivity, focused = false, selected = false, dark = isDarkTheme())
                val iconBox = FrameLayout(this@MainActivity).apply {
                    background = RftvDesignSystem.settingsNavIconSurface(this@MainActivity, focused = false, dark = isDarkTheme())
                }
                iconBox.addView(RftvControlIconView(this@MainActivity, SettingsNavigationSpec.iconFor(index)).apply {
                    setTint(RftvDesignSystem.secondaryText(isDarkTheme()))
                }, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
                addView(iconBox, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(14) })
                addView(TextView(this@MainActivity).apply {
                    text = section.first
                    textSize = sp(RftvDesignSystem.Size.SETTINGS_NAV_LABEL_SP)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                    maxLines = 1
                }, LinearLayout.LayoutParams(-2, -2))
                setOnFocusChangeListener { view, focused ->
                    if (focused && selectedIndex != index) renderSection(index)
                    else refreshNavigation()
                    if (focused) {
                        navigationScroll.post {
                            val focusRect = Rect(0, 0, view.width, view.height)
                            navigationScroll.offsetDescendantRectToMyCoords(view, focusRect)
                            val visibleTop = navigationScroll.scrollY
                            val visibleBottom = visibleTop + navigationScroll.height
                            when {
                                focusRect.top < visibleTop -> navigationScroll.scrollTo(0, focusRect.top.coerceAtLeast(0))
                                focusRect.bottom > visibleBottom ->
                                    navigationScroll.scrollTo(0, (focusRect.bottom - navigationScroll.height).coerceAtLeast(0))
                            }
                        }
                    }
                    RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
                }
                setOnClickListener { renderSection(index) }
            }
            navItems += item
            settingsNavViews += item
            navigationList.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
        navItems.forEachIndexed { index, item ->
            item.nextFocusUpId = navItems.getOrNull(index - 1)?.id ?: item.id
            item.nextFocusDownId = navItems.getOrNull(index + 1)?.id ?: item.id
            item.nextFocusLeftId = item.id
        }
        val settingsScreenWidthDp = RftvDesignSystem.designScreenWidthUnits(this)
        val settingsSidebarWidth = dp(RftvDesignSystem.settingsSidebarWidthDp(settingsScreenWidthDp))
        shell.addView(sidebar, LinearLayout.LayoutParams(settingsSidebarWidth, -1).apply { rightMargin = dp(26) })
        shell.addView(contentColumn, LinearLayout.LayoutParams(0, -1, 1f))
        shell.alpha = 0f
        shell.scaleX = 0.985f
        shell.scaleY = 0.985f
        root.addView(shell, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        settingsDetailFocusListener?.let { previous ->
            if (root.viewTreeObserver.isAlive) {
                root.viewTreeObserver.removeOnGlobalFocusChangeListener(previous)
            }
        }
        val focusScrollListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, focused ->
            if (focused != null && isDescendantOf(focused, detailScroll)) {
                detailScroll.post {
                    if (focused.parent == null || !isDescendantOf(focused, detailScroll)) return@post
                    val rect = Rect(0, 0, focused.width, focused.height)
                    detailScroll.offsetDescendantRectToMyCoords(focused, rect)
                    val top = detailScroll.scrollY
                    val bottom = top + detailScroll.height
                    when {
                        rect.top < top + dp(12) -> detailScroll.scrollTo(0, (rect.top - dp(12)).coerceAtLeast(0))
                        rect.bottom > bottom - dp(12) ->
                            detailScroll.scrollTo(0, rect.bottom - detailScroll.height + dp(12))
                    }
                }
            }
        }
        root.viewTreeObserver.addOnGlobalFocusChangeListener(focusScrollListener)
        settingsDetailFocusListener = focusScrollListener
        shell.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(RftvDesignSystem.Motion.SECONDARY_REVEAL_DURATION_MS)
            .start()
        renderSection(settingsSelectedIndex)
        sidebar.post {
            navigationScroll.scrollTo(0, settingsSidebarScrollY)
            detailScroll.scrollTo(0, settingsDetailScrollY)
            val returnTag = settingsReturnFocusTag
            val returnTarget = returnTag?.let { detail.findViewWithTag<View>(it) }
            if (returnTarget?.requestFocus() == true) {
                settingsReturnFocusTag = null
            } else {
                navItems.getOrNull(settingsSelectedIndex)?.requestFocus()
            }
        }
    }

    private fun refreshSettingsDetail() {
        val render = settingsDetailRefresh
        if (!settingsNavigationActive || !settingsHubVisible || render == null) {
            showLauncherSettings()
            return
        }
        val currentScroll = settingsContentColumnView
            ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")
        settingsDetailScrollY = currentScroll?.scrollY ?: settingsDetailScrollY
        if (settingsReturnFocusTag.isNullOrBlank()) {
            settingsReturnFocusTag = currentScroll?.findFocus()?.tag as? String
        }
        render()
        settingsShellView?.background = RftvDesignSystem.settingsShellSurface(this, isDarkTheme())
        settingsSidebarView?.background = RftvDesignSystem.settingsSidebarSurface(this, isDarkTheme())
        settingsHeaderTextView?.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        settingsBrandTextView?.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        settingsCaptionTextView?.setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
        val updatedScroll = settingsContentColumnView
            ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")
        updatedScroll?.post {
            updatedScroll.scrollTo(0, settingsDetailScrollY)
            val returnTarget = settingsReturnFocusTag?.let { updatedScroll.findViewWithTag<View>(it) }
            if (returnTarget?.requestFocus() == true) settingsReturnFocusTag = null
        }
    }
    private fun clearSettingsViewReferences() {
        settingsDetailFocusListener?.let { listener ->
            if (::root.isInitialized && root.viewTreeObserver.isAlive) {
                root.viewTreeObserver.removeOnGlobalFocusChangeListener(listener)
            }
        }
        settingsDetailFocusListener = null
        settingsDetailRefresh = null
        settingsShellView = null
        settingsHeaderTextView = null
        settingsBrandTextView = null
        settingsCaptionTextView = null
        settingsSidebarView = null
        settingsContentColumnView = null
        settingsEntryFocusView = null
        settingsNavViews.clear()
        otaStatusView = null
        otaUpdateButtonView = null
        otaProgressView = null
    }
        private fun showAppCatalog() {
        val visibleApps = installedApps
            .filter { it.packageName !in hiddenPackages }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }

        showPanel("Каталог приложений") { body ->
            if (visibleApps.isEmpty()) {
                body.addView(TextView(this).apply {
                    text = "Нет приложений"
                    textSize = sp(16f)
                    setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(32), dp(16), dp(32))
                    isFocusable = false
                }, LinearLayout.LayoutParams(-1, -2))
                return@showPanel
            }

            val screenWidth = resources.displayMetrics.widthPixels
            val panelWidth = (screenWidth * RftvDesignSystem.Size.CATALOG_PANEL_WIDTH_FRACTION).toInt()
            val contentWidth = (panelWidth - dp(72)).coerceAtLeast(dp(420))
            val columns = AppCatalogPolicy.columnsFor(visibleApps.size, RftvDesignSystem.Grid.APP_CATALOG_COLUMNS)
            val rows = AppCatalogPolicy.rowsFor(visibleApps.size, columns)
            val tileHeight = AppCatalogPolicy.tileHeightUnits(rows)
            val iconSize = AppCatalogPolicy.iconSizeUnits(tileHeight)
            val cellWidth = contentWidth / columns
            val grid = GridLayout(this).apply {
                columnCount = columns
                orientation = GridLayout.HORIZONTAL
                useDefaultMargins = false
                alignmentMode = GridLayout.ALIGN_BOUNDS
                setPadding(dp(4), dp(2), dp(4), dp(2))
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val tiles = mutableListOf<View>()
            visibleApps.forEachIndexed { index, app ->
                val icon = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = app.label
                    isFocusable = false
                    background = appIconImageMask()
                    clipToOutline = true
                }
                val iconFrame = createAppIconFrame(icon)
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isClickable = true
                    tag = app.packageName
                    contentDescription = app.label
                    setBackgroundColor(Color.TRANSPARENT)
                    setPadding(dp(4), dp(3), dp(4), dp(3))
                    setOnFocusChangeListener { view, focused ->
                        setAppIconFocused(iconFrame, focused)
                        RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
                        if (focused) catalogFocusedPackage = app.packageName
                    }
                    setOnClickListener { launchApp(app.packageName) }
                    setOnLongClickListener { showAppActions(app); true }
                }
                val label = TextView(this).apply {
                    text = app.label
                    textSize = sp(RftvDesignSystem.Size.CATALOG_APP_LABEL_SP)
                    setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(3), 0, 0)
                }
                tile.addView(iconFrame, LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)))
                tile.addView(label, LinearLayout.LayoutParams(-1, dp(32)))
                val id = View.generateViewId()
                tile.id = id
                tiles += tile
                grid.addView(tile, GridLayout.LayoutParams(
                    GridLayout.spec(index / columns),
                    GridLayout.spec(index % columns)
                ).apply {
                    width = cellWidth
                    height = dp(tileHeight)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
                icon.tag = "rftv-app-icon:${app.packageName}"
                loadCatalogIcon(app.packageName, icon)
            }
            tiles.forEachIndexed { index, tile ->
                val column = index % columns
                tile.nextFocusLeftId = tiles.getOrNull(if (column > 0) index - 1 else index)?.id ?: tile.id
                tile.nextFocusRightId = tiles.getOrNull(if (column < columns - 1 && index + 1 < tiles.size) index + 1 else index)?.id ?: tile.id
                tile.nextFocusUpId = tiles.getOrNull(index - columns)?.id ?: tile.id
                tile.nextFocusDownId = tiles.getOrNull(index + columns)?.id ?: tile.id
            }
            body.addView(grid, LinearLayout.LayoutParams(-1, -2))
            body.post {
                val target = tiles.firstOrNull { it.tag == catalogFocusedPackage } ?: tiles.firstOrNull()
                target?.requestFocus()
                if (target != null) {
                    val rect = Rect(0, 0, target.width, target.height)
                    target.requestRectangleOnScreen(rect, true)
                }
            }
        }
    }

    private fun showInstalledAppsTable(focusPackage: String? = null) {
        val apps = installedApps
            .filter { it.packageName !in hiddenPackages }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
        val generation = ++appListGeneration
        showPanel("Все приложения", fullScreen = true, showHeader = false) { body ->
            if (apps.isEmpty()) {
                body.addView(infoCard("ПРИЛОЖЕНИЯ", "Список пуст", "Нет доступных установленных приложений."))
                return@showPanel
            }
            val loading = infoCard("ПРИЛОЖЕНИЯ", "Подготавливаем список…",
                "Получаем дату установки и размер APK в фоновом режиме.")
            body.addView(loading, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            appIconExecutor.execute {
                val manager = applicationContext.packageManager
                val metadata = apps.associate { app ->
                    val info = try {
                        manager.getPackageInfo(app.packageName, 0)
                    } catch (_: Exception) {
                        null
                    }
                    val paths = info?.applicationInfo?.let { application ->
                        listOfNotNull(application.sourceDir) + (application.splitSourceDirs?.toList() ?: emptyList())
                    }.orEmpty().distinct()
                    val size = paths.sumOf { path ->
                        try { File(path).length().coerceAtLeast(0L) } catch (_: Exception) { 0L }
                    }
                    app.packageName to AppListMetadata(info?.firstInstallTime ?: 0L, size)
                }
                handler.post {
                    if (activityDestroyed || generation != appListGeneration ||
                        page != "panel" || activePanelTitle != "Все приложения") return@post
                    body.removeView(loading)
                    apps.forEach { app ->
                        val details = metadata[app.packageName]
                        val installed = if ((details?.firstInstallTime ?: 0L) > 0L) {
                            SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                                .format(Date(details!!.firstInstallTime))
                        } else "дата неизвестна"
                        val size = details?.apkSizeBytes?.takeIf { it > 0L }?.let(::formatAppSize) ?: "размер недоступен"
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            clipChildren = false
                            clipToPadding = false
                            setPadding(dp(6), dp(4), dp(6), dp(4))
                        }
                        val appButton = LinearLayout(this).apply {
                            id = View.generateViewId()
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            isFocusable = true
                            isFocusableInTouchMode = true
                            isClickable = true
                            tag = app.packageName
                            setPadding(dp(4), dp(4), dp(8), dp(4))
                            background = RftvDesignSystem.interactiveSurface(
                                this@MainActivity, false, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                            )
                            setOnFocusChangeListener { view, focused ->
                                view.background = RftvDesignSystem.interactiveSurface(
                                    this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                                )
                            }
                            setOnClickListener { launchApp(app.packageName) }
                            setOnLongClickListener { showAppActions(app); true }
                        }
                        val icon = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            background = appIconImageMask()
                            clipToOutline = true
                            contentDescription = app.label
                            isFocusable = false
                            tag = "rftv-app-icon:${app.packageName}"
                        }
                        appButton.addView(createAppIconFrame(icon), LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                            rightMargin = dp(12)
                        })
                        val textColumn = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        textColumn.addView(TextView(this).apply {
                            text = app.label
                            textSize = sp(15f)
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(-1, -2))
                        textColumn.addView(TextView(this).apply {
                            text = "Установлено: $installed   ·   APK: $size"
                            textSize = sp(11f)
                            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(-1, -2))
                        appButton.addView(textColumn, LinearLayout.LayoutParams(0, -1, 1f))
                        val settings = TextView(this).apply {
                            id = View.generateViewId()
                            text = "⚙"
                            textSize = sp(23f)
                            gravity = Gravity.CENTER
                            contentDescription = "Системные настройки приложения ${app.label}"
                            isFocusable = true
                            isFocusableInTouchMode = true
                            isClickable = true
                            tag = app.packageName
                            background = RftvDesignSystem.interactiveSurface(
                                this@MainActivity, false, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                            )
                            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                            setOnFocusChangeListener { view, focused ->
                                view.background = RftvDesignSystem.interactiveSurface(
                                    this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                                )
                            }
                            setOnClickListener { openAppDetails(app) }
                        }
                        appButton.nextFocusRightId = settings.id
                        settings.nextFocusLeftId = appButton.id
                        row.addView(appButton, LinearLayout.LayoutParams(0, dp(60), 1f))
                        row.addView(settings, LinearLayout.LayoutParams(dp(54), dp(54)).apply {
                            leftMargin = dp(8)
                        })
                        body.addView(row, LinearLayout.LayoutParams(-1, dp(68)).apply {
                            bottomMargin = dp(6)
                        })
                        loadCatalogIcon(app.packageName, icon)
                    }
                    val targetFocusPackage = focusPackage ?: apps.firstOrNull()?.packageName
                    if (targetFocusPackage != null) {
                        body.post {
                            body.findViewWithTag<View>(targetFocusPackage)?.requestFocus()
                        }
                    }
                }
            }
        }
    }

    private fun formatAppSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes Б"
        if (bytes < 1024L * 1024L) return String.format(Locale.getDefault(), "%.0f КБ", bytes / 1024.0)
        return String.format(Locale.getDefault(), "%.1f МБ", bytes / (1024.0 * 1024.0))
    }

    private fun appIconImageMask(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        cornerRadius = dp(RftvDesignSystem.Radius.APP_ICON).toFloat()
    }

    private fun createAppIconFrame(image: ImageView): FrameLayout = FrameLayout(this).apply {
        isFocusable = false
        clipChildren = false
        clipToPadding = false
        setPadding(dp(RftvDesignSystem.Size.APP_ICON_FRAME_INSET), dp(RftvDesignSystem.Size.APP_ICON_FRAME_INSET),
            dp(RftvDesignSystem.Size.APP_ICON_FRAME_INSET), dp(RftvDesignSystem.Size.APP_ICON_FRAME_INSET))
        background = appIconFocusSurface(false)
        addView(image, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        tag = "rftv-app-icon-frame"
    }

    private fun appIconFocusSurface(focused: Boolean): GradientDrawable = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        cornerRadius = dp(RftvDesignSystem.Radius.APP_ICON).toFloat()
        setStroke(
            dp(if (focused) RftvDesignSystem.Size.APP_ICON_FOCUS_STROKE else 1),
            if (focused) RftvDesignSystem.focusOutlineColor(isDarkTheme()) else Color.TRANSPARENT
        )
    }

    private fun setAppIconFocused(frame: View, focused: Boolean) {
        frame.background = appIconFocusSurface(focused)
    }

    private fun loadCatalogIcon(packageId: String, target: ImageView, sizeDp: Int = 96) {
        val iconKey = if (sizeDp == 96) packageId else "$packageId@$sizeDp"
        val imageTag = "rftv-app-icon:$iconKey"
        target.tag = imageTag
        val cached = appIconCache.get(iconKey)
        if (cached != null && !cached.isRecycled) {
            target.setImageBitmap(cached)
            return
        }

        // A catalog can be opened repeatedly while icons are still decoding. Keep one
        // in-flight decode per package and route its result to the currently attached tile.
        val requestToken = Any()
        if (appIconRequests.putIfAbsent(iconKey, requestToken) != null) return
        val appContext = applicationContext
        val appPackageManager = appContext.packageManager
        val iconSize = dp(sizeDp)
        val activityReference = WeakReference(this)
        val targetReference = WeakReference(target)
        try {
            appIconExecutor.execute {
                val bitmap = try {
                    val drawable = appPackageManager.getApplicationIcon(packageId)
                    Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888).also { output ->
                        val canvas = Canvas(output)
                        drawable.setBounds(0, 0, iconSize, iconSize)
                        drawable.draw(canvas)
                    }
                } catch (_: Exception) {
                    null
                }

                val activity = activityReference.get()
                if (bitmap == null) {
                    activity?.appIconRequests?.remove(iconKey, requestToken)
                    return@execute
                }
                val accepted = activity != null && synchronized(activity.appIconRequestLock) {
                    if (activity.activityDestroyed ||
                        activity.appIconRequests[iconKey] !== requestToken
                    ) {
                        false
                    } else {
                        activity.appIconCache.put(iconKey, bitmap)
                        true
                    }
                }
                if (!accepted) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    activity?.appIconRequests?.remove(iconKey, requestToken)
                    return@execute
                }

                val posted = activity!!.handler.post {
                    val currentActivity = activityReference.get() ?: return@post
                    if (currentActivity.activityDestroyed || bitmap.isRecycled ||
                        currentActivity.appIconRequests[iconKey] !== requestToken
                    ) {
                        currentActivity.appIconRequests.remove(iconKey, requestToken)
                        return@post
                    }
                    val attachedTarget = targetReference.get()
                        ?.takeIf { it.parent != null && it.tag == imageTag }
                        ?: if (currentActivity::root.isInitialized) {
                            currentActivity.root.findViewWithTag<ImageView>(imageTag)
                        } else null
                    attachedTarget?.setImageBitmap(bitmap)
                    currentActivity.appIconRequests.remove(iconKey, requestToken)
                }
                if (!posted) activity.appIconRequests.remove(iconKey, requestToken)
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            appIconRequests.remove(iconKey, requestToken)
        }
    }

    private fun addWallpaperSettings(body: LinearLayout) {
        cancelThumbnailTasks()
        body.addView(sectionLabel("РАЗМЕР ИНТЕРФЕЙСА · ${launcherScalePercent}%"))
        body.addView(TextView(this).apply {
            text = "90% — компактнее · 100% — стандарт · 110% — крупнее"
            textSize = sp(12f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            includeFontPadding = false
            setPadding(dp(2), 0, dp(2), dp(8))
        }, LinearLayout.LayoutParams(-1, -2))
        val scaleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        listOf(90, 95, 100, 105, 110).forEach { percent ->
            val selected = launcherScalePercent == percent
            val chip = TextView(this).apply {
                text = if (selected) "✓ $percent%" else "$percent%"
                textSize = sp(RftvDesignSystem.Size.WALLPAPER_CHIP_LABEL_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = "launcher-scale-$percent"
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, launcherScalePercent == percent, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    launcherScalePercent = percent
                    RftvDesignSystem.setLauncherScalePercent(percent)
                    prefs.edit().putInt("launcher_scale_percent", percent).apply()
                    settingsDetailScrollY = settingsContentColumnView
                        ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")?.scrollY ?: settingsDetailScrollY
                    settingsReturnFocusTag = "launcher-scale-$percent"
                    showLauncherSettings()
                }
            }
            scaleRow.addView(chip, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (percent > 90) leftMargin = dp(6)
            })
        }
        body.addView(scaleRow, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(12) })

        body.addView(sectionLabel("ТЕМА"))
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        listOf(0 to "Светлая", 1 to "Тёмная", 2 to "Автоматически").forEach { (mode, title) ->
            val selected = themeMode == mode
            val chip = TextView(this).apply {
                text = if (selected) "✓  $title" else title
                textSize = sp(RftvDesignSystem.Size.WALLPAPER_CHIP_LABEL_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                tag = "theme-mode-$mode"
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                setPadding(dp(12), 0, dp(12), 0)
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, themeMode == mode, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    themeMode = mode
                    prefs.edit().putInt("theme_mode", themeMode).apply()
                    applyWallpaper()
                    settingsReturnFocusTag = "theme-mode-$mode"
                    refreshSettingsDetail()
                }
            }
            themeRow.addView(chip, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (mode > 0) leftMargin = dp(8)
            })
        }
        body.addView(themeRow, LinearLayout.LayoutParams(-1, dp(56)))

        body.addView(sectionLabel("СВЕТЛЫЕ ОБОИ"))
        body.addView(wallpaperCarouselHint(false))
        body.addView(wallpaperPicker(false))

        body.addView(sectionLabel("ТЁМНЫЕ ОБОИ"))
        body.addView(wallpaperCarouselHint(true))
        body.addView(wallpaperPicker(true))

        body.addView(sectionLabel("ИНТЕРВАЛ СМЕНЫ ОБОЕВ"))
        val intervalRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        WallpaperCarouselPolicy.INTERVAL_OPTIONS_MINUTES.forEach { minutes ->
            val selected = carouselIntervalMinutes == minutes
            val chip = TextView(this).apply {
                val intervalLabel = if (minutes == 60) "1 час" else "$minutes мин."
                text = if (selected) "✓ $intervalLabel" else intervalLabel
                textSize = sp(RftvDesignSystem.Size.WALLPAPER_CHIP_LABEL_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                tag = "wallpaper-interval-$minutes"
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, carouselIntervalMinutes == minutes, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    carouselIntervalMinutes = minutes
                    prefs.edit().putInt("wallpaper_interval", minutes).apply()
                    handler.removeCallbacks(carouselTask)
                    handler.postDelayed(carouselTask, carouselIntervalMinutes * 60_000L)
                    settingsReturnFocusTag = "wallpaper-interval-$minutes"
                    refreshSettingsDetail()
                }
            }
            intervalRow.addView(chip, LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                if (minutes != 1) leftMargin = dp(6)
            })
        }
        body.addView(intervalRow, LinearLayout.LayoutParams(-1, dp(58)))

        body.addView(sectionLabel("ИСТОЧНИК ЗАСТАВКИ"))
        screensaverModeStatusView = TextView(this).apply {
            text = currentScreensaverSummary()
            textSize = sp(13f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(2), 0, dp(2), dp(8))
            isFocusable = false
        }
        body.addView(screensaverModeStatusView, LinearLayout.LayoutParams(-1, -2))
        body.addView(controlTile(
            "Системная заставка",
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_SYSTEM) "Выбран режим телевизора" else "Использовать заставку, выбранную в настройках ТВ"
        ) {
            selectScreensaverMode(ScreensaverDisplayPolicy.MODE_SYSTEM)
        }.apply { tag = "screensaver-mode-${ScreensaverDisplayPolicy.MODE_SYSTEM}" },
            LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(8) })
        body.addView(controlTile(
            "Заставка лаунчера",
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_LAUNCHER) "Выбран экран ожидания RFTV" else "Использовать часы, погоду и новости RFTV"
        ) {
            selectScreensaverMode(ScreensaverDisplayPolicy.MODE_LAUNCHER)
        }.apply { tag = "screensaver-mode-${ScreensaverDisplayPolicy.MODE_LAUNCHER}" },
            LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(8) })

        body.addView(sectionLabel("ЯРКОСТЬ ЗАСТАВКИ"))
        body.addView(TextView(this).apply {
            text = "Для заставки RFTV. Системная заставка использует настройки яркости телевизора."
            textSize = sp(12f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(2), 0, dp(2), dp(8))
            isFocusable = false
        }, LinearLayout.LayoutParams(-1, -2))
        val brightnessRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        ScreensaverDisplayPolicy.BRIGHTNESS_OPTIONS.forEach { percent ->
            val selected = screensaverBrightnessPercent == percent
            val tagValue = if (percent == ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV) "default" else percent.toString()
            val chip = TextView(this).apply {
                text = if (selected) "✓ ${ScreensaverDisplayPolicy.brightnessLabel(percent)}"
                    else ScreensaverDisplayPolicy.brightnessLabel(percent)
                textSize = sp(12f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = "screensaver-brightness-$tagValue"
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, screensaverBrightnessPercent == percent, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    screensaverBrightnessPercent = percent
                    prefs.edit().putInt("screensaver_brightness_percent", percent).apply()
                    settingsDetailScrollY = settingsContentColumnView
                        ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")?.scrollY ?: settingsDetailScrollY
                    settingsReturnFocusTag = "screensaver-brightness-$tagValue"
                    refreshSettingsDetail()
                }
            }
            brightnessRow.addView(chip, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (percent != ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV) leftMargin = dp(6)
            })
        }
        body.addView(brightnessRow, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(8) })

        body.addView(sectionLabel("АВТОЗАПУСК ПОСЛЕ БЕЗДЕЙСТВИЯ"))
        val screensaverIntervals = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        listOf(0, 5, 15, 30, 60).forEach { minutes ->
            val selected = screensaverTimeoutMinutes == minutes
            val label = if (minutes == 0) "Выкл." else "$minutes мин."
            val chip = TextView(this).apply {
                text = if (selected) "• $label" else label
                textSize = sp(12f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = "screensaver-timeout-$minutes"
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, screensaverTimeoutMinutes == minutes, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    screensaverTimeoutMinutes = minutes
                    prefs.edit().putInt("screensaver_timeout_minutes", minutes).apply()
                    settingsDetailScrollY = settingsContentColumnView
                        ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")?.scrollY ?: settingsDetailScrollY
                    settingsReturnFocusTag = "screensaver-timeout-$minutes"
                    refreshSettingsDetail()
                }
            }
            screensaverIntervals.addView(chip, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (minutes > 0) leftMargin = dp(6)
            })
        }
        body.addView(screensaverIntervals, LinearLayout.LayoutParams(-1, dp(54)))
    }

    private fun wallpaperCarouselLabel(dark: Boolean): String {
        val enabled = if (dark) darkCarouselEnabledWallpapers else lightCarouselEnabledWallpapers
        val count = if (dark) darkWallpapers.size else lightWallpapers.size
        return "В карусели: ${enabled.size} из $count · OK — добавить/исключить · " +
            if (enabled.size == 1) "одни обои" else "автоматическая смена"
    }

    private fun wallpaperCarouselHint(dark: Boolean): View = TextView(this).apply {
        tag = "wallpaper-carousel-${if (dark) "dark" else "light"}"
        text = wallpaperCarouselLabel(dark)
        textSize = sp(12f)
        setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
        setPadding(dp(2), 0, dp(2), dp(6))
    }

    private fun wallpaperPicker(dark: Boolean): HorizontalScrollView {
        val palettes = if (dark) darkWallpapers else lightWallpapers
        val theme = if (dark) "dark" else "light"
        fun enabled() = if (dark) darkCarouselEnabledWallpapers else lightCarouselEnabledWallpapers
        val picker = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        palettes.forEachIndexed { index, colors ->
            val selectedWallpaper = index in enabled()
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = "wallpaper-select-${if (dark) "dark" else "light"}-$index"
                contentDescription = "Обои ${index + 1}: ${if (selectedWallpaper) "в карусели" else "не в карусели"}. OK — ${if (selectedWallpaper) "исключить" else "добавить"}"
                setPadding(dp(5), dp(5), dp(5), dp(5))
                background = optionSurface(false, selectedWallpaper, RftvDesignSystem.Radius.CARD)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, index in enabled(), RftvDesignSystem.Radius.CARD)
                }
            }
            val previewFrame = FrameLayout(this).apply {
                isFocusable = false
                isClickable = false
            }
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(colors[0], colors[1], colors[2])
                ).apply { cornerRadius = dp(10).toFloat() }
                isFocusable = false
            }
            loadPhoto(index, dark, preview, thumbnail = true)
            previewFrame.addView(preview, FrameLayout.LayoutParams(-1, -1))
            val indicatorColor: Int = if (isDarkTheme()) Color.WHITE else 0xFF263747.toInt()
            val indicator = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x99000000.toInt())
                    setStroke(dp(2), indicatorColor)
                }
                isFocusable = false
                isClickable = false
            }
            val checkmark = TextView(this).apply {
                text = "✓"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = sp(13f)
                includeFontPadding = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            indicator.addView(checkmark, FrameLayout.LayoutParams(-1, -1))
            fun renderMembership() {
                val included = index in enabled()
                checkmark.visibility = if (included) View.VISIBLE else View.INVISIBLE
                item.background = optionSurface(item.hasFocus(), included, RftvDesignSystem.Radius.CARD)
                item.contentDescription = "Обои ${index + 1}: ${if (included) "в карусели" else "не в карусели"}. OK — ${if (included) "исключить" else "добавить"}"
            }
            renderMembership()
            item.setOnClickListener {
                val updated = WallpaperCarouselPolicy.toggleEnabled(enabled(), index, palettes.size)
                if (updated == enabled()) {
                    Toast.makeText(this@MainActivity, "В карусели должны остаться хотя бы одни обои", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val running = updated.size > 1
                if (dark) {
                    darkCarouselEnabledWallpapers = updated.toMutableSet()
                    darkCarousel = running
                } else {
                    lightCarouselEnabledWallpapers = updated.toMutableSet()
                    lightCarousel = running
                }
                prefs.edit()
                    .putStringSet("wallpaper_${theme}_carousel_items", updated.map(Int::toString).toSet())
                    .putBoolean("wallpaper_${theme}_carousel", running)
                    .apply()
                // Membership isn't the currently displayed photo. Don't reload it,
                // or replace the focused tile/thumbnail on each remote click.
                renderMembership()
                root.findViewWithTag<TextView>("wallpaper-carousel-$theme")?.text = wallpaperCarouselLabel(dark)
            }
            previewFrame.addView(indicator, FrameLayout.LayoutParams(dp(21), dp(21), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(6)
                rightMargin = dp(6)
            })
            item.addView(previewFrame, LinearLayout.LayoutParams(dp(116), dp(66)))
            row.addView(item, LinearLayout.LayoutParams(dp(126), dp(78)).apply {
                rightMargin = dp(8)
            })
        }
        picker.addView(row)
        return picker
    }

    private fun isPackageDisabled(packageId: String, manifestEnabled: Boolean): Boolean? {
        return try {
            when (packageManager.getApplicationEnabledSetting(packageId)) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> true
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> false
                else -> !manifestEnabled
            }
        } catch (error: Exception) {
            Log.w("RFTVManager", "Unable to read enabled state for " + packageId, error)
            null
        }
    }

    private fun restoreAllTvManagerPackagesFromSettings() {
        val screenGeneration = tvManagerInventoryGeneration
        tvManagerExecutor.execute {
            val restoreAvailable = tvManagerController.restoreAvailable()
            val channelReady = tvManagerShellService != null && (tvManagerShellUid == 0 || tvManagerShellUid == 2000)
            val snapshots = if (restoreAvailable) {
                try { tvManagerController.activeSnapshots() } catch (_: Exception) { emptyList() }
            } else emptyList()
            runOnUiThread {
                if (activityDestroyed || isFinishing || isDestroyed ||
                    page != "panel" || activePanelTitle != "Настройки менеджера" ||
                    screenGeneration != tvManagerInventoryGeneration
                ) return@runOnUiThread
                when {
                    !restoreAvailable -> Toast.makeText(
                        this, "Журнал RFTV не прошёл проверку. Восстановление заблокировано.",
                        Toast.LENGTH_LONG
                    ).show()
                    snapshots.isEmpty() -> Toast.makeText(
                        this, "Нет пакетов, отключённых RFTV и доступных для восстановления.",
                        Toast.LENGTH_LONG
                    ).show()
                    else -> AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                        .setTitle("Включить отключённые пакеты RFTV?")
                        .setMessage("${snapshots.size} пакетов будут восстановлены по сохранённым исходным состояниям. Пакеты, отключённые до RFTV, не затрагиваются." + if (channelReady) "" else " Уже восстановленные состояния можно закрыть без ADB; для всё ещё отключённых пакетов потребуется подключение.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Восстановить") { _, _ ->
                            tvManagerExecutor.execute {
                                val results = tvManagerController.restoreAll()
                                val success = results.count { it.success }
                                val failed = results.size - success
                                runOnUiThread {
                                    if (!activityDestroyed && !isFinishing && !isDestroyed &&
                                        page == "panel" && activePanelTitle == "Настройки менеджера"
                                    ) {
                                        Toast.makeText(
                                            this, "Восстановлено: $success · ошибок: $failed",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        showTvManagerSettings()
                                    }
                                }
                            }
                        }.show()
                }
            }
        }
    }

    private fun showTvManagerSettings() {
        val generation = ++tvManagerInventoryGeneration
        showPanel("Настройки менеджера", fullScreen = true) { body ->
            body.addView(infoCard(
                "ПРОВЕРКА ХРАНИЛИЩА",
                "Проверяем журнал и сохранённые состояния…",
                "До завершения проверки операции с пакетами не выполняются."
            ))
        }
        tvManagerExecutor.execute {
            val integrityOk = tvManagerController.integrityVerified()
            val restoreAvailable = tvManagerController.restoreAvailable()
            val snapshots = if (restoreAvailable) {
                runCatching { tvManagerController.activeSnapshots() }.getOrDefault(emptyList())
            } else emptyList()
            val exactProfileMatched = runCatching {
                TvManagerProfiles.matchingProfiles().isNotEmpty()
            }.getOrDefault(false)
            runOnUiThread {
                if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                    page != "panel" || activePanelTitle != "Настройки менеджера"
                ) return@runOnUiThread
                renderTvManagerSettings(
                    integrityOk = integrityOk,
                    restoreAvailable = restoreAvailable,
                    snapshotCount = snapshots.size,
                    exactProfileMatched = exactProfileMatched
                )
            }
        }
    }

    private fun renderTvManagerSettings(
        integrityOk: Boolean,
        restoreAvailable: Boolean,
        snapshotCount: Int,
        exactProfileMatched: Boolean
    ) {
        val connected = tvManagerShellService != null && localAdbShellBridge.isConnected
        val storeStatus = when {
            integrityOk -> "Журнал и сохранённые состояния проверены"
            restoreAvailable -> "Доступно только восстановление старых операций"
            else -> "Операции заблокированы: проверка не пройдена"
        }
        val storeDescription = when {
            integrityOk -> "Сохранённых состояний: $snapshotCount. Для каждого изменения сохраняется исходное состояние, идентичность пакета и подпись."
            restoreAvailable -> "Старых записей: $snapshotCount. Новые изменения запрещены; доступно только безопасное восстановление подтверждённых операций."
            else -> "Нельзя отключать или восстанавливать пакеты, пока целостность хранилища не подтверждена."
        }
        showPanel("Настройки менеджера", fullScreen = true) { body ->
            body.addView(infoCard(
                "ЛОКАЛЬНЫЙ ADB",
                if (connected) "Доступ получен" else "Только просмотр",
                "Для просмотра разрешение не нужно. Если ТВ попросит разрешить отладку, подтверди запрос для RFTV. Защита системных приложений сохранится."
            ))
            body.addView(adbButton(), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            body.addView(controlTile(
                "ADB и разрешения",
                "Отладка, адрес, порт, UID и реально доступные полномочия"
            ) {
                navigateToNestedPanel({ showTvManagerSettings() }) { showTvAdb() }
            }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(12) })

            body.addView(infoCard(
                "ПРОФИЛЬ УСТРОЙСТВА",
                if (exactProfileMatched) "Найден точный профиль" else "Точный профиль не подтверждён",
                if (exactProfileMatched) {
                    "Профиль — только один из этапов проверки. Каждый пакет отдельно проверяется по критичности, уверенности и зависимостям."
                } else {
                    "Автоочистка недоступна. В ручном списке можно проверить приложения, которые отключали на похожих ТВ."
                }
            ))
            body.addView(infoCard(
                "ПОЛИТИКА БЕЗОПАСНОСТИ",
                "Пакеты не удаляются",
                "Критические, неизвестные и низкоуверенные компоненты защищены. Ручное изменение требует предупреждения и сохранения исходного состояния. Автоматический режим допускает только строго проверенные кандидаты."
            ))
            body.addView(infoCard("ЦЕЛОСТНОСТЬ И ВОССТАНОВЛЕНИЕ", storeStatus, storeDescription))
            if (restoreAvailable && snapshotCount > 0) {
                body.addView(glassButton("Восстановить исходные состояния ($snapshotCount)") {
                    restoreAllTvManagerPackagesFromSettings()
                }, LinearLayout.LayoutParams(-2, dp(48)).apply { bottomMargin = dp(8) })
            }
            body.addView(controlTile(
                "Отключённые пакеты",
                "Текущее состояние, происхождение отключения и точное восстановление"
            ) {
                navigateToNestedPanel({ showTvManagerSettings() }) { showTvDisabledPackages() }
            }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })
            body.addView(controlTile(
                "Журнал операций",
                "Snapshots, отключения, проверки и результаты восстановления"
            ) {
                navigateToNestedPanel({ showTvManagerSettings() }) { showTvOperationLog() }
            }, LinearLayout.LayoutParams(-1, dp(68)))
        }
    }

    private fun showTvDeviceInfo() {
        val generation = ++tvManagerInventoryGeneration
        showPanel("Данные по ТВ", fullScreen = true) { body ->
            body.addView(infoCard("ПРИЛОЖЕНИЯ", "Сканирование…",
                "Получаем системные и пользовательские пакеты в фоне."))
        }
        tvManagerExecutor.execute {
            try {
                val installedApps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                runOnUiThread {
                    if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed || page != "panel" ||
                        activePanelTitle != "Данные по ТВ") return@runOnUiThread
                    renderTvDeviceInfo(installedApps)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (generation == tvManagerInventoryGeneration && !activityDestroyed && !isFinishing && !isDestroyed && page == "panel" &&
                        activePanelTitle == "Данные по ТВ") {
                        showPanel("Данные по ТВ", fullScreen = true) { body ->
                            body.addView(infoCard("ОШИБКА СКАНИРОВАНИЯ", "PackageManager недоступен",
                                error.message ?: "Не удалось получить список пакетов"))
                        }
                    }
                }
            }
        }
    }

    private fun renderTvDeviceInfo(installedApps: List<ApplicationInfo>) {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val stat = android.os.StatFs(android.os.Environment.getDataDirectory().absolutePath)
        val totalStorage = stat.blockCountLong * stat.blockSizeLong
        val freeStorage = stat.availableBlocksLong * stat.blockSizeLong
        val display = windowManager.defaultDisplay
        val metrics = android.util.DisplayMetrics().also { display.getRealMetrics(it) }
        val uptime = android.os.SystemClock.elapsedRealtime() / 1000L
        val uptimeText = String.format(Locale.getDefault(), "%d дн. %02d:%02d",
            uptime / 86400, (uptime % 86400) / 3600, (uptime % 3600) / 60)
        val systemApps = installedApps.filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
        val userApps = installedApps.filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
        showPanel("Данные по ТВ", fullScreen = true) { body ->
            body.addView(infoCard("УСТРОЙСТВО", "${Build.MANUFACTURER} ${Build.MODEL}",
                "Brand: ${Build.BRAND}\nDevice: ${Build.DEVICE}\nProduct: ${Build.PRODUCT}\nBoard: ${Build.BOARD}\nHardware: ${Build.HARDWARE}"))
            body.addView(infoCard("СИСТЕМА", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                "Прошивка: ${Build.DISPLAY}\nBuild ID: ${Build.ID}\nFingerprint: ${Build.FINGERPRINT}"))
            body.addView(infoCard("ПРОЦЕССОР", Build.SUPPORTED_ABIS.joinToString(),
                "Ядра CPU: ${Runtime.getRuntime().availableProcessors()}"))
            body.addView(glassButton("Экспортировать fingerprint устройства") {
                val fingerprint = listOf(
                    "manufacturer=${Build.MANUFACTURER}",
                    "model=${Build.MODEL}",
                    "brand=${Build.BRAND}",
                    "board=${Build.BOARD}",
                    "hardware=${Build.HARDWARE}",
                    "device=${Build.DEVICE}",
                    "product=${Build.PRODUCT}",
                    "android_release=${Build.VERSION.RELEASE}",
                    "sdk=${Build.VERSION.SDK_INT}",
                    "build_id=${Build.ID}",
                    "display=${Build.DISPLAY}",
                    "build_fingerprint=${Build.FINGERPRINT}",
                    "supported_abis=${Build.SUPPORTED_ABIS.joinToString(",")}"
                ).joinToString("\n")
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "RFTV — fingerprint устройства")
                    putExtra(Intent.EXTRA_TEXT, fingerprint)
                }
                try {
                    startActivity(Intent.createChooser(send, "Экспорт fingerprint"))
                } catch (error: Exception) {
                    Log.w("RFTVManager", "No fingerprint export handler", error)
                    Toast.makeText(this, "На ТВ нет приложения для экспорта fingerprint", Toast.LENGTH_LONG).show()
                }
            }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(8) })
            body.addView(infoCard("ОПЕРАТИВНАЯ ПАМЯТЬ",
                "${formatBytes(memory.totalMem)} всего · ${formatBytes(memory.availMem)} свободно",
                "Порог низкой памяти: ${formatBytes(memory.threshold)}\nLow memory: ${memory.lowMemory}"))
            body.addView(infoCard("ВНУТРЕННЕЕ ХРАНИЛИЩЕ",
                "${formatBytes(totalStorage - freeStorage)} занято · ${formatBytes(freeStorage)} свободно",
                "Общий объём: ${formatBytes(totalStorage)}"))
            body.addView(infoCard("ЭКРАН", "${metrics.widthPixels} × ${metrics.heightPixels}",
                "Плотность: ${metrics.densityDpi} dpi · scale ${metrics.density}"))
            body.addView(infoCard("ВРЕМЯ РАБОТЫ", uptimeText, "Время с последней загрузки устройства"))
            body.addView(infoCard("ПРИЛОЖЕНИЯ",
                "${systemApps.size} системных · ${userApps.size} пользовательских",
                "Полный перечень пакетов доступен в следующем подразделе."))
            body.addView(controlTile("Установленные пакеты", "Поиск, фильтр и цветовая классификация") {
                navigateToNestedPanel({ showTvDeviceInfo() }) { showTvPackages() }
            }, LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) })

        }
    }

    private fun protectedInventoryEntry(app: ApplicationInfo): Boolean =
        app.packageName == packageName ||
            app.uid !in android.os.Process.FIRST_APPLICATION_UID..android.os.Process.LAST_APPLICATION_UID ||
            app.flags and ApplicationInfo.FLAG_PERSISTENT != 0 ||
            LocalAdbShellBridge.isHardProtectedPackage(app.packageName) ||
            PackageAnalysisPolicy.isProtectedPackage(app.packageName)

    internal fun inventoryStatus(app: ApplicationInfo, preview: TvManagerPackageController.Preview?) =
        PackageTrafficLightPolicy.inventoryStatus(protectedInventoryEntry(app), preview?.trafficLight)

    internal fun manualSwitch(
        app: ApplicationInfo, label: String, preview: TvManagerPackageController.Preview?,
        channelReady: Boolean, disabled: Boolean, owned: Boolean
    ): android.widget.Switch {
        val editable = preview != null && inventoryStatus(app, preview) != PackageTrafficLightPolicy.Status.RED &&
            ManualPackageTogglePolicy.isEnabled(channelReady, disabled, owned,
                !preview.isProtected && !preview.isSuspended && !owned && preview.decision.allowed)
        return packageSwitch(label, disabled, editable)
    }

    private fun packageInfoButton(label: String, open: () -> Unit) =
        glassButton("Инфо", open).apply {
            contentDescription = "Информация о пакете $label"
            setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(dp(82), dp(48)).apply { leftMargin = dp(8) }
        }

    private fun packageSwitch(label: String, disabled: Boolean, editable: Boolean) =
        android.widget.Switch(this).apply {
            switchMinWidth = dp(56)
            minHeight = dp(48)
            isChecked = !disabled
            isEnabled = editable
            isFocusable = editable
            isFocusableInTouchMode = editable
            isClickable = editable
            contentDescription = "$label · ${if (disabled) "Отключено" else "Включено"} · Только просмотр"
        }

    private fun showTvPackages(queryText: String = "", returnPackage: String? = null, focusInfo: Boolean = false) {
        data class PackageRow(
            val app: ApplicationInfo,
            val label: String,
            val isSystem: Boolean,
            val disabled: Boolean,
            val isProtected: Boolean,
            val riskLabel: String,
            val riskColor: Int,
        )

        val generation = ++tvManagerInventoryGeneration
        val matched = TvManagerProfiles.matchingProfiles().flatMap { it.packages }.associateBy { it.packageId }
        fun risk(packageId: String, protected: Boolean): Pair<String, Int> {
            if (protected || PackageAnalysisPolicy.isProtectedPackage(packageId)) {
                return Pair("КРИТИЧЕСКИЙ", RftvDesignSystem.ColorTokens.RISK_CRITICAL)
            }
            val known = matched[packageId]
            return when (known?.risk) {
                "Критический", "Высокий" -> Pair("ВЫСОКИЙ РИСК", RftvDesignSystem.ColorTokens.RISK_CRITICAL)
                else -> Pair("НЕ ПРОВЕРЕН", RftvDesignSystem.ColorTokens.RISK_REVIEW)
            }
        }
        showPanel("Установленные пакеты") { body ->
            body.addView(infoCard("КЛАССИФИКАЦИЯ",
                "Красный — критический · жёлтый — не проверен",
                "Зелёный статус не назначается автоматически. Для него требуется проверенный профиль именно этой модели и прошивки."))
            val search = android.widget.EditText(this).apply {
                setText(queryText)
                hint = "Поиск по названию или package name"
                setSingleLine(true)
                textSize = sp(RftvDesignSystem.Size.APP_SEARCH_TEXT_SP)
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                setHintTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = roundedGlass(RftvDesignSystem.searchFieldFill(isDarkTheme()), RftvDesignSystem.Radius.CONTROL)
            }
            body.addView(search, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
            // showPanel already owns the scroll viewport. Attaching this list to
            // an extra ScrollView and then to body crashes on the second addView.
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            var rows: List<PackageRow> = emptyList()
            var loaded = false
            var scanError: String? = null
            fun render(query: String) {
                list.removeAllViews()
                if (!loaded) {
                    list.addView(infoCard("СКАНИРОВАНИЕ", "Читаем полный список пакетов", "Операция выполняется в фоне, интерфейс остаётся доступен."))
                    return
                }
                if (scanError != null) {
                    list.addView(infoCard("ОШИБКА СКАНИРОВАНИЯ", "Список пакетов недоступен", scanError ?: "PackageManager недоступен"))
                    return
                }
                val filtered = rows.filter {
                    it.label.contains(query, true) || it.app.packageName.contains(query, true)
                }
                list.addView(infoCard("ПАКЕТЫ", "${filtered.size} из ${rows.size}",
                    "Только просмотр. Переключатель показывает состояние. «Инфо» — сведения. Изменения — в ручной очистке."))
                if (filtered.isEmpty()) list.addView(infoCard("Ничего не найдено", "Измени запрос", ""))
                filtered.forEach { item ->
                    fun openDetails(fromInfo: Boolean) {
                        val id = item.app.packageName
                        navigateToNestedPanel({ showTvPackages(query, id, fromInfo) }) {
                            showTvPackageDetails(item.app)
                        }
                    }
                    val card = controlTile(
                        item.label,
                        "${item.app.packageName} · ${if (item.isSystem) "Системное" else "Пользовательское"} · ${if (item.disabled) "Отключено" else "Включено"} · ${item.riskLabel} · ${if (item.isProtected) "Изменение заблокировано" else "Требуется оценка"} · ОК — подробности"
                    ) {
                        openDetails(false)
                    }
                    card.background = roundedGlass(
                        Color.argb(
                            RftvDesignSystem.GlassAlpha.RISK_CARD,
                            android.graphics.Color.red(item.riskColor), android.graphics.Color.green(item.riskColor), android.graphics.Color.blue(item.riskColor)
                        ),
                        RftvDesignSystem.Radius.CONTROL
                    )
                    val info = packageInfoButton(item.label) { openDetails(true) }
                    card.id = View.generateViewId()
                    info.id = View.generateViewId()
                    card.nextFocusRightId = info.id
                    info.nextFocusLeftId = card.id
                    val row = LinearLayout(this).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(card, LinearLayout.LayoutParams(0, -2, 1f))
                        addView(packageSwitch(item.label, item.disabled, false))
                        addView(info)
                    }
                    if (returnPackage == item.app.packageName && query == queryText) {
                        row.post { (if (focusInfo) info else card).requestFocus() }
                    }
                    list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                        bottomMargin = dp(7)
                    })
                }
            }
            search.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    render(s?.toString().orEmpty())
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            render("")
            body.addView(list, LinearLayout.LayoutParams(-1, -2))
            body.addView(glassButton("Экспортировать полный список") {
                if (!loaded || scanError != null) {
                    Toast.makeText(this, scanError ?: "Список пакетов ещё загружается.", Toast.LENGTH_LONG).show()
                } else {
                    val report = rows.joinToString("\n") { item ->
                        "${item.app.packageName}\t${item.label}\t${if (item.isSystem) "system" else "user"}\t${if (item.disabled) "disabled" else "enabled"}"
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "RFTV — список пакетов")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    try {
                        startActivity(Intent.createChooser(send, "Экспорт пакетов"))
                    } catch (error: Exception) {
                        Log.w("RFTVManager", "No package export handler", error)
                        Toast.makeText(this, "На ТВ нет приложения для экспорта списка", Toast.LENGTH_LONG).show()
                    }
                }
            }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(10) })
            tvManagerExecutor.execute {
                try {
                    tvManagerController.refreshProtectionSnapshot()
                    val storeIntegrityVerified = tvManagerController.integrityVerified()
                    val apps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                    val loadedRows = apps.map { app ->
                        val label = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
                        val preview = if (storeIntegrityVerified) {
                            tvManagerController.previewWithVerifiedStore(
                                app.packageName,
                                PackageOperationPolicy.Mode.MANUAL,
                                hasActiveSnapshot = false
                            )
                        } else null
                        val protected = protectedInventoryEntry(app) || preview?.isProtected == true
                        val (riskLabel, riskColor) = when {
                            protected ->
                                risk(app.packageName, true)
                            preview == null -> Pair("НЕ ПРОВЕРЕН", RftvDesignSystem.ColorTokens.RISK_REVIEW)
                            else -> risk(app.packageName, protected)
                        }
                        val setting = preview?.enabledSetting ?: try {
                            packageManager.getApplicationEnabledSetting(app.packageName)
                        } catch (_: Exception) { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT }
                        val disabled = setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED ||
                            (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && !app.enabled)
                        PackageRow(
                            app,
                            label,
                            app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                            disabled,
                            protected,
                            riskLabel,
                            riskColor
                        )
                    }.sortedBy { it.label.lowercase(Locale.getDefault()) }
                    runOnUiThread {
                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                            page != "panel" || activePanelTitle != "Установленные пакеты") return@runOnUiThread
                        rows = loadedRows
                        loaded = true
                        render(search.text?.toString().orEmpty())
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                            page != "panel" || activePanelTitle != "Установленные пакеты") return@runOnUiThread
                        scanError = error.message ?: "PackageManager недоступен"
                        loaded = true
                        render(search.text?.toString().orEmpty())
                    }
                }
            }
        }
    }

    private fun showTvPackageDetails(app: ApplicationInfo) {
        val generation = ++tvManagerInventoryGeneration
        showPanel("Пакет · ${app.packageName}") { body ->
            body.addView(infoCard("АНАЛИЗ ПАКЕТА", "Получаем сведения…",
                "Чтение деклараций и разрешений PackageManager выполняется в фоне."))
        }
        tvManagerExecutor.execute {
            try {
        tvManagerController.refreshProtectionSnapshot()
        val packageInfo = try {
            packageManager.getPackageInfo(
                app.packageName,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
                    PackageManager.GET_RECEIVERS or PackageManager.GET_ACTIVITIES
            )
        } catch (error: Exception) {
            Log.w("RFTVManager", "Unable to read package details for ${app.packageName}", error)
            runOnUiThread {
                if (generation == tvManagerInventoryGeneration && !activityDestroyed &&
                    !isFinishing && !isDestroyed && page == "panel" && activePanelTitle.startsWith("Пакет ·")) {
                    showPanel("Пакет · ${app.packageName}") { body ->
                        body.addView(infoCard("ОШИБКА ЧТЕНИЯ", "Сведения о пакете недоступны",
                            error.message ?: "PackageManager не вернул сведения. Изменения заблокированы."))
                    }
                }
            }
            return@execute
        }
        val requested = packageInfo.requestedPermissions ?: emptyArray()
        val permissions = requested.map { permission ->
            val granted = packageManager.checkPermission(permission, app.packageName) == PackageManager.PERMISSION_GRANTED
            val permissionLabel = try {
                packageManager.getPermissionInfo(permission, 0).loadLabel(packageManager).toString()
            } catch (_: Exception) {
                permission.substringAfterLast(".")
            }
            Triple(permission, granted, permissionLabel)
        }
        val grantedCount = permissions.count { it.second }
        val deniedCount = permissions.size - grantedCount
        val appLabel = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
        val isDisabled = isPackageDisabled(app.packageName, app.enabled)
        val installTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(packageInfo.firstInstallTime))
        val updateTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(packageInfo.lastUpdateTime))

        val matchedProfileEntry = TvManagerProfiles.matchingProfiles()
            .flatMap { it.packages }
            .firstOrNull { it.packageId == app.packageName }
        val packagePreview = tvManagerController.preview(
            app.packageName, PackageOperationPolicy.Mode.MANUAL
        )
        val analysis = PackageAnalysisPolicy.analyze(
            PackageAnalysisPolicy.Signals(
                packageName = app.packageName,
                label = appLabel,
                isSystemApp = app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                enabled = isDisabled == false,
                requestedPermissions = requested.toList(),
                serviceCount = packageInfo.services?.size ?: 0,
                receiverCount = packageInfo.receivers?.size ?: 0,
                activityCount = packageInfo.activities?.size ?: 0,
                sharedUserId = packageInfo.sharedUserId,
                isPersistent = app.flags and ApplicationInfo.FLAG_PERSISTENT != 0,
                providesTvInputService = try {
                    packageManager.queryIntentServices(
                        Intent("android.media.tv.TvInputService"),
                        PackageManager.MATCH_DISABLED_COMPONENTS
                    ).any { it.serviceInfo?.packageName == app.packageName }
                } catch (_: Exception) { false },
                profilePurpose = matchedProfileEntry?.note,
                profileRisk = matchedProfileEntry?.risk,
                isProtected = packagePreview?.isProtected == true
            )
        )
        val analysisSeverity = if (packagePreview == null) {
            "ТРЕБУЕТ ПРОВЕРКИ"
        } else when (analysis.severity) {
            PackageAnalysisPolicy.Severity.CRITICAL -> "КРИТИЧЕСКИЙ КОМПОНЕНТ"
            PackageAnalysisPolicy.Severity.REVIEW -> "ТРЕБУЕТ ПРОВЕРКИ"
            PackageAnalysisPolicy.Severity.INFORMATIONAL -> "ИНФОРМАЦИЯ"
        }
        val analysisConfidence = if (packagePreview == null) "Низкая" else when (analysis.confidence) {
            PackageAnalysisPolicy.Confidence.HIGH -> "Высокая"
            PackageAnalysisPolicy.Confidence.MEDIUM -> "Средняя"
            PackageAnalysisPolicy.Confidence.LOW -> "Низкая"
        }
        val operationStatus = when {
            protectedInventoryEntry(app) -> "Только просмотр" to "Это сам лаунчер или защищённая часть системы ТВ. Отключение запрещено."
            packagePreview == null -> "Проверка недоступна" to
                "Целостность журнала или данные PackageManager не подтверждены. Любое изменение заблокировано."
            packagePreview.isProtected -> "Защищённый компонент" to packagePreview.decision.reason
            !packagePreview.decision.allowed && packagePreview.confidence == PackageOperationPolicy.Confidence.LOW ->
                "Только просмотр" to "Недостаточно подтверждений, что это приложение можно отключить. Подключение ADB этого не изменит."
            packagePreview.decision.allowed -> "Требуется ручное подтверждение" to packagePreview.decision.reason
            else -> "Изменение заблокировано" to packagePreview.decision.reason
        }

        runOnUiThread {
            if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed || page != "panel" || !activePanelTitle.startsWith("Пакет ·")) return@runOnUiThread
            showPanel("Пакет · $appLabel") { body ->
            body.addView(infoCard(
                "АНАЛИЗ RFTV · $analysisSeverity",
                packagePreview?.evidence?.purpose ?: analysis.purpose,
                "Категория: ${analysis.category}\nУверенность: $analysisConfidence\n\nФакты:\n• " +
                    analysis.evidence.joinToString("\n• ") + "\n\nОграничение: ${analysis.limitation}"
            ))
            val status = inventoryStatus(app, packagePreview)
            body.addView(infoCard("СВЕТОФОР · ${PackageTrafficLightPolicy.label(status)}",
                operationStatus.first, operationStatus.second))
            if (packagePreview != null && packagePreview.referenceModels.isNotEmpty()) {
                val description = packagePreview.profileNote?.takeUnless { it.isBlank() || it.startsWith("Назначение указано") }
                body.addView(infoCard("СПРАВОЧНИК CLEANYOURTV",
                    if (packagePreview.profileMatched) "Пакет встречается и на других устройствах"
                    else description ?: "Точная роль пакета не подтверждена",
                    if (packagePreview.evidence.eligible) {
                        "Отключали и проверяли после перезапуска:\n${packagePreview.evidence.examples}\nНа этой прошивке результат неизвестен. Связанные функции могут перестать работать."
                    } else "Упоминаний в профилях: ${packagePreview.referenceModels.size}. Одного совпадения названия недостаточно."))
            }
            body.addView(infoCard("ИДЕНТИФИКАЦИЯ", appLabel, app.packageName))
            body.addView(infoCard(
                "СОСТОЯНИЕ",
                when (isDisabled) { true -> "Отключено"; false -> "Включено"; null -> "Не удалось определить" },
                (if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) "Системное приложение" else "Пользовательское приложение") +
                    "\nUID: ${app.uid}\nУстановлено: $installTime\nОбновлено: $updateTime"
            ))
            body.addView(infoCard(
                "КОМПОНЕНТЫ",
                "Служб: ${packageInfo.services?.size ?: 0} · Приёмников: ${packageInfo.receivers?.size ?: 0} · Activity: ${packageInfo.activities?.size ?: 0}",
                "Это декларации из PackageManager. Они не подтверждают, что компонент сейчас запущен или использует разрешения."
            ))
            body.addView(infoCard(
                "ЗАВИСИМОСТИ",
                "Полный граф не подтверждён",
                "PackageManager на этой версии Android не предоставляет надёжный полный список зависимостей между приложениями и OEM-службами. Перед ручным отключением считай зависимости неизвестными; поэтому показывается отдельное предупреждение."
            ))
            body.addView(infoCard(
                "РАЗРЕШЕНИЯ",
                "${permissions.size} запрошено · $grantedCount выдано · $deniedCount не выдано",
                "Статус рассчитан по фактической проверке PackageManager. Отсутствие разрешения не означает ошибку приложения."
            ))
            if (permissions.isEmpty()) {
                body.addView(infoCard("Разрешения не запрошены", "Список пуст", "Пакет не объявил permissions в манифесте."))
            } else {
                permissions.forEach { (permission, granted, label) ->
                    body.addView(infoCard(
                        if (granted) "ВЫДАНО" else "НЕ ВЫДАНО",
                        label,
                        permission
                    ).apply {
                        background = roundedGlass(
                            Color.argb(
                                RftvDesignSystem.GlassAlpha.RISK_CARD,
                                if (granted) 42 else 150,
                                if (granted) 150 else 112,
                                if (granted) 82 else 42
                            ),
                            RftvDesignSystem.Radius.CONTROL
                        )
                    })
                }
            }
            }
            }
        } catch (error: Exception) {
            runOnUiThread {
                if (generation == tvManagerInventoryGeneration && !activityDestroyed && !isFinishing && !isDestroyed && page == "panel") {
                    showPanel("Пакет · ${app.packageName}") { body ->
                        body.addView(infoCard("ОШИБКА АНАЛИЗА", "Не удалось получить сведения",
                            error.message ?: "PackageManager недоступен"))
                    }
                }
            }
        }
        }
    }

    private fun refreshTvManagerScreen() {
        if (page != "panel") return
        when {
            activePanelTitle == "Настройки менеджера" -> showTvManagerSettings()
            activePanelTitle == "ADB и разрешения" -> showTvAdb()
            activePanelTitle.startsWith("Ручная очистка") -> showTvManualCleanup()
            activePanelTitle == "Автоматическая очистка" -> showTvAutomaticCleanup()
            activePanelTitle == "Отключённые пакеты" -> showTvDisabledPackages()
            activePanelTitle == "Журнал операций" -> showTvOperationLog()
        }
    }

    // Keep feedback on the focused control even if firmware suppresses Toasts.
    private var returningFromAdbSettings = false
    private var adbFeedback = ""
    private var settingsUnavailable = false

    private fun openAdbSettings() {
        try {
            returningFromAdbSettings = true
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (error: RuntimeException) {
            returningFromAdbSettings = false
            settingsUnavailable = true
            adbFeedback = "ТВ не открыл настройки разработчика. Если в меню ТВ нет отладки по сети, доступен только просмотр."
            updateAdbButton()
        }
    }

    @Volatile private var adbAttempt = 0
    internal var legacyAdbConnect: () -> Boolean = { localAdbShellBridge.connectLegacy() }

    private fun adbLabel(): String = when {
        tvManagerAdbInFlight -> "Подключаем ADB… Подтверди запрос отладки на ТВ, если он появится."
        tvManagerShellService != null -> "Доступ получен · Проверить подключение ADB"
        adbFeedback.isNotEmpty() && !settingsUnavailable ->
            "$adbFeedback\nOK — открыть настройки ТВ и повторить проверку после возврата"
        adbFeedback.isNotEmpty() -> "$adbFeedback\nOK — повторить подключение ADB"
        else -> "Получить доступ"
    }

    private fun adbButton() = glassButton(adbLabel()) {
        if (!tvManagerAdbInFlight) {
            if (adbFeedback.isNotEmpty() && tvManagerShellService == null && !settingsUnavailable) {
                openAdbSettings()
            } else {
                connectTvManagerAdb()
            }
        }
    }.apply {
        tag = "tv-adb-connect"
        minHeight = dp(48)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun updateAdbButton() {
        root.findViewWithTag<TextView>("tv-adb-connect")?.text = adbLabel()
    }

    private fun connectTvManagerAdb() {
        if (tvManagerAdbInFlight || activityDestroyed || isFinishing || isDestroyed) return
        when {
            Build.VERSION.SDK_INT < 30 -> startAdbAttempt(connect = legacyAdbConnect)
            !localAdbShellBridge.hasPersistentIdentity() -> showTvManagerAdbPairingDialog()
            else -> startAdbAttempt(repairOnFailure = true) { localAdbShellBridge.connectPaired() }
        }
    }

    private fun startAdbAttempt(repairOnFailure: Boolean = false, connect: () -> Boolean) {
        if (tvManagerAdbInFlight || activityDestroyed || isFinishing || isDestroyed) return
        val attempt = ++adbAttempt
        val requestingRoot = java.lang.ref.WeakReference(root)
        val reconnect = tvManagerShellService != null
        tvManagerAdbInFlight = true
        tvManagerShellService = null
        tvManagerShellUid = -1
        tvManagerAccessMode = PackageOperationPolicy.AccessMode.NONE
        updateAdbButton()
        val timeout = Runnable {
            if (attempt != adbAttempt || !tvManagerAdbInFlight) return@Runnable
            adbAttempt++
            tvManagerAdbInFlight = false
            adbFeedback = "Время ожидания ADB истекло. Проверь отладку и разрешение на ТВ."
            updateAdbButton()
            if (reconnect && root === requestingRoot.get()) refreshTvManagerScreen()
        }
        handler.postDelayed(timeout, 90_000L)
        // Serialize attempts. A timed-out transport must never grant package access.
        tvManagerAdbExecutor.execute {
            if (activityDestroyed || attempt != adbAttempt) return@execute
            val result = runCatching { connect() }
            val ready = result.getOrNull() == true && localAdbShellBridge.isConnected &&
                localAdbShellBridge.connectedUid in listOf(0, 2000)
            val message = result.exceptionOrNull()?.let {
                "ADB: ${LocalAdbShellBridge.legacyFailureReason(it)}. Проверь отладку и разрешение на ТВ."
            } ?: localAdbShellBridge.status
            if (activityDestroyed || attempt != adbAttempt) {
                localAdbShellBridge.disconnect()
                return@execute
            }
            runOnUiThread {
                handler.removeCallbacks(timeout)
                if (attempt != adbAttempt || activityDestroyed || isFinishing || isDestroyed) {
                    if (attempt == adbAttempt || !tvManagerAdbInFlight) localAdbShellBridge.disconnect()
                    return@runOnUiThread
                }
                tvManagerAdbInFlight = false
                adbFeedback = if (ready) "" else message
                if (ready) {
                    tvManagerShellUid = localAdbShellBridge.connectedUid
                    tvManagerAccessMode = if (tvManagerShellUid == 0) PackageOperationPolicy.AccessMode.LOCAL_ADB_ROOT
                        else PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL
                    tvManagerShellService = localAdbShellBridge.binderService
                }
                updateAdbButton()
                val promptForCode = !ready && repairOnFailure && page == "panel" && root === requestingRoot.get() && hasWindowFocus()
                if (ready || reconnect) refreshTvManagerScreen()
                if (promptForCode) {
                    showTvManagerAdbPairingDialog()
                }
            }
        }
    }

    private fun showTvManagerAdbPairingDialog() {
        if (tvManagerAdbInFlight || activityDestroyed || isFinishing || isDestroyed) return
        val codeInput = android.widget.EditText(this).apply {
            hint = "000000"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
            setSingleLine(true)
            textSize = sp(24f)
            gravity = Gravity.CENTER
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            setHintTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
        }
        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
            .setTitle("Сопряжение ADB по Wi‑Fi")
            .setMessage("Открой на ТВ «Для разработчиков → Отладка по Wi‑Fi → Сопряжение с помощью кода». RFTV автоматически найдёт адрес и порт. Введи шестизначный код с экрана ТВ.")
            .setView(codeInput)
            .setNeutralButton("Настройки ТВ") { _, _ -> openAdbSettings() }
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сопрячь", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val code = codeInput.text?.toString().orEmpty()
                        if (!code.matches(Regex("[0-9]{6}"))) {
                            codeInput.error = "Нужно ровно 6 цифр"
                            return@setOnClickListener
                        }
                        if (tvManagerAdbInFlight) return@setOnClickListener
                        dialog.dismiss()
                        startAdbAttempt { localAdbShellBridge.pairAndConnect(code) }
                    }
                }
                dialog.show()
            }
    }

    private fun showTvAdb() {
        val adbDebuggingEnabled = try {
            android.provider.Settings.Global.getInt(contentResolver,
                android.provider.Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) { false }

        val access = AdbAccessDiagnostics.inspect()
        val ip = try {
            val wifi = applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager
            val raw = wifi.connectionInfo.ipAddress
            if (raw == 0) "Не определён" else
                listOf(raw and 0xff, raw shr 8 and 0xff, raw shr 16 and 0xff, raw shr 24 and 0xff).joinToString(".")
        } catch (_: Exception) { "Недоступен" }

        showPanel("ADB и разрешения") { body ->
            val adbConnected = tvManagerShellService != null && localAdbShellBridge.isConnected
            body.addView(infoCard("СИСТЕМНЫЙ СТАТУС ADB",
                if (adbDebuggingEnabled) "ADB Debugging включён" else "ADB Debugging выключен",
                "Это только системный индикатор отладки. RFTV не изменяет этот параметр."))
            body.addView(infoCard("ЛОКАЛЬНЫЙ ADB RFTV",
                if (adbConnected) "Подключён · UID ${localAdbShellBridge.connectedUid}" else "Не подключён",
                "Для подключения требуется разрешение отладки на самом ТВ."))
            body.addView(adbButton(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            body.addView(infoCard("ЛОКАЛЬНЫЙ IP", ip,
                "Сетевой адрес интерфейса устройства. Не является подтверждением подключения ADB."))
            body.addView(infoCard("ADB-ПОРТ",
                localAdbShellBridge.connectedPort.takeIf { it > 0 }?.toString() ?: access.portLabel,
                "Порт отображается только после подтверждения локального ADB."))
            body.addView(sectionLabel("ПРОВЕРЕННЫЕ ВОЗМОЖНОСТИ"))
            body.addView(infoCard("Чтение системной информации",
                if (access.systemInfoAvailable) "Доступно" else "Не подтверждено",
                "Диагностика через публичные Android API."))
            body.addView(infoCard("ADB Shell",
                if (adbConnected) "Доступен" else "Нет доступа",
                "Проверяется фактическим выполнением команды без изменения состояния устройства."))
            body.addView(infoCard("Управление пакетами",
                if (adbConnected) "Локальный ADB shell подключён" else "Недоступно / не подтверждено",
                "Без ADB остаётся доступен анализ со светофором. Любое изменение пакета выполняется отдельно, после snapshot и с проверкой результата."))
            body.addView(infoCard("Root",
                if (access.rootAvailable) "Обнаружен" else "Не обнаружен",
                "Root не требуется для обычной диагностики и не предполагается автоматически."))
            body.addView(glassButton("Повторить проверку") { showTvAdb() },
                LinearLayout.LayoutParams(-2, dp(48)))
        }
    }

    private fun showTvAutomaticCleanup() {
        val generation = ++tvManagerInventoryGeneration
        val channelReady = tvManagerShellService != null && (tvManagerShellUid == 0 || tvManagerShellUid == 2000)
        val resultContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultContainer.addView(infoCard("СТРОГАЯ ПРОВЕРКА", "Проверяем кандидатов…",
            "Сканирование профиля и текущего состояния пакетов выполняется в фоне."))
        showPanel("Автоматическая очистка") { body ->
            body.addView(resultContainer)
        }
        tvManagerExecutor.execute {
            val integrityOk = tvManagerController.integrityVerified()
            val scanResult = if (integrityOk) {
                runCatching { tvManagerController.automaticCandidates() }
            } else {
                Result.failure(IllegalStateException(
                    "Хранилище snapshot/journal не прошло проверку целостности. Автоматическая очистка заблокирована; открой «Журнал операций» для диагностики."
                ))
            }
            val profileSupported = TvManagerProfiles.matchingProfiles().isNotEmpty()
            val candidates = scanResult.getOrDefault(emptyList())
            val scanError = scanResult.exceptionOrNull()?.message
            runOnUiThread {
                if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                    page != "panel" || activePanelTitle != "Автоматическая очистка") return@runOnUiThread
                resultContainer.removeAllViews()
                resultContainer.addView(infoCard(
                    if (scanError != null) "ПРОВЕРКА НЕДОСТУПНА" else "СТРОГАЯ ПРОВЕРКА",
                    when {
                        scanError != null -> "Автоматическая очистка заблокирована"
                        profileSupported && !channelReady -> "Для проверки доступа подключи ADB"
                        candidates.isEmpty() -> "Нет разрешённых кандидатов"
                        else -> "Подтверждено кандидатов: ${candidates.size}"
                    },
                    scanError ?: if (!profileSupported) {
                        "Для этой прошивки нет проверенного списка. Открой ручную очистку, чтобы увидеть опыт владельцев других ТВ. Без подтверждения ничего не изменится."
                    } else "Отключаем только проверенные необязательные приложения. Сначала покажем список и попросим подтверждение."
                ))
                if (scanError == null && candidates.isNotEmpty()) {
                    candidates.forEach { candidate ->
                        resultContainer.addView(infoCard(
                            candidate.label,
                            candidate.packageName,
                            "${candidate.profileNote ?: "Нет подтверждённого описания"}\nПроверено для этой прошивки. Данные приложения сохранятся."
                        ))
                    }
                }
                if (candidates.isNotEmpty() && channelReady) {
                    resultContainer.addView(glassButton("Отключить безопасные пакеты") {
                        val summary = candidates.joinToString("\n") { "• ${it.label} — ${it.packageName}" }
                        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                            .setTitle("Запустить автоматическую очистку?")
                            .setMessage("Будут отключены только эти пакеты:\n\n$summary\n\nRFTV сохранит исходные состояния перед каждой операцией. При первой ошибке остановится и восстановит уже изменённые пакеты в обратном порядке.")
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Запустить") { _, _ ->
                                tvManagerExecutor.execute {
                                    val result = tvManagerController.disableAutomaticBatch(true, candidates.map { it.packageName })
                                    runOnUiThread {
                                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                            page != "panel" || activePanelTitle != "Автоматическая очистка") return@runOnUiThread
                                        val details = if (result.rollbackMessages.isEmpty()) "" else "\n" + result.rollbackMessages.joinToString("\n")
                                        Toast.makeText(this, result.message + details, Toast.LENGTH_LONG).show()
                                        showTvAutomaticCleanup()
                                    }
                                }
                            }.show()
                    }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(10) })
                } else if (scanError == null) {
                    if (profileSupported && !channelReady) {
                        resultContainer.addView(adbButton(), LinearLayout.LayoutParams(-1, -2))
                    }
                    resultContainer.addView(glassButton("Посмотреть приложения") {
                        navigateToNestedPanel({ showTvAutomaticCleanup() }) { showTvManualCleanup() }
                    }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(8) })
                }
            }
        }
    }
    private fun showTvManualCleanup(initialFilter: String = "Все", returnInfo: String? = null) {
        data class PackageRow(
            val app: ApplicationInfo,
            val label: String,
            val preview: TvManagerPackageController.Preview?,
            val disabled: Boolean,
            val snapshot: TvManagerOperationStore.Snapshot?,
            val status: PackageTrafficLightPolicy.Status
        )

        val generation = ++tvManagerInventoryGeneration
        val channelReady = tvManagerShellService != null && (tvManagerShellUid == 0 || tvManagerShellUid == 2000)
        showPanel("Ручная очистка", fullScreen = true, showHeader = false) { body ->
            val supported = TvManagerProfiles.matchingProfiles().isNotEmpty()
            body.addView(infoCard("РУЧНАЯ ОЧИСТКА",
                when {
                    !supported -> "Автоочистка недоступна · проверяй приложения по одному"
                    !channelReady -> "Для изменений нужно подключение ADB"
                    else -> "Выбери приложение для проверки"
                },
                if (!supported) "Жёлтый — нет гарантии для этого ТВ. В «Инфо» указаны назначение и опыт других владельцев. Неизвестные и защищённые приложения заблокированы."
                else "Перед отключением попросим подтверждение и сохраним исходное состояние. Данные приложения останутся на ТВ."))
            if (!channelReady) {
                body.addView(adbButton(), LinearLayout.LayoutParams(-1, -2))
            }
            val list = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                tag = "manual-packages"
            }
            // The panel already owns the vertical ScrollView. Keep the package list
            // in that same scroll hierarchy to avoid a fixed-height nested scroller
            // fighting the outer panel on TV resolutions.
            var rows: List<PackageRow> = emptyList()
            var inventoryLoaded = false
            var storeBlocked = false
            var scanError: String? = null

            var selectedTrafficFilter = initialFilter

            fun render() {
                list.removeAllViews()
                if (!inventoryLoaded) {
                    list.addView(infoCard("СКАНИРОВАНИЕ", "Загружаем список пакетов", "Чтение PackageManager выполняется в фоне, интерфейс остаётся доступен."))
                    return
                }
                if (scanError != null) {
                    list.addView(infoCard("ПРОВЕРКА НЕДОСТУПНА", "Список не подтверждён · изменения заблокированы", scanError ?: "Неизвестная ошибка"))
                    return
                }
                if (storeBlocked) {
                    list.addView(infoCard("ПРОВЕРКА НЕДОСТУПНА", "Журнал не прошёл проверку",
                        "Доступен только просмотр. Все изменения заблокированы."))
                }
                val filtered = rows.filter { item ->
                    val status = item.status
                    when (selectedTrafficFilter) {
                        "Зелёные" -> status == PackageTrafficLightPolicy.Status.GREEN
                        "Жёлтые" -> status == PackageTrafficLightPolicy.Status.YELLOW
                        "Красные" -> status == PackageTrafficLightPolicy.Status.RED
                        else -> true
                    }
                }
                list.addView(infoCard("ПАКЕТЫ", "${filtered.size} из ${rows.size}",
                    "Справа — состояние пакета и «Инфо». Отключение доступно только после проверки. Серый переключатель — только просмотр."))
                if (filtered.isEmpty()) {
                    list.addView(infoCard("Нет пакетов в этой группе", "Выбери другой цветовой фильтр", ""))
                }
                filtered.forEach { item ->
                    val app = item.app
                    val label = item.label
                    val preview = item.preview
                    val disabled = item.disabled
                    val owned = item.snapshot
                    val protected = item.status == PackageTrafficLightPolicy.Status.RED
                    val trafficLight = item.status
                    val trafficLabel = PackageTrafficLightPolicy.label(trafficLight)
                    val trafficColor = when (trafficLight) {
                        PackageTrafficLightPolicy.Status.RED -> 0xFFE45C64.toInt()
                        PackageTrafficLightPolicy.Status.YELLOW -> 0xFFE6B84D.toInt()
                        PackageTrafficLightPolicy.Status.GREEN -> 0xFF55B982.toInt()
                    }
                    val suspended = preview?.isSuspended == true
                    val trafficContext = when {
                        trafficLight == PackageTrafficLightPolicy.Status.RED -> "Защита · только просмотр"
                        preview == null -> "Проверка недоступна"
                        preview.decision.allowed && preview.evidence.eligible -> "Только вручную · есть опыт других ТВ"
                        preview.decision.allowed -> "Можно отключить после подтверждения"
                        preview.evidence.eligible -> "Опыт других ТВ · условия в «Инфо»"
                        trafficLight == PackageTrafficLightPolicy.Status.GREEN ->
                            "Проверен для этой прошивки"
                        trafficLight == PackageTrafficLightPolicy.Status.YELLOW &&
                            preview.referenceModels.isNotEmpty() ->
                            "Есть в CleanYourTV, безопасность не подтверждена"
                        else -> "Недостаточно данных · только просмотр"
                    }
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(8), dp(12), dp(8))
                        background = RftvDesignSystem.interactiveSurface(
                            this@MainActivity, false, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                        )
                        isFocusable = false
                    }
                    row.addView(View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(trafficColor)
                        }
                    }, LinearLayout.LayoutParams(dp(12), dp(12)).apply { rightMargin = dp(10) })
                    val packageIcon = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = appIconImageMask()
                        clipToOutline = true
                        contentDescription = label
                        isFocusable = false
                    }
                    row.addView(createAppIconFrame(packageIcon), LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                        rightMargin = dp(10)
                    })
                    val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    fun openDetails(fromInfo: Boolean) {
                        val id = app.packageName
                        val filter = selectedTrafficFilter
                        tvManagerFocusPackage = id
                        navigateToNestedPanel({ showTvManualCleanup(filter, if (fromInfo) id else null) }) {
                            showTvPackageDetails(app)
                        }
                    }
                    val titleView = TextView(this).apply {
                        text = label
                        textSize = sp(RftvDesignSystem.Size.TV_PACKAGE_TITLE_SP)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                        maxLines = 1
                        isFocusable = true
                        isFocusableInTouchMode = true
                        isClickable = true
                        contentDescription = "Подробности пакета $label. OK — открыть"
                        setOnFocusChangeListener { _, focused ->
                            row.background = RftvDesignSystem.interactiveSurface(
                                this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                            )
                            setTextColor(if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                                else RftvDesignSystem.primaryText(isDarkTheme()))
                            (textColumn.getChildAt(1) as? TextView)?.setTextColor(
                                if (focused) RftvDesignSystem.focusedText(isDarkTheme()) else RftvDesignSystem.primaryText(isDarkTheme())
                            )
                        }
                        setOnClickListener {
                            openDetails(false)
                        }
                    }
                    val detailView = TextView(this).apply {
                        text = "${if (suspended) "Приостановлено" else if (disabled) "Отключено" else "Включено"} · $trafficLabel · $trafficContext\n${app.packageName}"
                        textSize = sp(RftvDesignSystem.Size.TV_PACKAGE_DETAIL_SP)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        maxLines = 3
                    }
                    textColumn.addView(titleView)
                    textColumn.addView(detailView)
                    detailView.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                    row.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
                    val toggleAction = ManualPackageTogglePolicy.action(disabled, owned != null)
                    val toggle = manualSwitch(app, label, preview, channelReady, disabled, owned != null)
                    val toggleEnabled = toggle.isEnabled
                    toggle.apply {
                        contentDescription = when {
                            toggleAction == ManualPackageTogglePolicy.Action.RESTORE ->
                                "Восстановить исходное состояние ${app.packageName}"
                            owned != null -> "Для ${app.packageName} сохранён snapshot; используй отдельное действие восстановления ниже"
                            disabled -> "Пакет уже отключён до RFTV: ${app.packageName}"
                            protected -> "Защищённый пакет: ${app.packageName}"
                            suspended -> "Пакет приостановлен системой: ${app.packageName}"
                            !toggleEnabled -> "Изменение заблокировано: ${app.packageName}"
                            else -> "Отключить ${app.packageName}"
                        }
                    }
                    fun resetToggle(button: android.widget.Switch) {
                        button.isEnabled = toggleEnabled && localAdbShellBridge.isConnected
                        if (button.isEnabled) button.requestFocus()
                    }
                    toggle.bindPackageRequest(!disabled, toggleEnabled) { button ->
                        tvManagerFocusPackage = app.packageName
                        if (toggleAction == ManualPackageTogglePolicy.Action.DISABLE) {
                            val observedOn = preview?.evidence?.examples?.takeIf { it.isNotEmpty() }
                                ?: "Проверенный профиль этого ТВ"
                            val warning = (preview?.decision?.reason ?: "Назначение пакета не подтверждено.") +
                                "\nСветофор: $trafficLabel. Наблюдался на: $observedOn." +
                                "\nОписание: ${preview?.profileNote ?: "В базе нет подтверждённого описания."}"
                            AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                                .setTitle(if (trafficLight == PackageTrafficLightPolicy.Status.YELLOW) "Риск для этой прошивки неизвестен" else "Отключить пакет вручную?")
                                .setMessage("$label\n${app.packageName}\n\n$warning\n\nВозможные последствия: приложение или зависимые функции ТВ могут перестать работать. Данные не удаляются. RFTV сохранит исходное состояние и попытается откатить изменение при ошибке.")
                                .setNegativeButton("Отмена") { _, _ -> resetToggle(button) }
                                .setPositiveButton("Отключить") { _, _ ->
                                    tvManagerExecutor.execute {
                                        val result = tvManagerController.disable(
                                            app.packageName, PackageOperationPolicy.Mode.MANUAL, true
                                        )
                                        runOnUiThread {
                                            if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                                page != "panel" || !activePanelTitle.startsWith("Ручная очистка")) return@runOnUiThread
                                            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                                            showTvManualCleanup(selectedTrafficFilter)
                                        }
                                    }
                                }.setOnCancelListener { resetToggle(toggle) }
                                .show()
                        } else if (toggleAction == ManualPackageTogglePolicy.Action.RESTORE && owned != null) {
                            AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                                .setTitle("Восстановить пакет?")
                                .setMessage("$label\n${app.packageName}\n\nRFTV вернёт точное сохранённое состояние: ${owned.originalEnabledSetting}.")
                                .setNegativeButton("Отмена") { _, _ -> resetToggle(button) }
                                .setPositiveButton("Восстановить") { _, _ ->
                                    tvManagerExecutor.execute {
                                        val result = tvManagerController.restore(app.packageName)
                                        runOnUiThread {
                                            if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                                page != "panel" || !activePanelTitle.startsWith("Ручная очистка")) return@runOnUiThread
                                            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                                            showTvManualCleanup(selectedTrafficFilter)
                                        }
                                    }
                                }.setOnCancelListener { resetToggle(toggle) }
                                .show()
                        } else {
                            resetToggle(button)
                        }
                    }
                    toggle.setOnFocusChangeListener { _, focused ->
                        row.background = RftvDesignSystem.interactiveSurface(
                            this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                        )
                        val color = if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                            else RftvDesignSystem.primaryText(isDarkTheme())
                        titleView.setTextColor(color)
                        detailView.setTextColor(color)
                    }
                    row.addView(toggle)
                    val info = packageInfoButton(label) { openDetails(true) }
                    row.addView(info)
                    row.tag = "package-row:${trafficLight.name}:${app.packageName}"
                    titleView.id = View.generateViewId()
                    info.id = View.generateViewId()
                    toggle.id = View.generateViewId()
                    titleView.nextFocusRightId = if (toggleEnabled) toggle.id else info.id
                    info.nextFocusLeftId = if (toggleEnabled) toggle.id else titleView.id
                    toggle.nextFocusLeftId = titleView.id
                    toggle.nextFocusRightId = info.id
                    list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    loadCatalogIcon(app.packageName, packageIcon, sizeDp = 42)
                    if (tvManagerFocusPackage == app.packageName) {
                        titleView.post {
                            (if (returnInfo == app.packageName) info else titleView).requestFocus()
                            tvManagerFocusPackage = null
                        }
                    }
                    if (owned != null && !toggleEnabled && channelReady) {
                        list.addView(glassButton("Проверить и вернуть исходное состояние") {
                            AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                                .setTitle("Завершить незавершённую операцию?")
                                .setMessage("${app.packageName}\nRFTV сохранил исходный snapshot, но текущее состояние не подтверждено. Команда вернёт сохранённое состояние и проверит результат.")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Восстановить") { _, _ ->
                                    tvManagerExecutor.execute {
                                        val result = tvManagerController.restore(app.packageName)
                                        runOnUiThread {
                                            if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                                page != "panel" || !activePanelTitle.startsWith("Ручная очистка")) return@runOnUiThread
                                            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                                            showTvManualCleanup(selectedTrafficFilter)
                                        }
                                    }
                                }.show()
                        }, LinearLayout.LayoutParams(-2, dp(42)).apply { bottomMargin = dp(8) })
                    }
                }
            }

            val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Все", "Зелёные", "Жёлтые", "Красные").forEach { filter ->
                filterRow.addView(glassButton(filter) {
                    selectedTrafficFilter = filter
                    render()
                }, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    rightMargin = dp(5)
                })
            }
            body.addView(filterRow, LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(8) })

            render()
            body.addView(list, LinearLayout.LayoutParams(-1, -2))
            tvManagerExecutor.execute {
                try {
                    val integrityOk = tvManagerController.integrityVerified()
                    tvManagerController.refreshProtectionSnapshot()
                    val snapshots = if (integrityOk) tvManagerController.activeSnapshots().associateBy { it.packageName }
                        else emptyMap()
                    val loadedApps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                    val loadedRows = loadedApps.map { app ->
                        val label = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
                        val preview = if (integrityOk) tvManagerController.previewWithVerifiedStore(
                            app.packageName,
                            PackageOperationPolicy.Mode.MANUAL,
                            hasActiveSnapshot = app.packageName in snapshots
                        ) else null
                        val setting = preview?.enabledSetting ?: try {
                            packageManager.getApplicationEnabledSetting(app.packageName)
                        } catch (_: Exception) { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT }
                        val disabled = setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED ||
                            (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && !app.enabled)
                        PackageRow(app, label, preview, disabled, snapshots[app.packageName],
                            inventoryStatus(app, preview))
                    }.sortedWith(
                        compareBy<PackageRow> {
                            PackageTrafficLightPolicy.sortOrder(it.status)
                        }.thenBy { it.label.lowercase(Locale.getDefault()) }
                    )
                    runOnUiThread {
                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                            page != "panel" || !activePanelTitle.startsWith("Ручная очистка")) return@runOnUiThread
                        rows = loadedRows
                        storeBlocked = !integrityOk
                        inventoryLoaded = true
                        render()
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                            page != "panel" || !activePanelTitle.startsWith("Ручная очистка")) return@runOnUiThread
                        scanError = error.message ?: "PackageManager недоступен"
                        inventoryLoaded = true
                        render()
                    }
                }
            }
        }
    }

    private fun showTvDisabledPackages() {
        val generation = ++tvManagerInventoryGeneration
        val resultContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultContainer.addView(infoCard("СКАНИРОВАНИЕ", "Проверяем состояние пакетов",
            "Чтение PackageManager и журнала RFTV выполняется в фоне."))
        showPanel("Отключённые пакеты") { body ->
            body.addView(resultContainer)
        }
        tvManagerExecutor.execute {
            val integrityOk = tvManagerController.integrityVerified()
            val restoreAvailable = tvManagerController.restoreAvailable()
            val owned = if (restoreAvailable) try {
                tvManagerController.activeSnapshots().associateBy { it.packageName }
            } catch (_: Exception) { emptyMap() } else emptyMap()
            val disabledRead = try {
                val apps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                val states = apps.map { app -> app to isPackageDisabled(app.packageName, app.enabled) }
                val unknownCount = states.count { it.second == null }
                val disabledApps = states.filter { it.second == true }.map { (app, _) ->
                    val label = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
                    app to label
                }
                Triple(disabledApps, unknownCount, null)
            } catch (error: Exception) {
                Triple(emptyList<Pair<ApplicationInfo, String>>(), 0, error)
            }
            val disabled = disabledRead.first
            val disabledUnknownCount = disabledRead.second
            val disabledReadError = disabledRead.third
            runOnUiThread {
                if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                    page != "panel" || activePanelTitle != "Отключённые пакеты") return@runOnUiThread
                resultContainer.removeAllViews()
                if (!restoreAvailable) {
                    resultContainer.addView(infoCard(
                        "ЖУРНАЛ НЕДОСТУПЕН",
                        "Восстановление заблокировано",
                        "Нельзя достоверно определить, какие пакеты изменял RFTV. Не пытайся восстанавливать их вручную через этот экран."
                    ))
                } else {
                    resultContainer.addView(infoCard(
                        if (integrityOk) "ИЗМЕНЕНИЯ RFTV" else "СТАРЫЕ ОПЕРАЦИИ RFTV",
                        "${owned.size} сохранённых исходных состояний",
                        if (integrityOk) {
                            "Можно восстановить только пакеты, которые RFTV изменил и для которых сохранил snapshot. Ранее отключённые пользователем пакеты не затрагиваются."
                        } else {
                            "Доступно только ограниченное восстановление старых операций: требуется тот же fingerprint прошивки и подтверждённое состояние отключения RFTV. Новые изменения заблокированы."
                        }
                    ))
                }
                if (owned.isNotEmpty()) {
                    resultContainer.addView(glassButton("Восстановить все изменения RFTV") {
                        AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                            .setTitle("Восстановить все пакеты RFTV?")
                            .setMessage("Будет восстановлено ${owned.size} сохранённых состояний. Пакеты, отключённые до RFTV, не затрагиваются.")
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Восстановить все") { _, _ ->
                                tvManagerExecutor.execute {
                                    val results = tvManagerController.restoreAll()
                                    val success = results.count { it.success }
                                    val failed = results.size - success
                                    runOnUiThread {
                                        if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                            page != "panel" || activePanelTitle != "Отключённые пакеты") return@runOnUiThread
                                        Toast.makeText(this, "Восстановлено: $success · ошибок: $failed", Toast.LENGTH_LONG).show()
                                        showTvDisabledPackages()
                                    }
                                }
                            }.show()
                    }, LinearLayout.LayoutParams(-2, dp(48)).apply { bottomMargin = dp(10) })
                }
                val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                if (disabledReadError != null) {
                    list.addView(infoCard(
                        "СПИСОК НЕДОСТУПЕН",
                        "PackageManager не вернул данные",
                        "Ошибка чтения не считается пустым списком. Повторная проверка возможна после восстановления доступа к системной информации."
                    ))
                } else {
                    if (disabledUnknownCount > 0) {
                        list.addView(infoCard(
                            "ЧАСТЬ СОСТОЯНИЙ НЕ ПРОЧИТАНА",
                            disabledUnknownCount.toString() + " пакетов",
                            "Список отключённых пакетов неполный: PackageManager не подтвердил состояние части приложений."
                        ))
                    }
                    list.addView(infoCard("НАЙДЕНО ОТКЛЮЧЁННЫХ ПАКЕТОВ",
                        disabled.size.toString(),
                        "Состояние отражает PackageManager. Только пакеты с подтверждённым snapshot RFTV можно восстановить отсюда."))
                    if (disabled.isEmpty() && disabledUnknownCount == 0) {
                        list.addView(infoCard("Список пуст", "Отключённых пакетов не найдено", ""))
                    }
                }
                val rftvDisabled = disabled.filter { (app, _) -> restoreAvailable && owned.containsKey(app.packageName) }
                val previouslyDisabled = disabled.filter { (app, _) -> !restoreAvailable || app.packageName !in owned }
                fun addDisabledEntry(app: ApplicationInfo, label: String, snapshot: TvManagerOperationStore.Snapshot?) {
                    val detail = when {
                        !restoreAvailable -> "Происхождение неизвестно: журнал RFTV не прошёл проверку. Восстановление заблокировано."
                        snapshot != null && !integrityOk -> "Старая операция RFTV · восстановление разрешено только в ограниченном режиме · исходное состояние: ${snapshot.originalEnabledSetting}"
                        snapshot != null -> "Отключено через RFTV · дата: ${android.text.format.DateFormat.format("dd.MM.yyyy HH:mm", snapshot.createdAt)} · исходное состояние: ${snapshot.originalEnabledSetting}"
                        else -> "Отключено ранее системой или пользователем · только просмотр. RFTV не будет включать этот пакет."
                    }
                    val entry = LinearLayout(this).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(infoCard(label, app.packageName, detail), LinearLayout.LayoutParams(0, -2, 1f))
                        addView(packageSwitch(label, disabled = true, editable = false))
                        addView(packageInfoButton(label) {
                            navigateToNestedPanel({ showTvDisabledPackages() }) { showTvPackageDetails(app) }
                        })
                    }
                    list.addView(entry)
                    if (snapshot != null && restoreAvailable) {
                        list.addView(glassButton("Восстановить исходное состояние") {
                            AlertDialog.Builder(ContextThemeWrapper(this, RftvDialogThemePolicy.styleFor(isDarkTheme())))
                                .setTitle("Восстановить пакет?")
                                .setMessage("$label\\n${app.packageName}\\nRFTV вернёт сохранённое состояние ${snapshot.originalEnabledSetting}.")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Восстановить") { _, _ ->
                                    tvManagerExecutor.execute {
                                        val result = tvManagerController.restore(app.packageName)
                                        runOnUiThread {
                                            if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                                page != "panel" || activePanelTitle != "Отключённые пакеты") return@runOnUiThread
                                            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                                            showTvDisabledPackages()
                                        }
                                    }
                                }.show()
                        }, LinearLayout.LayoutParams(-2, dp(44)).apply { bottomMargin = dp(8) })
                    }
                }
                if (rftvDisabled.isNotEmpty()) {
                    list.addView(sectionLabel("ОТКЛЮЧЕНО ЧЕРЕЗ RFTV"))
                    rftvDisabled.forEach { (app, label) -> addDisabledEntry(app, label, owned[app.packageName]) }
                }
                if (previouslyDisabled.isNotEmpty()) {
                    list.addView(sectionLabel(
                        if (restoreAvailable) "ОТКЛЮЧЕНО РАНЕЕ СИСТЕМОЙ / ПОЛЬЗОВАТЕЛЕМ"
                        else "ПРОИСХОЖДЕНИЕ ОТКЛЮЧЕНИЯ НЕ УСТАНОВЛЕНО"
                    ))
                    previouslyDisabled.forEach { (app, label) -> addDisabledEntry(app, label, null) }
                }
                resultContainer.addView(list)
            }
        }
    }
    private fun showTvOperationLog() {
        val journalRead = try {
            tvManagerController.journal() to null
        } catch (error: Exception) {
            Log.e("RFTVManager", "Operation journal is unreadable; keeping TV Manager mutations blocked", error)
            emptyList<TvManagerOperationStore.JournalEntry>() to error
        }
        val entries = journalRead.first
        val journalError = journalRead.second
        showPanel("Журнал операций") { body ->
            if (journalError != null) {
                body.addView(infoCard(
                    "Журнал недоступен",
                    "Операции TV Manager заблокированы",
                    "Не удалось проверить целостность журнала. Он не считается пустым; восстановление и новые изменения заблокированы."
                ))
            } else {
                body.addView(infoCard("ИСТОРИЯ", "${entries.size} записей",
                    "Журнал содержит сохранение исходного состояния, отключение, восстановление и результаты отката."))
                if (entries.isEmpty()) body.addView(infoCard("История пуста", "Операций пока нет", ""))
            }
            entries.forEach { entry ->
                body.addView(infoCard(
                    "${entry.action} · ${entry.packageName}",
                    SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp)),
                    "${entry.result}\nПровайдер: ${entry.provider}\nСостояние: ${entry.beforeState} → ${entry.afterState}"
                ))
            }
        }
    }

    private fun showPanel(
        title: String,
        fullScreen: Boolean = false,
        showHeader: Boolean = true,
        content: (LinearLayout) -> Unit
    ) {
        clearSettingsViewReferences()
        val isCatalog = title == "Каталог приложений"
        val perf = if (isCatalog) beginOverlayPerf("app_catalog") else null
        val backdropSnapshot = perf?.let { captureBackdropSnapshot(it) }
        releaseOverlayBackdrop()
        val buildStartedAt = if (perf != null) SystemClock.elapsedRealtime() else 0L
        page = "panel"
        activePanelTitle = title
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(carouselTask)
        handler.removeCallbacks(homeWeatherTask)

        root = FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        if (perf != null) addGlassBackdrop(root, backdropSnapshot, perf)
        else addWallpaperGlassBackdrop(root)
        val panelBackground = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.PANEL_BACKDROP_GRADIENT_START, divisor = 2),
                    RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.PANEL_BACKDROP_GRADIENT_END, divisor = 2)
                )
            )
        }
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            background = RftvDesignSystem.panelSurface(this@MainActivity, isDarkTheme())
            val verticalInset = when {
                fullScreen -> dp(20)
                isCatalog -> dp(8)
                else -> dp(RftvDesignSystem.Spacing.LG)
            }
            val horizontalInset = if (fullScreen) dp(28) else dp(RftvDesignSystem.Spacing.XL)
            setPadding(horizontalInset, verticalInset, horizontalInset, verticalInset)
            elevation = dp(RftvDesignSystem.Elevation.PANEL_DP).toFloat()
        }
        if (!isCatalog && showHeader) {
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val heading = TextView(this).apply {
                text = title
                textSize = sp(RftvDesignSystem.Size.PAGE_TITLE_SP)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            }
            header.addView(heading, LinearLayout.LayoutParams(0, dp(RftvDesignSystem.Size.PANEL_HEADER_HEIGHT), 1f))
            shell.addView(header)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = fullScreen
            if (isCatalog) isSmoothScrollingEnabled = false
            clipToPadding = false
            clipChildren = false
            isVerticalScrollBarEnabled = !fullScreen
            isFocusable = false
            isFocusableInTouchMode = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            when {
                isCatalog -> setPadding(0, 0, 0, 0)
                fullScreen -> setPadding(dp(8), dp(12), dp(8), dp(28))
                else -> setPadding(0, dp(RftvDesignSystem.Spacing.PANEL_BODY_TOP), 0, dp(RftvDesignSystem.Spacing.PANEL_BODY_BOTTOM))
            }
        }
        content(body)
        scroll.addView(body)
        shell.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(panelBackground, FrameLayout.LayoutParams(-1, -1))
        val panelWidth = if (fullScreen) {
            (resources.displayMetrics.widthPixels - dp(36)).coerceAtLeast(dp(280))
        } else if (isCatalog) {
            (resources.displayMetrics.widthPixels * RftvDesignSystem.Size.CATALOG_PANEL_WIDTH_FRACTION).toInt()
        } else {
            (resources.displayMetrics.widthPixels * RftvDesignSystem.Size.PANEL_WIDTH_FRACTION).toInt()
        }
        val panelHeight = if (fullScreen) {
            (resources.displayMetrics.heightPixels - dp(32)).coerceAtLeast(dp(240))
        } else {
            (resources.displayMetrics.heightPixels * if (isCatalog) RftvDesignSystem.Size.CATALOG_PANEL_HEIGHT_FRACTION else RftvDesignSystem.Size.SETTINGS_PANEL_HEIGHT_FRACTION).toInt()
        }
        root.addView(shell, FrameLayout.LayoutParams(panelWidth, panelHeight, Gravity.CENTER))
        if (perf != null) perf.buildMs = SystemClock.elapsedRealtime() - buildStartedAt
        val layoutStartedAt = if (perf != null) SystemClock.elapsedRealtime() else 0L
        setContentView(root)
        if (perf != null) {
            recordOverlayLayout(perf, root, layoutStartedAt)
            root.post { logOverlayOpen(perf) }
        }
        // Use the same restrained reveal on every secondary panel. The backdrop and
        // shell animate independently so the photo stays stable and no blur is repeated.
        panelBackground.alpha = 0f
        shell.alpha = 0f
        shell.translationY = dp(12).toFloat()
        panelBackground.animate()
            .alpha(1f)
            .setDuration(RftvDesignSystem.Motion.SECONDARY_REVEAL_DURATION_MS)
            .start()
        shell.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(RftvDesignSystem.Motion.SECONDARY_REVEAL_DURATION_MS)
            .start()
        // Start on the first actionable item. If the panel is informational,
        // keep its scroll viewport focusable so DPAD and hardware Back remain usable.
        body.post {
            if (isCatalog) return@post
            if (!requestFirstFocusable(body)) {
                scroll.isFocusable = true
                scroll.isFocusableInTouchMode = true
                scroll.requestFocus()
            }
        }
    }

    private fun isDebugBuild(): Boolean =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun javaHeapUsedBytes(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    private fun beginOverlayPerf(name: String): OverlayPerfMetrics {
        val javaHeapBefore = javaHeapUsedBytes()
        val nativeHeapBefore = android.os.Debug.getNativeHeapAllocatedSize()
        val diagnosticRecord = OverlayDiagnosticsStore.begin(name, javaHeapBefore, nativeHeapBefore)
        val metrics = OverlayPerfMetrics(
            overlay = name,
            openedAt = SystemClock.uptimeMillis(),
            openCount = diagnosticRecord.openCount,
            javaHeapBeforeBytes = javaHeapBefore,
            nativeHeapBeforeBytes = nativeHeapBefore,
            diagnosticRecord = diagnosticRecord
        )
        if (isDebugBuild()) {
            Log.d(
                "RFTV_PERF",
                "event=opening overlay=$name open_count=${metrics.openCount} java_heap_before_bytes=${metrics.javaHeapBeforeBytes} native_heap_before_bytes=${metrics.nativeHeapBeforeBytes}"
            )
        }
        return metrics
    }

    // Draw only the photographic layer into the <=480px target. Drawing the whole root
    // bakes the clock, weather controls and Dock into the blur, creating visible ghosting
    // underneath Control Center, catalog and Settings.
    private fun captureBackdropSnapshot(metrics: OverlayPerfMetrics? = null): Bitmap? {
        val backdropSource = if (::wallpaperView.isInitialized) wallpaperView else null
        if (!::root.isInitialized || root.width <= 0 || root.height <= 0 ||
            backdropSource == null || backdropSource.width <= 0 || backdropSource.height <= 0
        ) return null
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            val size = OverlaySnapshotSizing.fit(root.width, root.height)
            val width = size.width
            val height = size.height
            metrics?.screenshotWidthPx = width
            metrics?.screenshotHeightPx = height
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.scale(width / backdropSource.width.toFloat(), height / backdropSource.height.toFloat())
                backdropSource.draw(canvas)
                metrics?.screenshotBitmapBytes = bitmap.allocationByteCount
                metrics?.captureMs = SystemClock.elapsedRealtime() - startedAt
            }
        } catch (_: Throwable) {
            metrics?.captureMs = SystemClock.elapsedRealtime() - startedAt
            null
        }
    }

    private fun addWallpaperGlassBackdrop(container: FrameLayout) {
        val selectionKey = lastAppliedWallpaperKey ?: return
        val backdrop = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            colorFilter = glassBackdropColorFilter
            contentDescription = "Размытый фон Liquid Glass"
            isFocusable = false
        }
        container.addView(backdrop, 0, FrameLayout.LayoutParams(-1, -1))
        container.addView(View(this).apply {
            setBackgroundColor(RftvDesignSystem.ColorTokens.PANEL_BACKDROP_TINT)
            isFocusable = false
        }, 1, FrameLayout.LayoutParams(-1, -1))
        activeGlassBackdropView = backdrop
        setActiveGlassBackdropKey(selectionKey)
        refreshGlassBackdrop()
    }

    private fun addGlassBackdrop(container: FrameLayout, snapshot: Bitmap?, metrics: OverlayPerfMetrics? = null) {
        val backdrop = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            colorFilter = glassBackdropColorFilter
            contentDescription = "Размытый снимок экрана Liquid Glass"
            isFocusable = false
            setBackgroundColor(RftvDesignSystem.ColorTokens.OVERLAY_BACKDROP_FALLBACK)
        }
        container.addView(backdrop, 0, FrameLayout.LayoutParams(-1, -1))
        container.addView(View(this).apply {
            setBackgroundColor(RftvDesignSystem.ColorTokens.OVERLAY_BACKDROP_TINT)
            isFocusable = false
        }, 1, FrameLayout.LayoutParams(-1, -1))
        activeGlassBackdropView = backdrop
        if (snapshot == null) {
            metrics?.let { logBlurResult(it, 0L, 0, 0, false) }
            return
        }

        val generation = ++overlayBlurGeneration
        overlayBlurTasks.submit(
            onDiscardBeforeStart = { if (!snapshot.isRecycled) snapshot.recycle() }
        ) {
            val downscaledBytes = snapshot.allocationByteCount
            val blurStartedAt = SystemClock.elapsedRealtime()
            val blurred = try {
                // The UI thread already rendered directly into the final low-resolution bitmap.
                GlassBackdrop.createBlurredSnapshot(
                    snapshot, snapshot.width, snapshot.height, radius = 7, passes = 3
                )
            } catch (_: Throwable) {
                null
            } finally {
                if (!snapshot.isRecycled) snapshot.recycle()
            }
            val blurElapsed = SystemClock.elapsedRealtime() - blurStartedAt
            val blurredBytes = blurred?.allocationByteCount ?: 0
            postBlurResult(blurred) {
                if (generation != overlayBlurGeneration || activityDestroyed || isFinishing || activeGlassBackdropView !== backdrop) {
                    blurred?.takeIf { !it.isRecycled }?.recycle()
                    return@postBlurResult
                }
                if (blurred != null) {
                    overlayBlurBitmap?.takeIf { !it.isRecycled }?.recycle()
                    overlayBlurBitmap = blurred
                    backdrop.setImageBitmap(blurred)
                }
                metrics?.let { logBlurResult(it, blurElapsed, downscaledBytes, blurredBytes, blurred != null) }
            }
        }
    }

    private fun logOverlayOpen(metrics: OverlayPerfMetrics) {
        val openToVisibleMs = SystemClock.uptimeMillis() - metrics.openedAt
        val javaHeapAfter = javaHeapUsedBytes()
        val nativeHeapAfter = android.os.Debug.getNativeHeapAllocatedSize()
        OverlayDiagnosticsStore.opened(
            metrics.diagnosticRecord,
            metrics.captureMs,
            openToVisibleMs,
            metrics.screenshotBitmapBytes,
            javaHeapAfter,
            nativeHeapAfter
        )
        if (!isDebugBuild()) return
        Log.d(
            "RFTV_PERF",
            "event=opened overlay=${metrics.overlay} open_count=${metrics.openCount} open_to_visible_ms=$openToVisibleMs capture_ms=${metrics.captureMs} build_ms=${metrics.buildMs} layout_ms=${metrics.layoutMs} screenshot_width_px=${metrics.screenshotWidthPx} screenshot_height_px=${metrics.screenshotHeightPx} screenshot_bitmap_bytes=${metrics.screenshotBitmapBytes} java_heap_before_bytes=${metrics.javaHeapBeforeBytes} java_heap_after_bytes=$javaHeapAfter native_heap_before_bytes=${metrics.nativeHeapBeforeBytes} native_heap_after_bytes=$nativeHeapAfter"
        )
    }

    private fun recordOverlayLayout(metrics: OverlayPerfMetrics, target: View, startedAt: Long) {
        val observer = target.viewTreeObserver
        if (!observer.isAlive) return
        val listener = object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (target.viewTreeObserver.isAlive) target.viewTreeObserver.removeOnPreDrawListener(this)
                metrics.layoutMs = SystemClock.elapsedRealtime() - startedAt
                if (isDebugBuild()) {
                    Log.d("RFTV_PERF", "event=layout_complete overlay=${metrics.overlay} open_count=${metrics.openCount} build_ms=${metrics.buildMs} layout_ms=${metrics.layoutMs}")
                }
                return true
            }
        }
        observer.addOnPreDrawListener(listener)
    }

    private fun logBlurResult(
        metrics: OverlayPerfMetrics,
        blurMs: Long,
        downscaledBytes: Int,
        blurredBytes: Int,
        success: Boolean
    ) {
        OverlayDiagnosticsStore.blurCompleted(
            metrics.diagnosticRecord, blurMs, blurredBytes, success
        )
        if (!isDebugBuild()) return
        Log.d(
            "RFTV_PERF",
            "event=blur_complete overlay=${metrics.overlay} open_count=${metrics.openCount} blur_ms=$blurMs downscaled_bitmap_bytes=$downscaledBytes blurred_bitmap_bytes=$blurredBytes success=$success"
        )
    }

    private fun releaseOverlayBackdrop() {
        overlayBlurTasks.cancel()
        overlayBlurGeneration++
        activeGlassBackdropView?.setImageDrawable(null)
        activeGlassBackdropView = null
        overlayBlurBitmap?.takeIf { !it.isRecycled }?.recycle()
        overlayBlurBitmap = null
    }

    /**
     * Crops the exact wallpaper region behind the Dock, downsamples it before blur,
     * and reuses the same GlassBackdrop radius/passes as the other frosted surfaces.
     */
    private fun currentHomeBackdropBitmap(): Bitmap? {
        val selectionKey = activeGlassBackdropKey ?: lastAppliedWallpaperKey ?: return null
        if (wallpaperBitmapSelectionKey != selectionKey) return null
        return (wallpaperView.drawable as? BitmapDrawable)?.bitmap
    }

    private fun invalidateDockGlassBackdrop() {
        dockBackdropRequestKey = null
        dockBlurTasks.cancel()
        dockBackdropGeneration++
        homeDockBackdropView?.setImageDrawable(null)
        dockGlassBackdropBitmap?.takeIf { !it.isRecycled }?.recycle()
        dockGlassBackdropBitmap = null
    }

    private fun refreshDockGlassBackdrop(source: Bitmap? = currentHomeBackdropBitmap()) {
        val target = homeDockBackdropView ?: return
        if (page != "home" || activityDestroyed || !::dock.isInitialized) return
        val current = currentHomeBackdropBitmap()
        if (source == null || source.isRecycled || current == null) {
            if (dockBackdropRequestKey != null || dockGlassBackdropBitmap != null) invalidateDockGlassBackdrop()
            return
        }
        // A delayed layout callback must never crop an obsolete wallpaper.
        if (source !== current || dock.visibility != View.VISIBLE) return
        if (dock.width <= 0 || dock.height <= 0 || root.width <= 0 || root.height <= 0) return
        val dockLocation = IntArray(2)
        val rootLocation = IntArray(2)
        dock.getLocationOnScreen(dockLocation)
        root.getLocationOnScreen(rootLocation)
        val dockLeft = dockLocation[0] - rootLocation[0]
        val dockTop = dockLocation[1] - rootLocation[1]
        val scale = kotlin.math.max(
            root.width / source.width.toFloat(),
            root.height / source.height.toFloat()
        )
        val offsetX = (root.width - source.width * scale) / 2f
        val offsetY = (root.height - source.height * scale) / 2f
        val left = ((dockLeft - offsetX) / scale).toInt().coerceIn(0, source.width - 1)
        val top = ((dockTop - offsetY) / scale).toInt().coerceIn(0, source.height - 1)
        val right = ((dockLeft + dock.width - offsetX) / scale).toInt().coerceIn(left + 1, source.width)
        val bottom = ((dockTop + dock.height - offsetY) / scale).toInt().coerceIn(top + 1, source.height)
        val size = OverlaySnapshotSizing.fit(dock.width, dock.height)
        val selection = wallpaperBitmapSelectionKey ?: return
        val requestKey = DockBackdropKey(selection, source.generationId, left, top, right, bottom, size)
        if (dockBackdropRequestKey == requestKey) return
        val crop = try {
            Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { bitmap ->
                Canvas(bitmap).drawBitmap(
                    source,
                    Rect(left, top, right, bottom),
                    Rect(0, 0, size.width, size.height),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
            }
        } catch (_: Throwable) {
            return
        }
        dockBackdropRequestKey = requestKey
        val generation = ++dockBackdropGeneration
        dockBlurTasks.submit(
            onDiscardBeforeStart = { if (!crop.isRecycled) crop.recycle() }
        ) {
            val blurred = try {
                GlassBackdrop.createBlurredSnapshot(crop, crop.width, crop.height, radius = 7, passes = 3)
            } catch (_: Throwable) {
                null
            } finally {
                if (!crop.isRecycled) crop.recycle()
            }
            postBlurResult(blurred) {
                if (generation != dockBackdropGeneration || activityDestroyed || isFinishing || homeDockBackdropView !== target) {
                    blurred?.takeIf { !it.isRecycled }?.recycle()
                    return@postBlurResult
                }
                if (blurred != null) {
                    dockGlassBackdropBitmap?.takeIf { it !== blurred && !it.isRecycled }?.recycle()
                    dockGlassBackdropBitmap = blurred
                    target.setImageBitmap(blurred)
                } else {
                    dockBackdropRequestKey = null
                }
            }
        }
    }

    private fun postBlurResult(bitmap: Bitmap?, action: () -> Unit) {
        if (bitmap == null) {
            handler.post(action)
            return
        }
        if (activityDestroyed) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        pendingBlurBitmaps[bitmap] = true
        val posted = handler.post {
            if (pendingBlurBitmaps.remove(bitmap) == null) return@post
            action()
        }
        if (!posted && pendingBlurBitmaps.remove(bitmap) != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
    }

    private fun setActiveGlassBackdropKey(selectionKey: String?) {
        if (activeGlassBackdropKey != selectionKey) {
            homeBlurTasks.cancel()
            glassBackdropLoadingKey = null
        }
        activeGlassBackdropKey = selectionKey
    }

    private fun refreshGlassBackdrop() {
        val selectionKey = activeGlassBackdropKey ?: lastAppliedWallpaperKey ?: return
        val overlayBackdrop = activeGlassBackdropView
        if (overlayBackdrop == null) return
        // The visible drawable may deliberately still be the old photo during a load.
        if (!OverlaySnapshotSizing.matchesSelection(selectionKey, wallpaperBitmapSelectionKey)) return
        if (glassBackdropCacheKey == selectionKey && glassBackdropBitmap?.isRecycled == false) {
            overlayBackdrop?.setImageBitmap(glassBackdropBitmap)
            return
        }
        if (glassBackdropLoadingKey == selectionKey) return
        val source = currentHomeBackdropBitmap() ?: return
        if (source.isRecycled) return
        // Dock crop is rendered synchronously into its own small bitmap before its
        // blur task is queued. Never let a worker retain the wallpaper bitmap:
        refreshDockGlassBackdrop(source)
        val width = min(480, (resources.displayMetrics.widthPixels / 2).coerceAtLeast(240))
        val height = (width * 9f / 16f).toInt().coerceAtLeast(135)
        val blurInput = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { snapshot ->
                Canvas(snapshot).drawBitmap(
                    source,
                    null,
                    Rect(0, 0, width, height),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
                )
            }
        } catch (_: Exception) {
            return
        }
        glassBackdropLoadingKey = selectionKey
        homeBlurTasks.submit(
            onDiscardBeforeStart = { if (!blurInput.isRecycled) blurInput.recycle() }
        ) {
            val blurred = try {
                GlassBackdrop.createBlurredSnapshot(
                    blurInput, blurInput.width, blurInput.height, radius = 7, passes = 3
                )
            } catch (_: Throwable) {
                null
            } finally {
                if (!blurInput.isRecycled) blurInput.recycle()
            }
            postBlurResult(blurred) {
                if (glassBackdropLoadingKey == selectionKey) glassBackdropLoadingKey = null
                if (blurred == null) return@postBlurResult
                if (selectionKey != lastAppliedWallpaperKey || activityDestroyed || isFinishing) {
                    blurred.recycle()
                    return@postBlurResult
                }
                glassBackdropBitmap?.takeIf { it !== blurred && !it.isRecycled }?.recycle()
                glassBackdropBitmap = blurred
                glassBackdropCacheKey = selectionKey
                if (activeGlassBackdropKey == selectionKey) {
                    activeGlassBackdropView?.setImageBitmap(blurred)
                }
            }
        }
    }

    private fun infoCard(title: String, subtitle: String, detail: String): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = RftvDesignSystem.cardSurface(this@MainActivity, isDarkTheme())
            setPadding(dp(RftvDesignSystem.Spacing.CARD_PADDING_HORIZONTAL), dp(RftvDesignSystem.Spacing.CARD_PADDING_VERTICAL), dp(RftvDesignSystem.Spacing.CARD_PADDING_HORIZONTAL), dp(RftvDesignSystem.Spacing.CARD_PADDING_VERTICAL))
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = sp(RftvDesignSystem.Size.CARD_LABEL_SP)
            letterSpacing = 0.1f
            setTextColor(RftvDesignSystem.labelOnGlass(isDarkTheme()))
        })
        card.addView(TextView(this).apply {
            text = subtitle
            textSize = sp(RftvDesignSystem.Size.CARD_TITLE_SP)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            setPadding(0, dp(5), 0, 0)
        })
        if (detail.isNotEmpty()) {
            card.addView(TextView(this).apply {
                text = detail
                textSize = sp(RftvDesignSystem.Size.CARD_BODY_SP)
                setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                setPadding(0, dp(5), 0, 0)
            })
        }
        return card.apply {
            val params = LinearLayout.LayoutParams(-1, -2)
            params.bottomMargin = dp(10)
            layoutParams = params
        }
    }

    private fun sectionLabel(label: String): TextView =
        TextView(this).apply {
            text = label
            textSize = sp(RftvDesignSystem.Size.SECTION_TITLE_SP)
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            setPadding(dp(2), dp(14), 0, dp(2))
        }

    private fun controlTile(title: String, subtitle: String, action: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = RftvDesignSystem.interactiveSurface(this@MainActivity, focused = false, RftvDesignSystem.Radius.CONTROL, isDarkTheme())
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(16), dp(9), dp(16), dp(9))
            setOnClickListener { action() }
            setOnFocusChangeListener { view, focused ->
                view.background = RftvDesignSystem.interactiveSurface(this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme())
                val labels = view as LinearLayout
                for (index in 0 until labels.childCount) {
                    (labels.getChildAt(index) as? TextView)?.setTextColor(
                        if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                        else if (index == 0) RftvDesignSystem.primaryText(isDarkTheme()) else RftvDesignSystem.secondaryText(isDarkTheme())
                    )
                }
                RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
            }
        }
        tile.addView(TextView(this).apply {
            text = title
            textSize = sp(RftvDesignSystem.Size.CONTROL_TITLE_SP)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            maxLines = 1
        })
        tile.addView(TextView(this).apply {
            text = subtitle
            textSize = sp(RftvDesignSystem.Size.CONTROL_SUBTITLE_SP)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            maxLines = 1
        })
        return tile
    }

    private fun homeGlassActionButton(label: String, action: () -> Unit): TextView {
        val colors = RftvDesignSystem.homeWeatherPillColors(isDarkTheme())
        var confirmLongPressConsumed = false
        return TextView(this).apply {
            text = label
            textSize = sp(21f)
            gravity = Gravity.CENTER
            setTextColor(colors.restingText)
            background = RftvDesignSystem.homeActionSurface(
                this@MainActivity, focused = false, dark = isDarkTheme()
            )
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setPadding(0, 0, 0, 0)
            setOnClickListener { action() }
            setOnKeyListener { view, keyCode, event ->
                if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) {
                    return@setOnKeyListener false
                }
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (event.isLongPress || event.repeatCount > 0) {
                            confirmLongPressConsumed = true
                        } else {
                            view.isPressed = true
                        }
                        true
                    }
                    KeyEvent.ACTION_UP -> {
                        val shouldClick = view.isPressed && !confirmLongPressConsumed
                        view.isPressed = false
                        confirmLongPressConsumed = false
                        if (shouldClick) view.performClick()
                        true
                    }
                    else -> {
                        view.isPressed = false
                        confirmLongPressConsumed = false
                        true
                    }
                }
            }
            setOnFocusChangeListener { view, focused ->
                if (!focused) {
                    view.isPressed = false
                    confirmLongPressConsumed = false
                }
                val state = RftvDesignSystem.homeWeatherPillColors(isDarkTheme())
                view.background = RftvDesignSystem.homeActionSurface(
                    this@MainActivity, focused, isDarkTheme()
                )
                (view as TextView).setTextColor(if (focused) state.focusedText else state.restingText)
                RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
            }
        }
    }

    private fun optionSurface(
        focused: Boolean,
        selected: Boolean,
        radiusDp: Int
    ): android.graphics.drawable.Drawable = when {
        focused -> RftvDesignSystem.interactiveSurface(this, true, radiusDp, isDarkTheme())
        selected -> RftvDesignSystem.selectedSurface(this, radiusDp, isDarkTheme())
        else -> RftvDesignSystem.interactiveSurface(this, false, radiusDp, isDarkTheme())
    }

    private fun glassButton(label: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = sp(RftvDesignSystem.Size.BUTTON_TEXT_SP)
            gravity = Gravity.CENTER
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            background = RftvDesignSystem.interactiveSurface(this@MainActivity, focused = false, RftvDesignSystem.Radius.BUTTON, isDarkTheme())
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener { action() }
            setOnFocusChangeListener { view, focused ->
                view.background = RftvDesignSystem.interactiveSurface(this@MainActivity, focused, RftvDesignSystem.Radius.BUTTON, isDarkTheme())
                (view as TextView).setTextColor(
                    if (focused) RftvDesignSystem.focusedText(isDarkTheme()) else RftvDesignSystem.primaryText(isDarkTheme())
                )
                RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
            }
        }
    }

    private fun formatBytes(bytes: Long): String =
        String.format(Locale.getDefault(), "%.1f ГБ", bytes / (1024.0 * 1024.0 * 1024.0))

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                // Some vendor firmware restricts settings entry points.
            }
        }
    }

    private fun launchApp(packageName: String) {
        // Launch intents are resolved during the background inventory pass; never
        // perform another PackageManager lookup on the DPAD/OK click path.
        val intent = installedApps.firstOrNull { it.packageName == packageName }?.launchIntent ?: return
        val launchedFromCatalog = page == "panel" && activePanelTitle == "Каталог приложений"
        if (launchedFromCatalog) catalogLaunchPending = true
        try {
            startActivity(intent)
        } catch (_: Exception) {
            if (launchedFromCatalog) catalogLaunchPending = false
            // The package may have been removed or disabled since the last inventory refresh.
        }
    }

    private fun roundedGlass(color: Int, radius: Int): GradientDrawable =
        RftvDesignSystem.surface(this, color, radius)

    private fun dp(value: Int): Int = RftvDesignSystem.px(this, value)

    private fun sp(value: Float): Float = RftvDesignSystem.sp(this, value)
}
