package com.igprod.solaris.core.designsystem.icon

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Icons of the Solaris design. Bell and grid are Material Symbols Rounded (weight 400, Apache-2.0);
 * the others are drawn for Solaris after the reference sheets. Tint them with `Icon(tint = ...)`,
 * except [Layers] and [Thermometer], which carry their own colours.
 */
object SolarisIcons {
    val Menu: ImageVector by lazy {
        strokeIcon("Menu", 23f, 18f, 2.4f, "M1.2 1.2H21.8M1.2 9H21.8M1.2 16.8H21.8")
    }

    /** List layout: three lines, each led by a dot (round caps make the short strokes dots). 23 x 20 dp. */
    val Rows: ImageVector by lazy {
        strokeIcon("Rows", 23f, 20f, 2.4f, "M8 2.5H21.6M8 10H21.6M8 17.5H21.6M2.2 2.5H2.3M2.2 10H2.3M2.2 17.5H2.3")
    }

    /** Padlock: shackle, body and keyhole. 20 x 24 dp. */
    val Lock: ImageVector by lazy {
        strokeIcon(
            "Lock",
            20f,
            24f,
            2.2f,
            "M5.2 11V7.6A4.8 4.8 0 0 1 14.8 7.6V11M3.2 11H16.8A2 2 0 0 1 18.8 13V20.6A2 2 0 0 1 16.8 22.6H3.2A2 2 0 0 1 1.2 20.6V13A2 2 0 0 1 3.2 11ZM10 15.4V18.2",
        )
    }

    /** Shield with a tick: a verified, protected step. 20 x 24 dp. */
    val Shield: ImageVector by lazy {
        strokeIcon("Shield", 20f, 24f, 2.2f, "M10 1.4L18.4 4.6V10.9C18.4 16.1 14.9 20.6 10 22.4C5.1 20.6 1.6 16.1 1.6 10.9V4.6ZM6.3 11.8L9 14.5L13.9 9.4")
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight", 8f, 15f, 2.1f, "M1.4 1.4L6.6 7.5L1.4 13.6", mirror = true)
    }

    /** Pulse line of the Activity tab: soft lead-in, tall spike, deep dip, soft tail. 26 x 24 dp. */
    val Activity: ImageVector by lazy {
        strokeIcon(
            "Activity",
            26f,
            24f,
            2.1f,
            "M1.1 12.6C3.4 13.5 6 13.3 7.7 11.5C9.2 9.9 10 1.4 11.6 1.4C13.4 1.4 13.9 22.6 15.9 22.6" +
                "C17.3 22.6 17.6 13.4 19.5 12.4C21.1 11.6 23.2 11.9 24.9 12.3",
        )
    }

