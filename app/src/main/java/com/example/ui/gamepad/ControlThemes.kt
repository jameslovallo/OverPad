package com.example.ui.gamepad

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ControlType
import com.example.model.ControllerTheme
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GamepadButtonFontFamily
import com.example.ui.theme.PlayStationBlue
import com.example.ui.theme.PlayStationGreen
import com.example.ui.theme.PlayStationPink
import com.example.ui.theme.PlayStationRed
import com.example.ui.theme.SwitchBlue
import com.example.ui.theme.SwitchRed
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TriggerAmber
import com.example.ui.theme.XboxAmber
import com.example.ui.theme.XboxBlue
import com.example.ui.theme.XboxGreen
import com.example.ui.theme.XboxRed

/** Accent color for a button, border, and label under a console theme. */
fun ControllerTheme.buttonAccent(controlType: ControlType): Color = when (this) {
    ControllerTheme.XBOX -> when (controlType) {
        ControlType.BUTTON_A -> XboxGreen
        ControlType.BUTTON_B -> XboxRed
        ControlType.BUTTON_X -> XboxBlue
        ControlType.BUTTON_Y -> XboxAmber
        ControlType.TRIGGER_LT -> TriggerAmber
        ControlType.TRIGGER_RT -> XboxRed
        else -> ElectricCyan
    }

    ControllerTheme.PLAYSTATION -> when (controlType) {
        ControlType.BUTTON_A -> PlayStationBlue
        ControlType.BUTTON_B -> PlayStationRed
        ControlType.BUTTON_X -> PlayStationPink
        ControlType.BUTTON_Y -> PlayStationGreen
        ControlType.TRIGGER_LT,
        ControlType.TRIGGER_RT,
        ControlType.BUTTON_LB,
        ControlType.BUTTON_RB,
        ControlType.BUTTON_BACK,
        ControlType.BUTTON_START,
        ControlType.DPAD -> PlayStationBlue
        else -> ElectricCyan
    }

    ControllerTheme.SWITCH -> when (controlType) {
        ControlType.BUTTON_A,
        ControlType.BUTTON_B,
        ControlType.BUTTON_X,
        ControlType.BUTTON_Y,
        ControlType.TRIGGER_RT,
        ControlType.BUTTON_RB,
        ControlType.BUTTON_R3 -> SwitchRed
        ControlType.TRIGGER_LT,
        ControlType.BUTTON_LB,
        ControlType.BUTTON_L3,
        ControlType.BUTTON_BACK,
        ControlType.DPAD -> SwitchBlue
        else -> ElectricCyan
    }
}

/** Accent for the thumbstick gate and cap under a console theme. */
fun ControllerTheme.stickAccent(isLeft: Boolean, mouseLookMode: Boolean): Color = when (this) {
    ControllerTheme.XBOX -> when {
        isLeft -> ElectricCyan
        mouseLookMode -> ElectricCyan
        else -> TacticalEmerald
    }
    ControllerTheme.PLAYSTATION -> when {
        isLeft -> ElectricCyan
        mouseLookMode -> ElectricCyan
        else -> TacticalEmerald
    }
    ControllerTheme.SWITCH -> if (isLeft) SwitchBlue else SwitchRed
}

/**
 * Letter shown on a face button. PlayStation uses symbols instead of letters and
 * returns null. Switch keeps the Nintendo layout: B bottom, A right, Y left, X top.
 */
fun ControllerTheme.faceButtonLabel(controlType: ControlType): String? = when (this) {
    ControllerTheme.XBOX -> when (controlType) {
        ControlType.BUTTON_A,
        ControlType.BUTTON_B,
        ControlType.BUTTON_X,
        ControlType.BUTTON_Y -> controlType.shortLabel
        else -> null
    }

    ControllerTheme.PLAYSTATION -> null

    ControllerTheme.SWITCH -> when (controlType) {
        ControlType.BUTTON_A -> "B"
        ControlType.BUTTON_B -> "A"
        ControlType.BUTTON_X -> "Y"
        ControlType.BUTTON_Y -> "X"
        else -> null
    }
}

/** Drawable symbol for a PlayStation face button, or null for other controls. */
fun faceButtonSymbolRes(controlType: ControlType): Int? = when (controlType) {
    ControlType.BUTTON_A -> R.drawable.ic_ps_cross
    ControlType.BUTTON_B -> R.drawable.ic_ps_circle
    ControlType.BUTTON_X -> R.drawable.ic_ps_square
    ControlType.BUTTON_Y -> R.drawable.ic_ps_triangle
    else -> null
}

/** Text label for a shoulder, trigger, or stick-click button under a console theme. */
fun ControllerTheme.controlGlyphLabel(controlType: ControlType): String? = when (this) {
    ControllerTheme.XBOX -> null
    ControllerTheme.PLAYSTATION -> when (controlType) {
        ControlType.TRIGGER_LT -> "L2"
        ControlType.TRIGGER_RT -> "R2"
        ControlType.BUTTON_LB -> "L1"
        ControlType.BUTTON_RB -> "R1"
        else -> null
    }
    ControllerTheme.SWITCH -> when (controlType) {
        ControlType.TRIGGER_LT -> "ZL"
        ControlType.TRIGGER_RT -> "ZR"
        ControlType.BUTTON_LB -> "L"
        ControlType.BUTTON_RB -> "R"
        else -> null
    }
}

/**
 * Draws the themed glyph for a shoulder, trigger, or menu control. Falls back to the
 * Xbox-style icon set, which is also the app's default style.
 */
@Composable
fun GamepadControlGlyph(
    controlType: ControlType,
    theme: ControllerTheme,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val label = theme.controlGlyphLabel(controlType)
    if (label != null) {
        Text(
            text = label,
            fontFamily = GamepadButtonFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.50f).sp,
            color = tint,
            maxLines = 1,
            modifier = modifier
        )
        return
    }
    val themedIcon = when (theme) {
        ControllerTheme.PLAYSTATION -> when (controlType) {
            ControlType.BUTTON_BACK -> R.drawable.ic_ps_create
            ControlType.BUTTON_START -> R.drawable.ic_ps_options
            else -> null
        }
        ControllerTheme.SWITCH -> when (controlType) {
            ControlType.BUTTON_BACK -> R.drawable.ic_switch_minus
            ControlType.BUTTON_START -> R.drawable.ic_switch_plus
            else -> null
        }
        ControllerTheme.XBOX -> null
    }
    if (themedIcon != null) {
        Icon(
            painter = painterResource(id = themedIcon),
            contentDescription = controlType.displayName,
            tint = tint,
            modifier = modifier.then(Modifier.size(size))
        )
        return
    }
    GamepadControlIcon(
        controlType = controlType,
        tint = tint,
        size = size,
        modifier = modifier
    )
}

/** Symbol or letter drawn on a face button for this theme. */
@Composable
fun FaceButtonGlyph(
    controlType: ControlType,
    theme: ControllerTheme,
    tint: Color,
    sizeDp: Float
) {
    val symbolRes = if (theme == ControllerTheme.PLAYSTATION) {
        faceButtonSymbolRes(controlType)
    } else {
        null
    }
    if (symbolRes != null) {
        Icon(
            painter = painterResource(id = symbolRes),
            contentDescription = controlType.displayName,
            tint = tint,
            modifier = Modifier.size((sizeDp * 0.40f).dp)
        )
        return
    }
    Text(
        text = theme.faceButtonLabel(controlType) ?: controlType.shortLabel,
        fontFamily = GamepadButtonFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (sizeDp * 0.34f).sp,
        color = tint
    )
}
