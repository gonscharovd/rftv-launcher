package com.rftv.launcher

import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import org.junit.Assert.*
import org.junit.Test

class TvInputInventoryTest {
    private data class Input(
        val id: String,
        val type: Int = TvInputInfo.TYPE_HDMI,
        val pass: Boolean = true,
        val parent: String? = null,
        val label: String = "HDMI 1",
        val hardware: Boolean = false
    )
    private open class Fake(private val items: List<Input>) : TvInputInventory.Source<Input> {
        val resolved = mutableListOf<String>()
        override fun inputs() = items
        override fun id(input: Input) = input.id
        override fun type(input: Input) = input.type
        override fun passthrough(input: Input) = input.pass
        override fun parentId(input: Input) = input.parent
        override fun label(input: Input): String? =
            if (input.id == "broken") throw IllegalStateException("OEM label") else input.label
        override fun builtInTuner(input: Input) = input.hardware
        override fun tunerChannelsUri(inputId: String) = "content://tv/channel?input=$inputId"
        override fun channelUri(inputId: String) = "content://tv/passthrough/$inputId"
        override fun resolveHandler(uri: String, mime: String): TvInputInventory.Handler? {
            assertEquals("vnd.android.cursor.item/channel", mime)
            resolved += uri
            return when {
                uri.endsWith("/resolver") -> TvInputInventory.Handler("android", "ResolverActivity")
                uri.endsWith("/fallback") -> TvInputInventory.Handler("vendor.tv", "VendorResolverActivity")
                uri.endsWith("/missing") -> null
                else -> TvInputInventory.Handler("vendor.tv", "TvActivity")
            }
        }
        override fun state(inputId: String): Int? =
            if (inputId == "unknown") throw IllegalStateException("OEM state")
            else TvInputManager.INPUT_STATE_CONNECTED
    }

    @Test fun nativeViewersAreProtectedEvenWhenSeveralCanOpenTheSameInput() {
        val handlers = listOf(
            TvInputInventory.Handler("oem.tv.viewer", "LiveTvActivity", true),
            TvInputInventory.Handler("oem.tv.viewer", "HdmiActivity", true),
            TvInputInventory.Handler("oem.inputs", "InputActivity", true),
            TvInputInventory.Handler("third.party", "TvActivity", false),
            TvInputInventory.Handler("android", "ResolverActivity", true),
            TvInputInventory.Handler("oem.chooser", "ResolverActivity", true))
        assertEquals(setOf("oem.tv.viewer", "oem.inputs"), TvInputInventory.protectedSystemHandlers(handlers))
    }

    @Test fun brokenOemInputCannotHidePhysicalPortsAndNonphysicalInputsAreNotResolved() {
        val source = Fake(listOf(Input("hdmi"), Input("broken"), Input("av",
            TvInputInfo.TYPE_COMPOSITE, label = "AV"), Input("cec", parent = "hdmi"),
            Input("app", pass = false)))
        val errors = mutableListOf<Exception>()
        val result = TvInputInventory.read(source, onInputError = { errors += it })
        assertEquals(listOf("hdmi", "av"), result.map { it.inputId })
        assertEquals(listOf("HDMI 1", "AV"), result.map { it.title })
        assertEquals(1, errors.size)
        assertTrue(source.resolved.none { it.endsWith("/cec") || it.endsWith("/app") })
        assertTrue(result.all { it.connected })
    }

    @Test fun builtInTunerUsesChannelsUriAndOnlySystemHandler() {
        val source = object : Fake(listOf(
            Input("dtv", TvInputInfo.TYPE_TUNER, pass = false, hardware = true, label = "DTV"),
            Input("streaming", TvInputInfo.TYPE_TUNER, pass = false),
            Input("no-handler", TvInputInfo.TYPE_TUNER, pass = false, hardware = true),
            Input("non-system", TvInputInfo.TYPE_TUNER, pass = false, hardware = true),
            Input("hdmi")
        )) {
            override fun resolveHandler(uri: String, mime: String): TvInputInventory.Handler? =
                if (mime == "vnd.android.cursor.dir/channel") {
                    resolved += uri
                    when {
                        uri.endsWith("no-handler") -> null
                        uri.endsWith("non-system") -> TvInputInventory.Handler("streaming", "Player")
                        else -> TvInputInventory.Handler("vendor.tv", "TvActivity", systemApp = true)
                    }
                } else super.resolveHandler(uri, mime)
        }
        val sources = TvInputSourcePolicy.selectable(TvInputInventory.read(source))
        assertEquals(setOf("dtv", "hdmi"), sources.map { it.inputId }.toSet())
        val tuner = sources.first { it.inputId == "dtv" }
        assertEquals("ТВ (цифровое)", tuner.title)
        assertEquals("content://tv/channel?input=dtv", tuner.uri)
        assertEquals("vnd.android.cursor.dir/channel", tuner.mimeType)
        assertEquals("vendor.tv", tuner.handlerPackage)
        assertTrue(source.resolved.none { it.endsWith("streaming") })
    }

    @Test fun missingOrResolverHandlerIsNotAdvertisedAsAnInput() {
        val source = Fake(listOf(Input("resolver"), Input("fallback"), Input("missing"), Input("real")))
        assertEquals(listOf("real"), TvInputInventory.read(source).map { it.inputId })
    }

    @Test fun unknownConnectionRetainsUsableInputButNeverShowsItActive() {
        val result = TvInputInventory.read(Fake(listOf(Input("unknown")))).single()
        assertFalse(result.connected)
        assertEquals(TvInputSourcePolicy.connectionLabel(null), result.subtitle)
    }

    @Test fun inventoryFailureReturnsEmptyAndCancellationPropagates() {
        val errors = mutableListOf<Exception>()
        val broken = object : Fake(emptyList()) {
            override fun inputs(): List<Input> = throw IllegalStateException("OEM inventory")
        }
        assertTrue(TvInputInventory.read(broken, onInventoryError = { errors += it }).isEmpty())
        assertEquals(1, errors.size)
        val cancelled = object : Fake(listOf(Input("one"))) {
            override fun state(inputId: String): Int? = throw InterruptedException()
        }
        try {
            TvInputInventory.read(cancelled)
            fail("Cancellation must propagate")
        } catch (_: InterruptedException) {
        }
    }
}
