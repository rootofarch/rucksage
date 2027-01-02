package app.rucksage.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Leaf symbol for the «Nature» tab (shape like Material «Eco», Apache-2.0). */
val LeafIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Leaf",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M6.05,8.05c-2.73,2.73 -2.73,7.15 -0.02,9.88c1.47,-3.4 4.09,-6.24 7.37,-7.93" +
                "c-2.78,2.34 -4.73,5.61 -5.39,9.32c2.6,1.23 5.8,0.78 7.95,-1.37C19.43,14.47 20,4 20,4" +
                "S9.53,4.57 6.05,8.05z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

/** Line symbols in the same style as the logo */
private fun line(name: String, path: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        pathData = addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()

val CameraIcon: ImageVector by lazy { line("Camera", "M4,8 H7.5 L9,5.5 H15 L16.5,8 H20 V19 H4 Z M12,10 A3.3,3.3 0 1 0 12,16.6 A3.3,3.3 0 1 0 12,10") }
val MapIcon: ImageVector by lazy { line("Map", "M4,6 L9.5,4 L14.5,6 L20,4 V18 L14.5,20 L9.5,18 L4,20 Z M9.5,4 V18 M14.5,6 V20") }
val BookIcon: ImageVector by lazy { line("Book", "M12,6 C10,4.5 6.5,4.5 4,5.2 V19 C6.5,18.3 10,18.3 12,19.8 C14,18.3 17.5,18.3 20,19 V5.2 C17.5,4.5 14,4.5 12,6 Z M12,6 V19.8") }
val ChatIcon: ImageVector by lazy { line("Chat", "M4,5 H20 V16 H11 L7,20 V16 H4 Z") }
val WarnIcon: ImageVector by lazy { line("Warning", "M12,4 L21,19.5 H3 Z M12,10 V14.5 M12,17 V17.1") }
