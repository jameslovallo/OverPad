package com.example.ui.gamepad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ControlIcon
import com.example.model.ControlType
import com.example.model.MAX_CONTROL_ICONS

/**
 * Custom Xbox button vector icons (LT, RT, LB, RB, Back/View, Start/Menu)
 * colorized dynamically for both the floating overlay and system-wide editor/HUD chips.
 */
@Composable
fun GamepadControlIcon(
    controlType: ControlType,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    when (controlType) {
        ControlType.TRIGGER_LT -> Icon(
            painter = painterResource(id = R.drawable.ic_trigger_left),
            contentDescription = "Left Trigger",
            tint = tint,
            modifier = modifier.size(size)
        )
        ControlType.TRIGGER_RT -> Icon(
            painter = painterResource(id = R.drawable.ic_trigger_right),
            contentDescription = "Right Trigger",
            tint = tint,
            modifier = modifier.size(size)
        )
        ControlType.BUTTON_LB -> Icon(
            painter = painterResource(id = R.drawable.ic_bumper_left),
            contentDescription = "Left Bumper",
            tint = tint,
            modifier = modifier.size(size)
        )
        ControlType.BUTTON_RB -> Icon(
            painter = painterResource(id = R.drawable.ic_bumper_right),
            contentDescription = "Right Bumper",
            tint = tint,
            modifier = modifier.size(size)
        )
        ControlType.BUTTON_BACK -> BackViewIcon(tint = tint, modifier = modifier.size(size))
        ControlType.BUTTON_START -> MenuTextLinesIcon(tint = tint, modifier = modifier.size(size))
        ControlType.SETTINGS -> Icon(
            painter = painterResource(id = R.drawable.ic_overlay_settings_controller),
            contentDescription = "OverPad Overlay Settings",
            tint = tint,
            modifier = modifier.size(size)
        )
        else -> Unit
    }
}

