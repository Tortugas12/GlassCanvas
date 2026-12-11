package com.glasscanvas.app.engine

import android.graphics.Color
import android.graphics.RuntimeShader
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType

enum class ShaderProgram {
    AURORA_MESH,
    LIQUID_GLASS_FLOW,
    STARFIELD_DRIFT
}

object AgslShaders {

    private const val AURORA_MESH_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = uv + iParallax * 0.08;
            float t = iTime * 0.28;

            float wave1 = sin(p.x * 3.4 + t + sin(p.y * 2.1 - t * 0.7)) * 0.5 + 0.5;
            float wave2 = cos(p.y * 4.2 - t * 0.85 + cos(p.x * 2.8 + t * 0.6)) * 0.5 + 0.5;
            float ribbon = smoothstep(0.18, 0.88, sin((p.x * 2.2 + p.y * 1.6) * 2.0 + t * 1.1) * 0.5 + 0.5);

            half3 col = mix(uPrimary.rgb, uSecondary.rgb, half(wave1 * 0.72));
            col = mix(col, uAccent.rgb, half(wave2 * ribbon * 0.55));
            float vignette = smoothstep(1.15, 0.15, length(uv - float2(0.5)));
            col *= half(0.76 + 0.24 * vignette);
            return half4(col, 1.0);
        }
    """

    private const val LIQUID_GLASS_FLOW_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = (uv - 0.5) * 2.0 + iParallax * 0.12;
            float t = iTime * 0.22;

            float2 q = float2(
                sin(p.y * 2.3 + t) + cos(p.x * 1.8 - t * 0.7),
                cos(p.x * 2.1 + t * 0.9) - sin(p.y * 2.5 + t * 0.5)
            );
            float f = sin(length(p + q * 0.35) * 3.2 - t * 1.4) * 0.5 + 0.5;
            float spec = smoothstep(0.62, 0.98, sin((p.x - p.y) * 3.5 + q.x + t) * 0.5 + 0.5);

            half3 col = mix(uPrimary.rgb, uSecondary.rgb, half(f * 0.85));
            col = mix(col, uAccent.rgb, half(spec * 0.48));
            return half4(col, 1.0);
        }
    """

    private const val STARFIELD_DRIFT_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = uv + iParallax * 0.06;
            float t = iTime * 0.18;

            float nebula = sin(p.x * 2.6 + t) * cos(p.y * 2.2 - t * 0.6) * 0.5 + 0.5;
            half3 col = mix(uPrimary.rgb, uSecondary.rgb, half(nebula * 0.65));

            float2 grid = (uv + float2(iParallax.x * 0.12, -t * 0.06)) * float2(26.0, 44.0);
            float2 cell = floor(grid);
            float2 f = fract(grid) - 0.5;
            float rnd = hash21(cell);
            float twinkle = 0.55 + 0.45 * sin(iTime * (1.5 + rnd * 3.0) + rnd * 6.283);
            float star = smoothstep(0.16, 0.01, length(f)) * step(0.86, rnd) * twinkle;

            col += uAccent.rgb * half(star * 0.95);
            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    fun programFor(type: BackgroundType): ShaderProgram? = when (type) {
        BackgroundType.AURORA_SHADER -> ShaderProgram.AURORA_MESH
        BackgroundType.LIQUID_GLASS -> ShaderProgram.LIQUID_GLASS_FLOW
        BackgroundType.MESH_GRADIENT -> ShaderProgram.STARFIELD_DRIFT
        BackgroundType.SOLID_COLOR, BackgroundType.CUSTOM_IMAGE -> null
    }

    fun sourceFor(program: ShaderProgram): String = when (program) {
        ShaderProgram.AURORA_MESH -> AURORA_MESH_SRC
        ShaderProgram.LIQUID_GLASS_FLOW -> LIQUID_GLASS_FLOW_SRC
        ShaderProgram.STARFIELD_DRIFT -> STARFIELD_DRIFT_SRC
    }

    fun createShader(program: ShaderProgram): RuntimeShader? = runCatching {
        RuntimeShader(sourceFor(program))
    }.getOrNull()

    fun updateUniforms(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        timeSec: Float,
        parallaxX: Float,
        parallaxY: Float,
        config: BackgroundConfig
    ) {
        shader.setFloatUniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("iTime", timeSec * config.animationSpeed.coerceIn(0.1f, 3.0f))
        shader.setFloatUniform("iParallax", parallaxX, parallaxY)
        shader.setColorUniform("uPrimary", Color.valueOf(config.primaryColorArgb.toInt()))
        shader.setColorUniform("uSecondary", Color.valueOf(config.secondaryColorArgb.toInt()))
        shader.setColorUniform("uAccent", Color.valueOf(config.tertiaryColorArgb.toInt()))
    }
}
