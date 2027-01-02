package com.rftv.launcher


import android.app.Activity
import android.Manifest
import android.app.ActivityManager
import android.app.AlertDialog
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
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import android.widget.GridLayout
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap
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
import com.rftv.launcher.InstalledAppInventory.App as TvApp

/**
 * RFTV Launcher visual prototype.
 * Target device: Android 9 / API 28 / ARMv7 / low-memory Android TV.
 *
 * Liquid Glass uses a cached, downsampled backdrop snapshot blur on legacy Android.
 * Blur is generated asynchronously when an overlay opens, never on every frame.
 */
class MainActivity : Activity() {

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

    @Volatile private var weatherCitySearchGeneration = 0L
    private val weatherLocationPermissionRequest = 7401
    private var locationListenerReference: android.location.LocationListener? = null
    private lateinit var prefs: SharedPreferences
    private var launcherReportBuild: PackageDecisionReport.LauncherBuild? = null
    private lateinit var root: FrameLayout
    private lateinit var dock: FrameLayout
    private lateinit var dockContent: LinearLayout
    private var dockTooltip: TextView? = null
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var homeWeatherCity: TextView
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
    private var tvManagerManualFilter = "Все"
    private val tvManagerReconnect = TvManagerReconnectPolicy()
    @Volatile private var tvManagerInventoryGeneration: Int = 0
    private var tvManagerAdbInFlight = false

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var activityDestroyed = false
    private val pendingBlurBitmaps = ConcurrentHashMap<Bitmap, Boolean>()
    // Same one-worker serial executor, now with removable queued FutureTasks.
    private val wallpaperExecutor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue())
    private val homeWallpaperTasks = LatestTaskSlot(wallpaperExecutor)
    private val localWallpaperImportExecutor = Executors.newSingleThreadExecutor()
    private val localWallpaperStore by lazy { LocalWallpaperSelection.store(this) }
    internal var localWallpaperStoreOverrideForTest: LocalWallpaperStore? = null
    internal var localWallpaperPickerOverrideForTest: ((Intent) -> Unit)? = null
    private var localWallpaperImportBusy = false
    private var localWallpaperPickerPending = false
    internal var appearanceExportPickerOverrideForTest: ((Intent) -> Unit)? = null
    internal var appearanceExportWriterOverrideForTest: ((android.net.Uri, ByteArray) -> Unit)? = null
    private var appearanceExportPending: ByteArray? = null
    private var appearanceExportBusy = false
    private var appearanceExportGeneration = 0L
    internal var appearanceImportPickerOverrideForTest: ((Intent) -> Unit)? = null
    internal var appearanceImportReaderOverrideForTest: ((android.net.Uri) -> java.io.InputStream?)? = null
    internal var appearanceImportDialogForTest: AlertDialog? = null
        private set
    private var appearanceImportPending = false
    private var appearanceImportBusy = false
    internal val appearanceImportIdleForTest: Boolean
        get() = !appearanceImportPending && !appearanceImportBusy
    private var appearanceImportGeneration = 0L
    private var appearanceImportOrigin: View? = null
    private data class AppearanceImportPlan(
        val value: AppearanceBackupCodec.Appearance,
        val dock: List<String>,
        val inputSupported: Boolean,
        val inputEnabled: Boolean,
        val inputPosition: Int
    )
    private var localWallpaperLoadingKey: String? = null
    private var localWallpaperGeneration = 0L
    private fun localWallpaperRevision(): String? = LocalWallpaperSelection.revision(prefs)
    private fun localWallpaperSelectionKey(): String? = localWallpaperRevision()?.let { "local:$it" }
    private fun currentLocalWallpaperStore() = localWallpaperStoreOverrideForTest ?: localWallpaperStore
    private val thumbnailTaskLock = Any()
    private val thumbnailTasks = WeakHashMap<ImageView, LatestTaskSlot>()
    @Volatile private var thumbnailGeneration = 0
    @Volatile internal var beforeWallpaperThumbnailReadForTest: (() -> Unit)? = null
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
    private val installedAppInventory by lazy(LazyThreadSafetyMode.NONE) {
        val appContext = applicationContext
        InstalledAppInventory(appContext.packageManager, appContext.packageName)
    }
    @Volatile internal var appInventoryReadOverrideForTest: (() -> List<TvApp>)? = null
    private val appCatalogLoadTasks by lazy(LazyThreadSafetyMode.NONE) {
        LatestRequestTask<List<TvApp>>(appIconExecutor, Executor { command ->
            handler.post(command)
            Unit
        })
    }
    private val appCatalogRefreshState = AppCatalogRefreshState()
    private val appIconArtworkStore by lazy(LazyThreadSafetyMode.NONE) {
        val activity = WeakReference(this)
        AppIconArtworkStore(appIconExecutor, handler, applicationContext.packageManager,
            ownerAlive = { activity.get()?.activityDestroyed == false },
            findFallback = { tag ->
                val owner = activity.get()
                if (owner != null && owner::root.isInitialized) owner.root.findViewWithTag<ImageView>(tag)
                else null
            })
    }
    internal var beforeAppIconDecodeForTest: ((String, Int) -> Unit)?
        get() = appIconArtworkStore.beforeDecodeForTest
        set(value) { appIconArtworkStore.beforeDecodeForTest = value }

    private var glassBackdropBitmap: Bitmap? = null
    private var overlayBlurBitmap: Bitmap? = null
    private var overlayBlurGeneration = 0
    private var catalogFocusedPackage: String? = null
    private data class CatalogArtwork(val grid: ViewGroup, val requests: List<Pair<String, ImageView>>, val sizeDp: Int)
    private var currentCatalogArtwork: CatalogArtwork? = null
    private var currentDockArtwork: CatalogArtwork? = null
    private var currentHiddenArtwork: CatalogArtwork? = null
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
    // Explicit city lookup and preference save must not wait behind an old
    // forecast. This serial worker is created only when the viewer uses it.
    private val weatherLocationExecutor = Executors.newSingleThreadExecutor()
    // OTA may wait for a slow mirror or download. Keep its serial sequence separate
    // from city/forecast requests; both executors create a worker only when used.
    private lateinit var otaUpdateCoordinator: OtaUpdateCoordinator
    internal var beforeOtaReleaseLookupForTest: (() -> Unit)?
        get() = otaUpdateCoordinator.beforeOtaReleaseLookupForTest
        set(value) { otaUpdateCoordinator.beforeOtaReleaseLookupForTest = value }
    private val tvManagerExecutor = Executors.newSingleThreadExecutor()
    private val tvManagerAdbExecutor = Executors.newSingleThreadExecutor()
    // OEM TV-input Binder calls may be very slow even after the viewer presses
    // Back. Keep them away from RAM reporting and TV-manager operations.
    private val inputSourceExecutor = ThreadPoolExecutor(
        1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()
    ).apply { allowCoreThreadTimeOut(true) }
    private val inputSourceTasks = LatestRequestTask<List<TvInputSourceCandidate>>(
        inputSourceExecutor, Executor { command -> handler.post(command); Unit }
    )
    private var ramCleanupInFlight = false
    @Volatile private var ramDisplayGeneration = 0
    private var lastRamDisplayMeasurement = RamCleanupPolicy.Memory(0L, 0L)
    internal var ramCleanupOperation: () -> RamCleanupPolicy.Outcome = {
        if (!verifiedAdbAccessReady()) RamCleanupPolicy.Outcome.NO_ACCESS
        else if (localAdbShellBridge.clearCachedProcesses()) RamCleanupPolicy.Outcome.COMPLETED
        else RamCleanupPolicy.Outcome.FAILED
    }
    internal var ramMemoryReader: () -> RamCleanupPolicy.Memory = { readRamMemory() }
    internal var ramShouldReconnect: () -> Boolean = {
        !verifiedAdbAccessReady() && !tvManagerAdbInFlight &&
            prefs.getBoolean("tv_manager_adb_previously_authorized", false) &&
            localAdbShellBridge.hasPersistentIdentity()
    }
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
            invalidateManualDisplay()
            val changedPackage = intent?.data?.schemeSpecificPart
            val refresh = PackageChangePolicy.shouldRefresh(
                intent?.action, changedPackage, packageName,
                intent?.getBooleanExtra(Intent.EXTRA_REPLACING, false) == true
            )
            changedPackage?.let { invalidateAppArtwork(it, refresh) }
            if (!refresh) return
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
    private var homeFocusInputGeneration = 0L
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
        val returnPanelTitle: String? = null,
        val returnTarget: View? = null,
        var confirmDownTime: Long? = null,
        var confirmTarget: View? = null
    )
    private var dockActionsModal: DockActionsModal? = null
    internal val activeDockActionsOverlay: View?
        get() = dockActionsModal?.overlay
    @Volatile private var inputSourceGeneration = 0
    private var inputSourceOverlay: View? = null
    private var inputSourceLoadingTask: Runnable? = null
    private var inputSourceLoadingDialog: AlertDialog? = null
    @Volatile internal var inputSourceReader: () -> List<TvInputSourceCandidate> = ::readTvInputCandidates
    @Volatile internal var inputSourceDialogShownForTest: ((AlertDialog) -> Unit)? = null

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
    // A cached preview uses the same selection key but must not suppress a full decode.
    internal var homeWallpaperFullSelectionKey: String? = null
        private set
    @Volatile internal var beforeHomeWallpaperRequestForTest: (() -> Unit)? = null
    private var dockReorderPackage: String? = null
    private var dockReorderOriginalOrder: List<String> = emptyList()
    private var dockReorderOriginalInputPosition = Int.MAX_VALUE
    private var dockReorderHint: TextView? = null
    private var screensaverTimeoutMinutes = 15
    private var screensaverMode = ScreensaverDisplayPolicy.DEFAULT_MODE
    private var screensaverBrightnessPercent = ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV
    private var screensaverModeStatusView: TextView? = null
    private var appDetailsPendingRefresh = false
    private var appDetailsReturnFocusPackage: String? = null
    @Volatile private var appListGeneration = 0
    private val idleScreensaverTask = object : Runnable {
        override fun run() {
            if (page == "home" && screensaverTimeoutMinutes > 0 &&
                ScreensaverDisplayPolicy.shouldLaunchManualActivity(screensaverMode, isRftvDreamSelected()) &&
                root.findViewWithTag<View>("rftv-control-center") == null
            ) showScreensaver()
        }
    }
    private val favoritePackages = mutableListOf<String>()
    private val dockInputTag = "rftv-dock-input"
    private val dockAddTag = "rftv-dock-add"
    private val dockInputPreference = "dock_input_shortcut_enabled"
    private val dockInputPositionPreference = "dock_input_shortcut_position"
    // The source tile is never a package ID. MAX_VALUE preserves the old default at the end.
    private var dockInputPosition = Int.MAX_VALUE
    private val dockAddTitle = "Добавить ярлыки"
    private var dockAddInventoryFailed = false
    private fun dockInputEnabled() = prefs.getBoolean(dockInputPreference, true)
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
            if (page == "home" && localWallpaperSelectionKey() == null) {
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
            if (page != "home" || !::clockText.isInitialized || activityDestroyed || isFinishing) return
            val now = Date()
            val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val date = SimpleDateFormat("EEEE\nd MMMM", Locale.getDefault())
                .format(now).replaceFirstChar { it.uppercase() }
            if (clockText.text.toString() != clock) clockText.text = clock
            if (dateText.text.toString() != date) dateText.text = date
            refreshHomeThemeForClock()
            if (page == "home" && !activityDestroyed && !isFinishing)
                handler.postDelayed(this, MinuteClockPolicy.nextDelay(System.currentTimeMillis()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("rftv_preferences", MODE_PRIVATE)
        val freshPreferences = prefs.all.isEmpty()
        otaUpdateCoordinator = OtaUpdateCoordinator(this, prefs, handler,
            isAlive = { !activityDestroyed },
            isAboutVisible = { page == "panel" && settingsNavigationActive && settingsHubVisible &&
                SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.ABOUT },
            isSettingsVisible = { page == "panel" && settingsNavigationActive && settingsHubVisible },
            refreshSettings = ::refreshSettingsDetail)
        val installInfo = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        launcherReportBuild = PackageDecisionReport.buildIdentity(installInfo)
        val showSetup = FirstRunSetupPolicy.shouldShow(prefs.getString(FirstRunSetupPolicy.KEY, null),
            prefs.all.isNotEmpty(), installInfo?.firstInstallTime ?: 0L, installInfo?.lastUpdateTime ?: -1L)
        if (!prefs.contains(FirstRunSetupPolicy.KEY)) {
            prefs.edit().putString(FirstRunSetupPolicy.KEY,
                if (showSetup) FirstRunSetupPolicy.PENDING else FirstRunSetupPolicy.DONE).apply()
        }
        themeMode = prefs.getInt("theme_mode", 2)
        wallpaperLight = prefs.getInt("wallpaper_light", 0)
        wallpaperDark = prefs.getInt("wallpaper_dark", 0)
        lightCarousel = prefs.getBoolean("wallpaper_light_carousel", false)
        darkCarousel = prefs.getBoolean("wallpaper_dark_carousel", false)
        lightCarouselEnabledWallpapers = WallpaperCarouselPolicy.initialEnabledIndices(
            prefs.getStringSet("wallpaper_light_carousel_items", null), lightCarousel, wallpaperLight,
            lightWallpapers.size, freshInstall = freshPreferences
        ).toMutableSet()
        darkCarouselEnabledWallpapers = WallpaperCarouselPolicy.initialEnabledIndices(
            prefs.getStringSet("wallpaper_dark_carousel_items", null), darkCarousel, wallpaperDark,
            darkWallpapers.size, freshInstall = freshPreferences
        ).toMutableSet()
        lightCarousel = lightCarouselEnabledWallpapers.size > 1
        darkCarousel = darkCarouselEnabledWallpapers.size > 1
        if (freshPreferences) {
            // Persist first-run defaults immediately. A restart is not a new
            // installation, and an existing static or custom choice stays intact.
            prefs.edit()
                .putStringSet("wallpaper_light_carousel_items", lightCarouselEnabledWallpapers.map(Int::toString).toSet())
                .putStringSet("wallpaper_dark_carousel_items", darkCarouselEnabledWallpapers.map(Int::toString).toSet())
                .putBoolean("wallpaper_light_carousel", lightCarousel)
                .putBoolean("wallpaper_dark_carousel", darkCarousel)
                .apply()
        }
        carouselIntervalMinutes = prefs.getInt("wallpaper_interval", 5).let { saved ->
            WallpaperCarouselPolicy.INTERVAL_OPTIONS_MINUTES.minByOrNull { kotlin.math.abs(it - saved) } ?: 5
        }
        // Legacy per-Dock dimensions remain stored for backward compatibility but are
        // no longer read: Dock geometry is adaptive and follows the shared widget height.
        val storedScale = prefs.getInt("launcher_scale_percent", 100)
        launcherScalePercent = RftvDesignSystem.normalizeLauncherScalePercent(storedScale)
        if (storedScale != launcherScalePercent) {
            prefs.edit().putInt("launcher_scale_percent", launcherScalePercent).apply()
        }
        RftvDesignSystem.setLauncherScalePercent(launcherScalePercent)
        screensaverTimeoutMinutes = prefs.getInt("screensaver_timeout_minutes", 15).coerceIn(0, 60)
        screensaverMode = ScreensaverDisplayPolicy.normalizeMode(
            prefs.getString("screensaver_mode", ScreensaverDisplayPolicy.DEFAULT_MODE)
        )
        screensaverBrightnessPercent = prefs.getInt(
            "screensaver_brightness_percent", ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV
        ).let { saved -> ScreensaverDisplayPolicy.BRIGHTNESS_OPTIONS.minByOrNull { kotlin.math.abs(it - saved) } ?: -1 }
        favoritePackages.addAll(prefs.getString("favorite_packages_order", "").orEmpty().split("|").filter { it.isNotBlank() })
        dockInputPosition = prefs.getInt(dockInputPositionPreference, Int.MAX_VALUE).coerceAtLeast(0)
        hiddenPackages.addAll(prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet())

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        loadInstalledApps()
        if (showSetup) showFirstRunSetup() else showHome()
        registerPackageChangeReceiver()
    }

    internal fun invalidateAppArtwork(packageId: String, requiresRefresh: Boolean = true) {
        appIconArtworkStore.invalidate(packageId)
        if (requiresRefresh) appCatalogRefreshState.noteArtworkChange(packageId)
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
            val inputGeneration = homeFocusInputGeneration
            loadInstalledApps(forceDockRebuild = true) {
                val returnPackage = appDetailsReturnFocusPackage
                appDetailsReturnFocusPackage = null
                if (page == "home" && ::dockContent.isInitialized && homeFocusInputGeneration == inputGeneration) {
                    postDockFocus {
                        val target = returnPackage?.let { dockContent.findViewWithTag<View>(it) }
                        if (target?.requestFocus() != true) focusFirstApp()
                    }
                }
            }
        }
        refreshTvManagerAfterResume()
        screensaverModeStatusView?.text = currentScreensaverSummary()
        if (activePanelTitle == FirstRunSetupPolicy.TITLE) refreshFirstRunSummary()
        if (returningFromHomeSettings) {
            returningFromHomeSettings = false
            if (returningFromStockSettings) {
                returningFromStockSettings = false
                val stock = HomeCompatibility.resolvedStockHome(this)
                if (stock != null) {
                    homeAssignmentController.reconcileStockReturn(stock.component)
                    Toast.makeText(this, "Штатный главный экран выбран. Проверь кнопку Home.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Перехват выключен. Выбор штатного экрана пока не подтверждён.", Toast.LENGTH_LONG).show()
                }
            }
            if (page == "panel" && settingsNavigationActive && settingsHubVisible &&
                SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.ABOUT) {
                refreshSettingsDetail()
            }
        }
        if (page == "home") {
            startClock()
            resetIdleScreensaverTimer()
            handler.removeCallbacks(homeWeatherTask)
            handler.postDelayed(homeWeatherTask, 15 * 60_000L)
        }
        otaUpdateCoordinator.resumePendingInstall()
    }

    override fun onPause() {
        rememberTvManagerBeforePause()
        super.onPause()
        weatherCitySearchGeneration++
        cancelInputSourceRequest()
        invalidateManualDisplay()
        cancelDockPress()
        dismissDockActionsOverlay(restoreFocus = true)
        handler.removeCallbacks(clockTask)
        handler.removeCallbacks(carouselTask)
        handler.removeCallbacks(idleScreensaverTask)
        handler.removeCallbacks(homeWeatherTask)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            // Drop cached references only: attached icons may still use these bitmaps.
            appIconArtworkStore.evictCache()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        appIconArtworkStore.evictCache()
    }

    override fun onDestroy() {
        activityDestroyed = true
        appearanceExportPending = null
        appearanceExportGeneration++
        appearanceImportPending = false
        appearanceImportGeneration++
        appearanceImportOrigin = null
        appearanceImportDialogForTest?.setOnDismissListener(null)
        appearanceImportDialogForTest?.dismiss()
        appearanceImportDialogForTest = null
        tvManagerResumeRefresh = null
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
        localWallpaperImportExecutor.shutdownNow()
        synchronized(pendingWallpaperDeliveryLock) {
            pendingWallpaperBitmaps.drain().forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
        }
        appCatalogLoadTasks.close()
        appCatalogRefreshState.discardCompletion()
        appIconArtworkStore.close()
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
        if (::otaUpdateCoordinator.isInitialized) otaUpdateCoordinator.close()
        networkExecutor.shutdownNow()
        weatherLocationExecutor.shutdownNow()
        inputSourceTasks.close()
        inputSourceExecutor.shutdownNow()
        tvManagerExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (!appCatalogLoaded) userInteractedBeforeAppCatalogLoad = true
        homeFocusInputGeneration++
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
        if (inputSourceOverlay != null) {
            cancelInputSourceRequest()
            return
        }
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
        val returningFromCatalog = page == "panel" && activePanelTitle == "Каталог приложений"
        if (returningFromCatalog) {
            returnFocusToCatalogButton = true
        }
        showHome(reuseCatalogWallpaper = returningFromCatalog)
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
        // A held Back key must pop one screen, not repeat across the newly
        // restored parent. Consume its release as well as subsequent repeats.
        if (event.keyCode == KeyEvent.KEYCODE_BACK &&
            (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0)) return true
        // A missing root focus is not a dead remote. Recover without activating an invisible tile.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            (isDockConfirmKey || event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) &&
            restoreMissingHomeFocus()) {
            onUserInteraction()
            if (isDockConfirmKey) dockConfirmGesture.begin(event.keyCode, event.downTime)
            return true
        }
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

    private fun appActionPressTargetIsCurrent(target: View): Boolean {
        if (activityDestroyed || dockReorderPackage != null || dockActionsModal != null || !hasWindowFocus() ||
            !target.isAttachedToWindow || target !== currentFocus || !target.isLongClickable || !target.isEnabled) return false
        return when {
            page == "home" -> ::dockContent.isInitialized && isDescendantOf(target, dockContent)
            page == "panel" && activePanelTitle in setOf("Каталог приложений", "Все приложения") ->
                ::root.isInitialized && isDescendantOf(target, root) && installedApps.any { it.packageName == target.tag }
            else -> false
        }
    }

    private fun dockPressTargetIsCurrent(press: DockPress): Boolean = appActionPressTargetIsCurrent(press.target)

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
        if (!appActionPressTargetIsCurrent(target)) return false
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
            if (::root.isInitialized) {
                val expectedRoot = root
                expectedRoot.post {
                    if (root === expectedRoot && hasWindowFocus()) {
                        restorePendingDockDialogFocus()
                        restoreMissingHomeFocus()
                    }
                }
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
            val isCatalogJump = target.tag == "rftv-catalog-jump"
            if (isCatalogJump) target.nextFocusDownId = focused.id
            if ((target.parent === focused.parent || isCatalogJump) && target.requestFocus()) {
                target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
            }
            return
        }
        if (page == "panel" && activePanelTitle == "Каталог приложений" &&
            focused != null && focused.tag == "rftv-catalog-jump") {
            if (direction == View.FOCUS_DOWN) {
                val target = container.findViewById<View>(focused.nextFocusDownId)
                if (target != null && target.parent is GridLayout && target.requestFocus()) {
                    target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
                }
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
        // A horizontal wallpaper carousel is a single row. Geometry-based search
        // can jump to the other theme when its independently scrolled row is closer.
        val wallpaperRow = (focused.parent as? LinearLayout)?.takeIf {
            it.parent is HorizontalScrollView && (focused.tag as? String)?.startsWith("wallpaper-select-") == true
        }
        val wallpaperNeighbor = if (wallpaperRow != null &&
            (direction == SettingsFocusDirection.LEFT || direction == SettingsFocusDirection.RIGHT)) {
            val next = wallpaperRow.indexOfChild(focused) + if (direction == SettingsFocusDirection.LEFT) -1 else 1
            if (next !in 0 until wallpaperRow.childCount) {
                if (direction == SettingsFocusDirection.LEFT) settingsNavViews.getOrNull(settingsSelectedIndex)?.requestFocus()
                return true
            }
            wallpaperRow.getChildAt(next)
        } else null
        val policyTarget = wallpaperNeighbor ?: if (currentIndex >= 0) {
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

    internal fun loadInstalledApps(forceDockRebuild: Boolean = false, onLoaded: (() -> Unit)? = null) {
        if (activityDestroyed) return
        val requestedArtworkRevision = appCatalogRefreshState.beginRequest(forceDockRebuild, onLoaded)

        // Keep PackageManager and app resource reads independent of this Activity.
        val inventory = installedAppInventory
        val activityReference = WeakReference(this)
        appCatalogLoadTasks.submit(
            load = appInventoryReadOverrideForTest ?: inventory::loadLaunchableApps,
            onResult = { loadedApps ->
                activityReference.get()?.applyInstalledAppsResult(loadedApps, requestedArtworkRevision)
            },
            onFailure = { error ->
                activityReference.get()?.onInstalledAppsLoadFailure(error)
            }
        )
    }

    private fun applyInstalledAppsResult(loadedApps: List<TvApp>, requestedArtworkRevision: Long) {
        if (activityDestroyed) return
        val alreadyLoaded = appCatalogLoaded
        val acceptedRefresh = appCatalogRefreshState.beginAcceptedResult(requestedArtworkRevision)
        val forcedRebuild = acceptedRefresh.forceDockRebuild
        val invalidatedArtwork = acceptedRefresh.invalidatedArtwork

        // Capture the current focus at delivery time, not request time: the user may
        // navigate while PackageManager is reading the inventory.
        val previousApps = installedApps.toList()
        val previousById = previousApps.associateBy { it.packageName }
        val previousAvailable = previousById.keys
        val previousFavoriteOrder = favoritePackages.toList()
        val previousDockOrder = favoritePackages.filter {
            it !in hiddenPackages && it in previousAvailable
        }
        val previousFullBindings = previousApps.filter { it.packageName !in hiddenPackages }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }.map { it.packageName to it.label }
        val previousCatalogBindings = ordinaryCatalogApps(previousApps).map { it.packageName to it.label }
        val previousCatalogOrder = previousCatalogBindings.map { it.first }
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
        ) && ::dockContent.isInitialized && canRestoreDockFocus(dockContent)
        val focusWasInDock = wasHome && focusedView != null &&
            ::dockContent.isInitialized && isDescendantOf(focusedView, dockContent)
        val dockAddWasVisible = page == "panel" && activePanelTitle == dockAddTitle
        val catalogWasVisible = page == "panel" && activePanelTitle == "Каталог приложений"
        val installedAppsWereVisible = page == "panel" && activePanelTitle == "Все приложения"
        val hiddenAppsWereVisible = page == "panel" && activePanelTitle == "Скрытые приложения"
        val previousHiddenBindings = if (hiddenAppsWereVisible) previousApps.filter { it.packageName in hiddenPackages }
            .map { it.packageName to it.label } else emptyList()
        val previousCatalogFocus = catalogFocusedPackage ?: focusedPackage

        installedApps.clear()
        installedApps.addAll(loadedApps)
        appCatalogLoaded = true
        dockAddInventoryFailed = false
        val reconciliation = AppCatalogRefreshState.reconcileLists(
            installedApps.map { it.packageName }, previousFavoriteOrder, hiddenPackages,
            dockInputPosition, prefs.getBoolean("favorites_initialized", false),
            installedApps.filter { it.ordinaryCatalogVisible &&
                (it.packageName != "ru.mts.mtstv" || it.launchIntent.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)) }
                .map { it.packageName }
        )
        favoritePackages.clear()
        favoritePackages.addAll(reconciliation.favorites)
        hiddenPackages.clear()
        hiddenPackages.addAll(reconciliation.hidden)
        dockInputPosition = reconciliation.inputPosition
        // A zero-row OEM inventory may be transient. Never mark the starter
        // dock initialized until a nonempty inventory arrives (or user edits it).
        if (loadedApps.isNotEmpty()) persistAppLists()
        val availableById = installedApps.associateBy { it.packageName }
        val previousDockBindings = previousDockOrder.mapNotNull { previousById[it]?.let { app -> app.packageName to app.label } }
        val nextDockBindings = favoritePackages.mapNotNull { availableById[it]?.let { app -> app.packageName to app.label } }
        val needsDockRebuild = AppCatalogPolicy.shouldRebindDock(alreadyLoaded, forcedRebuild,
            previousDockBindings, nextDockBindings, emptySet())
        appCatalogRefreshState.markArtworkApplied(requestedArtworkRevision)

        if (wasHome && ::dockContent.isInitialized && needsDockRebuild) {
            buildDockContent()
            if (shouldFocusInitialDock) {
                // The temporary All Apps-only row may already hold programmatic default
                // focus. That is not user navigation: once the first inventory arrives,
                // move to the first favorite. onUserInteraction() disables this path as
                // soon as the user actually operates the Home screen during loading.
                postDockFocus { focusFirstApp() }
            } else if (focusWasInDock) {
                // Preserve an intentional Dock selection across asynchronous catalog
                // refreshes, including a user-selected All Apps tile.
                postDockFocus {
                    val availableDockOrder = favoritePackages.filter { it !in hiddenPackages }
                    val targetTag = if (focusedPackage in setOf(CatalogReturnPolicy.ALL_APPS_DOCK_TAG, dockInputTag, dockAddTag)) {
                        focusedPackage
                    } else {
                        AppCatalogPolicy.resolveFocusPackage(
                            focusedPackage, previousDockOrder, availableDockOrder
                        )
                    }
                    val target = targetTag?.let { dockContent.findViewWithTag<View>(it) }
                    if (target?.requestFocus() != true) focusFirstApp()
                }
            } else {
                dockContent.post { restoreMissingHomeFocus() }
            }
        } else if (wasHome && ::dockContent.isInitialized) {
            currentDockArtwork?.takeIf { it.grid.isAttachedToWindow }?.let { artwork ->
                // A package broadcast can invalidate artwork without changing the
                // visible Dock. Refresh only those images; never detach live focus.
                val changedIcons = artwork.requests.filter { (id, _) -> id in invalidatedArtwork }
                if (changedIcons.isNotEmpty()) loadVisibleCatalogIcons(artwork.grid, changedIcons, artwork.sizeDp)
            }
        } else if (dockAddWasVisible) {
            if (!alreadyLoaded || forcedRebuild || previousFullBindings != installedApps
                    .filter { it.packageName !in hiddenPackages }.sortedBy { it.label.lowercase(Locale.getDefault()) }
                    .map { it.packageName to it.label }) showAddDockShortcuts(focusedPackage)
        } else if (catalogWasVisible) {
            val nextCatalogBindings = ordinaryCatalogApps(installedApps).map { it.packageName to it.label }
            val artwork = currentCatalogArtwork
            val needsCatalogRebind = AppCatalogPolicy.shouldRebindDock(alreadyLoaded, forcedRebuild,
                previousCatalogBindings, nextCatalogBindings, emptySet())
            if (needsCatalogRebind || (nextCatalogBindings.isNotEmpty() && artwork?.grid?.isAttachedToWindow != true)) {
                catalogFocusedPackage = AppCatalogPolicy.resolveFocusPackage(
                    previousCatalogFocus, previousCatalogOrder, nextCatalogBindings.map { it.first }
                )
                showAppCatalog()
            } else if (artwork != null) {
                val changedIcons = artwork.requests.filter { (id, _) -> id in invalidatedArtwork }
                // Artwork-only changes must not detach the actively navigated
                // catalog grid. Reuse its lazy visible-image loading.
                if (changedIcons.isNotEmpty()) loadVisibleCatalogIcons(artwork.grid, changedIcons, artwork.sizeDp)
            }
        } else if (installedAppsWereVisible) {
            val nextTableBindings = installedApps.filter { it.packageName !in hiddenPackages }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }.map { it.packageName to it.label }
            // APK updates can change date/size even when the visible label is
            // identical; those broadcasts and explicit Details returns still
            // re-read metadata. An unchanged scan must keep the live table.
            if (AppCatalogPolicy.shouldRebindDock(alreadyLoaded, forcedRebuild,
                    previousFullBindings, nextTableBindings, invalidatedArtwork)) {
                showInstalledAppsTable(focusedPackage)
            }
        } else if (hiddenAppsWereVisible) {
            val nextHiddenBindings = installedApps.filter { it.packageName in hiddenPackages }
                .map { it.packageName to it.label }
            val artwork = currentHiddenArtwork
            if (AppCatalogPolicy.shouldRebindDock(alreadyLoaded, forcedRebuild,
                    previousHiddenBindings, nextHiddenBindings, emptySet()) ||
                    (nextHiddenBindings.isNotEmpty() && artwork?.grid?.isAttachedToWindow != true)) {
                showHiddenAppsPage(focusedPackage)
            } else if (artwork != null) {
                val changedIcons = artwork.requests.filter { (id, _) -> id in invalidatedArtwork }
                if (changedIcons.isNotEmpty()) loadVisibleCatalogIcons(artwork.grid, changedIcons, artwork.sizeDp)
            }
        }

        appCatalogRefreshState.takeCompletion()?.invoke()
    }

    private fun onInstalledAppsLoadFailure(error: Exception) {
        appCatalogRefreshState.discardPendingRequest()
        if (!activityDestroyed) {
            android.util.Log.w("RFTVApps", "Installed app inventory refresh failed; retaining previous catalog", error)
            dockAddInventoryFailed = true
            if (!appCatalogLoaded) {
                appCatalogLoaded = true
                if (AppCatalogPolicy.shouldFocusInitialDock(
                        wasHome = page == "home",
                        previousInventoryEmpty = true,
                        userInteractedBeforeLoad = userInteractedBeforeAppCatalogLoad
                    ) && ::dockContent.isInitialized
                ) {
                    postDockFocus { focusFirstApp() }
                }
            }
            if (page == "panel" && activePanelTitle == dockAddTitle) showAddDockShortcuts()
        }
    }

    // A background app scan must never redirect an OK gesture from a top action,
    // Control Center, or an already selected modal to a newly rebuilt Dock tile.
    private fun canRestoreDockFocus(expectedDock: View): Boolean {
        if (activityDestroyed || isFinishing || page != "home" ||
            !::dockContent.isInitialized || dockContent !== expectedDock ||
            root.findViewWithTag<View>("rftv-control-center") != null || dockActionsModal != null) return false
        val focused = currentFocus
        return focused == null || focused === root || isDescendantOf(focused, expectedDock)
    }

    private fun postDockFocus(action: () -> Unit) {
        val expectedDock = dockContent
        val expectedRoot = root
        val inputGeneration = homeFocusInputGeneration
        expectedDock.post {
            if (root === expectedRoot && homeFocusInputGeneration == inputGeneration &&
                canRestoreDockFocus(expectedDock)) action()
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
            homeWallpaperFullSelectionKey = null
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
        if (::homeWeatherCity.isInitialized) homeWeatherCity.setTextColor(weatherTextColor)
        if (::homeWeatherText.isInitialized) homeWeatherText.setTextColor(weatherTextColor)
        root.findViewWithTag<RftvWeatherIconView>("rftv-home-weather-icon")?.setTint(weatherTextColor)
        root.findViewWithTag<RftvControlIconView>("rftv-control-center-trigger")?.let { button ->
            button.background = RftvDesignSystem.homeActionSurface(this, focused = button.isFocused, dark = dark)
            button.setTint(if (button.isFocused) colors.focusedText else colors.restingText)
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
        val localKey = localWallpaperSelectionKey()
        if (localKey != null) {
            applyLocalWallpaper(localKey)
            return
        }
        localWallpaperLoadingKey = null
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
            homeWallpaperFullSelectionKey = null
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

    private fun applyLocalWallpaper(key: String) {
        val target = wallpaperView
        if (wallpaperBitmapSelectionKey == key && target.drawable != null) {
            if (requestedWallpaperKey != key) homeWallpaperTasks.cancel()
            requestedWallpaperKey = key
            target.tag = key
            lastAppliedWallpaperKey = key
            setActiveGlassBackdropKey(key)
            target.visibility = View.VISIBLE
            (target.drawable as? BitmapDrawable)?.bitmap?.let(::refreshDockGlassBackdrop)
            refreshGlassBackdrop()
            return
        }
        if (requestedWallpaperKey == key && localWallpaperLoadingKey == key) return
        homeWallpaperTasks.cancel()
        val generation = ++localWallpaperGeneration
        requestedWallpaperKey = key
        localWallpaperLoadingKey = key
        target.tag = key
        target.visibility = View.VISIBLE
        invalidateDockGlassBackdrop()
        wallpaperBitmapSelectionKey = null
        homeWallpaperFullSelectionKey = null
        setActiveGlassBackdropKey(key)
        val store = currentLocalWallpaperStore()
        homeWallpaperTasks.submit(onDiscardBeforeStart = {}) {
            val bitmap = try { store.decode() } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
            if (Thread.currentThread().isInterrupted) {
                bitmap?.recycle()
                return@submit
            }
            postWallpaperBitmaps(listOfNotNull(bitmap)) {
                if (generation != localWallpaperGeneration || target !== wallpaperView ||
                    target.tag != key || requestedWallpaperKey != key || localWallpaperSelectionKey() != key) {
                    bitmap?.recycle()
                    return@postWallpaperBitmaps
                }
                localWallpaperLoadingKey = null
                if (bitmap == null) {
                    LocalWallpaperSelection.clear(prefs)
                    Toast.makeText(this, "Собственные обои недоступны. Включены обои RFTV.", Toast.LENGTH_SHORT).show()
                    applyWallpaper()
                    refreshLocalWallpaperSettings("local-wallpaper-import")
                    return@postWallpaperBitmaps
                }
                target.setImageBitmap(bitmap)
                target.contentDescription = "Собственные обои"
                wallpaperBitmapSelectionKey = key
                homeWallpaperFullSelectionKey = key
                lastAppliedWallpaperKey = key
                setActiveGlassBackdropKey(key)
                if (page == "home") refreshDockGlassBackdrop(bitmap)
                refreshGlassBackdrop()
                if (controlCenterWallpaperRefreshPending) {
                    val open = page == "home" && root.findViewWithTag<View>("rftv-control-center") != null
                    controlCenterWallpaperRefreshPending = false
                    if (open) handler.post {
                        if (!activityDestroyed && page == "home" &&
                            root.findViewWithTag<View>("rftv-control-center") != null) showControlCenter()
                    } else controlCenterFocusRestoreTag = null
                }
            }
        }
    }

    private fun refreshLocalWallpaperSettings(focusTag: String) {
        if (settingsHubVisible && settingsNavigationActive &&
            SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.APPEARANCE) {
            settingsReturnFocusTag = focusTag
            refreshSettingsDetail()
        }
    }

    private fun chooseLocalWallpaper() {
        if (localWallpaperImportBusy || localWallpaperPickerPending) return
        for (action in listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT)) {
            try {
                val intent = Intent(action).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val pickerOverride = localWallpaperPickerOverrideForTest
                if (pickerOverride != null) pickerOverride(intent) else startActivityForResult(intent, 7403)
                localWallpaperPickerPending = true
                return
            } catch (_: Exception) { /* Some TVs have no system file picker. */ }
        }
        Toast.makeText(this, "На этом телевизоре нет приложения для выбора фотографий. Обои RFTV остаются доступны.", Toast.LENGTH_LONG).show()
    }

    private fun exportAppearanceBackup() {
        if (appearanceExportPending != null || appearanceExportBusy || appearanceImportPending ||
            appearanceImportBusy || activityDestroyed || isFinishing) return
        val payload = runCatching {
            AppearanceBackupTransfer.encode(AppearanceBackupCodec.Appearance(
                themeMode, launcherScalePercent, wallpaperLight, wallpaperDark,
                lightCarouselEnabledWallpapers.toSet(), darkCarouselEnabledWallpapers.toSet(),
                carouselIntervalMinutes, favoritePackages.distinct(),
                prefs.getBoolean(dockInputPreference, true), dockInputPosition
            ))
        }.getOrElse {
            Toast.makeText(this, "Не удалось подготовить копию. Оформление не изменено.", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            type = "application/octet-stream"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            putExtra(Intent.EXTRA_TITLE, "rftv-appearance.backup")
        }
        appearanceExportGeneration++
        appearanceExportPending = payload
        try {
            val picker = appearanceExportPickerOverrideForTest
            if (picker != null) picker(intent) else startActivityForResult(intent, 7404)
        } catch (_: Exception) {
            appearanceExportPending = null
            Toast.makeText(this, "На этом ТВ нет доступного выбора файла. Оформление не изменено.", Toast.LENGTH_LONG).show()
            restoreAppearanceExportFocus()
        }
    }

    private fun restoreAppearanceExportFocus() {
        if (!activityDestroyed && settingsHubVisible && settingsNavigationActive &&
            SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.APPEARANCE) {
            root.findViewWithTag<View>("appearance-export")?.requestFocus()
        }
    }

    internal fun handleAppearanceExportResult(resultCode: Int, data: Intent?) {
        val payload = appearanceExportPending ?: return
        appearanceExportPending = null
        if (activityDestroyed || isFinishing) return
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            Toast.makeText(this, "Сохранение отменено. Оформление не изменено.", Toast.LENGTH_SHORT).show()
            restoreAppearanceExportFocus()
            return
        }
        if (uri.scheme != "content") {
            Toast.makeText(this, "Не удалось открыть выбранный файл.", Toast.LENGTH_LONG).show()
            restoreAppearanceExportFocus()
            return
        }
        val generation = appearanceExportGeneration
        val writer = appearanceExportWriterOverrideForTest
        appearanceExportBusy = true
        try {
            localWallpaperImportExecutor.execute {
                val ok = if (activityDestroyed || Thread.currentThread().isInterrupted) false else runCatching {
                    if (writer != null) writer(uri, payload) else {
                        contentResolver.openOutputStream(uri, "wt")?.use { it.write(payload) }
                            ?: error("No output stream")
                    }
                }.isSuccess
                handler.post {
                    if (!activityDestroyed && !isFinishing && generation == appearanceExportGeneration) {
                        appearanceExportBusy = false
                        Toast.makeText(this, if (ok) "Резервная копия сохранена." else "Не удалось сохранить файл.", Toast.LENGTH_LONG).show()
                        restoreAppearanceExportFocus()
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            appearanceExportBusy = false
            if (!activityDestroyed && !isFinishing) {
                Toast.makeText(this, "Не удалось сохранить файл.", Toast.LENGTH_LONG).show()
                restoreAppearanceExportFocus()
            }
        }
    }

    private fun appearanceSettingsOpen(): Boolean = !activityDestroyed && !isFinishing &&
        page == "panel" && settingsHubVisible && settingsNavigationActive &&
        SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.APPEARANCE

    private fun appearanceImportCurrent(generation: Long): Boolean =
        generation == appearanceImportGeneration && appearanceSettingsOpen() && appearanceImportOrigin === root

    private fun finishAppearanceImport(message: String? = null) {
        appearanceImportBusy = false
        appearanceImportOrigin = null
        if (!activityDestroyed && !isFinishing) {
            if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            if (appearanceSettingsOpen()) root.findViewWithTag<View>("appearance-import")?.requestFocus()
        }
    }

    private fun chooseAppearanceBackup() {
        if (!appearanceSettingsOpen() || appearanceImportPending || appearanceImportBusy ||
            appearanceExportPending != null || appearanceExportBusy) return
        if (!appCatalogLoaded || installedApps.isEmpty()) {
            finishAppearanceImport("Список приложений ещё не готов. Попробуй позже; оформление не изменено.")
            return
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "application/octet-stream"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        appearanceImportPending = true
        appearanceImportOrigin = root
        appearanceImportGeneration++
        try {
            val picker = appearanceImportPickerOverrideForTest
            if (picker != null) picker(intent) else startActivityForResult(intent, 7405)
        } catch (_: Exception) {
            appearanceImportPending = false
            finishAppearanceImport("На этом ТВ нет доступного выбора файла. Оформление не изменено.")
        }
    }

    internal fun handleAppearanceImportResult(resultCode: Int, data: Intent?) {
        if (!appearanceImportPending) return
        appearanceImportPending = false
        if (!appearanceImportCurrent(appearanceImportGeneration)) {
            finishAppearanceImport()
            return
        }
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            finishAppearanceImport()
            return
        }
        if (uri.scheme != "content") {
            finishAppearanceImport("Не удалось открыть выбранный файл. Оформление не изменено.")
            return
        }
        appearanceImportBusy = true
        val generation = appearanceImportGeneration
        val reader = appearanceImportReaderOverrideForTest
        val sources = inputSourceReader
        try {
            localWallpaperImportExecutor.execute {
                val value = runCatching {
                    val stream = if (reader != null) reader(uri) else contentResolver.openInputStream(uri)
                    requireNotNull(stream).use(AppearanceBackupTransfer::decode)
                }.getOrNull()
                val supported = value != null && runCatching {
                    TvInputSourcePolicy.selectable(sources()).isNotEmpty()
                }.getOrDefault(false)
                handler.post {
                    if (generation != appearanceImportGeneration || activityDestroyed) return@post
                    if (!appearanceImportCurrent(generation)) { finishAppearanceImport(); return@post }
                    if (value == null) {
                        finishAppearanceImport("Файл повреждён или не поддерживается. Оформление не изменено.")
                    } else {
                        val plan = appearancePlan(value, supported)
                        if (plan == null) finishAppearanceImport("Список приложений недоступен. Оформление не изменено.")
                        else showAppearanceImportPreview(plan, generation)
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            finishAppearanceImport("Не удалось прочитать файл. Оформление не изменено.")
        }
    }

    private fun appearancePlan(value: AppearanceBackupCodec.Appearance, inputSupported: Boolean): AppearanceImportPlan? {
        if (!appCatalogLoaded || installedApps.isEmpty()) return null
        val available = installedApps.asSequence().filter {
            it.ordinaryCatalogVisible && it.packageName !in hiddenPackages
        }.map { it.packageName }.toSet()
        val dock = value.dockPackages.filter { it in available }
        val position = if (!inputSupported) dockInputPosition else if (value.inputShortcutPosition == Int.MAX_VALUE)
            Int.MAX_VALUE else value.dockPackages.take(value.inputShortcutPosition).count { it in available }
        return AppearanceImportPlan(value, dock, inputSupported,
            if (inputSupported) value.inputShortcutEnabled else dockInputEnabled(), position)
    }

    private fun showAppearanceImportPreview(plan: AppearanceImportPlan, generation: Long) {
        if (!appearanceImportCurrent(generation)) {
            finishAppearanceImport(); return
        }
        val value = plan.value
        val theme = listOf("Светлая", "Тёмная", "Авто")[value.themeMode]
        val skipped = value.dockPackages.size - plan.dock.size
        val input = if (plan.inputSupported) {
            if (plan.inputEnabled) "Ярлык источников будет включён." else "Ярлык источников будет скрыт."
        } else "Источники не подтверждены: настройка ярлыка не изменится."
        val photo = if (localWallpaperSelectionKey() != null)
            "Своё фото останется; новое оформление встроенных обоев видно после возврата к ним."
        else "Личные фотографии в копии не хранятся."
        var confirmed = false
        val dialog = RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Восстановить оформление?")
            .setMessage("Тема: $theme · Размер: ${value.scalePercent}%\n" +
                "Карусель: светлых ${value.lightCarousel.size}, тёмных ${value.darkCarousel.size}\n" +
                "Ярлыки: ${plan.dock.size}; пропущено: $skipped.\n$input\n$photo\n" +
                "Текущий док и встроенное оформление будут заменены. Приложения, разрешения и ТВ-менеджер не меняются.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Восстановить") { _, _ ->
                confirmed = true
                revalidateAppearanceImport(plan, generation)
            }.create()
        appearanceImportDialogForTest = dialog
        dialog.setOnDismissListener {
            if (appearanceImportDialogForTest === dialog) appearanceImportDialogForTest = null
            if (!confirmed) finishAppearanceImport()
        }
        dialog.showWithSafeTvConsent()
    }

    private fun revalidateAppearanceImport(plan: AppearanceImportPlan, generation: Long) {
        val sources = inputSourceReader
        try {
            localWallpaperImportExecutor.execute {
                val supported = runCatching { TvInputSourcePolicy.selectable(sources()).isNotEmpty() }.getOrDefault(false)
                handler.post {
                    if (generation != appearanceImportGeneration || activityDestroyed) return@post
                    if (!appearanceImportCurrent(generation)) { finishAppearanceImport(); return@post }
                    val current = appearancePlan(plan.value, supported)
                    when {
                        current == null -> finishAppearanceImport("Список приложений недоступен. Оформление не изменено.")
                        current != plan -> showAppearanceImportPreview(current, generation)
                        else -> applyAppearanceImport(plan)
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            finishAppearanceImport("Не удалось проверить оформление. Изменения не внесены.")
        }
    }

    private fun applyAppearanceImport(plan: AppearanceImportPlan) {
        val value = plan.value
        // Explicit whitelist. In particular do not call persistAppLists() (it also writes hidden packages).
        val editor = prefs.edit()
            .putInt("theme_mode", value.themeMode)
            .putInt("launcher_scale_percent", value.scalePercent)
            .putInt("wallpaper_light", value.lightWallpaper)
            .putInt("wallpaper_dark", value.darkWallpaper)
            .putStringSet("wallpaper_light_carousel_items", value.lightCarousel.map(Int::toString).toSet())
            .putStringSet("wallpaper_dark_carousel_items", value.darkCarousel.map(Int::toString).toSet())
            .putBoolean("wallpaper_light_carousel", value.lightCarousel.size > 1)
            .putBoolean("wallpaper_dark_carousel", value.darkCarousel.size > 1)
            .putInt("wallpaper_interval", value.carouselIntervalMinutes)
            .putString("favorite_packages_order", plan.dock.joinToString("|"))
            .putBoolean("favorites_initialized", true)
        if (plan.inputSupported) editor.putBoolean(dockInputPreference, plan.inputEnabled)
            .putInt(dockInputPositionPreference, plan.inputPosition)
        editor.apply()
        if (launcherScalePercent != value.scalePercent) appIconArtworkStore.cancelPending()
        themeMode = value.themeMode
        launcherScalePercent = value.scalePercent
        RftvDesignSystem.setLauncherScalePercent(launcherScalePercent)
        wallpaperLight = value.lightWallpaper
        wallpaperDark = value.darkWallpaper
        lightCarouselEnabledWallpapers = value.lightCarousel.toMutableSet()
        darkCarouselEnabledWallpapers = value.darkCarousel.toMutableSet()
        lightCarousel = lightCarouselEnabledWallpapers.size > 1
        darkCarousel = darkCarouselEnabledWallpapers.size > 1
        carouselIntervalMinutes = value.carouselIntervalMinutes
        favoritePackages.clear()
        favoritePackages.addAll(plan.dock)
        if (plan.inputSupported) dockInputPosition = plan.inputPosition
        handler.removeCallbacks(carouselTask)
        applyWallpaper()
        settingsReturnFocusTag = "appearance-import"
        appearanceImportBusy = false
        appearanceImportOrigin = null
        showLauncherSettings()
        Toast.makeText(this, "Оформление восстановлено.", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Use the system activity result callback on legacy Android TV.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7403) handleLocalWallpaperResult(resultCode, data)
        if (requestCode == 7404) handleAppearanceExportResult(resultCode, data)
        if (requestCode == 7405) handleAppearanceImportResult(resultCode, data)
    }

    internal fun handleLocalWallpaperResult(resultCode: Int, data: Intent?) {
        localWallpaperPickerPending = false
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        importLocalWallpaper { contentResolver.openInputStream(uri) }
    }

    internal fun importLocalWallpaper(open: () -> java.io.InputStream?) {
        if (activityDestroyed || localWallpaperImportBusy) return
        localWallpaperImportBusy = true
        refreshLocalWallpaperSettings("local-wallpaper-import")
        val store = currentLocalWallpaperStore()
        localWallpaperImportExecutor.execute {
            val revision = synchronized(LocalWallpaperSelection.importLock) {
                if (activityDestroyed || Thread.currentThread().isInterrupted) null
                else store.importImage(open)?.also {
                    // The matching preference follows the committed, validated image,
                    // even if the Activity is replaced before the UI callback.
                    LocalWallpaperSelection.select(prefs, it)
                }
            }
            handler.post {
                if (activityDestroyed || isFinishing) return@post
                localWallpaperImportBusy = false
                if (revision != null && localWallpaperRevision() == revision) {
                    applyWallpaper()
                    Toast.makeText(this, "Собственные обои установлены", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Не удалось открыть фото. Прежние обои сохранены.", Toast.LENGTH_LONG).show()
                }
                refreshLocalWallpaperSettings("local-wallpaper-import")
            }
        }
    }

    private fun addLocalWallpaperSettings(body: LinearLayout) {
        body.addView(sectionLabel("СОБСТВЕННЫЕ ОБОИ"))
        body.addView(TextView(this).apply {
            tag = "local-wallpaper-status"
            text = when {
                localWallpaperImportBusy -> "Подготовка фотографии…"
                localWallpaperSelectionKey() != null -> "Используется своё фото. Карусель приостановлена."
                else -> "Можно выбрать фото с телевизора или USB-накопителя."
            }
            textSize = sp(12f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(2), 0, dp(2), dp(6))
        }, LinearLayout.LayoutParams(-1, -2))
        body.addView(glassButton("Выбрать фото") { chooseLocalWallpaper() }.apply {
            tag = "local-wallpaper-import"
            isEnabled = !localWallpaperImportBusy
            isFocusable = !localWallpaperImportBusy
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(6) })
        if (localWallpaperSelectionKey() != null) {
            body.addView(glassButton("Вернуть обои RFTV") {
                if (localWallpaperImportBusy) return@glassButton
                LocalWallpaperSelection.clear(prefs)
                applyWallpaper()
                refreshLocalWallpaperSettings("local-wallpaper-import")
            }.apply {
                tag = "local-wallpaper-reset"
                isEnabled = !localWallpaperImportBusy
                isFocusable = !localWallpaperImportBusy
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(8) })
        }
    }

    private fun loadPhoto(index: Int, dark: Boolean, target: ImageView, thumbnail: Boolean = false) {
        val photos = if (dark) WallpaperCatalog.darkPhotos else WallpaperCatalog.lightPhotos
        val safeIndex = index.coerceIn(0, photos.lastIndex)
        val photo = photos[safeIndex]
        val isHomeTarget = target === wallpaperView
        val thumbnailEpoch = thumbnailGeneration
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
        if (isHomeTarget && !thumbnail) beforeHomeWallpaperRequestForTest?.invoke()
        val taskSlot = if (target === wallpaperView) homeWallpaperTasks else synchronized(thumbnailTaskLock) {
            thumbnailTasks[target] ?: LatestTaskSlot(wallpaperExecutor).also { thumbnailTasks[target] = it }
        }

        val directory = File(filesDir, "wallpapers")
        val fullFile = File(directory, WallpaperImageUrls.cacheFileName(dark, safeIndex, false))
        val previewFile = File(directory, WallpaperImageUrls.cacheFileName(dark, safeIndex, true))
        val fullUrl = photo.imageUrl
        val previewUrl = WallpaperImageUrls.thumbnailUrl(photo.imageUrl)

        val imageStore = WallpaperImageStore(assets, directory, thumbnail)

        fun finish(bitmap: Bitmap?, completed: Boolean, failure: Boolean = false) {
            if (Thread.currentThread().isInterrupted || (thumbnail && thumbnailEpoch != thumbnailGeneration)) {
                if (thumbnail) wallpaperLoadingKeys.remove(requestKey)
                bitmap?.takeIf { !it.isRecycled }?.recycle()
                return
            }
            postWallpaperBitmaps(listOfNotNull(bitmap)) {
                if (completed) wallpaperLoadingKeys.remove(requestKey)
                if (target.tag != tag || (isHomeTarget && target !== wallpaperView) ||
                    (thumbnail && thumbnailEpoch != thumbnailGeneration)) {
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
                        homeWallpaperFullSelectionKey = wallpaperBitmapSelectionKey.takeIf { completed }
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
                imageStore.cancelActiveConnection()
            }
        ) {
            if (thumbnail && thumbnailEpoch != thumbnailGeneration) {
                wallpaperLoadingKeys.remove(requestKey)
                return@submit
            }
            var previewShown = false
            try {
                directory.mkdirs()
                if (thumbnail) {
                    beforeWallpaperThumbnailReadForTest?.invoke()
                    // Derive picker thumbnails from the bundled full image. No second
                    // network request and no blank thumbnails on an offline TV.
                    val cachedThumbSource = imageStore.decode(fullFile, 4)
                    if (cachedThumbSource != null) {
                        finish(cachedThumbSource, completed = true)
                        return@submit
                    }
                    if (imageStore.restoreBundledWallpaper(fullFile, dark, safeIndex)) {
                        val bundledPreview = imageStore.decode(fullFile, 4)
                        if (bundledPreview != null) {
                            finish(bundledPreview, completed = true)
                            return@submit
                        }
                    }
                    val preview = imageStore.fetch(previewFile, previewUrl, 8L * 1024L * 1024L, 1)
                    finish(preview, completed = true, failure = preview == null)
                } else {
                    // The full-resolution photograph is packaged in the APK and copied
                    // into the same cache used by the carousel and screensaver.
                    val cachedFull = imageStore.decode(fullFile, 2)
                    if (cachedFull != null) {
                        finish(cachedFull, completed = true)
                        return@submit
                    }
                    if (imageStore.restoreBundledWallpaper(fullFile, dark, safeIndex)) {
                        val bundled = imageStore.decode(fullFile, 2)
                        if (bundled != null) {
                            finish(bundled, completed = true)
                            return@submit
                        }
                    }

                    val cachedPreview = imageStore.decode(previewFile, 1)
                    if (cachedPreview != null) {
                        previewShown = true
                        finish(cachedPreview, completed = false)
                    }
                    val full = try {
                        imageStore.fetch(fullFile, fullUrl, 24L * 1024L * 1024L, 2)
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
            // Invalidate all queued/delivered results before interrupting the
            // first worker; it may release the serial executor immediately.
            thumbnailGeneration++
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


    private fun showHome(reuseCatalogWallpaper: Boolean = false) {
        // The catalog already holds the last Home image. Keep only the existing
        // complete bitmap, never the old view tree or a stale/fallback preview.
        val dark = isDarkTheme()
        val palette = if (dark) darkWallpapers else lightWallpapers
        val selectedIndex = (if (dark) wallpaperDark else wallpaperLight).coerceIn(0, palette.lastIndex)
        val selection = localWallpaperSelectionKey() ?: WallpaperImageUrls.selectionKey(dark, selectedIndex)
        val reusableWallpaper = if (reuseCatalogWallpaper && ::wallpaperView.isInitialized &&
            ::root.isInitialized && wallpaperView.width > 0 && wallpaperView.height > 0 &&
            wallpaperView.width == root.width && wallpaperView.height == root.height &&
            homeWallpaperFullSelectionKey == selection && wallpaperBitmapSelectionKey == selection &&
            lastAppliedWallpaperKey == selection && requestedWallpaperKey == selection
        ) (wallpaperView.drawable as? BitmapDrawable)?.bitmap?.takeUnless { it.isRecycled } else null
        val reusableDescription = if (reusableWallpaper != null) wallpaperView.contentDescription else null
        cancelInputSourceRequest()
        invalidateManualDisplay()
        if (activePanelTitle == FirstRunSetupPolicy.TITLE) {
            prefs.edit().putString(FirstRunSetupPolicy.KEY, FirstRunSetupPolicy.DONE).apply()
        }
        dismissDockActionsOverlay(restoreFocus = false)
        clearSettingsViewReferences()
        panelBackStack.clear()
        cancelThumbnailTasks()
        homeWallpaperTasks.cancel()
        localWallpaperGeneration++
        localWallpaperLoadingKey = null
        activeGlassBackdropView = null
        setActiveGlassBackdropKey(null)
        invalidateDockGlassBackdrop()
        homeDockBackdropView = null
        wallpaperBitmapSelectionKey = null
        homeWallpaperFullSelectionKey = null
        dockTooltip = null
        screensaverModeStatusView = null
        if (::otaUpdateCoordinator.isInitialized) otaUpdateCoordinator.clearBindings()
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
        if (reusableWallpaper != null) {
            wallpaperView.setImageBitmap(reusableWallpaper)
            wallpaperView.contentDescription = reusableDescription
            wallpaperBitmapSelectionKey = selection
            homeWallpaperFullSelectionKey = selection
        }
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
        val weatherIcon = RftvWeatherIconView(this, null, weatherPillColors.restingText).apply {
            tag = "rftv-home-weather-icon"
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
                homeWeatherCity.setTextColor(textColor)
                homeWeatherText.setTextColor(textColor)
                weatherIcon.setTint(textColor)
                RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
            }
        }
        fun weatherLine(viewTag: String, size: Float) = TextView(this).apply {
            tag = viewTag
            textSize = sp(size)
            setTextColor(weatherPillColors.restingText)
            // Match the Home clock face; the glass pill needs almost no text halo.
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.01f
            includeFontPadding = false
            maxWidth = dp(280)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setShadowLayer(dp(1).toFloat(), 0f, dp(1).toFloat(),
                RftvDesignSystem.ColorTokens.HOME_WEATHER_SHADOW)
            isFocusable = false
        }
        weatherPill.addView(weatherIcon, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            rightMargin = dp(12)
        })
        homeWeatherCity = weatherLine("rftv-home-weather-city", RftvDesignSystem.Size.HOME_WEATHER_TEXT_SP)
        homeWeatherText = weatherLine("rftv-home-weather-status", RftvDesignSystem.Size.HOME_WEATHER_TEXT_SP - 2f)
        weatherPill.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(homeWeatherCity, LinearLayout.LayoutParams(-2, -2))
            addView(homeWeatherText, LinearLayout.LayoutParams(-2, -2))
        }, LinearLayout.LayoutParams(-2, -2))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(weatherPill, LinearLayout.LayoutParams(-2, dp(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT)).apply {
            rightMargin = dp(12)
        })
        top.addView(homeGlassActionButton { showControlCenter() }.apply {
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
            setShadowLayer(dp(4).coerceAtLeast(2).toFloat(), 0f, dp(1).coerceAtLeast(1).toFloat(), RftvDesignSystem.ColorTokens.HOME_CLOCK_SHADOW)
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
            setShadowLayer(dp(2).coerceAtLeast(2).toFloat(), 0f, dp(1).coerceAtLeast(1).toFloat(), RftvDesignSystem.ColorTokens.HOME_DATE_SHADOW)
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
            tag = "rftv-dock-tooltip"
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
        val metrics = resources.displayMetrics
        val screenWidthDp = RftvDesignSystem.scaledScreenWidthUnits(
            metrics.widthPixels, metrics.heightPixels, launcherScalePercent
        )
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
        // An explicitly empty Dock never silently repopulates. Keep a direct add
        // shortcut and the separate All Apps entry, even without physical inputs.
        val firstRow = favoritePackages.mapNotNull { visibleByPackage[it] }
        dockTileCount = firstRow.size + 1 + (if (dockInputEnabled()) 1 else 0) +
            (if (firstRow.isEmpty()) 1 else 0)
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
        val iconRequests = mutableListOf<Pair<String, ImageView>>()
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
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

        fun addTile(label: String, packageName: String?, glyph: String? = null,
                    shortcutTag: String? = null, shortcutClick: ((View) -> Unit)? = null,
                    shortcutLongClick: (() -> Unit)? = null) {
            val glyphView = glyph?.let {
                RftvControlIconView(this, it).apply {
                    setTint(RftvDesignSystem.primaryText(isDarkTheme()))
                }
            }
            val appImage = if (glyphView == null) ImageView(this).apply {
                setImageResource(android.R.drawable.sym_def_app_icon)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = appIconImageMask()
                clipToOutline = true
            } else null
            if (packageName != null && appImage != null) iconRequests.add(packageName to appImage)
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
                TvAccessibility.button(this)
                tag = packageName ?: shortcutTag ?: CatalogReturnPolicy.ALL_APPS_DOCK_TAG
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
                    val tileId = packageName ?: shortcutTag
                    val floating = tileId != null && tileId == dockReorderPackage
                    view.animate().scaleX(if (focused || floating) RftvDesignSystem.Size.DOCK_FOCUS_SCALE else 1f)
                        .scaleY(if (focused || floating) RftvDesignSystem.Size.DOCK_FOCUS_SCALE else 1f)
                        .translationY(if (floating) -dp(12).toFloat() else if (focused) -dp(3).toFloat() else 0f)
                        .setDuration(RftvDesignSystem.Motion.DOCK_FOCUS_DURATION_MS).start()
                    view.elevation = if (focused || floating) dp(RftvDesignSystem.Elevation.FOCUSED_TILE_DP).toFloat() else 0f
                    // App names are shown only in the floating tooltip for the focused tile.
                    updateDockTooltip(label, focused && dockReorderPackage == null, view)
                }
                setOnClickListener { clicked ->
                    if (shortcutClick != null) shortcutClick(clicked)
                    else packageName?.let(::launchApp) ?: showAppCatalog()
                }
                if (shortcutLongClick != null) setOnLongClickListener { shortcutLongClick(); true }
                if (packageName != null) {
                    setOnLongClickListener {
                        val app = items.firstOrNull { it.packageName == packageName }
                        if (app != null) showDockAppActions(app)
                        true
                    }
                }
                val tileId = packageName ?: shortcutTag
                if (tileId != null && tileId == dockReorderPackage) {
                    scaleX = RftvDesignSystem.Size.DOCK_FOCUS_SCALE
                    scaleY = RftvDesignSystem.Size.DOCK_FOCUS_SCALE
                    translationY = -dp(12).toFloat()
                    elevation = dp(RftvDesignSystem.Elevation.FOCUSED_TILE_DP).toFloat()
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

        val inputIndex = dockInputPosition.coerceIn(0, items.size)
        fun addInputTile() = addTile("Источник сигнала", null, "input", dockInputTag,
            { anchor -> showInputSources(anchor) }, { showDockInputActions() })
        if (items.isEmpty()) addTile(dockAddTitle, null, "plus", dockAddTag, { showAddDockShortcuts() })
        items.forEachIndexed { index, app ->
            if (dockInputEnabled() && index == inputIndex) addInputTile()
            addTile(app.label, app.packageName)
        }
        if (dockInputEnabled() && inputIndex == items.size) addInputTile()
        // A long OK on All Apps is a direct add route even when the Dock is not empty.
        addTile("Все приложения", null, "apps", shortcutLongClick = { showAddDockShortcuts() })
        val artwork = CatalogArtwork(row, iconRequests.toList(), iconSizeDp)
        currentDockArtwork = artwork
        row.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                if (currentDockArtwork === artwork) currentDockArtwork = null
                row.removeOnAttachStateChangeListener(this)
            }
        })
        loadVisibleCatalogIcons(row, iconRequests, iconSizeDp)
        dockTiles.forEachIndexed { index, tile ->
            tile.nextFocusLeftId = dockTiles.getOrNull(index - 1)?.id ?: tile.id
            tile.nextFocusRightId = dockTiles.getOrNull(index + 1)?.id ?: tile.id
        }
        scroll.addView(row, ViewGroup.LayoutParams(-2, tileHeight))
        return scroll
    }

    internal fun updateDockTooltip(label: String, visible: Boolean, anchor: View? = null) {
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
                // Ignore stale callbacks after rapid DPAD moves or a Home rebuild.
                if (dockTooltip !== tooltip || tooltip.visibility != View.VISIBLE ||
                    anchor?.isShown != true || !anchor.isFocused || tooltip.text.toString() != label ||
                    root.width <= 0) return@post
                val rootLocation = IntArray(2)
                val anchorLocation = IntArray(2)
                root.getLocationOnScreen(rootLocation)
                anchor.getLocationOnScreen(anchorLocation)
                val centerX = anchorLocation[0] - rootLocation[0] + anchor.width / 2f
                // A temporary smaller TV window (resolution/scale change) must
                // not make the clamp range empty or let a long name clip the viewport.
                val margin = dp(8).coerceAtMost((root.width - 1).coerceAtLeast(0) / 2)
                val width = minOf(dp(340), (root.width - 2 * margin).coerceAtLeast(1))
                val params = tooltip.layoutParams
                if (params.width != width) {
                    params.width = width
                    tooltip.maxWidth = width
                    tooltip.layoutParams = params
                }
                val halfTooltip = width / 2f
                val minCenter = halfTooltip + margin
                val maxCenter = root.width - halfTooltip - margin
                tooltip.translationX = centerX.coerceIn(minCenter, maxCenter) - root.width / 2f
            }
        } else {
            tooltip.animate().alpha(0f).setDuration(90L).withEndAction {
                if (tooltip.alpha == 0f) tooltip.visibility = View.INVISIBLE
            }.start()
        }
    }

    private fun restoreMissingHomeFocus(): Boolean {
        if (!::root.isInitialized || !::dockContent.isInitialized || !hasWindowFocus() ||
            dockReorderPackage != null || !canRestoreDockFocus(dockContent) ||
            (currentFocus != null && currentFocus !== root)) return false
        focusFirstApp()
        return currentFocus != null && currentFocus !== root
    }

    private fun focusFirstApp() {
        if (!::dockContent.isInitialized) return
        val rowScroll = dockContent.getChildAt(0) as? HorizontalScrollView ?: return
        val row = rowScroll.getChildAt(0) as? LinearLayout ?: return
        // The placeholder row already contains usable tiles while inventory loads.
        for (index in 0 until row.childCount) {
            val tile = row.getChildAt(index)
            if (tile.isShown && tile.isFocusable && tile.requestFocus()) return
        }
    }

    private fun showDockInputActions() {
        if (dockActionsModal != null || page != "home" || !dockInputEnabled()) return
        showAppActionsOverlay("Источник сигнала", listOf(
            glassButton("Переместить") {
                dismissDockActionsOverlay(restoreFocus = false)
                startDockReorder(dockInputTag)
            },
            glassButton("Убрать с главного экрана") {
                dismissDockActionsOverlay(restoreFocus = false)
                prefs.edit().putBoolean(dockInputPreference, false).apply()
                buildDockContent()
                postDockFocus { focusFirstApp() }
            },
            glassButton("Отмена") { dismissDockActionsOverlay(restoreFocus = true) }
        ), dockInputTag, "rftv-dock-actions-modal")
    }

    private fun showAddDockShortcuts(preferredTag: String? = null) {
        val fromSettings = settingsNavigationActive && !settingsHubVisible
        val candidates = installedApps.filter { it.packageName !in hiddenPackages && it.packageName !in favoritePackages }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
        val includeInput = !dockInputEnabled()
        val entries = (if (includeInput) listOf(dockInputTag) else emptyList()) + candidates.map { it.packageName }
        fun added(id: String) {
            if (fromSettings) {
                // Keep the picker open for another selection. Back returns to the
                // Applications entry with its original scroll and focus.
                val index = entries.indexOf(id)
                val next = entries.getOrNull(index + 1) ?: entries.getOrNull(index - 1)
                showAddDockShortcuts(next)
            } else {
                showHome()
                postDockFocus { dockContent.findViewWithTag<View>(id)?.requestFocus() }
            }
        }
        showPanel(dockAddTitle, compactHeader = true, preferredFocusTag = preferredTag) { body ->
            if (dockAddInventoryFailed) {
                body.addView(tvNote("Не удалось обновить список приложений."))
                body.addView(glassButton("Повторить") {
                    dockAddInventoryFailed = false
                    showAddDockShortcuts()
                    loadInstalledApps(forceDockRebuild = true)
                }, LinearLayout.LayoutParams(-1, -2))
            } else if (candidates.isEmpty()) body.addView(tvNote(
                if (!appCatalogLoaded) "Загружаем приложения…"
                else if (includeInput) "Можно вернуть источник сигнала."
                else "Нет новых приложений для добавления."))
            if (entries.isEmpty()) return@showPanel
            body.addView(tvNote(if (fromSettings)
                "OK — добавить на главный экран. Можно выбрать ещё. Назад — настройки."
            else "OK — добавить на главный экран. Назад — вернуться.").apply {
                tag = "rftv-add-shortcuts-hint"
                isFocusable = false
            }, LinearLayout.LayoutParams(-1, -2))

            val panelWidth = (resources.displayMetrics.widthPixels * RftvDesignSystem.Size.PANEL_WIDTH_FRACTION).toInt()
            val gridWidth = (panelWidth - 2 * dp(RftvDesignSystem.Spacing.XL) - 2 * dp(4)).coerceAtLeast(1)
            val maxColumns = (gridWidth / (dp(104) + 2 * dp(4))).coerceAtLeast(1)
            val columns = minOf(6, entries.size, maxColumns)
            val cellWidth = minOf(dp(104), (gridWidth - columns * 2 * dp(4)).coerceAtLeast(columns) / columns)
            var iconSize = 64
            while (iconSize > 1 && dp(iconSize) > (cellWidth - dp(8)).coerceAtLeast(1)) iconSize--
            val grid = GridLayout(this).apply {
                tag = "rftv-add-shortcuts-grid"
                columnCount = columns
                orientation = GridLayout.HORIZONTAL
                useDefaultMargins = false
                alignmentMode = GridLayout.ALIGN_BOUNDS
                setPadding(dp(4), dp(4), dp(4), dp(4))
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val tiles = mutableListOf<View>()
            val iconRequests = mutableListOf<Pair<String, ImageView>>()
            entries.forEachIndexed { index, id ->
                val app = candidates.firstOrNull { it.packageName == id }
                val label = app?.label ?: "Источник сигнала"
                val iconFrame = if (app != null) {
                    val icon = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        isFocusable = false
                        background = appIconImageMask()
                        clipToOutline = true
                    }
                    iconRequests.add(id to icon)
                    createAppIconFrame(icon)
                } else FrameLayout(this).apply {
                    isFocusable = false
                    background = appIconFocusSurface(false)
                    addView(RftvControlIconView(this@MainActivity, "input").apply {
                        setTint(RftvDesignSystem.primaryText(isDarkTheme()))
                    }, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
                }
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isClickable = true
                    tag = id
                    contentDescription = "Добавить: $label"
                    TvAccessibility.button(this)
                    setPadding(dp(4), dp(3), dp(4), dp(3))
                    setBackgroundColor(Color.TRANSPARENT)
                    setOnFocusChangeListener { view, focused ->
                        setAppIconFocused(iconFrame, focused)
                        RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
                    }
                    setOnClickListener {
                        if (id == dockInputTag && !dockInputEnabled()) {
                            prefs.edit().putBoolean(dockInputPreference, true).apply()
                            added(id)
                        } else if (app != null && installedApps.any { it.packageName == id } &&
                            id !in hiddenPackages && id !in favoritePackages) {
                            favoritePackages.add(id)
                            persistAppLists()
                            added(id)
                        } else showAddDockShortcuts()
                    }
                }
                tile.id = View.generateViewId()
                tiles += tile
                tile.addView(iconFrame, LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)))
                tile.addView(TextView(this).apply {
                    text = label
                    textSize = sp(RftvDesignSystem.Size.CATALOG_APP_LABEL_SP)
                    setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    isFocusable = false
                }, LinearLayout.LayoutParams(-1, dp(36)))
                grid.addView(tile, GridLayout.LayoutParams(
                    GridLayout.spec(index / columns),
                    GridLayout.spec(index % columns)
                ).apply {
                    width = cellWidth
                    height = dp(108)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                })
            }
            loadVisibleCatalogIcons(grid, iconRequests, iconSize)
            tiles.forEachIndexed { index, tile ->
                val column = index % columns
                tile.nextFocusLeftId = tiles.getOrNull(if (column > 0) index - 1 else index)?.id ?: tile.id
                tile.nextFocusRightId = tiles.getOrNull(if (column < columns - 1 && index + 1 < tiles.size) index + 1 else index)?.id ?: tile.id
                tile.nextFocusUpId = tiles.getOrNull(index - columns)?.id ?: View.NO_ID
                tile.nextFocusDownId = tiles.getOrNull(index + columns)?.id ?: tile.id
            }
            body.addView(grid, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun showDockAppActions(app: TvApp) {
        if (dockActionsModal != null || !::root.isInitialized || page != "home") return
        val actions: List<View> = listOf(
            glassButton("Переместить") {
                dismissDockActionsOverlay(restoreFocus = false)
                startDockReorder(app.packageName)
            },
            glassButton("Убрать с главного экрана") {
                dismissDockActionsOverlay(restoreFocus = false)
                removeDockFavorite(app.packageName)
                persistAppLists()
                buildDockContent()
                dockContent.post { focusFirstApp() }
            },
            glassButton("Системные настройки приложения") {
                dismissDockActionsOverlay(restoreFocus = false)
                openAppDetails(app)
            },
            glassButton("Отмена") { dismissDockActionsOverlay(restoreFocus = true) }
        )
        showAppActionsOverlay(app.label, actions, app.packageName, "rftv-dock-actions-modal")
    }

    /** Keep remote long-press actions in the existing Activity window. OEM
     * AlertDialogs can fail to acquire input focus; the triggering gesture must
     * be consumed before a new OK can activate any menu action. */
    private fun showAppActionsOverlay(appLabel: String, actions: List<View>, returnFocusTag: String,
                                      overlayTag: String, returnPanelTitle: String? = null,
                                      returnTarget: View? = null) {
        if (dockActionsModal != null || !::root.isInitialized || actions.isEmpty()) return
        val modalOverlay = FrameLayout(this).apply {
            tag = overlayTag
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
            text = appLabel
            textSize = sp(RftvDesignSystem.Size.SECTION_TITLE_SP)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), dp(8))
        }, LinearLayout.LayoutParams(-1, -2))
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
            tag = if (returnPanelTitle == null) "rftv-dock-actions-scroll" else "rftv-catalog-actions-scroll"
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
        val modal = DockActionsModal(modalOverlay, actions, returnFocusTag, underlyingAccessibility,
            returnPanelTitle, returnTarget)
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
        if (restoreFocus && !activityDestroyed && page == "home" && modal.returnPanelTitle == null) {
            pendingDockDialogFocusTag = modal.returnFocusTag
            if (::root.isInitialized) root.post { restorePendingDockDialogFocus() }
        } else {
            pendingDockDialogFocusTag = null
            if (restoreFocus && !activityDestroyed && page == "panel" && activePanelTitle == modal.returnPanelTitle) {
                val originalRoot = root
                originalRoot.post {
                    if (activityDestroyed || dockActionsModal != null || root !== originalRoot ||
                        page != "panel" || activePanelTitle != modal.returnPanelTitle) return@post
                    val original = modal.returnTarget?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable }
                    if (original?.requestFocus() != true) {
                        root.findViewWithTag<View>(modal.returnFocusTag)?.requestFocus()
                    }
                }
            }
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

    private fun movableDockOrder(): List<String> = favoritePackages.toMutableList().apply {
        if (dockInputEnabled()) add(dockInputPosition.coerceIn(0, size), dockInputTag)
    }

    private fun applyMovableDockOrder(order: List<String>) {
        val inputIndex = order.indexOf(dockInputTag)
        favoritePackages.clear()
        favoritePackages.addAll(order.filterNot { it == dockInputTag })
        if (inputIndex >= 0) dockInputPosition =
            if (inputIndex == favoritePackages.size) Int.MAX_VALUE else inputIndex
    }

    private fun removeDockFavorite(packageId: String) {
        val index = favoritePackages.indexOf(packageId)
        if (index < 0) return
        if (dockInputPosition != Int.MAX_VALUE && index < dockInputPosition) dockInputPosition--
        favoritePackages.removeAt(index)
    }

    private fun startDockReorder(packageId: String) {
        if (!appCatalogLoaded || packageId !in movableDockOrder()) return
        dockReorderOriginalOrder = favoritePackages.toList()
        dockReorderOriginalInputPosition = dockInputPosition
        dockReorderPackage = packageId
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
            val target = dockContent.findViewWithTag<View>(packageId)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun updateDockReorderHint() {
        val packageId = dockReorderPackage ?: return
        val order = movableDockOrder()
        val position = order.indexOf(packageId) + 1
        dockReorderHint?.text = "Перемещение · $position из ${order.size} · ◀ ▶ · OK сохранить · Назад отменить"
    }

    private fun moveDockReorder(delta: Int) {
        val packageId = dockReorderPackage ?: return
        val order = movableDockOrder().toMutableList()
        val from = order.indexOf(packageId)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, order.lastIndex)
        if (to == from) return
        order.removeAt(from)
        order.add(to, packageId)
        applyMovableDockOrder(order)
        buildDockContent()
        updateDockReorderHint()
        dockContent.post {
            val target = dockContent.findViewWithTag<View>(packageId)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun finishDockReorder(save: Boolean) {
        val packageId = dockReorderPackage ?: return
        if (!save) {
            val available = installedApps.map { it.packageName }.toSet()
            favoritePackages.clear()
            favoritePackages.addAll(AppCatalogPolicy.retainedFavorites(dockReorderOriginalOrder, hiddenPackages, available))
            dockInputPosition = if (dockReorderOriginalInputPosition == Int.MAX_VALUE) Int.MAX_VALUE
                else dockReorderOriginalOrder.take(dockReorderOriginalInputPosition).count { it in favoritePackages }
        }
        dockReorderPackage = null
        dockReorderOriginalOrder = emptyList()
        dockReorderOriginalInputPosition = Int.MAX_VALUE
        persistAppLists()
        dockReorderHint?.let { (it.parent as? ViewGroup)?.removeView(it) }
        buildDockContent()
        dockContent.post {
            val target = dockContent.findViewWithTag<View>(packageId)
            if (target?.requestFocus() != true) focusFirstApp()
        }
    }

    private fun refreshHomeWeather() {
        if (!::homeWeatherText.isInitialized) return
        val location = RftvWeatherRepository.selectedLocation(this)
        val weatherView = homeWeatherText
        val cached = RftvWeatherRepository.cached(this)
        homeWeatherTextSafeUpdate(cached, location.name, loading = location.isConfigured)
        if (!location.isConfigured) return
        networkExecutor.execute {
            val result = try {
                RftvWeatherRepository.load(this@MainActivity, force = false)
            } catch (error: Exception) {
                android.util.Log.w("RFTVWeather", "All weather providers failed", error)
                null
            }
            handler.post {
                if (!activityDestroyed && !isFinishing && page == "home" && homeWeatherText === weatherView &&
                    RftvWeatherRepository.selectedLocation(this) == location) {
                    homeWeatherTextSafeUpdate(result ?: cached, location.name)
                }
            }
        }
    }

    private fun showWeather() {
        if (!RftvWeatherRepository.selectedLocation(this).isConfigured) {
            // A skipped first-run setup still leaves a discoverable city picker.
            settingsSelectedIndex = SettingsNavigationSpec.sections.indexOf(SettingsNavigationSpec.Section.SCREENSAVER_WEATHER)
            settingsSidebarScrollY = 0
            settingsDetailScrollY = 0
            settingsReturnFocusTag = "system-weather-city"
            showLauncherSettings()
            return
        }
        showPanel("Погода", fullScreen = true, showHeader = false) { body ->
            val location = RftvWeatherRepository.selectedLocation(this)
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
            val weatherIcon = RftvWeatherIconView(this, null, primary)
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
                    if (activityDestroyed || isFinishing || !body.isAttachedToWindow ||
                        page != "panel" || activePanelTitle != "Погода" ||
                        RftvWeatherRepository.selectedLocation(this) != location) return@post
                    if (result != null && RftvWeatherRepository.cacheMatchesLocation(result.locationKey, location.key)) {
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
        // An inventory refresh while moving a tile must not commit an unfinished move.
        if (dockReorderPackage != null) return
        prefs.edit()
            .putString("favorite_packages_order", favoritePackages.joinToString("|"))
            .putInt(dockInputPositionPreference, dockInputPosition)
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
        if (page != "panel" || activePanelTitle !in setOf("Каталог приложений", "Все приложения") ||
            dockActionsModal != null) return
        val returnPanelTitle = activePanelTitle
        val returnTarget = currentFocus
        val isFavorite = app.packageName in favoritePackages
        val actions = listOf(
            glassButton(if (isFavorite) "Убрать с главного экрана" else "Добавить на главный экран") {
                dismissDockActionsOverlay(restoreFocus = false)
                if (isFavorite) removeDockFavorite(app.packageName)
                else favoritePackages.add(app.packageName)
                persistAppLists()
                if (returnPanelTitle == "Все приложения") showInstalledAppsTable(app.packageName)
                else showAppCatalog()
            },
            glassButton("Скрыть приложение") {
                dismissDockActionsOverlay(restoreFocus = false)
                removeDockFavorite(app.packageName)
                hiddenPackages.add(app.packageName)
                persistAppLists()
                if (returnPanelTitle == "Все приложения") showInstalledAppsTable()
                else showAppCatalog()
            },
            glassButton("Настройки приложения") {
                // Capture the app tile before the modal disappears; system
                // settings should return to this app, not an action label.
                dismissDockActionsOverlay(restoreFocus = false)
                returnTarget?.takeIf { it.isAttachedToWindow }?.requestFocus()
                openAppDetails(app)
            },
            glassButton("Отмена") { dismissDockActionsOverlay(restoreFocus = true) }
        )
        showAppActionsOverlay(app.label, actions, app.packageName, "rftv-catalog-actions-modal",
            returnPanelTitle, returnTarget)
    }

    private fun showHiddenApps(body: LinearLayout) {
        currentHiddenArtwork = null
        val hidden = installedApps.filter { it.packageName in hiddenPackages }
        if (hidden.isEmpty()) {
            body.addView(infoCard("Скрытых приложений нет", "Список пуст", "Здесь появятся приложения, скрытые из каталога."))
            return
        }
        body.addView(tvNote("OK — вернуть приложение в общий каталог. Приложение не удаляется."))
        val panelWidth = (resources.displayMetrics.widthPixels * RftvDesignSystem.Size.PANEL_WIDTH_FRACTION).toInt()
        val gridWidth = (panelWidth - 2 * dp(RftvDesignSystem.Spacing.XL) - 2 * dp(4)).coerceAtLeast(1)
        val maxColumns = (gridWidth / (dp(92) + 2 * dp(4))).coerceAtLeast(1)
        val columns = minOf(6, hidden.size, maxColumns)
        val cellWidth = minOf(dp(92), ((gridWidth - columns * 2 * dp(4)).coerceAtLeast(columns)) / columns)
        var iconSize = 64
        while (iconSize > 1 && dp(iconSize) > (cellWidth - dp(8)).coerceAtLeast(1)) iconSize--
        val grid = GridLayout(this).apply {
            columnCount = columns
            orientation = GridLayout.HORIZONTAL
            useDefaultMargins = false
            alignmentMode = GridLayout.ALIGN_BOUNDS
            setPadding(dp(4), dp(4), dp(4), dp(4))
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val tiles = mutableListOf<View>()
        val iconRequests = mutableListOf<Pair<String, ImageView>>()
        hidden.forEachIndexed { index, app ->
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
                contentDescription = "Вернуть приложение: ${app.label}"
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(dp(4), dp(3), dp(4), dp(3))
                setOnFocusChangeListener { view, focused ->
                    setAppIconFocused(iconFrame, focused)
                    RftvDesignSystem.applyFocusScale(view, focused, RftvDesignSystem.Size.FOCUS_SCALE)
                }
                // This settings screen is for restoring hidden applications,
                // not launching them. Match the hint and accessible action.
                setOnClickListener {
                    val nextPackage = hidden.getOrNull(index + 1)?.packageName
                        ?: hidden.getOrNull(index - 1)?.packageName
                    hiddenPackages.remove(app.packageName)
                    persistAppLists()
                    showHiddenAppsPage(nextPackage)
                }
            }
            tile.id = View.generateViewId()
            tiles += tile
            tile.addView(iconFrame, LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)))
            tile.addView(TextView(this).apply {
                text = app.label
                textSize = sp(RftvDesignSystem.Size.CATALOG_APP_LABEL_SP)
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                isFocusable = false
            }, LinearLayout.LayoutParams(-1, dp(32)))
            grid.addView(tile, GridLayout.LayoutParams(
                GridLayout.spec(index / columns),
                GridLayout.spec(index % columns)
            ).apply {
                width = cellWidth
                height = dp(108)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            })
            iconRequests.add(app.packageName to icon)
        }
        val artwork = CatalogArtwork(grid, iconRequests.toList(), iconSize)
        currentHiddenArtwork = artwork
        grid.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                if (currentHiddenArtwork === artwork) currentHiddenArtwork = null
                grid.removeOnAttachStateChangeListener(this)
            }
        })
        loadVisibleCatalogIcons(grid, iconRequests, iconSize)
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
            val panelRoot = root
            panelRoot.post {
                if (activityDestroyed || root !== panelRoot || page != "panel" ||
                    activePanelTitle != "Скрытые приложения" || !panelRoot.isAttachedToWindow) return@post
                val target = panelRoot.findViewWithTag<View>(focusPackage)
                if (target?.requestFocus() != true) requestFirstFocusable(panelRoot)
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
                else RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_STROKE,
                minimumFillAlpha = RftvDesignSystem.readablePanelAlpha(darkTheme)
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
                TvAccessibility.button(this)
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

        val wifi = makeTile("wifi", "Wi-Fi", "Сеть") { openSettings(Settings.ACTION_WIFI_SETTINGS) }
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
                homeWallpaperFullSelectionKey = null
                invalidateDockGlassBackdrop()
            }
            applyWallpaper()
            refreshHomeThemeSurfaces()
            showControlCenter()
        }.apply { tag = "control-center-theme" }
        // Render the Control Center immediately. The memory service is read
        // on the worker; keep the last measured value or a neutral unknown.
        val ramInfo = lastRamDisplayMeasurement
        val ram = makeTile("memory", ramTitle(ramInfo),
            if (ramCleanupInFlight) "Очистка…" else "Очистить", ramInfo.usedPercent) {
            startRamCleanup()
        }.apply {
            tag = "control-center-ram"
            contentDescription = ramDescription(ramInfo, ramCleanupInFlight)
            (getChildAt(1) as? LinearLayout)?.getChildAt(2)?.visibility =
                if (ramInfo.hasValidMeasurement) View.VISIBLE else View.INVISIBLE
        }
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
        val compactHeight = RftvDesignSystem.Size.CONTROL_CENTER_HEADER_HEIGHT +
            4 * (RftvDesignSystem.Size.CONTROL_CENTER_COMPACT_TILE_HEIGHT + RftvDesignSystem.Size.CONTROL_CENTER_TILE_BOTTOM_GAP) + 10
        val controlCenterHeight = minOf(availableControlCenterHeight, dp(compactHeight))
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
        requestRamDisplay(overlay)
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

    private fun readTvInputCandidates(): List<TvInputSourceCandidate> =
        TvInputInventory.read(this)

    private fun cancelInputSourceRequest() {
        inputSourceGeneration++
        inputSourceTasks.cancel()
        inputSourceOverlay = null
        inputSourceLoadingTask?.let { handler.removeCallbacks(it) }
        inputSourceLoadingTask = null
        val dialog = inputSourceLoadingDialog
        inputSourceLoadingDialog = null
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
    }

    private fun showInputSources(dockAnchor: View? = null) {
        val overlay = dockAnchor ?: root.findViewWithTag<View>("rftv-control-center") ?: return
        if (activityDestroyed || isFinishing || isDestroyed || page != "home" || inputSourceOverlay === overlay) return
        cancelInputSourceRequest()
        val generation = inputSourceGeneration
        inputSourceOverlay = overlay
        fun current(): Boolean = generation == inputSourceGeneration && !activityDestroyed &&
            !isFinishing && !isDestroyed && page == "home" && overlay.isAttachedToWindow &&
            (if (dockAnchor != null) ::dockContent.isInitialized &&
                dockContent.findViewWithTag<View>(dockInputTag) === overlay
            else root.findViewWithTag<View>("rftv-control-center") === overlay)
        // Normally the list is quick; show loading only for a slow OEM response.
        val loading = Runnable {
            if (current()) {
                val dialog = RftvDialogThemePolicy.builder(this, isDarkTheme())
                    .setTitle("Источник сигнала")
                    .setMessage("Получаем источники сигнала…")
                    .setNegativeButton("Отмена", null)
                    .create()
                inputSourceLoadingDialog = dialog
                dialog.setOnDismissListener {
                    if (generation == inputSourceGeneration) cancelInputSourceRequest()
                }
                dialog.show()
            }
        }
        inputSourceLoadingTask = loading
        handler.postDelayed(loading, 160L)
        val reader = inputSourceReader
        fun finish(sources: List<TvInputSourceCandidate>) {
            if (generation != inputSourceGeneration) return
            val shouldShow = current()
            cancelInputSourceRequest()
            if (shouldShow) renderInputSources(sources)
        }
        inputSourceTasks.submit(
            load = { TvInputSourcePolicy.selectable(reader()) },
            onResult = ::finish,
            onFailure = { error ->
                Log.w("RFTVInputs", "Unable to read physical sources", error)
                finish(emptyList())
            }
        )
    }

    private fun renderInputSources(sources: List<TvInputSourceCandidate>) {
        if (sources.isEmpty()) {
            showNativeInputHelp()
            return
        }
        val rows = TvInputSourcePolicy.displayRows(sources)
        val builder = RftvDialogThemePolicy.builder(this, isDarkTheme())
        val adapter = object : android.widget.ArrayAdapter<String>(builder.context,
            android.R.layout.select_dialog_item, rows.map { it.title }) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val label = (view as? TextView) ?: view.findViewById<TextView>(android.R.id.text1)
                val row = rows[position]
                val dot = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(TvInputSourcePolicy.indicatorColor(row.connected))
                    setBounds(0, 0, dp(9), dp(9))
                }
                label?.setCompoundDrawablesRelative(null, null, dot, null)
                label?.compoundDrawablePadding = dp(12)
                view.contentDescription = row.accessibleLabel
                return view
            }
        }
        val shown = builder.setTitle("Источник сигнала")
            .setNeutralButton("Штатные входы") { _, _ -> showNativeInputHelp() }
            .setAdapter(adapter) { _, selectedIndex ->
                val row = rows.getOrNull(selectedIndex) ?: return@setAdapter
                if (row.routes.size == 1) openInputSource(row.routes.first())
                else showTunerChoices(row.routes, sources)
            }
            .show()
        inputSourceDialogShownForTest?.invoke(shown)
    }

    private fun showTunerChoices(routes: List<TvInputSourceCandidate>, previous: List<TvInputSourceCandidate>) {
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Телевидение")
            .setItems(TvInputSourcePolicy.tunerChoiceLabels(routes).toTypedArray()) { _, index ->
                routes.getOrNull(index)?.let(::openInputSource)
            }
            .setNegativeButton("Назад") { _, _ -> renderInputSources(previous) }
            .setOnCancelListener { renderInputSources(previous) }
            .show()
    }

    private fun openInputSource(source: TvInputSourceCandidate) {
        try {
            val intent = if (source.nativeViewer) {
                TvInputInventory.nativeViewerIntent(this, source.handlerPackage)
                    ?: throw IllegalStateException("Native TV viewer is no longer available")
            } else Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(source.uri), source.mimeType)
                .setPackage(source.handlerPackage)
            startActivity(intent)
        } catch (error: Exception) {
            Log.w("RFTVInputs", "Unable to open input ${source.inputId}", error)
            showNativeInputHelp()
        }
    }

    private fun showNativeInputHelp() {
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Штатные источники телевизора")
            .setMessage("Если нужный вход не отображается или не открывается в RFTV, нажми INPUT / SOURCE / TV на пульте. Если такой кнопки нет, открой штатный экран телевизора и выбери источник там. RFTV не изменяет разъёмы и каналы.")
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun readRamMemory(): RamCleanupPolicy.Memory {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        return RamCleanupPolicy.Memory(memory.totalMem, memory.availMem)
    }

    private fun readRamForDisplay(): RamCleanupPolicy.Memory =
        runCatching(ramMemoryReader).getOrElse { RamCleanupPolicy.Memory(0L, 0L) }

    private fun requestRamDisplay(overlay: View) {
        val generation = ++ramDisplayGeneration
        if (ramCleanupInFlight || activityDestroyed || isFinishing || isDestroyed) return
        overlay.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                if (generation == ramDisplayGeneration) ramDisplayGeneration++
                view.removeOnAttachStateChangeListener(this)
            }
        })
        tvManagerExecutor.execute {
            if (generation != ramDisplayGeneration || activityDestroyed) return@execute
            val measurement = readRamForDisplay()
            handler.post {
                if (generation != ramDisplayGeneration || activityDestroyed || isFinishing || isDestroyed ||
                    ramCleanupInFlight || root.findViewWithTag<View>("rftv-control-center") !== overlay) return@post
                updateRamTile(measurement, false)
            }
        }
    }

    private fun ramTitle(memory: RamCleanupPolicy.Memory) =
        if (memory.hasValidMeasurement) "RAM · ${memory.usedPercent}%" else "RAM · —"

    private fun ramDescription(memory: RamCleanupPolicy.Memory, busy: Boolean): String {
        val detail = if (memory.hasValidMeasurement)
            "${formatBytes(memory.usedBytes)} из ${formatBytes(memory.totalBytes)}."
        else "Данные о памяти недоступны."
        return "${ramTitle(memory)}. $detail " + if (busy) "Очистка…" else "Очистить память"
    }

    private fun updateRamTile(memory: RamCleanupPolicy.Memory, busy: Boolean) {
        lastRamDisplayMeasurement = memory
        val tile = root.findViewWithTag<LinearLayout>("control-center-ram") ?: return
        val labels = tile.getChildAt(1) as? LinearLayout ?: return
        labels.findViewWithTag<TextView>("metric")?.text = ramTitle(memory)
        labels.findViewWithTag<TextView>("subtitle")?.text = if (busy) "Очистка…" else "Очистить"
        (labels.getChildAt(2) as? android.widget.ProgressBar)?.apply {
            progress = memory.usedPercent
            visibility = if (memory.hasValidMeasurement) View.VISIBLE else View.INVISIBLE
        }
        tile.contentDescription = ramDescription(memory, busy)
    }

    private fun startRamCleanup() {
        if (ramCleanupInFlight || activityDestroyed || isFinishing || isDestroyed) return
        ramCleanupInFlight = true
        ramDisplayGeneration++
        updateRamTile(lastRamDisplayMeasurement, true)
        if (ramShouldReconnect()) {
            // Explicit click only; re-use an existing granted identity, never request pairing here.
            val requestingOverlay = root.findViewWithTag<View>("rftv-control-center")
            startAdbAttempt(onComplete = { ready ->
                if (ready && requestingOverlay != null &&
                    root.findViewWithTag<View>("rftv-control-center") === requestingOverlay && hasWindowFocus()) {
                    runRamCleanup()
                } else {
                    ramCleanupInFlight = false
                    updateRamTile(lastRamDisplayMeasurement, false)
                    if (!ready && root.findViewWithTag<View>("rftv-control-center") === requestingOverlay) {
                        Toast.makeText(this, "Для очистки памяти подключи ADB в настройках ТВ-менеджера.", Toast.LENGTH_LONG).show()
                    }
                }
            }) { if (Build.VERSION.SDK_INT < 30) legacyAdbConnect() else localAdbShellBridge.connectAvailable() }
            return
        }
        runRamCleanup()
    }

    private fun runRamCleanup() {
        // Serialize with TV Manager operations, never block the remote/UI thread.
        tvManagerExecutor.execute {
            val result = RamCleanupPolicy.run(ramMemoryReader, ramCleanupOperation) {
                Thread.sleep(500) // Allow Android to settle after clearing cached processes.
            }
            runOnUiThread {
                ramCleanupInFlight = false
                if (activityDestroyed || isFinishing || isDestroyed) return@runOnUiThread
                updateRamTile(result.after ?: RamCleanupPolicy.Memory(0L, 0L), false)
                if (root.findViewWithTag<View>("rftv-control-center") == null) return@runOnUiThread
                val delta = result.deltaBytes
                val message = when (result.outcome) {
                    RamCleanupPolicy.Outcome.NO_ACCESS -> "Для очистки памяти подключи ADB в настройках ТВ-менеджера."
                    RamCleanupPolicy.Outcome.FAILED -> "Не удалось очистить память. Проверь доступ ADB."
                    RamCleanupPolicy.Outcome.COMPLETED -> when {
                        delta == null -> "Очистка выполнена. RAM не удалось измерить."
                        delta > 0L -> "Доступно на ${if (delta < 1024L * 1024L) "< 1 МБ" else "${delta / (1024L * 1024L)} МБ"} больше после очистки."
                        else -> "Очистка выполнена. Доступная память не увеличилась."
                    }
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openBluetoothPairing() {
        when (BluetoothSettingsRouter.open(this)) {
            BluetoothSettingsRoutePolicy.Result.PAIRING -> Unit
            BluetoothSettingsRoutePolicy.Result.GENERAL_SETTINGS ->
                Toast.makeText(this, "Открой «Пульты и аксессуары» или Bluetooth в настройках ТВ.", Toast.LENGTH_LONG).show()
            BluetoothSettingsRoutePolicy.Result.UNAVAILABLE ->
                Toast.makeText(this, "Не удалось открыть Bluetooth. Используй системные настройки ТВ.", Toast.LENGTH_LONG).show()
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
            enabled == false -> "Системная заставка выключена; прошивка ТВ может управлять ей отдельно"
            enabled == true && isRftvDreamSelected() -> "В настройках ТВ выбрана RFTV"
            enabled == true && configured.isNotBlank() -> "В настройках ТВ выбрана другая заставка"
            else -> "Телевизор не сообщает, какая системная заставка выбрана"
        }
        val modeLabel = if (screensaverMode == ScreensaverDisplayPolicy.MODE_SYSTEM) {
            "Выбрано в RFTV: заставка телевизора"
        } else {
            "Выбрано в RFTV: заставка RFTV"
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
        // Selecting a mode changes RFTV only. Opening a separate OEM Activity
        // is an explicit action below; selecting a mode must not leave this section.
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
        cancelInputSourceRequest()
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


    private fun showFirstRunSetup() {
        showPanel(FirstRunSetupPolicy.TITLE, fullScreen = true, compactHeader = true,
            preferredFocusTag = "first-run-city") { body ->
            body.addView(tvNote("RFTV не изменяет приложения телевизора при установке. Выбери город и главный экран или пропусти эти шаги."))
            fun add(view: View) = body.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            add(controlTile("1. Выбрать город", "Погода на главном экране и заставке") {
                showWeatherCitySearchDialog()
            }.apply { tag = "first-run-city" })
            body.addView(tvNote("").apply { tag = "first-run-city-status" })
            add(controlTile("2. Сделать RFTV главным экраном", "Подтвердить системный выбор") {
                openHomeLauncherSettings(preferRoleRequest = true)
            }.apply { tag = "first-run-home" })
            body.addView(tvNote("").apply { tag = "first-run-home-status" })
            add(controlTile("Начать пользоваться", "Пропустить оставшиеся шаги") {
                showHome()
            }.apply { tag = "first-run-finish" })
            body.addView(tvNote("Сначала проверь кнопку «Домой», привычные приложения, телеканалы и HDMI. Очистка не нужна для работы RFTV. Инструкции — в настройках."))
        }
        root.setBackgroundColor(RftvDesignSystem.ColorTokens.HOME_BACKDROP)
        refreshFirstRunSummary()
    }

    private fun refreshFirstRunSummary() {
        if (!::root.isInitialized || activePanelTitle != FirstRunSetupPolicy.TITLE) return
        val selectedCity = RftvWeatherRepository.selectedLocation(this)
        root.findViewWithTag<TextView>("first-run-city-status")?.text =
            if (selectedCity.isConfigured) "Город погоды: " + selectedCity.name else "Город пока не выбран."
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val selected = runCatching {
            val installed = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }.toSet()
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeIf { it in installed }
        }.getOrNull()
        root.findViewWithTag<TextView>("first-run-home-status")?.text = when (selected) {
            packageName -> "Android сообщает, что RFTV выбран. Нажми Home на пульте, чтобы проверить."
            null -> "Статус главного экрана неизвестен. Выбор зависит от прошивки ТВ."
            else -> "Сейчас выбран другой главный экран. Выбор выполняется в настройках ТВ."
        }
    }

    private fun addWeatherSettings(body: LinearLayout) {
        val selected = RftvWeatherRepository.selectedLocation(this)
        body.addView(sectionLabel("ПОГОДА"))
        body.addView(infoCard("ТЕКУЩИЙ ГОРОД", selected.name,
            "Город для погоды на главном экране и в заставке RFTV."))
        body.addView(controlTile("Выбрать город", "Найти населённый пункт вручную") {
            showWeatherCitySearchDialog()
        }.apply { tag = "system-weather-city" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(controlTile("Определить город автоматически", "Разово, с разрешения Android") {
            requestWeatherLocationPermission()
        }.apply { tag = "system-weather-location" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        if (selected.isConfigured) body.addView(controlTile("Обновить погоду", "Загрузить данные для выбранного города") {
            refreshSelectedWeather()
        }.apply { tag = "system-weather-refresh" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

    }

    private fun addSystemSettings(body: LinearLayout) {
        body.addView(sectionLabel("ГЛАВНЫЙ ЭКРАН"))
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val currentHome = runCatching {
            val installed = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }.toSet()
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.takeIf { it.activityInfo?.packageName in installed }
        }.getOrNull()
        val isRftvHome = currentHome?.activityInfo?.packageName == packageName
        val currentLabel = currentHome?.let { runCatching { it.loadLabel(packageManager).toString() }.getOrNull() }
        body.addView(controlTile(if (isRftvHome) "Изменить главный экран" else "Сделать RFTV главным экраном",
            when {
                isRftvHome -> "Android сообщает, что RFTV выбран. Проверь кнопку Home. Можно вернуть прежний экран."
                !currentLabel.isNullOrBlank() -> "Сейчас выбран: $currentLabel"
                else -> SettingsNavigationSpec.homeChoiceWithoutDefault
            }) {
            openHomeLauncherSettings(preferRoleRequest = true)
        }.apply { tag = "system-home-picker" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(tvNote("После выбора нажми «Домой» на пульте. Если открывается прежний экран, попробуй перехват ниже. После обновления ТВ может снова предложить выбор."))
        body.addView(controlTile("Перехват кнопки Home", HomeCompatibility.summary(this)) {
            showHomeCompatibilityDialog()
        }.apply { tag = "system-home-compatibility" },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        body.addView(controlTile("Вернуть штатный лаунчер",
            "Выключить перехват Home и вернуть системный главный экран. Настройки RFTV сохранятся.") {
            if (!homeAssignmentInFlight) confirmStockHomeReturn { returnToStockHome() }
        }.apply { tag = "system-home-return-stock" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    }

    private fun showLauncherHelp(tvManager: Boolean) {
        val title = if (tvManager) LauncherHelpText.TV_TITLE else LauncherHelpText.LAUNCHER_TITLE
        showPanel(title, fullScreen = true, compactHeader = true) { body ->
            val steps = if (tvManager) LauncherHelpText.tvManagerSteps else LauncherHelpText.launcherSteps
            steps.forEachIndexed { index, step ->
                body.addView(infoCard("ШАГ ${index + 1}", step.title, step.text),
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
        }
    }

    private val homeAssignmentController by lazy { HomeAssignmentController(this, localAdbShellBridge) }
    private var homeAssignmentInFlight = false

    internal fun confirmStockHomeReturn(onConfirm: () -> Unit): android.app.AlertDialog =
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Вернуть штатный лаунчер?")
            .setMessage("Перехват Home будет выключен. Вернём штатный главный экран, если ТВ разрешает это сделать. При необходимости Android предложит выбрать его вручную. Обои, ярлыки, настройки RFTV и приложения ТВ сохранятся.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Вернуть") { _, _ -> onConfirm() }
            .create().showWithSafeTvConsent()

    private fun returnToStockHome() {
        if (homeAssignmentInFlight) return
        if (!HomeCompatibility.disarmForStockReturn(this)) {
            Toast.makeText(this, "Не удалось сохранить выключение перехвата. Проверь разрешение ТВ.", Toast.LENGTH_LONG).show()
            return
        }
        // No package-state modifications. If stock already owns HOME, simply return to it.
        fun completeIfStock(): Boolean {
            val stock = HomeCompatibility.resolvedStockHome(this) ?: return false
            homeAssignmentController.reconcileStockReturn(stock.component)
            refreshSettingsDetail()
            return runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(stock.component))
                Toast.makeText(this, "Штатный главный экран выбран. Проверь кнопку Home.", Toast.LENGTH_LONG).show()
                true
            }.getOrDefault(false)
        }
        fun openNative() {
            refreshSettingsDetail()
            Toast.makeText(this, "Перехват выключен. Выбери штатный лаунчер в настройках ТВ.", Toast.LENGTH_LONG).show()
            openHomeLauncherSettings(returnToStock = true)
        }
        if (completeIfStock()) return
        // Android 9 and earlier allow clearing our own preferred activities.
        // On newer versions HOME is a system role; do not pretend clearing it works.
        if (android.os.Build.VERSION.SDK_INT <= 28 && HomeCompatibility.isRftvHome(this)) {
            @Suppress("DEPRECATION")
            runCatching { packageManager.clearPackagePreferredActivities(packageName) }
            if (completeIfStock()) return
        }
        val candidates = HomeCompatibility.stockCandidates(this)
        val recorded = homeAssignmentController.previous()?.takeIf { homeAssignmentController.sameFirmware() }
        val candidate = if (recorded != null) candidates.singleOrNull { it.component.flattenToString() == recorded }
            else candidates.singleOrNull()
        if (!HomeCompatibility.isRftvHome(this) || candidate == null || !verifiedAdbAccessReady()) {
            openNative()
            return
        }
        // Use existing verified access only. The system owner and candidate
        // must still match exactly when the shell transaction starts.
        val expected = candidate.component.flattenToString()
        homeAssignmentInFlight = true
        tvManagerExecutor.execute {
            val result = homeAssignmentController.returnToStock(expected)
            handler.post {
                homeAssignmentInFlight = false
                if (activityDestroyed || isFinishing || isDestroyed || page != "panel" ||
                    root.findViewWithTag<View>("system-home-return-stock") == null) return@post
                if (result != HomeAssignmentPolicy.Outcome.RESTORED || !completeIfStock()) openNative()
            }
        }
    }

    private fun showVerifiedHomeAssignmentDialog(restore: Boolean) {
        if (homeAssignmentInFlight) return
        if (!verifiedAdbAccessReady()) {
            RftvDialogThemePolicy.builder(this, isDarkTheme())
                .setTitle("Нужен доступ ТВ-менеджера")
                .setMessage("Сначала открой ТВ-менеджер → Доступ к очистке и получи разрешение. Затем вернись сюда. Мы изменим только выбор главного экрана, не отключая приложения.")
                .setPositiveButton("Понятно", null).show()
            return
        }
        val origin = root.findViewWithTag<View>("system-home-compatibility")
        homeAssignmentInFlight = true
        tvManagerExecutor.execute {
            val current = homeAssignmentController.current()
            val previous = homeAssignmentController.previous()
            val restoreable = homeAssignmentController.sameFirmware()
            handler.post {
                homeAssignmentInFlight = false
                if (activityDestroyed || isFinishing || isDestroyed || origin?.isAttachedToWindow != true) return@post
                val blocked = when {
                    current == null -> "ТВ не сообщил, какой главный экран выбран. Ничего не изменено."
                    restore && (previous == null || !restoreable) -> "Прежний экран не подтверждён для этой прошивки. Выбери его в системных настройках."
                    !restore && previous != null -> "Сначала проверь или верни прежний главный экран."
                    !restore && current == homeAssignmentController.own -> "Android уже подтверждает RFTV. Если кнопка Home ведёт не туда, попробуй резервный режим совместимости."
                    else -> null
                }
                if (blocked != null) {
                    RftvDialogThemePolicy.builder(this, isDarkTheme()).setTitle("Главный экран")
                        .setMessage(blocked).setPositiveButton("Понятно", null).show()
                    return@post
                }
                val expected = if (restore) previous!! else current!!
                val label = homeAssignmentController.label(expected)
                confirmHomePreferenceChange(restore, label) {
                    if (homeAssignmentInFlight || !verifiedAdbAccessReady()) return@confirmHomePreferenceChange
                    homeAssignmentInFlight = true
                    tvManagerExecutor.execute {
                        val result = if (restore) homeAssignmentController.restore(expected)
                            else homeAssignmentController.assign(expected)
                        handler.post {
                            homeAssignmentInFlight = false
                            if (activityDestroyed || isFinishing || isDestroyed) return@post
                            val message = when (result) {
                                HomeAssignmentPolicy.Outcome.APPLIED -> "Android подтверждает RFTV. Проверь кнопку Home с пульта."
                                HomeAssignmentPolicy.Outcome.RESTORED -> "Прежний главный экран подтверждён."
                                HomeAssignmentPolicy.Outcome.ALREADY_SELECTED -> "RFTV уже выбран. Проверь кнопку Home."
                                HomeAssignmentPolicy.Outcome.UNCHANGED -> "Прошивка оставила прежний выбор. Приложения не изменены."
                                HomeAssignmentPolicy.Outcome.EXTERNAL_CHANGE -> "Выбор изменился независимо. RFTV не будет его перезаписывать."
                                HomeAssignmentPolicy.Outcome.UNVERIFIED -> "Результат не подтверждён. Проверь доступ и системный выбор; запись для восстановления сохранена, если была создана."
                                else -> "Операция недоступна на этой прошивке. Используй системный выбор."
                            }
                            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                            if (origin?.isAttachedToWindow == true) refreshSettingsDetail()
                        }
                    }
                }
            }
        }
    }

    internal fun confirmHomePreferenceChange(restore: Boolean, label: String, onConfirm: () -> Unit): android.app.AlertDialog =
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle(if (restore) "Вернуть прежний экран?" else "Назначить RFTV?")
            .setMessage(if (restore) "Вернуть $label. Приложения останутся как есть."
                else "Сейчас главный экран: $label. Сохраним этот выбор для отката и попросим Android назначить RFTV. Приложения не отключаются. Если прошивка не позволяет точно восстановить прежний экран, ничего не изменим.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton(if (restore) "Вернуть" else "Назначить") { _, _ -> onConfirm() }
            .create().showWithSafeTvConsent()

    internal fun confirmHomeCompatibilityEnable(onConfirm: () -> Unit): android.app.AlertDialog =
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Включить перехват кнопки Home?")
            .setMessage("Если телевизор открывает штатный главный экран, RFTV попробует вернуться на передний план. Остальные кнопки пульта не перехватываются. Приложения не отключаются. В специальных возможностях ТВ включи «RFTV — кнопка Home»." + HomeCompatibility.lastFailureGuidance())
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Продолжить") { _, _ -> onConfirm() }
            .create().showWithSafeTvConsent()

    private fun showHomeCompatibilityDialog() {
        val selected = HomeCompatibility.selected(this)
        if (selected != null) {
            val setup = HomeCompatibility.setupState(this)
            RftvDialogThemePolicy.builder(this, isDarkTheme())
                .setTitle("Перехват кнопки Home")
                .setMessage(HomeCompatibility.summary(this, setup) + "\n\n" + setup.guidance() +
                    "\n\n" + HomeCompatibility.diagnosticSummary(this, setup))
                .setNegativeButton("Закрыть", null)
                .setPositiveButton("Выключить") { _, _ ->
                    HomeCompatibility.clear(this)
                    refreshSettingsDetail()
                }
                .setNeutralButton("Настройки ТВ") { _, _ -> openHomeCompatibilityPermission(generalOnly = true) }
                .show()
            return
        }
        val candidate = HomeCompatibility.automaticCandidate(this)
        if (candidate == null) {
            RftvDialogThemePolicy.builder(this, isDarkTheme()).setTitle("Перехват пока недоступен")
                .setMessage("Не удалось однозначно определить безопасный штатный главный экран. Приложения ТВ не изменены.\n\n" + HomeCompatibility.diagnosticSummary(this))
                .setPositiveButton("Понятно", null).show()
            return
        }
        confirmHomeCompatibilityEnable {
            if (HomeCompatibility.arm(this, candidate.component)) {
                refreshSettingsDetail()
                openHomeCompatibilityPermission()
            } else Toast.makeText(this, "Не удалось подтвердить штатный экран.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openHomeCompatibilityPermission(generalOnly: Boolean = false) {
        returningFromHomeSettings = true
        val route = HomePermissionSettingsRouter.open(this, generalOnly)
        when (route) {
            HomePermissionSettingsRoutePolicy.Result.ACCESSIBILITY -> Unit
            HomePermissionSettingsRoutePolicy.Result.GENERAL_SETTINGS -> Toast.makeText(this,
                "Настройки устройства (или Система) → Специальные возможности → RFTV — кнопка Home.",
                Toast.LENGTH_LONG).show()
            HomePermissionSettingsRoutePolicy.Result.UNAVAILABLE -> {
                returningFromHomeSettings = false
                RftvDialogThemePolicy.builder(this, isDarkTheme())
                    .setTitle("Открой настройки ТВ вручную")
                    .setMessage("ТВ не открыл экран разрешения. Нажми кнопку настроек на пульте, затем Настройки устройства (или Система) → Специальные возможности → RFTV — кнопка Home. Если службы нет или включение запрещено, перехват пока недоступен. Ничего не включено автоматически.")
                    .setPositiveButton("Понятно", null).show()
            }
        }
    }

    private fun showWeatherCitySearchDialog() {
        val fromFirstRun = activePanelTitle == FirstRunSetupPolicy.TITLE
        val entryTag = if (fromFirstRun) "first-run-city" else "system-weather-city"
        val entry = root.findViewWithTag<View>(entryTag) ?: return
        val generation = ++weatherCitySearchGeneration
        fun currentSearch(): Boolean = generation == weatherCitySearchGeneration &&
            !activityDestroyed && !isFinishing && !isDestroyed && page == "panel" &&
            entry.isAttachedToWindow && entry.isShown && root.findViewWithTag<View>(entryTag) === entry &&
            (if (fromFirstRun) activePanelTitle == FirstRunSetupPolicy.TITLE
             else settingsNavigationActive && settingsHubVisible &&
                 SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.SCREENSAVER_WEATHER)
        val input = android.widget.EditText(this).apply {
            hint = "Например, Екатеринбург"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        }
        val dialog = RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Выбрать город")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Найти", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = input.text?.toString()?.trim().orEmpty()
                if (query.length !in 2..80) {
                    input.error = "Введи название города (от 2 до 80 символов)"
                    return@setOnClickListener
                }
                dialog.dismiss()
                val appContext = applicationContext
                weatherLocationExecutor.execute {
                    if (generation != weatherCitySearchGeneration) return@execute
                    val results = try { RftvWeatherRepository.searchLocations(appContext, query) }
                    catch (error: Exception) {
                        Log.w("RFTVWeather", "City search failed", error)
                        emptyList()
                    }
                    handler.post {
                        if (!currentSearch()) return@post
                        if (results.isEmpty()) {
                            Toast.makeText(this, "Город не найден или нет подключения", Toast.LENGTH_LONG).show()
                            return@post
                        }
                        RftvDialogThemePolicy.builder(this, isDarkTheme())
                            .setTitle("Выбери населённый пункт")
                            .setItems(results.map { it.name }.toTypedArray()) { _, index ->
                                if (currentSearch()) results.getOrNull(index)?.let { applyWeatherLocation(it) }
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

    internal fun saveWeatherLocationAndRefresh(location: RftvWeatherRepository.Location) {
        val appContext = applicationContext
        if (activityDestroyed) return
        try {
            weatherLocationExecutor.execute {
                val saved = RftvWeatherRepository.setLocation(appContext, location)
                handler.post preferenceResult@ {
                    if (activityDestroyed || isFinishing) return@preferenceResult
                    if (!saved) {
                        Toast.makeText(this, "Не удалось сохранить город", Toast.LENGTH_LONG).show()
                        return@preferenceResult
                    }
                    if (RftvWeatherRepository.selectedLocation(this) != location) return@preferenceResult
                    homeWeatherTextSafeUpdate(RftvWeatherRepository.cached(this), location.name, loading = true)
                    Toast.makeText(this, "Город погоды: " + location.name, Toast.LENGTH_SHORT).show()
                    if (activePanelTitle == FirstRunSetupPolicy.TITLE) refreshFirstRunSummary()
                    if (settingsNavigationActive && settingsHubVisible && SettingsNavigationSpec.sections.getOrNull(settingsSelectedIndex) == SettingsNavigationSpec.Section.SCREENSAVER_WEATHER) {
                        settingsReturnFocusTag = "system-weather-city"
                        refreshSettingsDetail()
                    }
                    // Preference feedback is delivered before joining the serial
                    // weather worker. Older pending refreshes must not repopulate
                    // a cache for a city the viewer has already replaced.
                    networkExecutor.execute forecastRefresh@ {
                        if (RftvWeatherRepository.selectedLocation(appContext) != location) return@forecastRefresh
                        ScreensaverDashboardRepository.invalidateWeather(appContext)
                        if (RftvWeatherRepository.selectedLocation(appContext) != location) return@forecastRefresh
                        val snapshot = try {
                            RftvWeatherRepository.load(appContext, force = true)
                        } catch (error: Exception) {
                            Log.w("RFTVWeather", "Weather refresh after location change failed", error)
                            null
                        }
                        handler.post forecastResult@ {
                            if (activityDestroyed || isFinishing || RftvWeatherRepository.selectedLocation(this) != location) return@forecastResult
                            homeWeatherTextSafeUpdate(snapshot ?: RftvWeatherRepository.cached(this), location.name)
                        }
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // The outgoing Activity may already have shut its workers down.
        }
    }

    private fun homeWeatherTextSafeUpdate(
        candidate: RftvWeatherRepository.Snapshot?, fallbackName: String, loading: Boolean = false
    ) {
        if (!::homeWeatherText.isInitialized || page != "home") return
        val pill = root.findViewWithTag<View>("rftv-home-weather-pill") ?: return
        val location = RftvWeatherRepository.selectedLocation(this)
        val snapshot = candidate?.takeIf { RftvWeatherRepository.cacheMatchesLocation(it.locationKey, location.key) }
        val city = RftvWeatherRepository.shortPlace(snapshot?.place ?: fallbackName)
        val unavailable = when {
            !location.isConfigured -> "Выбрать город"
            loading -> "Получаем погоду…"
            else -> "Погода временно недоступна"
        }
        val fullStatus = snapshot?.let { "${it.temperature}° · ${RftvWeatherRepository.weatherDescription(it.code)}" }
            ?: unavailable
        val compactStatus = when (snapshot?.code) {
            1 -> "${snapshot.temperature}° · Почти ясно"
            2 -> "${snapshot.temperature}° · Перем. облачность"
            else -> fullStatus
        }
        homeWeatherCity.text = city
        homeWeatherText.text = compactStatus
        pill.contentDescription = if (location.isConfigured) "Погода. $city. $fullStatus. OK — прогноз"
            else "Погода. Город не выбран. OK — выбрать город"
        root.findViewWithTag<RftvWeatherIconView>("rftv-home-weather-icon")?.setWeatherCode(snapshot?.code)
    }

    private fun refreshSelectedWeather() {
        val appContext = applicationContext
        val location = RftvWeatherRepository.selectedLocation(this)
        if (!location.isConfigured) return
        networkExecutor.execute {
            if (RftvWeatherRepository.selectedLocation(appContext) != location) return@execute
            val result = try { RftvWeatherRepository.loadResult(appContext, force = true) }
            catch (error: Exception) {
                Log.w("RFTVWeather", "Manual weather refresh failed", error)
                null
            }
            handler.post {
                if (activityDestroyed || isFinishing) return@post
                if (RftvWeatherRepository.selectedLocation(this) != location) return@post
                val current = result?.takeIf { RftvWeatherRepository.cacheMatchesLocation(it.snapshot.locationKey, location.key) }
                val visible = current?.snapshot ?: RftvWeatherRepository.cached(this)
                homeWeatherTextSafeUpdate(visible, location.name)
                val message = when {
                    current?.refreshed == true -> "Погода обновлена"
                    visible != null -> "Не удалось обновить · показан сохранённый прогноз"
                    else -> "Не удалось обновить погоду"
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var returningFromHomeSettings = false
    private var returningFromStockSettings = false

    private fun openHomeLauncherSettings(preferRoleRequest: Boolean = false, returnToStock: Boolean = false) {
        fun requestHomeRole(): Boolean {
            val intent = HomeRoleRequestPolicy.requestIntent(this) ?: return false
            return try {
                // Android's permission controller asks the viewer. Never choose
                // HOME silently or infer success from launching this screen.
                returningFromHomeSettings = true
                startActivityForResult(intent, 7402)
                true
            } catch (error: Exception) {
                returningFromHomeSettings = false
                Log.w("RFTVSettings", "System HOME role request unavailable", error)
                false
            }
        }
        if (!returnToStock && preferRoleRequest && requestHomeRole()) return
        fun open(intent: Intent): Boolean = try {
            // StarOS exposes these settings actions via an intentionally empty activity.
            val resolved = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            if (SettingsNavigationSpec.isEmptySettingsStub(resolved?.name)) {
                Log.i("RFTVSettings", "Ignoring empty settings stub: ${intent.action}")
                false
            } else {
                // Some OEM firmware does not expose a matching query result even
                // though the settings activity accepts the implicit intent.
                returningFromHomeSettings = true
                returningFromStockSettings = returnToStock
                startActivity(intent)
                true
            }
        } catch (error: Exception) {
            returningFromHomeSettings = false
            returningFromStockSettings = false
            Log.w("RFTVSettings", "HOME settings intent unavailable", error)
            false
        }
        for (intent in listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")
        )) {
            if (open(intent)) return
        }
        if (!returnToStock && !preferRoleRequest && requestHomeRole()) return

        // Do not simulate HOME, launch a one-time chooser as if it set defaults,
        // clear another app's defaults, or disable the original launcher.
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val currentHome = runCatching {
            val installed = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }.toSet()
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeIf { it in installed }
        }.getOrNull()
        val currentHomeLabel = currentHome?.let { id ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(id, 0)).toString() }
                .getOrNull()?.takeUnless { it.isBlank() || it == id }
        }
        val dialog = RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle(if (returnToStock) "Вернуть штатный лаунчер" else "Выбор главного экрана")
            .setMessage(if (returnToStock) "Перехват RFTV выключен, но прошивка не предоставила системный выбор главного экрана. Открой настройки ТВ, найди приложения по умолчанию или карточку RFTV и очисти выбор по умолчанию, если он доступен. Затем нажми Home и выбери штатный лаунчер."
                else SettingsNavigationSpec.homeChoiceFallbackMessage(currentHome != null, currentHomeLabel))
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Настройки ТВ") { _, _ ->
                if (!open(Intent(Settings.ACTION_SETTINGS))) {
                    Toast.makeText(this, "Настройки ТВ недоступны из приложения.", Toast.LENGTH_LONG).show()
                }
            }
        val detailsPackage = if (returnToStock) packageName else currentHome
        if (detailsPackage != null) dialog.setNeutralButton(if (returnToStock) "Карточка RFTV" else "Карточка лаунчера") { _, _ ->
            if (!open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$detailsPackage")))) {
                Toast.makeText(this, "Карточка недоступна. Открой настройки ТВ вручную.", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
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
        body.addView(sectionLabel("ОБНОВЛЕНИЯ"))
        val status = TextView(this).apply {
            text = otaUpdateCoordinator.status
            tag = "ota-status"
            textSize = sp(RftvDesignSystem.Size.OTA_STATUS_SP)
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isFocusable = false
        }
        body.addView(status)
        val progress = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            this.progress = otaUpdateCoordinator.progress
        }
        body.addView(progress, LinearLayout.LayoutParams(-1, dp(12)).apply { bottomMargin = dp(12) })
        val updateButton = glassButton("Скачать и установить обновление") {
            otaUpdateCoordinator.downloadLatestAndInstall(status, progress)
        }.apply {
            tag = "ota-install"
            isEnabled = false
            alpha = 0.55f
        }
        otaUpdateCoordinator.bind(status, updateButton, progress)
        body.addView(updateButton, LinearLayout.LayoutParams(-1, dp(54)))
        body.addView(glassButton("Проверить обновления") {
            otaUpdateCoordinator.checkForUpdates(status, updateButton)
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        body.addView(sectionLabel("О ПРОЕКТЕ"))
        body.addView(infoCard("RFTV LAUNCHER",
            if (tvManagerTechnicalUi()) "Версия $installedVersion · build $installedCode" else "Версия $installedVersion",
            if (tvManagerTechnicalUi()) "Android TV · package $packageName" else "Лаунчер для Android TV и Google TV."))
        body.addView(glassButton("История обновлений") {
            val releases = "https://github.com/gonscharovd/rftv-launcher/releases"
            val url = prefs.getString("ota_release_url", null)?.takeIf { it.startsWith("$releases/tag/") } ?: releases
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: RuntimeException) {
                status.text = "ТВ не смог открыть браузер. Проверить обновления можно прямо здесь."
            }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        body.addView(glassButton("Приватность и обратная связь") {
            val reportUrl = "https://github.com/gonscharovd/rftv-launcher/issues"
            RftvDialogThemePolicy.builder(this, isDarkTheme())
                .setTitle("Приватность")
                .setMessage(
                    "Настройки, список приложений и журнал очистки хранятся на телевизоре. " +
                        "RFTV не прикладывает их к обращениям.\n\n" +
                        "Для погоды выбранный город или координаты передаются погодным сервисам. " +
                        "Геолокация запрашивается только по твоему действию. Новости, курсы валют и обновления используют интернет.\n\n" +
                        "Сообщить об ошибке можно добровольно на GitHub. Не добавляй личные данные, ключи ADB или полные журналы."
                )
                .setNegativeButton("Закрыть", null)
                .setPositiveButton("Сообщить") { _, _ ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reportUrl)))
                    } catch (_: RuntimeException) {
                        RftvDialogThemePolicy.builder(this, isDarkTheme())
                            .setTitle("Сообщить об ошибке")
                            .setMessage("Открой на телефоне или компьютере:\n$reportUrl")
                            .setPositiveButton("Закрыть", null)
                            .show()
                    }
                }
                .show()
        }.apply { tag = "rftv-privacy-support" },
            LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        otaUpdateCoordinator.checkForUpdates(status, updateButton)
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
        if (::otaUpdateCoordinator.isInitialized) otaUpdateCoordinator.clearBindings()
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
        fun navDp(value: Int): Int = dp(RftvDesignSystem.settingsNavigationChromeDp(value, launcherScalePercent))
        val sidebar = LinearLayout(this).apply {
            tag = "rftv-settings-sidebar"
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
            setPadding(navDp(8), navDp(4), navDp(8), navDp(8))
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
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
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
        val sections = SettingsNavigationSpec.sections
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
            minimumHeight = dp(68)
        }

        val navigationPaint = SettingsNavigationPaintCache()
        fun refreshNavigation() {
            navItems.forEachIndexed { index, item ->
                val focused = item.hasFocus()
                val selected = index == selectedIndex
                val dark = isDarkTheme()
                if (!navigationPaint.shouldPaint(index, focused, selected, dark, launcherScalePercent)) return@forEachIndexed
                item.background = RftvDesignSystem.settingsNavigationSurface(this, focused, selected, dark)
                val iconBox = item.getChildAt(0) as FrameLayout
                val icon = iconBox.getChildAt(0) as RftvControlIconView
                val label = item.getChildAt(1) as TextView
                iconBox.background = RftvDesignSystem.settingsNavIconSurface(this, focused, dark)
                icon.setTint(RftvDesignSystem.settingsNavigationTextColor(dark, focused, selected, icon = true))
                label.setTextColor(RftvDesignSystem.settingsNavigationTextColor(dark, focused, selected, icon = false))
            }
        }
        fun renderSection(index: Int) {
            if (selectedIndex != index) {
                if (sections.getOrNull(selectedIndex) == SettingsNavigationSpec.Section.APPEARANCE)
                    cancelThumbnailTasks()
                invalidateManualDisplay()
                settingsReturnFocusTag = null
                settingsDetailScrollY = 0
                detailScroll.scrollTo(0, 0)
            }
            selectedIndex = index.coerceIn(0, sections.lastIndex)
            settingsSelectedIndex = selectedIndex
            refreshNavigation()
            screensaverModeStatusView = null
            detail.removeAllViews()
            header.visibility = View.GONE
            when (sections[selectedIndex]) {
                SettingsNavigationSpec.Section.APPEARANCE -> addWallpaperSettings(detail)
                SettingsNavigationSpec.Section.SCREENSAVER_WEATHER -> {
                    addScreensaverSettings(detail)
                    addWeatherSettings(detail)
                }
                SettingsNavigationSpec.Section.APPLICATIONS -> {
                    detail.addView(nestedSettingsTile(
                        "rftv-settings-add-dock-shortcuts",
                        "Добавить на главный экран",
                        "Приложения и источник сигнала"
                    ) { showAddDockShortcuts() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_APP_CATALOG,
                        "Все приложения",
                        "Просмотреть и управлять установленными приложениями"
                    ) { showInstalledAppsTable() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_HIDDEN_APPS,
                        "Скрытые приложения",
                        "Вернуть скрытые приложения"
                    ) { showHiddenAppsPage() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(tvNote("Удерживай OK на ярлыке, чтобы переместить или убрать его. Удерживай OK на «Все приложения», чтобы добавить ярлыки.").apply {
                        tag = "rftv-shortcut-help"
                        isFocusable = false
                    })
                }
                SettingsNavigationSpec.Section.TV_MANAGER -> {
                    detail.addView(tvNote(LauncherHelpText.managerIntro).apply { tag = "tv-manager-intro" })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS,
                        "Доступ к очистке",
                        if (verifiedAdbAccessReady()) "Доступ получен" else "Без доступа можно только смотреть список"
                    ) { showTvManagerSettings(mode = ManagerSettingsMode.ACCESS) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_CLEANUP,
                        "Автоматическая очистка",
                        "Только проверенные для этой прошивки приложения"
                    ) { showTvAutomaticCleanup() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_DISABLED,
                        "Ручная очистка",
                        "Посмотреть цвета и выбрать приложения"
                    ) { openManualInventoryFromSettings() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_RECOVERY,
                        "Восстановить приложения",
                        "Отменить изменения RFTV, если что-то перестало работать"
                    ) { showTvManagerSettings(mode = ManagerSettingsMode.RECOVERY) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_DEVICE_INFO,
                        "Информация о телевизоре",
                        "Модель, прошивка, память и количество приложений"
                    ) { showTvDeviceInfo() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_TV_HELP,
                        LauncherHelpText.TV_TITLE,
                        "Доступ, цвета, очистка и восстановление"
                    ) { showLauncherHelp(tvManager = true) }, LinearLayout.LayoutParams(-1, -2))
                }
                SettingsNavigationSpec.Section.ABOUT -> {
                    addSystemSettings(detail)
                    detail.addView(nestedSettingsTile(
                        SettingsNavigationSpec.RETURN_LAUNCHER_HELP,
                        LauncherHelpText.LAUNCHER_TITLE,
                        "Пульт, приложения, источники и главный экран"
                    ) { showLauncherHelp(tvManager = false) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    addAboutSystemSettings(detail)
                }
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
                tag = "settings-nav-${section.name}"
                contentDescription = section.title
                TvAccessibility.button(this) { selectedIndex == index }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                minimumHeight = navDp(RftvDesignSystem.Size.SETTINGS_NAV_ITEM_HEIGHT)
                setPadding(navDp(10), navDp(8), navDp(16), navDp(8))
                background = RftvDesignSystem.settingsNavigationSurface(this@MainActivity, focused = false, selected = false, dark = isDarkTheme())
                val iconBox = FrameLayout(this@MainActivity).apply {
                    background = RftvDesignSystem.settingsNavIconSurface(this@MainActivity, focused = false, dark = isDarkTheme())
                }
                iconBox.addView(RftvControlIconView(this@MainActivity, SettingsNavigationSpec.iconFor(index)).apply {
                    setTint(RftvDesignSystem.secondaryText(isDarkTheme()))
                }, FrameLayout.LayoutParams(navDp(26), navDp(26), Gravity.CENTER))
                addView(iconBox, LinearLayout.LayoutParams(navDp(40), navDp(40)).apply { rightMargin = navDp(14) })
                addView(TextView(this@MainActivity).apply {
                    text = section.title
                    textSize = sp(RftvDesignSystem.Size.SETTINGS_NAV_LABEL_SP)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, -2, 1f))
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
                    // Wide navigation items keep their geometry; the focus outline is sufficient.
                }
                setOnClickListener { renderSection(index) }
            }
            navItems += item
            settingsNavViews += item
            navigationList.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = navDp(9) })
        }
        navItems.forEachIndexed { index, item ->
            item.nextFocusUpId = navItems.getOrNull(index - 1)?.id ?: item.id
            item.nextFocusDownId = navItems.getOrNull(index + 1)?.id ?: item.id
            item.nextFocusLeftId = item.id
        }
        val settingsScreenWidthDp = RftvDesignSystem.designScreenWidthUnits(this)
        val settingsSidebarWidth = dp(RftvDesignSystem.settingsSidebarWidthDp(settingsScreenWidthDp, launcherScalePercent))
        shell.addView(sidebar, LinearLayout.LayoutParams(settingsSidebarWidth, -1).apply { rightMargin = navDp(26) })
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
        val selected = settingsSelectedIndex
        val returnTag = settingsReturnFocusTag
        val savedScroll = settingsDetailScrollY
        val panelRoot = root
        // Removing the focused detail tile otherwise lets Android automatically
        // focus the first sidebar entry. That entry changes the selected section
        // before the replacement tile is even attached. Park focus on the active
        // section during the synchronous rebuild, then restore the exact control.
        settingsNavViews.getOrNull(selected)?.requestFocus()
        render()
        settingsShellView?.background = RftvDesignSystem.settingsShellSurface(this, isDarkTheme())
        settingsSidebarView?.background = RftvDesignSystem.settingsSidebarSurface(this, isDarkTheme())
        settingsHeaderTextView?.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        settingsBrandTextView?.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        settingsCaptionTextView?.setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
        val updatedScroll = settingsContentColumnView
            ?.findViewWithTag<ScrollView>("rftv-settings-detail-scroll")
        updatedScroll?.post {
            if (activityDestroyed || root !== panelRoot || !settingsHubVisible ||
                settingsSelectedIndex != selected || settingsReturnFocusTag != returnTag ||
                !updatedScroll.isAttachedToWindow) return@post
            updatedScroll.scrollTo(0, savedScroll)
            val returnTarget = returnTag?.let { updatedScroll.findViewWithTag<View>(it) }
            if (returnTarget?.requestFocus() == true) settingsReturnFocusTag = null
        }
    }
    private fun clearSettingsViewReferences() {
        weatherCitySearchGeneration++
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
        screensaverModeStatusView = null
        if (::otaUpdateCoordinator.isInitialized) otaUpdateCoordinator.clearBindings()
    }
    /** Defer off-screen catalog icons until their tile enters the actual visible viewport. */
    internal fun loadVisibleCatalogIcons(container: ViewGroup, requests: List<Pair<String, ImageView>>, sizeDp: Int) {
        loadVisibleImages(container, requests.map { (id, icon) ->
            Pair<View, () -> Unit>(icon) { loadCatalogIcon(id, icon, sizeDp) }
        })
    }

    /** Respect both horizontal picker and vertical settings viewports, even when clipping is disabled. */
    private fun loadVisibleImages(container: ViewGroup, requests: List<Pair<View, () -> Unit>>) {
        if (requests.isEmpty()) return
        val pending = requests.toMutableList()
        val bounds = Rect()
        val viewportBounds = Rect()
        var observer: android.view.ViewTreeObserver? = null
        lateinit var loadVisible: Runnable
        lateinit var onScroll: android.view.ViewTreeObserver.OnScrollChangedListener
        lateinit var onVisibility: android.view.ViewTreeObserver.OnPreDrawListener
        lateinit var onLayout: View.OnLayoutChangeListener
        lateinit var onAttach: View.OnAttachStateChangeListener
        fun stopObserving() {
            observer?.takeIf { it.isAlive }?.let {
                it.removeOnScrollChangedListener(onScroll)
                it.removeOnPreDrawListener(onVisibility)
            }
            observer = null
            container.removeCallbacks(loadVisible)
            container.removeOnLayoutChangeListener(onLayout)
            container.removeOnAttachStateChangeListener(onAttach)
            pending.clear()
        }
        loadVisible = Runnable {
            if (container.isAttachedToWindow) {
                val viewports = mutableListOf<View>()
                var ancestor = container.parent
                while (ancestor is View) {
                    if (ancestor is ScrollView || ancestor is HorizontalScrollView) viewports.add(ancestor)
                    ancestor = ancestor.parent
                }
                val iterator = pending.iterator()
                while (iterator.hasNext()) {
                    val (image, load) = iterator.next()
                    if (image.isShown && image.getGlobalVisibleRect(bounds) &&
                        bounds.width() > 0 && bounds.height() > 0 &&
                        viewports.all { it.getGlobalVisibleRect(viewportBounds) && bounds.intersect(viewportBounds) }) {
                        iterator.remove()
                        load()
                    }
                }
                // A finished batch need not keep scroll/pre-draw/layout listeners
                // for the lifetime of a subsequently retained catalogue grid.
                if (pending.isEmpty()) stopObserving()
            }
        }
        fun schedule() {
            if (pending.isEmpty()) return
            container.removeCallbacks(loadVisible)
            container.postOnAnimation(loadVisible)
        }
        onScroll = android.view.ViewTreeObserver.OnScrollChangedListener { schedule() }
        var wasShown = false
        onVisibility = android.view.ViewTreeObserver.OnPreDrawListener {
            if (pending.isNotEmpty()) {
                val shown = container.isShown
                if (shown && !wasShown) schedule()
                wasShown = shown
            }
            true
        }
        fun attached() {
            wasShown = container.isShown
            observer = container.viewTreeObserver.also {
                it.addOnScrollChangedListener(onScroll)
                it.addOnPreDrawListener(onVisibility)
            }
            schedule()
        }
        onLayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> schedule() }
        onAttach = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { attached() }
            override fun onViewDetachedFromWindow(view: View) { stopObserving() }
        }
        container.addOnLayoutChangeListener(onLayout)
        container.addOnAttachStateChangeListener(onAttach)
        if (container.isAttachedToWindow) attached()
    }

    private fun ordinaryCatalogApps(apps: List<TvApp>): List<TvApp> = apps
        .filter { it.ordinaryCatalogVisible && it.packageName !in hiddenPackages }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }

    private fun showAppCatalog() {
        val visibleApps = ordinaryCatalogApps(installedApps)

        showPanel("Каталог приложений") { body ->
            currentCatalogArtwork = null
            if (visibleApps.isEmpty()) {
                body.addView(TextView(this).apply {
                    text = if (installedApps.any { !it.ordinaryCatalogVisible && it.packageName !in hiddenPackages })
                        "Нет обычных приложений. Полный список в настройках: Приложения и ярлыки → Все приложения."
                    else "Нет приложений"
                    textSize = sp(16f)
                    setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(32), dp(16), dp(32))
                    isFocusable = false
                }, LinearLayout.LayoutParams(-1, -2))
                return@showPanel
            }

            body.addView(tvNote("OK — открыть. Удерживай OK — действия с ярлыком. Назад — главный экран.").apply {
                tag = "rftv-catalog-hint"
                isFocusable = false
            }, LinearLayout.LayoutParams(-1, -2))
            val screenWidth = resources.displayMetrics.widthPixels
            val panelWidth = (screenWidth * RftvDesignSystem.Size.CATALOG_PANEL_WIDTH_FRACTION).toInt()
            val columns = AppCatalogPolicy.columnsFor(visibleApps.size, RftvDesignSystem.Grid.APP_CATALOG_COLUMNS)
            val rows = AppCatalogPolicy.rowsFor(visibleApps.size, columns)
            val tileHeight = AppCatalogPolicy.tileHeightUnits(rows)
            // Measure against the panel's actual shell insets, grid padding and
            // per-column margins. A design-unit minimum can exceed the physical
            // panel at 125%, even on a correctly sized 16:9 screen.
            val contentWidth = (panelWidth - 2 * dp(RftvDesignSystem.Spacing.XL) -
                2 * dp(4) - columns * 2 * dp(2)).coerceAtLeast(columns)
            val cellWidth = contentWidth / columns
            val iconAvailableWidth = (cellWidth - 2 * dp(4)).coerceAtLeast(1)
            var iconSize = AppCatalogPolicy.iconSizeUnits(tileHeight)
            while (iconSize > 1 && dp(iconSize) > iconAvailableWidth) iconSize--
            val grid = GridLayout(this).apply {
                columnCount = columns
                orientation = GridLayout.HORIZONTAL
                useDefaultMargins = false
                alignmentMode = GridLayout.ALIGN_BOUNDS
                setPadding(dp(4), dp(2), dp(4), dp(2))
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val tiles = mutableListOf<View>()
            val iconRequests = mutableListOf<Pair<String, ImageView>>()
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
                iconRequests.add(app.packageName to icon)
            }
            val artwork = CatalogArtwork(grid, iconRequests.toList(), iconSize)
            currentCatalogArtwork = artwork
            grid.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) {
                    if (currentCatalogArtwork === artwork) currentCatalogArtwork = null
                }
            })
            loadVisibleCatalogIcons(grid, iconRequests, iconSize)
            val jumpStarts = AppCatalogPolicy.jumpStarts(visibleApps.size)
            val jumpButton = if (jumpStarts.isNotEmpty()) tvButton("Перейти по алфавиту") {
                val returnTarget = body.findViewWithTag<View>("rftv-catalog-jump")
                if (returnTarget?.isAttachedToWindow != true) return@tvButton
                val actions = jumpStarts.mapIndexed { range, start ->
                    val end = jumpStarts.getOrNull(range + 1)?.minus(1) ?: visibleApps.lastIndex
                    val first = visibleApps[start].label
                    val last = visibleApps[end].label
                    tvButton("${start + 1}–${end + 1} · $first — $last") {
                        dismissDockActionsOverlay(restoreFocus = false)
                        val target = tiles[start]
                        if (target.isAttachedToWindow && target.requestFocus()) {
                            target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
                        }
                    }.apply {
                        tag = "rftv-catalog-jump-range-$start"
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                }
                showAppActionsOverlay("Перейти по алфавиту", actions, "rftv-catalog-jump",
                    "rftv-catalog-jump-modal", returnPanelTitle = "Каталог приложений", returnTarget = returnTarget)
            }.apply {
                id = View.generateViewId()
                tag = "rftv-catalog-jump"
                nextFocusDownId = tiles.first().id
            } else null
            jumpButton?.let {
                body.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
            }
            tiles.forEachIndexed { index, tile ->
                val column = index % columns
                tile.nextFocusLeftId = tiles.getOrNull(if (column > 0) index - 1 else index)?.id ?: tile.id
                tile.nextFocusRightId = tiles.getOrNull(if (column < columns - 1 && index + 1 < tiles.size) index + 1 else index)?.id ?: tile.id
                tile.nextFocusUpId = tiles.getOrNull(index - columns)?.id ?: jumpButton?.id ?: tile.id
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

    @Volatile internal var beforeAppTableMetadataReadForTest: ((String) -> Unit)? = null
    @Volatile internal var afterAppTableMetadataScanForTest: (() -> Unit)? = null

    internal fun showInstalledAppsTable(focusPackage: String? = null) {
        val apps = installedApps
            .filter { it.packageName !in hiddenPackages }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
        val generation = ++appListGeneration
        showPanel("Все приложения", fullScreen = true, showHeader = false) { body ->
            if (apps.isEmpty()) {
                body.addView(infoCard("ПРИЛОЖЕНИЯ", "Список пуст", "Нет доступных установленных приложений."))
                return@showPanel
            }
            body.addView(tvNote("OK — открыть. Удерживай OK — действия с ярлыком. Назад — вернуться.").apply {
                tag = "rftv-app-table-hint"
                isFocusable = false
            }, LinearLayout.LayoutParams(-1, -2))
            val loading = infoCard("ПРИЛОЖЕНИЯ", "Подготавливаем список…",
                "Получаем дату установки и размер APK в фоновом режиме.").apply { tag = "app-table-loading" }
            body.addView(loading, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            val detached = java.util.concurrent.atomic.AtomicBoolean()
            body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) { detached.set(true) }
            })
            fun obsolete() = activityDestroyed || detached.get() || generation != appListGeneration
            appIconExecutor.execute {
                val metadata = installedAppInventory.readTableMetadata(
                    apps.map { it.packageName },
                    obsolete = ::obsolete,
                    beforeRead = { beforeAppTableMetadataReadForTest?.invoke(it) },
                    afterScan = { afterAppTableMetadataScanForTest?.invoke() }
                ) ?: return@execute
                handler.post {
                    if (obsolete() || page != "panel" || activePanelTitle != "Все приложения") return@post
                    body.removeView(loading)
                    val iconRequests = mutableListOf<Pair<String, ImageView>>()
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
                        val settings = RftvControlIconView(this, "settings", dp(28)).apply {
                            id = View.generateViewId()
                            contentDescription = "Системные настройки приложения ${app.label}"
                            isFocusable = true
                            isFocusableInTouchMode = true
                            isClickable = true
                            tag = app.packageName
                            background = RftvDesignSystem.interactiveSurface(
                                this@MainActivity, false, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                            )
                            setTint(RftvDesignSystem.primaryText(isDarkTheme()))
                            setOnFocusChangeListener { view, focused ->
                                view.background = RftvDesignSystem.interactiveSurface(
                                    this@MainActivity, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                                )
                                (view as RftvControlIconView).setTint(if (focused) RftvDesignSystem.focusedText(isDarkTheme()) else RftvDesignSystem.primaryText(isDarkTheme()))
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
                        iconRequests.add(app.packageName to icon)
                    }
                    loadVisibleCatalogIcons(body, iconRequests, sizeDp = 48)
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

    internal fun loadCatalogIcon(packageId: String, target: ImageView, sizeDp: Int = 96) {
        appIconArtworkStore.load(packageId, target, dp(sizeDp).coerceAtLeast(1))
    }

    private fun addWallpaperSettings(body: LinearLayout) {
        cancelThumbnailTasks()
        body.addView(sectionLabel("РАЗМЕР ИНТЕРФЕЙСА · ${launcherScalePercent}%"))
        body.addView(TextView(this).apply {
            text = "50% — компактно · 100% — стандарт · 125% — крупно"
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
        RftvDesignSystem.LAUNCHER_SCALE_OPTIONS.forEach { percent ->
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
                contentDescription = "Размер интерфейса $percent процентов"
                TvAccessibility.choice(this) { launcherScalePercent == percent }
                background = optionSurface(false, selected, RftvDesignSystem.Radius.BUTTON)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, launcherScalePercent == percent, RftvDesignSystem.Radius.BUTTON)
                }
                setOnClickListener {
                    if (launcherScalePercent != percent) {
                        // Already attached icons own their bitmap references. Only
                        // cancel old queued deliveries; cache keys retain pixel size.
                        appIconArtworkStore.cancelPending()
                    }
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
                if (percent != RftvDesignSystem.LAUNCHER_SCALE_OPTIONS.first()) leftMargin = dp(6)
            })
        }
        body.addView(scaleRow, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(12) })

        body.addView(sectionLabel("ТЕМА"))
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        listOf(0 to "Светлая", 1 to "Тёмная", 2 to "Авто").forEach { (mode, title) ->
            val selected = themeMode == mode
            val chip = TextView(this).apply {
                text = if (selected) "✓  $title" else title
                textSize = sp(RftvDesignSystem.Size.WALLPAPER_CHIP_LABEL_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                tag = "theme-mode-$mode"
                contentDescription = "Тема: $title"
                TvAccessibility.choice(this) { themeMode == mode }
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
                contentDescription = "Интервал смены обоев: $intervalLabel"
                TvAccessibility.choice(this) { carouselIntervalMinutes == minutes }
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

        addLocalWallpaperSettings(body)
        body.addView(sectionLabel("РЕЗЕРВНАЯ КОПИЯ ОФОРМЛЕНИЯ"))
        body.addView(glassButton("Сохранить оформление") { exportAppearanceBackup() }.apply {
            tag = "appearance-export"
            contentDescription = "Сохранить резервную копию оформления. Личные обои нужно выбрать заново."
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(6) })
        body.addView(glassButton("Восстановить оформление") { chooseAppearanceBackup() }.apply {
            tag = "appearance-import"
            contentDescription = "Восстановить оформление из резервной копии с подтверждением"
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(6) })
        body.addView(tvNote("Сохраняются только настройки оформления и порядок ярлыков. Личные обои не копируются — их нужно выбрать заново."))
        body.addView(sectionLabel("СВЕТЛЫЕ ОБОИ"))
        body.addView(wallpaperCarouselHint(false))
        body.addView(wallpaperPicker(false))

        body.addView(sectionLabel("ТЁМНЫЕ ОБОИ"))
        body.addView(wallpaperCarouselHint(true))
        body.addView(wallpaperPicker(true))

    }

    private fun addScreensaverSettings(body: LinearLayout) {
        body.addView(sectionLabel("ТИП ЗАСТАВКИ"))
        screensaverModeStatusView = TextView(this).apply {
            text = currentScreensaverSummary()
            textSize = sp(13f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(2), 0, dp(2), dp(8))
            isFocusable = false
        }
        body.addView(screensaverModeStatusView, LinearLayout.LayoutParams(-1, -2))
        body.addView(controlTile(
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_SYSTEM) "✓ Заставка телевизора" else "Заставка телевизора",
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_SYSTEM) "Выбран режим телевизора" else "Использовать заставку, выбранную в настройках ТВ"
        ) {
            selectScreensaverMode(ScreensaverDisplayPolicy.MODE_SYSTEM)
        }.apply { tag = "screensaver-mode-${ScreensaverDisplayPolicy.MODE_SYSTEM}" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(controlTile(
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_LAUNCHER) "✓ Заставка RFTV" else "Заставка RFTV",
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_LAUNCHER) "Выбран экран ожидания RFTV" else "Использовать часы, погоду и новости RFTV"
        ) {
            selectScreensaverMode(ScreensaverDisplayPolicy.MODE_LAUNCHER)
        }.apply { tag = "screensaver-mode-${ScreensaverDisplayPolicy.MODE_LAUNCHER}" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        body.addView(controlTile(
            "Системные настройки заставки",
            if (screensaverMode == ScreensaverDisplayPolicy.MODE_LAUNCHER)
                "Выбрать RFTV Экран ожидания или отключить системную заставку, если она мешает"
            else "Выбрать заставку телевизора в настройках Android"
        ) { openScreensaverSystemSettings() }.apply { tag = "screensaver-system-settings" },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        if (screensaverMode != ScreensaverDisplayPolicy.MODE_LAUNCHER) return

        body.addView(sectionLabel("ЗАПУСК ЗАСТАВКИ RFTV ЧЕРЕЗ"))
        body.addView(TextView(this).apply {
            text = "Таймер действует на главном экране RFTV, если Android не запускает заставку сам. Системный таймер телевизора не меняется."
            textSize = sp(12f)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            setPadding(dp(2), 0, dp(2), dp(8))
            isFocusable = false
        }, LinearLayout.LayoutParams(-1, -2))
        val screensaverIntervals = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        listOf(0, 5, 15, 30, 60).forEach { minutes ->
            val selected = screensaverTimeoutMinutes == minutes
            val label = if (minutes == 0) "Выкл." else "$minutes мин."
            val chip = TextView(this).apply {
                text = if (selected) "✓ $label" else label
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

        body.addView(sectionLabel("ЯРКОСТЬ ЗАСТАВКИ RFTV"))
        body.addView(TextView(this).apply {
            text = "Только для заставки RFTV. На некоторых телевизорах вместо подсветки затемняется изображение. Другие заставки используют настройки ТВ."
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

    }

    private fun wallpaperCarouselLabel(dark: Boolean): String {
        val enabled = if (dark) darkCarouselEnabledWallpapers else lightCarouselEnabledWallpapers
        val count = if (dark) darkWallpapers.size else lightWallpapers.size
        return "В карусели: ${enabled.size} из $count · OK — добавить/исключить · " +
            if (enabled.size == 1) "один фон · автоматическая смена выключена" else "автоматическая смена"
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
        val actionDescriptions = mutableListOf<() -> Unit>()
        val thumbnailRequests = mutableListOf<Pair<View, () -> Unit>>()
        palettes.forEachIndexed { index, colors ->
            val selectedWallpaper = index in enabled()
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                tag = "wallpaper-select-${if (dark) "dark" else "light"}-$index"
                TvAccessibility.membership(this) { index in enabled() }
                setPadding(dp(5), dp(5), dp(5), dp(5))
                background = optionSurface(false, selectedWallpaper, RftvDesignSystem.Radius.CARD)
                setOnFocusChangeListener { view, focused ->
                    view.background = optionSurface(focused, index in enabled(), RftvDesignSystem.Radius.CARD)
                }
            }
            val previewFrame = FrameLayout(this).apply {
                tag = "wallpaper-preview-$theme-$index"
                isFocusable = false
                isClickable = false
                // The parent owns the rounded outline; both the decoded photo and membership
                // indicator remain inside it, including after the async bitmap is applied.
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(colors[0], colors[1], colors[2])
                ).apply { cornerRadius = dp(10).toFloat() }
                clipToOutline = true
            }
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                isFocusable = false
            }
            thumbnailRequests.add(Pair<View, () -> Unit>(preview) { loadPhoto(index, dark, preview, thumbnail = true) })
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
            fun renderActionDescription() {
                val membership = enabled()
                val included = index in membership
                val action = when {
                    included && membership.size == 1 -> "Необходимо оставить хотя бы один фон."
                    included -> "OK — исключить"
                    else -> "OK — добавить"
                }
                item.contentDescription = "Обои ${index + 1}: ${if (included) "в карусели" else "не в карусели"}. $action"
            }
            fun renderMembership() {
                val included = index in enabled()
                checkmark.visibility = if (included) View.VISIBLE else View.INVISIBLE
                item.background = optionSurface(item.hasFocus(), included, RftvDesignSystem.Radius.CARD)
                renderActionDescription()
            }
            actionDescriptions.add(::renderActionDescription)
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
                // Other tiles may now be the sole remaining member, or no longer sole.
                // Refresh accessible actions without recreating the thumbnail views.
                actionDescriptions.forEach { it() }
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
        loadVisibleImages(row, thumbnailRequests)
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

    @Volatile internal var beforeRecoveryPreviewForTest: (() -> Unit)? = null
    @Volatile internal var afterRecoveryPreviewForTest: (() -> Unit)? = null

    private fun restoreAllTvManagerPackagesFromSettings(ownedOnly: Boolean, gate: TvManagerRecoveryScreenGate,
                                                       status: TextView, detached: java.util.concurrent.atomic.AtomicBoolean) {
        val screenGeneration = tvManagerInventoryGeneration
        val currentMode = managerSettingsMode
        val screenTitle = activePanelTitle
        val technicalUi = tvManagerTechnicalUi()
        fun obsolete() = detached.get() || activityDestroyed || screenGeneration != tvManagerInventoryGeneration
        fun currentScreen() = !obsolete() && !isFinishing && !isDestroyed &&
            status.isAttachedToWindow && page == "panel" && activePanelTitle == screenTitle &&
            isManagerSettingsPanel()
        fun display(message: String?) {
            status.text = message.orEmpty()
            status.visibility = if (message == null) View.GONE else View.VISIBLE
        }
        if (!gate.tryPreview(currentScreen())) return
        display("Проверяем список пакетов…")
        tvManagerExecutor.execute {
            try {
                if (obsolete()) return@execute
                beforeRecoveryPreviewForTest?.invoke()
                if (obsolete()) return@execute
                val plan = runCatching { tvManagerController.previewEnableAll(ownedOnly) }.getOrNull()
                    ?.takeIf { it.ownedOnly == ownedOnly &&
                        (!ownedOnly || it.ready.values.all { target -> target.operationId != null }) }
                runOnUiThread {
                    if (!gate.previewReady(currentScreen())) return@runOnUiThread
                    display(if (technicalUi) "Проверка завершена. Закрой окно или подтверди действие." else "Проверка завершена")
                    TvRecoveryDialog.show(this, isDarkTheme(), technicalUi, ownedOnly, plan,
                        onConfirm = { plan ->
                            if (gate.tryApply(currentScreen())) {
                                display("Восстанавливаем пакеты…")
                                invalidateManualDisplay()
                                tvManagerExecutor.execute {
                                    val result = runCatching { tvManagerController.enableConfirmed(plan) }
                                    runOnUiThread {
                                        gate.finishApply()
                                        if (!currentScreen()) return@runOnUiThread
                                        display(null)
                                        val results = result.getOrNull()
                                        val message = if (!technicalUi) {
                                            TvManagerPresentation.recoveryResultText(ownedOnly, plan.ready.size,
                                                results?.map { it.success }, result.isFailure)
                                        } else when {
                                            result.isFailure -> "Результат не подтверждён. Проверь состояние пакетов и журнал операций."
                                            results == null -> "Список изменился. Проверь его ещё раз."
                                            else -> (if (ownedOnly) "Восстановлено" else "Включено") +
                                                ": ${results.count { it.success }} · ошибок: ${results.count { !it.success }}"
                                        }
                                        RftvDialogThemePolicy.builder(this, isDarkTheme())
                                            .setMessage(message).setPositiveButton("Закрыть", null).show()
                                    }
                                }
                            }
                        },
                        onDetails = {
                            navigateToNestedPanel({ showTvManagerSettings(mode = currentMode) }) { showTvOperationLog() }
                        },
                        onDismiss = {
                            if (gate.dismissPreview() && currentScreen()) display(null)
                        })
                }
            } catch (error: Exception) {
                Log.e("RFTVManager", "Recovery preview unavailable", error)
                runOnUiThread {
                    if (gate.dismissPreview() && currentScreen()) {
                        display("Не удалось проверить список пакетов. Повтори попытку.")
                    }
                }
            } finally {
                afterRecoveryPreviewForTest?.invoke()
            }
        }
    }

    private fun recoveryActionButton(label: String, description: String, action: () -> Unit): TextView {
        val display = android.text.SpannableString("$label\n$description").apply {
            setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, label.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.RelativeSizeSpan(0.85f), label.length + 1, length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return tvButton(label, action = action).apply {
            text = display
            contentDescription = "$label. $description"
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
    }

    @Volatile internal var tvManagerTechnicalUiOverrideForTest: Boolean? = null

    private fun tvManagerTechnicalUi() = tvManagerTechnicalUiOverrideForTest ?:
        (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)

    internal enum class ManagerSettingsMode { ALL, ACCESS, RECOVERY }
    private var managerSettingsMode = ManagerSettingsMode.ALL
    private fun isManagerSettingsPanel() = activePanelTitle in setOf(
        "Настройки менеджера", "Доступ к очистке", "Восстановление приложений"
    )

    internal fun showTvManagerSettings(restoreJournalFocus: Boolean = false,
                                       mode: ManagerSettingsMode = ManagerSettingsMode.ALL) {
        managerSettingsMode = mode
        tvManagerInventoryGeneration++
        val title = when (mode) {
            ManagerSettingsMode.ALL -> "Настройки менеджера"
            ManagerSettingsMode.ACCESS -> "Доступ к очистке"
            ManagerSettingsMode.RECOVERY -> "Восстановление приложений"
        }
        showPanel(title, fullScreen = true, compactHeader = true,
            preferredFocusTag = if (restoreJournalFocus) "tv-manager-journal" else null) { body ->
            fun addSetting(view: View) = body.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            val gate = TvManagerRecoveryScreenGate()
            val detached = java.util.concurrent.atomic.AtomicBoolean()
            body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) { detached.set(true) }
            })
            val recoveryStatus = tvNote("").apply {
                tag = "tv-recovery-progress"
                visibility = View.GONE
            }
            if (mode != ManagerSettingsMode.RECOVERY || !verifiedAdbAccessReady()) {
                if (mode == ManagerSettingsMode.RECOVERY) addSetting(tvNote("Для восстановления нужен доступ к очистке."))
                addSetting(adbButton(managerSettings = true))
            }
            if (mode == ManagerSettingsMode.ACCESS) addSetting(tvNote(LauncherHelpText.accessInstructions).apply { tag = "tv-access-help" })
            val technicalUi = tvManagerTechnicalUi()
            fun scopedRecovery() = recoveryActionButton(
                if (technicalUi) "Отменить очистку RFTV" else "Отменить изменения RFTV (рекомендуется)",
                if (technicalUi) "Только изменения, сделанные через RFTV." else "Вернуть только то, что изменил лаунчер.") {
                restoreAllTvManagerPackagesFromSettings(true, gate, recoveryStatus, detached)
            }.apply { tag = "tv-restore-rftv" }
            fun broadRecovery() = recoveryActionButton(
                if (technicalUi) "Включить все отключённые пакеты" else "Включить также отключённые раньше",
                if (technicalUi) "Включая отключённые ранее, если проверка разрешит." else
                    "Включая приложения, отключённые до RFTV или другим способом. Только после проверки.") {
                restoreAllTvManagerPackagesFromSettings(false, gate, recoveryStatus, detached)
            }.apply { tag = "tv-enable-all" }
            if (mode == ManagerSettingsMode.RECOVERY || (mode == ManagerSettingsMode.ALL && technicalUi)) {
                if (!technicalUi) addSetting(tvNote("Сначала попробуй отменить изменения RFTV."))
                addSetting(scopedRecovery())
                addSetting(broadRecovery())
            } else if (mode == ManagerSettingsMode.ALL) {
                val choices = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = View.GONE
                }
                lateinit var open: TextView
                open = recoveryActionButton("Восстановить приложения",
                    "Если после очистки что-то перестало работать.") {
                    if (choices.visibility != View.VISIBLE) {
                        val scoped = scopedRecovery()
                        choices.addView(tvNote("Сначала попробуй отменить изменения RFTV."))
                        choices.addView(scoped, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                        choices.addView(broadRecovery(), LinearLayout.LayoutParams(-1, -2))
                        choices.visibility = View.VISIBLE
                        scoped.requestFocus()
                        open.visibility = View.GONE
                    }
                }.apply { tag = "tv-recovery-open" }
                addSetting(open)
                addSetting(choices)
            }
            if (mode != ManagerSettingsMode.ACCESS) addSetting(recoveryStatus)
            val journal = tvButton("Журнал операций и восстановление") {
                navigateToNestedPanel({ showTvManagerSettings(restoreJournalFocus = true, mode = mode) }) { showTvOperationLog() }
            }.apply { tag = "tv-manager-journal" }
            if (tvManagerTechnicalUi()) {
                addSetting(journal)
                body.addView(tvNote("Справочник CleanYourTV входит в текущую версию RFTV. " +
                    "Он содержит опыт других устройств, не разрешения на отключение. " +
                    "Обновление справочника выполняется с обновлением лаунчера."))
            }
        }
        maybeReconnectTvManagerAdb()
    }

    @Volatile internal var beforeTvDeviceInfoPackageReadForTest: ((String) -> Unit)? = null
    @Volatile internal var afterTvDeviceInfoScanForTest: (() -> Unit)? = null

    internal fun showTvDeviceInfo() {
        val generation = ++tvManagerInventoryGeneration
        val detached = java.util.concurrent.atomic.AtomicBoolean()
        showPanel("Данные по ТВ", fullScreen = true) { body ->
            body.addView(tvNote("Читаем список приложений…").apply { tag = "tv-device-info-loading" })
            body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) { detached.set(true) }
            })
        }
        fun obsolete() = detached.get() || generation != tvManagerInventoryGeneration || activityDestroyed
        tvManagerExecutor.execute {
            try {
                if (obsolete()) return@execute
                val installedApps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                var disabled = 0
                var unreadable = 0
                for (app in installedApps) {
                    if (obsolete()) return@execute
                    beforeTvDeviceInfoPackageReadForTest?.invoke(app.packageName)
                    if (obsolete()) return@execute
                    when (isPackageDisabled(app.packageName, app.enabled)) {
                        true -> disabled++
                        null -> unreadable++
                        false -> Unit
                    }
                }
                if (obsolete()) return@execute
                val oemFirmware = readFirmwareDisplay()
                runOnUiThread {
                    if (obsolete() || isFinishing || isDestroyed || page != "panel" ||
                        activePanelTitle != "Данные по ТВ") return@runOnUiThread
                    renderTvDeviceInfo(installedApps.size, disabled, unreadable, oemFirmware)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!obsolete() && !isFinishing && !isDestroyed && page == "panel" &&
                        activePanelTitle == "Данные по ТВ") {
                        showPanel("Данные по ТВ", fullScreen = true) { body ->
                            body.addView(infoCard("ОШИБКА СКАНИРОВАНИЯ", "PackageManager недоступен",
                                error.message ?: "Не удалось получить список пакетов"))
                        }
                    }
                }
            } finally {
                afterTvDeviceInfoScanForTest?.invoke()
            }
        }
    }

    // A read-only, fixed property; no shell, root, hidden API or privileged channel.
    // Never use this display-only value to establish a matching cleanup profile.
    private fun readFirmwareDisplay(): String {
        return readStarOsFirmware()?.let { "StarOS $it" }
            ?: listOf(Build.DISPLAY, Build.VERSION.INCREMENTAL, Build.ID)
                .map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.equals("unknown", true) }
            ?: "Не удалось определить"
    }

    private fun readStarOsFirmware(): String? {
        if (Build.VERSION.SDK_INT < 26) return null
        return runCatching {
            val process = ProcessBuilder("/system/bin/getprop", "ro.vendor.build.staros_version").redirectErrorStream(true).start()
            try {
                if (!process.waitFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)) null
                else process.inputStream.bufferedReader().use { it.readText().trim() }
                    .takeIf { process.exitValue() == 0 && it.matches(Regex("[A-Za-z0-9._-]{1,80}")) }
            } finally {
                process.destroy()
            }
        }.getOrNull()
    }

    private fun renderTvDeviceInfo(installedCount: Int, disabledCount: Int, unreadableCount: Int, oemFirmware: String) {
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
        showPanel("Данные по ТВ", fullScreen = true, compactHeader = true) { body ->
            val model = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(" ")
            val identity = tvNote("Модель: $model").apply {
                textSize = sp(18f)
                typeface = Typeface.DEFAULT_BOLD
            }
            body.addView(identity)
            fun compactField(value: String) = tvNote(value).apply {
                textSize = sp(14f)
                includeFontPadding = false
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            fun pair(left: String, right: String) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                }
                row.addView(compactField(left), LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(compactField(right), LinearLayout.LayoutParams(0, -2, 1f))
                body.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            pair("Прошивка: $oemFirmware", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
            pair("Установленных пакетов: $installedCount",
                "Отключённых пакетов: $disabledCount" +
                    if (unreadableCount > 0) " · состояние неизвестно: $unreadableCount" else "")
            pair("Сборка Android: ${listOf(Build.DISPLAY, Build.ID).distinct().joinToString(" · ")}", "Версия сборки: ${Build.VERSION.INCREMENTAL}")
            pair("Процессор: ${Runtime.getRuntime().availableProcessors()} ядер · ${Build.SUPPORTED_ABIS.joinToString()}",
                "Плата: ${Build.BOARD} · ${Build.HARDWARE}")
            pair("Экран: ${metrics.widthPixels} × ${metrics.heightPixels} · ${metrics.densityDpi} dpi",
                "В работе: $uptimeText")
            pair("Память: ${formatBytes(memory.availMem)} свободно из ${formatBytes(memory.totalMem)}",
                "Хранилище: ${formatBytes(freeStorage)} свободно из ${formatBytes(totalStorage)}")
            pair("Бренд: ${Build.BRAND} · Устройство: ${Build.DEVICE}", "Продукт: ${Build.PRODUCT}")
            body.addView(compactField("Fingerprint: ${Build.FINGERPRINT}"))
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

    private fun manualSwitchEditable(
        app: ApplicationInfo, preview: TvManagerPackageController.Preview?,
        channelReady: Boolean, disabled: Boolean, owned: Boolean
    ): Boolean = preview != null && inventoryStatus(app, preview) != PackageTrafficLightPolicy.Status.RED &&
        !preview.isProtected && !preview.isSuspended && preview.dependenciesVerified &&
        channelReady && when {
            disabled && owned -> preview.canRestoreOwned
            disabled -> preview.canEnablePreExisting
            else -> !owned && preview.decision.allowed
        }

    internal fun manualSwitch(
        app: ApplicationInfo, label: String, preview: TvManagerPackageController.Preview?,
        channelReady: Boolean, disabled: Boolean, owned: Boolean
    ): android.widget.Switch = packageSwitch(label, disabled,
        manualSwitchEditable(app, preview, channelReady, disabled, owned))

    internal fun confirmYellowPackageDisable(
        label: String, onCancel: () -> Unit, onConfirm: () -> Unit
    ): AlertDialog = confirmYellowPackageDisable(label, null, false, onCancel, onConfirm)

    private fun confirmYellowPackageDisable(
        label: String, individualWarning: String?, variantEvidence: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit
    ): AlertDialog =
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Отключить $label?")
            .setMessage(TvManagerPresentation.yellowWarning(variantEvidence) +
                (individualWarning?.let { "\n\n$it" } ?: ""))
            .setNegativeButton("Отмена") { _, _ -> onCancel() }
            .setPositiveButton("Отключить") { _, _ -> onConfirm() }
            .setOnCancelListener { onCancel() }
            .create().showWithSafeTvConsent()

    internal fun confirmAutomaticCleanup(summary: String, onConfirm: () -> Unit): AlertDialog =
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Запустить автоматическую очистку?")
            .setMessage("Будут отключены только эти пакеты:\n\n$summary\n\nRFTV сохранит исходные состояния перед каждой операцией. При первой ошибке остановится и восстановит уже изменённые пакеты в обратном порядке.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Запустить") { _, _ -> onConfirm() }
            .create().showWithSafeTvConsent()

    private fun tvNote(label: String) = TextView(this).apply {
        text = label
        textSize = sp(14f)
        setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
        setPadding(0, dp(4), 0, dp(6))
    }

    private fun tvButton(label: String, radius: Int = RftvDesignSystem.Radius.BUTTON, action: () -> Unit) =
        glassButton(label, action).apply {
            textSize = sp(15f)
            minHeight = dp(44)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            fun paint(focused: Boolean) {
                background = RftvDesignSystem.interactiveSurface(this@MainActivity, focused, radius, isDarkTheme())
                setTextColor(if (focused) RftvDesignSystem.focusedText(isDarkTheme())
                    else RftvDesignSystem.primaryText(isDarkTheme()))
            }
            paint(false)
            setOnFocusChangeListener { _, focused -> paint(focused) }
        }

    private fun packageInfoButton(label: String, open: () -> Unit) =
        tvButton("i", 24, open).apply {
            contentDescription = "Информация о пакете $label"
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { leftMargin = dp(8) }
        }

    internal fun manualPackageControls(
        row: LinearLayout, toggle: android.widget.Switch, label: String, openDetails: () -> Unit
    ): TextView {
        toggle.setOnFocusChangeListener { view, focused ->
            view.background = RftvDesignSystem.interactiveSurface(
                this, focused, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
            )
        }
        row.addView(toggle)
        val info = packageInfoButton(label, openDetails)
        row.addView(info)
        info.id = View.generateViewId()
        toggle.id = View.generateViewId()
        if (toggle.isEnabled) info.nextFocusLeftId = toggle.id
        toggle.nextFocusRightId = info.id
        return info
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

    @Volatile internal var beforePackageDetailsPermissionReadForTest: ((String) -> Unit)? = null
    @Volatile internal var afterPackageDetailsScanForTest: (() -> Unit)? = null

    internal fun showTvPackageDetails(app: ApplicationInfo, scan: DecisionTrace) {
        val technicalUi = tvManagerTechnicalUi()
        val generation = ++tvManagerInventoryGeneration
        val detached = java.util.concurrent.atomic.AtomicBoolean()
        showPanel("Пакет · ${app.packageName}") { body ->
            body.addView(infoCard("АНАЛИЗ ПАКЕТА", "Получаем сведения…",
                "Чтение деклараций и разрешений PackageManager выполняется в фоне.").apply { tag = "package-details-loading" })
            body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) { detached.set(true) }
            })
        }
        fun obsolete() = detached.get() || generation != tvManagerInventoryGeneration || activityDestroyed
        tvManagerExecutor.execute {
            try {
        if (obsolete()) return@execute
        tvManagerController.refreshProtectionSnapshot()
        if (obsolete()) return@execute
        val packageInfo = try {
            packageManager.getPackageInfo(
                app.packageName,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
                    PackageManager.GET_RECEIVERS or PackageManager.GET_ACTIVITIES
            )
        } catch (error: Exception) {
            Log.w("RFTVManager", "Unable to read package details for ${app.packageName}", error)
            runOnUiThread {
                if (!obsolete() && !isFinishing && !isDestroyed &&
                    page == "panel" && activePanelTitle.startsWith("Пакет ·")) {
                    showPanel("Пакет · ${app.packageName}") { body ->
                        body.addView(infoCard("ОШИБКА ЧТЕНИЯ", "Сведения о пакете недоступны",
                            error.message ?: "PackageManager не вернул сведения. Изменения заблокированы."))
                    }
                }
            }
            return@execute
        }
        if (obsolete()) return@execute
        val requested = packageInfo.requestedPermissions ?: emptyArray()
        val permissions = mutableListOf<Triple<String, Boolean, String>>()
        for (permission in if (technicalUi) requested else emptyArray<String>()) {
            if (obsolete()) return@execute
            beforePackageDetailsPermissionReadForTest?.invoke(permission)
            if (obsolete()) return@execute
            val granted = packageManager.checkPermission(permission, app.packageName) == PackageManager.PERMISSION_GRANTED
            val permissionLabel = try {
                packageManager.getPermissionInfo(permission, 0).loadLabel(packageManager).toString()
            } catch (_: Exception) {
                permission.substringAfterLast(".")
            }
            permissions.add(Triple(permission, granted, permissionLabel))
        }
        if (obsolete()) return@execute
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
        if (obsolete()) return@execute
        val packagePreview = tvManagerController.preview(
            app.packageName, PackageOperationPolicy.Mode.MANUAL
        )
        if (obsolete()) return@execute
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
                profilePurpose = ManualPackageEvidence.reviewedPurpose(app.packageName) ?: matchedProfileEntry?.note,
                profileRisk = matchedProfileEntry?.risk,
                isProtected = packagePreview?.isProtected == true
            )
        )
        val protectedDetail = when {
            app.packageName == packageName -> TvManagerPresentation.protectedExplanation(listOf(TraceCode.OWN_PACKAGE))
            packagePreview?.isProtected == true -> TvManagerPresentation.protectedExplanation(packagePreview.trace.codes)?.let { explanation ->
                val detail = packagePreview.decision.reason
                if (detail == "Пакет входит в защищённую системную категорию." || detail == explanation) explanation
                else "$explanation\n$detail"
            }
            else -> null
        }
        val operationStatus = when {
            protectedInventoryEntry(app) -> "Только просмотр" to
                (protectedDetail ?: "Это защищённая часть системы ТВ. Отключение запрещено.")
            packagePreview == null -> "Проверка недоступна" to
                "Целостность журнала или данные PackageManager не подтверждены. Любое изменение заблокировано."
            packagePreview.isProtected -> "Защищённый компонент" to (protectedDetail ?: packagePreview.decision.reason)
            packagePreview.trafficLight == PackageTrafficLightPolicy.Status.RED ->
                "Только просмотр" to packagePreview.colorReason
            packagePreview.canRestoreOwned -> "Можно восстановить" to "Будет возвращено сохранённое состояние."
            packagePreview.canEnablePreExisting -> "Можно включить" to
                "Исходное отключённое состояние будет сохранено для отката."
            packagePreview.decision.allowed -> "Можно отключить" to
                if (packagePreview.trafficLight == PackageTrafficLightPolicy.Status.YELLOW && packagePreview.requiresIndividualWarning)
                    packagePreview.decision.reason
                else if (packagePreview.trafficLight == PackageTrafficLightPolicy.Status.YELLOW)
                    "После предупреждения. Функции приложения могут стать недоступны."
                else packagePreview.decision.reason
            else -> "Изменение заблокировано" to packagePreview.decision.reason
        }

        runOnUiThread {
            if (obsolete() || isFinishing || isDestroyed || page != "panel" || !activePanelTitle.startsWith("Пакет ·")) return@runOnUiThread
            showPanel("Пакет · $appLabel", fullScreen = true, compactHeader = true) { body ->
            val purpose = ManualPackageEvidence.reviewedPurpose(app.packageName) ?: packagePreview?.evidence?.purpose ?: matchedProfileEntry?.note ?: if (packagePreview?.evidence?.eligible == true)
                "$appLabel · назначение не подтверждено" else analysis.purpose
            body.addView(infoCard("ЗА ЧТО ОТВЕЧАЕТ", appLabel, purpose).apply {
                tag = "package-purpose"
            })
            val evidenceStatus = inventoryStatus(app, packagePreview)
            val accessReady = verifiedAdbAccessReady()
            val canChange = packagePreview?.let {
                !it.isProtected && !it.isSuspended && it.dependenciesVerified &&
                    (it.canRestoreOwned || it.canEnablePreExisting || it.decision.allowed)
            } == true
            val status = PackageTrafficLightPolicy.manualActionStatus(evidenceStatus, accessReady, canChange)
            val statusLabel = PackageTrafficLightPolicy.label(status)
            val blockedRecommendation = status == PackageTrafficLightPolicy.Status.RED &&
                evidenceStatus != PackageTrafficLightPolicy.Status.RED
            val simpleStatus = when {
                blockedRecommendation -> operationStatus.second
                !accessReady && status != PackageTrafficLightPolicy.Status.RED ->
                    "Только просмотр. Чтобы изменить приложение, сначала получи доступ к очистке."
                else -> when (status) {
                PackageTrafficLightPolicy.Status.GREEN -> "Проверено для этой прошивки."
                PackageTrafficLightPolicy.Status.YELLOW -> "Предположительно безопасно. Изменение возможно только после предупреждения."
                PackageTrafficLightPolicy.Status.RED -> TvManagerPresentation.redLockExplanation(
                    protectedInventoryEntry(app) || packagePreview?.isProtected == true,
                    packagePreview?.evidence?.conflict == true, packagePreview != null,
                    operationStatus.second)
                }
            }
            val displayStatus = if (blockedRecommendation) "Изменение заблокировано"
            else if (!accessReady && status != PackageTrafficLightPolicy.Status.RED) "Только просмотр"
            else if (!technicalUi && status == PackageTrafficLightPolicy.Status.RED)
                TvManagerPresentation.redLockLabel(protectedInventoryEntry(app) || packagePreview?.isProtected == true,
                    packagePreview?.evidence?.conflict == true, packagePreview != null)
            else operationStatus.first
            body.addView(infoCard("СВЕТОФОР · $statusLabel",
                displayStatus, if (technicalUi) operationStatus.second else simpleStatus).apply { tag = "package-availability" })
            if (technicalUi) {
            val evidence = packagePreview?.evidence
            val source = when {
                evidence?.conflict == true -> "В справочнике есть предупреждение или указание оставить пакет включённым."
                evidence?.eligible == true -> "Сведения владельцев:\n${evidence.examples}\n" +
                    TvManagerPresentation.evidenceCaution(evidence.variantEvidence)
                packagePreview != null && packagePreview.referenceModels.isNotEmpty() ->
                    "Упоминаний в профилях: ${packagePreview.referenceModels.size}. Одного совпадения названия недостаточно."
                else -> "Для этой модели и прошивки нет доступных сведений о проверке по справочнику."
            }
            body.addView(infoCard("СВИДЕТЕЛЬСТВА", "Модели и прошивки", source).apply { tag = "package-evidence" })
            val diagnostics = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                tag = "package-diagnostics"
            }
            fun buildDiagnosticsIfNeeded() {
                if (diagnostics.childCount != 0) return
                diagnostics.addView(infoCard("ПРОВЕРКИ ПРИ СКАНИРОВАНИИ", scan.packageId,
                    scan.codes.joinToString(" · ") { it.name }).apply { tag = "package-scan-codes" })
                diagnostics.addView(infoCard(
                    app.packageName,
                    when (isDisabled) { true -> "Отключено"; false -> "Включено"; null -> "Не удалось определить" },
                    (if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) "Системное приложение" else "Пользовательское приложение") +
                        "\nUID: ${app.uid}\nУстановлено: $installTime\nОбновлено: $updateTime"
                ))
                diagnostics.addView(infoCard(
                    "ТЕХНИЧЕСКАЯ ОЦЕНКА ПО ПРИЗНАКАМ",
                    analysis.category,
                    "Название пакета, компоненты и разрешения дают справочную подсказку. Решение об изменении показано выше.\n" +
                        analysis.limitation
                ))
                diagnostics.addView(infoCard(
                    "КОМПОНЕНТЫ",
                    "Служб: ${packageInfo.services?.size ?: 0} · Приёмников: ${packageInfo.receivers?.size ?: 0} · Activity: ${packageInfo.activities?.size ?: 0}",
                    "Это декларации из PackageManager. Они не подтверждают, что компонент сейчас запущен или использует разрешения."
                ))
                diagnostics.addView(infoCard(
                    "РАЗРЕШЕНИЯ",
                    "${permissions.size} запрошено · $grantedCount выдано · $deniedCount не выдано",
                    "Статус рассчитан по фактической проверке PackageManager. Отсутствие разрешения не означает ошибку приложения."
                ))
                if (permissions.isEmpty()) {
                    diagnostics.addView(infoCard("Разрешения не запрошены", "Список пуст", "Пакет не объявил permissions в манифесте."))
                } else {
                    permissions.forEach { (permission, granted, label) ->
                        diagnostics.addView(infoCard(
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
            val toggleDiagnostics = tvButton("Показать технические подробности") {
                val expanded = diagnostics.visibility != View.VISIBLE
                if (expanded) buildDiagnosticsIfNeeded()
                diagnostics.visibility = if (expanded) View.VISIBLE else View.GONE
                body.findViewWithTag<TextView>("package-diagnostics-toggle")?.text =
                    if (expanded) "Скрыть технические подробности" else "Показать технические подробности"
            }.apply { tag = "package-diagnostics-toggle" }
            body.addView(toggleDiagnostics, LinearLayout.LayoutParams(-1, -2))
            body.addView(diagnostics, LinearLayout.LayoutParams(-1, -2))
            }

            }
            }
        } catch (error: Exception) {
            runOnUiThread {
                if (!obsolete() && !isFinishing && !isDestroyed && page == "panel" && activePanelTitle.startsWith("Пакет ·")) {
                    showPanel("Пакет · ${app.packageName}") { body ->
                        body.addView(infoCard("ОШИБКА АНАЛИЗА", "Не удалось получить сведения",
                            error.message ?: "PackageManager недоступен"))
                    }
                }
            }
        } finally {
            afterPackageDetailsScanForTest?.invoke()
        }
        }
    }

    private fun refreshTvManagerScreen() {
        if (page != "panel") return
        when {
            isManagerSettingsPanel() -> showTvManagerSettings(mode = managerSettingsMode)
            activePanelTitle.startsWith("Ручная очистка") -> showTvManualCleanup(tvManagerManualFilter)
            activePanelTitle == "Автоматическая очистка" -> showTvAutomaticCleanup()
            activePanelTitle == "Журнал операций" -> showTvOperationLog()
        }
    }

    // Keep feedback on the focused control even if firmware suppresses Toasts.
    private var returningFromAdbSettings = false
    private var adbFeedback = ""
    private var settingsUnavailable = false

    internal var adbSettingsLauncher: (String) -> Unit = { action -> startActivity(Intent(action)) }

    private fun openAdbSettings() {
        returningFromAdbSettings = true
        settingsUnavailable = false
        try {
            adbSettingsLauncher(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            return
        } catch (_: RuntimeException) {
            // OEMs may expose developer options only inside their general TV
            // Settings, not via the standard development-settings Intent.
        }
        try {
            adbFeedback = "Открой «Для разработчиков» и включи «Отладка по USB» или «Отладка по сети», если такой пункт есть. После возврата проверим доступ."
            updateAdbButton()
            adbSettingsLauncher(Settings.ACTION_SETTINGS)
            Toast.makeText(this, "В настройках ТВ найди «Для разработчиков» и отладку.", Toast.LENGTH_LONG).show()
        } catch (_: RuntimeException) {
            returningFromAdbSettings = false
            settingsUnavailable = true
            adbFeedback = "ТВ не открыл настройки разработчика. Если включить доступную отладку не удаётся, доступен только просмотр."
            updateAdbButton()
        }
    }

    @Volatile private var adbAttempt = 0
    internal var legacyAdbConnect: () -> Boolean = { localAdbShellBridge.connectLegacy() }
    internal var adbPairingSuggested: () -> Boolean = { localAdbShellBridge.shouldOfferPairing() }

    private fun adbLabel() = when {
        tvManagerAdbInFlight -> "Получаем доступ…"
        verifiedAdbAccessReady() -> "Проверить доступ"
        adbFeedback.isNotEmpty() && !settingsUnavailable -> "Настройки ТВ"
        else -> "Получить доступ"
    }

    private fun adbStatus() = when {
        tvManagerAdbInFlight -> "Подключаем ADB… Подтверди отладку, если ТВ попросит."
        verifiedAdbAccessReady() -> "Доступ получен"
        adbFeedback.isNotEmpty() -> adbFeedback +
            if (isManagerSettingsPanel() && !settingsUnavailable) " OK — настройки ТВ." else ""
        else -> "Только просмотр. Для изменений включи отладку по USB/сети в настройках ТВ и получи доступ."
    }

    private fun showAdbRetryAction(): Boolean = !tvManagerAdbInFlight &&
        !verifiedAdbAccessReady() && adbFeedback.isNotEmpty() && !settingsUnavailable

    private fun showAdbPairingAction(): Boolean = !tvManagerAdbInFlight &&
        !verifiedAdbAccessReady() && adbFeedback.isNotEmpty() && adbPairingSuggested()

    private fun adbButton(managerSettings: Boolean = false) = LinearLayout(this).apply {
        // Manager errors can grow to several lines after the focused button is pressed.
        // Measure that message at the full panel width, independently of the action.
        orientation = if (managerSettings) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = if (managerSettings) Gravity.START else Gravity.CENTER_VERTICAL
        addView(tvNote(adbStatus()).apply {
            tag = "tv-adb-status"
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(4), dp(10), dp(6))
        }, if (managerSettings) LinearLayout.LayoutParams(-1, -2)
            else LinearLayout.LayoutParams(0, -2, 1f))
        addView(tvButton(adbLabel()) {
            if (!tvManagerAdbInFlight) {
                if (adbFeedback.isNotEmpty() && !verifiedAdbAccessReady() && !settingsUnavailable) openAdbSettings()
                else connectTvManagerAdb()
            }
        }.apply { tag = "tv-adb-connect" }, LinearLayout.LayoutParams(if (managerSettings) -1 else -2, -2))
        if (managerSettings) {
            // If Settings already exists, a failed connection used to leave only
            // the Settings action. Retry directly after a transient timeout or
            // an RSA prompt, without another trip through the system menu.
            addView(tvButton("Повторить подключение") {
                if (showAdbRetryAction()) connectTvManagerAdb()
            }.apply {
                tag = "tv-adb-retry"
                visibility = if (showAdbRetryAction()) View.VISIBLE else View.GONE
            }, LinearLayout.LayoutParams(-1, -2))
            addView(tvButton("Сопряжение по Wi-Fi") {
                if (showAdbPairingAction()) showTvManagerAdbPairingDialog()
            }.apply {
                tag = "tv-adb-pair"
                visibility = if (showAdbPairingAction()) View.VISIBLE else View.GONE
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun updateAdbButton() {
        val primary = root.findViewWithTag<TextView>("tv-adb-connect")
        primary?.text = adbLabel()
        root.findViewWithTag<TextView>("tv-adb-status")?.text = adbStatus()
        root.findViewWithTag<View>("tv-adb-retry")?.let { retry ->
            val visible = showAdbRetryAction()
            if (!visible && retry.hasFocus()) primary?.requestFocus()
            retry.visibility = if (visible) View.VISIBLE else View.GONE
        }
        root.findViewWithTag<View>("tv-adb-pair")?.let { pairing ->
            val visible = showAdbPairingAction()
            if (!visible && pairing.hasFocus()) primary?.requestFocus()
            pairing.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    private var adbWork: Future<*>? = null
    private fun cancelAdbAttempt(message: String) {
        adbAttempt++
        adbWork?.cancel(true)
        localAdbShellBridge.disconnect()
        tvManagerAdbInFlight = false
        adbFeedback = message
        updateAdbButton()
    }

    private fun maybeReconnectTvManagerAdb() {
        if (activityDestroyed || isFinishing || isDestroyed) return
        if (!tvManagerReconnect.claim(prefs.getBoolean("tv_manager_adb_previously_authorized", false),
                localAdbShellBridge.hasPersistentIdentity(), verifiedAdbAccessReady(), tvManagerAdbInFlight)) return
        // Only on manager entry, never on app startup. Never request a new pairing code automatically.
        if (Build.VERSION.SDK_INT < 30) startAdbAttempt(connect = legacyAdbConnect)
        else startAdbAttempt { localAdbShellBridge.connectAvailable() }
    }

    private fun verifiedAdbAccessReady(): Boolean =
        tvManagerShellUid in listOf(0, 2000) && localAdbShellBridge.isConnected &&
            runCatching { tvManagerShellService?.uid == tvManagerShellUid }.getOrDefault(false)

    private fun connectTvManagerAdb() {
        if (tvManagerAdbInFlight || activityDestroyed || isFinishing || isDestroyed) return
        tvManagerReconnect.markExplicitAttempt()
        when {
            Build.VERSION.SDK_INT < 30 -> startAdbAttempt(connect = legacyAdbConnect)
            else -> startAdbAttempt { localAdbShellBridge.connectAvailable() }
        }
    }

    private fun startAdbAttempt(onComplete: ((Boolean) -> Unit)? = null, connect: () -> Boolean) {
        if (tvManagerAdbInFlight || activityDestroyed || isFinishing || isDestroyed) return
        invalidateManualDisplay()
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
            cancelAdbAttempt("ТВ не подтвердил доступ вовремя. Открой настройки отладки.")
            if (reconnect && root === requestingRoot.get()) refreshTvManagerScreen()
            onComplete?.invoke(false)
        }
        handler.postDelayed(timeout, 90_000L)
        // Serialize attempts. A timed-out transport must never grant package access.
        adbWork = tvManagerAdbExecutor.submit {
            if (activityDestroyed || attempt != adbAttempt) return@submit
            val result = runCatching { connect() }
            val ready = result.getOrNull() == true && localAdbShellBridge.isConnected &&
                localAdbShellBridge.connectedUid in listOf(0, 2000)
            val message = result.exceptionOrNull()?.let {
                "ADB: ${LocalAdbShellBridge.legacyFailureReason(it)}. Проверь отладку и разрешение на ТВ."
            } ?: localAdbShellBridge.status
            if (activityDestroyed || attempt != adbAttempt) {
                localAdbShellBridge.disconnect()
                return@submit
            }
            runOnUiThread {
                handler.removeCallbacks(timeout)
                if (attempt != adbAttempt || activityDestroyed || isFinishing || isDestroyed) {
                    if (attempt == adbAttempt) localAdbShellBridge.disconnect()
                    return@runOnUiThread
                }
                tvManagerAdbInFlight = false
                adbFeedback = if (ready) "" else message
                if (ready) {
                    tvManagerShellUid = localAdbShellBridge.connectedUid
                    tvManagerAccessMode = if (tvManagerShellUid == 0) PackageOperationPolicy.AccessMode.LOCAL_ADB_ROOT
                        else PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL
                    tvManagerShellService = localAdbShellBridge.binderService
                    prefs.edit().putBoolean("tv_manager_adb_previously_authorized", true).apply()
                }
                updateAdbButton()
                // An Android 11+ TV can expose legacy debugging, so connection
                // failure must not imply pairing is needed. Offer it explicitly
                // in the manager settings, never open the code dialog by itself.
                if (ready || reconnect) refreshTvManagerScreen()
                onComplete?.invoke(ready)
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
        RftvDialogThemePolicy.builder(this, isDarkTheme())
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

    @Volatile internal var beforeAutomaticIntegrityReadForTest: (() -> Unit)? = null
    @Volatile internal var beforeAutomaticCandidatesReadForTest: (() -> Unit)? = null
    @Volatile internal var afterAutomaticScanForTest: (() -> Unit)? = null

    internal fun showTvAutomaticCleanup() {
        val generation = ++tvManagerInventoryGeneration
        val technicalUi = tvManagerTechnicalUi()
        val channelReady = verifiedAdbAccessReady()
        val operationGate = TvManagerScreenOperationGate()
        val detached = java.util.concurrent.atomic.AtomicBoolean()
        val resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = "automatic-cleanup-results"
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) { detached.set(true) }
            })
        }
        resultContainer.addView(tvNote("Проверяем приложения…").apply { tag = "automatic-cleanup-loading" })
        showPanel("Автоматическая очистка", fullScreen = true, compactHeader = true) { body ->
            body.addView(resultContainer)
        }
        fun obsolete() = detached.get() || generation != tvManagerInventoryGeneration || activityDestroyed
        tvManagerExecutor.execute {
            try {
            if (obsolete()) return@execute
            beforeAutomaticIntegrityReadForTest?.invoke()
            if (obsolete()) return@execute
            var profileSupported = false
            val scanResult = runCatching {
                check(tvManagerController.integrityVerified()) {
                    "Хранилище snapshot/journal не прошло проверку целостности. Автоматическая очистка заблокирована; открой «Журнал операций» для диагностики."
                }
                if (obsolete()) return@execute
                profileSupported = tvManagerController.hasExactCleanupProfile()
                if (obsolete()) return@execute
                beforeAutomaticCandidatesReadForTest?.invoke()
                if (obsolete()) return@execute
                tvManagerController.automaticCandidates()
            }
            if (obsolete()) return@execute
            val candidates = scanResult.getOrDefault(emptyList())
            val scanFailed = scanResult.isFailure
            scanResult.exceptionOrNull()?.let { Log.w("RFTVManager", "Automatic cleanup preview unavailable", it) }
            runOnUiThread {
                if (obsolete() || isFinishing || isDestroyed ||
                    page != "panel" || activePanelTitle != "Автоматическая очистка") return@runOnUiThread
                resultContainer.removeAllViews()
                resultContainer.addView(tvNote(TvManagerPresentation.automaticStatus(
                    scanFailed, profileSupported, channelReady, candidates.size)))
                if (scanFailed) {
                    resultContainer.addView(tvNote(if (technicalUi) "Проверь журнал операций и повтори проверку. Пакеты не изменены."
                        else "Проверка не завершена. Повтори попытку. Пакеты не изменены."))
                    resultContainer.addView(tvButton("Повторить проверку") { showTvAutomaticCleanup() })
                }
                if (!scanFailed && !profileSupported) resultContainer.addView(tvNote(
                    "Автоматическая очистка недоступна. В ручной очистке можно проверить рекомендации для похожих ТВ."))
                if (!scanFailed && candidates.isNotEmpty()) {
                    candidates.forEach { candidate ->
                        resultContainer.addView(infoCard(
                            if (technicalUi) candidate.label else "ПРИЛОЖЕНИЕ",
                            if (technicalUi) candidate.packageName else candidate.label,
                            if (technicalUi) "${candidate.profileNote ?: "Нет подтверждённого описания"}\nПроверено для этой прошивки. Данные приложения сохранятся."
                            else "Проверено для этой прошивки. Данные приложения сохранятся."
                        ))
                    }
                }
                if (candidates.isNotEmpty() && channelReady) {
                    resultContainer.addView(tvButton("Отключить безопасные пакеты") {
                        val summary = candidates.joinToString("\n") { if (technicalUi) "• ${it.label} — ${it.packageName}" else "• ${it.label}" }
                        confirmAutomaticCleanup(summary) {
                            if (!operationGate.tryBegin(generation == tvManagerInventoryGeneration &&
                                    !activityDestroyed && !isFinishing && !isDestroyed &&
                                    page == "panel" && activePanelTitle == "Автоматическая очистка" &&
                                    resultContainer.isAttachedToWindow,
                                    "Проверяем и отключаем подтверждённые пакеты…")) return@confirmAutomaticCleanup
                            invalidateManualDisplay()
                            resultContainer.removeAllViews()
                            resultContainer.addView(tvNote(requireNotNull(operationGate.message)))
                            tvManagerExecutor.execute {
                                val result = try {
                                    tvManagerController.disableAutomaticBatch(true, candidates.map { it.packageName })
                                } catch (error: Exception) {
                                    Log.e("RFTVManager", "Automatic package operation result unavailable", error)
                                    TvManagerPackageController.BatchResult(false, 0,
                                        "Результат не подтверждён. Проверь состояние пакетов и журнал операций.")
                                }
                                runOnUiThread {
                                    if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing || isDestroyed ||
                                        page != "panel" || activePanelTitle != "Автоматическая очистка") return@runOnUiThread
                                    val details = if (result.rollbackMessages.isEmpty()) "" else "\n" + result.rollbackMessages.joinToString("\n")
                                    Toast.makeText(this, result.message + details, Toast.LENGTH_LONG).show()
                                    showTvAutomaticCleanup()
                                }
                            }
                        }
                    }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(10) })
                } else if (!scanFailed) {
                    if (profileSupported && !channelReady) {
                        resultContainer.addView(adbButton(), LinearLayout.LayoutParams(-1, -2))
                    }
                    resultContainer.addView(tvButton("Открыть ручную очистку") {
                        navigateToNestedPanel({ showTvAutomaticCleanup() }) { showTvManualCleanup() }
                    }, LinearLayout.LayoutParams(-2, dp(48)).apply { topMargin = dp(8) })
                }
                // The initial loading note has no controls; request focus when real actions arrive.
                if (currentFocus == null || currentFocus is ScrollView) requestFirstFocusable(resultContainer)
            }
            } finally { afterAutomaticScanForTest?.invoke() }
        }
        maybeReconnectTvManagerAdb()
    }
    private data class ManualPackageRow(
        val app: ApplicationInfo,
        val label: String,
        val preview: TvManagerPackageController.Preview?,
        val disabled: Boolean,
        val snapshot: TvManagerOperationStore.Snapshot?,
        val status: PackageTrafficLightPolicy.Status,
        val trace: DecisionTrace
    )

    private data class ManualDisplayRow(
        val app: ApplicationInfo, val label: String, val disabled: Boolean,
        val status: PackageTrafficLightPolicy.Status
    )

    private var manualDisplayRows: List<ManualDisplayRow> = emptyList()
    private var manualDisplayEpoch = 0

    private data class TvManagerResumeRefresh(
        val title: String, val panel: View, val filter: String,
        val focusTag: String?, val packageId: String?, val scrollY: Int?,
        val rows: List<ManualDisplayRow>
    )
    private var tvManagerResumeRefresh: TvManagerResumeRefresh? = null

    private fun rememberTvManagerBeforePause() {
        tvManagerResumeRefresh = null
        if (!::root.isInitialized || isFinishing || activityDestroyed || page != "panel" ||
            activePanelTitle !in setOf("Ручная очистка", "Автоматическая очистка", "Данные по ТВ", "Журнал операций")) return
        val focused = currentFocus
        val focusTag = focused?.tag as? String
        var packageId: String? = null
        var scrollY: Int? = null
        var ancestor: View? = focused
        while (ancestor != null) {
            val tag = ancestor.tag as? String
            if (tag?.startsWith("package-row:") == true) packageId = tag.substringAfter(':').substringAfter(':')
            if (ancestor is ScrollView) scrollY = ancestor.scrollY
            ancestor = ancestor.parent as? View
        }
        tvManagerResumeRefresh = TvManagerResumeRefresh(activePanelTitle, root, tvManagerManualFilter,
            focusTag, packageId, scrollY, manualDisplayRows.toList())
        // Reject stale previews/dialog actions from the paused screen. Already
        // accepted operations keep running on the serialized controller executor.
        tvManagerInventoryGeneration++
    }

    private fun refreshTvManagerAfterResume() {
        val saved = tvManagerResumeRefresh ?: return
        tvManagerResumeRefresh = null
        // A HOME intent or other navigation while paused wins; never reopen a
        // panel the user left. The resumed inventory is authoritative again.
        if (page != "panel" || activePanelTitle != saved.title || root !== saved.panel ||
            activityDestroyed || isFinishing || isDestroyed) return
        when (saved.title) {
            "Ручная очистка" -> {
                val infoId = saved.focusTag?.takeIf { it.startsWith("manual-info:") }?.removePrefix("manual-info:")
                if (infoId == null) tvManagerFocusPackage = saved.packageId
                val filterFocus = saved.focusTag?.takeIf { it.startsWith("manual-filter:") || it == "manual-report" }
                showTvManualCleanup(saved.filter, infoId, saved.scrollY, neutralManualRows(saved.rows), filterFocus)
            }
            "Автоматическая очистка" -> showTvAutomaticCleanup()
            "Данные по ТВ" -> showTvDeviceInfo()
            "Журнал операций" -> showTvOperationLog()
        }
    }

    private fun invalidateManualDisplay() {
        manualDisplayRows = emptyList()
        manualDisplayEpoch++
    }

    private fun neutralManualRows(rows: List<ManualDisplayRow>) = rows.map {
        ManualPackageRow(it.app, it.label, null, it.disabled, null, it.status,
            DecisionTrace.unavailable(it.app.packageName, null, TraceCode.NO_PREVIEW))
    }

    internal fun openManualInventoryFromSettings() {
        val rows = neutralManualRows(manualDisplayRows)
        showTvManualCleanup(if (rows.isEmpty()) "Все" else tvManagerManualFilter, previousRows = rows)
    }

    @Volatile internal var beforeManualInventoryScan: (() -> Unit)? = null

    private fun showTvManualCleanup(initialFilter: String = "Все", returnInfo: String? = null,
                                    scrollY: Int? = null, previousRows: List<ManualPackageRow> = emptyList(),
                                    focusTag: String? = null) {
        val generation = ++tvManagerInventoryGeneration
        val displayEpoch = manualDisplayEpoch
        val technicalUi = tvManagerTechnicalUi()
        tvManagerManualFilter = initialFilter
        val channelReady = verifiedAdbAccessReady()
        showPanel("Ручная очистка", fullScreen = true, compactHeader = true,
            preferredFocusTag = returnInfo?.let { "manual-info:$it" } ?: focusTag) { body ->
            if (!technicalUi) body.addView(tvNote(LauncherHelpText.trafficLegend).apply { tag = "manual-traffic-help" })
            if (!channelReady) {
                body.addView(tvNote(if (technicalUi) "Цвет показывает данные базы. Изменения доступны после проверки безопасности и подключения ADB."
                    else "Для отключения и восстановления приложений нужен доступ."))
                body.addView(adbButton())
            }
            val list = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                tag = "manual-packages"
            }
            val detached = java.util.concurrent.atomic.AtomicBoolean()
            val pendingIcons = mutableListOf<Pair<String, ImageView>>()
            val visibleBounds = android.graphics.Rect()
            val loadVisibleIcons = Runnable {
                if (list.isAttachedToWindow && !detached.get()) {
                    val iterator = pendingIcons.iterator()
                    while (iterator.hasNext()) {
                        val (id, icon) = iterator.next()
                        if (icon.isShown && icon.getGlobalVisibleRect(visibleBounds) &&
                            visibleBounds.width() > 0 && visibleBounds.height() > 0) {
                            iterator.remove()
                            loadCatalogIcon(id, icon, sizeDp = 42)
                        }
                    }
                }
            }
            fun scheduleVisibleIcons() {
                list.removeCallbacks(loadVisibleIcons)
                list.postOnAnimation(loadVisibleIcons)
            }
            val iconScrollListener = android.view.ViewTreeObserver.OnScrollChangedListener { scheduleVisibleIcons() }
            var iconObserver: android.view.ViewTreeObserver? = null
            list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scheduleVisibleIcons() }
            list.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {
                    iconObserver = list.viewTreeObserver.also { it.addOnScrollChangedListener(iconScrollListener) }
                    scheduleVisibleIcons()
                }
                override fun onViewDetachedFromWindow(view: View) {
                    detached.set(true)
                    iconObserver?.takeIf { it.isAlive }?.removeOnScrollChangedListener(iconScrollListener)
                    iconObserver = null
                    list.removeCallbacks(loadVisibleIcons)
                    pendingIcons.clear()
                }
            })
            fun scanObsolete() = detached.get() || activityDestroyed || generation != tvManagerInventoryGeneration
            // The panel already owns the vertical ScrollView. Keep the package list
            // in that same scroll hierarchy to avoid a fixed-height nested scroller
            // fighting the outer panel on TV resolutions.
            var rows = previousRows
            var infoToRestore = returnInfo
            var scrollToRestore = scrollY
            var inventoryLoaded = false
            var storeBlocked = false
            var scanError: String? = null
            val operationGate = TvManagerScreenOperationGate()
            fun currentManualPanel() = !scanObsolete() && !isFinishing && !isDestroyed &&
                page == "panel" && activePanelTitle == "Ручная очистка" && list.isAttachedToWindow

            var selectedTrafficFilter = initialFilter

            fun editable(item: ManualPackageRow) = manualSwitchEditable(item.app, item.preview,
                inventoryLoaded && channelReady && !storeBlocked, item.disabled, item.snapshot != null) &&
                item.snapshot?.enableRollback != true
            fun availableYellow(item: ManualPackageRow) = item.status == PackageTrafficLightPolicy.Status.YELLOW &&
                !item.disabled && editable(item)

            fun render() {
                list.removeCallbacks(loadVisibleIcons)
                pendingIcons.clear()
                list.removeAllViews()
                operationGate.message?.let { message ->
                    root.findViewWithTag<TextView>("manual-report")?.isEnabled = false
                    list.addView(tvNote(message).apply { tag = "manual-operation-progress" })
                    return
                }
                if (!inventoryLoaded && rows.isEmpty()) {
                    list.addView(tvNote("Читаем список приложений…"))
                    return
                }
                if (scanError != null) {
                    list.addView(infoCard("ПРОВЕРКА НЕДОСТУПНА", "Список не подтверждён · изменения заблокированы", scanError ?: "Неизвестная ошибка"))
                    list.addView(tvButton("Повторить проверку") {
                        if (currentManualPanel() && operationGate.message == null) {
                            showTvManualCleanup(selectedTrafficFilter, focusTag = "manual-filter:$selectedTrafficFilter")
                        }
                    }.apply { tag = "manual-inventory-retry" }, LinearLayout.LayoutParams(-1, -2))
                    return
                }
                if (storeBlocked) {
                    list.addView(infoCard("ПРОВЕРКА НЕДОСТУПНА", "Журнал не прошёл проверку",
                        "Доступен только просмотр. Все изменения заблокированы."))
                }
                if (!inventoryLoaded) list.addView(tvNote("Обновляем список…").apply { tag = "manual-refreshing" })
                val filtered = rows.filter { item ->
                    val status = item.status
                    PackageTrafficLightPolicy.matchesFilter(status, selectedTrafficFilter)
                }
                val yellowFound = rows.count { it.status == PackageTrafficLightPolicy.Status.YELLOW }
                val unresolved = rows.count { it.preview?.evidence?.eligible == true &&
                    it.preview.dependenciesVerified == false && !it.preview.isProtected }
                if (technicalUi && unresolved > 0) list.addView(tvNote("Не завершена проверка безопасности: $unresolved. Эти приложения заблокированы; подробности — по кнопке i."))
                val rawMatches = rows.count { it.preview?.rawPrimaryMatch == true }
                val donorMatched = rows.count { it.preview?.evidence?.eligible == true }
                val protectedRecommendations = rows.count {
                    it.preview?.evidence?.eligible == true && it.preview.isProtected
                }
                val yellowAvailable = rows.count(::availableYellow)
                val description = if (!inventoryLoaded) " · Обновляем сведения"
                else if (selectedTrafficFilter == "Жёлтые")
                    if (technicalUi) TvManagerPresentation.manualYellowSummary(rawMatches, donorMatched, protectedRecommendations,
                        yellowFound, yellowAvailable)
                    else " · Можно отключить: $yellowAvailable"
                else if (selectedTrafficFilter == "Все") {
                    val green = rows.count { it.status == PackageTrafficLightPolicy.Status.GREEN }
                    val red = rows.size - green - yellowFound
                    " · Зелёные: $green · Жёлтые: $yellowFound · Красные: $red"
                } else ""
                list.addView(tvNote((if (technicalUi) "Пакеты" else "Приложения") + " · ${filtered.size} из ${rows.size}$description").apply { tag = "manual-package-count" })
                // This action is intentionally only on the Manual/YELLOW filter.
                // All entries start unchecked and the confirmed set is revalidated
                // by the controller before every reversible state change.
                val yellowCandidates = filtered.filter {
                    it.status == PackageTrafficLightPolicy.Status.YELLOW && !it.disabled &&
                        editable(it) && it.preview?.requiresIndividualWarning == false
                }
                if (inventoryLoaded && !storeBlocked && channelReady && selectedTrafficFilter == "Жёлтые" && yellowCandidates.isNotEmpty()) {
                    list.addView(tvButton("Выбрать для отключения (${yellowCandidates.size})") {
                        val checked = BooleanArray(yellowCandidates.size)
                        val darkDialog = isDarkTheme()
                        RftvDialogThemePolicy.builder(this, darkDialog)
                            .setTitle("Выбери пакеты вручную")
                            .setMultiChoiceItems(yellowCandidates.map { "${it.label} · ${it.app.packageName}" }.toTypedArray(), checked) {
                                _, index, value -> checked[index] = value
                            }
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Проверить") { _, _ ->
                                val selected = yellowCandidates.filterIndexed { index, _ -> checked[index] }
                                if (selected.isEmpty()) {
                                    Toast.makeText(this, "Не выбрано ни одного пакета.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val summary = selected.joinToString("\n") { "• ${it.label} — ${it.app.packageName}" }
                                    RftvDialogThemePolicy.builder(this, darkDialog)
                                        .setTitle("Отключить выбранные жёлтые?")
                                        .setMessage(
                                            "Отключение проверяли на других ТВ, но не на этой прошивке. " +
                                                "Функции выбранных приложений могут перестать работать.\n\n$summary\n\n" +
                                                "RFTV проверит каждый пакет, сохранит исходное состояние и при первой ошибке попытается восстановить изменённые пакеты."
                                        )
                                        .setNegativeButton("Отмена", null)
                                        .setPositiveButton("Отключить выбранные") { _, _ ->
                                            if (operationGate.tryBegin(currentManualPanel(),
                                                    "Проверяем и отключаем выбранные пакеты…")) {
                                                invalidateManualDisplay()
                                                render()
                                                tvManagerExecutor.execute {
                                                    val result = try {
                                                        tvManagerController.disableManualBatch(
                                                            true, selected.map { it.app.packageName })
                                                    } catch (error: Exception) {
                                                        Log.e("RFTVManager", "Manual batch result unavailable", error)
                                                        TvManagerPackageController.BatchResult(false, 0,
                                                            "Результат не подтверждён. Проверь состояние пакетов и журнал операций.")
                                                    }
                                                    runOnUiThread {
                                                        if (generation != tvManagerInventoryGeneration || activityDestroyed ||
                                                            isFinishing || isDestroyed || page != "panel" ||
                                                            activePanelTitle != "Ручная очистка") return@runOnUiThread
                                                        val details = result.rollbackMessages.joinToString("\n")
                                                        RftvDialogThemePolicy.builder(this, darkDialog)
                                                            .setTitle("Результат ручной операции")
                                                            .setMessage(result.message + if (details.isBlank()) "" else "\n$details")
                                                            .setPositiveButton("Закрыть") { _, _ -> showTvManualCleanup("Жёлтые") }
                                                            .setOnCancelListener { showTvManualCleanup("Жёлтые") }
                                                            .show()
                                                    }
                                                }
                                            }
                                        }.show()
                                }
                            }.show()
                    }.apply { tag = "manual-yellow-batch" }, LinearLayout.LayoutParams(-1, dp(48)).apply {
                        bottomMargin = dp(8)
                    })
                }
                if (filtered.isEmpty()) {
                    list.addView(infoCard("Нет пакетов в этой группе", "Выбери другой цветовой фильтр", ""))
                }
                filtered.forEach { item ->
                    val app = item.app
                    val label = item.label
                    val preview = item.preview
                    val disabled = item.disabled
                    val owned = item.snapshot
                    val protected = protectedInventoryEntry(app) || preview?.isProtected == true
                    val trafficLight = item.status
                    val trafficLabel = PackageTrafficLightPolicy.label(trafficLight)
                    val trafficColor = when (trafficLight) {
                        PackageTrafficLightPolicy.Status.RED -> 0xFFE45C64.toInt()
                        PackageTrafficLightPolicy.Status.YELLOW -> 0xFFE6B84D.toInt()
                        PackageTrafficLightPolicy.Status.GREEN -> 0xFF55B982.toInt()
                    }
                    val suspended = preview?.isSuspended == true
                    val evidenceColor = inventoryStatus(app, preview)
                    val trafficContext = if (trafficLight == PackageTrafficLightPolicy.Status.RED &&
                        evidenceColor != PackageTrafficLightPolicy.Status.RED && !protected)
                        "Изменение заблокировано · i"
                    else TvManagerPresentation.rowStatus(trafficLight, protected,
                        preview?.evidence?.variantEvidence == true, channelReady, editable(item),
                        storeBlocked, disabled, preview?.evidence?.conflict == true, preview != null)
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(4), dp(12), dp(4))
                        background = RftvDesignSystem.interactiveSurface(
                            this@MainActivity, false, RftvDesignSystem.Radius.CONTROL, isDarkTheme()
                        )
                        isFocusable = false
                    }
                    row.addView(View(this).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(trafficColor)
                        }
                    }, LinearLayout.LayoutParams(dp(12), dp(12)).apply { rightMargin = dp(10) })
                    val packageIcon = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = appIconImageMask()
                        clipToOutline = true
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        isFocusable = false
                    }
                    row.addView(createAppIconFrame(packageIcon), LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                        rightMargin = dp(10)
                    })
                    val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    fun openDetails() {
                        if (!inventoryLoaded) return
                        val id = app.packageName
                        val filter = selectedTrafficFilter
                        tvManagerFocusPackage = id
                        val viewport = body.parent as? ScrollView
                        val offset = viewport?.scrollY
                        val readOnly = rows.map { it.copy(app = ApplicationInfo(it.app), preview = null, snapshot = null) }
                        val detailsEpoch = manualDisplayEpoch
                        navigateToNestedPanel({
                            showTvManualCleanup(filter, id, offset,
                                if (detailsEpoch == manualDisplayEpoch) readOnly else emptyList())
                        }) { showTvPackageDetails(app, item.trace) }
                    }
                    val titleView = tvNote(label).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setPadding(0, 0, 0, 0)
                    }
                    val detailView = TextView(this).apply {
                        text = if (!inventoryLoaded) "Обновляем сведения"
                        else "${if (suspended) "Приостановлено" else if (disabled) "Отключено" else "Включено"} · $trafficLabel · $trafficContext"
                        textSize = sp(RftvDesignSystem.Size.TV_PACKAGE_DETAIL_SP)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        maxLines = 2
                    }
                    textColumn.addView(titleView)
                    textColumn.addView(detailView)
                    detailView.setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
                    row.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
                    val toggleAction = ManualPackageTogglePolicy.action(disabled, owned != null)
                    val enablingPreExisting = disabled && owned == null && preview?.canEnablePreExisting == true
                    val toggle = manualSwitch(app, label, preview, inventoryLoaded && channelReady && !storeBlocked, disabled, owned != null)
                    if (owned?.enableRollback == true) {
                        toggle.isEnabled = false
                        toggle.isClickable = false
                        toggle.isFocusable = false
                    }
                    val toggleEnabled = toggle.isEnabled
                    val announcedAction = when {
                        enablingPreExisting -> TvManagerPresentation.SwitchAction.ENABLE
                        toggleAction == ManualPackageTogglePolicy.Action.RESTORE -> TvManagerPresentation.SwitchAction.RESTORE
                        trafficLight == PackageTrafficLightPolicy.Status.YELLOW -> TvManagerPresentation.SwitchAction.DISABLE_WITH_WARNING
                        else -> TvManagerPresentation.SwitchAction.DISABLE
                    }
                    val details = detailView.text.toString()
                    toggle.contentDescription = TvManagerPresentation.switchDescription(
                        label.ifBlank { app.packageName }, details, toggleEnabled, announcedAction,
                        rollbackRequired = owned?.enableRollback == true, refreshing = !inventoryLoaded)
                    toggle.accessibilityDelegate = object : View.AccessibilityDelegate() {
                        override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            info.contentDescription = TvManagerPresentation.switchDescription(
                                label.ifBlank { app.packageName }, details, host.isEnabled, announcedAction,
                                rollbackRequired = owned?.enableRollback == true, refreshing = !inventoryLoaded)
                        }
                    }
                    fun resetToggle(button: android.widget.Switch) {
                        button.isEnabled = toggleEnabled && localAdbShellBridge.isConnected
                        if (button.isEnabled) button.requestFocus()
                    }
                    toggle.bindPackageRequest(!disabled, toggleEnabled) { button ->
                        tvManagerFocusPackage = app.packageName
                        fun applyChange(confirmedWarning: Boolean) {
                            if (!operationGate.tryBegin(currentManualPanel(), "Проверяем и изменяем пакет…")) return
                            invalidateManualDisplay()
                            render()
                            tvManagerExecutor.execute {
                                val result = try {
                                    when {
                                        enablingPreExisting -> tvManagerController.enablePreExisting(app.packageName)
                                        toggleAction == ManualPackageTogglePolicy.Action.RESTORE ->
                                            tvManagerController.restore(app.packageName)
                                        else -> tvManagerController.disable(
                                            app.packageName, PackageOperationPolicy.Mode.MANUAL, confirmedWarning, trafficLight,
                                            expectedIndividualWarning = preview?.requiresIndividualWarning)
                                    }
                                } catch (error: Exception) {
                                    Log.e("RFTVManager", "Single package operation result unavailable", error)
                                    TvManagerPackageController.OperationResult(false,
                                        "Результат не подтверждён. Проверь состояние пакета и журнал операций.")
                                }
                                runOnUiThread {
                                    if (generation != tvManagerInventoryGeneration || activityDestroyed || isFinishing ||
                                        isDestroyed || page != "panel" || activePanelTitle != "Ручная очистка") return@runOnUiThread
                                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                                    showTvManualCleanup(selectedTrafficFilter)
                                }
                            }
                        }
                        when {
                            enablingPreExisting || toggleAction == ManualPackageTogglePolicy.Action.RESTORE ||
                                (toggleAction == ManualPackageTogglePolicy.Action.DISABLE &&
                                    trafficLight == PackageTrafficLightPolicy.Status.GREEN) -> applyChange(false)
                            toggleAction == ManualPackageTogglePolicy.Action.DISABLE &&
                                trafficLight == PackageTrafficLightPolicy.Status.YELLOW -> {
                                confirmYellowPackageDisable(label, preview?.takeIf { it.requiresIndividualWarning }?.decision?.reason,
                                    preview?.evidence?.variantEvidence == true, { resetToggle(button) }) { applyChange(true) }
                            }
                            else -> resetToggle(button)
                        }
                    }
                    val info = manualPackageControls(row, toggle, label) { openDetails() }
                    info.tag = "manual-info:${app.packageName}"
                    info.contentDescription = "Информация о пакете $label · " +
                        if (!inventoryLoaded) "Обновляем сведения" else detailView.text.toString()
                    row.tag = "package-row:${trafficLight.name}:${app.packageName}"
                    list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    pendingIcons.add(app.packageName to packageIcon)
                    if (infoToRestore == app.packageName || (inventoryLoaded && tvManagerFocusPackage == app.packageName)) {
                        val restoreInfo = infoToRestore == app.packageName
                        val offset = scrollToRestore
                        titleView.post {
                            if (scanObsolete() || !info.isAttachedToWindow) return@post
                            (if (restoreInfo || !toggleEnabled) info else toggle).requestFocus()
                            if (restoreInfo && offset != null) (body.parent as? ScrollView)?.scrollTo(0, offset)
                            infoToRestore = null
                            tvManagerFocusPackage = null
                        }
                    }
                    // Reconciliation does not require ADB or alter the application.
                    // This includes an unsuccessful enable whose disabled state is
                    // already restored; otherwise the owner can be stuck with a
                    // pending journal entry even though no further command is needed.
                    val canReconcile = owned != null &&
                        owned.originalEnabledSetting == preview?.enabledSetting && owned.applicationEnabled == app.enabled
                    val canRecover = preview?.localTrafficLight != PackageTrafficLightPolicy.Status.RED &&
                        preview?.dependenciesVerified == true && !protected && !toggleEnabled && channelReady
                    if (inventoryLoaded && !storeBlocked && owned != null && (canReconcile || canRecover)) {
                        list.addView(glassButton(if (canReconcile) "Сверить журнал" else "Восстановить прежнюю операцию") {
                            RftvDialogThemePolicy.builder(this, isDarkTheme())
                                .setTitle(if (canReconcile) "Сверить журнал?" else "Восстановить прежнюю операцию?")
                                .setMessage(if (canReconcile) "$label\nЕсли исходное состояние подтвердится, запись журнала закроется. Приложение на ТВ останется в текущем состоянии."
                                    else "$label\nRFTV проверит снимок и попытается вернуть исходное состояние.")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton(if (canReconcile) "Сверить" else "Восстановить") { _, _ ->
                                    if (!operationGate.tryBegin(currentManualPanel(), "Проверяем исходное состояние…"))
                                        return@setPositiveButton
                                    invalidateManualDisplay()
                                    render()
                                    tvManagerExecutor.execute {
                                        val result = try {
                                            if (canReconcile) tvManagerController.reconcileAlreadyRestored(owned)
                                            else tvManagerController.restore(app.packageName)
                                        } catch (error: Exception) {
                                            Log.e("RFTVManager", "Recovery operation result unavailable", error)
                                            TvManagerPackageController.OperationResult(false,
                                                "Результат не подтверждён. Проверь состояние пакета и журнал операций.")
                                        }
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
                scheduleVisibleIcons()
            }

            if (!technicalUi) body.addView(tvNote(if (channelReady)
                "Зелёные — проверены. Жёлтые — можно изменить с предупреждением. Красные — изменение заблокировано; причина по кнопке i."
                else "Только просмотр: цвета показывают рекомендации. Для изменения получи доступ к очистке.").apply {
                tag = "manual-color-guide"
            })
            val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val filters = linkedMapOf<String, TextView>()
            fun updateFilterLabels() {
                filters.forEach { (name, button) ->
                    val selected = name == selectedTrafficFilter
                    button.isSelected = selected
                    button.text = if (selected) "✓ $name" else name
                    button.contentDescription = if (selected) "$name · выбран" else name
                }
            }
            listOf("Все", "Зелёные", "Жёлтые", "Красные").forEach { filter ->
                val button = tvButton(filter) {
                    if (selectedTrafficFilter == filter) return@tvButton
                    infoToRestore = null
                    scrollToRestore = null
                    tvManagerFocusPackage = null
                    selectedTrafficFilter = filter
                    tvManagerManualFilter = filter
                    updateFilterLabels()
                    render()
                }.apply { tag = "manual-filter:$filter" }
                filters[filter] = button
                filterRow.addView(button, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    rightMargin = dp(5)
                })
            }
            val report = tvButton("Отчёт") {
                if (!scanObsolete() && inventoryLoaded && scanError == null && operationGate.message == null && rows.isNotEmpty()) {
                    val summary = TvManagerPresentation.reportSummary(rows.map { item ->
                        TvManagerPresentation.SourceRow(item.app.packageName, item.preview?.evidence, availableYellow(item))
                    })
                    showDecisionReport(PackageDecisionReport(rows.map { it.trace }, Build.VERSION.SDK_INT,
                        tvManagerController.catalogueRevision, channelReady, launcherReportBuild), summary, generation)
                }
            }.apply {
                tag = "manual-report"
                isEnabled = false
            }
            if (technicalUi) filterRow.addView(report, LinearLayout.LayoutParams(0, -2, 1f))
            updateFilterLabels()
            filterRow.tag = "manual-package-filters"
            body.addView(filterRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

            render()
            body.addView(list, LinearLayout.LayoutParams(-1, -2))
            tvManagerExecutor.execute {
                if (scanObsolete()) return@execute
                try {
                    beforeManualInventoryScan?.invoke()
                    if (scanObsolete()) return@execute
                    val integrityOk = tvManagerController.integrityVerified()
                    tvManagerController.refreshProtectionSnapshot()
                    val snapshots = if (integrityOk) tvManagerController.activeSnapshots().associateBy { it.packageName }
                        else emptyMap()
                    val loadedApps = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                    val displayPreview = tvManagerController.newDisplayPreview(
                        loadedApps.mapTo(mutableSetOf()) { it.packageName }, integrityOk)
                    val loadedRows = loadedApps.map { app ->
                        if (scanObsolete()) return@execute
                        val label = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
                        val assessment = displayPreview(app, app.packageName in snapshots)
                        val preview = assessment.preview
                        val observedSetting = preview?.enabledSetting ?: try {
                            packageManager.getApplicationEnabledSetting(app.packageName)
                        } catch (_: Exception) { null }
                        val setting = observedSetting ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                        val disabled = setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED ||
                            (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && !app.enabled)
                        val snapshot = snapshots[app.packageName]
                        val editable = manualSwitchEditable(app, preview, channelReady && integrityOk,
                            disabled, snapshot != null) && snapshot?.enableRollback != true
                        val displayStatus = PackageTrafficLightPolicy.manualActionStatus(
                            inventoryStatus(app, preview), channelReady && integrityOk, editable)
                        ManualPackageRow(app, label, preview, disabled, snapshot,
                            displayStatus, if (preview == null)
                                assessment.trace.copy(setting = observedSetting) else assessment.trace)
                    }.sortedWith(
                        compareBy<ManualPackageRow> {
                            PackageTrafficLightPolicy.sortOrder(it.status)
                        }.thenBy { it.label.lowercase(Locale.getDefault()) }
                    )
                    runOnUiThread {
                        if (scanObsolete() || isFinishing || isDestroyed ||
                            page != "panel" || activePanelTitle != "Ручная очистка") return@runOnUiThread
                        val focused = currentFocus?.tag?.toString()
                        if (!inventoryLoaded && previousRows.isNotEmpty()) {
                            val focusedInfo = focused?.takeIf { it.startsWith("manual-info:") }
                            infoToRestore = focusedInfo?.removePrefix("manual-info:")
                            scrollToRestore = if (focusedInfo != null) (body.parent as? ScrollView)?.scrollY else null
                            tvManagerFocusPackage = null
                        }
                        if (integrityOk && displayEpoch == manualDisplayEpoch) {
                            manualDisplayRows = loadedRows.map {
                                ManualDisplayRow(ApplicationInfo(it.app), it.label, it.disabled, it.status)
                            }
                        }
                        rows = loadedRows
                        report.isEnabled = loadedRows.isNotEmpty()
                        storeBlocked = !integrityOk
                        inventoryLoaded = true
                        render()
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        if (scanObsolete() || isFinishing || isDestroyed ||
                            page != "panel" || activePanelTitle != "Ручная очистка") return@runOnUiThread
                        invalidateManualDisplay()
                        scanError = error.message ?: "PackageManager недоступен"
                        inventoryLoaded = true
                        render()
                    }
                }
            }
        }
        maybeReconnectTvManagerAdb()
    }

    private fun showDecisionReport(report: PackageDecisionReport, summary: TvManagerPresentation.ReportSummary,
                                   generation: Int) {
        val rows = report.rows
        val yellow = rows.count { it.status == PackageTrafficLightPolicy.Status.YELLOW }
        val eligible = summary.availableYellow
        val raw = rows.count { TraceCode.RAW_MATCH in it.codes }
        val unknown = rows.count { TraceCode.NO_PREVIEW in it.codes }
        RftvDialogThemePolicy.builder(this, isDarkTheme())
            .setTitle("Отчёт о проверках")
            .setMessage(report.visibleContext() + "\n\nВсе пакеты · ${rows.size}   В основных списках · $raw\n" +
                "Жёлтые · $yellow   Доступно из них · $eligible   Без оценки · $unknown\n\n" +
                TvManagerPresentation.sourceSummaryText(summary) + "\n\n" +
                "Файл содержит идентификаторы всех приложений и причины решений. " +
                "На старых версиях Android его могут читать другие приложения с доступом к памяти. " +
                "Файл останется на ТВ и заменит предыдущий отчёт.\n\n${PackageDecisionReport.FILE_NAME}")
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Сохранить на ТВ") { _, _ ->
                if (generation != tvManagerInventoryGeneration || activityDestroyed) return@setPositiveButton
                tvManagerExecutor.execute {
                    val saved = runCatching { report.save(applicationContext) }.isSuccess
                    runOnUiThread {
                        if (generation != tvManagerInventoryGeneration || activityDestroyed ||
                            isFinishing || isDestroyed) return@runOnUiThread
                        val message = if (saved) "Отчёт сохранён в Android/data/$packageName/files/"
                            else "Не удалось записать отчёт в память ТВ."
                        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }.show()
    }

    @Volatile internal var beforeOperationJournalReadForTest: (() -> Unit)? = null

    private fun showTvOperationLog() {
        val resultContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultContainer.addView(tvNote("Читаем журнал операций…").apply { tag = "tv-journal-loading" })
        showPanel("Журнал операций") { body -> body.addView(resultContainer) }
        tvManagerExecutor.execute {
            val journalRead = runCatching {
                beforeOperationJournalReadForTest?.invoke()
                tvManagerController.journal()
            }
            journalRead.exceptionOrNull()?.let { error ->
                Log.e("RFTVManager", "Operation journal is unreadable; keeping TV Manager mutations blocked", error)
            }
            runOnUiThread {
                if (activityDestroyed || isFinishing || isDestroyed || page != "panel" ||
                    activePanelTitle != "Журнал операций" || !resultContainer.isAttachedToWindow) return@runOnUiThread
                resultContainer.removeAllViews()
                if (journalRead.isFailure) {
                    resultContainer.addView(infoCard(
                        "Журнал недоступен",
                        "Операции TV Manager заблокированы",
                        "Не удалось проверить целостность журнала. Он не считается пустым; восстановление и новые изменения заблокированы."
                    ).apply { tag = "tv-journal-error" })
                } else {
                    val entries = journalRead.getOrThrow()
                    resultContainer.addView(infoCard("ИСТОРИЯ", "${entries.size} записей",
                        "Журнал содержит сохранение исходного состояния, отключение, восстановление и результаты отката.")
                        .apply { tag = "tv-journal-history" })
                    if (entries.isEmpty()) resultContainer.addView(infoCard("История пуста", "Операций пока нет", ""))
                    entries.forEach { entry ->
                        resultContainer.addView(infoCard(
                            "${TvManagerJournalLabels.action(entry.action)} · ${entry.packageName}",
                            SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp)),
                            "${entry.result}\nСостояние: ${TvManagerJournalLabels.state(entry.beforeState)} → " +
                                "${TvManagerJournalLabels.state(entry.afterState)}\n" +
                                "Код: ${entry.action} (${entry.beforeState ?: "—"} → ${entry.afterState ?: "—"}) · ${entry.provider}"
                        ))
                    }
                }
            }
        }
    }

    private fun showPanel(
        title: String,
        fullScreen: Boolean = false,
        showHeader: Boolean = true,
        compactHeader: Boolean = false,
        preferredFocusTag: String? = null,
        content: (LinearLayout) -> Unit
    ) {
        cancelInputSourceRequest()
        dismissDockActionsOverlay(restoreFocus = false)
        clearSettingsViewReferences()
        val isCatalog = title == "Каталог приложений"
        val isTvManagerPanel = title in setOf("Ручная очистка", "Автоматическая очистка", "Данные по ТВ", "Настройки менеджера", "Доступ к очистке", "Восстановление приложений", "Журнал операций", LauncherHelpText.TV_TITLE, LauncherHelpText.LAUNCHER_TITLE) || title.startsWith("Пакет ·")
        // The icon picker has a fixed heading above a vertically scrolling grid.
        // Its offscreen rows must never paint over the heading or rounded panel.
        val clipPanelViewport = isTvManagerPanel || title == dockAddTitle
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
            clipChildren = clipPanelViewport
            clipToPadding = clipPanelViewport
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
                if (title == dockAddTitle) tag = "rftv-add-shortcuts-heading"
                else if (compactHeader) tag = "tv-panel-heading"
                text = title
                textSize = sp(if (compactHeader) 22f else RftvDesignSystem.Size.PAGE_TITLE_SP)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            }
            header.addView(heading, LinearLayout.LayoutParams(0, if (compactHeader) -2 else dp(RftvDesignSystem.Size.PANEL_HEADER_HEIGHT), 1f))
            shell.addView(header)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = fullScreen
            if (isCatalog) isSmoothScrollingEnabled = false
            // Clip the scroll viewport so translated/focused children never draw over the fixed heading.
            clipToPadding = clipPanelViewport
            clipChildren = clipPanelViewport
            // Keep a scroll-position cue even on full-screen lists. Overlay avoids a
            // layout-width change; Android draws a thumb only when content overflows.
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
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
                isTvManagerPanel -> setPadding(dp(8), dp(12), dp(8), dp(20))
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
            if (preferredFocusTag?.let { body.findViewWithTag<View>(it)?.requestFocus() } == true) return@post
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
            minimumHeight = dp(64)
            contentDescription = if (subtitle.isBlank()) title else "$title. $subtitle"
            TvAccessibility.button(this)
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
                // Keep full-width tiles inside the scroll viewport at every scale.
            }
        }
        tile.addView(TextView(this).apply {
            text = title
            textSize = sp(RftvDesignSystem.Size.CONTROL_TITLE_SP)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(RftvDesignSystem.primaryText(isDarkTheme()))
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        tile.addView(TextView(this).apply {
            text = subtitle
            textSize = sp(RftvDesignSystem.Size.CONTROL_SUBTITLE_SP)
            setTextColor(RftvDesignSystem.secondaryText(isDarkTheme()))
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        return tile
    }

    private fun homeGlassActionButton(action: () -> Unit): RftvControlIconView {
        val colors = RftvDesignSystem.homeWeatherPillColors(isDarkTheme())
        var confirmLongPressConsumed = false
        return RftvControlIconView(this, "settings", dp(28)).apply {
            contentDescription = "Пункт управления"
            TvAccessibility.button(this)
            setTint(colors.restingText)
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
                (view as RftvControlIconView).setTint(if (focused) state.focusedText else state.restingText)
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
            TvAccessibility.button(this)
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
        val intent = installedApps.firstOrNull { it.packageName == packageName }?.launchIntent
        if (intent == null) {
            Toast.makeText(this, "Приложение недоступно. Обновляем список.", Toast.LENGTH_SHORT).show()
            loadInstalledApps()
            return
        }
        val launchedFromCatalog = page == "panel" && activePanelTitle == "Каталог приложений"
        if (launchedFromCatalog) catalogLaunchPending = true
        try {
            startActivity(intent)
        } catch (_: Exception) {
            if (launchedFromCatalog) catalogLaunchPending = false
            // The package may have been removed or disabled since the last inventory refresh.
            Toast.makeText(this, "Не удалось открыть приложение. Обновляем список.", Toast.LENGTH_SHORT).show()
            loadInstalledApps()
        }
    }

    private fun roundedGlass(color: Int, radius: Int): GradientDrawable =
        RftvDesignSystem.surface(this, color, radius)

    private fun dp(value: Int): Int = RftvDesignSystem.px(this, value)

    private fun sp(value: Float): Float = RftvDesignSystem.sp(this, value)
}