val ControlIcon.drawableRes: Int
    get() = when (this) {
        ControlIcon.AMMO_CLIP -> R.drawable.ic_control_ammo_clip
        ControlIcon.ARROW_DOWN -> R.drawable.ic_control_arrow_down
        ControlIcon.ARROW_LEFT -> R.drawable.ic_control_arrow_left
        ControlIcon.ARROW_RIGHT -> R.drawable.ic_control_arrow_right
        ControlIcon.ARROW_UP -> R.drawable.ic_control_arrow_up
        ControlIcon.AXE -> R.drawable.ic_control_axe
        ControlIcon.BACKPACK -> R.drawable.ic_control_backpack
        ControlIcon.BINOCULARS -> R.drawable.ic_control_binoculars
        ControlIcon.BOMB -> R.drawable.ic_control_bomb
        ControlIcon.BOOT -> R.drawable.ic_control_boot
        ControlIcon.BOW -> R.drawable.ic_control_bow
        ControlIcon.BREATH -> R.drawable.ic_control_breath
        ControlIcon.BULLET -> R.drawable.ic_control_bullet
        ControlIcon.CAMPFIRE -> R.drawable.ic_control_campfire
        ControlIcon.CAR -> R.drawable.ic_control_car
        ControlIcon.CHEST -> R.drawable.ic_control_chest
        ControlIcon.COIN -> R.drawable.ic_control_coin
        ControlIcon.CROSSHAIRS -> R.drawable.ic_control_crosshairs
        ControlIcon.CROUCH -> R.drawable.ic_control_crouch
        ControlIcon.CROWN -> R.drawable.ic_control_crown
        ControlIcon.DIAMOND -> R.drawable.ic_control_diamond
        ControlIcon.DOOR -> R.drawable.ic_control_door
        ControlIcon.EYE -> R.drawable.ic_control_eye
        ControlIcon.FIST -> R.drawable.ic_control_fist
        ControlIcon.FLAG -> R.drawable.ic_control_flag
        ControlIcon.FLASHLIGHT -> R.drawable.ic_control_flashlight
        ControlIcon.GAMEPAD -> R.drawable.ic_control_gamepad
        ControlIcon.GPS -> R.drawable.ic_control_gps
        ControlIcon.GRENADE -> R.drawable.ic_control_grenade
        ControlIcon.HAMMER -> R.drawable.ic_control_hammer
        ControlIcon.HEALTH_KIT -> R.drawable.ic_control_health_kit
        ControlIcon.HEART -> R.drawable.ic_control_heart
        ControlIcon.HELMET -> R.drawable.ic_control_helmet
        ControlIcon.HOME -> R.drawable.ic_control_home
        ControlIcon.HORSE -> R.drawable.ic_control_horse
        ControlIcon.JUMP -> R.drawable.ic_control_jump
        ControlIcon.KEY -> R.drawable.ic_control_key
        ControlIcon.KNIFE -> R.drawable.ic_control_knife
        ControlIcon.LADDER -> R.drawable.ic_control_ladder
        ControlIcon.LOCK -> R.drawable.ic_control_lock
        ControlIcon.MAP -> R.drawable.ic_control_map
        ControlIcon.MOLOTOV -> R.drawable.ic_control_molotov
        ControlIcon.PAW -> R.drawable.ic_control_paw
        ControlIcon.PHONE -> R.drawable.ic_control_phone
        ControlIcon.PHOTO -> R.drawable.ic_control_photo
        ControlIcon.PISTOL -> R.drawable.ic_control_pistol
        ControlIcon.POTION -> R.drawable.ic_control_potion
        ControlIcon.QUEST_MARKER -> R.drawable.ic_control_quest_marker
        ControlIcon.REFRESH -> R.drawable.ic_control_refresh
        ControlIcon.REFRESH_REVERSE -> R.drawable.ic_control_refresh_reverse
        ControlIcon.ROCKET -> R.drawable.ic_control_rocket
        ControlIcon.SAVE -> R.drawable.ic_control_save
        ControlIcon.SHIELD -> R.drawable.ic_control_shield
        ControlIcon.SKULL -> R.drawable.ic_control_skull
        ControlIcon.SPRINT -> R.drawable.ic_control_sprint
        ControlIcon.STAR -> R.drawable.ic_control_star
        ControlIcon.STEERING_WHEEL -> R.drawable.ic_control_steering_wheel
        ControlIcon.STOPWATCH -> R.drawable.ic_control_stopwatch
        ControlIcon.SWAP -> R.drawable.ic_control_swap
        ControlIcon.SWORD -> R.drawable.ic_control_sword
        ControlIcon.SYRINGE -> R.drawable.ic_control_syringe
        ControlIcon.TROPHY -> R.drawable.ic_control_trophy
        ControlIcon.USE -> R.drawable.ic_control_use
        ControlIcon.WINGSUIT -> R.drawable.ic_control_wingsuit
        ControlIcon.WRENCH -> R.drawable.ic_control_wrench
    }

@Composable
fun ControlIconGlyph(
    icon: ControlIcon,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(id = icon.drawableRes),
        contentDescription = icon.displayName,
        tint = tint,
        modifier = modifier.size(size)
    )
}

/**
 * Shows one icon, or two icons side by side with a slash between.
 */
