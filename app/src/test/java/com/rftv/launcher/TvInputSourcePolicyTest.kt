package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class TvInputSourcePolicyTest {
    @Test
    fun onlyResolvableSourcesAreShown() {
        val sources = TvInputSourcePolicy.selectable(
            listOf(
                TvInputSourceCandidate("hdmi1", "HDMI 1", "HDMI", "content://tv/1", "vnd.android.cursor.item/channel", "tv.inputs", true),
                TvInputSourceCandidate("broken", "HDMI 2", "HDMI", "", "vnd.android.cursor.item/channel", "tv.inputs", true),
                TvInputSourceCandidate("no-handler", "AV", "AV", "content://tv/av", "vnd.android.cursor.item/channel", "", true),
                TvInputSourceCandidate("", "TV", "Эфир", "content://tv/live", "vnd.android.cursor.dir/channel", "tv.inputs", true)
            )
        )

        assertEquals(listOf("hdmi1"), sources.map { it.inputId })
    }

    @Test
    fun duplicateIdsAreRemovedAndConnectedSourcesComeFirst() {
        val sources = TvInputSourcePolicy.selectable(
            listOf(
                TvInputSourceCandidate("av", "AV", "AV", "content://tv/av", "vnd.android.cursor.item/channel", "tv.inputs", false),
                TvInputSourceCandidate("hdmi2", "HDMI 2", "HDMI", "content://tv/2", "vnd.android.cursor.item/channel", "tv.inputs", true),
                TvInputSourceCandidate("hdmi1", "HDMI 1", "HDMI", "content://tv/1", "vnd.android.cursor.item/channel", "tv.inputs", true),
                TvInputSourceCandidate("hdmi1", "HDMI 1 duplicate", "HDMI", "content://tv/1b", "vnd.android.cursor.item/channel", "tv.inputs", false)
            )
        )

        assertEquals(listOf("hdmi1", "hdmi2", "av"), sources.map { it.inputId })
        assertEquals("HDMI 1", sources.first().title)
    }
}
