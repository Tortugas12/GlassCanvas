package com.glasscanvas.app.domain.template

import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ScreenProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class BuiltInTemplatesTest {

    @Test
    fun `no built-in layout has overlapping cards`() {
        val overlaps = BuiltInTemplates.all(nowEpochMs = 1L).flatMap { preset ->
            ScreenProfile.entries.flatMap { profile ->
                val modules = preset.modulesFor(profile)
                modules.flatMapIndexed { index, a ->
                    modules.drop(index + 1)
                        .filter { b -> a.bounds.overlaps(b.bounds) }
                        .map { b -> "${a.id} x ${b.id}" }
                }
            }
        }
        assertEquals(emptyList<String>(), overlaps)
    }

    private fun ModuleBounds.overlaps(other: ModuleBounds): Boolean =
        x + width > other.x + TOLERANCE && other.x + other.width > x + TOLERANCE &&
            y + height > other.y + TOLERANCE && other.y + other.height > y + TOLERANCE

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
