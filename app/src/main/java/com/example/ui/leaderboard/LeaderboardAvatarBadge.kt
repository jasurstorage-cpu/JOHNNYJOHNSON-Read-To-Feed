package com.example.ui.leaderboard

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.LeaderboardPreferences
import com.example.ui.theme.festiveGoldColor

val LeaderboardEmblemInk = Color(0xFFE8E0CC)

@Immutable
data class LeaderboardAvatarColorSpec(
    val index: Int,
    val color: Color,
    @param:StringRes val nameRes: Int
)

@Immutable
data class LeaderboardAvatarIconSpec(
    val index: Int,
    @param:StringRes val descriptionRes: Int
)

val LeaderboardAvatarColors: List<LeaderboardAvatarColorSpec> = listOf(
    LeaderboardAvatarColorSpec(0, Color(0xFFA65D43), R.string.leaderboard_color_terracotta),
    LeaderboardAvatarColorSpec(1, Color(0xFF5E7361), R.string.leaderboard_color_sage),
    LeaderboardAvatarColorSpec(2, Color(0xFFB5894C), R.string.leaderboard_color_ochre),
    LeaderboardAvatarColorSpec(3, Color(0xFF4F5D73), R.string.leaderboard_color_indigo),
    LeaderboardAvatarColorSpec(4, Color(0xFF7A4E58), R.string.leaderboard_color_plum),
    LeaderboardAvatarColorSpec(5, Color(0xFF5C564E), R.string.leaderboard_color_warm_stone)
)

val LeaderboardAvatarIcons: List<LeaderboardAvatarIconSpec> = listOf(
    LeaderboardAvatarIconSpec(0, R.string.leaderboard_emblem_bunny),
    LeaderboardAvatarIconSpec(1, R.string.leaderboard_emblem_stamp),
    LeaderboardAvatarIconSpec(2, R.string.leaderboard_emblem_carrot),
    LeaderboardAvatarIconSpec(3, R.string.leaderboard_emblem_book),
    LeaderboardAvatarIconSpec(4, R.string.leaderboard_emblem_pen),
    LeaderboardAvatarIconSpec(5, R.string.leaderboard_emblem_moon)
)

fun leaderboardBadgeColor(colorIndex: Int): Color {
    val safeIndex = LeaderboardPreferences.clampAvatarIndex(colorIndex)
    return LeaderboardAvatarColors[safeIndex].color
}

/**
 * Pure Compose Canvas circular editorial emblem badge (`34.dp`–`92.dp+`).
 * Uses 6 earthy colors, `#E8E0CC` ink, a `1.5.dp` concentric inner ring,
 * and 6 custom vector emblems with zero raster assets or network calls.
 */
