package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.util.Log

/** Read-only Android input inventory; no view, focus, launcher or package mutations. */
internal object TvInputInventory {
    private const val CHANNEL_MIME = "vnd.android.cursor.item/channel"
    private const val TUNER_CHANNELS_MIME = "vnd.android.cursor.dir/channel"
    private const val HARDWARE_PERMISSION = "android.permission.TV_INPUT_HARDWARE"
    data class Handler(val packageName: String, val activityName: String, val systemApp: Boolean = false)
    interface Source<T> {
        fun inputs(): List<T>
        fun id(input: T): String
        fun type(input: T): Int
        fun passthrough(input: T): Boolean
        fun parentId(input: T): String?
        fun label(input: T): String?
        fun builtInTuner(input: T): Boolean = false
        fun tunerChannelsUri(inputId: String): String? = null
        fun channelUri(inputId: String): String
        fun resolveHandler(uri: String, mime: String): Handler?
        fun state(inputId: String): Int?
    }

    fun read(context: Context): List<TvInputSourceCandidate> {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val standard = read(object : Source<TvInputInfo> {
            override fun inputs() = manager?.tvInputList.orEmpty()
            override fun id(input: TvInputInfo) = input.id
            override fun type(input: TvInputInfo) = input.type
            override fun passthrough(input: TvInputInfo) = input.isPassthroughInput
            override fun parentId(input: TvInputInfo) = input.parentId
            override fun label(input: TvInputInfo) = input.loadLabel(context)?.toString()
            override fun builtInTuner(input: TvInputInfo): Boolean {
                if (input.isHidden(context)) return false
                val app = input.serviceInfo.applicationInfo
                return TvInputSourcePolicy.hasBuiltInTunerEvidence(
                    isSystemApp(app), input.id,
                    context.packageManager.checkPermission(HARDWARE_PERMISSION, app.packageName) ==
                        PackageManager.PERMISSION_GRANTED
                )
            }
            override fun tunerChannelsUri(inputId: String) =
                TvContract.buildChannelsUriForInput(inputId).toString()
            override fun channelUri(inputId: String) =
                TvContract.buildChannelUriForPassthroughInput(inputId).toString()
            override fun resolveHandler(uri: String, mime: String): Handler? {
                val viewIntent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime)
                val pm = context.packageManager
                val info = pm.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
                if (mime != TUNER_CHANNELS_MIME) return info?.let {
                    Handler(it.packageName, it.name, isSystemApp(it.applicationInfo))
                }
                // Only system TV handlers may open a physical tuner. If the default is an
                // app/chooser, accept a unique system package supporting the exact channels URI.
                if (info != null && isSystemApp(info.applicationInfo) && info.packageName != "android" &&
                    !info.name.endsWith("ResolverActivity")) return Handler(info.packageName, info.name, true)
                return pm.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY)
                    .mapNotNull { it.activityInfo }
                    .filter { isSystemApp(it.applicationInfo) && it.packageName != "android" &&
                        !it.name.endsWith("ResolverActivity") }
                    .distinctBy { it.packageName }
                    .singleOrNull()?.let { Handler(it.packageName, it.name, true) }
            }
            override fun state(inputId: String) = manager?.getInputState(inputId)
        }, onInputError = { Log.w("RFTVInputs", "Unable to read one TV input", it) },
            onInventoryError = { Log.w("RFTVInputs", "Unable to enumerate TV inputs", it) })
        if (standard.any { it.builtInTuner }) return standard
        val fallback = TvInputSourcePolicy.knownNativeViewers.firstNotNullOfOrNull { id ->
            if (nativeViewerIntent(context, id) != null) TvInputSourcePolicy.nativeFallbackCandidate(id) else null
        }
        return if (fallback == null) standard else standard + fallback
    }

    /** Explicit native viewer route; never start an arbitrary package or a disabled activity. */
    fun nativeViewerIntent(context: Context, packageId: String): Intent? {
        if (packageId !in TvInputSourcePolicy.knownNativeViewers) return null
        return verifiedNativeViewerIntent(context, packageId)
    }

    /**
     * Use a complete native viewer entry only after revalidating every claimed
     * hardware tuner route against that same actual callable system package.
     * The original per-input choices remain available if verification or launch fails.
     */
    fun commonTunerViewerIntent(context: Context, routes: List<TvInputSourceCandidate>): Intent? {
        val packageId = TvInputSourcePolicy.commonUnlabelledTunerViewer(routes) ?: return null
        return runCatching {
            val pm = context.packageManager
            val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                ?: return null
            val actual = manager.tvInputList
            if (routes.any { route ->
                    val input = actual.singleOrNull { it.id == route.inputId }
                    input == null || input.type != TvInputInfo.TYPE_TUNER || input.isPassthroughInput ||
                        input.isHidden(context) || !input.parentId.isNullOrBlank() ||
                        !TvInputSourcePolicy.hasBuiltInTunerEvidence(
                            isSystemApp(input.serviceInfo.applicationInfo), input.id,
                            pm.checkPermission(HARDWARE_PERMISSION, input.serviceInfo.packageName) ==
                                PackageManager.PERMISSION_GRANTED) ||
                        TvContract.buildChannelsUriForInput(input.id).toString() != route.uri
                }) return null
            val common = routes.map { callableTunerHandlers(context, packageId, it.uri) }
                .reduce { left, right -> left.intersect(right) }
            if (common.isEmpty()) return null
            // Do not open an unrelated MAIN in a package that happens to contain
            // a channel handler. Verify the native entry or generic TV channel URI.
            verifiedNativeViewerIntent(context, packageId)?.takeIf { it.component?.let { component -> component in common } == true }
                ?: run {
                    val generic = TvContract.Channels.CONTENT_URI.toString()
                    val candidates = callableTunerHandlers(context, packageId, generic).intersect(common)
                    val component = candidates.singleOrNull() ?: return null
                    Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(generic), TUNER_CHANNELS_MIME)
                        .setComponent(component)
                }
        }.getOrNull()
    }

    private fun callableTunerHandlers(context: Context, packageId: String, uri: String): Set<ComponentName> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), TUNER_CHANNELS_MIME)
            .setPackage(packageId)
        return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                if (info.packageName == packageId && info.enabled && info.exported &&
                    info.applicationInfo.enabled && isSystemApp(info.applicationInfo) &&
                    !info.name.endsWith("ResolverActivity") &&
                    (info.permission.isNullOrBlank() ||
                        pm.checkPermission(info.permission, context.packageName) == PackageManager.PERMISSION_GRANTED))
                    ComponentName(info.packageName, info.name) else null
            }.toSet()
    }

    private fun verifiedNativeViewerIntent(context: Context, packageId: String): Intent? {
        return runCatching {
            val pm = context.packageManager
            val app = pm.getApplicationInfo(packageId, 0)
            if (!app.enabled || !isSystemApp(app)) return null
            val intent = pm.getLeanbackLaunchIntentForPackage(packageId)
                ?: pm.getLaunchIntentForPackage(packageId) ?: return null
            val component = intent.component ?: return null
            val activity = pm.getActivityInfo(component, 0)
            intent.takeIf { component.packageName == packageId && activity.enabled && activity.exported &&
                activity.applicationInfo.enabled && isSystemApp(activity.applicationInfo) &&
                (activity.permission.isNullOrBlank() ||
                    pm.checkPermission(activity.permission, context.packageName) == PackageManager.PERMISSION_GRANTED) }
        }.getOrNull()
    }

    /**
     * Protect the native viewer as well as the service that exposes a hardware input.
     * The viewer may live in a different package. Keep every system candidate
     * for the standard TV channel intents (including disabled candidates).
     * This is a conservative protection only, not a way to launch arbitrary apps.
     */
    fun protectedViewerPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val routes = linkedSetOf(TvContract.Channels.CONTENT_URI.toString() to TUNER_CHANNELS_MIME)
        for (input in manager?.tvInputList.orEmpty()) {
            if (!input.parentId.isNullOrBlank()) continue
            if (input.type == TvInputInfo.TYPE_TUNER && !input.isPassthroughInput &&
                isSystemApp(input.serviceInfo.applicationInfo)) {
                routes += TvContract.buildChannelsUriForInput(input.id).toString() to TUNER_CHANNELS_MIME
            } else if (TvInputSourcePolicy.physicalKind(input.type, input.isPassthroughInput, input.parentId) != null) {
                routes += TvContract.buildChannelUriForPassthroughInput(input.id).toString() to CHANNEL_MIME
            }
        }
        val handlers = routes.flatMap { (uri, mime) ->
            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime),
                PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY or
                    PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_RESOLVED_FILTER)
                // Do not protect a generic system document/browser handler just because
                // it accepts */*. Require explicit evidence for the TV channel MIME.
                .filter { resolved ->
                    val types = resolved.filter?.typesIterator()
                    types != null && types.asSequence().any { it == mime }
                }
                .mapNotNull { it.activityInfo }
                .map { Handler(it.packageName, it.name, isSystemApp(it.applicationInfo)) }
        }
        return protectedSystemHandlers(handlers)
    }

    internal fun protectedSystemHandlers(handlers: List<Handler>): Set<String> =
        handlers.filter { it.systemApp && it.packageName.isNotBlank() && it.packageName != "android" &&
            !it.activityName.endsWith("ResolverActivity") }.mapTo(linkedSetOf()) { it.packageName }

    private fun isSystemApp(info: ApplicationInfo): Boolean =
        info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    fun <T> read(
        source: Source<T>,
        onInputError: (Exception) -> Unit = {},
        onInventoryError: (Exception) -> Unit = {}
    ): List<TvInputSourceCandidate> = try {
        TvInputSourcePolicy.readIndependently(source.inputs(), onInputError) { input ->
            val type = source.type(input)
            val passthrough = source.passthrough(input)
            val parentId = source.parentId(input)
            val tuner = type == TvInputInfo.TYPE_TUNER && !passthrough && source.builtInTuner(input)
            val kind = TvInputSourcePolicy.physicalKind(type, passthrough, parentId, tuner)
                ?: return@readIndependently null
            val id = source.id(input)
            val uri = if (tuner) source.tunerChannelsUri(id) ?: return@readIndependently null else source.channelUri(id)
            val mime = if (tuner) TUNER_CHANNELS_MIME else CHANNEL_MIME
            val handler = source.resolveHandler(uri, mime)?.takeIf {
                it.packageName.isNotBlank() && it.packageName != "android" &&
                    !it.activityName.endsWith("ResolverActivity") && (!tuner || it.systemApp)
            } ?: return@readIndependently null
            val title = TvInputSourcePolicy.portTitle(kind, source.label(input))
            val state = try {
                source.state(id)
            } catch (error: InterruptedException) {
                throw error
            } catch (_: Exception) {
                null
            }
            TvInputSourceCandidate(
                id, title, TvInputSourcePolicy.connectionLabel(state), uri, mime,
                handler.packageName, TvInputSourcePolicy.hasActiveConnection(state),
                type, passthrough, parentId, tuner
            )
        }
    } catch (error: InterruptedException) {
        throw error
    } catch (error: Exception) {
        onInventoryError(error)
        emptyList()
    }
}