    /** Filled house of the Home tab: pitched roof with eaves and a door. 28 x 26 dp. */
    val House: ImageVector by lazy {
        ImageVector.Builder("House", 28.dp, 26.dp, 28f, 26f).apply {
            addPath(
                pathData = addPathNodes(
                    "M12.7 1.1Q14 0.1 15.3 1.1L27.2 11Q28.3 12.6 26.5 12.6H25.4V24.4Q25.4 25.7 24.1 25.7H16.7" +
                        "V18.7Q16.7 17.6 15.6 17.6H12.4Q11.3 17.6 11.3 18.7V25.7H3.9Q2.6 25.7 2.6 24.4V12.6H1.5" +
                        "Q-0.3 12.6 0.8 11Z",
                ),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    /** Outlined cog of the Settings tab: eight soft teeth around a ring. 24 x 24 dp. */
    val Gear: ImageVector by lazy {
        val steps = 192
        val outline = buildList {
            for (i in 0..steps) {
                val t = 2.0 * PI * i / steps
                val tooth = (1.3 * cos(8.0 * t)).coerceIn(-1.0, 1.0)
                val r = 9.6 + 1.25 * tooth
                val x = (12.0 + r * cos(t)).toFloat()
                val y = (12.0 + r * sin(t)).toFloat()
                add(if (i == 0) PathNode.MoveTo(x, y) else PathNode.LineTo(x, y))
            }
            add(PathNode.Close)
        }
        ImageVector.Builder("Gear", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = outline,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12 7.4A4.6 4.6 0 1 1 12 16.6A4.6 4.6 0 1 1 12 7.4Z"),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
            )
        }.build()
    }

    /** Red thermometer with a white tube (draw with `Image`, it carries its own colours). 22 x 35.5 dp. */
    val Thermometer: ImageVector by lazy {
        val outline = "M6.9 15.725V5.5A4.1 4.1 0 0 1 15.1 5.5V15.725A9.55 9.55 0 1 1 6.9 15.725Z"
        ImageVector.Builder("Thermometer", 22.dp, 35.5.dp, 22f, 35.5f).apply {
            addPath(pathData = addPathNodes(outline), fill = SolidColor(Color.White))
            addPath(
                pathData = addPathNodes(outline),
                stroke = SolidColor(SolarisColors.Thermometer),
                strokeLineWidth = 2.8f,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11 9.5V22"),
                stroke = SolidColor(SolarisColors.Thermometer),
                strokeLineWidth = 2.8f,
                strokeLineCap = StrokeCap.Round,
            )
            addPath(
                pathData = addPathNodes("M11 19.75A4.6 4.6 0 1 1 11 28.95A4.6 4.6 0 1 1 11 19.75Z"),
                fill = SolidColor(SolarisColors.Thermometer),
            )
        }.build()
    }

    /** Stopwatch of the uptime stat: crown, ring and an L-shaped hand. 32 x 34 dp. */
    val Stopwatch: ImageVector by lazy {
        ImageVector.Builder("Stopwatch", 32.dp, 34.dp, 32f, 34f).apply {
            listOf(
                "M1.6 19.1A14.4 13.5 0 1 1 30.4 19.1A14.4 13.5 0 1 1 1.6 19.1Z",
                "M15.4 2.4V4.6",
                "M13.2 1.4H17.6",
                "M15.2 10.6V18.3H19.6",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        symbol(
            "Bell",
            "M200-200q-17 0-28.5-11.5T160-240q0-17 11.5-28.5T200-280h40v-280q0-83 50-147.5T420-792v-28q0-25 " +
                "17.5-42.5T480-880q25 0 42.5 17.5T540-820v28q80 20 130 84.5T720-560v280h40q17 0 28.5 11.5T800-240" +
                "q0 17-11.5 28.5T760-200H200Zm280-300Zm0 420q-33 0-56.5-23.5T400-160h160q0 33-23.5 56.5T480-80Z" +
                "M320-280h320v-280q0-66-47-113t-113-47q-66 0-113 47t-47 113v280Z",
        )
    }

    val Grid: ImageVector by lazy {
        symbol(
            "Grid",
            "M200-520q-33 0-56.5-23.5T120-600v-160q0-33 23.5-56.5T200-840h160q33 0 56.5 23.5T440-760v160q0 33" +
                "-23.5 56.5T360-520H200Zm0 400q-33 0-56.5-23.5T120-200v-160q0-33 23.5-56.5T200-440h160q33 0 56.5 " +
                "23.5T440-360v160q0 33-23.5 56.5T360-120H200Zm400-400q-33 0-56.5-23.5T520-600v-160q0-33 23.5-56.5" +
                "T600-840h160q33 0 56.5 23.5T840-760v160q0 33-23.5 56.5T760-520H600Zm0 400q-33 0-56.5-23.5T520-200" +
                "v-160q0-33 23.5-56.5T600-440h160q33 0 56.5 23.5T840-360v160q0 33-23.5 56.5T760-120H600ZM200-600" +
                "h160v-160H200v160Zm400 0h160v-160H600v160Zm0 400h160v-160H600v160Zm-400 0h160v-160H200v160Z",
        )
    }

    /** The stacked-layers mark of the orange centre button (cream top layer, white layers below). 30 x 32 dp. */
    val Layers: ImageVector by lazy {
        ImageVector.Builder("Layers", 30.dp, 32.dp, 30f, 32f).apply {
            listOf("M3 23.9L15 30.1L27 23.9", "M3 17.6L15 23.9L27 17.6").forEach { chevron ->
                addPath(
                    pathData = addPathNodes(chevron),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 3.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
            addPath(
                pathData = addPathNodes("M15 1.2L28.4 8.2L15 15.2L1.6 8.2Z"),
                fill = Brush.verticalGradient(
                    listOf(SolarisColors.LayersTop, SolarisColors.FabTop),
                    startY = 1.2f,
                    endY = 15.2f,
                ),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    /** Flat stacked-layers glyph of the quick-menu place in the bar (tint it like the other bar icons). 26 x 28 dp. */
    val LayersGlyph: ImageVector by lazy {
        ImageVector.Builder("LayersGlyph", 26.dp, 28.dp, 26f, 28f).apply {
            addPath(
                pathData = addPathNodes("M13 1.2L24.4 7.2L13 13.2L1.6 7.2Z"),
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineJoin = StrokeJoin.Round,
            )
            listOf("M2.6 15.3L13 20.7L23.4 15.3", "M2.6 20.8L13 26.2L23.4 20.8").forEach { chevron ->
                addPath(
                    pathData = addPathNodes(chevron),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2.4f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** Back arrow of the inner screens' top bar; it turns round in right-to-left layouts. 24 x 20.5 dp. */
    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack", 24f, 20.5f, 2.4f, "M10.6 1.4L1.5 10.25L10.6 19.1M1.5 10.25H22.6", mirror = true)
    }

    /** Magnifier of the top bars. 25 x 25 dp. */
    val Search: ImageVector by lazy {
        strokeIcon("Search", 25f, 25f, 2.4f, "M10.6 1.6A9 9 0 1 1 10.6 19.6A9 9 0 1 1 10.6 1.6ZM17.3 17.3L23.4 23.4")
    }

    /** Three stacked dots of the overflow menus. 6.4 x 23.4 dp. */
    val MoreVert: ImageVector by lazy {
        ImageVector.Builder("MoreVert", 6.4.dp, 23.4.dp, 6.4f, 23.4f).apply {
            addPath(
                pathData = addPathNodes(
                    "M3.2 0A3.2 3.2 0 1 1 3.2 6.4A3.2 3.2 0 1 1 3.2 0Z " +
                        "M3.2 8.5A3.2 3.2 0 1 1 3.2 14.9A3.2 3.2 0 1 1 3.2 8.5Z " +
                        "M3.2 17A3.2 3.2 0 1 1 3.2 23.4A3.2 3.2 0 1 1 3.2 17Z",
                ),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    /** Plus of the floating buttons and the add actions. 24 x 24 dp. */
    val Plus: ImageVector by lazy { strokeIcon("Plus", 24f, 24f, 3f, "M12 1.5V22.5M1.5 12H22.5") }

    /** Minus of the size stepper, the twin of [Plus]. 24 x 24 dp. */
    val Minus: ImageVector by lazy { strokeIcon("Minus", 24f, 24f, 3f, "M1.5 12H22.5") }

    /** Pencil of the change actions. 22 x 22 dp. */
    val Pencil: ImageVector by lazy {
        strokeIcon("Pencil", 22f, 22f, 2.2f, "M14.6 3.4L18.6 7.4L7.4 18.6L2.4 19.6L3.4 14.6ZM12 6L16 10")
    }

    /** Bin of the remove actions. 20 x 22 dp. */
    val Trash: ImageVector by lazy {
        strokeIcon("Trash", 20f, 22f, 2.2f, "M1.6 5.2H18.4M7 5.2V2.4H13V5.2M3.6 5.2L4.7 20H15.3L16.4 5.2M8 9.2V16M12 9.2V16")
    }

    /** Cross of the close actions (end a selection). 20 x 20 dp. */
    val Close: ImageVector by lazy { strokeIcon("Close", 20f, 20f, 2.4f, "M3.4 3.4L16.6 16.6M16.6 3.4L3.4 16.6") }

    /** Circled i of the details actions. 22 x 22 dp. */
    val Info: ImageVector by lazy {
        strokeIcon("Info", 22f, 22f, 2f, "M11 1.6A9.4 9.4 0 1 1 10.99 1.6ZM11 10.2V16.2M11 6.5V6.6")
    }

    /** Three linked dots of the share actions. 22 x 22 dp. */
    val Share: ImageVector by lazy {
        strokeIcon(
            "Share",
            22f,
            22f,
            2f,
            "M17 1.6A2.8 2.8 0 1 1 16.99 1.6ZM5 8.2A2.8 2.8 0 1 1 4.99 8.2ZM17 14.8A2.8 2.8 0 1 1 16.99 14.8Z" +
                "M7.5 9.7L14.5 5.7M7.5 12.3L14.5 16.3",
        )
    }

    /** Arrow into a tray of the save-to-phone actions. 22 x 22 dp. */
    val Download: ImageVector by lazy {
        strokeIcon("Download", 22f, 22f, 2.2f, "M11 2.2V14.2M6 9.4L11 14.4L16 9.4M3 16.8V19Q3 20.2 4.2 20.2H17.8Q19 20.2 19 19V16.8")
    }

    /** Rounded play triangle (start, run). 18 x 20 dp. */
    val Play: ImageVector by lazy {
        ImageVector.Builder("Play", 18.dp, 20.dp, 18f, 20f, autoMirror = true).apply {
            addPath(
                pathData = addPathNodes("M2 2.6Q2 0.4 4 1.5L16.2 8.3Q18 9.3 16.2 10.3L4 17.1Q2 18.2 2 16Z"),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    /** Tick of the installed labels and the plan bullets. 18 x 14 dp. */
    val Check: ImageVector by lazy { strokeIcon("Check", 18f, 14f, 2.6f, "M1.6 7.4L6.4 12.2L16.4 1.8") }

    /** Download arrow of the transfer rates (tint it green). 22 x 26 dp. */
    val ArrowDown: ImageVector by lazy {
        strokeIcon("ArrowDown", 22f, 26f, 3.2f, "M11 1.8V24M2.2 15.2L11 24L19.8 15.2")
    }

    /** Upload arrow of the transfer rates (tint it red). 22 x 26 dp. */
    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp", 22f, 26f, 3.2f, "M11 24.2V2M2.2 10.8L11 2L19.8 10.8")
    }

    /** Small filled triangle of the drop-down filters. 14 x 9 dp. */
    val DropDown: ImageVector by lazy {
        ImageVector.Builder("DropDown", 14.dp, 9.dp, 14f, 9f).apply {
            addPath(
                pathData = addPathNodes("M1 0.6H13Q14 0.6 13.4 1.4L7.7 8.2Q7 9 6.3 8.2L0.6 1.4Q0 0.6 1 0.6Z"),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    private fun strokeIcon(name: String, w: Float, h: Float, width: Float, path: String, mirror: Boolean = false): ImageVector =
        ImageVector.Builder(name, w.dp, h.dp, w, h, autoMirror = mirror).apply {
            addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    private fun symbol(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 960f, 960f).apply {
            addGroup(translationY = 960f)
            addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            clearGroup()
        }.build()
}
