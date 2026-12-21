package com.gamemaster4x.forge3d.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class P3(val x: Float, val y: Float, val z: Float)
private data class Tri3D(val a: P3, val b: P3, val c: P3, val baseColor: Color)

private operator fun P3.minus(o: P3) = P3(x - o.x, y - o.y, z - o.z)
private fun cross3(a: P3, b: P3) = P3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
private fun dot3(a: P3, b: P3) = a.x * b.x + a.y * b.y + a.z * b.z
private fun norm3(a: P3): P3 {
    val l = sqrt(a.x * a.x + a.y * a.y + a.z * a.z)
    return if (l > 1e-5f) P3(a.x / l, a.y / l, a.z / l) else P3(0f, 0f, 1f)
}

private fun addBox3D(out: MutableList<Tri3D>, cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, col: Color) {
    val x0 = cx - hx; val x1 = cx + hx
    val y0 = cy - hy; val y1 = cy + hy
    val z0 = cz - hz; val z1 = cz + hz
    fun q(a: P3, b: P3, c: P3, d: P3) {
        out.add(Tri3D(a, b, c, col)); out.add(Tri3D(a, c, d, col))
    }
    q(P3(x0, y0, z1), P3(x1, y0, z1), P3(x1, y1, z1), P3(x0, y1, z1)) // +Z
    q(P3(x0, y1, z0), P3(x1, y1, z0), P3(x1, y0, z0), P3(x0, y0, z0)) // -Z
    q(P3(x0, y0, z0), P3(x1, y0, z0), P3(x1, y0, z1), P3(x0, y0, z1)) // -Y
    q(P3(x1, y1, z0), P3(x0, y1, z0), P3(x0, y1, z1), P3(x1, y1, z1)) // +Y
    q(P3(x1, y0, z0), P3(x1, y1, z0), P3(x1, y1, z1), P3(x1, y0, z1)) // +X
    q(P3(x0, y1, z0), P3(x0, y0, z0), P3(x0, y0, z1), P3(x0, y1, z1)) // -X
}

private fun addCyl3D(
    out: MutableList<Tri3D>,
    cx: Float, cy: Float, cz: Float,
    rBot: Float, rTop: Float, h: Float,
    segs: Int, col: Color, axis: Int = 2
) {
    val hh = h * 0.5f
    fun pt(a: Float, r: Float, t: Float): P3 {
        val ca = cos(a) * r; val sa = sin(a) * r
        return when (axis) {
            0 -> P3(cx + t, cy + ca, cz + sa)
            1 -> P3(cx + sa, cy + t, cz + ca)
            else -> P3(cx + ca, cy + sa, cz + t)
        }
    }
    val topC = when (axis) { 0 -> P3(cx + hh, cy, cz); 1 -> P3(cx, cy + hh, cz); else -> P3(cx, cy, cz + hh) }
    val botC = when (axis) { 0 -> P3(cx - hh, cy, cz); 1 -> P3(cx, cy - hh, cz); else -> P3(cx, cy, cz - hh) }
    for (i in 0 until segs) {
        val a0 = (2.0 * PI * i / segs).toFloat()
        val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
        val b0 = pt(a0, rBot, -hh); val b1 = pt(a1, rBot, -hh)
        val t0 = pt(a0, rTop, hh); val t1 = pt(a1, rTop, hh)
        if (rTop > 1e-3f) {
            out.add(Tri3D(b0, b1, t1, col)); out.add(Tri3D(b0, t1, t0, col))
            out.add(Tri3D(topC, t0, t1, col))
        } else {
            out.add(Tri3D(b0, b1, topC, col))
        }
        if (rBot > 1e-3f) out.add(Tri3D(botC, b1, b0, col))
    }
}

private fun addSlabFan3D(out: MutableList<Tri3D>, ring: List<Pair<Float, Float>>, halfT: Float, col: Color) {
    val n = ring.size
    val topC = P3(0f, 0f, halfT)
    val botC = P3(0f, 0f, -halfT)
    for (i in 0 until n) {
        val j = (i + 1) % n
        val (x0, y0) = ring[i]; val (x1, y1) = ring[j]
        val t0 = P3(x0, y0, halfT); val t1 = P3(x1, y1, halfT)
        val b0 = P3(x0, y0, -halfT); val b1 = P3(x1, y1, -halfT)
        out.add(Tri3D(topC, t0, t1, col))
        out.add(Tri3D(botC, b1, b0, col))
        out.add(Tri3D(b0, b1, t1, col)); out.add(Tri3D(b0, t1, t0, col))
    }
}

