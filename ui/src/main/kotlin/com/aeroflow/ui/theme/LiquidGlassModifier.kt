package com.aeroflow.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.GlassQuality

/**
 * Lightweight AGSL frosted specular tint shader for API 33+ when [GlassQuality.RICH] is enabled.
 * Adapted conceptually from Kyant0/AndroidLiquidGlass with zero external dependency bloat and
 * automatic alpha/gradient fallback for API 28–32 and mid-range GPUs.
 */
private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float4 tintColor;
uniform float highlightStrength;

half4 main(float2 coord) {
    half4 base = content.eval(coord);
    float2 uv = coord / max(size, float2(1.0, 1.0));
    float topRim = smoothstep(0.18, 0.0, uv.y) * highlightStrength;
    float sideRim = smoothstep(0.08, 0.0, min(uv.x, 1.0 - uv.x)) * (highlightStrength * 0.35);
    half3 mixed = mix(base.rgb, half3(tintColor.rgb), half(tintColor.a * 0.18));
    mixed += half3(topRim + sideRim);
    return half4(clamp(mixed, 0.0, 1.0), base.a);
}
"""

/**
 * Applies a crash-proof Liquid Glass surface:
 * - On **API 33+** with [GlassQuality.RICH]: uses a single lightweight AGSL specular sheen [RenderEffect]
 *   wrapped in `runCatching` so GPU driver quirks never crash.
 * - On **API 28–32** or [GlassQuality.PERFORMANCE]: uses a fast vertical translucent gradient and
 *   crisp 1dp specular top-edge highlight rim with zero shader cost.
 */
@Composable
fun Modifier.liquidGlassSurface(
    tokens: AeroThemeTokens,
    shape: Shape,
    highlighted: Boolean = false,
    strokeWidth: Dp = tokens.strokeWidthDp
): Modifier {
    val bgBrush = remember(tokens, highlighted) {
        if (highlighted && tokens.isDark) {
            Brush.verticalGradient(
                listOf(
                    tokens.primaryAccent.copy(alpha = 0.14f),
                    tokens.cardTop,
                    tokens.cardBottom
                )
            )
        } else if (highlighted && tokens.cardStyle == CardStyle.SOLAR_EDITORIAL) {
            Brush.verticalGradient(
                listOf(Color(0xFF1A1A1A), Color(0xFF101010))
            )
        } else {
            Brush.verticalGradient(listOf(tokens.cardTop, tokens.cardBottom))
        }
    }

    val borderBrush = remember(tokens, highlighted) {
        if (highlighted) {
            Brush.verticalGradient(
                listOf(
                    tokens.primaryAccent.copy(alpha = 0.88f),
                    tokens.secondaryAccent.copy(alpha = 0.55f),
                    tokens.cardBorder.copy(alpha = 0.35f)
                )
            )
        } else {
            val bottomAlpha = if (
                tokens.cardStyle == CardStyle.BAUHAUS_INK ||
                tokens.cardStyle == CardStyle.TELEMETRY_HUD
            ) 1f else 0.25f
            Brush.verticalGradient(
                listOf(
                    tokens.cardHighlightTop,
                    tokens.cardBorder,
                    tokens.cardBorder.copy(alpha = bottomAlpha)
                )
            )
        }
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        tokens.glassQuality == GlassQuality.RICH &&
        tokens.cardStyle != CardStyle.BAUHAUS_INK &&
        tokens.cardStyle != CardStyle.TELEMETRY_HUD

    val shaderEffect = remember(useAgsl, tokens.primaryAccent, tokens.isDark) {
        if (!useAgsl || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            null
        } else {
            runCatching {
                val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
                    setFloatUniform("size", 800f, 320f)
                    setFloatUniform(
                        "tintColor",
                        tokens.primaryAccent.red,
                        tokens.primaryAccent.green,
                        tokens.primaryAccent.blue,
                        if (tokens.isDark) 0.16f else 0.08f
                    )
                    setFloatUniform("highlightStrength", if (tokens.isDark) 0.08f else 0.06f)
                }
                RenderEffect.createRuntimeShaderEffect(shader, "content")
                    .asComposeRenderEffect()
            }.getOrNull()
        }
    }

    val effectMod = if (shaderEffect != null) {
        Modifier.graphicsLayer { renderEffect = shaderEffect }
    } else {
        Modifier
    }

    return this
        .clip(shape)
        .then(effectMod)
        .background(bgBrush)
        .border(strokeWidth, borderBrush, shape)
}