@Composable
fun ControlIconPairGlyph(
    icons: List<ControlIcon>,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    when {
        icons.isEmpty() -> Unit
        icons.size == 1 -> ControlIconGlyph(
            icon = icons[0],
            tint = tint,
            size = size,
            modifier = modifier
        )
        else -> Row(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = icons.joinToString(" / ") { it.displayName }
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(size * 0.04f, Alignment.CenterHorizontally)
        ) {
            val iconSize = size * 0.58f
            ControlIconGlyph(icon = icons[0], tint = tint, size = iconSize)
            Text(
                text = "/",
                color = tint,
                fontSize = with(LocalDensity.current) { (size * 0.6f).toSp() },
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            ControlIconGlyph(icon = icons[1], tint = tint, size = iconSize)
        }
    }
}

internal const val MIN_STACKED_ICON_SIZE_DP = 10f

internal data class ControlIconStackLayout(
    val visibleCount: Int,
    val iconSizeDp: Float,
    val spacingDp: Float
)

internal fun calculateControlIconStackLayout(
    iconCount: Int,
    widthDp: Float,
    heightDp: Float,
    horizontal: Boolean
): ControlIconStackLayout {
    val safeCount = iconCount.coerceIn(1, MAX_CONTROL_ICONS)
    val safeWidth = widthDp.coerceAtLeast(1f)
    val safeHeight = heightDp.coerceAtLeast(1f)
    val gapFactor = 0.10f
    for (count in safeCount downTo 1) {
        val along = (if (horizontal) safeWidth else safeHeight) * 0.88f
        val cross = (if (horizontal) safeHeight else safeWidth) * 0.48f
        val iconSize = minOf(along / (count + (count - 1) * gapFactor), cross)
        if (iconSize >= MIN_STACKED_ICON_SIZE_DP || count == 1) {
            return ControlIconStackLayout(
                visibleCount = count,
                iconSizeDp = iconSize,
                spacingDp = iconSize * gapFactor
            )
        }
    }
    val fallback = minOf(safeWidth, safeHeight) * 0.48f
    return ControlIconStackLayout(1, fallback, 0f)
}

/**
 * Shows one or two control icons in a horizontal row. Three or more icons stack
 * vertically, except on pill controls, which keep all icons horizontal.
 * Extra icons are hidden when the control is too small to show them clearly.
 */
@Composable
fun ControlIconStackGlyph(
    icons: List<ControlIcon>,
    tint: Color,
    widthDp: Float,
    heightDp: Float,
    horizontal: Boolean,
    modifier: Modifier = Modifier
) {
    if (icons.isEmpty()) return
    val horizontalRow = horizontal || icons.size <= 2
    val layout = calculateControlIconStackLayout(
        iconCount = icons.size,
        widthDp = widthDp,
        heightDp = heightDp,
        horizontal = horizontalRow
    )
    val visible = icons.take(layout.visibleCount)
    val description = icons.joinToString(" / ") { it.displayName }
    val iconSize = layout.iconSizeDp.coerceAtLeast(1f).dp
    val spacing = layout.spacingDp.coerceAtLeast(0f).dp
    if (horizontalRow) {
        Row(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = description
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally)
        ) {
            visible.forEach { icon ->
                ControlIconGlyph(icon = icon, tint = tint, size = iconSize)
            }
        }
    } else {
        Column(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = description
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically)
        ) {
            visible.forEach { icon ->
                ControlIconGlyph(icon = icon, tint = tint, size = iconSize)
            }
        }
    }
}

fun ControlType.hasCustomIcon(): Boolean = when (this) {
    ControlType.TRIGGER_LT,
    ControlType.TRIGGER_RT,
    ControlType.BUTTON_LB,
    ControlType.BUTTON_RB,
    ControlType.BUTTON_BACK,
    ControlType.BUTTON_START,
    ControlType.SETTINGS -> true
    else -> false
}

@Composable
private fun BackViewIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Back / View"
        }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (minOf(w, h) * 0.11f).coerceAtLeast(1.dp.toPx())
        val radius = CornerRadius(w * 0.12f, h * 0.12f)

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.18f),
            size = Size(w * 0.46f, h * 0.46f),
            cornerRadius = radius,
            style = Stroke(width = stroke)
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.38f, h * 0.36f),
            size = Size(w * 0.46f, h * 0.46f),
            cornerRadius = radius
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.38f, h * 0.36f),
            size = Size(w * 0.46f, h * 0.46f),
            cornerRadius = radius,
            style = Stroke(width = stroke)
        )
    }
}

@Composable
private fun MenuTextLinesIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Start / Menu"
        }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (minOf(w, h) * 0.13f).coerceAtLeast(1.dp.toPx())

        listOf(0.28f, 0.50f, 0.72f).forEach { ny ->
            drawLine(
                color = tint,
                start = Offset(w * 0.18f, h * ny),
                end = Offset(w * 0.82f, h * ny),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
