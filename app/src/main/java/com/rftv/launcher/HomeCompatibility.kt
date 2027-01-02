package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** One opt-in window redirect for OEMs that ignore the Android HOME default.
 * No global key filtering, screen contents, package-state or permission changes.
 */
internal object HomeCompatibility {
    const val PREFERENCES = "home_compatibility"
    const val TARGET = "selected_home_component"
    const val STOPPED = "stopped_after_loop"
    data class Candidate(val component: ComponentName, val label: String)

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    fun isRftvHome(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val resolved = pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        resolved != null && resolved.packageName == context.packageName &&
            resolved.name == MainActivity::class.java.name && resolved.enabled && resolved.exported
    }.getOrDefault(false)

    fun candidates(context: Context): List<Candidate> = systemHomeCandidates(context, forRedirect = true)

    /** Returning to an existing native HOME does not redirect or disable a shared TV viewer. */
    fun stockCandidates(context: Context): List<Candidate> = systemHomeCandidates(context, forRedirect = false)

    fun resolvedHome(context: Context): ComponentName? = runCatching {
        val pm = context.packageManager
        val available = pm.queryIntentActivities(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo?.let { info -> ComponentName(info.packageName, info.name) } }.toSet()
        pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            ?.let { ComponentName(it.packageName, it.name) }?.takeIf { it in available }
    }.getOrNull()

    fun resolvedStockHome(context: Context): Candidate? {
        val current = resolvedHome(context) ?: return null
        return stockCandidates(context).singleOrNull { it.component == current }
    }

    private fun systemHomeCandidates(context: Context, forRedirect: Boolean): List<Candidate> = runCatching {
        val pm = context.packageManager
        // Do not redirect a shared Live TV/input viewer, even if it also declares HOME.
        val protected = if (forRedirect) TvInputInventory.protectedViewerPackages(context) +
            TvInputSourcePolicy.knownNativeViewers else emptySet()
        pm.queryIntentActivities(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                val component = ComponentName(info.packageName, info.name)
                val eligible = HomeCompatibilityPolicy.eligible(
                    HomeCompatibilityPolicy.Component(info.packageName, info.name), context.packageName,
                    info.enabled && info.exported && info.applicationInfo.enabled &&
                        info.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                    info.packageName in protected
                )
                if (!eligible) null else Candidate(component, result.loadLabel(pm)?.toString()
                    ?.takeIf { it.isNotBlank() } ?: info.packageName)
            }.distinctBy { it.component }.sortedBy { it.label }
    }.getOrDefault(emptyList())

    fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    fun selected(context: Context): ComponentName? =
        preferences(context).getString(TARGET, null)?.let(ComponentName::unflattenFromString)

    /** Prefer the actual resolved system HOME, otherwise require an unambiguous safe candidate. */
    fun automaticCandidate(context: Context): Candidate? {
        val safe = candidates(context)
        val resolved = runCatching {
            context.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.let { ComponentName(it.packageName, it.name) }
        }.getOrNull()
        fun key(c: ComponentName) = HomeCompatibilityPolicy.Component(c.packageName, c.className)
        // A non-RFTV resolved HOME which is not safe (e.g. a shared input viewer)
        // must never be replaced by an unrelated candidate.
        if (resolved != null && resolved.packageName != context.packageName &&
            resolved.packageName != "android" && safe.none { it.component == resolved }) return null
        val chosen = HomeCompatibilityPolicy.choose(safe.map { key(it.component) }, resolved?.let(::key))
        return safe.singleOrNull { key(it.component) == chosen }
    }

    fun arm(context: Context, candidate: ComponentName): Boolean {
        if (automaticCandidate(context)?.component != candidate) return false
        HomeCompatibilityService.attempt.reset()
        return preferences(context).edit().putString(TARGET, candidate.flattenToString()).remove(STOPPED).commit()
    }

    fun clear(context: Context) {
        HomeCompatibilityService.attempt.reset()
        preferences(context).edit().remove(TARGET).remove(STOPPED).apply()
    }

    /** Explicit stock-return request. Persist only this feature's OFF state before changing HOME. */
    fun disarmForStockReturn(context: Context): Boolean {
        HomeCompatibilityService.attempt.reset()
        val current = preferences(context).edit().remove(TARGET).remove(STOPPED).commit()
        val legacy = context.getSharedPreferences("rftv_direct_home_key", Context.MODE_PRIVATE)
            .edit().remove("armed").commit()
        return current && legacy
    }

    fun setupState(context: Context): HomeCompatibilityPolicy.SetupState {
        // Read only the exact RFTV component's configured switch. Android's accessibility
        // manager enabled-service list may actually enumerate bound services (API 28/30).
        val config = runCatching {
            HomeCompatibilityPolicy.configuredSwitch(
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                HomeCompatibilityPolicy.Component(context.packageName, HomeCompatibilityService::class.java.name)
            )
        }.getOrDefault(HomeCompatibilityPolicy.SwitchState.UNKNOWN)
        val bound = HomeCompatibilityService.isBound
        val target = selected(context)
        return HomeCompatibilityPolicy.SetupState(config, bound,
            bound && target != null && HomeCompatibilityService.connectedTarget == target.flattenToString())
    }

    /** Read-only local diagnosis on demand. No grants, package changes or event history. */
    fun diagnosticSummary(context: Context, setup: HomeCompatibilityPolicy.SetupState = setupState(context)): String {
        val listed = runCatching {
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return@runCatching null
            manager.installedAccessibilityServiceList.any { service ->
                val info = service.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == HomeCompatibilityService::class.java.name
            }
        }.getOrNull()
        val target = selected(context)
        val outcome = HomeCompatibilityService.attempt.describe(setup.scopeReady)
        return buildString {
            append("Служба в списке Android: ").append(when (listed) { true -> "да"; false -> "нет"; null -> "неизвестно" })
            append("\nПереключатель в ТВ: ").append(setup.configured.label)
            append("\nПодключение службы: ").append(if (setup.bound) "есть" else "нет")
            append("\nЦель активирована: ").append(if (setup.scopeReady) "да" else "нет")
            append("\nТекущее HOME: ").append(resolvedHome(context)?.flattenToShortString() ?: "не определено")
            append("\nЦель перехвата: ").append(target?.flattenToShortString() ?: "не выбрана")
            append("\nПодходящих штатных экранов: ").append(candidates(context).size)
            append("\n").append(outcome)
        }
    }

    fun lastFailureGuidance(): String =
        HomeCompatibilityService.attempt.outcome?.takeIf { it.stopped }?.let { "\n\nПоследняя попытка: ${it.text}." } ?: ""

    fun summary(context: Context, setup: HomeCompatibilityPolicy.SetupState = setupState(context)): String = when {
        preferences(context).getBoolean(STOPPED, false) -> "Режим остановлен: обнаружен повторный переход."
        selected(context) == null -> HomeCompatibilityService.attempt.outcome?.takeIf { it.stopped }?.text
            ?: "Выключен. Только если кнопка Home ведёт не в RFTV."
        else -> setup.summary()
    }

}
