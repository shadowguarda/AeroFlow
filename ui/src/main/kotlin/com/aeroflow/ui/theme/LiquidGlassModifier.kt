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
 * Lightweight AGSL Liquid Glass shader for API 33+ when [GlassQuality.RICH] is enabled.
 * Implements the two-layer Liquid Glass model (rim refraction offset + directional specular rim
 * highlight + subtle backdrop-tinted sheen) with zero external dependency bloat and clean
 * alpha/gradient fallback for API 28–32 and mid-range GPUs.
 */
private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float4 tintColor;
uniform float highlightStrength;
uniform float refractionPx;

half4 main(float2 coord) {
    float2 safeSize = max(size, float2(1.0, 1.0));
    float2 uv = coord / safeSize;

    // Normalized edge proximity for subtle lens/rim refraction near borders.
    float distX = min(uv.x, 1.0 - uv.x);
    float distY = min(uv.y, 1.0 - uv.y);
    float edgeMask = smoothstep(0.14, 0.0, min(distX, distY));

    // Gentle inward UV pull only along the rim so interior text remains razor sharp.
    float2 centerDir = uv - float2(0.5, 0.5);
    float2 refractedCoord = clamp(
        coord - centerDir * (edgeMask * refractionPx),
        float2(0.0, 0.0),
        safeSize - float2(1.0, 1.0)
    );
    half4 base = content.eval(refractedCoord);

    // Directional top-left specular rim highlight matching natural overhead light.
    float topRim = smoothstep(0.16, 0.0, uv.y) * highlightStrength;
    float sideRim = smoothstep(0.09, 0.0, distX) * (highlightStrength * 0.42);
    float bottomBounce = smoothstep(0.10, 0.0, 1.0 - uv.y) * (highlightStrength * 0.16);

    half3 mixed = mix(base.rgb, half3(tintColor.rgb), half(tintColor.a * 0.16));
    mixed += half3(topRim + sideRim + bottomBounce);
    return half4(clamp(mixed, 0.0, 1.0), base.a);
}
"""

private class CachedGlassEffectHolder {
    var lastWidth: Int = -1
    var lastHeight: Int = -1
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
}

/**
 * Applies a crash-proof Liquid Glass surface following the two-layer principle:
 * - **Functional layer** (`isFunctionalLayer = true`): floating pill nav bars, rails, and
 *   overlays receive slightly stronger rim refraction and specular rim light.
 * - **Content layer** (`isFunctionalLayer = false`): cards and settings groups stay higher
 *   contrast with subtler rim sheen so text remains effortlessly readable.
 * - On **API 33+** with [GlassQuality.RICH]: uses a single cached AGSL [RenderEffect] wrapped in
 *   `runCatching` so GPU driver quirks never crash and zero allocations occur per frame.
 * - On **API 28–32** or [GlassQuality.PERFORMANCE]: uses a fast vertical translucent gradient and
 *   crisp specular top-edge border with zero shader cost.
 */
@Composable
fun Modifier.liquidGlassSurface(
    tokens: AeroThemeTokens,
    shape: Shape,
    highlighted: Boolean = false,
    strokeWidth: Dp = tokens.strokeWidthDp,
    isFunctionalLayer: Boolean = false
): Modifier {
    val bgBrush = remember(tokens, highlighted, isFunctionalLayer) {
        if (highlighted && tokens.isDark) {
            Brush.verticalGradient(
                listOf(
                    tokens.primaryAccent.copy(alpha = if (isFunctionalLayer) 0.22f else 0.14f),
                    tokens.cardTop,
                    tokens.cardBottom
                )
            )
        } else if (highlighted && tokens.cardStyle == CardStyle.SOLAR_EDITORIAL) {
            Brush.verticalGradient(
                listOf(Color(0xFF1A1A1A), Color(0xFF101010))
            )
        } else if (isFunctionalLayer) {
            Brush.verticalGradient(
                listOf(
                    tokens.cardTop.copy(alpha = (tokens.cardTop.alpha + 0.06f).coerceAtMost(0.96f)),
                    tokens.cardBottom.copy(alpha = (tokens.cardBottom.alpha + 0.04f).coerceAtMost(0.96f))
                )
            )
        } else {
            Brush.verticalGradient(listOf(tokens.cardTop, tokens.cardBottom))
        }
    }

    val borderBrush = remember(tokens, highlighted, isFunctionalLayer) {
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
            ) 1f else if (isFunctionalLayer) 0.42f else 0.25f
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

    val effectHolder = remember(useAgsl, tokens.primaryAccent, tokens.isDark, isFunctionalLayer) {
        CachedGlassEffectHolder()
    }

    val effectMod = if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.graphicsLayer {
            val w = size.width.toInt()
            val h = size.height.toInt()
            if (w >= 4 && h >= 4 && (w != effectHolder.lastWidth || h != effectHolder.lastHeight)) {
                effectHolder.lastWidth = w
                effectHolder.lastHeight = h
                effectHolder.effect = runCatching {
                    val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
                        setFloatUniform("size", w.toFloat(), h.toFloat())
                        setFloatUniform(
                            "tintColor",
                            tokens.primaryAccent.red,
                            tokens.primaryAccent.green,
                            tokens.primaryAccent.blue,
                            if (tokens.isDark) {
                                if (isFunctionalLayer) 0.20f else 0.14f
                            } else {
                                if (isFunctionalLayer) 0.11f else 0.06f
                            }
                        )
                        setFloatUniform(
                            "highlightStrength",
                            if (tokens.isDark) {
                                if (isFunctionalLayer) 0.12f else 0.07f
                            } else {
                                if (isFunctionalLayer) 0.09f else 0.05f
                            }
                        )
                        setFloatUniform(
                            "refractionPx",
                            if (isFunctionalLayer) 4.0f else 1.8f
                        )
                    }
                    RenderEffect.createRuntimeShaderEffect(shader, "content")
                        .asComposeRenderEffect()
                }.getOrNull()
            }
            renderEffect = effectHolder.effect
        }
    } else {
        Modifier
    }

    return this
        .clip(shape)
        .then(effectMod)
        .background(bgBrush)
        .border(strokeWidth, borderBrush, shape)
}
