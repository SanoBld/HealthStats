package com.healthstats.app.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Springs for movement (bouncy) and for color/alpha (no bounce). */
fun <T> spatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.78f, stiffness = 420f)
fun <T> effectsSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1400f)

const val NavMillis = 340

/** Connected list look: big corners at the start and end of a group, small corners between items. */
fun groupedShape(index: Int, count: Int): Shape {
    val big = 20.dp
    val small = 6.dp
    val first = index == 0
    val last = index == count - 1
    return RoundedCornerShape(
        topStart = if (first) big else small,
        topEnd = if (first) big else small,
        bottomStart = if (last) big else small,
        bottomEnd = if (last) big else small,
    )
}
