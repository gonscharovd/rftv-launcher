package com.rftv.launcher

/**
 * Narrow, reviewed optional feature contracts. This is not a device cleanup profile
 * and never grants automatic or batch operations. Records identify exact code and
 * platform combinations and fail closed when evidence is unavailable or changes.
 */
internal object ReviewedOptionalDependencyPolicy {
    const val schemaVersion = 1
    data class Platform(val fingerprint: String, val incremental: String, val sdk: Int, val model: String, val board: String)
    data class Identity(val packageName: String, val versionCode: Long, val signerSha256: Set<String>,
                        val apkSha256: String, val apkBytes: Long)
    data class Declaration(val name: String, val owner: String, val protectionLevel: Int)
    data class Consumer(val packageName: String, val permission: String, val granted: Boolean, val enabled: Boolean)
    data class Component(val kind: String, val name: String, val permission: String? = null,
                         val authority: String? = null, val readPermission: String? = null,
                         val writePermission: String? = null, val targetActivity: String? = null,
                         val unsafeServiceFlags: Int = 0)
    data class Record(val version: Int, val platform: Platform, val candidate: Identity,
                      val consumers: Set<Consumer>, val consumerIdentities: Set<Identity>,
                      val declarations: Set<Declaration>, val externalComponents: Set<Component>,
                      val donorFirmwares: Set<String>, val warning: String)
    data class Evidence(val platform: Platform, val candidate: Identity, val consumers: Set<Consumer>,
                        val consumerIdentities: Set<Identity>, val declarations: Set<Declaration>,
                        val externalComponents: Set<Component>, val donorFirmwares: Set<String>,
                        val currentRolesSafe: Boolean, val inventoryComplete: Boolean)

    fun matches(record: Record, evidence: Evidence): Boolean =
        record.version == schemaVersion && evidence.currentRolesSafe && evidence.inventoryComplete &&
            evidence.platform == record.platform && evidence.candidate == record.candidate &&
            evidence.consumers == record.consumers && evidence.consumerIdentities == record.consumerIdentities &&
            evidence.declarations == record.declarations && evidence.externalComponents == record.externalComponents &&
            record.donorFirmwares.isNotEmpty() && evidence.donorFirmwares.containsAll(record.donorFirmwares)

    // Audited 2026-12-24; source APKs were examined locally, never bundled here.
    // StarLiveTv handles a missing CSAT provider as a failed optional survey
    // check; channel loading is independent. Survey widgets refresh asynchronously
    // and have no binder contract. Three foreign donor profiles corroborate.
    private const val survey = "ru.sberdevices.survey"
    private const val liveTv = "ru.sberdevices.starlivetv"
    private const val signer = "b33ae807ef2c6a09c427cf51f1adc8f3c1af7808e00d7e4b001775b7fdc3ae26"
    private const val csi = "$survey.permission.READ_CSI"
    private const val csat = "$survey.permission.READ_CSAT"
    private const val marker = "$survey.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    private val surveyRecord = Record(
        version = schemaVersion,
        platform = Platform(
            "MediaTek/m7332_eu/m7332_eu:9/PPR2.180905.006.A1/tuz_starosfw_jenkins06181502:user/release-keys",
            "TVOS-04.16.031.01.12", 28, "SaluteTV", "m7332_eu"
        ),
        candidate = Identity(survey, 10502, setOf(signer),
            "333e355b18872e2bd8255fd41c57d8cfea6663fe8d8cfe2467a047c6a8dbb383", 7269480),
        consumers = setOf(Consumer(liveTv, csat, true, true)),
        consumerIdentities = setOf(Identity(liveTv, 42803, setOf(signer),
            "e3777f66d4cb3d9046b8a68d21924db8b922cc1c28ab293238c7dd6feeb1ec39", 29569261)),
        declarations = setOf(Declaration(csi, survey, 0), Declaration(csat, survey, 0), Declaration(marker, survey, 2)),
        externalComponents = setOf(
            Component("provider", "$survey.feature.survey.impl.provider.CsiProvider",
                authority = "$survey.csi.provider.CsiProvider", readPermission = csi),
            Component("provider", "$survey.feature.csat.impl.provider.CsatProvider",
                authority = "$survey.csat.provider.CsatProvider", readPermission = csat),
            Component("service", "$survey.feature.promowidget.impl.WidgetsUpdateService"),
            Component("service", "androidx.work.impl.background.systemjob.SystemJobService", "android.permission.BIND_JOB_SERVICE"),
            Component("receiver", "$survey.feature.promowidget.impl.SpsStartedReceiver", "ru.sberdevices.permission.SENDER_SPS_STARTED"),
            Component("receiver", "androidx.work.impl.diagnostics.DiagnosticsReceiver", "android.permission.DUMP"),
            Component("receiver", "androidx.profileinstaller.ProfileInstallReceiver", "android.permission.DUMP"),
            Component("activity", "$survey.feature.survey.impl.ui.FullscreenActivity"),
            Component("activity", "$survey.feature.survey.impl.ui.PopupActivity"),
            Component("activity", "$survey.impl.ui.CsiSurvey", targetActivity = "$survey.feature.survey.impl.ui.FullscreenActivity"),
            Component("activity", "$survey.impl.ui.CsatSurvey", targetActivity = "$survey.feature.survey.impl.ui.PopupActivity")
        ),
        donorFirmwares = setOf("TP1A.220905.004.A2 (2026-02-15)", "RP1A.200720.011 (2026-06-11)",
            "TP1A.220905.004.A2.eng.tuz_st.20260922.200035"),
        warning = "Для этой прошивки и проверенных версий Опросов и StarLiveTv просмотр каналов не зависит от результата опроса. Отключение уберёт опросы и может оставить устаревшие промовиджеты. Результат не гарантирован; только отдельное ручное отключение."
    )
    private val records = listOf(surveyRecord)
    fun recordFor(packageName: String, platform: Platform): Record? =
        records.singleOrNull { it.candidate.packageName == packageName && it.platform == platform }
}
