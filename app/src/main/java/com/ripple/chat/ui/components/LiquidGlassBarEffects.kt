/*
 * Portions adapted from LiquidGlass for Android (https://github.com/QWEA0/Liquid-Glass-Android)
 *
 * MIT License
 *
 * Copyright (c) 2025-2026 pandadog
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.ripple.chat.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Port of QWEA0/Liquid-Glass-Android optical lens shader & spring physics for Jetpack Compose,
 * strictly scoped to the floating Navigation Pill Bar and Compose FAB.
 *
 * API 33+ runs the real LENS_AGSL RuntimeShader + RenderEffect blur pipeline over the live
 * recorded backdrop layer; API 24-32 renders a lightweight specular-rim frosted fallback.
 */
object LiquidGlassLensShader {
    private const val TAG = "LiquidGlassLensShader"

    @Volatile
    var shaderBroken: Boolean = false

    const val LENS_AGSL: String = """
        uniform shader content;
        uniform float  margin;
        uniform float2 viewSize;
        uniform float4 shape1;
        uniform float4 radii1;
        uniform float4 shape1L;
        uniform float  rimSoft;
        uniform float4 shape2;
        uniform float  radius2;
        uniform float  blendK;
        uniform float  bevel;
        uniform float  refractPx;
        uniform float  falloff;
        uniform float  refractDir;
        uniform float2 sampleLo;
        uniform float2 sampleHi;
        uniform float  dispersion;
        uniform float2 lightDir;
        uniform float  specStrength;
        uniform float  rimBandMax;
        uniform float4 tintColor;
        uniform float  adaptiveTint;
        uniform float4 glassTint;
        uniform float  dimAmount;
        uniform float  satFactor;
        uniform float  press;
        uniform float2 touchPos;
        uniform float  touchAmp;

        float sdRoundedBox4(float2 p, float2 b, float4 r) {
            float rx = (p.x > 0.0) ? ((p.y > 0.0) ? r.z : r.y) : ((p.y > 0.0) ? r.w : r.x);
            float2 q = abs(p) - b + rx;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rx;
        }

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float sminPoly(float a, float b, float k) {
            float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
            return mix(b, a, h) - k * h * (1.0 - h);
        }

        float lensSDF(float2 p) {
            float d = sdRoundedBox4(p - shape1L.xy, shape1L.zw, radii1);
            if (shape2.z > 0.5) {
                float d2 = sdRoundedBox(p - shape2.xy, shape2.zw, radius2);
                if (blendK > 0.5) {
                    d = sminPoly(d, d2, blendK);
                } else {
                    d = min(d, d2);
                }
            }
            return d;
        }

        half4 main(float2 coord) {
            float2 p = coord - float2(margin, margin);
            if (p.x < 0.0 || p.y < 0.0 || p.x > viewSize.x || p.y > viewSize.y) {
                return half4(0.0);
            }
            float d = lensSDF(p);
            float cov = clamp(0.5 - d / 1.5, 0.0, 1.0);
            if (cov <= 0.004) {
                return half4(0.0);
            }

            float2 n = float2(
                lensSDF(p + float2(1.0, 0.0)) - lensSDF(p - float2(1.0, 0.0)),
                lensSDF(p + float2(0.0, 1.0)) - lensSDF(p - float2(0.0, 1.0))
            );
            float nLen = length(n);
            if (nLen > 0.0001) {
                n = n / nLen;
            } else {
                n = float2(0.0, -1.0);
            }

            float t = clamp(-d / max(bevel, 1.0), 0.0, 1.0);
            float edge = 1.0 - t;
            float slope;
            if (falloff > 0.001) {
                float gB = pow(5.0, -falloff);
                slope = (pow(1.0 + 4.0 * t, -falloff) - gB) / (1.0 - gB);
            } else {
                slope = edge * edge;
            }

            float refr = refractPx * (1.0 + 0.6 * press);
            float2 offset = n * (refractDir * slope * refr);

            if (touchAmp > 0.001) {
                float2 tp = p - touchPos;
                float tr = length(tp);
                float sigma = max(max(shape1.z, shape1.w), 1.0);
                float bump = touchAmp * exp(-(tr * tr) / (sigma * sigma * 0.30));
                if (tr > 1.0) {
                    offset -= (tp / tr) * (bump * refr * 0.5);
                }
            }

            float2 cR = clamp(coord + offset * (1.0 - dispersion * slope), sampleLo, sampleHi);
            float2 cG = clamp(coord + offset, sampleLo, sampleHi);
            float2 cB = clamp(coord + offset * (1.0 + dispersion * slope), sampleLo, sampleHi);

            float3 col;
            if (rimSoft > 0.01 && slope > 0.001) {
                float2 sm = n * (rimSoft * slope);
                float2 cR1 = clamp(cR - sm, sampleLo, sampleHi);
                float2 cR2 = clamp(cR + sm, sampleLo, sampleHi);
                float2 cG1 = clamp(cG - sm, sampleLo, sampleHi);
                float2 cG2 = clamp(cG + sm, sampleLo, sampleHi);
                float2 cB1 = clamp(cB - sm, sampleLo, sampleHi);
                float2 cB2 = clamp(cB + sm, sampleLo, sampleHi);
                col = float3(
                    (content.eval(cR).r + content.eval(cR1).r + content.eval(cR2).r) / 3.0,
                    (content.eval(cG).g + content.eval(cG1).g + content.eval(cG2).g) / 3.0,
                    (content.eval(cB).b + content.eval(cB1).b + content.eval(cB2).b) / 3.0
                );
            } else {
                col = float3(
                    content.eval(cR).r,
                    content.eval(cG).g,
                    content.eval(cB).b
                );
            }

            float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
            if (satFactor <= 1.0) {
                col = mix(float3(lum), col, satFactor);
            } else {
                float satNow = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
                float room = 1.0 - smoothstep(0.2, 0.85, satNow);
                float hl = 1.0 - smoothstep(0.75, 0.98, lum);
                float amount = 1.0 + (satFactor - 1.0) * mix(0.3, 1.0, room * hl);
                col = clamp(mix(float3(lum), col, amount), float3(0.0), float3(1.0));
            }

            if (adaptiveTint > 0.5) {
                float lumT = dot(col, float3(0.2126, 0.7152, 0.0722));
                float e = smoothstep(0.35, 0.75, lumT);
                col = mix(col, float3(1.0 - e), 0.14 + 0.08 * e);
            }
            if (tintColor.a > 0.002) {
                col = mix(col, tintColor.rgb, tintColor.a);
            }
            col = col * (1.0 - dimAmount);

            if (glassTint.a > 0.002) {
                float lumTint = dot(col, float3(0.2126, 0.7152, 0.0722));
                float3 absorbed = col * mix(float3(1.0), glassTint.rgb, 0.85);
                float3 scattered = glassTint.rgb * (0.38 * (1.0 - lumTint));
                col = mix(col, clamp(absorbed + scattered, float3(0.0), float3(1.0)), glassTint.a);
            }

            float facing = dot(n, -lightDir);
            float lobeF = pow(max(facing, 0.0), 4.5);
            float lobeB = pow(max(-facing, 0.0), 4.5);
            float directional = lobeF + lobeB;

            float bandW = clamp(bevel * 0.3, 2.0, rimBandMax);
            float glowIn = clamp((-d - 1.0) / 2.0, 0.0, 1.0);
            float glow = glowIn * pow(clamp(1.0 - (-d - 3.0) / bandW, 0.0, 1.0), 1.5) * cov;
            float hair = clamp(1.0 - abs(d + 1.0) / 1.9, 0.0, 1.0) * cov;
            float rimBase = 0.28 + 0.68 * directional;
            float spec = (hair * rimBase + glow * (0.08 + 0.14 * lobeF))
                         * specStrength * (1.0 - 0.25 * press);
            col += float3(spec);

            col = clamp(col, float3(0.0), float3(1.0));
            return half4(half3(col * cov), half(cov));
        }
    """

