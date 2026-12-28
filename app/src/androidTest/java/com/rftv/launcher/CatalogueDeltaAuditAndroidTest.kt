package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Source-stage fixtures, not a physical TV scan. Evaluate the identical
 * baseline inputs on both catalogue revisions, then new source inputs separately.
 */
@RunWith(AndroidJUnit4::class)
class CatalogueDeltaAuditAndroidTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private data class Fixture(val id: String, val device: ManualPackageEvidence.Device)

    private fun fixture(p: CleanYourTvReferenceDatabase.ProfileReference): Fixture? {
        val sdk = (24..36).firstOrNull { ExactCatalogueProfilePolicy.androidMatches(p.android, it) } ?: return null
        val fw = p.primaryFirmwareIdentity
        val fp = fw?.fingerprint ?: p.primaryFingerprintPrefix?.plus(":user/release-keys").orEmpty()
        val build = fw?.buildId ?: fp.split('/').getOrNull(3).orEmpty()
        val inc = fw?.incremental ?: fp.split('/').getOrNull(4)?.substringBefore(':').orEmpty()
        return Fixture(p.id, ManualPackageEvidence.Device(
            manufacturer = p.primaryProductIdentity?.manufacturer ?: p.manufacturer.orEmpty(),
            model = p.primaryProductIdentity?.model ?: p.primaryAndroidModel ?: p.model.orEmpty(),
            board = p.board.orEmpty(), firmware = listOf(fp, build, inc, p.firmware.orEmpty()).filter { it.isNotBlank() },
            installedPackages = p.primaryPackages + p.keepPackages,
            deviceCode = p.primaryProductIdentity?.device ?: p.device.orEmpty(), sdk = sdk,
            buildId = build, incremental = inc, brand = p.manufacturer.orEmpty(),
            fingerprint = fp, product = p.primaryProductCode.orEmpty()))
    }
    // Explicit primary source facts from the same pinned upstream revision.
    // These are synthetic single-ID inventory inputs, not extra physical TVs.
    // Keep them separate from the 554 standard model fixtures so a targeted
    // eligibility gain cannot be mistaken for broad compatibility.
    private fun targetedReviewFixtures(): List<Fixture> {
        data class Source(val id: String, val maker: String, val sdk: Int, val product: String, val device: String,
                          val fingerprint: String, val positive: Set<String>, val keep: Set<String>,
                          val withheld: Set<String> = emptySet(), val actualIncremental: String? = null)
        val sources = listOf(
            Source("sony-kd-43x8200e", "Sony", 28, "BRAVIA_ATV2_PA", "BRAVIA_ATV2",
                "Sony/BRAVIA_ATV2_PA/BRAVIA_ATV2:9/PTT1.190515.001.S54/672201:user/release-keys",
                setOf("tv.samba.ssm", "com.sony.dtv.sonyselect", "com.sony.dtv.discovery", "com.sony.dtv.bivlinfo",
                    "android.autoinstalls.config.sony.bravia", "com.sony.dtv.sonybugreportsys", "com.google.android.tv.bugreportsender",
                    "com.google.android.feedback", "com.sony.dtv.customersupport", "com.sony.dtv.smarthelp",
                    "com.sony.dtv.imanual", "com.google.android.youtube.tvmusic", "com.google.android.videos", "com.google.android.play.games"),
                setOf("com.sony.dtv.tvx", "com.sony.dtv.tvinput.external", "com.sony.dtv.tvinput.tuner",
                    "com.sony.dtv.scrums.action", "com.google.android.tv.remote.service")),
            Source("jvc-4k-isdb-ktc-hongkong", "JVC", 30, "KTC_JVC_4K_ISDB_22GV1", "hongkong",
                "JVC/KTC_JVC_4K_ISDB_22GV1/hongkong:11/RTM7.230903.140/11267555:user/release-keys",
                setOf("com.google.android.play.games", "com.google.android.videos"),
                setOf("ktc.factorymenu.ui", "fusion.android.tv.demo", "com.mediatek.autopair", "com.mediatek.network",
                    "com.mediatek.wwtv.mediaplayer", "com.google.android.tv.remote.service", "com.google.android.apps.tv.launcherx",
                    "com.google.android.tungsten.setupwraith")),
            Source("tcl-65x10", "TCL", 28, "BeyondTV2", "BeyondTV",
                "TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
                setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender",
                    "com.google.android.partnersetup", "com.google.android.onetimeinitializer", "android.autoinstalls.config.tcl.device",
                    "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.videos", "com.google.android.play.games",
                    "com.google.android.music", "com.android.printspooler", "com.google.android.syncadapters.calendar"),
                setOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.tvpassthrough", "com.tcl.sourcemananger",
                    "com.tcl.keycustomfunctionservice", "com.tcl.tcl_bt_rcu_service", "com.tcl.autopair", "com.google.android.tv.remote.service"),
                setOf("com.tcl.partnercustomizer", "com.tcl.tvweishi", "com.tcl.appmarket2", "com.google.android.backdrop",
                    "com.google.android.tvlauncher")),
            Source("tcl-75p635", "TCL", 30, "G07_4K_GB_NF", "G07",
                "TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys", emptySet(),
                setOf("com.tcl.suspension"), setOf("com.google.android.tungsten.setupwraith", "com.tcl.notereminder"), "AR07"),
            Source("philips-32e1s5900", "Philips", 28, "Hi3751V560_TPV_EBONY", "EBONY_V560",
                "PHILIPS/Hi3751V560_TPV_EBONY/EBONY_V560:9/PPR1.180610.011/10230833:userdebug/dev-keys", emptySet(),
                setOf("com.estrongs.android.pop", "com.tpv.tvinput", "com.tpv.cecframework",
                    "com.hisilicon.tv.service", "com.hisilicon.tv.menu", "com.hisilicon.rmservice"),
                setOf("tv.fun.tvupgrade", "com.tpv.xmic.ota", "com.bestv.ott")),
            Source("philips-65oled807", "Philips", 30, "PH1M_EA_9970A", "PH1M_EA_9970A",
                "Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys", emptySet(), emptySet(),
                setOf("org.droidtv.candeebug", "org.droidtv.gel", "org.droidtv.nettvrecommender", "org.droidtv.recommendation",
                    "com.google.android.tungsten.setupwraith", "com.google.android.tvrecommendations")))
        return buildList {
            for (p in sources) {
                val parts = p.fingerprint.split('/')
                val build = parts[3]
                val inc = p.actualIncremental ?: parts[4].substringBefore(':')
                fun unit(id: String, maker: String) = ManualPackageEvidence.Device(
                    manufacturer = maker, model = "Unknown retail model", board = "",
                    firmware = listOf(p.fingerprint, build, inc), installedPackages = setOf(id),
                    deviceCode = p.device, sdk = p.sdk, buildId = build, incremental = inc,
                    brand = maker, fingerprint = p.fingerprint, product = p.product)
                for (id in p.positive.sorted())
                    add(Fixture("review:sparse:${p.id}:$id", unit(id, "Different ODM label")))
                for (id in p.withheld.sorted())
                    add(Fixture("review:withheld:${p.id}:$id", unit(id, p.maker)))
                for (id in p.keep.sorted()) {
                    val exact = unit(id, p.maker)
                    add(Fixture("review:keep:${p.id}:$id", exact))
                    add(Fixture("review:unrelated:${p.id}:$id",
                        exact.copy(deviceCode = "OTHER_DEVICE", product = "OTHER_PRODUCT",
                            fingerprint = "", firmware = listOf("other.999"), buildId = "other", incremental = "999")))
                }
            }
        }
    }

    private fun strings(a: JSONArray): List<String> = (0 until a.length()).map { a.getString(it) }
    private fun encode(f: Fixture): JSONObject {
        val d = f.device
        return JSONObject().put("id", f.id).put("manufacturer", d.manufacturer).put("model", d.model)
            .put("board", d.board).put("firmware", JSONArray(d.firmware))
            .put("installed", JSONArray(d.installedPackages.sorted())).put("device", d.deviceCode)
            .put("sdk", d.sdk).put("build", d.buildId).put("incremental", d.incremental)
            .put("brand", d.brand).put("fingerprint", d.fingerprint).put("product", d.product)
    }
    private fun decode(o: JSONObject): Fixture = Fixture(o.getString("id"), ManualPackageEvidence.Device(
        o.getString("manufacturer"), o.getString("model"), o.getString("board"),
        strings(o.getJSONArray("firmware")), strings(o.getJSONArray("installed")).toSet(),
        o.getString("device"), o.getInt("sdk"), o.getString("build"), o.getString("incremental"),
        o.getString("brand"), o.getString("fingerprint"), o.getString("product")))

    /** Direct ADB instrumentation leaves target APK installed for strict artifact retrieval. */
    private fun emit(kind: String, data: String) {
        val file = java.io.File(instrumentation.targetContext.filesDir, "catalogue-$kind.json")
        file.writeText(data, Charsets.UTF_8)
        assertTrue(file.length() > 0L)
    }

    @Test fun snapshotSameInventoriesBeforeAndAfter() {
        val context = instrumentation.targetContext
        var revision = ""
        val profiles = CleanYourTvReferenceDatabase.load(context) { revision = it }
        assertTrue(profiles.size >= 500)
        val reviewed = targetedReviewFixtures()
        assertEquals(101, reviewed.size)
        assertEquals(mapOf("sparse" to 29, "keep" to 28, "unrelated" to 28, "withheld" to 16),
            reviewed.groupingBy { it.id.split(':')[1] }.eachCount())
        assertEquals(reviewed.size, reviewed.map { it.id }.toSet().size)
        val current = (profiles.mapNotNull(::fixture) + reviewed).sortedBy { it.id }
        val baselineAsset = runCatching {
            instrumentation.context.assets.open("catalogue-review-fixtures.json")
                .bufferedReader().use { JSONArray(it.readText()) }
        }.getOrNull()
        val expectedRevision = InstrumentationRegistry.getArguments().getString("catalogueRevision")
        if (expectedRevision != null) assertEquals(expectedRevision, revision)
        if (expectedRevision == "eb7624ec0eaea2a2d255b114655594d25deb7d63")
            assertNotNull("Candidate must reuse the exported baseline fixture asset", baselineAsset)
        val baseline = baselineAsset?.let { a -> (0 until a.length()).map { decode(a.getJSONObject(it)) } } ?: current
        assertTrue(baseline.size >= 400)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        fun evaluate(fixtures: List<Fixture>): JSONArray = JSONArray(fixtures.map { f ->
            val d = f.device
            val scan = ManualPackageEvidence.Scan(d)
            val exact = ExactCatalogueProfilePolicy.trustedPackages(profiles, d).sorted()
            val manual = mutableListOf<String>()
            val capabilities = JSONObject()
            val conflicts = mutableListOf<String>()
            d.installedPackages.sorted().forEach { id ->
                val decision = scan.assess(id, index[id].orEmpty())
                if (decision.conflict) conflicts.add(id)
                if (decision.eligible) {
                    manual.add(id)
                    val count = decision.capabilityFirmwares.size
                    if (count > 0) capabilities.put(id, count)
                }
            }
            JSONObject().put("id", f.id).put("exact", JSONArray(exact)).put("manual", JSONArray(manual))
                .put("capabilityCounts", capabilities).put("conflicts", JSONArray(conflicts))
        })
        if (baselineAsset == null) emit("FIXTURE", JSONArray(baseline.map(::encode)).toString())
        val response = JSONObject().put("revision", revision).put("baseline", evaluate(baseline))
        if (baselineAsset != null) response.put("current", evaluate(current))
        emit("SNAPSHOT", response.toString())
        if (expectedRevision == "eb7624ec0eaea2a2d255b114655594d25deb7d63") {
            assertNotNull(baselineAsset)
            assertEquals("eb7624ec0eaea2a2d255b114655594d25deb7d63", revision)
            val keeps = mapOf(
                "sony-kd-43x8000g" to "com.mediatek.agent",
                "sony-kd-43x8200e" to "com.mediatek.agent",
                "sony-kd-49x8000g-hk" to "com.mediatek.agent",
                "sony-xbr-x805g-sa" to "com.mediatek.agent",
                "sharp-2k-eu" to "com.mediatek.android.leanbacklauncher.partnercustomizer",
                "vidda-mt9653" to "com.hisense.usbupgrade",
                "tcl-g08-au-android14" to "com.mediatek.backgrounddetection"
            )
            keeps.forEach { (profileId, packageId) ->
                val p = profiles.single { it.id == profileId }
                assertTrue(profileId, packageId in p.keepPackages)
                val d = requireNotNull(fixture(p)).device
                val result = ManualPackageEvidence.assess(packageId, index[packageId].orEmpty(), d)
                assertFalse(profileId, result.eligible)
                assertTrue(profileId, result.conflict)
                assertFalse(profileId, packageId in ExactCatalogueProfilePolicy.trustedPackages(profiles, d))
            }
            assertEquals(9, profiles.single { it.id == "sber-salute-tv-pb766" }.rebootCheckedPackages.size)
            assertEquals(setOf("com.sony.dtv.discovery", "com.sony.dtv.bivlinfo"),
                profiles.single { it.id == "sony-kd-55xf7596" }.rebootCheckedPackages)

            // Actual pinned new Telia profile. Source-only sparse ODM alias
            // fixture: exactly the product/codename/board/SDK and two anchors.
            val telia = profiles.single { it.id == "telia-tv-sdmc-dv8919x" }
            assertEquals("Telia-LT-STB", telia.primaryProductCode)
            assertEquals("DV8919-KLT", telia.device)
            assertEquals("ohm", telia.board)
            val target = "com.google.android.feedback"
            val anchors = setOf("com.ref.devicedataexport", "com.sdmc.bugtracker")
            val teliaUnit = ManualPackageEvidence.Device("SDMC alias", "Android TV", "ohm",
                listOf("20260909"), setOf(target) + anchors, "DV8919-KLT", 34,
                "20260909", "", "SDMC alias", "", "Telia-LT-STB")
            fun teliaEvidence(d: ManualPackageEvidence.Device) =
                ManualPackageEvidence.assess(target, listOf(telia), d)
            val teliaResult = teliaEvidence(teliaUnit)
            assertTrue(teliaResult.toString(), teliaResult.eligible && teliaResult.strictManual)
            assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, teliaResult.observations.single().basis)
            assertTrue(teliaResult.capabilityFirmwares.isEmpty())
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(telia), teliaUnit).isEmpty())
            for (wrong in listOf(teliaUnit.copy(product = "OTHER_PRODUCT_999"),
                teliaUnit.copy(deviceCode = "other"), teliaUnit.copy(board = "wrong"),
                teliaUnit.copy(sdk = 30), teliaUnit.copy(installedPackages = setOf(target, anchors.first())))) {
                assertFalse(wrong.toString(), teliaEvidence(wrong).eligible)
            }

            // Toshiba's owner explicitly verified the active list after reboots.
            // Five reviewed ordinary rows only; no exact-auto profile.
            val toshiba = profiles.single { it.id == "toshiba-55m550" }
            assertEquals(setOf("com.google.android.feedback", "com.google.android.partnersetup",
                "com.android.printspooler", "com.google.android.syncadapters.calendar",
                "com.hisense.storemode"), toshiba.rebootCheckedPackages)
            assertFalse(toshiba.exactOwnerProfile)
            val fw = requireNotNull(toshiba.primaryFirmwareIdentity)
            val fp = requireNotNull(fw.fingerprint)
            val toshibaUnit = ManualPackageEvidence.Device("ODM alias", "Android TV", toshiba.board.orEmpty(),
                listOf(fp, fw.buildId, fw.incremental), setOf(target), "songshan", 30,
                fw.buildId, fw.incremental, "ODM alias", fp, "songshan_emT_FFM")
            fun toshibaEvidence(d: ManualPackageEvidence.Device) =
                ManualPackageEvidence.assess(target, listOf(toshiba), d)
            val tResult = toshibaEvidence(toshibaUnit)
            assertTrue(tResult.toString(), tResult.eligible && tResult.strictManual)
            assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, tResult.observations.single().basis)
            assertTrue(tResult.capabilityFirmwares.isEmpty())
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(toshiba), toshibaUnit).isEmpty())
            for (wrong in listOf(toshibaUnit.copy(product = "OTHER_PRODUCT_999"),
                toshibaUnit.copy(deviceCode = "other"), toshibaUnit.copy(sdk = 28),
                toshibaUnit.copy(incremental = "different"))) {
                assertFalse(wrong.toString(), toshibaEvidence(wrong).eligible)
            }
        }
    }
}