private fun buildPreviewMesh(typeId: Int): List<Tri3D> {
    val tris = mutableListOf<Tri3D>()
    val clay = Color(0xFFBAC4D2)
    val accent = Color(0xFFE8862B)
    val green = Color(0xFF4AA866)
    val red = Color(0xFFD9534F)
    val wood = Color(0xFFA6784B)
    val dark = Color(0xFF4B5563)
    val cyan = Color(0xFF38BDF8)

    when (typeId) {
        0 -> addBox3D(tris, 0f, 0f, 0f, 0.58f, 0.58f, 0.58f, clay)
        1 -> { // Sphere
            val stacks = 8; val slices = 12; val r = 0.68f
            fun p(ph: Float, th: Float) = P3(r * sin(ph) * cos(th), r * sin(ph) * sin(th), r * cos(ph))
            for (i in 0 until stacks) {
                val p0 = (PI * i / stacks).toFloat(); val p1 = (PI * (i + 1) / stacks).toFloat()
                for (j in 0 until slices) {
                    val t0 = (2 * PI * j / slices).toFloat(); val t1 = (2 * PI * (j + 1) / slices).toFloat()
                    val a = p(p0, t0); val b = p(p1, t0); val c = p(p1, t1); val d = p(p0, t1)
                    if (i == 0) tris.add(Tri3D(a, b, c, clay))
                    else if (i == stacks - 1) tris.add(Tri3D(a, b, d, clay))
                    else { tris.add(Tri3D(a, b, c, clay)); tris.add(Tri3D(a, c, d, clay)) }
                }
            }
        }
        2 -> addCyl3D(tris, 0f, 0f, 0f, 0.54f, 0.54f, 1.1f, 14, clay)
        3 -> addCyl3D(tris, 0f, 0f, 0f, 0.62f, 0f, 1.2f, 14, clay)
        4 -> addBox3D(tris, 0f, 0f, 0f, 0.78f, 0.78f, 0.06f, clay)
        5 -> { // Torus
            val maj = 14; val minS = 8; val R = 0.52f; val r = 0.21f
            fun p(u: Float, v: Float) = P3((R + r * cos(v)) * cos(u), (R + r * cos(v)) * sin(u), r * sin(v))
            for (i in 0 until maj) {
                val u0 = (2 * PI * i / maj).toFloat(); val u1 = (2 * PI * (i + 1) / maj).toFloat()
                for (j in 0 until minS) {
                    val v0 = (2 * PI * j / minS).toFloat(); val v1 = (2 * PI * (j + 1) / minS).toFloat()
                    val a = p(u0, v0); val b = p(u1, v0); val c = p(u1, v1); val d = p(u0, v1)
                    tris.add(Tri3D(a, b, c, clay)); tris.add(Tri3D(a, c, d, clay))
                }
            }
        }
        6 -> { // Pyramid
            val h = 0.60f; val apex = P3(0f, 0f, h)
            val p0 = P3(-h, -h, -h); val p1 = P3(h, -h, -h); val p2 = P3(h, h, -h); val p3 = P3(-h, h, -h)
            tris.add(Tri3D(p0, p1, apex, clay)); tris.add(Tri3D(p1, p2, apex, clay))
            tris.add(Tri3D(p2, p3, apex, clay)); tris.add(Tri3D(p3, p0, apex, clay))
        }
        7 -> { // Capsule
            addCyl3D(tris, 0f, 0f, 0f, 0.42f, 0.42f, 0.68f, 12, clay)
            addCyl3D(tris, 0f, 0f, 0.44f, 0.42f, 0.22f, 0.24f, 12, clay)
            addCyl3D(tris, 0f, 0f, -0.44f, 0.22f, 0.42f, 0.24f, 12, clay)
        }
        8 -> { // Circle 2D
            val ring = (0 until 16).map { i -> val a = (2 * PI * i / 16).toFloat(); Pair(0.75f * cos(a), 0.75f * sin(a)) }
            addSlabFan3D(tris, ring, 0.08f, accent)
        }
        9 -> { // Triangle 2D
            val r = 0.85f
            addSlabFan3D(tris, listOf(0f to r, -r * 0.866f to -r * 0.5f, r * 0.866f to -r * 0.5f), 0.08f, accent)
        }
        10 -> { // Ring 2D
            val segs = 14; val rIn = 0.44f; val rOut = 0.78f; val ht = 0.08f
            for (i in 0 until segs) {
                val a0 = (2 * PI * i / segs).toFloat(); val a1 = (2 * PI * (i + 1) / segs).toFloat()
                val o0 = P3(rOut * cos(a0), rOut * sin(a0), ht); val o1 = P3(rOut * cos(a1), rOut * sin(a1), ht)
                val i0 = P3(rIn * cos(a0), rIn * sin(a0), ht); val i1 = P3(rIn * cos(a1), rIn * sin(a1), ht)
                tris.add(Tri3D(o0, o1, i1, accent)); tris.add(Tri3D(o0, i1, i0, accent))
                val bo0 = P3(o0.x, o0.y, -ht); val bo1 = P3(o1.x, o1.y, -ht)
                tris.add(Tri3D(bo0, bo1, o1, accent)); tris.add(Tri3D(bo0, o1, o0, accent))
            }
        }
        11 -> { // Star 2D
            val ring = (0 until 10).map { i ->
                val a = (2 * PI * i / 10 + PI * 0.5).toFloat()
                val r = if (i % 2 == 0) 0.85f else 0.38f
                Pair(r * cos(a), r * sin(a))
            }
            addSlabFan3D(tris, ring, 0.08f, accent)
        }
        12 -> { // Arch 2D
            addBox3D(tris, -0.52f, -0.25f, 0f, 0.14f, 0.30f, 0.08f, accent)
            addBox3D(tris, 0.52f, -0.25f, 0f, 0.14f, 0.30f, 0.08f, accent)
            val segs = 8; val rIn = 0.38f; val rOut = 0.66f; val ht = 0.08f
            for (i in 0 until segs) {
                val a0 = (PI * i / segs).toFloat(); val a1 = (PI * (i + 1) / segs).toFloat()
                val o0 = P3(rOut * cos(a0), rOut * sin(a0), ht); val o1 = P3(rOut * cos(a1), rOut * sin(a1), ht)
                val i0 = P3(rIn * cos(a0), rIn * sin(a0), ht); val i1 = P3(rIn * cos(a1), rIn * sin(a1), ht)
                tris.add(Tri3D(o0, o1, i1, accent)); tris.add(Tri3D(o0, i1, i0, accent))
            }
        }
        13 -> { // Hexagon 2D
            val ring = (0 until 6).map { i -> val a = (2 * PI * i / 6).toFloat(); Pair(0.78f * cos(a), 0.78f * sin(a)) }
            addSlabFan3D(tris, ring, 0.08f, accent)
        }
        14 -> { // Phase 1.10: Sleek Aerodynamic Sports Car
            addBox3D(tris, 0f, 0f, -0.14f, 0.44f, 0.80f, 0.13f, red)
            addBox3D(tris, 0f, 0.52f, -0.06f, 0.38f, 0.24f, 0.08f, red) // front hood
            addBox3D(tris, 0f, -0.08f, 0.10f, 0.34f, 0.36f, 0.13f, cyan) // sleek canopy
            addBox3D(tris, 0f, -0.70f, 0.08f, 0.42f, 0.07f, 0.04f, dark) // rear spoiler
            addCyl3D(tris, -0.44f, 0.44f, -0.22f, 0.19f, 0.19f, 0.13f, 10, dark, 0)
            addCyl3D(tris, 0.44f, 0.44f, -0.22f, 0.19f, 0.19f, 0.13f, 10, dark, 0)
            addCyl3D(tris, -0.44f, -0.44f, -0.22f, 0.19f, 0.19f, 0.13f, 10, dark, 0)
            addCyl3D(tris, 0.44f, -0.44f, -0.22f, 0.19f, 0.19f, 0.13f, 10, dark, 0)
        }
        15 -> { // Pine Tree
            addCyl3D(tris, 0f, 0f, -0.52f, 0.13f, 0.11f, 0.44f, 8, wood)
            addCyl3D(tris, 0f, 0f, -0.12f, 0.58f, 0.08f, 0.50f, 8, green)
            addCyl3D(tris, 0f, 0f, 0.24f, 0.44f, 0.05f, 0.46f, 8, green)
            addCyl3D(tris, 0f, 0f, 0.56f, 0.30f, 0f, 0.42f, 8, green)
        }
        16 -> { // Phase 1.10: Modern Suburban House with porch & chimney
            addBox3D(tris, 0f, 0f, -0.22f, 0.54f, 0.46f, 0.34f, clay)
            addBox3D(tris, 0f, -0.48f, -0.34f, 0.15f, 0.06f, 0.20f, wood) // front door
            addBox3D(tris, -0.30f, -0.47f, -0.16f, 0.10f, 0.04f, 0.10f, cyan) // window
            addBox3D(tris, 0.30f, -0.47f, -0.16f, 0.10f, 0.04f, 0.10f, cyan) // window
            addBox3D(tris, 0.30f, 0.16f, 0.48f, 0.08f, 0.08f, 0.22f, dark) // chimney
            val rx = 0.64f; val ry = 0.56f; val z0 = 0.12f; val zp = 0.62f
            tris.add(Tri3D(P3(-rx, -ry, z0), P3(rx, -ry, z0), P3(rx, 0f, zp), accent))
            tris.add(Tri3D(P3(-rx, -ry, z0), P3(rx, 0f, zp), P3(-rx, 0f, zp), accent))
            tris.add(Tri3D(P3(rx, ry, z0), P3(-rx, ry, z0), P3(-rx, 0f, zp), accent))
            tris.add(Tri3D(P3(rx, ry, z0), P3(-rx, 0f, zp), P3(rx, 0f, zp), accent))
            tris.add(Tri3D(P3(rx, -ry, z0), P3(rx, ry, z0), P3(rx, 0f, zp), clay))
        }
        17 -> { // Rocket
            addCyl3D(tris, 0f, 0f, -0.58f, 0.22f, 0.15f, 0.24f, 10, dark)
            addCyl3D(tris, 0f, 0f, -0.05f, 0.26f, 0.24f, 0.84f, 12, clay)
            addCyl3D(tris, 0f, 0f, 0.58f, 0.24f, 0f, 0.46f, 12, red)
            addBox3D(tris, 0.36f, 0f, -0.35f, 0.16f, 0.04f, 0.22f, red)
            addBox3D(tris, -0.36f, 0f, -0.35f, 0.16f, 0.04f, 0.22f, red)
        }
        18 -> { // Chair
            addBox3D(tris, 0f, 0f, -0.05f, 0.42f, 0.42f, 0.06f, wood)
            addBox3D(tris, -0.34f, -0.34f, -0.34f, 0.05f, 0.05f, 0.26f, wood)
            addBox3D(tris, 0.34f, -0.34f, -0.34f, 0.05f, 0.05f, 0.26f, wood)
            addBox3D(tris, -0.34f, 0.34f, -0.34f, 0.05f, 0.05f, 0.26f, wood)
            addBox3D(tris, 0.34f, 0.34f, -0.34f, 0.05f, 0.05f, 0.26f, wood)
            addBox3D(tris, 0f, 0.36f, 0.36f, 0.42f, 0.05f, 0.36f, wood)
        }
        19 -> { // Phase 1.10: Articulated Humanoid Robot (Helmet + Visor + Joints + Hands)
            addBox3D(tris, 0f, 0f, 0.64f, 0.16f, 0.15f, 0.15f, clay)   // helmet
            addBox3D(tris, 0f, -0.14f, 0.65f, 0.13f, 0.03f, 0.05f, cyan) // glowing visor
            addBox3D(tris, 0f, 0f, 0.24f, 0.25f, 0.14f, 0.20f, accent) // armored chest
            addBox3D(tris, 0f, 0f, -0.02f, 0.16f, 0.11f, 0.10f, dark)  // waist core
            addBox3D(tris, -0.34f, 0f, 0.36f, 0.09f, 0.09f, 0.09f, dark) // L shoulder
            addBox3D(tris, 0.34f, 0f, 0.36f, 0.09f, 0.09f, 0.09f, dark)  // R shoulder
            addBox3D(tris, -0.36f, 0f, 0.08f, 0.07f, 0.07f, 0.22f, clay) // L arm
            addBox3D(tris, 0.36f, 0f, 0.08f, 0.07f, 0.07f, 0.22f, clay)  // R arm
            addBox3D(tris, -0.13f, 0f, -0.40f, 0.09f, 0.09f, 0.30f, dark) // L leg
            addBox3D(tris, 0.13f, 0f, -0.40f, 0.09f, 0.09f, 0.30f, dark)  // R leg
        }
        else -> addBox3D(tris, 0f, 0f, 0f, 0.55f, 0.55f, 0.55f, clay)
    }
    return tris
}

