package com.gamemaster4x.forge3d.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.*
import com.gamemaster4x.forge3d.ui.theme.ForgeColors

enum class ForgeIconType {
    // 3D Transform & Edit Tools (Custom Blender-grade precision vectors)
    SELECT, MOVE, ROTATE, SCALE,
    EXTRUDE, INSET, BEVEL, LOOP_CUT, KNIFE, SUBDIVIDE, BRIDGE, SPIN, MERGE,
    VERTEX, EDGE, FACE,
    WIREFRAME, SOLID_QUAD_WIRE, SOLID_TRI_WIRE, SOLID, SHADED, MATCAP,
    MIRROR, SUBSURF, BOOLEAN_OP, ARRAY, SOLIDIFY, SMOOTH, DISPLACE,
    PERSP_ORTHO,
    // Official Lucide UI & Studio Icons
    UNDO, REDO, ADD, EXPORT, IMPORT, TOOLS, LAYERS, CLOSE, CHECK, CHEVRON_UP,
    EYE, TRASH, DUPLICATE, HOME_RESET, CAMERA_RESET, CAMERA_VIEW, SCENE_CAMERA, SCENE_LIGHT,
    WRENCH, LIGHTBULB, OBJECT_PROPS, SNAP_MAGNET,
    SETTINGS, MORE_VERT, FOLDER_OPEN, SAVE, PENCIL, ARROW_LEFT, SHIELD_CHECK, SHARE,
    // Phase 1.9 Studio Icons (Reference Board, Render PNG, Focus, Wireframe Overlay)
    IMAGE_REF, RENDER_IMAGE, FOCUS_TARGET, WIREFRAME_OVERLAY,
    // Asset Library Lucide Icons
    ASSET_CAR, ASSET_TREE, ASSET_HOUSE, ASSET_ROCKET, ASSET_CHAIR, ASSET_HUMAN,
    ASSET_CIRCLE, ASSET_TRIANGLE, ASSET_STAR, ASSET_HEXAGON, ASSET_CYLINDER, ASSET_CONE, ASSET_PYRAMID,
    // Phase 1.12 Verified Lucide & Custom CAD Icons
    JOIN_COMBINE, SLICE_SCISSORS, TRACE_PEN, GRAPH_SHEET, SHAPE_MOLD,
    // Phase 1.13.5 Part 8 Audio SFX Toggle Icons (Official Lucide)
    VOLUME_ON, VOLUME_OFF,
    // Phase 1.13.6 Part 1 Outliner Module Icons (Official Lucide)
    LOCK, UNLOCK, EYE_OFF, FOLDER, FOLDER_PLUS, CHEVRON_DOWN, CHEVRON_RIGHT, SEARCH, LIST_CHECKS,
    // Phase 1.13.6 Part 2 Plugin Manager Icon (Official Lucide)
    PUZZLE
}