@Composable
fun LeaderboardAvatarBadge(
    iconIndex: Int,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    hasGoldenRing: Boolean = false,
    contentDescription: String? = null
) {
    val safeIcon = LeaderboardPreferences.clampAvatarIndex(iconIndex)
    val safeColor = LeaderboardPreferences.clampAvatarIndex(colorIndex)
    val badgeBgColor = LeaderboardAvatarColors[safeColor].color
    val goldenRingColor = if (hasGoldenRing) festiveGoldColor() else Color.Transparent

    // Reuse Path allocations across cache rebuilds to avoid GC churn during LazyColumn scrolling.
    val primaryPath = remember { Path() }
    val secondaryPath = remember { Path() }

    val semanticModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = semanticModifier.size(size)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val diameter = this.size.minDimension
                    val radius = diameter / 2f
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val unit = diameter / 100f
                    val originX = center.x - diameter / 2f
                    val originY = center.y - diameter / 2f

                    fun x(v: Float) = originX + v * unit
                    fun y(v: Float) = originY + v * unit

                    val scale = (diameter / 34.dp.toPx()).coerceAtLeast(0.5f)
                    val goldStrokePx = (1.5.dp.toPx() * scale).coerceIn(1.0.dp.toPx(), 2.4.dp.toPx())
                    val innerRingStrokePx = (1.5.dp.toPx() * scale).coerceIn(0.85.dp.toPx(), 2.2.dp.toPx())
                    val ringGapPx = (1.25.dp.toPx() * scale).coerceAtLeast(1.0.dp.toPx())
                    val innerRingRadius = if (hasGoldenRing) {
                        (radius - goldStrokePx - ringGapPx - innerRingStrokePx / 2f).coerceAtLeast(1f)
                    } else {
                        (radius * 0.855f).coerceAtLeast(1f)
                    }
                    val goldRingRadius = (radius - goldStrokePx / 2f).coerceAtLeast(1f)

                    val innerRingStroke = Stroke(width = innerRingStrokePx)
                    val goldRingStroke = if (hasGoldenRing) Stroke(width = goldStrokePx) else null

                    when (safeIcon) {
                        0 -> {
                            populateRunningBunnyPaths(::x, ::y, primaryPath, secondaryPath)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawPath(path = primaryPath, color = LeaderboardEmblemInk)
                                drawPath(path = secondaryPath, color = LeaderboardEmblemInk)
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }

                        1 -> {
                            val frameStroke = Stroke(width = 2.8f * unit, join = StrokeJoin.Round)
                            val frameTopLeft = Offset(x(25f), y(25f))
                            val frameSize = Size(50f * unit, 50f * unit)
                            val frameCorner = CornerRadius(3.4f * unit, 3.4f * unit)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawRoundRect(
                                    color = LeaderboardEmblemInk,
                                    topLeft = frameTopLeft,
                                    size = frameSize,
                                    cornerRadius = frameCorner,
                                    style = frameStroke
                                )
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }

                        2 -> {
                            populateCarrotPaths(::x, ::y, primaryPath, secondaryPath)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawPath(path = secondaryPath, color = LeaderboardEmblemInk)
                                drawPath(path = primaryPath, color = LeaderboardEmblemInk)
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }

                        3 -> {
                            val strokeStyle = Stroke(
                                width = 2.8f * unit,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            populateOpenBookPaths(::x, ::y, primaryPath, secondaryPath)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawPath(path = primaryPath, color = LeaderboardEmblemInk, style = strokeStyle)
                                drawPath(path = secondaryPath, color = LeaderboardEmblemInk, style = strokeStyle)
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }

                        4 -> {
                            val mainStroke = Stroke(
                                width = 2.8f * unit,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            val accentStroke = Stroke(
                                width = 2.0f * unit,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            val collarTopLeft = Offset(x(38.5f), y(67.5f))
                            val collarSize = Size(23.0f * unit, 7.6f * unit)
                            val collarCorner = CornerRadius(2.0f * unit, 2.0f * unit)
                            val tipCenter = Offset(x(50.0f), y(24.2f))
                            val tipRadius = 3.2f * unit
                            val breatherCenter = Offset(x(50.0f), y(50.8f))
                            val breatherRadius = 2.9f * unit
                            val slitStart = Offset(x(50.0f), y(47.8f))
                            val slitEnd = Offset(x(50.0f), y(27.2f))
                            val slitStrokeWidth = 2.4f * unit
                            populateFountainPenPaths(::x, ::y, primaryPath, secondaryPath)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawRoundRect(
                                    color = LeaderboardEmblemInk,
                                    topLeft = collarTopLeft,
                                    size = collarSize,
                                    cornerRadius = collarCorner,
                                    style = mainStroke
                                )
                                drawPath(path = primaryPath, color = LeaderboardEmblemInk, style = mainStroke)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = tipRadius,
                                    center = tipCenter,
                                    style = mainStroke
                                )
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = breatherRadius,
                                    center = breatherCenter,
                                    style = mainStroke
                                )
                                drawLine(
                                    color = LeaderboardEmblemInk,
                                    start = slitStart,
                                    end = slitEnd,
                                    strokeWidth = slitStrokeWidth,
                                    cap = StrokeCap.Round
                                )
                                drawPath(path = secondaryPath, color = LeaderboardEmblemInk, style = accentStroke)
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }

                        else -> {
                            val strokeStyle = Stroke(
                                width = 2.8f * unit,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            populateCrescentMoonPaths(::x, ::y, primaryPath, secondaryPath)
                            onDrawBehind {
                                drawCircle(color = badgeBgColor, radius = radius, center = center)
                                drawCircle(
                                    color = LeaderboardEmblemInk,
                                    radius = innerRingRadius,
                                    center = center,
                                    style = innerRingStroke
                                )
                                drawPath(path = primaryPath, color = LeaderboardEmblemInk, style = strokeStyle)
                                drawPath(path = secondaryPath, color = LeaderboardEmblemInk, style = strokeStyle)
                                if (goldRingStroke != null) {
                                    drawCircle(
                                        color = goldenRingColor,
                                        radius = goldRingRadius,
                                        center = center,
                                        style = goldRingStroke
                                    )
                                }
                            }
                        }
                    }
                }
        )

        if (safeIcon == 1) {
            val glyphFactor = if (size <= 28.dp) 0.25f else 0.24f
            val glyphFontSize = with(LocalDensity.current) { (size * glyphFactor).toSp() }
            @Suppress("DEPRECATION")
            BasicText(
                text = "독서",
                style = TextStyle(
                    color = LeaderboardEmblemInk,
                    fontSize = glyphFontSize,
                    lineHeight = glyphFontSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

private inline fun populateRunningBunnyPaths(
    x: (Float) -> Float,
    y: (Float) -> Float,
    bodyPath: Path,
    hindLegPath: Path
) {
    // Main leaping bunny silhouette facing right (head, swept ears, forelegs, arched back, tail, outer hind leg)
    bodyPath.reset()
    bodyPath.apply {
        // Start at base of ears / crown of head
        moveTo(x(59.5f), y(40.5f))
        // Upper swept-back ear
        cubicTo(x(54.5f), y(33.5f), x(48.0f), y(29.8f), x(46.2f), y(31.2f))
        cubicTo(x(44.8f), y(32.3f), x(50.2f), y(37.2f), x(55.5f), y(41.5f))
        // Lower tucked ear behind
        cubicTo(x(50.2f), y(36.2f), x(45.2f), y(33.2f), x(43.6f), y(34.5f))
        cubicTo(x(42.2f), y(35.8f), x(47.8f), y(40.2f), x(53.2f), y(43.2f))
        // Arched spine sweeping back toward fluffy short tail
        cubicTo(x(45.0f), y(42.2f), x(38.2f), y(42.8f), x(34.2f), y(45.2f))
        // Fluffy upturned tail tuft
        cubicTo(x(33.2f), y(42.6f), x(31.4f), y(41.0f), x(29.8f), y(42.0f))
        cubicTo(x(28.5f), y(42.8f), x(29.2f), y(45.6f), x(31.4f), y(47.2f))
        // Rump curving into leaping upper hind thigh & foot stretched back-left
        cubicTo(x(29.6f), y(50.2f), x(29.2f), y(53.8f), x(26.5f), y(56.5f))
        cubicTo(x(23.5f), y(59.4f), x(19.6f), y(61.5f), x(19.8f), y(63.2f))
        cubicTo(x(20.0f), y(64.6f), x(23.5f), y(63.4f), x(28.4f), y(60.5f))
        cubicTo(x(32.5f), y(58.0f), x(35.2f), y(56.6f), x(38.8f), y(56.5f))
        // Slim belly arch forward to chest
        cubicTo(x(46.2f), y(56.4f), x(52.5f), y(58.8f), x(57.8f), y(59.2f))
        // Lower leaping foreleg
        cubicTo(x(62.2f), y(62.4f), x(67.2f), y(66.2f), x(71.5f), y(67.8f))
        cubicTo(x(73.2f), y(68.4f), x(74.2f), y(67.0f), x(72.5f), y(65.2f))
        cubicTo(x(69.5f), y(62.2f), x(66.5f), y(60.0f), x(64.2f), y(58.2f))
        // Upper reaching foreleg
        cubicTo(x(68.5f), y(59.6f), x(73.2f), y(61.5f), x(76.6f), y(61.8f))
        cubicTo(x(78.2f), y(62.0f), x(78.5f), y(60.2f), x(76.4f), y(59.0f))
        cubicTo(x(72.5f), y(56.8f), x(67.5f), y(54.8f), x(64.5f), y(52.5f))
        // Throat, chin & softly rounded face profile facing right
        cubicTo(x(67.8f), y(51.6f), x(70.5f), y(49.5f), x(71.2f), y(47.2f))
        cubicTo(x(71.8f), y(45.2f), x(69.5f), y(42.2f), x(65.8f), y(41.0f))
        cubicTo(x(63.8f), y(40.4f), x(61.5f), y(40.4f), x(59.5f), y(40.5f))
        close()
    }

    // Tucked second hind leg separated by a crisp editorial negative gap
    hindLegPath.reset()
    hindLegPath.apply {
        moveTo(x(41.8f), y(58.6f))
        cubicTo(x(37.5f), y(58.5f), x(34.2f), y(59.6f), x(30.2f), y(62.4f))
        cubicTo(x(26.8f), y(64.8f), x(23.5f), y(67.0f), x(24.0f), y(68.6f))
        cubicTo(x(24.6f), y(70.0f), x(28.2f), y(67.8f), x(31.8f), y(64.8f))
        cubicTo(x(35.8f), y(61.6f), x(39.4f), y(60.6f), x(43.2f), y(60.6f))
        cubicTo(x(44.2f), y(60.6f), x(43.8f), y(58.6f), x(41.8f), y(58.6f))
        close()
    }
}

private inline fun populateCarrotPaths(
    x: (Float) -> Float,
    y: (Float) -> Float,
    carrotPath: Path,
    leavesPath: Path
) {
    // Three splayed wedge leaves at top
    leavesPath.reset()
    leavesPath.apply {
        // Left leaf
        moveTo(x(44.5f), y(32.8f))
        lineTo(x(39.0f), y(24.6f))
        lineTo(x(43.2f), y(22.6f))
        lineTo(x(47.2f), y(32.8f))
        close()
        // Center tallest leaf
        moveTo(x(48.0f), y(32.8f))
        lineTo(x(47.4f), y(21.2f))
        lineTo(x(53.4f), y(19.2f))
        lineTo(x(51.8f), y(32.8f))
        close()
        // Right leaf
        moveTo(x(52.8f), y(32.8f))
        lineTo(x(57.4f), y(23.5f))
        lineTo(x(61.2f), y(25.8f))
        lineTo(x(55.4f), y(32.8f))
        close()
    }

    // Minimalist carrot body with alternating side wedge notches
    carrotPath.reset()
    carrotPath.apply {
        moveTo(x(38.2f), y(43.5f))
        // Domed top shoulder
        cubicTo(x(38.2f), y(37.0f), x(43.0f), y(35.0f), x(50.0f), y(35.0f))
        cubicTo(x(57.0f), y(35.0f), x(61.8f), y(37.0f), x(61.8f), y(43.5f))
        // Right flank down to 1st right notch
        lineTo(x(60.3f), y(50.5f))
        lineTo(x(53.8f), y(51.4f))
        lineTo(x(59.9f), y(52.7f))
        // Right flank down to 2nd right notch
        lineTo(x(57.2f), y(64.5f))
        lineTo(x(52.6f), y(65.2f))
        lineTo(x(56.6f), y(66.5f))
        // Taper smoothly to rounded bottom tip
        lineTo(x(52.8f), y(77.2f))
        cubicTo(x(51.6f), y(80.6f), x(48.4f), y(80.6f), x(47.2f), y(77.2f))
        // Left flank up to 2nd left notch
        lineTo(x(43.5f), y(62.8f))
        lineTo(x(48.2f), y(61.8f))
        lineTo(x(43.0f), y(60.5f))
        // Left flank up to 1st left notch
        lineTo(x(39.8f), y(47.5f))
        lineTo(x(46.2f), y(46.4f))
        lineTo(x(39.4f), y(45.2f))
        close()
    }
}

private inline fun populateOpenBookPaths(
    x: (Float) -> Float,
    y: (Float) -> Float,
    pagesPath: Path,
    coverPath: Path
) {
    // Inner pages & central spine
    pagesPath.reset()
    pagesPath.apply {
        // Left inner page
        moveTo(x(50.0f), y(38.0f))
        quadraticTo(x(41.5f), y(32.5f), x(30.5f), y(33.8f))
        lineTo(x(30.5f), y(61.8f))
        quadraticTo(x(41.5f), y(60.8f), x(50.0f), y(65.8f))
        // Right inner page
        moveTo(x(50.0f), y(38.0f))
        quadraticTo(x(58.5f), y(32.5f), x(69.5f), y(33.8f))
        lineTo(x(69.5f), y(61.8f))
        quadraticTo(x(58.5f), y(60.8f), x(50.0f), y(65.8f))
        // Center spine
        moveTo(x(50.0f), y(38.0f))
        lineTo(x(50.0f), y(65.8f))
    }

    // Outer cover wrap & spine cradle at bottom
    coverPath.reset()
    coverPath.apply {
        moveTo(x(30.2f), y(37.8f))
        lineTo(x(26.5f), y(37.8f))
        quadraticTo(x(25.2f), y(37.8f), x(25.2f), y(39.4f))
        lineTo(x(25.2f), y(64.8f))
        quadraticTo(x(25.2f), y(66.4f), x(26.8f), y(66.4f))
        lineTo(x(45.5f), y(66.4f))
        lineTo(x(47.2f), y(68.8f))
        lineTo(x(52.8f), y(68.8f))
        lineTo(x(54.5f), y(66.4f))
        lineTo(x(73.2f), y(66.4f))
        quadraticTo(x(74.8f), y(66.4f), x(74.8f), y(64.8f))
        lineTo(x(74.8f), y(39.4f))
        quadraticTo(x(74.8f), y(37.8f), x(73.5f), y(37.8f))
        lineTo(x(69.8f), y(37.8f))
    }
}

private inline fun populateFountainPenPaths(
    x: (Float) -> Float,
    y: (Float) -> Float,
    nibPath: Path,
    detailPath: Path
) {
    // Nib shoulders + upper blades
    nibPath.reset()
    nibPath.apply {
        moveTo(x(40.8f), y(67.2f))
        cubicTo(x(40.5f), y(59.0f), x(37.8f), y(54.0f), x(34.2f), y(49.5f))
        cubicTo(x(39.8f), y(41.5f), x(44.8f), y(33.2f), x(48.2f), y(24.8f))
        moveTo(x(59.2f), y(67.2f))
        cubicTo(x(59.5f), y(59.0f), x(62.2f), y(54.0f), x(65.8f), y(49.5f))
        cubicTo(x(60.2f), y(41.5f), x(55.2f), y(33.2f), x(51.8f), y(24.8f))
    }

    // Editorial inner cheek accent ticks
    detailPath.reset()
    detailPath.apply {
        moveTo(x(45.5f), y(40.5f))
        lineTo(x(40.0f), y(49.5f))
        lineTo(x(42.2f), y(55.5f))
        moveTo(x(43.2f), y(59.2f))
        lineTo(x(44.2f), y(63.2f))

        moveTo(x(54.5f), y(40.5f))
        lineTo(x(60.0f), y(49.5f))
        lineTo(x(57.8f), y(55.5f))
        moveTo(x(56.8f), y(59.2f))
        lineTo(x(55.8f), y(63.2f))
    }
}

private inline fun populateCrescentMoonPaths(
    x: (Float) -> Float,
    y: (Float) -> Float,
    moonPath: Path,
    starPath: Path
) {
    // Crescent moon open toward top-right
    moonPath.reset()
    moonPath.apply {
        moveTo(x(51.5f), y(29.5f))
        cubicTo(x(37.5f), y(31.2f), x(29.5f), y(43.5f), x(32.5f), y(56.5f))
        cubicTo(x(35.8f), y(69.5f), x(51.5f), y(75.8f), x(64.8f), y(67.5f))
        cubicTo(x(67.2f), y(66.0f), x(69.5f), y(63.6f), x(70.6f), y(61.0f))
        cubicTo(x(61.0f), y(66.0f), x(48.8f), y(63.5f), x(43.8f), y(54.0f))
        cubicTo(x(39.2f), y(45.5f), x(42.5f), y(35.0f), x(51.5f), y(29.5f))
        close()
    }

    // 4-point diamond star in the open crescent curve
    val cx = 60.5f
    val cy = 43.0f
    val r = 7.4f
    val waist = 1.9f
    starPath.reset()
    starPath.apply {
        moveTo(x(cx), y(cy - r))
        quadraticTo(x(cx + waist), y(cy - waist), x(cx + r), y(cy))
        quadraticTo(x(cx + waist), y(cy + waist), x(cx), y(cy + r))
        quadraticTo(x(cx - waist), y(cy + waist), x(cx - r), y(cy))
        quadraticTo(x(cx - waist), y(cy - waist), x(cx), y(cy - r))
        close()
    }
}
