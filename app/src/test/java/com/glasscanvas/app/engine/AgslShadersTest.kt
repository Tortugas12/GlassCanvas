package com.glasscanvas.app.engine

import org.junit.Assert.assertTrue
import org.junit.Test

class AgslShadersTest {

    @Test
    fun `all shader programs declare layout(color) for color uniforms`() {
        ShaderProgram.entries.forEach { program ->
            val src = AgslShaders.sourceFor(program)
            assertTrue("$program missing layout(color) uPrimary", src.contains("layout(color) uniform half4 uPrimary;"))
            assertTrue("$program missing layout(color) uSecondary", src.contains("layout(color) uniform half4 uSecondary;"))
            assertTrue("$program missing layout(color) uAccent", src.contains("layout(color) uniform half4 uAccent;"))
        }
    }
}