private fun lucideVectorFor(type: ForgeIconType): ImageVector? = when (type) {
    ForgeIconType.UNDO -> Lucide.Undo2
    ForgeIconType.REDO -> Lucide.Redo2
    ForgeIconType.ADD -> Lucide.Plus
    ForgeIconType.EXPORT -> Lucide.Upload
    ForgeIconType.IMPORT -> Lucide.Download
    ForgeIconType.TOOLS -> Lucide.LayoutGrid
    ForgeIconType.LAYERS -> Lucide.Layers
    ForgeIconType.CLOSE -> Lucide.X
    ForgeIconType.CHECK -> Lucide.Check
    ForgeIconType.CHEVRON_UP -> Lucide.ChevronUp
    ForgeIconType.EYE -> Lucide.Eye
    ForgeIconType.TRASH -> Lucide.Trash2
    ForgeIconType.DUPLICATE -> Lucide.Copy
    ForgeIconType.HOME_RESET -> Lucide.House
    ForgeIconType.CAMERA_RESET -> Lucide.LocateFixed
    ForgeIconType.CAMERA_VIEW -> Lucide.Video
    ForgeIconType.SCENE_CAMERA -> Lucide.Camera
    ForgeIconType.SCENE_LIGHT -> Lucide.Sun
    ForgeIconType.WRENCH -> Lucide.Wrench
    ForgeIconType.LIGHTBULB -> Lucide.Lightbulb
    ForgeIconType.OBJECT_PROPS -> Lucide.Box
    ForgeIconType.SNAP_MAGNET -> Lucide.Magnet
    ForgeIconType.WIREFRAME -> Lucide.Globe
    ForgeIconType.SETTINGS -> Lucide.Settings
    ForgeIconType.MORE_VERT -> Lucide.EllipsisVertical
    ForgeIconType.FOLDER_OPEN -> Lucide.FolderOpen
    ForgeIconType.SAVE -> Lucide.Save
    ForgeIconType.PENCIL -> Lucide.Pencil
    ForgeIconType.ARROW_LEFT -> Lucide.ArrowLeft
    ForgeIconType.SHIELD_CHECK -> Lucide.ShieldCheck
    ForgeIconType.SHARE -> Lucide.Share
    ForgeIconType.IMAGE_REF -> Lucide.Image
    ForgeIconType.RENDER_IMAGE -> Lucide.Aperture
    ForgeIconType.ASSET_CAR -> Lucide.Car
    ForgeIconType.ASSET_TREE -> Lucide.TreePine
    ForgeIconType.ASSET_HOUSE -> Lucide.House
    ForgeIconType.ASSET_ROCKET -> Lucide.Rocket
    ForgeIconType.ASSET_CHAIR -> Lucide.Armchair
    ForgeIconType.ASSET_HUMAN -> Lucide.User
    ForgeIconType.ASSET_CIRCLE -> Lucide.Circle
    ForgeIconType.ASSET_TRIANGLE -> Lucide.Triangle
    ForgeIconType.ASSET_STAR -> Lucide.Star
    ForgeIconType.ASSET_HEXAGON -> Lucide.Hexagon
    ForgeIconType.ASSET_CYLINDER -> Lucide.Cylinder
    ForgeIconType.ASSET_CONE -> Lucide.Cone
    ForgeIconType.ASSET_PYRAMID -> Lucide.Pyramid
    ForgeIconType.JOIN_COMBINE -> Lucide.Combine
    ForgeIconType.SLICE_SCISSORS -> Lucide.Scissors
    ForgeIconType.TRACE_PEN -> Lucide.PenTool
    ForgeIconType.VOLUME_ON -> Lucide.Volume2
    ForgeIconType.VOLUME_OFF -> Lucide.VolumeX
    ForgeIconType.LOCK -> Lucide.Lock
    ForgeIconType.UNLOCK -> Lucide.LockOpen
    ForgeIconType.EYE_OFF -> Lucide.EyeOff
    ForgeIconType.FOLDER -> Lucide.Folder
    ForgeIconType.FOLDER_PLUS -> Lucide.FolderPlus
    ForgeIconType.CHEVRON_DOWN -> Lucide.ChevronDown
    ForgeIconType.CHEVRON_RIGHT -> Lucide.ChevronRight
    ForgeIconType.SEARCH -> Lucide.Search
    ForgeIconType.LIST_CHECKS -> Lucide.ListChecks
    ForgeIconType.PUZZLE -> Lucide.Puzzle
    else -> null
}

private fun DrawScope.drawIsoCubeOutline(w: Float, h: Float, tint: Color, stroke: Stroke) {
    val top = Offset(w * 0.50f, h * 0.14f)
    val rt = Offset(w * 0.84f, h * 0.32f)
    val rb = Offset(w * 0.84f, h * 0.70f)
    val bot = Offset(w * 0.50f, h * 0.88f)
    val lb = Offset(w * 0.16f, h * 0.70f)
    val lt = Offset(w * 0.16f, h * 0.32f)
    val ctr = Offset(w * 0.50f, h * 0.50f)

    val outer = Path().apply {
        moveTo(top.x, top.y); lineTo(rt.x, rt.y); lineTo(rb.x, rb.y)
        lineTo(bot.x, bot.y); lineTo(lb.x, lb.y); lineTo(lt.x, lt.y); close()
    }
    drawPath(outer, tint.copy(alpha = 0.12f))
    drawPath(outer, tint, style = stroke)
    drawLine(tint.copy(alpha = 0.75f), lt, ctr, stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.75f), rt, ctr, stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.75f), ctr, bot, stroke.width * 0.85f, StrokeCap.Round)
}

