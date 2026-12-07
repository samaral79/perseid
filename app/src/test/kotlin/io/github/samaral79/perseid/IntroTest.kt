package io.github.samaral79.perseid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroTest {
    @Test fun `shows only after a fresh install, and only once`() {
        assertTrue(Intro.isNew(introSeen = false, installed = 100, updated = 100))
        assertFalse(Intro.isNew(introSeen = true, installed = 100, updated = 100))
        assertFalse(Intro.isNew(introSeen = false, installed = 100, updated = 200))
    }

    private fun steps(needsHomeButton: Boolean): List<IntroStep> {
        val intro = Intro(needsHomeButton)
        return generateSequence { intro.step?.also { intro.next() } }.toList().also { assertNull(intro.step) }
    }

    @Test fun `explains the Home button only where it needs setting up`() {
        assertEquals(IntroStep.entries, steps(needsHomeButton = true))
        assertEquals(IntroStep.entries - IntroStep.HOME_BUTTON, steps(needsHomeButton = false))
    }

    @Test fun `counts steps without the title`() {
        val intro = Intro(needsHomeButton = true)
        intro.next()
        assertEquals(0, intro.number)
        assertEquals(5, intro.count)
    }
}
