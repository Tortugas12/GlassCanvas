package com.glasscanvas.app.ui.sheets

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.glasscanvas.app.domain.model.ThemeConfig
import kotlinx.coroutines.launch

object SheetChromeSpec {
    const val MIN_READABILITY_ALPHA = 0.90f
    const val ENTER_DURATION_MS = 260
    const val EXIT_FADE_DURATION_MS = 160
    const val ENTER_MIN_SCALE = 0.25f

    fun resolvedSheetAlpha(themeCardAlpha: Float): Float =
        themeCardAlpha.coerceIn(MIN_READABILITY_ALPHA, 0.97f)

    fun clampOrigin(fraction: Float): Float =
        if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
}

fun Activity.finishWithoutWindowTransition() {
    finish()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
    } else {
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

fun Context.showSaveFailed() {
    Toast.makeText(this, "Couldn't save. Free up some storage and try again.", Toast.LENGTH_LONG).show()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun TranslucentSheetScaffold(
    title: String,
    theme: ThemeConfig,
    onDismiss: () -> Unit,
    originXFraction: Float = 0.5f,
    originYFraction: Float = 0.5f,
    headerActionLabel: String? = null,
    onHeaderAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (view.context.findActivity() ?: context.findActivity())?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
    }

    val sheetAlpha = SheetChromeSpec.resolvedSheetAlpha(theme.cardAlpha)
    val isDark = theme.useDarkGlass
    val baseColor = Color(theme.cardTintArgb.toInt()).copy(alpha = 1f)
    val surfaceColor = if (isDark) {
        Color(
            red = (baseColor.red * 0.25f).coerceIn(0.03f, 0.14f),
            green = (baseColor.green * 0.25f).coerceIn(0.04f, 0.16f),
            blue = (baseColor.blue * 0.25f).coerceIn(0.06f, 0.20f),
            alpha = sheetAlpha
        )
    } else {
        SheetColors.LIGHT_SURFACE
    }
    val borderColor = if (isDark) Color(0x80FFFFFF) else Color(0x330F172A)
    val headerTextColor = if (isDark) Color.White else Color(0xFF0F172A)
    val closeTextColor = if (isDark) Color(0xCCFFFFFF) else Color(0xB30F172A)
    val cornerDp = theme.cornerRadiusDp.coerceIn(16f, 30f).dp
    val sheetColors = SheetColors.of(theme)
    val accentColor = sheetColors.accent
    val containerHeightDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    }
    val maxSheetHeight = (containerHeightDp * 0.82f).coerceIn(420.dp, 760.dp)

    val clampedOriginX = SheetChromeSpec.clampOrigin(originXFraction)
    val clampedOriginY = SheetChromeSpec.clampOrigin(originYFraction)

    val enterProgress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    var isDismissing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = SheetChromeSpec.ENTER_DURATION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }

    val triggerDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                exitAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = SheetChromeSpec.EXIT_FADE_DURATION_MS,
                        easing = LinearOutSlowInEasing
                    )
                )
                onDismiss()
            }
        }
    }

    BackHandler(enabled = !isDismissing) {
        triggerDismiss()
    }

    MaterialTheme(colorScheme = if (isDark) darkColorScheme() else lightColorScheme()) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Color(0x66000000).copy(
                        alpha = 0.40f * enterProgress.value * exitAlpha.value
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            val screenW = constraints.maxWidth.toFloat()
            val screenH = constraints.maxHeight.toFloat()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .graphicsLayer {
                        val p = enterProgress.value
                        val scale = SheetChromeSpec.ENTER_MIN_SCALE +
                            (1f - SheetChromeSpec.ENTER_MIN_SCALE) * p
                        translationX = (clampedOriginX - 0.5f) * screenW * (1f - p)
                        translationY = (clampedOriginY - 0.5f) * screenH * (1f - p)
                        scaleX = scale
                        scaleY = scale
                        alpha = p * exitAlpha.value
                    }
                    .background(surfaceColor, RoundedCornerShape(cornerDp))
                    .border(1.dp, borderColor, RoundedCornerShape(cornerDp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(16.dp)
            ) {
                // Wraps the buttons onto their own line when large text leaves no room beside the title.
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = title,
                        color = headerTextColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (headerActionLabel != null && onHeaderAction != null) {
                            TextButton(onClick = onHeaderAction) {
                                Text(
                                    text = headerActionLabel,
                                    color = accentColor,
                                    fontWeight = FontWeight.SemiBold,
                                    softWrap = false
                                )
                            }
                        }
                        TextButton(onClick = triggerDismiss) {
                            Text(text = "Close", color = closeTextColor, softWrap = false)
                        }
                    }
                }
                CompositionLocalProvider(LocalSheetColors provides sheetColors) {
                    content()
                }
            }
        }
    }
}
