package com.glasscanvas.app.engine

import android.graphics.Color
import android.graphics.RuntimeShader
import com.glasscanvas.app.data.telemetry.WeatherSnapshot
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType

enum class ShaderProgram {
    AURORA_MESH,
    LIQUID_GLASS_FLOW,
    ORGANIC_MESH,
    WEATHER_LIVE,
    PRISM_CAUSTICS,
    CYBER_TOPO,
    SILK_RIBBONS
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

    private const val ORGANIC_MESH_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = uv + iParallax * 0.08;
            float t = iTime * 0.24;

            float2 c1 = float2(0.28 + 0.16 * sin(t * 0.9), 0.30 + 0.14 * cos(t * 0.7));
            float2 c2 = float2(0.74 + 0.14 * cos(t * 0.8), 0.36 + 0.18 * sin(t * 1.1));
            float2 c3 = float2(0.42 + 0.18 * sin(t * 0.6 + 1.4), 0.74 + 0.14 * cos(t * 0.85));
            float2 c4 = float2(0.72 + 0.15 * cos(t * 0.65 + 2.1), 0.72 + 0.16 * sin(t * 0.75 + 0.8));

            float w1 = exp(-3.4 * dot(p - c1, p - c1));
            float w2 = exp(-3.2 * dot(p - c2, p - c2));
            float w3 = exp(-3.6 * dot(p - c3, p - c3));
            float w4 = exp(-3.8 * dot(p - c4, p - c4));
            float wSum = max(w1 + w2 + w3 + w4 + 0.25, 0.001);

            half3 midTone = mix(uPrimary.rgb, uSecondary.rgb, half(0.5));
            half3 col = (
                uPrimary.rgb * half(w1 + 0.25) +
                uSecondary.rgb * half(w2) +
                uAccent.rgb * half(w3) +
                midTone * half(w4)
            ) / half(wSum);

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    private const val WEATHER_LIVE_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;
        uniform float uWeatherMode;

        float hash21(float2 p) {
            p = fract(p * float2(127.1, 311.7));
            p += dot(p, p + 34.23);
            return fract(p.x * p.y);
        }