@Composable
fun ForgeIcon(
    type: ForgeIconType,
    tint: Color = ForgeColors.TextPrimary,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val lucide = lucideVectorFor(type)
    if (lucide != null) {
        Icon(
            imageVector = lucide,
            contentDescription = type.name,
            tint = tint,
            modifier = modifier.size(size)
        )
        return
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w * 0.088f
        val stroke = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val thinStroke = Stroke(width = s * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (type) {
            ForgeIconType.SELECT -> {
                // Hand Pointer Icon (raised index finger + thumb + 3 curled fingers + 3 palm lines)
                val hand = Path().apply {
                    // Start at left wrist base -> thumb -> index finger -> curled fingers -> right palm -> wrist
                    moveTo(w * 0.35f, h * 0.88f)
                    lineTo(w * 0.20f, h * 0.62f)
                    cubicTo(w * 0.12f, h * 0.50f, w * 0.24f, h * 0.40f, w * 0.34f, h * 0.50f)
                    lineTo(w * 0.36f, h * 0.52f)
                    // Raised index finger
                    lineTo(w * 0.32f, h * 0.18f)
                    cubicTo(w * 0.31f, h * 0.08f, w * 0.46f, h * 0.08f, w * 0.47f, h * 0.18f)
                    lineTo(w * 0.49f, h * 0.42f)
                    // 3 curled fingers across top-right
                    cubicTo(w * 0.51f, h * 0.34f, w * 0.62f, h * 0.34f, w * 0.63f, h * 0.44f)
                    cubicTo(w * 0.65f, h * 0.37f, w * 0.75f, h * 0.38f, w * 0.76f, h * 0.47f)
                    cubicTo(w * 0.78f, h * 0.42f, w * 0.87f, h * 0.44f, w * 0.86f, h * 0.55f)
                    // Outer right palm down to wrist
                    cubicTo(w * 0.86f, h * 0.72f, w * 0.78f, h * 0.84f, w * 0.72f, h * 0.88f)
                    close()
                }
                drawPath(hand, color = tint, style = Stroke(width = s * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                // 3 crisp vertical glove/palm lines
                drawLine(tint, Offset(w * 0.48f, h * 0.58f), Offset(w * 0.48f, h * 0.75f), s * 0.85f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.59f, h * 0.58f), Offset(w * 0.59f, h * 0.75f), s * 0.85f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.58f), Offset(w * 0.70f, h * 0.75f), s * 0.85f, StrokeCap.Round)
            }
            ForgeIconType.MOVE -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.84f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.5f), Offset(w * 0.84f, h * 0.5f), s, StrokeCap.Round)
                val up = Path().apply { moveTo(w * 0.5f, h * 0.09f); lineTo(w * 0.37f, h * 0.25f); lineTo(w * 0.63f, h * 0.25f); close() }
                val dn = Path().apply { moveTo(w * 0.5f, h * 0.91f); lineTo(w * 0.37f, h * 0.75f); lineTo(w * 0.63f, h * 0.75f); close() }
                val lf = Path().apply { moveTo(w * 0.09f, h * 0.5f); lineTo(w * 0.25f, h * 0.37f); lineTo(w * 0.25f, h * 0.63f); close() }
                val rt = Path().apply { moveTo(w * 0.91f, h * 0.5f); lineTo(w * 0.75f, h * 0.37f); lineTo(w * 0.75f, h * 0.63f); close() }
                drawPath(up, tint); drawPath(dn, tint); drawPath(lf, tint); drawPath(rt, tint)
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
                    moveTo(w * 0.64f, h * 0.09f)
                    lineTo(w * 0.82f, h * 0.28f)
                    lineTo(w * 0.58f, h * 0.31f)
                    close()
                }
                drawPath(tip, tint)
            }
            ForgeIconType.SCALE -> {
                drawRoundRect(tint.copy(alpha = 0.16f), Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), CornerRadius(w * 0.1f))
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), CornerRadius(w * 0.1f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.25f, h * 0.50f), Size(w * 0.25f, h * 0.25f), CornerRadius(w * 0.04f))
                drawLine(tint, Offset(w * 0.52f, h * 0.48f), Offset(w * 0.72f, h * 0.28f), s, StrokeCap.Round)
                val arrow = Path().apply {
                    moveTo(w * 0.58f, h * 0.26f); lineTo(w * 0.76f, h * 0.24f); lineTo(w * 0.74f, h * 0.42f); close()
                }
                drawPath(arrow, tint)
            }
            ForgeIconType.EXTRUDE -> {
                // 3D Blender-style Isometric Cube with glowing orange extruded top block + upward arrow
                val baseCube = Path().apply {
                    moveTo(w * 0.16f, h * 0.60f); lineTo(w * 0.50f, h * 0.76f)
                    lineTo(w * 0.84f, h * 0.60f); lineTo(w * 0.84f, h * 0.76f)
                    lineTo(w * 0.50f, h * 0.92f); lineTo(w * 0.16f, h * 0.76f); close()
                }
                drawPath(baseCube, tint.copy(alpha = 0.24f))
                drawPath(baseCube, tint, style = stroke)
                // Glowing extruded top face
                val topFace = Path().apply {
                    moveTo(w * 0.50f, h * 0.18f); lineTo(w * 0.80f, h * 0.32f)
                    lineTo(w * 0.50f, h * 0.46f); lineTo(w * 0.20f, h * 0.32f); close()
                }
                drawPath(topFace, ForgeColors.BlenderOrange.copy(alpha = 0.85f))
                drawPath(topFace, ForgeColors.BlenderOrange, style = stroke)
                // Vertical extrusion guide walls
                drawLine(ForgeColors.BlenderOrange.copy(alpha = 0.75f), Offset(w * 0.20f, h * 0.32f), Offset(w * 0.20f, h * 0.58f), s * 0.9f)
                drawLine(ForgeColors.BlenderOrange.copy(alpha = 0.75f), Offset(w * 0.80f, h * 0.32f), Offset(w * 0.80f, h * 0.58f), s * 0.9f)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.74f), s * 0.95f)
            }
            ForgeIconType.INSET -> {
                // 3D Isometric Face with glowing orange inset inner diamond + corner bridges
                val outer = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f); lineTo(w * 0.88f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.86f); lineTo(w * 0.12f, h * 0.50f); close()
                }
                val inner = Path().apply {
                    moveTo(w * 0.50f, h * 0.32f); lineTo(w * 0.68f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.68f); lineTo(w * 0.32f, h * 0.50f); close()
                }
                drawPath(outer, tint.copy(alpha = 0.16f))
                drawPath(outer, tint, style = stroke)
                drawPath(inner, ForgeColors.BlenderOrange.copy(alpha = 0.75f))
                drawPath(inner, ForgeColors.BlenderOrange, style = stroke)
                drawLine(tint.copy(alpha = 0.65f), Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.32f), s * 0.8f)
                drawLine(tint.copy(alpha = 0.65f), Offset(w * 0.88f, h * 0.50f), Offset(w * 0.68f, h * 0.50f), s * 0.8f)
                drawLine(tint.copy(alpha = 0.65f), Offset(w * 0.50f, h * 0.86f), Offset(w * 0.50f, h * 0.68f), s * 0.8f)
                drawLine(tint.copy(alpha = 0.65f), Offset(w * 0.12f, h * 0.50f), Offset(w * 0.32f, h * 0.50f), s * 0.8f)
            }
            ForgeIconType.BEVEL -> {
                // 3D Cube with highlighted orange chamfered corner strip
                val body = Path().apply {
                    moveTo(w * 0.18f, h * 0.32f); lineTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.82f, h * 0.32f); lineTo(w * 0.82f, h * 0.70f)
                    lineTo(w * 0.50f, h * 0.88f); lineTo(w * 0.18f, h * 0.70f); close()
                }
                drawPath(body, tint.copy(alpha = 0.18f))
                drawPath(body, tint, style = stroke)
                val chamfer = Path().apply {
                    moveTo(w * 0.38f, h * 0.42f); lineTo(w * 0.62f, h * 0.42f)
                    lineTo(w * 0.62f, h * 0.80f); lineTo(w * 0.38f, h * 0.80f); close()
                }
                drawPath(chamfer, ForgeColors.BlenderOrange.copy(alpha = 0.82f))
                drawPath(chamfer, ForgeColors.BlenderOrange, style = stroke)
                drawLine(tint, Offset(w * 0.18f, h * 0.32f), Offset(w * 0.38f, h * 0.42f), s * 0.85f)
                drawLine(tint, Offset(w * 0.82f, h * 0.32f), Offset(w * 0.62f, h * 0.42f), s * 0.85f)
            }
            ForgeIconType.LOOP_CUT -> {
                // 3D Isometric Cube sliced all around by a glowing orange loop cut ring
                val cube = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f); lineTo(w * 0.86f, h * 0.32f)
                    lineTo(w * 0.86f, h * 0.68f); lineTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.14f, h * 0.68f); lineTo(w * 0.14f, h * 0.32f); close()
                }
                drawPath(cube, tint.copy(alpha = 0.16f))
                drawPath(cube, tint, style = stroke)
                val loopRing = Path().apply {
                    moveTo(w * 0.32f, h * 0.23f); lineTo(w * 0.68f, h * 0.41f); lineTo(w * 0.68f, h * 0.77f)
                }
                drawPath(loopRing, ForgeColors.BlenderOrange, style = Stroke(s * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(ForgeColors.BlenderOrange, w * 0.06f, Offset(w * 0.68f, h * 0.41f))
            }
            ForgeIconType.KNIFE -> {
                // Sharp Blender-style scalpel blade slicing an orange dotted cut line across a mesh face
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.14f, h * 0.80f), Offset(w * 0.56f, h * 0.80f), s * 1.1f, StrokeCap.Round)
                drawCircle(ForgeColors.BlenderOrange, w * 0.065f, Offset(w * 0.16f, h * 0.80f))
                val blade = Path().apply {
                    moveTo(w * 0.32f, h * 0.74f); lineTo(w * 0.52f, h * 0.46f)
                    lineTo(w * 0.64f, h * 0.54f); close()
                }
                drawPath(blade, Color(0xFFE6ECF5))
                val handle = Path().apply {
                    moveTo(w * 0.52f, h * 0.46f); lineTo(w * 0.76f, h * 0.16f)
                    lineTo(w * 0.88f, h * 0.24f); lineTo(w * 0.64f, h * 0.54f); close()
                }
                drawPath(handle, ForgeColors.BlenderOrange)
            }
            ForgeIconType.SUBDIVIDE -> {
                // 3D Isometric Grid Face subdivided into 4 clean quadrants with orange cross lines
                val quad = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f); lineTo(w * 0.86f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.86f); lineTo(w * 0.14f, h * 0.50f); close()
                }
                drawPath(quad, tint.copy(alpha = 0.18f))
                drawPath(quad, tint, style = stroke)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.32f, h * 0.32f), Offset(w * 0.68f, h * 0.68f), s * 1.05f)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.32f, h * 0.68f), s * 1.05f)
                drawCircle(ForgeColors.BlenderOrange, w * 0.06f, Offset(w * 0.50f, h * 0.50f))
            }
            ForgeIconType.BRIDGE -> {
                // Two 3D faces connected by a glowing orange bridge span
                drawRoundRect(tint.copy(alpha = 0.24f), Offset(w * 0.10f, h * 0.22f), Size(w * 0.22f, h * 0.56f), CornerRadius(w * 0.05f))
                drawRoundRect(tint, Offset(w * 0.10f, h * 0.22f), Size(w * 0.22f, h * 0.56f), CornerRadius(w * 0.05f), style = stroke)
                drawRoundRect(tint.copy(alpha = 0.24f), Offset(w * 0.68f, h * 0.22f), Size(w * 0.22f, h * 0.56f), CornerRadius(w * 0.05f))
                drawRoundRect(tint, Offset(w * 0.68f, h * 0.22f), Size(w * 0.22f, h * 0.56f), CornerRadius(w * 0.05f), style = stroke)
                drawRect(ForgeColors.BlenderOrange.copy(alpha = 0.35f), Offset(w * 0.32f, h * 0.34f), Size(w * 0.36f, h * 0.32f))
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.32f, h * 0.34f), Offset(w * 0.68f, h * 0.34f), s * 1.1f)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.32f, h * 0.66f), Offset(w * 0.68f, h * 0.66f), s * 1.1f)
            }
            ForgeIconType.SPIN -> {
                drawArc(ForgeColors.BlenderOrange, -40f, 260f, false, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), style = Stroke(s * 1.2f, cap = StrokeCap.Round))
                drawCircle(tint, w * 0.10f, Offset(w * 0.50f, h * 0.50f))
                val tip = Path().apply {
                    moveTo(w * 0.72f, h * 0.16f); lineTo(w * 0.86f, h * 0.32f); lineTo(w * 0.66f, h * 0.34f); close()
                }
                drawPath(tip, ForgeColors.BlenderOrange)
            }
            ForgeIconType.MERGE -> {
                drawLine(tint, Offset(w * 0.14f, h * 0.22f), Offset(w * 0.44f, h * 0.46f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.86f, h * 0.22f), Offset(w * 0.56f, h * 0.46f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.44f, h * 0.54f), s, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.86f, h * 0.78f), Offset(w * 0.56f, h * 0.54f), s, StrokeCap.Round)
                drawCircle(ForgeColors.BlenderOrange, w * 0.14f, Offset(w * 0.50f, h * 0.50f))
            }
            ForgeIconType.VERTEX -> {
                drawIsoCubeOutline(w, h, tint.copy(alpha = 0.78f), thinStroke)
                drawCircle(ForgeColors.BlenderOrange, w * 0.13f, Offset(w * 0.50f, h * 0.50f))
                drawCircle(ForgeColors.BlenderOrange, w * 0.085f, Offset(w * 0.50f, h * 0.14f))
            }
            ForgeIconType.EDGE -> {
                drawIsoCubeOutline(w, h, tint.copy(alpha = 0.78f), thinStroke)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.88f), s * 1.45f, StrokeCap.Round)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.16f, h * 0.32f), Offset(w * 0.50f, h * 0.50f), s * 1.25f, StrokeCap.Round)
            }
            ForgeIconType.FACE -> {
                drawIsoCubeOutline(w, h, tint.copy(alpha = 0.78f), thinStroke)
                val frontLeftFace = Path().apply {
                    moveTo(w * 0.16f, h * 0.32f)
                    lineTo(w * 0.50f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.88f)
                    lineTo(w * 0.16f, h * 0.70f)
                    close()
                }
                drawPath(frontLeftFace, ForgeColors.BlenderOrange.copy(alpha = 0.85f))
                drawPath(frontLeftFace, ForgeColors.BlenderOrange, style = thinStroke)
            }
            ForgeIconType.SOLID_QUAD_WIRE -> {
                // Filled Solid Globe + Clean Quad Grid Lines (Solid + Smart Quads/Tris mode)
                val cx = w * 0.5f; val cy = h * 0.5f; val r = w * 0.36f
                drawCircle(tint.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy))
                drawCircle(tint, radius = r, center = Offset(cx, cy), style = thinStroke)
                val q = r * 0.56f
                drawLine(tint, Offset(cx - q, cy - q), Offset(cx + q, cy - q), s * 0.72f, StrokeCap.Round)
                drawLine(tint, Offset(cx - q, cy + q), Offset(cx + q, cy + q), s * 0.72f, StrokeCap.Round)
                drawLine(tint, Offset(cx - q, cy - q), Offset(cx - q, cy + q), s * 0.72f, StrokeCap.Round)
                drawLine(tint, Offset(cx + q, cy - q), Offset(cx + q, cy + q), s * 0.72f, StrokeCap.Round)
                drawLine(tint, Offset(cx, cy - r * 0.92f), Offset(cx, cy + r * 0.92f), s * 0.65f, StrokeCap.Round)
                drawLine(tint, Offset(cx - r * 0.92f, cy), Offset(cx + r * 0.92f, cy), s * 0.65f, StrokeCap.Round)
            }
            ForgeIconType.SOLID_TRI_WIRE -> {
                // Filled Solid Globe + Full Triangle Lattice Lines (Solid + Full Triangles mode)
                val cx = w * 0.5f; val cy = h * 0.5f; val r = w * 0.36f
                drawCircle(tint.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy))
                drawCircle(tint, radius = r, center = Offset(cx, cy), style = thinStroke)
                val top = Offset(cx, cy - r * 0.88f)
                val bl = Offset(cx - r * 0.78f, cy + r * 0.52f)
                val br = Offset(cx + r * 0.78f, cy + r * 0.52f)
                val p = Path().apply { moveTo(top.x, top.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close() }
                drawPath(p, tint, style = Stroke(width = s * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(tint, top, Offset(cx, cy + r * 0.52f), s * 0.65f, StrokeCap.Round)
                drawLine(tint, Offset(cx - r * 0.40f, cy - r * 0.18f), Offset(cx + r * 0.40f, cy - r * 0.18f), s * 0.65f, StrokeCap.Round)
            }
            ForgeIconType.SOLID -> {
                drawCircle(tint.copy(alpha = 0.88f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
            }
            ForgeIconType.SHADED -> {
                drawCircle(tint.copy(alpha = 0.30f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
                drawArc(tint, -90f, 180f, true, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f))
                drawCircle(tint, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
            }
            ForgeIconType.MATCAP -> {
                drawCircle(tint.copy(alpha = 0.25f), w * 0.36f, Offset(w * 0.5f, h * 0.5f))
                drawCircle(tint, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.38f, h * 0.36f))
            }
            ForgeIconType.MIRROR -> {
                // Signature Forge3D Hologram Mirror Icon: Solid Left Half + Orange Laser Seam + Cyan Hologram Right Half
                val leftHalf = Path().apply {
                    moveTo(w * 0.44f, h * 0.20f); lineTo(w * 0.14f, h * 0.36f)
                    lineTo(w * 0.14f, h * 0.68f); lineTo(w * 0.44f, h * 0.80f); close()
                }
                val rightHolo = Path().apply {
                    moveTo(w * 0.56f, h * 0.20f); lineTo(w * 0.86f, h * 0.36f)
                    lineTo(w * 0.86f, h * 0.68f); lineTo(w * 0.56f, h * 0.80f); close()
                }
                drawPath(leftHalf, tint.copy(alpha = 0.30f))
                drawPath(leftHalf, tint, style = stroke)
                drawPath(rightHolo, Color(0xFF28D8FF).copy(alpha = 0.28f))
                drawPath(rightHolo, Color(0xFF28D8FF), style = stroke)
                drawLine(ForgeColors.BlenderOrange, Offset(w * 0.50f, h * 0.10f), Offset(w * 0.50f, h * 0.90f), s * 1.25f, StrokeCap.Round)
            }
            ForgeIconType.SUBSURF -> {
                drawRoundRect(tint.copy(alpha = 0.18f), Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), CornerRadius(w * 0.24f))
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), CornerRadius(w * 0.24f), style = stroke)
            }
            ForgeIconType.BOOLEAN_OP -> {
                drawCircle(tint.copy(alpha = 0.22f), w * 0.24f, Offset(w * 0.38f, h * 0.42f))
                drawCircle(tint, w * 0.24f, Offset(w * 0.38f, h * 0.42f), style = stroke)
                drawRect(tint, Offset(w * 0.44f, h * 0.42f), Size(w * 0.38f, h * 0.38f), style = stroke)
            }
            ForgeIconType.ARRAY -> {
                drawRect(tint, Offset(w * 0.14f, h * 0.20f), Size(w * 0.34f, h * 0.34f), style = stroke)
                drawRect(tint, Offset(w * 0.33f, h * 0.33f), Size(w * 0.34f, h * 0.34f), style = stroke)
                drawRect(tint.copy(alpha = 0.24f), Offset(w * 0.52f, h * 0.46f), Size(w * 0.34f, h * 0.34f))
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
            ForgeIconType.FOCUS_TARGET -> {
                // Phase 1.13.2 Approved Camera Reset Icon: White camera inside two circular curved reset arrows
                val arcStroke = Stroke(width = s * 0.92f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val ringInset = w * 0.11f
                val ringSize = Size(w * 0.78f, h * 0.78f)
                // Top circular reset arc (left -> top -> right)
                drawArc(
                    color = tint,
                    startAngle = -155f,
                    sweepAngle = 122f,
                    useCenter = false,
                    topLeft = Offset(ringInset, ringInset),
                    size = ringSize,
                    style = arcStroke
                )
                // Top-right clockwise arrowhead
                val topArrow = Path().apply {
                    moveTo(w * 0.85f, h * 0.30f)
                    lineTo(w * 0.72f, h * 0.27f)
                    lineTo(w * 0.81f, h * 0.16f)
                    close()
                }
                drawPath(topArrow, tint)
                // Bottom circular reset arc (right -> bottom -> left)
                drawArc(
                    color = tint,
                    startAngle = 25f,
                    sweepAngle = 122f,
                    useCenter = false,
                    topLeft = Offset(ringInset, ringInset),
                    size = ringSize,
                    style = arcStroke
                )
                // Bottom-left clockwise arrowhead
                val botArrow = Path().apply {
                    moveTo(w * 0.15f, h * 0.70f)
                    lineTo(w * 0.28f, h * 0.73f)
                    lineTo(w * 0.19f, h * 0.84f)
                    close()
                }
                drawPath(botArrow, tint)
                // Minimalist camera silhouette in center
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.41f, h * 0.34f),
                    size = Size(w * 0.18f, h * 0.09f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.30f, h * 0.40f),
                    size = Size(w * 0.40f, h * 0.26f),
                    cornerRadius = CornerRadius(w * 0.06f)
                )
                // Inner lens cutout + bright center dot
                drawCircle(
                    color = Color(0xFF1A1C22),
                    radius = w * 0.095f,
                    center = Offset(w * 0.50f, h * 0.53f)
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.042f,
                    center = Offset(w * 0.50f, h * 0.53f)
                )
            }
            ForgeIconType.PERSP_ORTHO -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.20f); lineTo(w * 0.76f, h * 0.20f)
                    lineTo(w * 0.88f, h * 0.80f); lineTo(w * 0.12f, h * 0.80f); close()
                }
                drawPath(p, tint.copy(alpha = 0.15f))
                drawPath(p, tint, style = thinStroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), s * 0.75f)
                drawLine(tint, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), s * 0.75f)
            }
            ForgeIconType.WIREFRAME_OVERLAY -> {
                drawRoundRect(tint.copy(alpha = 0.14f), Offset(w * 0.15f, h * 0.15f), Size(w * 0.70f, h * 0.70f), CornerRadius(w * 0.08f))
                drawRoundRect(tint, Offset(w * 0.15f, h * 0.15f), Size(w * 0.70f, h * 0.70f), CornerRadius(w * 0.08f), style = thinStroke)
                drawLine(tint, Offset(w * 0.38f, h * 0.15f), Offset(w * 0.38f, h * 0.85f), s * 0.72f)
                drawLine(tint, Offset(w * 0.62f, h * 0.15f), Offset(w * 0.62f, h * 0.85f), s * 0.72f)
                drawLine(tint, Offset(w * 0.15f, h * 0.38f), Offset(w * 0.85f, h * 0.38f), s * 0.72f)
                drawLine(tint, Offset(w * 0.15f, h * 0.62f), Offset(w * 0.85f, h * 0.62f), s * 0.72f)
            }
            ForgeIconType.GRAPH_SHEET -> {
                drawRoundRect(tint.copy(alpha = 0.14f), Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), CornerRadius(w * 0.08f))
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), CornerRadius(w * 0.08f), style = thinStroke)
                for (f in listOf(0.31f, 0.50f, 0.69f)) {
                    val alpha = if (f == 0.50f) 0.95f else 0.45f
                    drawLine(tint.copy(alpha = alpha), Offset(w * f, h * 0.12f), Offset(w * f, h * 0.88f), s * 0.65f)
                    drawLine(tint.copy(alpha = alpha), Offset(w * 0.12f, h * f), Offset(w * 0.88f, h * f), s * 0.65f)
                }
            }
            ForgeIconType.SHAPE_MOLD -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.82f)
                    cubicTo(w * 0.18f, h * 0.48f, w * 0.34f, h * 0.22f, w * 0.50f, h * 0.18f)
                    cubicTo(w * 0.66f, h * 0.22f, w * 0.82f, h * 0.48f, w * 0.76f, h * 0.82f)
                    close()
                }
                drawPath(p, tint.copy(alpha = 0.16f))
                drawPath(p, tint, style = stroke)
                drawLine(tint.copy(alpha = 0.65f), Offset(w * 0.28f, h * 0.52f), Offset(w * 0.72f, h * 0.52f), s * 0.72f, StrokeCap.Round)
            }
            else -> {}
        }
    }
}
