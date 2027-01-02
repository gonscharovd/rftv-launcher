package com.rftv.launcher

import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvInputSourcePolicyTest {
    private fun candidate(
        id: String,
        label: String,
        type: Int = TvInputInfo.TYPE_HDMI,
        connected: Boolean = true,
        passthrough: Boolean = true,
        parent: String? = null,
        uri: String = "content://android.media.tv/passthrough/$id",
        mime: String = "vnd.android.cursor.item/channel",
        handler: String = "tv.inputs"
    ) = TvInputSourceCandidate(
        id, label, label, uri, mime, handler, connected, type, passthrough, parent
    )

    @Test
    fun documentedNativeViewerIsAnExplicitFallbackNotAFakePhysicalSignal() {
        val viewer = requireNotNull(TvInputSourcePolicy.nativeFallbackCandidate("com.mitv.livetv"))
        assertEquals("ТВ", viewer.title)
        assertEquals(false, viewer.connected)
        assertEquals(false, viewer.builtInTuner)
        assertEquals(true, viewer.nativeViewer)
        assertNull(TvInputSourcePolicy.nativeFallbackCandidate("com.other.streaming"))
        assertEquals(listOf(viewer), TvInputSourcePolicy.selectable(listOf(viewer,
            viewer.copy(handlerPackage = "com.other.streaming"),
            viewer.copy(connected = true))))
    }

    @Test
    fun oneBrokenOemInputCannotHideOtherPhysicalSockets() {
        val errors = mutableListOf<Exception>()
        val sources = TvInputSourcePolicy.readIndependently(listOf("hdmi1", "broken", "skip", "av"),
            { errors.add(it) }) { id ->
            when (id) {
                "broken" -> throw SecurityException("OEM input unavailable")
                "skip" -> null
                "av" -> candidate(id, "AV", TvInputInfo.TYPE_COMPOSITE, connected = false)
                else -> candidate(id, "HDMI 1")
            }
        }
        assertEquals(listOf("hdmi1", "av"), TvInputSourcePolicy.selectable(sources).map { it.inputId })
        assertEquals(1, errors.size)
    }

    @Test
    fun cancelledInputReadDoesNotContinueWithRemainingSockets() {
        val attempted = mutableListOf<String>()
        val result = runCatching {
            TvInputSourcePolicy.readIndependently(listOf("first", "second"),
                { error("Cancellation must not be logged as an OEM failure") }) { id ->
                attempted.add(id)
                throw InterruptedException()
            }
        }
        assertEquals(true, result.exceptionOrNull() is InterruptedException)
        assertEquals(listOf("first"), attempted)
    }

    @Test
    fun onlyResolvableSourcesAreShown() {
        val sources = TvInputSourcePolicy.selectable(listOf(
            candidate("hdmi1", "HDMI 1"),
            candidate("broken", "HDMI 2", uri = ""),
            candidate("no-handler", "AV", TvInputInfo.TYPE_COMPOSITE, handler = ""),
            candidate("", "HDMI"),
            candidate("wrong-mime", "HDMI 3", mime = "vnd.android.cursor.dir/channel")
        ))
        assertEquals(listOf("hdmi1"), sources.map { it.inputId })
    }

    @Test
    fun appsAndLogicalCecDevicesAreNotPhysicalPorts() {
        val sources = TvInputSourcePolicy.selectable(listOf(
            candidate("hdmi1", "HDMI 1"),
            candidate("hdmi2", "HDMI 2", connected = false),
            candidate("av", "AV", TvInputInfo.TYPE_COMPOSITE, connected = false),
            candidate("streaming-app", "HDMI 3", TvInputInfo.TYPE_TUNER, passthrough = false),
            candidate("unknown-app", "HDMI 9", TvInputInfo.TYPE_OTHER),
            candidate("cec-player", "Game Console", parent = "hdmi1"),
            candidate("bad-tuner", "AV", TvInputInfo.TYPE_TUNER),
            candidate("bad-passthrough", "HDMI 4", passthrough = false),
            candidate("usb", "USB", TvInputInfo.TYPE_OTHER)
        ))
        assertEquals(setOf("hdmi1", "hdmi2", "av"), sources.map { it.inputId }.toSet())
        assertEquals(3, sources.size)
        assertNull(TvInputSourcePolicy.physicalKind(TvInputInfo.TYPE_HDMI, true, "hdmi1"))
    }

    @Test
    fun realAnaloguePortsAreAvAndHardwareNamesNeverComeFromApps() {
        for (type in listOf(TvInputInfo.TYPE_COMPOSITE, TvInputInfo.TYPE_COMPONENT,
            TvInputInfo.TYPE_SVIDEO, TvInputInfo.TYPE_SCART)) {
            assertEquals("AV", TvInputSourcePolicy.physicalKind(type, true, null))
        }
        assertEquals("HDMI 2", TvInputSourcePolicy.portTitle("HDMI", "HDMI2 (eARC)"))
        assertEquals("HDMI 1", TvInputSourcePolicy.portTitle("HDMI", "hdmi-1"))
        assertEquals("AV 1", TvInputSourcePolicy.portTitle("AV", "AV1"))
        assertEquals("HDMI", TvInputSourcePolicy.portTitle("HDMI", "TV app"))
        assertEquals("HDMI", TvInputSourcePolicy.portTitle("HDMI", "HW5"))
        assertEquals("AV", TvInputSourcePolicy.portTitle("AV", null))
    }

    @Test
    fun builtInTunerIsAllowedWithoutAllowingStreamingApps() {
        val tuner = candidate("vendor.tv/.Input/HW0", "ТВ", TvInputInfo.TYPE_TUNER,
            passthrough = false, uri = "content://android.media.tv/channel?input=vendor.tv",
            mime = "vnd.android.cursor.dir/channel").copy(builtInTuner = true)
        val streaming = tuner.copy(inputId = "streaming/.Input", builtInTuner = false)
        val child = tuner.copy(inputId = "child", parentId = "parent")
        val fakePassthrough = tuner.copy(inputId = "fake", passthrough = true)
        val wrongMime = tuner.copy(inputId = "wrong", mimeType = "vnd.android.cursor.item/channel")
        assertEquals(setOf(tuner.inputId, "hdmi"), TvInputSourcePolicy.selectable(
            listOf(tuner, streaming, child, fakePassthrough, wrongMime, candidate("hdmi", "HDMI 1")))
            .map { it.inputId }.toSet())
        assertEquals(true, TvInputSourcePolicy.hasBuiltInTunerEvidence(true, "vendor/.Input/HW0", false))
        assertEquals(true, TvInputSourcePolicy.hasBuiltInTunerEvidence(true, "vendor/.Input", true))
        assertEquals(false, TvInputSourcePolicy.hasBuiltInTunerEvidence(false, "app/.Input/HW0", true))
        assertEquals(false, TvInputSourcePolicy.hasBuiltInTunerEvidence(true, "streaming/.Input", false))
        assertEquals("ТВ", TvInputSourcePolicy.portTitle("ТВ", "Vendor TV Service"))
        assertEquals("ТВ (цифровое)", TvInputSourcePolicy.portTitle("ТВ", "DTV"))
    }

    @Test
    fun multipleTunerServicesHaveOneVisibleTvRowWithoutLosingDistinctRoutes() {
        val tuner = candidate("vendor/.Input/HW0", "ТВ", TvInputInfo.TYPE_TUNER,
            passthrough = false, uri = "content://android.media.tv/channel?input=0",
            mime = "vnd.android.cursor.dir/channel").copy(builtInTuner = true)
        val other = tuner.copy(inputId = "vendor/.Input/HW1",
            uri = "content://android.media.tv/channel?input=1", connected = false)
        val duplicateRoute = tuner.copy(inputId = "vendor/.Input/HW2")
        val hdmi = candidate("hdmi", "HDMI")
        val anotherHdmi = candidate("hdmi2", "HDMI")
        val rows = TvInputSourcePolicy.displayRows(listOf(tuner, other, duplicateRoute, hdmi, anotherHdmi))
        assertEquals(1, rows.count { it.title == "ТВ" })
        assertEquals(2, rows.count { it.title == "HDMI" })
        val tv = rows.single { it.title == "ТВ" }
        assertEquals(listOf(tuner, other), tv.routes)
        assertEquals(true, tv.connected)
        assertEquals(listOf("ТВ — вариант 1", "ТВ — вариант 2"),
            TvInputSourcePolicy.tunerChoiceLabels(tv.routes))
        assertEquals(listOf("Цифровое ТВ", "Аналоговое ТВ"),
            TvInputSourcePolicy.tunerChoiceLabels(listOf(tuner.copy(title = "ТВ (цифровое)"),
                other.copy(title = "ТВ (аналоговое)"))))
        val fallback = requireNotNull(TvInputSourcePolicy.nativeFallbackCandidate("com.mitv.livetv"))
        assertEquals(listOf(fallback), TvInputSourcePolicy.displayRows(listOf(fallback)).single().routes)
    }

    @Test
    fun onlyVerifiedTunerCanDisplayTvEvenWhenOemLabelsOtherPortsTv() {
        val tuner = candidate("vendor/.Input/HW0", "ТВ", TvInputInfo.TYPE_TUNER,
            passthrough = false, uri = "content://android.media.tv/channel?input=0",
            mime = "vnd.android.cursor.dir/channel").copy(builtInTuner = true)
        val hdmi = candidate("hdmi", "ТВ")
        val av = candidate("av", "ТВ", TvInputInfo.TYPE_COMPOSITE)
        val rows = TvInputSourcePolicy.displayRows(listOf(tuner, hdmi, av))
        assertEquals(1, rows.count { it.title == "ТВ" })
        assertEquals(setOf("ТВ", "HDMI", "AV"), rows.map { it.title }.toSet())
        assertEquals(setOf(tuner.inputId, hdmi.inputId, av.inputId),
            rows.flatMap { it.routes }.map { it.inputId }.toSet())
        assertEquals("HDMI", rows.single { it.title == "HDMI" }.routes.single().title)
    }

    @Test
    fun sourceStatusDoesNotInventADisconnectionWhenFirmwareDoesNotReportIt() {
        assertEquals("подключён", TvInputSourcePolicy.connectionLabel(TvInputManager.INPUT_STATE_CONNECTED))
        assertEquals("в ожидании", TvInputSourcePolicy.connectionLabel(TvInputManager.INPUT_STATE_CONNECTED_STANDBY))
        assertEquals("не подключён", TvInputSourcePolicy.connectionLabel(TvInputManager.INPUT_STATE_DISCONNECTED))
        assertEquals("состояние неизвестно", TvInputSourcePolicy.connectionLabel(null))
        val unknown = candidate("hdmi1", "HDMI 1").copy(
            subtitle = TvInputSourcePolicy.connectionLabel(null), connected = false)
        assertEquals("HDMI 1", TvInputSourcePolicy.dialogLabel(unknown))
        assertEquals("HDMI 1. состояние неизвестно", TvInputSourcePolicy.accessibleLabel(unknown))
        for (state in listOf(TvInputManager.INPUT_STATE_CONNECTED_STANDBY,
                TvInputManager.INPUT_STATE_DISCONNECTED, null)) {
            assertEquals(false, TvInputSourcePolicy.hasActiveConnection(state))
            assertEquals(0xFF9CA3AF.toInt(), TvInputSourcePolicy.indicatorColor(TvInputSourcePolicy.hasActiveConnection(state)))
        }
        assertEquals(true, TvInputSourcePolicy.hasActiveConnection(TvInputManager.INPUT_STATE_CONNECTED))
        assertEquals(0xFF22C55E.toInt(), TvInputSourcePolicy.indicatorColor(true))
    }

    @Test
    fun duplicateIdsAreRemovedAndConnectedSourcesComeFirst() {
        val sources = TvInputSourcePolicy.selectable(listOf(
            candidate("av", "AV", TvInputInfo.TYPE_COMPOSITE, connected = false),
            candidate("hdmi2", "HDMI 2"),
            candidate("hdmi1", "HDMI 1"),
            candidate("hdmi1", "HDMI 1 duplicate", connected = false)
        ))
        assertEquals(listOf("hdmi1", "hdmi2", "av"), sources.map { it.inputId })
        assertEquals("HDMI 1", sources.first().title)
    }

    @Test fun commonViewerCandidateRetainsEveryRouteAndRejectsKnownModes() {
        val tuner = candidate("vendor/.Input/HW0", "ТВ", TvInputInfo.TYPE_TUNER,
            passthrough = false, uri = "content://android.media.tv/channel?input=0",
            mime = "vnd.android.cursor.dir/channel", handler = "verified.viewer").copy(builtInTuner = true)
        val other = tuner.copy(inputId = "vendor/.Input/HW1", uri = "content://android.media.tv/channel?input=1")
        val routes = listOf(tuner, other)
        assertEquals("verified.viewer", TvInputSourcePolicy.commonUnlabelledTunerViewer(routes))
        assertEquals(routes, TvInputSourcePolicy.displayRows(routes).single().routes)
        assertNull(TvInputSourcePolicy.commonUnlabelledTunerViewer(routes.take(1)))
        assertNull(TvInputSourcePolicy.commonUnlabelledTunerViewer(listOf(tuner, other.copy(handlerPackage = "other.viewer"))))
        assertNull(TvInputSourcePolicy.commonUnlabelledTunerViewer(listOf(tuner, other.copy(title = "ТВ (цифровое)"))))
        assertNull(TvInputSourcePolicy.commonUnlabelledTunerViewer(listOf(tuner, other.copy(builtInTuner = false))))
        assertNull(TvInputSourcePolicy.commonUnlabelledTunerViewer(listOf(tuner, candidate("hdmi", "HDMI 1"))))
    }
}