        float softCloud(float2 p, float t) {
            float n1 = sin(p.x * 3.1 + t * 0.35 + cos(p.y * 2.4 - t * 0.2)) * 0.5 + 0.5;
            float n2 = cos(p.x * 5.7 - t * 0.25 + sin(p.y * 4.1 + t * 0.3)) * 0.5 + 0.5;
            return n1 * 0.65 + n2 * 0.35;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = uv + iParallax * 0.06;
            float t = iTime;

            if (uWeatherMode < 0.5) {
                // 0.0: Clear Day - sunlit golden haze
                half3 skyTop = mix(half3(0.08, 0.24, 0.48), uSecondary.rgb, half(0.35));
                half3 skyBot = mix(half3(0.28, 0.52, 0.72), uAccent.rgb, half(0.25));
                half3 col = mix(skyTop, skyBot, half(clamp(uv.y, 0.0, 1.0)));
                float2 sunPos = float2(0.76, 0.18) - iParallax * 0.04;
                float d = length((uv - sunPos) * float2(1.0, iResolution.y / max(iResolution.x, 1.0)));
                float sunCore = smoothstep(0.26, 0.02, d);
                float sunHaze = smoothstep(0.85, 0.05, d);
                float rays = sin((uv.x - uv.y * 0.5) * 8.0 + t * 0.35) * 0.5 + 0.5;
                col += half3(1.0, 0.86, 0.58) * half(sunHaze * 0.42 + sunCore * 0.55);
                col += half3(1.0, 0.92, 0.72) * half(rays * sunHaze * 0.12);
                return half4(clamp(col, 0.0, 1.0), 1.0);
            } else if (uWeatherMode < 1.5) {
                // 1.0: Clear Night - deep starry indigo
                half3 nightTop = mix(half3(0.02, 0.04, 0.12), uPrimary.rgb, half(0.45));
                half3 nightBot = mix(half3(0.06, 0.11, 0.24), uSecondary.rgb, half(0.35));
                half3 col = mix(nightTop, nightBot, half(uv.y));
                float2 grid = (uv + float2(iParallax.x * 0.08, -t * 0.008)) * float2(28.0, 48.0);
                float2 cell = floor(grid);
                float2 f = fract(grid) - 0.5;
                float rnd = hash21(cell);
                float twinkle = 0.5 + 0.5 * sin(t * (1.8 + rnd * 3.2) + rnd * 6.283);
                float star = smoothstep(0.15, 0.01, length(f)) * step(0.84, rnd) * twinkle;
                float moonGlow = smoothstep(0.45, 0.02, length(uv - float2(0.78, 0.16)));
                col += half3(0.78, 0.88, 1.0) * half(star * 0.9 + moonGlow * 0.22);
                return half4(clamp(col, 0.0, 1.0), 1.0);
            } else if (uWeatherMode < 2.5) {
                // 2.0: Cloudy / Fog - soft drifting cloud layers
                half3 base = mix(uPrimary.rgb * half(0.7), half3(0.14, 0.19, 0.27), half(0.6));
                half3 mist = mix(half3(0.42, 0.49, 0.58), uAccent.rgb, half(0.22));
                float c1 = softCloud(p * float2(1.4, 2.0), t * 0.7);
                float c2 = softCloud(p * float2(2.3, 3.2) + float2(1.7, 0.9), t * 0.45);
                half3 col = mix(base, mist, half(smoothstep(0.25, 0.85, c1 * 0.6 + c2 * 0.4) * 0.75));
                return half4(clamp(col, 0.0, 1.0), 1.0);
            } else if (uWeatherMode < 3.5) {
                // 3.0: Rain - diagonal glowing rain streaks
                half3 bg = mix(half3(0.05, 0.09, 0.16), uPrimary.rgb, half(0.45));
                float cloud = softCloud(p * float2(1.8, 2.2), t * 0.5);
                half3 col = mix(bg, mix(half3(0.14, 0.22, 0.34), uSecondary.rgb, half(0.35)), half(cloud * 0.45));
                float2 r1 = float2(uv.x * 26.0 + uv.y * 5.0, uv.y * 8.0 - t * 4.2);
                float2 r2 = float2(uv.x * 42.0 + uv.y * 7.5, uv.y * 12.0 - t * 6.0);
                float drop1 = smoothstep(0.14, 0.0, abs(fract(r1.x) - 0.5)) * smoothstep(0.65, 0.0, fract(r1.y)) * step(0.62, hash21(floor(r1)));
                float drop2 = smoothstep(0.12, 0.0, abs(fract(r2.x) - 0.5)) * smoothstep(0.55, 0.0, fract(r2.y)) * step(0.72, hash21(floor(r2)));
                col += mix(half3(0.55, 0.82, 1.0), uAccent.rgb, half(0.45)) * half(drop1 * 0.48 + drop2 * 0.32);
                return half4(clamp(col, 0.0, 1.0), 1.0);
            } else if (uWeatherMode < 4.5) {
                // 4.0: Storm - brooding clouds + periodic distant lightning glow
                half3 stormDark = half3(0.03, 0.04, 0.08);
                half3 stormMid = mix(half3(0.10, 0.13, 0.22), uSecondary.rgb, half(0.3));
                float cloud = softCloud(p * float2(2.0, 2.6), t * 0.9);
                half3 col = mix(stormDark, stormMid, half(cloud * 0.65));
                float cycle = fract(t * 0.16);
                float flash = smoothstep(0.92, 0.96, cycle) * smoothstep(1.0, 0.965, cycle);
                float boltGlow = smoothstep(0.75, 0.05, length(uv - float2(0.58 + 0.15 * sin(t * 0.5), 0.22)));
                col += mix(half3(0.76, 0.86, 1.0), uAccent.rgb, half(0.3)) * half(flash * boltGlow * 0.85);
                float2 r = float2(uv.x * 34.0 + uv.y * 8.0, uv.y * 10.0 - t * 5.8);
                float drop = smoothstep(0.12, 0.0, abs(fract(r.x) - 0.5)) * smoothstep(0.55, 0.0, fract(r.y)) * step(0.68, hash21(floor(r)));
                col += half3(0.65, 0.82, 0.98) * half(drop * 0.38);
                return half4(clamp(col, 0.0, 1.0), 1.0);
            } else {
                // 5.0: Snow - drifting layered snowflakes
                half3 topCol = mix(half3(0.08, 0.13, 0.22), uPrimary.rgb, half(0.4));
                half3 botCol = mix(half3(0.20, 0.28, 0.40), uSecondary.rgb, half(0.35));
                half3 col = mix(topCol, botCol, half(uv.y));
                float2 g1 = float2(uv.x * 16.0 + sin(t * 0.7 + uv.y * 4.0) * 0.4, uv.y * 26.0 - t * 1.1);
                float2 g2 = float2(uv.x * 28.0 + cos(t * 0.5 + uv.y * 5.0) * 0.35, uv.y * 44.0 - t * 0.75);
                float f1 = smoothstep(0.20, 0.04, length(fract(g1) - 0.5)) * step(0.76, hash21(floor(g1)));
                float f2 = smoothstep(0.18, 0.03, length(fract(g2) - 0.5)) * step(0.80, hash21(floor(g2)));
                col += half3(0.92, 0.96, 1.0) * half(f1 * 0.65 + f2 * 0.42);
                return half4(clamp(col, 0.0, 1.0), 1.0);
            }
        }
    """

    private const val PRISM_CAUSTICS_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        float causticPattern(float2 p, float t) {
            float v = 0.0;
            v += sin(p.x * 3.1 + t + cos(p.y * 2.7 - t * 0.8));
            v += cos(p.y * 3.6 - t * 0.9 + sin(p.x * 2.9 + t * 0.6));
            v += sin((p.x + p.y) * 2.4 - t * 0.7);
            float ridge = 1.0 - abs(v * 0.333);
            return ridge * ridge * ridge;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = (uv - 0.5) * 2.4 + iParallax * 0.14;
            float t = iTime * 0.45;

            float cR = causticPattern(p + float2(0.03, 0.01), t);
            float cG = causticPattern(p, t * 1.02);
            float cB = causticPattern(p - float2(0.03, 0.02), t * 1.04);

            float depth = smoothstep(1.3, 0.1, length(uv - float2(0.5)));
            half3 base = mix(uPrimary.rgb, uSecondary.rgb, half(clamp(uv.y * 0.75 + depth * 0.25, 0.0, 1.0)));
            half3 prism = half3(half(cR), half(cG), half(cB));
            half3 col = base + mix(uAccent.rgb, half3(1.0, 0.96, 1.0), half(0.35)) * prism * half(0.62);
            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    private const val CYBER_TOPO_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = (uv - 0.5) * float2(2.2, 3.6) + iParallax * 0.14;
            float t = iTime * 0.18;

            float e1 = sin(p.x * 1.9 + t) * cos(p.y * 1.5 - t * 0.7);
            float e2 = sin(length(p - float2(0.4 * sin(t), 0.3 * cos(t * 0.8))) * 2.4 - t * 0.6);
            float e3 = cos((p.x * 1.1 - p.y * 1.4) * 1.8 + t * 0.5);
            float elevation = (e1 * 0.45 + e2 * 0.35 + e3 * 0.20) * 0.5 + 0.5;

            float band = fract(elevation * 10.0);
            float line = smoothstep(0.08, 0.015, band) + smoothstep(0.92, 0.985, band);
            float majorBand = fract(elevation * 2.5);
            float majorLine = smoothstep(0.04, 0.008, majorBand) + smoothstep(0.96, 0.992, majorBand);

            half3 obsidian = mix(half3(0.01, 0.01, 0.02), uPrimary.rgb * half(0.45), half(elevation));
            half3 col = mix(obsidian, uSecondary.rgb, half(line * 0.48));
            col += uAccent.rgb * half(clamp(line * 0.35 + majorLine * 0.75, 0.0, 1.0));
            float vignette = smoothstep(1.25, 0.2, length(uv - float2(0.5)));
            col *= half(0.70 + 0.30 * vignette);
            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    private const val SILK_RIBBONS_SRC = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float2 iParallax;
        layout(color) uniform half4 uPrimary;
        layout(color) uniform half4 uSecondary;
        layout(color) uniform half4 uAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 p = uv + iParallax * 0.09;
            float t = iTime * 0.32;

            half3 col = mix(uPrimary.rgb * half(0.65), uPrimary.rgb, half(uv.y));

            for (int i = 0; i < 4; i++) {
                float fi = float(i);
                float phase = t * (0.75 + fi * 0.18) + fi * 1.35;
                float center = 0.20 + fi * 0.20 + 0.10 * sin(p.x * (2.6 + fi * 0.5) + phase)
                    + 0.045 * cos(p.x * 5.2 - phase * 0.8);
                float dist = p.y - center;
                float fold = smoothstep(0.18, -0.02, abs(dist));
                float trough = smoothstep(0.0, -0.14, dist) * smoothstep(-0.22, -0.04, dist);
                float rim = smoothstep(0.024, 0.002, abs(dist));

                half3 silkTone = mix(uSecondary.rgb, uAccent.rgb, half(fi * 0.24));
                col = mix(col, silkTone * half(0.82), half(fold * 0.52));
                col *= half(1.0 - trough * 0.28);
                col += uAccent.rgb * half(rim * 0.58);
            }

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    fun programFor(type: BackgroundType): ShaderProgram? = when (type) {
        BackgroundType.AURORA_SHADER -> ShaderProgram.AURORA_MESH
        BackgroundType.LIQUID_GLASS -> ShaderProgram.LIQUID_GLASS_FLOW
        BackgroundType.MESH_GRADIENT -> ShaderProgram.ORGANIC_MESH
        BackgroundType.WEATHER_LIVE -> ShaderProgram.WEATHER_LIVE
        BackgroundType.PRISM_CAUSTICS -> ShaderProgram.PRISM_CAUSTICS
        BackgroundType.CYBER_TOPO -> ShaderProgram.CYBER_TOPO
        BackgroundType.SILK_RIBBONS -> ShaderProgram.SILK_RIBBONS
        BackgroundType.OLED_PURE_BLACK,
        BackgroundType.SOLID_COLOR,
        BackgroundType.CUSTOM_IMAGE -> null
    }

    fun sourceFor(program: ShaderProgram): String = when (program) {
        ShaderProgram.AURORA_MESH -> AURORA_MESH_SRC
        ShaderProgram.LIQUID_GLASS_FLOW -> LIQUID_GLASS_FLOW_SRC
        ShaderProgram.ORGANIC_MESH -> ORGANIC_MESH_SRC
        ShaderProgram.WEATHER_LIVE -> WEATHER_LIVE_SRC
        ShaderProgram.PRISM_CAUSTICS -> PRISM_CAUSTICS_SRC
        ShaderProgram.CYBER_TOPO -> CYBER_TOPO_SRC
        ShaderProgram.SILK_RIBBONS -> SILK_RIBBONS_SRC
    }

    const val WEATHER_MODE_CLEAR_DAY = 0f

    fun weatherModeFor(snapshot: WeatherSnapshot?): Float {
        if (snapshot == null) return WEATHER_MODE_CLEAR_DAY
        return when (snapshot.condition.iconKey) {
            "sun" -> WEATHER_MODE_CLEAR_DAY
            "moon" -> 1f
            "cloud",
            "fog",
            "partly_cloudy",
            "partly_cloudy_day",
            "partly_cloudy_night",
            "moon_cloud" -> 2f
            "rain",
            "drizzle",
            "sleet" -> 3f
            "storm" -> 4f
            "snow" -> 5f
            else -> if (snapshot.isDay) WEATHER_MODE_CLEAR_DAY else 1f
        }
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
        config: BackgroundConfig,
        program: ShaderProgram? = null,
        weatherMode: Float = 0f
    ) {
        shader.setFloatUniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("iTime", timeSec * config.animationSpeed.coerceIn(0.1f, 3.0f))
        shader.setFloatUniform("iParallax", parallaxX, parallaxY)
        shader.setColorUniform("uPrimary", Color.valueOf(config.primaryColorArgb.toInt()))
        shader.setColorUniform("uSecondary", Color.valueOf(config.secondaryColorArgb.toInt()))
        shader.setColorUniform("uAccent", Color.valueOf(config.tertiaryColorArgb.toInt()))
        if (program == ShaderProgram.WEATHER_LIVE) {
            shader.setFloatUniform("uWeatherMode", weatherMode)
        }
    }
}