    fun buildRenderEffectOrNull(
        blurRadiusPx: Float,
        marginPx: Float,
        widthPx: Float,
        heightPx: Float,
        cornerRadiiPx: FloatArray,
        sampleLo: Offset,
        sampleHi: Offset,
        bevelPx: Float,
        refractPx: Float,
        dispersion: Float,
        specStrength: Float,
        rimBandMaxPx: Float,
        tintColor: Color,
        adaptiveTint: Boolean,
        glassTint: Color,
        dimAmount: Float,
        satFactor: Float,
        press: Float,
        touchPos: Offset,
        touchAmp: Float,
        cachedShader: RuntimeShader? = null
    ): Pair<RuntimeShader?, AndroidRenderEffect?> {
        if (shaderBroken || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return cachedShader to null
        }
        return try {
            val shader = cachedShader ?: RuntimeShader(LENS_AGSL)
            val cx = widthPx * 0.5f
            val cy = heightPx * 0.5f
            val hw = widthPx * 0.5f
            val hh = heightPx * 0.5f

            shader.setFloatUniform("margin", marginPx)
            shader.setFloatUniform("viewSize", widthPx, heightPx)
            shader.setFloatUniform("shape1", cx, cy, hw, hh)
            shader.setFloatUniform("shape1L", cx, cy, hw, hh)
            shader.setFloatUniform(
                "radii1",
                cornerRadiiPx[0], cornerRadiiPx[1], cornerRadiiPx[2], cornerRadiiPx[3]
            )
            shader.setFloatUniform("rimSoft", 2.0f)
            shader.setFloatUniform("shape2", 0f, 0f, 0f, 0f)
            shader.setFloatUniform("radius2", 0f)
            shader.setFloatUniform("blendK", 0f)
            shader.setFloatUniform("bevel", bevelPx)
            shader.setFloatUniform("refractPx", refractPx)
            shader.setFloatUniform("falloff", 2.0f)
            shader.setFloatUniform("refractDir", -1f)
            shader.setFloatUniform("sampleLo", sampleLo.x, sampleLo.y)
            shader.setFloatUniform("sampleHi", sampleHi.x, sampleHi.y)
            shader.setFloatUniform("dispersion", dispersion)
            shader.setFloatUniform("lightDir", -0.7071f, -0.7071f)
            shader.setFloatUniform("specStrength", specStrength)
            shader.setFloatUniform("rimBandMax", rimBandMaxPx)
            shader.setFloatUniform(
                "tintColor",
                tintColor.red, tintColor.green, tintColor.blue, tintColor.alpha
            )
            shader.setFloatUniform("adaptiveTint", if (adaptiveTint) 1f else 0f)
            shader.setFloatUniform(
                "glassTint",
                glassTint.red, glassTint.green, glassTint.blue, glassTint.alpha
            )
            shader.setFloatUniform("dimAmount", dimAmount)
            shader.setFloatUniform("satFactor", satFactor)
            shader.setFloatUniform("press", press.coerceIn(0f, 1f))
            shader.setFloatUniform("touchPos", touchPos.x, touchPos.y)
            shader.setFloatUniform("touchAmp", touchAmp.coerceIn(0f, 1f))

            val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            val safeBlur = blurRadiusPx.coerceAtLeast(1f)
            val blurEffect = AndroidRenderEffect.createBlurEffect(
                safeBlur,
                safeBlur,
                Shader.TileMode.CLAMP
            )
            shader to AndroidRenderEffect.createChainEffect(lensEffect, blurEffect)
        } catch (t: Throwable) {
            Log.w(TAG, "AGSL lens effect compilation/binding failed, using frosted fallback", t)
            shaderBroken = true
            cachedShader to null
        }
    }
}

