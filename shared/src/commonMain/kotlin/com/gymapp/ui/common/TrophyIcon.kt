package com.gymapp.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Outlined trophy drawn in the same style as the launcher icon's dumbbell: a single stroke with
 * round caps and joins. Drawn in black so `Icon(tint = …)` can recolor it.
 */
val TrophyIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Trophy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        // Cup
        moveTo(7f, 4f)
        horizontalLineTo(17f)
        verticalLineTo(9f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 7f, y1 = 9f)
        close()
        // Handles
        moveTo(7f, 6f)
        horizontalLineTo(4.5f)
        verticalLineTo(7.5f)
        arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 7.5f, y1 = 10.5f)
        moveTo(17f, 6f)
        horizontalLineTo(19.5f)
        verticalLineTo(7.5f)
        arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 16.5f, y1 = 10.5f)
        // Stem
        moveTo(12f, 14f)
        verticalLineTo(17f)
        // Base
        moveTo(9f, 17f)
        horizontalLineTo(15f)
        verticalLineTo(20f)
        horizontalLineTo(9f)
        close()
    }.build()
}