/**
 * Real 3D shaded preview thumbnail rendered directly on Canvas for every Forge3D asset (0..21).
 */
@Composable
fun AssetPreview3D(
    typeId: Int,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.52f
        val scale = minOf(w, h) * 0.42f

        if (typeId == 20) {
            drawBlenderCameraPreview(w, h)
            return@Canvas
        }
        if (typeId == 21) {
            drawBlenderLightPreview(w, h)
            return@Canvas
        }

        val yaw = -0.75f
        val pitch = 0.48f
        val cyw = cos(yaw); val syw = sin(yaw)
        val cpi = cos(pitch); val spi = sin(pitch)

        fun rot(p: P3): P3 {
            val rx = p.x * cyw - p.y * syw
            val ry = p.x * syw + p.y * cyw
            val rz = p.z
            val py = ry * cpi - rz * spi
            val pz = ry * spi + rz * cpi
            return P3(rx, py, pz)
        }

        val lightDir = norm3(P3(0.55f, -0.65f, 0.85f))
        val mesh = buildPreviewMesh(typeId)

        val projected = mesh.mapNotNull { t ->
            val a = rot(t.a); val b = rot(t.b); val c = rot(t.c)
            val n = norm3(cross3(b - a, c - a))
            if (n.y > 0.05f) return@mapNotNull null
            val depth = (a.y + b.y + c.y) / 3f
            val diff = dot3(n, lightDir).coerceIn(0f, 1f)
            val shade = 0.36f + diff * 0.64f
            val col = Color(
                red = (t.baseColor.red * shade).coerceIn(0f, 1f),
                green = (t.baseColor.green * shade).coerceIn(0f, 1f),
                blue = (t.baseColor.blue * shade).coerceIn(0f, 1f),
                alpha = 1f
            )
            Pair(depth, Triple(a, b, c) to col)
        }.sortedByDescending { it.first }

        projected.forEach { (_, pair) ->
            val (pts, col) = pair
            val (a, b, c) = pts
            val path = Path().apply {
                moveTo(cx + a.x * scale, cy - a.z * scale)
                lineTo(cx + b.x * scale, cy - b.z * scale)
                lineTo(cx + c.x * scale, cy - c.z * scale)
                close()
            }
            drawPath(path, color = col)
            drawPath(path, color = col.copy(alpha = 0.45f), style = Stroke(width = 0.6f))
        }
    }
}

