package com.glasscanvas.app.domain.layout

import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import kotlin.math.min

object ProfileClassifier {
    fun classify(widthPx: Int, heightPx: Int, density: Float): ScreenProfile {
        if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return ScreenProfile.COMPACT
        val smallestWidthDp = min(widthPx, heightPx) / density
        val aspectRatio = widthPx.toFloat() / heightPx.toFloat()
        return if (smallestWidthDp >= 600f || aspectRatio >= 0.72f) {
            ScreenProfile.EXPANDED
        } else {
            ScreenProfile.COMPACT
        }
    }
}

object ProfileFallbackProjector {
    /**
     * Resolves modules for [targetProfile], projecting from the opposite profile if the
     * target list is empty so folding/unfolding never renders a blank screen.
     */
    fun resolveModules(
        preset: PresetConfig,
        targetProfile: ScreenProfile
    ): List<ModuleInstance> {
        val direct = preset.modulesFor(targetProfile)
        if (direct.isNotEmpty()) return direct

        val fallback = when (targetProfile) {
            ScreenProfile.COMPACT -> preset.expandedModules
            ScreenProfile.EXPANDED -> preset.compactModules
        }
        return fallback.map { module ->
            module.copy(bounds = module.bounds.clamped())
        }
    }
}
