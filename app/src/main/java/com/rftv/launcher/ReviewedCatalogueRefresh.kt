package com.rftv.launcher

/**
 * The Dec 29 reference snapshot was independently compared to Dec 27: 18 of
 * 20 reviewed report folders are unchanged. Philips 50PUS8517 only adds a
 * secondary-unit scheduler observation; Toshiba corrects the casting caveat.
 * These two explicit revisions retain the prior reviewed scope, never an
 * unreviewed future revision. No reference entry gains automatic authority.
 */
internal object ReviewedCatalogueRefresh {
    const val PREVIOUS = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    const val CURRENT = "bd19f087e7cad689bceea9c2f1d95c7c92c11d82"
    private const val SOURCE = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"

    fun carriesForward(revision: String): Boolean = revision == PREVIOUS || revision == CURRENT

    private fun isCurrent(revision: String, id: String, source: String, kind: String): Boolean =
        revision == CURRENT && source == SOURCE + id && kind == "upstream_owner_debloat_record"

    // The primary Karbonn list is still Android 10; the Android 11 Motorola
    // report is a separate file. Its different SDK must not erase the existing
    // primary label or authorize the new variant on Android 11.
    fun primaryAndroidLabel(revision: String, id: String, source: String, kind: String,
                            display: String, primary: String, firmware: String?): String =
        if (isCurrent(revision, id, source, kind) && id == "karbonn-swtv-20ae" &&
            display == "Android TV 10 and 11" && primary == "Android TV 10" && firmware == "QTG3.200617.002") primary
        else display

    /** Explicit negative source notes, not an assertion that any app is bloat.
     * Missing or altered revision/source/type matches nothing. No wildcard
     * package id, generic reported model, or firmware assumption is added.
     */
    fun sourceKeeps(revision: String, id: String, source: String, kind: String): Set<String> {
        if (!isCurrent(revision, id, source, kind)) return emptySet()
        return when (id) {
            // Owner saw two unexplained shutdowns (causality unproven); the
            // three persistent daemons are explicitly left enabled. The other
            // named roles are directly identified as inputs, optics or setup.
            "imc660-projector" -> setOf("com.yccx.set_yccx", "com.yccx.automatic", "com.yccx.bootscreen",
                "com.org.magic.af", "com.peasun.btautopair", "com.softwinner.vis", "com.softwinner.awsource",
                "com.softwinner.awlivetv", "com.softwinner.awmanager", "com.softwinner.provision", "com.softwinner.settingssetup")
            "nobel-plus-cvte-m7332" -> setOf("com.cvte.tv.launcher.drift", "com.mediatek.tvinput",
                "com.mediatek.tvinputservice.arbitratorservice", "com.mediatek.tv.agent", "com.mediatek.network",
                "com.mediatek.hotkey.dispatcher", "com.mediatek.loadingequalizer", "com.cvte.tvservice", "com.cvte.tv.api.impl",
                "com.cvte.tv.globalui", "com.cvte.settings", "com.cvte.tv.setting", "com.cvte.tv.media",
                "com.cvte.tv.ucservice", "com.cvte.tv.provision", "com.cvte.fac.menu", "com.cvte.factory.at",
                "com.cvte.factory.service", "com.cvte.license.at", "com.cvte.tv.burn", "com.cvte.tv.tools",
                "com.android.inputmethod.latin", "com.android.vending", "com.android.tv.settings")
            // Reader-confirmed restoration/stock Home and first-run Wi-Fi protection.
            "qilive-fhd-android-tv-11" -> setOf("com.google.android.tvlauncher", "com.google.android.tungsten.setupwraith",
                "com.mediatek.wwtv.tvcenter")
            else -> emptySet()
        }
    }

    /** Owner-specific sacrifices, not independent cleaning recommendations. */
    fun sourceConditions(revision: String, id: String, source: String, kind: String): Set<String> =
        if (isCurrent(revision, id, source, kind) && id == "imc660-projector")
            setOf("com.softwinner.update", "com.yccx.otaupdate", "com.softwinner.settingsassist",
                "com.bozee.usbdisplay", "com.android.nfx", "com.android.settings.intelligence", "com.android.companiondevicemanager")
        else emptySet()
}