private fun DrawScope.drawBlenderCameraPreview(w: Float, h: Float) {
    val orange = ForgeColors.BlenderOrange
    val st = Stroke(width = w * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val apex = Offset(w * 0.22f, h * 0.56f)
    val tl = Offset(w * 0.60f, h * 0.28f)
    val tr = Offset(w * 0.84f, h * 0.36f)
    val br = Offset(w * 0.84f, h * 0.72f)
    val bl = Offset(w * 0.60f, h * 0.64f)

    drawLine(orange, apex, tl, st.width, StrokeCap.Round)
    drawLine(orange, apex, tr, st.width, StrokeCap.Round)
    drawLine(orange, apex, br, st.width, StrokeCap.Round)
    drawLine(orange, apex, bl, st.width, StrokeCap.Round)
    val frame = Path().apply {
        moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close()
    }
    drawPath(frame, orange.copy(alpha = 0.15f))
    drawPath(frame, orange, style = st)
    val tri = Path().apply {
        moveTo(w * 0.65f, h * 0.25f)
        lineTo(w * 0.79f, h * 0.29f)
        lineTo(w * 0.72f, h * 0.13f)
        close()
    }
    drawPath(tri, orange)
}

// Phase 1.10: Clean Blender Point Light Preview (Glowing dot + 2 concentric rings + ground drop line, NO cone!)
private fun DrawScope.drawBlenderLightPreview(w: Float, h: Float) {
    val gold = Color(0xFFFFD866)
    val orange = ForgeColors.BlenderOrange
    val center = Offset(w * 0.50f, h * 0.38f)
    // Vertical ground drop-line + tiny ground cross
    drawLine(orange.copy(alpha = 0.65f), center, Offset(center.x, h * 0.84f), w * 0.032f, StrokeCap.Round)
    drawLine(orange.copy(alpha = 0.55f), Offset(center.x - w * 0.08f, h * 0.84f), Offset(center.x + w * 0.08f, h * 0.84f), w * 0.03f, StrokeCap.Round)
    // Concentric wireframe rings + glowing center dot
    drawCircle(orange.copy(alpha = 0.45f), radius = w * 0.26f, center = center, style = Stroke(w * 0.032f))
    drawCircle(orange, radius = w * 0.16f, center = center, style = Stroke(w * 0.045f))
    drawCircle(gold, radius = w * 0.085f, center = center)
}
