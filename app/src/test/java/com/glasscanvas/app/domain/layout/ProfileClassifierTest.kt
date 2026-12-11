package com.glasscanvas.app.domain.layout

import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.template.BuiltInTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileClassifierTest {

    @Test
    fun classify_zFoldCoverScreenIsCompact() {
        // Galaxy Z Fold cover display: tall narrow portrait (~1080x2520 @ 3.0 density -> 360dp wide, ratio 0.43)
        val profile = ProfileClassifier.classify(widthPx = 1080, heightPx = 2520, density = 3.0f)
        assertEquals(ScreenProfile.COMPACT, profile)
    }

    @Test
    fun classify_zFoldInnerScreenIsExpanded() {
        // Galaxy Z Fold inner display: near-square (~1968x2184 @ 2.625 density -> 749dp, ratio 0.90)
        val profile = ProfileClassifier.classify(widthPx = 1968, heightPx = 2184, density = 2.625f)
        assertEquals(ScreenProfile.EXPANDED, profile)
    }

    @Test
    fun classify_standardSlabPhoneIsCompact() {
        // Typical 6.7" slab phone: 1080x2400 @ 2.625 density -> 411dp wide, ratio 0.45
        val profile = ProfileClassifier.classify(widthPx = 1080, heightPx = 2400, density = 2.625f)
        assertEquals(ScreenProfile.COMPACT, profile)
    }

    @Test
    fun classify_landscapeTabletIsExpanded() {
        // Landscape tablet: 2560x1600 @ 2.0 density -> 800dp smallest width, ratio 1.60
        val profile = ProfileClassifier.classify(widthPx = 2560, heightPx = 1600, density = 2.0f)
        assertEquals(ScreenProfile.EXPANDED, profile)
    }

    @Test
    fun classify_invalidDimensionsFallbackToCompact() {
        assertEquals(ScreenProfile.COMPACT, ProfileClassifier.classify(0, 2400, 3.0f))
        assertEquals(ScreenProfile.COMPACT, ProfileClassifier.classify(1080, -1, 3.0f))
        assertEquals(ScreenProfile.COMPACT, ProfileClassifier.classify(1080, 2400, 0f))
    }

    @Test
    fun fallbackProjector_projectsPopulatedProfileWhenTargetIsEmpty() {
        val base = BuiltInTemplates.defaultPreset()
        val compactOnly = base.copy(expandedModules = emptyList())

        val projected = ProfileFallbackProjector.resolveModules(compactOnly, ScreenProfile.EXPANDED)
        assertEquals(base.compactModules.size, projected.size)
        assertTrue(projected.all { it.bounds.x in 0f..1f && it.bounds.y in 0f..1f })
    }
}
