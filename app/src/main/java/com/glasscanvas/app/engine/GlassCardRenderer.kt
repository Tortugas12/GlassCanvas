package com.glasscanvas.app.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.glasscanvas.app.domain.model.CardStyle
import com.glasscanvas.app.domain.model.ModuleStyleOverride
import com.glasscanvas.app.domain.model.ThemeConfig
import kotlin.math.roundToInt

class GlassCardRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val clipPath = Path()
    private val rectF = RectF()
    private val glowRectF = RectF()
    private val blurNodes = HashMap<String, RenderNode>()
    private val cachedBlurRadiiPx = HashMap<String, Float>()

    fun pruneNodes(activeIds: Set<String>) {
        val iterator = blurNodes.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in activeIds) {
                entry.value.discardDisplayList()
                cachedBlurRadiiPx.remove(entry.key)
                iterator.remove()
            }
        }
    }

    fun drawCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        density: Float,
        theme: ThemeConfig,
        override: ModuleStyleOverride,
        backdropNode: RenderNode? = null,
        moduleId: String = "",
        skipBlur: Boolean = false
    ) {
        val style = override.customCardStyle ?: theme.cardStyle
        if (style == CardStyle.FRAMELESS) return

        val cornerPx = (override.customCornerRadiusDp ?: theme.cornerRadiusDp) * density
        val alpha = (override.customAlpha ?: theme.cardAlpha).coerceIn(0f, 1f)
        val tintArgb = (override.customTintArgb ?: theme.cardTintArgb).toInt()
        val glowEnabled = override.customGlowEnabled ?: theme.glowEnabled
        val accentArgb = (override.customAccentArgb ?: theme.accentArgb).toInt()
        val borderBaseColor = if (theme.useDarkGlass) Color.WHITE else Color.rgb(15, 23, 42)
        rectF.set(left, top, right, bottom)

        if (glowEnabled) {
            drawAccentRimGlowOuter(canvas, rectF, cornerPx, density, accentArgb)
        }

        when (style) {
            CardStyle.FROSTED_GLASS -> {
                if (!skipBlur) {
                    drawBackdropBlur(canvas, rectF, cornerPx, theme.blurRadiusDp * density, backdropNode, moduleId)
                }
                fillPaint.color = applyAlpha(tintArgb, alpha.coerceAtLeast(0.18f))
                canvas.drawRoundRect(rectF, cornerPx, cornerPx, fillPaint)
                if (override.showBorder) {
                    drawSpecularBorder(canvas, rectF, cornerPx, density, theme.borderAlpha, isOneUi = false, borderColor = borderBaseColor)
                }
            }
            CardStyle.ONE_UI_GLASS -> {
                if (!skipBlur) {
                    drawBackdropBlur(canvas, rectF, cornerPx, theme.blurRadiusDp * density, backdropNode, moduleId)
                }
                val hollowAlpha = (alpha * 0.55f).coerceIn(0.06f, 0.35f)
                fillPaint.color = applyAlpha(tintArgb, hollowAlpha)
                canvas.drawRoundRect(rectF, cornerPx, cornerPx, fillPaint)
                if (override.showBorder) {
                    drawSpecularBorder(canvas, rectF, cornerPx, density, theme.borderAlpha.coerceAtLeast(0.26f), isOneUi = true, borderColor = borderBaseColor)
                }
            }
            CardStyle.SOLID_CARD -> {
                fillPaint.color = applyAlpha(tintArgb, alpha.coerceAtLeast(0.82f))
                canvas.drawRoundRect(rectF, cornerPx, cornerPx, fillPaint)
                if (override.showBorder) {
                    borderPaint.strokeWidth = 1f * density
                    borderPaint.shader = null
                    borderPaint.color = applyAlpha(borderBaseColor, theme.borderAlpha * 0.65f)
                    canvas.drawRoundRect(rectF, cornerPx, cornerPx, borderPaint)
                }
            }
            CardStyle.FRAMELESS -> Unit
        }

        if (glowEnabled) {
            drawAccentRimGlowInner(canvas, rectF, cornerPx, density, accentArgb)
        }
    }

    private fun drawAccentRimGlowOuter(
        canvas: Canvas,
        bounds: RectF,
        cornerPx: Float,
        density: Float,
        accentArgb: Int
    ) {
        // 3-pass concentric alpha halo (3dp, 2dp, 1dp) — hardware-accelerated with no BlurMaskFilter
        val passes = arrayOf(
            3f to 0.09f,
            2f to 0.17f,
            1f to 0.28f
        )
        for ((spreadDp, alphaFraction) in passes) {
            val spreadPx = spreadDp * density
            glowRectF.set(
                bounds.left - spreadPx,
                bounds.top - spreadPx,
                bounds.right + spreadPx,
                bounds.bottom + spreadPx
            )
            glowPaint.strokeWidth = (spreadDp * 1.4f) * density
            glowPaint.color = applyAlpha(accentArgb, alphaFraction)
            canvas.drawRoundRect(glowRectF, cornerPx + spreadPx, cornerPx + spreadPx, glowPaint)
        }
    }

    private fun drawAccentRimGlowInner(
        canvas: Canvas,
        bounds: RectF,
        cornerPx: Float,
        density: Float,
        accentArgb: Int
    ) {
        val inset = 0.6f * density
        glowRectF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
        glowPaint.strokeWidth = 1.25f * density
        glowPaint.color = applyAlpha(accentArgb, 0.72f)
        val innerCorner = (cornerPx - inset).coerceAtLeast(0f)
        canvas.drawRoundRect(glowRectF, innerCorner, innerCorner, glowPaint)
    }

    private fun drawBackdropBlur(
        canvas: Canvas,
        bounds: RectF,
        cornerPx: Float,
        blurRadiusPx: Float,
        backdropNode: RenderNode?,
        moduleId: String
    ) {
        if (canvas.isHardwareAccelerated && backdropNode != null && blurRadiusPx > 0.5f) {
            val safeBlur = blurRadiusPx.coerceIn(1f, 80f)
            val width = bounds.width().roundToInt().coerceAtLeast(1)
            val height = bounds.height().roundToInt().coerceAtLeast(1)
            val blurNode = blurNodes.getOrPut(moduleId) { RenderNode("GlassCardBlur_$moduleId") }
            if (cachedBlurRadiiPx[moduleId] != safeBlur) {
                blurNode.setRenderEffect(
                    RenderEffect.createBlurEffect(safeBlur, safeBlur, Shader.TileMode.CLAMP)
                )
                cachedBlurRadiiPx[moduleId] = safeBlur
            }
            blurNode.setPosition(0, 0, width, height)
            val rec = blurNode.beginRecording(width, height)
            rec.translate(-bounds.left, -bounds.top)
            rec.drawRenderNode(backdropNode)
            blurNode.endRecording()

            canvas.withSave {
                clipPath.reset()
                clipPath.addRoundRect(bounds, cornerPx, cornerPx, Path.Direction.CW)
                clipPath(clipPath)
                translate(bounds.left, bounds.top)
                drawRenderNode(blurNode)
            }
        } else {
            // Software canvas fallback (headless tests / non-hardware surfaces)
            fillPaint.color = Color.argb(46, 235, 244, 255)
            canvas.drawRoundRect(bounds, cornerPx, cornerPx, fillPaint)
        }
    }

    private fun drawSpecularBorder(
        canvas: Canvas,
        bounds: RectF,
        cornerPx: Float,
        density: Float,
        borderAlpha: Float,
        isOneUi: Boolean,
        borderColor: Int
    ) {
        val topAlpha = (if (isOneUi) borderAlpha * 1.45f else borderAlpha).coerceIn(0.12f, 0.78f)
        val bottomAlpha = (borderAlpha * 0.30f).coerceIn(0.05f, 0.28f)
        specularPaint.strokeWidth = 1f * density
        specularPaint.shader = LinearGradient(
            bounds.left,
            bounds.top,
            bounds.left,
            bounds.bottom,
            intArrayOf(
                applyAlpha(borderColor, topAlpha),
                applyAlpha(borderColor, bottomAlpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(bounds, cornerPx, cornerPx, specularPaint)
    }

    private fun applyAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(argb), Color.green(argb), Color.blue(argb))
    }
}
