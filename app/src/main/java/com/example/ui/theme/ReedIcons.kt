package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight custom 24dp vector icons replacing `material-icons-extended`
 * so the APK avoids bundling thousands of unused vector classes.
 */
object ReedIcons {

    val BookmarkBorder: ImageVector by lazy {
        icon24("ReedBookmarkBorder") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                horizontalLineTo(7f)
                curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
                verticalLineTo(21f)
                lineTo(12f, 18f)
                lineTo(19f, 21f)
                verticalLineTo(5f)
                curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
                close()
                moveTo(17f, 18f)
                lineTo(12f, 15.82f)
                lineTo(7f, 18f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(18f)
                close()
            }
        }
    }

    val BookmarkAdd: ImageVector by lazy {
        icon24("ReedBookmarkAdd") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 11f)
                verticalLineTo(21f)
                lineTo(12f, 18.8f)
                lineTo(7f, 21f)
                verticalLineTo(5f)
                curveTo(7f, 3.9f, 7.9f, 3f, 9f, 3f)
                horizontalLineTo(13f)
                verticalLineTo(5f)
                horizontalLineTo(9f)
                verticalLineTo(17.97f)
                lineTo(12f, 16.65f)
                lineTo(15f, 17.97f)
                verticalLineTo(11f)
                horizontalLineTo(17f)
                close()
                moveTo(21f, 7f)
                horizontalLineTo(19f)
                verticalLineTo(9f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(15f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(19f)
                verticalLineTo(5f)
                horizontalLineTo(21f)
                verticalLineTo(7f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        icon24("ReedHistory") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 3f)
                curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f)
                lineTo(4.89f, 15.89f)
                lineTo(4.96f, 16.03f)
                lineTo(9f, 12f)
                horizontalLineTo(6f)
                curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                curveTo(16.87f, 5f, 20f, 8.13f, 20f, 12f)
                curveTo(20f, 15.87f, 16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f)
                curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
                curveTo(22f, 7.03f, 17.97f, 3f, 13f, 3f)
                close()
                moveTo(12f, 8f)
                verticalLineTo(13f)
                lineTo(16.28f, 15.54f)
                lineTo(17f, 14.33f)
                lineTo(13.5f, 12.25f)
                verticalLineTo(8f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val AutoAwesome: ImageVector by lazy {
        icon24("ReedAutoAwesome") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 9f)
                lineTo(20.25f, 6.25f)
                lineTo(23f, 5f)
                lineTo(20.25f, 3.75f)
                lineTo(19f, 1f)
                lineTo(17.75f, 3.75f)
                lineTo(15f, 5f)
                lineTo(17.75f, 6.25f)
                lineTo(19f, 9f)
                close()
                moveTo(11.5f, 9.5f)
                lineTo(9f, 4f)
                lineTo(6.5f, 9.5f)
                lineTo(1f, 12f)
                lineTo(6.5f, 14.5f)
                lineTo(9f, 20f)
                lineTo(11.5f, 14.5f)
                lineTo(17f, 12f)
                lineTo(11.5f, 9.5f)
                close()
                moveTo(19f, 15f)
                lineTo(17.75f, 17.75f)
                lineTo(15f, 19f)
                lineTo(17.75f, 20.25f)
                lineTo(19f, 23f)
                lineTo(20.25f, 20.25f)
                lineTo(23f, 19f)
                lineTo(20.25f, 17.75f)
                lineTo(19f, 15f)
                close()
            }
        }
    }

    val BorderColor: ImageVector by lazy {
        icon24("ReedBorderColor") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.81f, 8.94f)
                lineTo(13.06f, 5.19f)
                lineTo(4f, 14.25f)
                verticalLineTo(18f)
                horizontalLineTo(7.75f)
                lineTo(16.81f, 8.94f)
                close()
                moveTo(19.71f, 6.04f)
                curveTo(20.1f, 5.65f, 20.1f, 5.02f, 19.71f, 4.63f)
                lineTo(17.37f, 2.29f)
                curveTo(16.98f, 1.9f, 16.35f, 1.9f, 15.96f, 2.29f)
                lineTo(14.13f, 4.12f)
                lineTo(17.88f, 7.87f)
                lineTo(19.71f, 6.04f)
                close()
                moveTo(2f, 20f)
                horizontalLineTo(22f)
                verticalLineTo(22f)
                horizontalLineTo(2f)
                verticalLineTo(20f)
                close()
            }
        }
    }

    val ContentCopy: ImageVector by lazy {
        icon24("ReedContentCopy") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 1f)
                horizontalLineTo(4f)
                curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
                verticalLineTo(17f)
                horizontalLineTo(4f)
                verticalLineTo(3f)
                horizontalLineTo(16f)
                verticalLineTo(1f)
                close()
                moveTo(19f, 5f)
                horizontalLineTo(8f)
                curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
                verticalLineTo(21f)
                curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f)
                horizontalLineTo(19f)
                curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f)
                verticalLineTo(7f)
                curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
                close()
                moveTo(19f, 21f)
                horizontalLineTo(8f)
                verticalLineTo(7f)
                horizontalLineTo(19f)
                verticalLineTo(21f)
                close()
            }
        }
    }

    val FileDownload: ImageVector by lazy {
        icon24("ReedFileDownload") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 9f)
                horizontalLineTo(15f)
                verticalLineTo(3f)
                horizontalLineTo(9f)
                verticalLineTo(9f)
                horizontalLineTo(5f)
                lineTo(12f, 16f)
                lineTo(19f, 9f)
                close()
                moveTo(5f, 18f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(5f)
                close()
            }
        }
    }

    val FileUpload: ImageVector by lazy {
        icon24("ReedFileUpload") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 16f)
                horizontalLineTo(15f)
                verticalLineTo(10f)
                horizontalLineTo(19f)
                lineTo(12f, 3f)
                lineTo(5f, 10f)
                horizontalLineTo(9f)
                verticalLineTo(16f)
                close()
                moveTo(5f, 18f)
                horizontalLineTo(19f)
                verticalLineTo(20f)
                horizontalLineTo(5f)
                verticalLineTo(18f)
                close()
            }
        }
    }

    val Schedule: ImageVector by lazy {
        icon24("ReedSchedule") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.99f, 2f)
                curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
                curveTo(2f, 17.52f, 6.47f, 22f, 11.99f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                curveTo(22f, 6.48f, 17.52f, 2f, 11.99f, 2f)
                close()
                moveTo(12f, 20f)
                curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                close()
                moveTo(12.5f, 7f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                lineTo(16.25f, 16.15f)
                lineTo(17f, 14.92f)
                lineTo(12.5f, 12.25f)
                verticalLineTo(7f)
                close()
            }
        }
    }

    val Visibility: ImageVector by lazy {
        icon24("ReedVisibility") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 4.5f)
                curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                curveTo(17f, 19.5f, 21.27f, 16.39f, 23f, 12f)
                curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
                close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                curveTo(7f, 9.24f, 9.24f, 7f, 12f, 7f)
                curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
                curveTo(17f, 14.76f, 14.76f, 17f, 12f, 17f)
                close()
                moveTo(12f, 9f)
                curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
                curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f)
                curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
                curveTo(15f, 10.34f, 13.66f, 9f, 12f, 9f)
                close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon24("ReedVisibilityOff") {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd
            ) {
                moveTo(12f, 7f)
                curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
                curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f)
                lineTo(19.56f, 16.75f)
                curveTo(21.07f, 15.49f, 22.26f, 13.86f, 23f, 12f)
                curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
                curveTo(10.6f, 4.5f, 9.26f, 4.75f, 8.02f, 5.2f)
                lineTo(10.17f, 7.35f)
                curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f)
                close()
                moveTo(2f, 4.27f)
                lineTo(4.28f, 6.55f)
                lineTo(4.74f, 7.01f)
                curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f)
                lineTo(16.8f, 19.08f)
                lineTo(19.73f, 22f)
                lineTo(21f, 20.73f)
                lineTo(3.27f, 3f)
                lineTo(2f, 4.27f)
                close()
                moveTo(7.53f, 9.8f)
                lineTo(9.08f, 11.35f)
                curveTo(9.03f, 11.56f, 9f, 11.78f, 9f, 12f)
                curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f)
                curveTo(12.22f, 15f, 12.44f, 14.97f, 12.65f, 14.92f)
                lineTo(14.2f, 16.47f)
                curveTo(13.53f, 16.8f, 12.79f, 17f, 12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                curveTo(7f, 11.21f, 7.2f, 10.47f, 7.53f, 9.8f)
                close()
            }
        }
    }

    val MenuBook: ImageVector by lazy {
        icon24("ReedMenuBook") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 5f)
                curveTo(19.89f, 4.65f, 18.67f, 4.5f, 17.5f, 4.5f)
                curveTo(15.55f, 4.5f, 13.45f, 4.9f, 12f, 6f)
                curveTo(10.55f, 4.9f, 8.45f, 4.5f, 6.5f, 4.5f)
                curveTo(4.55f, 4.5f, 2.45f, 4.9f, 1f, 6f)
                verticalLineTo(20.65f)
                curveTo(1f, 20.9f, 1.25f, 21.15f, 1.5f, 21.15f)
                curveTo(1.6f, 21.15f, 1.65f, 21.1f, 1.75f, 21.1f)
                curveTo(3.1f, 20.45f, 5.05f, 20f, 6.5f, 20f)
                curveTo(8.45f, 20f, 10.55f, 20.4f, 12f, 21.5f)
                curveTo(13.35f, 20.65f, 15.8f, 20f, 17.5f, 20f)
                curveTo(19.15f, 20f, 20.85f, 20.3f, 22.25f, 21.05f)
                curveTo(22.35f, 21.1f, 22.4f, 21.1f, 22.5f, 21.1f)
                curveTo(22.75f, 21.1f, 23f, 20.85f, 23f, 20.6f)
                verticalLineTo(6f)
                curveTo(22.4f, 5.55f, 21.75f, 5.25f, 21f, 5f)
                close()
                moveTo(21f, 18.5f)
                curveTo(19.9f, 18.15f, 18.7f, 18f, 17.5f, 18f)
                curveTo(15.8f, 18f, 13.35f, 18.65f, 12f, 19.5f)
                verticalLineTo(8f)
                curveTo(13.35f, 7.15f, 15.8f, 6.5f, 17.5f, 6.5f)
                curveTo(18.7f, 6.5f, 19.9f, 6.65f, 21f, 7f)
                verticalLineTo(18.5f)
                close()
            }
        }
    }

    val EmojiEvents: ImageVector by lazy {
        icon24("ReedEmojiEvents") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(7f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
                verticalLineTo(8f)
                curveTo(3f, 10.55f, 4.92f, 12.63f, 7.39f, 12.94f)
                curveTo(8.02f, 14.44f, 9.37f, 15.57f, 11f, 15.9f)
                verticalLineTo(19f)
                horizontalLineTo(7f)
                verticalLineTo(21f)
                horizontalLineTo(17f)
                verticalLineTo(19f)
                horizontalLineTo(13f)
                verticalLineTo(15.9f)
                curveTo(14.63f, 15.57f, 15.98f, 14.44f, 16.61f, 12.94f)
                curveTo(19.08f, 12.63f, 21f, 10.55f, 21f, 8f)
                verticalLineTo(7f)
                curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
                close()
                moveTo(5f, 8f)
                verticalLineTo(7f)
                horizontalLineTo(7f)
                verticalLineTo(10.82f)
                curveTo(5.84f, 10.4f, 5f, 9.3f, 5f, 8f)
                close()
                moveTo(12f, 14f)
                curveTo(10.35f, 14f, 9f, 12.65f, 9f, 11f)
                verticalLineTo(5f)
                horizontalLineTo(15f)
                verticalLineTo(11f)
                curveTo(15f, 12.65f, 13.65f, 14f, 12f, 14f)
                close()
                moveTo(19f, 8f)
                curveTo(19f, 9.3f, 18.16f, 10.4f, 17f, 10.82f)
                verticalLineTo(7f)
                horizontalLineTo(19f)
                verticalLineTo(8f)
                close()
            }
        }
    }

    val CalendarToday: ImageVector by lazy {
        icon24("ReedCalendarToday") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 3f)
                horizontalLineTo(19f)
                verticalLineTo(1f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(7f)
                verticalLineTo(1f)
                horizontalLineTo(5f)
                verticalLineTo(3f)
                horizontalLineTo(4f)
                curveTo(2.9f, 3f, 2f, 3.9f, 2f, 5f)
                verticalLineTo(21f)
                curveTo(2f, 22.1f, 2.9f, 23f, 4f, 23f)
                horizontalLineTo(20f)
                curveTo(21.1f, 23f, 22f, 22.1f, 22f, 21f)
                verticalLineTo(5f)
                curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f)
                close()
                moveTo(20f, 21f)
                horizontalLineTo(4f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
                verticalLineTo(21f)
                close()
            }
        }
    }

    val AdminShield: ImageVector by lazy {
        icon24("ReedAdminShield") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.5f)
                lineTo(4.5f, 5.75f)
                verticalLineTo(11.4f)
                curveTo(4.5f, 16.3f, 7.7f, 20.6f, 12f, 21.9f)
                curveTo(16.3f, 20.6f, 19.5f, 16.3f, 19.5f, 11.4f)
                verticalLineTo(5.75f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.2f, 12.1f)
                lineTo(11.1f, 14f)
                lineTo(15f, 9.8f)
            }
        }
    }

    val Maintenance: ImageVector by lazy {
        icon24("ReedMaintenance") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.7f, 6.3f)
                arcToRelative(4.2f, 4.2f, 0f, false, false, -5.85f, 5.5f)
                lineTo(4.2f, 16.45f)
                arcToRelative(1.7f, 1.7f, 0f, true, false, 2.4f, 2.4f)
                lineTo(11.25f, 14.2f)
                arcToRelative(4.2f, 4.2f, 0f, false, false, 5.5f, -5.85f)
                lineTo(14.3f, 10.8f)
                lineTo(12.2f, 8.7f)
                close()
            }
        }
    }

    val Campaign: ImageVector by lazy {
        icon24("ReedCampaign") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 13.5f)
                verticalLineTo(10.5f)
                curveTo(4f, 9.67f, 4.67f, 9f, 5.5f, 9f)
                horizontalLineTo(9f)
                lineTo(16.5f, 4.8f)
                verticalLineTo(19.2f)
                lineTo(9f, 15f)
                horizontalLineTo(5.5f)
                curveTo(4.67f, 15f, 4f, 14.33f, 4f, 13.5f)
                close()
                moveTo(7.2f, 15f)
                lineTo(8.5f, 20f)
                moveTo(19.5f, 9.5f)
                curveTo(20.4f, 10.8f, 20.4f, 13.2f, 19.5f, 14.5f)
            }
        }
    }

    val SystemUpdate: ImageVector by lazy {
        icon24("ReedSystemUpdate") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 16f)
                verticalLineTo(5f)
                moveTo(7.5f, 9.5f)
                lineTo(12f, 5f)
                lineTo(16.5f, 9.5f)
                moveTo(4.5f, 19.5f)
                horizontalLineTo(19.5f)
            }
        }
    }

    val Block: ImageVector by lazy {
        icon24("ReedBlock") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, true, false, 0f, 18f)
                arcToRelative(9f, 9f, 0f, true, false, 0f, -18f)
                close()
                moveTo(5.8f, 5.8f)
                lineTo(18.2f, 18.2f)
            }
        }
    }

    val DeleteOutline: ImageVector by lazy {
        icon24("ReedDeleteOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 7f)
                horizontalLineTo(19f)
                moveTo(9f, 7f)
                verticalLineTo(4.8f)
                curveTo(9f, 4.36f, 9.36f, 4f, 9.8f, 4f)
                horizontalLineTo(14.2f)
                curveTo(14.64f, 4f, 15f, 4.36f, 15f, 4.8f)
                verticalLineTo(7f)
                moveTo(7f, 7f)
                lineTo(8f, 19.2f)
                curveTo(8.05f, 19.77f, 8.53f, 20.2f, 9.1f, 20.2f)
                horizontalLineTo(14.9f)
                curveTo(15.47f, 20.2f, 15.95f, 19.77f, 16f, 19.2f)
                lineTo(17f, 7f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon24("ReedSearch") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.5f, 4f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, 0f, 13f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, 0f, -13f)
                close()
                moveTo(15.3f, 15.3f)
                lineTo(20f, 20f)
            }
        }
    }

    val PushPin: ImageVector by lazy {
        icon24("ReedPushPin") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4f)
                horizontalLineTo(15f)
                lineTo(14f, 10f)
                lineTo(17f, 13f)
                verticalLineTo(14.5f)
                horizontalLineTo(7f)
                verticalLineTo(13f)
                lineTo(10f, 10f)
                close()
                moveTo(12f, 14.5f)
                verticalLineTo(21f)
            }
        }
    }

    val PushPinFilled: ImageVector by lazy {
        icon24("ReedPushPinFilled") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 3.5f)
                horizontalLineTo(15f)
                lineTo(14.1f, 9.8f)
                lineTo(17.5f, 13f)
                verticalLineTo(15f)
                horizontalLineTo(12.9f)
                verticalLineTo(21f)
                horizontalLineTo(11.1f)
                verticalLineTo(15f)
                horizontalLineTo(6.5f)
                verticalLineTo(13f)
                lineTo(9.9f, 9.8f)
                close()
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon24("ReedChevronDown") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        icon24("ReedChevronUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 14.5f)
                lineTo(12f, 9f)
                lineTo(17.5f, 14.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon24("ReedCheck") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        icon24("ReedVolumeUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 9.5f)
                horizontalLineTo(8f)
                lineTo(12.5f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4.5f)
                close()
                moveTo(15.8f, 9.2f)
                curveTo(16.9f, 10.6f, 16.9f, 13.4f, 15.8f, 14.8f)
                moveTo(18.5f, 6.8f)
                curveTo(20.6f, 9.4f, 20.6f, 14.6f, 18.5f, 17.2f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        icon24("ReedUndo") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 7f)
                lineTo(4.5f, 11.2f)
                lineTo(9f, 15.4f)
                moveTo(5f, 11.2f)
                horizontalLineTo(14.5f)
                curveTo(17.5f, 11.2f, 19.5f, 13.2f, 19.5f, 16f)
                curveTo(19.5f, 17.4f, 19f, 18.6f, 18.1f, 19.4f)
            }
        }
    }

    val FlashcardDeck: ImageVector by lazy {
        icon24("ReedFlashcardDeck") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 4.5f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 4.5f, 19.5f, 5.4f, 19.5f, 6.5f)
                verticalLineTo(15f)
                moveTo(4.5f, 9.5f)
                curveTo(4.5f, 8.4f, 5.4f, 7.5f, 6.5f, 7.5f)
                horizontalLineTo(14.5f)
                curveTo(15.6f, 7.5f, 16.5f, 8.4f, 16.5f, 9.5f)
                verticalLineTo(18f)
                curveTo(16.5f, 19.1f, 15.6f, 20f, 14.5f, 20f)
                horizontalLineTo(6.5f)
                curveTo(5.4f, 20f, 4.5f, 19.1f, 4.5f, 18f)
                close()
            }
        }
    }

    private inline fun icon24(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}
