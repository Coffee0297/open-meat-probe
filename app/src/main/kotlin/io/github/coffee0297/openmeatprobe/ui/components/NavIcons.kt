package io.github.coffee0297.openmeatprobe.ui.components

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/** The three tab icons, drawn here because the icon set in use has no thermometer or curve. 24 x 24, filled. */
object NavIcons {
    /** A rising curve over a baseline: the cook. */
    val Cook: ImageVector by lazy {
        materialIcon("Cook") {
            materialPath {
                moveTo(3f, 19f); lineTo(3f, 17f); lineTo(21f, 17f); lineTo(21f, 19f); close()
                moveTo(3.5f, 15f); lineTo(2.2f, 13.6f); lineTo(8.5f, 7.3f); lineTo(12.2f, 11f); lineTo(18.6f, 4.6f); lineTo(20f, 6f)
                lineTo(12.2f, 13.8f); lineTo(8.5f, 10.1f); close()
            }
        }
    }

    /** A checklist: the plan. */
    val Plan: ImageVector by lazy {
        materialIcon("Plan") {
            materialPath {
                moveTo(4f, 5f); lineTo(7f, 5f); lineTo(7f, 8f); lineTo(4f, 8f); close()
                moveTo(9f, 5.5f); lineTo(20f, 5.5f); lineTo(20f, 7.5f); lineTo(9f, 7.5f); close()
                moveTo(4f, 10.5f); lineTo(7f, 10.5f); lineTo(7f, 13.5f); lineTo(4f, 13.5f); close()
                moveTo(9f, 11f); lineTo(20f, 11f); lineTo(20f, 13f); lineTo(9f, 13f); close()
                moveTo(4f, 16f); lineTo(7f, 16f); lineTo(7f, 19f); lineTo(4f, 19f); close()
                moveTo(9f, 16.5f); lineTo(20f, 16.5f); lineTo(20f, 18.5f); lineTo(9f, 18.5f); close()
            }
        }
    }

    /** A thermometer: stem and bulb. */
    val Thermometer: ImageVector by lazy {
        materialIcon("Thermometer") {
            materialPath {
                moveTo(10.5f, 3.5f); lineTo(13.5f, 3.5f); lineTo(14f, 4f); lineTo(14f, 13.2f)
                lineTo(15.4f, 14.8f); lineTo(16f, 17f); lineTo(14.6f, 19.9f); lineTo(12f, 21f)
                lineTo(9.4f, 19.9f); lineTo(8f, 17f); lineTo(8.6f, 14.8f); lineTo(10f, 13.2f); lineTo(10f, 4f); close()
            }
        }
    }
}
