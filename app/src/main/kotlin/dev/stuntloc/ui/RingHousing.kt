package dev.stuntloc.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private data class NotchSegment(
    val inner: Offset,
    val outer: Offset,
    val highlightOffset: Offset,
)

private data class LugFastener(
    val center: Offset,
    val slotStart: Offset,
    val slotEnd: Offset,
    val glintCenter: Offset,
)

/**
 * Isolated API 33+ AGSL helper so API 31/32 ART never resolves or verifies `RuntimeShader`.
 * Renders radial anisotropic brushed gunmetal/titanium lit from top-left (~315 deg) with zero frame animation.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object RingHousingShaderHelper {
    private const val ANISOTROPIC_BEZEL_AGSL = """
        uniform float2 uCenter;
        uniform float2 uRadii;
        half4 main(float2 fragCoord) {
            float2 d = fragCoord - uCenter;
            float dist = length(d);
            float angle = atan(d.y, d.x);
            // Unified top-left (~315 deg / -2.356 rad) primary key light.
            float dir = cos(angle + 2.3561945);
            float aniso = 0.5 + 0.5 * cos(2.0 * (angle + 2.3561945));
            float normR = clamp((dist - uRadii.x) / max(uRadii.y - uRadii.x, 1.0), 0.0, 1.0);
            float grain = sin(dist * 2.4) * 0.028 + sin(dist * 5.8) * 0.012;
            float base = 0.21 + 0.18 * dir + 0.08 * aniso;
            float bevel = (1.0 - normR) * 0.07 * dir - normR * 0.05;
            float v = clamp(base + bevel + grain, 0.05, 0.72);
            return half4(v * 0.96, v * 0.98, v * 1.02, 1.0);
        }
    """

    fun createBezelBrush(center: Offset, innerRadius: Float, outerRadius: Float): Brush? = runCatching {
        val shader = RuntimeShader(ANISOTROPIC_BEZEL_AGSL)
        shader.setFloatUniform("uCenter", center.x, center.y)
        shader.setFloatUniform("uRadii", innerRadius, outerRadius)
        ShaderBrush(shader)
    }.getOrNull()
}

/**
 * Static, original precision metal housing (Z3). All lighting, chamfers, and amber reflections are static
 * decorative material shading from a unified top-left (~315 deg) light source — never an operating-status signal.
 * All brushes, strokes and geometry are cached in `drawWithCache`; the housing draws into its own layer.
 */
