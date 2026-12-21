package com.gamemaster4x.forge3d.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gamemaster4x.forge3d.ui.theme.ForgeColors

enum class ForgeIconType {
    SELECT, MOVE, ROTATE, SCALE,
    EXTRUDE, INSET, BEVEL, LOOP_CUT, KNIFE, SUBDIVIDE, BRIDGE, SPIN, MERGE,
    VERTEX, EDGE, FACE,
    WIREFRAME, SOLID, SHADED, MATCAP,
    UNDO, REDO, ADD, EXPORT, TOOLS, LAYERS, CLOSE, CHECK, CHEVRON_UP,
    MIRROR, SUBSURF, BOOLEAN_OP, ARRAY, SOLIDIFY, SMOOTH, DISPLACE, EYE, TRASH, DUPLICATE,
    HOME_RESET, WRENCH, LIGHTBULB, OBJECT_PROPS
}

@Composable
fun ForgeIcon(
    type: ForgeIconType,
    tint: Color = ForgeColors.TextPrimary,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w * 0.085f
        val stroke = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (type) {
            ForgeIconType.SELECT -> {
                val p = Path().apply {
                    moveTo(w * 0.25f, h * 0.16f)
                    lineTo(w * 0.78f, h * 0.56f)
                    lineTo(w * 0.50f, h * 0.60f)
                    lineTo(w * 0.62f, h * 0.84f)
                    lineTo(w * 0.48f, h * 0.89f)
                    lineTo(w * 0.36f, h * 0.65f)
                    lineTo(w * 0.25f, h * 0.78f)
                    close()
                }
                drawPath(p, color = tint)
            }
            ForgeIconType.MOVE -> {
                // Crisp 4-way cross arrows
                drawLine(tint, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), s, StrokeCap.Round)
                // Arrowheads
                val arrows = Path().apply {
                    moveTo(w * 0.37f, h * 0.26f); lineTo(w * 0.5f, h * 0.13f); lineTo(w * 0.63f, h * 0.26f)
                    moveTo(w * 0.37f, h * 0.74f); lineTo(w * 0.5f, h * 0.87f); lineTo(w * 0.63f, h * 0.74f)
                    moveTo(w * 0.26f, h * 0.37f); lineTo(w * 0.13f, h * 0.5f); lineTo(w * 0.26f, h * 0.63f)
                    moveTo(w * 0.74f, h * 0.37f); lineTo(w * 0.87f, h * 0.5f); lineTo(w * 0.74f, h * 0.63f)
                }
                drawPath(arrows, tint, style = stroke)
            }
            ForgeIconType.ROTATE -> {
                drawArc(
                    color = tint,
                    startAngle = -55f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.18f),
                    size = Size(w * 0.64f, h * 0.64f),
                    style = stroke
                )
                val tip = Path().apply {
                    moveTo(w * 0.65f, h * 0.12f)
                    lineTo(w * 0.78f, h * 0.27f)
                    lineTo(w * 0.59f, h * 0.31f)
                }
                drawPath(tip, tint, style = stroke)
            }
            ForgeIconType.SCALE -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), CornerRadius(w * 0.1f), style = stroke)
                drawRect(tint, Offset(w * 0.26f, h * 0.50f), Size(w * 0.24f, h * 0.24f))
                drawLine(tint, Offset(w * 0.52f, h * 0.48f), Offset(w * 0.73f, h * 0.27f), s, StrokeCap.Round)
                val arrow = Path().apply {
                    moveTo(w * 0.59f, h * 0.27f); lineTo(w * 0.74f, h * 0.27f); lineTo(w * 0.74f, h * 0.42f)
                }
                drawPath(arrow, tint, style = stroke)
            }
            ForgeIconType.EXTRUDE -> {
                // Base cube + top face pulling up with arrow
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.44f), Size(w * 0.46f, h * 0.40f), CornerRadius(w * 0.06f), style = stroke)
                drawLine(tint, Offset(w * 0.44f, h * 0.52f), Offset(w * 0.80f, h * 0.18f), s, StrokeCap.Round)
                val arrow = Path().apply {
                    moveTo(w * 0.60f, h * 0.18f); lineTo(w * 0.82f, h * 0.18f); lineTo(w * 0.82f, h * 0.38f)
                }
                drawPath(arrow, tint, style = stroke)
            }
            ForgeIconType.INSET -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), CornerRadius(w * 0.06f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.32f, h * 0.32f), Size(w * 0.36f, h * 0.36f), CornerRadius(w * 0.04f), style = stroke)
            }
            ForgeIconType.BEVEL -> {
                val p = Path().apply {
                    moveTo(w * 0.18f, h * 0.34f); lineTo(w * 0.36f, h * 0.16f)
                    lineTo(w * 0.82f, h * 0.16f); lineTo(w * 0.82f, h * 0.66f)
                    lineTo(w * 0.64f, h * 0.84f); lineTo(w * 0.18f, h * 0.84f); close()
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.36f, h * 0.16f), Offset(w * 0.64f, h * 0.44f), s * 0.9f, StrokeCap.Round)
            }
            ForgeIconType.LOOP_CUT -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.64f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.50f, h * 0.12f), Offset(w * 0.50f, h * 0.88f), s * 1.1f, StrokeCap.Round)
            }
            ForgeIconType.KNIFE -> {
                drawLine(tint, Offset(w * 0.20f, h * 0.80f), Offset(w * 0.78f, h * 0.22f), s * 1.3f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.54f, h * 0.22f), Offset(w * 0.78f, h * 0.22f), s, StrokeCap.Round)
            }
            ForgeIconType.SUBDIVIDE -> {
                drawRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.84f), s * 0.8f)
                drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), s * 0.8f)
            }
            ForgeIconType.BRIDGE -> {
                drawRect(tint, Offset(w * 0.12f, h * 0.24f), Size(w * 0.22f, h * 0.52f), style = stroke)
                drawRect(tint, Offset(w * 0.66f, h * 0.24f), Size(w * 0.22f, h * 0.52f), style = stroke)
                drawLine(tint, Offset(w * 0.34f, h * 0.36f), Offset(w * 0.66f, h * 0.36f), s)
                drawLine(tint, Offset(w * 0.34f, h * 0.64f), Offset(w * 0.66f, h * 0.64f), s)
            }
            ForgeIconType.SPIN -> {
                drawArc(tint, 0f, 240f, false, Offset(w * 0.20f, h * 0.20f), Size(w * 0.60f, h * 0.60f), style = stroke)
                drawCircle(tint, w * 0.08f, Offset(w * 0.50f, h * 0.50f))
            }
            ForgeIconType.MERGE -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.40f, h * 0.50f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.84f, h * 0.50f), Offset(w * 0.60f, h * 0.50f), s, StrokeCap.Round)
                drawCircle(ForgeColors.BlenderOrange, w * 0.11f, Offset(w * 0.50f, h * 0.50f))
            }
            ForgeIconType.VERTEX -> {
                val r = w * 0.10f
                drawCircle(tint, r, Offset(w * 0.24f, h * 0.24f))
                drawCircle(tint, r, Offset(w * 0.76f, h * 0.24f))
                drawCircle(tint, r, Offset(w * 0.24f, h * 0.76f))
                drawCircle(tint, r, Offset(w * 0.76f, h * 0.76f))
            }
            ForgeIconType.EDGE -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.76f, h * 0.24f), s * 1.1f, StrokeCap.Round)
                drawCircle(tint, w * 0.09f, Offset(w * 0.24f, h * 0.76f))
                drawCircle(tint, w * 0.09f, Offset(w * 0.76f, h * 0.24f))
            }
            ForgeIconType.FACE -> {
                drawRoundRect(tint.copy(alpha = 0.35f), Offset(w * 0.20f, h * 0.20f), Size(w * 0.60f, h * 0.60f), CornerRadius(w * 0.08f))
                drawRoundRect(tint, Offset(w * 0.20f, h * 0.20f), Size(w * 0.60f, h * 0.60f), CornerRadius(w * 0.08f), style = stroke)
            }
            ForgeIconType.WIREFRAME -> {
                drawCircle(tint, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawOval(tint, Offset(w * 0.32f, h * 0.14f), Size(w * 0.36f, h * 0.72f), style = stroke)
                drawLine(tint, Offset(w * 0.14f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), s * 0.8f)
            }
            ForgeIconType.SOLID -> {
                drawCircle(tint.copy(alpha = 0.85f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
            }
            ForgeIconType.SHADED -> {
                drawCircle(tint.copy(alpha = 0.35f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
                drawArc(tint, -90f, 180f, true, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f))
                drawCircle(tint, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
            }
            ForgeIconType.MATCAP -> {
                drawCircle(tint.copy(alpha = 0.25f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
                drawCircle(tint, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.38f, h * 0.36f))
            }
            ForgeIconType.UNDO -> {
                val p = Path().apply {
                    moveTo(w * 0.35f, h * 0.24f); lineTo(w * 0.18f, h * 0.42f); lineTo(w * 0.35f, h * 0.60f)
                }
                drawPath(p, tint, style = stroke)
                drawArc(tint, -90f, 180f, false, Offset(w * 0.22f, h * 0.42f), Size(w * 0.58f, h * 0.38f), style = stroke)
            }
            ForgeIconType.REDO -> {
                val p = Path().apply {
                    moveTo(w * 0.65f, h * 0.24f); lineTo(w * 0.82f, h * 0.42f); lineTo(w * 0.65f, h * 0.60f)
                }
                drawPath(p, tint, style = stroke)
                drawArc(tint, -90f, -180f, false, Offset(w * 0.20f, h * 0.42f), Size(w * 0.58f, h * 0.38f), style = stroke)
            }
            ForgeIconType.ADD -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.20f), Offset(w * 0.5f, h * 0.80f), s * 1.1f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.20f, h * 0.5f), Offset(w * 0.80f, h * 0.5f), s * 1.1f, StrokeCap.Round)
            }
            ForgeIconType.EXPORT -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.64f), s, StrokeCap.Round)
                val up = Path().apply {
                    moveTo(w * 0.32f, h * 0.34f); lineTo(w * 0.5f, h * 0.16f); lineTo(w * 0.68f, h * 0.34f)
                }
                drawPath(up, tint, style = stroke)
                val tray = Path().apply {
                    moveTo(w * 0.20f, h * 0.62f); lineTo(w * 0.20f, h * 0.82f)
                    lineTo(w * 0.80f, h * 0.82f); lineTo(w * 0.80f, h * 0.62f)
                }
                drawPath(tray, tint, style = stroke)
            }
            ForgeIconType.TOOLS -> {
                val sz = w * 0.24f
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(sz, sz), CornerRadius(w * 0.05f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.56f, h * 0.18f), Size(sz, sz), CornerRadius(w * 0.05f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.56f), Size(sz, sz), CornerRadius(w * 0.05f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.56f, h * 0.56f), Size(sz, sz), CornerRadius(w * 0.05f), style = stroke)
            }
            ForgeIconType.LAYERS -> {
                val p1 = Path().apply {
                    moveTo(w * 0.5f, h * 0.16f); lineTo(w * 0.84f, h * 0.36f)
                    lineTo(w * 0.5f, h * 0.56f); lineTo(w * 0.16f, h * 0.36f); close()
                }
                drawPath(p1, tint, style = stroke)
                val p2 = Path().apply {
                    moveTo(w * 0.18f, h * 0.56f); lineTo(w * 0.5f, h * 0.74f); lineTo(w * 0.82f, h * 0.56f)
                    moveTo(w * 0.18f, h * 0.72f); lineTo(w * 0.5f, h * 0.88f); lineTo(w * 0.82f, h * 0.72f)
                }
                drawPath(p2, tint, style = stroke)
            }
            ForgeIconType.CLOSE -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), s, StrokeCap.Round)
            }
            ForgeIconType.CHECK -> {
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.52f); lineTo(w * 0.42f, h * 0.74f); lineTo(w * 0.82f, h * 0.28f)
                }
                drawPath(p, tint, style = stroke)
            }
            ForgeIconType.CHEVRON_UP -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.62f); lineTo(w * 0.50f, h * 0.36f); lineTo(w * 0.76f, h * 0.62f)
                }
                drawPath(p, tint, style = stroke)
            }
            ForgeIconType.MIRROR -> {
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), s, StrokeCap.Round)
                drawRect(tint, Offset(w * 0.16f, h * 0.28f), Size(w * 0.22f, h * 0.44f), style = stroke)
                drawRect(tint, Offset(w * 0.62f, h * 0.28f), Size(w * 0.22f, h * 0.44f), style = stroke)
            }
            ForgeIconType.SUBSURF -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), CornerRadius(w * 0.24f), style = stroke)
            }
            ForgeIconType.BOOLEAN_OP -> {
                drawCircle(tint, w * 0.24f, Offset(w * 0.38f, h * 0.42f), style = stroke)
                drawRect(tint, Offset(w * 0.44f, h * 0.42f), Size(w * 0.38f, h * 0.38f), style = stroke)
            }
            ForgeIconType.ARRAY -> {
                drawRect(tint, Offset(w * 0.14f, h * 0.20f), Size(w * 0.34f, h * 0.34f), style = stroke)
                drawRect(tint, Offset(w * 0.33f, h * 0.33f), Size(w * 0.34f, h * 0.34f), style = stroke)
                drawRect(tint, Offset(w * 0.52f, h * 0.46f), Size(w * 0.34f, h * 0.34f), style = stroke)
            }
            ForgeIconType.SOLIDIFY -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.26f), Size(w * 0.64f, h * 0.48f), CornerRadius(w * 0.08f), style = Stroke(s * 1.8f))
            }
            ForgeIconType.SMOOTH -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.66f)
                    cubicTo(w * 0.34f, h * 0.20f, w * 0.66f, h * 0.80f, w * 0.86f, h * 0.34f)
                }
                drawPath(p, tint, style = stroke)
            }
            ForgeIconType.DISPLACE -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.56f)
                    lineTo(w * 0.36f, h * 0.30f)
                    lineTo(w * 0.58f, h * 0.68f)
                    lineTo(w * 0.86f, h * 0.36f)
                }
                drawPath(p, tint, style = stroke)
            }
            ForgeIconType.EYE -> {
                drawOval(tint, Offset(w * 0.14f, h * 0.28f), Size(w * 0.72f, h * 0.44f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.5f, h * 0.5f))
            }
            ForgeIconType.TRASH -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.26f), Offset(w * 0.78f, h * 0.26f), s, StrokeCap.Round)
                drawRoundRect(tint, Offset(w * 0.28f, h * 0.26f), Size(w * 0.44f, h * 0.56f), CornerRadius(w * 0.06f), style = stroke)
            }
            ForgeIconType.DUPLICATE -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.44f, h * 0.44f), CornerRadius(w * 0.06f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.38f, h * 0.38f), Size(w * 0.44f, h * 0.44f), CornerRadius(w * 0.06f), style = stroke)
            }

            ForgeIconType.HOME_RESET -> {
                val roof = Path().apply {
                    moveTo(w * 0.16f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.18f)
                    lineTo(w * 0.84f, h * 0.48f)
                }
                drawPath(roof, tint, style = stroke)
                val body = Path().apply {
                    moveTo(w * 0.28f, h * 0.46f)
                    lineTo(w * 0.28f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.46f)
                }
                drawPath(body, tint, style = stroke)
            }
            ForgeIconType.WRENCH -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.62f, h * 0.38f), s * 1.35f, StrokeCap.Round)
                drawArc(tint, 40f, 260f, false, Offset(w * 0.48f, h * 0.14f), Size(w * 0.38f, h * 0.38f), style = stroke)
            }
            ForgeIconType.LIGHTBULB -> {
                drawCircle(tint, w * 0.26f, Offset(w * 0.50f, h * 0.40f), style = stroke)
                drawLine(tint, Offset(w * 0.38f, h * 0.74f), Offset(w * 0.62f, h * 0.74f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.42f, h * 0.86f), Offset(w * 0.58f, h * 0.86f), s, StrokeCap.Round)
            }
            ForgeIconType.OBJECT_PROPS -> {
                drawRoundRect(tint, Offset(w * 0.24f, h * 0.24f), Size(w * 0.52f, h * 0.52f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.08f), Offset(w * 0.50f, h * 0.24f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.76f, h * 0.50f), Offset(w * 0.92f, h * 0.50f), s, StrokeCap.Round)
            }
        }
    }
}
