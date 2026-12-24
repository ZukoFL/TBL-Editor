package ua.tbleditor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Кольори з макета. */
object C {
    val Bg = Color(0xFF121418)
    val Surface = Color(0xFF1C1F25)
    val Surface2 = Color(0xFF252931)
    val Line = Color(0xFF2E333C)
    val Line2 = Color(0xFF3A404A)
    val Text = Color(0xFFECEAE4)
    val Muted = Color(0xFFA3A9B3)
    val Faint = Color(0xFF6B717B)
    val Accent = Color(0xFFF2B84B)
    val OnAccent = Color(0xFF1A1406)
    val Err = Color(0xFFFF8A7A)
    val ErrBg = Color(0xFF2A1C1B)
    val ErrLine = Color(0xFF5A3530)
}

val Mono = FontFamily.Monospace

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent,
            onPrimary = C.OnAccent,
            secondaryContainer = C.Accent,
            onSecondaryContainer = C.OnAccent,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Surface,
            onSurface = C.Text,
            surfaceVariant = C.Surface2,
            onSurfaceVariant = C.Muted,
            surfaceContainerLow = C.Surface,
            surfaceContainer = C.Surface,
            surfaceContainerHigh = C.Surface2,
            surfaceContainerHighest = C.Surface2,
            outline = C.Line2,
            outlineVariant = C.Line,
            error = C.Err
        ),
        content = content
    )
}

private fun strokeIcon(name: String, vararg paths: String): ImageVector {
    val b = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f
    )
    for (p in paths) {
        b.addPath(
            pathData = addPathNodes(p),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return b.build()
}

/** Іконки, яких немає в стандартному наборі. */
object AppIcons {
    val Undo by lazy { strokeIcon("undo", "M9 14L4 9l5-5", "M4 9h10a6 6 0 0 1 0 12h-3") }
    val Save by lazy {
        strokeIcon(
            "save",
            "M5 3h11l3 3v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M7 3v5h8V3M7 21v-7h10v7"
        )
    }
    val Folder by lazy { strokeIcon("folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z") }
    val Drag by lazy { strokeIcon("drag", "M5 9h14M5 15h14") }
    val Fill by lazy { strokeIcon("fill", "M4 6h10M4 12h16M4 18h7", "M17 16l2 2 3-4") }
}