@Composable
internal fun RingHousing(modifier: Modifier = Modifier) {
    // Own RenderNode: animating siblings in the parent layer (flag glow, ring head) re-record only themselves.
    Spacer(modifier.graphicsLayer().drawWithCache {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val rim = 1.dp.toPx()
        val outerRingR = r - 7.dp.toPx()
        val outerBevelEdgeR = r - 1.8.dp.toPx()
        val innerBevelRidgeR = r - 12.2.dp.toPx()
        val recessGrooveR = r - 13.5.dp.toPx()
        val innerTrackRidgeR = r - 14.dp.toPx()
        val innerCollarR = r - 23.dp.toPx()
        val innerLipR = r - 25.dp.toPx()
        val apertureR = (r - 26.dp.toPx()).coerceAtLeast(1f)

        val fallbackLinear = Brush.linearGradient(
            0f to Color(0xFFB3B9BE),
            0.22f to Color(0xFF54595E),
            0.44f to Color(0xFF282C30),
            0.66f to Color(0xFF6B7075),
            0.84f to Color(0xFF212427),
            1f to Color(0xFF0D0E10),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val fallbackSweep = Brush.sweepGradient(
            0.00f to Color(0x3316181A),
            0.125f to Color(0x4442474C),
            0.375f to Color(0x28101214),
            0.625f to Color(0x66D6DCE0),
            0.875f to Color(0x33202428),
            1.00f to Color(0x3316181A),
            center = c,
        )
        val agslBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RingHousingShaderHelper.createBezelBrush(
                center = c,
                innerRadius = (r - 12.5.dp.toPx()).coerceAtLeast(0f),
                outerRadius = (r - 1.5.dp.toPx()).coerceAtLeast(1f),
            )
        } else {
            null
        }

        val chamferRimBrush = Brush.linearGradient(
            0f to Color(0xB8DDE3E8),
            0.45f to Color(0x667C8288),
            1f to Color(0x88141618),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )

        val shadowCenter1 = c + Offset(2.6.dp.toPx(), 3.0.dp.toPx())
        val shadowCenter2 = c + Offset(1.5.dp.toPx(), 1.8.dp.toPx())
        val shadowRadius1 = r - 4.4.dp.toPx()
        val shadowRadius2 = r - 5.4.dp.toPx()
        val shadowStroke1 = 12.dp.toPx()
        val shadowStroke2 = 11.dp.toPx()

        val shadowDepth = 7.dp.toPx()
        val shadowStartRatio = ((apertureR - shadowDepth) / apertureR).coerceIn(0f, 0.96f)
        val shadowMidRatio = (shadowStartRatio + (1f - shadowStartRatio) * 0.62f).coerceIn(shadowStartRatio, 0.99f)
        val apertureShadowBrush = Brush.radialGradient(
            0f to Color.Transparent,
            shadowStartRatio to Color.Transparent,
            shadowMidRatio to Color(0x52050608),
            1f to Color(0xA6030405),
            center = c,
            radius = apertureR,
        )

        val notchLightShift = Offset(-0.65.dp.toPx(), -0.65.dp.toPx())
        val notches = List(12) { i ->
            val angle = Math.toRadians(i * 30.0 - 90.0)
            val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            NotchSegment(
                inner = c + dir * (r - 6.8.dp.toPx()),
                outer = c + dir * (r - 2.3.dp.toPx()),
                highlightOffset = notchLightShift,
            )
        }

        val lugR = r - 7.0.dp.toPx()
        val lugSlotHalf = 1.05.dp.toPx()
        val lugGlintOffset = Offset(-0.55.dp.toPx(), -0.55.dp.toPx())
        val lugs = List(4) { i ->
            val angle = Math.toRadians(45.0 + i * 90.0)
            val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            val tangent = Offset(-dir.y, dir.x)
            val center = c + dir * lugR
            LugFastener(
                center = center,
                slotStart = center - tangent * lugSlotHalf,
                slotEnd = center + tangent * lugSlotHalf,
                glintCenter = center + lugGlintOffset,
            )
        }

        val housingStrokeW = 13.dp.toPx()
        val metalStrokeW = 11.dp.toPx()
        val grooveStrokeW = 3.5.dp.toPx()
        val collarStrokeW = 4.dp.toPx()
        val notchGrooveW = 2.1.dp.toPx()
        val notchHighlightW = 0.85.dp.toPx()
        val lugSocketR = 2.5.dp.toPx()
        val lugChamferR = 2.0.dp.toPx()
        val lugHeadR = 1.35.dp.toPx()
        val lugSlotW = 0.75.dp.toPx()
        val lugGlintR = 0.45.dp.toPx()

        val outerHighlightR = r - 2.6.dp.toPx()
        val outerHighlightTopLeft = Offset(c.x - outerHighlightR, c.y - outerHighlightR)
        val outerHighlightSize = Size(outerHighlightR * 2f, outerHighlightR * 2f)

        val innerHighlightR = r - 12.2.dp.toPx()
        val innerHighlightTopLeft = Offset(c.x - innerHighlightR, c.y - innerHighlightR)
        val innerHighlightSize = Size(innerHighlightR * 2f, innerHighlightR * 2f)

        val amberArcR = r - 3.2.dp.toPx()
        val amberArcTopLeft = Offset(c.x - amberArcR, c.y - amberArcR)
        val amberArcSize = Size(amberArcR * 2f, amberArcR * 2f)

        // Draw styles live in the cache too, so a redraw of this node allocates nothing.
        val shadowStyle1 = Stroke(shadowStroke1)
        val shadowStyle2 = Stroke(shadowStroke2)
        val housingStyle = Stroke(housingStrokeW)
        val metalStyle = Stroke(metalStrokeW)
        val grooveStyle = Stroke(grooveStrokeW)
        val collarStyle = Stroke(collarStrokeW)
        val hairline07 = Stroke(0.7.dp.toPx())
        val hairline08 = Stroke(0.8.dp.toPx())
        val hairline09 = Stroke(0.9.dp.toPx())
        val hairline11 = Stroke(1.1.dp.toPx())
        val coldGlowStyle = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
        val innerGlintStyle = Stroke(0.8.dp.toPx(), cap = StrokeCap.Round)
        val amberGlowStyle = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round)
        val rimRoundStyle = Stroke(rim, cap = StrokeCap.Round)
        val apertureEdgeR = apertureR + 0.3.dp.toPx()

        onDrawBehind {
            if (innerLipR > 0f && apertureR > 1f) {
                // Multi-layer bottom-right contact shadow grounding the housing on Z0/Z1.
                drawCircle(Color(0x3D040507), radius = shadowRadius1, center = shadowCenter1, style = shadowStyle1)
                drawCircle(Color(0x66040507), radius = shadowRadius2, center = shadowCenter2, style = shadowStyle2)

                // Recessed dark aperture shadow hugging the map cutout rim without touching map center/labels.
                drawCircle(apertureShadowBrush, radius = apertureR, center = c)

                // Outer chamfered gunmetal/titanium bezel body.
                drawCircle(Color(0xFF0A0B0D), radius = outerRingR, style = housingStyle)
                if (agslBrush != null) {
                    drawCircle(agslBrush, radius = outerRingR, style = metalStyle)
                } else {
                    drawCircle(fallbackLinear, radius = outerRingR, style = metalStyle)
                    drawCircle(fallbackSweep, radius = outerRingR, style = metalStyle)
                }
                drawCircle(chamferRimBrush, radius = outerBevelEdgeR, style = hairline09)
                drawCircle(chamferRimBrush, radius = innerBevelRidgeR, style = hairline08)

                // Stepped mechanical grooves and inner aperture collar.
                drawCircle(Color(0xFF0E1012), radius = recessGrooveR, style = grooveStyle)
                drawCircle(Color(0xFF5A6066), radius = innerTrackRidgeR, style = hairline08)
                drawCircle(Color(0xFF101214), radius = innerCollarR, style = collarStyle)
                drawCircle(chamferRimBrush, radius = innerLipR, style = hairline11)
                drawCircle(Color(0xFF060708), radius = apertureEdgeR, style = hairline11)

                // 12 milled chamfered index notches at every 30 deg.
                for (notch in notches) {
                    drawLine(
                        color = Color(0xAAAEB5BA),
                        start = notch.inner + notch.highlightOffset,
                        end = notch.outer + notch.highlightOffset,
                        strokeWidth = notchHighlightW,
                        cap = StrokeCap.Butt,
                    )
                    drawLine(
                        color = Color(0xFF0B0C0E),
                        start = notch.inner,
                        end = notch.outer,
                        strokeWidth = notchGrooveW,
                        cap = StrokeCap.Butt,
                    )
                }

                // 4 diagonal recessed lug fasteners (45 / 135 / 225 / 315 deg).
                for (lug in lugs) {
                    drawCircle(Color(0xFF090A0C), radius = lugSocketR, center = lug.center)
                    drawCircle(Color(0xFF565B60), radius = lugChamferR, center = lug.center, style = hairline07)
                    drawCircle(Color(0xFF282B2F), radius = lugHeadR, center = lug.center)
                    drawLine(Color(0xFF0D0E10), lug.slotStart, lug.slotEnd, strokeWidth = lugSlotW, cap = StrokeCap.Round)
                    drawCircle(Color(0x88E0E6EB), radius = lugGlintR, center = lug.glintCenter)
                }

                // Unified top-left cold metallic highlight arcs (198..262 deg).
                drawArc(
                    color = Color(0x45CFE2EC),
                    startAngle = 198f,
                    sweepAngle = 64f,
                    useCenter = false,
                    topLeft = outerHighlightTopLeft,
                    size = outerHighlightSize,
                    style = coldGlowStyle,
                )
                drawArc(
                    color = Color(0xFFE4EAEE),
                    startAngle = 202f,
                    sweepAngle = 54f,
                    useCenter = false,
                    topLeft = outerHighlightTopLeft,
                    size = outerHighlightSize,
                    style = rimRoundStyle,
                )
                drawArc(
                    color = Color(0x99CBD4DA),
                    startAngle = 206f,
                    sweepAngle = 48f,
                    useCenter = false,
                    topLeft = innerHighlightTopLeft,
                    size = innerHighlightSize,
                    style = innerGlintStyle,
                )

                // Static decorative amber material reflection (38..76 deg): never represents operating status.
                drawArc(
                    color = Color(0x36D8A444),
                    startAngle = 38f,
                    sweepAngle = 38f,
                    useCenter = false,
                    topLeft = amberArcTopLeft,
                    size = amberArcSize,
                    style = amberGlowStyle,
                )
                drawArc(
                    color = Color(0xFFC99A43),
                    startAngle = 38f,
                    sweepAngle = 38f,
                    useCenter = false,
                    topLeft = amberArcTopLeft,
                    size = amberArcSize,
                    style = rimRoundStyle,
                )
            }
        }
    })
}