@Stable
class LiquidGlassBackdropState(
    val layer: GraphicsLayer
) {
    var rootPosition by mutableStateOf(Offset.Zero)
    var rootSize by mutableStateOf(IntSize.Zero)
    var scrollRevision by mutableLongStateOf(0L)

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (consumed.x != 0f || consumed.y != 0f) {
                scrollRevision++
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            scrollRevision++
            return Velocity.Zero
        }
    }

    fun bump() {
        scrollRevision++
    }
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Records the scrolling content layer underneath MainScreen so the floating Nav Bar & FAB
 * can blur and refract the live backdrop via Liquid Glass AGSL on API 33+.
 */
fun Modifier.recordLiquidGlassBackdrop(
    state: LiquidGlassBackdropState,
    enabled: Boolean
): Modifier = if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
    this
} else {
    this
        .nestedScroll(state.nestedScrollConnection)
        .onGloballyPositioned { coords ->
            state.rootPosition = coords.positionInRoot()
            state.rootSize = coords.size
        }
        .drawWithContent {
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            state.layer.record(size = IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
            drawLayer(state.layer)
        }
}

/**
 * Applies QWEA0/Liquid-Glass-Android optical lens + adaptive specular highlights to a Nav Bar or FAB.
 * Uses LENS_AGSL RuntimeShader over live recorded backdrop on API 33+ and frosted specular fallback
 * on older APIs or when no backdrop state is attached.
 */
fun Modifier.liquidGlassLensSurface(
    cornerRadiiDp: FloatArray,
    tintColor: Color,
    glassTint: Color = Color.Transparent,
    adaptiveTint: Boolean = true,
    blurRadiusDp: Float = 18f,
    refractDp: Float = 14f,
    dispersion: Float = 0.06f,
    specStrength: Float = 0.85f,
    dimAmount: Float = 0.04f,
    satFactor: Float = 1.25f,
    pressProgress: Float = 0f,
    touchPosPx: Offset = Offset.Zero,
    touchAmp: Float = 0f,
    isDark: Boolean = false
): Modifier = composed {
    val backdrop = LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current
    val lensLayer = rememberGraphicsLayer()
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !LiquidGlassLensShader.shaderBroken) {
            try {
                RuntimeShader(LiquidGlassLensShader.LENS_AGSL)
            } catch (_: Throwable) {
                LiquidGlassLensShader.shaderBroken = true
                null
            }
        } else {
            null
        }
    }
    var myPosition by remember { mutableStateOf(Offset.Zero) }
    var mySize by remember { mutableStateOf(IntSize.Zero) }

    this
        .onGloballyPositioned { coords ->
            myPosition = coords.positionInRoot()
            mySize = coords.size
        }
        .drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@drawBehind

            val radiiPx = FloatArray(4) { i ->
                val rawDp = cornerRadiiDp.getOrElse(i) { cornerRadiiDp.firstOrNull() ?: 28f }
                min(with(density) { rawDp.dp.toPx() }, min(w, h) * 0.5f)
            }
            val shortEdge = min(w, h)
            val blurPx = with(density) { blurRadiusDp.dp.toPx() }
            val refractPx = min(
                with(density) { refractDp.dp.toPx() },
                shortEdge * 0.42f
            )
            val bevelPx = min(shortEdge * 0.30f, with(density) { 26.dp.toPx() })
            val rimBandMaxPx = with(density) { 6.dp.toPx() }
            val marginPx = ceil(max(blurPx * 1.8f, refractPx * 1.6f)).coerceIn(8f, 96f)

            val canUseAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !LiquidGlassLensShader.shaderBroken &&
                backdrop != null &&
                backdrop.rootSize.width > 0 &&
                backdrop.rootSize.height > 0 &&
                mySize.width > 0

            if (canUseAgsl) {
                // Observe scroll revision so list scrolls & pager transitions trigger live re-refraction
                @Suppress("UNUSED_VARIABLE")
                val rev = backdrop.scrollRevision

                val offsetX = myPosition.x - backdrop.rootPosition.x
                val offsetY = myPosition.y - backdrop.rootPosition.y
                val recW = (w + 2f * marginPx).roundToInt().coerceAtLeast(2)
                val recH = (h + 2f * marginPx).roundToInt().coerceAtLeast(2)

                val bdW = backdrop.rootSize.width.toFloat()
                val bdH = backdrop.rootSize.height.toFloat()
                val loX = (marginPx - offsetX + 1f).coerceIn(1f, recW - 2f)
                val loY = (marginPx - offsetY + 1f).coerceIn(1f, recH - 2f)
                val hiX = (marginPx - offsetX + bdW - 1f).coerceIn(loX + 1f, recW - 1f)
                val hiY = (marginPx - offsetY + bdH - 1f).coerceIn(loY + 1f, recH - 1f)

                val (_, effect) = LiquidGlassLensShader.buildRenderEffectOrNull(
                    blurRadiusPx = blurPx,
                    marginPx = marginPx,
                    widthPx = w,
                    heightPx = h,
                    cornerRadiiPx = radiiPx,
                    sampleLo = Offset(loX, loY),
                    sampleHi = Offset(hiX, hiY),
                    bevelPx = bevelPx,
                    refractPx = refractPx,
                    dispersion = dispersion,
                    specStrength = specStrength,
                    rimBandMaxPx = rimBandMaxPx,
                    tintColor = tintColor,
                    adaptiveTint = adaptiveTint,
                    glassTint = glassTint,
                    dimAmount = dimAmount,
                    satFactor = satFactor,
                    press = pressProgress,
                    touchPos = touchPosPx.takeIf { it != Offset.Zero } ?: Offset(w * 0.5f, h * 0.5f),
                    touchAmp = touchAmp,
                    cachedShader = runtimeShader
                )

                if (effect != null) {
                    lensLayer.renderEffect = effect.asComposeRenderEffect()
                    lensLayer.record(size = IntSize(recW, recH)) {
                        translate(left = marginPx - offsetX, top = marginPx - offsetY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    translate(left = -marginPx, top = -marginPx) {
                        drawLayer(lensLayer)
                    }
                    return@drawBehind
                }
            }

            // API 24-32 & fallback frosted lens + full-perimeter glass rim highlight
            val avgR = radiiPx.average().toFloat()
            val cr = CornerRadius(avgR, avgR)
            val baseAlphaTint = tintColor.copy(
                alpha = (tintColor.alpha + if (isDark) 0.28f else 0.40f).coerceIn(0.28f, 0.78f)
            )
            val blendedFill = if (glassTint.alpha > 0.01f) {
                Color(ColorUtils.blendARGB(baseAlphaTint.toArgb(), glassTint.toArgb(), glassTint.alpha))
            } else {
                baseAlphaTint
            }
            drawRoundRect(
                color = blendedFill,
                cornerRadius = cr,
                size = Size(w, h)
            )
            // Soft diagonal inner glass sheen
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.14f else 0.30f),
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDark) 0.07f else 0.12f)
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                ),
                cornerRadius = cr,
                size = Size(w, h)
            )
            // Full-perimeter glass rim + dual-lobe top-left/bottom-right specular boost
            drawRoundRect(
                color = Color.White.copy(alpha = (0.28f * specStrength).coerceIn(0.12f, 0.38f)),
                cornerRadius = cr,
                size = Size(w, h),
                style = Stroke(width = with(density) { 1.15.dp.toPx() })
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.72f * specStrength).coerceIn(0.25f, 0.88f)),
                        Color.Transparent,
                        Color.White.copy(alpha = (0.42f * specStrength).coerceIn(0.15f, 0.58f))
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                ),
                cornerRadius = cr,
                size = Size(w, h),
                style = Stroke(width = with(density) { 1.35.dp.toPx() })
            )
        }
}
