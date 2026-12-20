package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestGenerationTest {
    @Test
    fun newerRequestMakesPreviousCompletionStale() {
        val generation = RequestGeneration()
        val previous = generation.next()
        val current = generation.next()

        assertFalse(generation.isCurrent(previous))
        assertTrue(generation.isCurrent(current))
    }

    @Test
    fun lifecycleInvalidationRejectsPendingCompletion() {
        val generation = RequestGeneration()
        val pending = generation.next()

        generation.invalidate()

        assertFalse(generation.isCurrent(pending))
    }
}
