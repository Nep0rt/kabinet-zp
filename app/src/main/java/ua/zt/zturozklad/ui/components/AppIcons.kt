package ua.zt.zturozklad.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Єдиний набір лінійних іконок (стиль Lucide, 24dp viewport, stroke 1.75) —
 * без емодзі і без зайвої ваги material-icons-extended.
 */
object AppIcons {

    private fun lineIcon(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero
            ) {
                block()
            }
        }.build()
    }

    val ChevronLeft: ImageVector by lazy {
        lineIcon("ChevronLeft") {
            moveTo(15f, 18f)
            lineTo(9f, 12f)
            lineTo(15f, 6f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        lineIcon("ChevronRight") {
            moveTo(9f, 18f)
            lineTo(15f, 12f)
            lineTo(9f, 6f)
        }
    }

    val ArrowLeft: ImageVector by lazy {
        lineIcon("ArrowLeft") {
            moveTo(19f, 12f)
            lineTo(5f, 12f)
            moveTo(12f, 19f)
            lineTo(5f, 12f)
            lineTo(12f, 5f)
        }
    }

    val Settings: ImageVector by lazy {
        lineIcon("Settings") {
            moveTo(4f, 6f); lineTo(10f, 6f)
            moveTo(14f, 6f); lineTo(20f, 6f)
            moveTo(12f, 4f); lineTo(12f, 8f)
            moveTo(4f, 12f); lineTo(14f, 12f)
            moveTo(18f, 12f); lineTo(20f, 12f)
            moveTo(16f, 10f); lineTo(16f, 14f)
            moveTo(4f, 18f); lineTo(7f, 18f)
            moveTo(11f, 18f); lineTo(20f, 18f)
            moveTo(9f, 16f); lineTo(9f, 20f)
        }
    }

    val Bell: ImageVector by lazy {
        lineIcon("Bell") {
            moveTo(6f, 8f)
            curveTo(6f, 4.7f, 8.7f, 2f, 12f, 2f)
            curveTo(15.3f, 2f, 18f, 4.7f, 18f, 8f)
            curveTo(18f, 13f, 20f, 15f, 20f, 15f)
            lineTo(4f, 15f)
            curveTo(4f, 15f, 6f, 13f, 6f, 8f)
            moveTo(10.3f, 19f)
            curveTo(10.7f, 19.7f, 11.3f, 20f, 12f, 20f)
            curveTo(12.7f, 20f, 13.3f, 19.7f, 13.7f, 19f)
        }
    }

    val Video: ImageVector by lazy {
        lineIcon("Video") {
            moveTo(23f, 7f)
            lineTo(16f, 12f)
            lineTo(23f, 17f)
            close()
            moveTo(3f, 5f)
            lineTo(14f, 5f)
            curveTo(15.1f, 5f, 16f, 5.9f, 16f, 7f)
            lineTo(16f, 17f)
            curveTo(16f, 18.1f, 15.1f, 19f, 14f, 19f)
            lineTo(3f, 19f)
            curveTo(1.9f, 19f, 1f, 18.1f, 1f, 17f)
            lineTo(1f, 7f)
            curveTo(1f, 5.9f, 1.9f, 5f, 3f, 5f)
            close()
        }
    }

    val ExternalLink: ImageVector by lazy {
        lineIcon("ExternalLink") {
            moveTo(15f, 3f); lineTo(21f, 3f); lineTo(21f, 9f)
            moveTo(10f, 14f); lineTo(21f, 3f)
            moveTo(18f, 13f); lineTo(18f, 19f)
            curveTo(18f, 20.1f, 17.1f, 21f, 16f, 21f)
            lineTo(5f, 21f)
            curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
            lineTo(3f, 8f)
            curveTo(3f, 6.9f, 3.9f, 6f, 5f, 6f)
            lineTo(11f, 6f)
        }
    }

    val User: ImageVector by lazy {
        lineIcon("User") {
            moveTo(19f, 21f)
            verticalLineTo(19f)
            curveTo(19f, 16.8f, 17.2f, 15f, 15f, 15f)
            lineTo(9f, 15f)
            curveTo(6.8f, 15f, 5f, 16.8f, 5f, 19f)
            verticalLineTo(21f)
            moveTo(16f, 7f)
            arcTo(4f, 4f, 0f, true, true, 8f, 7f)
            arcTo(4f, 4f, 0f, true, true, 16f, 7f)
        }
    }

    val MapPin: ImageVector by lazy {
        lineIcon("MapPin") {
            moveTo(20f, 10f)
            curveTo(20f, 15f, 12f, 21f, 12f, 21f)
            curveTo(12f, 21f, 4f, 15f, 4f, 10f)
            curveTo(4f, 5.6f, 7.6f, 2f, 12f, 2f)
            curveTo(16.4f, 2f, 20f, 5.6f, 20f, 10f)
            close()
            moveTo(14.5f, 10f)
            arcTo(2.5f, 2.5f, 0f, true, true, 9.5f, 10f)
            arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 10f)
        }
    }

    val Shield: ImageVector by lazy {
        lineIcon("Shield") {
            moveTo(12f, 22f)
            curveTo(12f, 22f, 20f, 18f, 20f, 12f)
            verticalLineTo(5f)
            lineTo(12f, 2f)
            lineTo(4f, 5f)
            verticalLineTo(12f)
            curveTo(4f, 18f, 12f, 22f, 12f, 22f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        lineIcon("Lock") {
            moveTo(5f, 11f)
            lineTo(19f, 11f)
            curveTo(20.1f, 11f, 21f, 11.9f, 21f, 13f)
            lineTo(21f, 19f)
            curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
            lineTo(5f, 21f)
            curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
            lineTo(3f, 13f)
            curveTo(3f, 11.9f, 3.9f, 11f, 5f, 11f)
            close()
            moveTo(7f, 11f)
            verticalLineTo(7f)
            curveTo(7f, 4.2f, 9.2f, 2f, 12f, 2f)
            curveTo(14.8f, 2f, 17f, 4.2f, 17f, 7f)
            verticalLineTo(11f)
        }
    }

    val Info: ImageVector by lazy {
        lineIcon("Info") {
            moveTo(22f, 12f)
            arcTo(10f, 10f, 0f, true, true, 2f, 12f)
            arcTo(10f, 10f, 0f, true, true, 22f, 12f)
            moveTo(12f, 16f); lineTo(12f, 12f)
            moveTo(12f, 8f); lineTo(12.01f, 8f)
        }
    }

    val Refresh: ImageVector by lazy {
        lineIcon("Refresh") {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 18.36f, 5.64f)
            moveTo(21f, 3f); lineTo(21f, 8f); lineTo(16f, 8f)
        }
    }

    val WifiOff: ImageVector by lazy {
        lineIcon("WifiOff") {
            moveTo(2f, 2f); lineTo(22f, 22f)
            moveTo(8.5f, 16.5f)
            curveTo(10.5f, 14.8f, 13.5f, 14.8f, 15.5f, 16.5f)
            moveTo(5f, 12.5f)
            curveTo(6.5f, 11.2f, 8.3f, 10.4f, 10.2f, 10.1f)
            moveTo(12f, 20f); lineTo(12.01f, 20f)
        }
    }

    val LogOut: ImageVector by lazy {
        lineIcon("LogOut") {
            moveTo(9f, 21f); lineTo(5f, 21f)
            curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
            lineTo(3f, 5f)
            curveTo(3f, 3.9f, 3.9f, 3f, 5f, 3f)
            lineTo(9f, 3f)
            moveTo(16f, 17f); lineTo(21f, 12f); lineTo(16f, 7f)
            moveTo(21f, 12f); lineTo(9f, 12f)
        }
    }

    val Check: ImageVector by lazy {
        lineIcon("Check") {
            moveTo(20f, 6f)
            lineTo(9f, 17f)
            lineTo(4f, 12f)
        }
    }

    val Eye: ImageVector by lazy {
        lineIcon("Eye") {
            moveTo(2f, 12f)
            curveTo(4.5f, 7f, 8f, 5f, 12f, 5f)
            curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
            curveTo(19.5f, 17f, 16f, 19f, 12f, 19f)
            curveTo(8f, 19f, 4.5f, 17f, 2f, 12f)
            close()
            moveTo(15f, 12f)
            arcTo(3f, 3f, 0f, true, true, 9f, 12f)
            arcTo(3f, 3f, 0f, true, true, 15f, 12f)
        }
    }

    val EyeOff: ImageVector by lazy {
        lineIcon("EyeOff") {
            moveTo(3f, 3f); lineTo(21f, 21f)
            moveTo(10.6f, 10.6f)
            curveTo(10.2f, 11f, 10f, 11.5f, 10f, 12f)
            curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
            curveTo(12.5f, 14f, 13f, 13.8f, 13.4f, 13.4f)
            moveTo(6.6f, 6.6f)
            curveTo(4.6f, 7.9f, 3f, 9.8f, 2f, 12f)
            curveTo(4.5f, 17f, 8f, 19f, 12f, 19f)
            curveTo(14f, 19f, 15.8f, 18.4f, 17.4f, 17.4f)
            moveTo(9.9f, 5.2f)
            curveTo(10.6f, 5.1f, 11.3f, 5f, 12f, 5f)
            curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
            curveTo(21.4f, 13.2f, 20.6f, 14.3f, 19.7f, 15.2f)
        }
    }

    val Clock: ImageVector by lazy {
        lineIcon("Clock") {
            moveTo(22f, 12f)
            arcTo(10f, 10f, 0f, true, true, 2f, 12f)
            arcTo(10f, 10f, 0f, true, true, 22f, 12f)
            moveTo(12f, 6f); lineTo(12f, 12f); lineTo(16f, 14f)
        }
    }

    val Calendar: ImageVector by lazy {
        lineIcon("Calendar") {
            moveTo(5f, 4f); lineTo(19f, 4f)
            curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f)
            lineTo(21f, 20f)
            curveTo(21f, 21.1f, 20.1f, 22f, 19f, 22f)
            lineTo(5f, 22f)
            curveTo(3.9f, 22f, 3f, 21.1f, 3f, 20f)
            lineTo(3f, 6f)
            curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); close()
            moveTo(16f, 2f); lineTo(16f, 6f)
            moveTo(8f, 2f); lineTo(8f, 6f)
            moveTo(3f, 10f); lineTo(21f, 10f)
        }
    }

    val Award: ImageVector by lazy {
        lineIcon("Award") {
            moveTo(18f, 9f)
            arcTo(6f, 6f, 0f, true, true, 6f, 9f)
            arcTo(6f, 6f, 0f, true, true, 18f, 9f)
            moveTo(8.5f, 14f); lineTo(7f, 22f); lineTo(12f, 19f); lineTo(17f, 22f); lineTo(15.5f, 14f)
        }
    }

    val Wallet: ImageVector by lazy {
        lineIcon("Wallet") {
            moveTo(4f, 6f); lineTo(19f, 6f)
            curveTo(20.1f, 6f, 21f, 6.9f, 21f, 8f)
            lineTo(21f, 18f)
            curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
            lineTo(5f, 20f)
            curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
            lineTo(3f, 7f)
            curveTo(3f, 6.4f, 3.4f, 6f, 4f, 6f); close()
            moveTo(16f, 13f); lineTo(16.01f, 13f)
            moveTo(3f, 10f); lineTo(21f, 10f)
        }
    }

    val FileText: ImageVector by lazy {
        lineIcon("FileText") {
            moveTo(14f, 2f); lineTo(6f, 2f)
            curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
            lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
            lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            lineTo(20f, 8f); lineTo(14f, 2f); close()
            moveTo(14f, 2f); lineTo(14f, 8f); lineTo(20f, 8f)
            moveTo(8f, 13f); lineTo(16f, 13f)
            moveTo(8f, 17f); lineTo(13f, 17f)
        }
    }

    val Copy: ImageVector by lazy {
        lineIcon("Copy") {
            moveTo(9f, 9f); lineTo(19f, 9f)
            curveTo(20.1f, 9f, 21f, 9.9f, 21f, 11f)
            lineTo(21f, 19f)
            curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
            lineTo(11f, 21f)
            curveTo(9.9f, 21f, 9f, 20.1f, 9f, 19f)
            lineTo(9f, 9f); close()
            moveTo(5f, 15f); lineTo(4f, 15f)
            curveTo(3.4f, 15f, 3f, 14.6f, 3f, 14f)
            lineTo(3f, 5f)
            curveTo(3f, 3.9f, 3.9f, 3f, 5f, 3f)
            lineTo(14f, 3f)
            curveTo(14.6f, 3f, 15f, 3.4f, 15f, 4f)
            lineTo(15f, 5f)
        }
    }

    val Download: ImageVector by lazy {
        lineIcon("Download") {
            moveTo(21f, 15f); lineTo(21f, 19f)
            curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
            lineTo(5f, 21f)
            curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
            lineTo(3f, 15f)
            moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
            moveTo(12f, 15f); lineTo(12f, 3f)
        }
    }

    val Upload: ImageVector by lazy {
        lineIcon("Upload") {
            moveTo(21f, 15f); lineTo(21f, 19f)
            curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
            lineTo(5f, 21f)
            curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
            lineTo(3f, 15f)
            moveTo(17f, 8f); lineTo(12f, 3f); lineTo(7f, 8f)
            moveTo(12f, 3f); lineTo(12f, 15f)
        }
    }

    val Users: ImageVector by lazy {
        lineIcon("Users") {
            moveTo(16f, 21f); verticalLineTo(19f)
            curveTo(16f, 16.8f, 14.2f, 15f, 12f, 15f)
            lineTo(6f, 15f)
            curveTo(3.8f, 15f, 2f, 16.8f, 2f, 19f)
            verticalLineTo(21f)
            moveTo(13f, 7f)
            arcTo(4f, 4f, 0f, true, true, 5f, 7f)
            arcTo(4f, 4f, 0f, true, true, 13f, 7f)
            moveTo(22f, 21f); verticalLineTo(19f)
            curveTo(22f, 17.2f, 20.8f, 15.7f, 19f, 15.2f)
            moveTo(16f, 3.2f)
            curveTo(17.8f, 3.7f, 19f, 5.2f, 19f, 7f)
            curveTo(19f, 8.8f, 17.8f, 10.3f, 16f, 10.8f)
        }
    }

    val Search: ImageVector by lazy {
        lineIcon("Search") {
            moveTo(19f, 11f)
            arcTo(8f, 8f, 0f, true, true, 3f, 11f)
            arcTo(8f, 8f, 0f, true, true, 19f, 11f)
            moveTo(21f, 21f); lineTo(16.65f, 16.65f)
        }
    }

    val Send: ImageVector by lazy {
        lineIcon("Send") {
            moveTo(22f, 2f); lineTo(11f, 13f)
            moveTo(22f, 2f); lineTo(15f, 22f); lineTo(11f, 13f); lineTo(2f, 9f); lineTo(22f, 2f); close()
        }
    }

    val Share: ImageVector by lazy {
        lineIcon("Share") {
            moveTo(18f, 5f); arcTo(3f, 3f, 0f, true, true, 12f, 5f); arcTo(3f, 3f, 0f, true, true, 18f, 5f)
            moveTo(9f, 12f); arcTo(3f, 3f, 0f, true, true, 3f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f)
            moveTo(18f, 19f); arcTo(3f, 3f, 0f, true, true, 12f, 19f); arcTo(3f, 3f, 0f, true, true, 18f, 19f)
            moveTo(8.6f, 13.5f); lineTo(15.4f, 17.5f)
            moveTo(15.4f, 6.5f); lineTo(8.6f, 10.5f)
        }
    }
}
