package com.example

import android.view.KeyEvent
import com.example.data.ProfileBackupCodec
import com.example.model.AppPresetBinding
import com.example.model.ButtonShape
import com.example.model.ControlEdgeFlush
import com.example.model.ControlIcon
import com.example.model.ControllerPreset
import com.example.model.ControllerTheme
import com.example.model.DefaultPresets
import com.example.model.controlIconPair
import com.example.model.toggleControlIconSelection
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.GridSnapper
import com.example.model.PresetCategory
import com.example.model.StickDoubleTapMode
import com.example.shizuku.ShizukuConnectionStage
import com.example.shizuku.ShizukuStatus
import com.example.ui.gamepad.calculateControlIconStackLayout
import com.example.ui.gamepad.hasCustomIcon
import com.example.xinput.DPadDirectionState
import com.example.xinput.StickDoubleTapBinding
import com.example.xinput.XInputControllerEngine
import com.example.xinput.XInputState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverPadEngineTest {

    private fun testControls(): List<ControlPlacement> =
        ControlType.entries.mapIndexed { index, type ->
            ControlPlacement(
                type = type,
                anchorRight = index % 2 == 1,
                xSteps = 1 + (index % 4) * 6,
                bottomSteps = 1 + (index / 4) * 6,
                visible = true
            )
        }

    private fun testPreset(
        id: String = "preset_test",
        name: String = "Test Preset",
        controls: List<ControlPlacement> = testControls()
    ): ControllerPreset = ControllerPreset(
        id = id,
        name = name,
        description = "",
        category = PresetCategory.CUSTOM,
        isBuiltIn = false,
        controls = controls
    )

    @Test
    fun defaultConsolePresets_useSwipeDpadAndSwapStickPerConsoleLayout() {
        assertEquals(
            listOf("Xbox", "PlayStation", "Switch"),
            DefaultPresets.all.map { it.name }
        )
        assertEquals(
            listOf(ControllerTheme.XBOX, ControllerTheme.PLAYSTATION, ControllerTheme.SWITCH),
            DefaultPresets.all.map { it.theme }
        )

        DefaultPresets.all.forEach { preset ->
            assertTrue(preset.isBuiltIn)
            val dpad = preset.controls.first { it.type == ControlType.DPAD }
            assertTrue(dpad.visible)
            assertEquals(ButtonShape.CIRCLE, dpad.resolvedShape())
            val settings = preset.controls.first { it.type == ControlType.SETTINGS }
            assertTrue(settings.visible)
        }

        val playstation = DefaultPresets.playstation()
        val psDpad = playstation.placementFor(ControlType.DPAD)
        val psStick = playstation.placementFor(ControlType.LEFT_STICK)
        assertTrue("PlayStation D-pad sits above the left stick", psDpad.bottomSteps > psStick.bottomSteps)

        listOf(DefaultPresets.xbox(), DefaultPresets.switch()).forEach { preset ->
            val dpad = preset.placementFor(ControlType.DPAD)
            val stick = preset.placementFor(ControlType.LEFT_STICK)
            assertTrue("${preset.name} left stick sits above the D-pad", stick.bottomSteps > dpad.bottomSteps)
            assertTrue(
                "${preset.name} swaps the D-pad and left stick rows",
                stick.bottomSteps > psStick.bottomSteps && dpad.bottomSteps < psDpad.bottomSteps
            )
            assertTrue(
                "${preset.name} swaps the D-pad and left stick columns",
                stick.xSteps < psStick.xSteps && dpad.xSteps > psDpad.xSteps
            )
        }
    }

    @Test
    fun emptyPresetAndNewCopiesIncludeVisibleOverlayMenuButton() {
        val emptySettings = GridSnapper.emptyPreset().controls.single()
        assertEquals(ControlType.SETTINGS, emptySettings.type)
        assertTrue(emptySettings.visible)

        val withoutSettings = testPreset(controls = testControls().filter { it.type != ControlType.SETTINGS })
        val withSettings = withoutSettings.withOverlayMenuControl()
        val settings = withSettings.placementFor(ControlType.SETTINGS)
        assertEquals(ControlType.SETTINGS, settings.type)
        assertTrue(settings.visible)
    }

    @Test
    fun controllerThemesRemainAvailable() {
        assertEquals(
            listOf("Xbox", "PlayStation", "Switch"),
            ControllerTheme.entries.map { it.label }
        )
    }

    @Test
    fun triggerHoldAndDragAim_keepsTriggerDepressedWhileSteeringRightStick() {
        val engine = XInputControllerEngine()

        // Press and hold RT while dragging up-right
        engine.updateTriggerWithDragAim(
            trigger = ControlType.TRIGGER_RT,
            pressed = true,
            dragStickX = 0.65f,
            dragStickY = -0.40f
        )

        val heldState = engine.state.value
        assertEquals(1.0f, heldState.rightTrigger, 0.001f)
        assertEquals(255, heldState.rightTriggerByte)
        assertEquals(0.65f, heldState.thumbRX, 0.001f)
        assertEquals(-0.40f, heldState.thumbRY, 0.001f)
        assertTrue("RT+Drag Aim" in heldState.activeSources)

        // Release RT resets both trigger and its drag-aim vector
        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = false)
        val releasedState = engine.state.value
        assertEquals(0f, releasedState.rightTrigger, 0.001f)
        assertEquals(0, releasedState.rightTriggerByte)
        assertEquals(0f, releasedState.thumbRX, 0.001f)
        assertEquals(0f, releasedState.thumbRY, 0.001f)
    }

    @Test
    fun rightTriggerAds_holdsSelectedButtonWhileRightTriggerIsHeld() {
        val engine = XInputControllerEngine()

        engine.configureRightTriggerAdsButton(ControlType.TRIGGER_LT)
        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = true)

        var state = engine.state.value
        assertEquals(1.0f, state.rightTrigger, 0.001f)
        assertEquals(1.0f, state.leftTrigger, 0.001f)
        assertEquals(255, state.leftTriggerByte)
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_R2))
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_L2))

        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = false)
        state = engine.state.value
        assertEquals(0f, state.rightTrigger, 0.001f)
        assertEquals(0f, state.leftTrigger, 0.001f)
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_R2))
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_L2))

        engine.configureRightTriggerAdsButton(ControlType.BUTTON_A)
        engine.setButtonPressed(ControlType.BUTTON_A, pressed = true)
        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = true)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) != 0)
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(0f, state.leftTrigger, 0.001f)

        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = false)
        state = engine.state.value
        assertEquals(0f, state.rightTrigger, 0.001f)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) != 0)
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_A))

        engine.setButtonPressed(ControlType.BUTTON_A, pressed = false)
        state = engine.state.value
        assertEquals(0, state.buttonsMask)
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_A))
    }

    @Test
    fun adsBinding_ignoresSelfSettingsAndInvalidTargets() {
        val engine = XInputControllerEngine()

        engine.configureRightTriggerAdsButton(ControlType.TRIGGER_RT)
        engine.configureRightTriggerAdsButton(ControlType.SETTINGS)
        engine.configureAdsBindings(
            mapOf(
                ControlType.BUTTON_A to ControlType.BUTTON_A,
                ControlType.BUTTON_B to ControlType.SETTINGS,
                ControlType.SETTINGS to ControlType.BUTTON_X
            )
        )
        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = true)
        engine.setButtonPressed(ControlType.BUTTON_A, pressed = true)
        engine.setButtonPressed(ControlType.BUTTON_B, pressed = true)

        val state = engine.state.value
        assertEquals(1.0f, state.rightTrigger, 0.001f)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) != 0)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_B) != 0)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_X) == 0)
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_R2))
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_L2))
    }

    @Test
    fun adsBinding_allControlsHoldTheirBoundButton() {
        val engine = XInputControllerEngine()
        engine.configureAdsBindings(
            mapOf(
                ControlType.BUTTON_A to ControlType.BUTTON_B,
                ControlType.TRIGGER_LT to ControlType.BUTTON_X,
                ControlType.LEFT_STICK to ControlType.BUTTON_Y
            )
        )

        engine.updateControlWithDrag(ControlType.BUTTON_A, pressed = true)
        var state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_B) != 0)

        engine.updateControlWithDrag(ControlType.BUTTON_A, pressed = false)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_B) == 0)

        engine.updateTriggerWithDragAim(ControlType.TRIGGER_LT, pressed = true)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_X) != 0)
        assertEquals(1.0f, state.leftTrigger, 0.001f)

        engine.updateTriggerWithDragAim(ControlType.TRIGGER_LT, pressed = false)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_X) == 0)

        engine.updateLeftStick(0.7f, 0f)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_Y) != 0)

        engine.updateLeftStick(0f, 0f)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_Y) == 0)
    }

    @Test
    fun adsBinding_toThumbstickDragsStickInButtonDragDirection() {
        val engine = XInputControllerEngine()
        engine.configureAdsBindings(
            mapOf(
                ControlType.BUTTON_A to ControlType.LEFT_STICK,
                ControlType.TRIGGER_RT to ControlType.RIGHT_STICK
            )
        )
        engine.configureTriggerDragAim(false)

        engine.updateControlWithDrag(
            ControlType.BUTTON_A,
            pressed = true,
            dragX = 0.6f,
            dragY = -0.4f
        )
        var state = engine.state.value
        assertEquals(0.6f, state.thumbLX, 0.001f)
        assertEquals(-0.4f, state.thumbLY, 0.001f)
        assertEquals(0f, state.thumbRX, 0.001f)
        assertEquals(0f, state.thumbRY, 0.001f)

        engine.updateControlWithDrag(ControlType.BUTTON_A, pressed = true, dragX = -0.5f, dragY = 0f)
        state = engine.state.value
        assertEquals(-0.5f, state.thumbLX, 0.001f)
        assertEquals(0f, state.thumbLY, 0.001f)

        engine.updateControlWithDrag(ControlType.BUTTON_A, pressed = false)
        state = engine.state.value
        assertEquals(0f, state.thumbLX, 0.001f)
        assertEquals(0f, state.thumbLY, 0.001f)

        // Trigger drag steers the bound right stick without adding swipe look when look is off
        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = true, dragStickX = 0.5f, dragStickY = 0.25f)
        state = engine.state.value
        assertEquals(0.5f, state.thumbRX, 0.001f)
        assertEquals(0.25f, state.thumbRY, 0.001f)

        engine.updateTriggerWithDragAim(ControlType.TRIGGER_RT, pressed = false)
        state = engine.state.value
        assertEquals(0f, state.thumbRX, 0.001f)
        assertEquals(0f, state.thumbRY, 0.001f)
    }

    @Test
    fun adsBinding_toDpadSteersDpadFromDragDirection() {
        val engine = XInputControllerEngine()
        engine.configureAdsBindings(mapOf(ControlType.BUTTON_B to ControlType.DPAD))

        engine.updateControlWithDrag(ControlType.BUTTON_B, pressed = true, dragX = 0.8f, dragY = -0.1f)
        var state = engine.state.value
        assertTrue(state.dpadRight)
        assertFalse(state.dpadLeft)
        assertFalse(state.dpadUp)

        engine.updateControlWithDrag(ControlType.BUTTON_B, pressed = true, dragX = 0f, dragY = 0.9f)
        state = engine.state.value
        assertTrue(state.dpadDown)
        assertFalse(state.dpadRight)

        engine.updateControlWithDrag(ControlType.BUTTON_B, pressed = false)
        state = engine.state.value
        assertFalse(state.dpadDown)
        assertFalse(state.dpadRight)
    }

    @Test
    fun stickDoubleTap_singleTapPressesBoundButtonThenReleases() {
        val engine = XInputControllerEngine()
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.LEFT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_A,
                    mode = StickDoubleTapMode.PRESS_ONCE
                )
            )
        )

        engine.onStickDoubleTap(ControlType.LEFT_STICK)
        var state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) != 0)
        assertTrue(state.isPressed(KeyEvent.KEYCODE_BUTTON_A))
        assertTrue("Double Tap" in state.activeSources)

        val released = runBlocking {
            withTimeoutOrNull(2_000L) {
                while (engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A)) {
                    delay(10L)
                }
                true
            }
        }
        assertTrue("Single tap should release after a short press", released == true)
        state = engine.state.value
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) == 0)
    }

    @Test
    fun stickDoubleTap_holdUntilThumbLiftedReleasesOnThumbUp() {
        val engine = XInputControllerEngine()
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.LEFT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_LB,
                    mode = StickDoubleTapMode.HOLD_UNTIL_LIFT
                )
            )
        )

        engine.onStickDoubleTap(ControlType.LEFT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_L1))

        engine.onStickDoubleTapRelease(ControlType.LEFT_STICK)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_L1))
        assertTrue(engine.state.value.activeSources.isEmpty())
    }

    @Test
    fun stickDoubleTap_holdUntilDoubleTapHoldsButtonUntilNextDoubleTap() {
        var nowMs = 0L
        val engine = XInputControllerEngine(clockMs = { nowMs })
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_Y,
                    mode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
                )
            )
        )

        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_Y))

        // Lifting the thumb does not release hold-until-double-tap mode.
        engine.onStickDoubleTapRelease(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_Y))

        // A repeat call inside the debounce window does not undo the toggle.
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_Y))

        // A fast second double tap still toggles.
        nowMs += 150L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_Y))

        nowMs += 500L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_Y))
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_B,
                    mode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
                )
            )
        )
        var state = engine.state.value
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_Y))
        assertFalse(state.isPressed(KeyEvent.KEYCODE_BUTTON_B))

        nowMs += 500L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
        engine.resetAll()
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
        nowMs += 500L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
    }

    @Test
    fun stickDoubleTap_toggleOffReleasesThenSendsOneShortPress() {
        var nowMs = 0L
        val engine = XInputControllerEngine(clockMs = { nowMs })
        val transitions = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
        engine.onStateUpdated = { state ->
            val down = state.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR)
            synchronized(transitions) {
                if (transitions.lastOrNull() != down) transitions.add(down)
            }
        }
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_R3,
                    mode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
                )
            )
        )

        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))

        nowMs += 150L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))

        val tail = runBlocking {
            withTimeoutOrNull(2_000L) {
                var seen: List<Boolean> = emptyList()
                while (true) {
                    seen = synchronized(transitions) { transitions.toList() }
                    if (seen.size >= 5) break
                    delay(5L)
                }
                seen.takeLast(3)
            }
        }
        assertEquals(
            "Toggle off should release, press the bound button once, then release",
            listOf(false, true, false),
            tail
        )
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))
    }

    @Test
    fun stickDoubleTap_toggleOnRightAfterOffCancelsTheOffPulse() {
        var nowMs = 0L
        val engine = XInputControllerEngine(clockMs = { nowMs })
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    ControlType.BUTTON_R3,
                    mode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
                )
            )
        )

        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))

        nowMs += 150L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))

        nowMs += 150L
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR))

        val stayedPressed = runBlocking {
            delay(300L)
            engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_THUMBR)
        }
        assertTrue("Off pulse must not release the new toggle-on state", stayedPressed)
    }

    @Test
    fun stickDoubleTap_legacyHoldUntilLiftPlacementAndRenderedStickRules() {
        val leftStick = ControlPlacement(type = ControlType.LEFT_STICK, visible = true)
        val rightStick = ControlPlacement(type = ControlType.RIGHT_STICK, visible = true)
        val buttonA = ControlPlacement(type = ControlType.BUTTON_A, visible = true)
        val preset = testPreset(controls = listOf(leftStick, rightStick, buttonA)).copy(
            leftMoveZoneEnabled = true,
            fpsRightZoneEnabled = true
        )

        // An enabled drag zone replaces the drawn stick control.
        assertFalse(preset.isControlRendered(leftStick))
        assertFalse(preset.isControlRendered(rightStick))
        assertTrue(preset.isControlRendered(buttonA))

        val zonesOff = preset.copy(leftMoveZoneEnabled = false, fpsRightZoneEnabled = false)
        assertTrue(zonesOff.isControlRendered(leftStick))
        assertTrue(zonesOff.isControlRendered(rightStick))
    }

    @Test
    fun stickDoubleTap_ignoresInvalidBindingsAndSanitizesPlacements() {
        val engine = XInputControllerEngine()
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.BUTTON_A to StickDoubleTapBinding(
                    ControlType.BUTTON_B,
                    mode = StickDoubleTapMode.HOLD_UNTIL_LIFT
                ),
                ControlType.LEFT_STICK to StickDoubleTapBinding(
                    ControlType.DPAD,
                    mode = StickDoubleTapMode.HOLD_UNTIL_LIFT
                ),
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    ControlType.SETTINGS,
                    mode = StickDoubleTapMode.HOLD_UNTIL_LIFT
                )
            )
        )
        engine.onStickDoubleTap(ControlType.LEFT_STICK)
        engine.onStickDoubleTap(ControlType.RIGHT_STICK)
        engine.onStickDoubleTap(ControlType.BUTTON_A)
        assertEquals(0, engine.state.value.buttonsMask)
        assertTrue(engine.state.value.activeSources.isEmpty())

        val normalizedValid = GridSnapper.normalizePlacement(
            ControlPlacement(
                type = ControlType.LEFT_STICK,
                doubleTapButton = ControlType.BUTTON_A,
                doubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
            )
        )
        assertEquals(ControlType.BUTTON_A, normalizedValid.doubleTapButton)
        assertEquals(StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP, normalizedValid.doubleTapMode)

        val normalizedHoldUntilLift = GridSnapper.normalizePlacement(
            ControlPlacement(
                type = ControlType.LEFT_STICK,
                doubleTapButton = ControlType.BUTTON_A,
                doubleTapMode = StickDoubleTapMode.HOLD_UNTIL_LIFT
            )
        )
        assertEquals(StickDoubleTapMode.HOLD_UNTIL_LIFT, normalizedHoldUntilLift.doubleTapMode)

        val normalizedButtonControl = GridSnapper.normalizePlacement(
            ControlPlacement(
                type = ControlType.BUTTON_A,
                doubleTapButton = ControlType.BUTTON_B,
                doubleTapMode = StickDoubleTapMode.HOLD_UNTIL_LIFT
            )
        )
        assertNull(normalizedButtonControl.doubleTapButton)
        assertEquals(StickDoubleTapMode.PRESS_ONCE, normalizedButtonControl.doubleTapMode)
    }

    @Test
    fun simultaneousMultiTouch_combinesLeftStickFpsLookDpadAndButtons() {
        val engine = XInputControllerEngine()

        engine.updateLeftStick(-0.8f, 0.5f)
        engine.updateFpsLookZoneStick(0.45f, -0.25f)
        engine.setButtonPressed(ControlType.BUTTON_A, true)
        engine.updateDPad(DPadDirectionState(up = true, right = true))

        val state = engine.state.value
        assertEquals(-0.8f, state.thumbLX, 0.001f)
        assertEquals(0.5f, state.thumbLY, 0.001f)
        assertEquals(0.45f, state.thumbRX, 0.001f)
        assertEquals(-0.25f, state.thumbRY, 0.001f)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_A) != 0)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_DPAD_UP) != 0)
        assertTrue((state.buttonsMask and XInputState.XINPUT_GAMEPAD_DPAD_RIGHT) != 0)
        assertEquals(20, state.toBinaryPacket().size)

        engine.resetAll()
        engine.updateLeftMoveZoneStick(0.7f, -0.6f)
        val touchMoveState = engine.state.value
        assertEquals(0.7f, touchMoveState.thumbLX, 0.001f)
        assertEquals(-0.6f, touchMoveState.thumbLY, 0.001f)
        assertTrue("Left Touch Move" in touchMoveState.activeSources)
    }

    @Test
    fun gridSnapper_usesPhysicalStepsForUniformSizingAndEdgeAnchors() {
        assertEquals(8f, GridSnapper.GRID_STEP_DP, 0.0001f)
        assertEquals(48f, GridSnapper.DEFAULT_CONTROL_SIZE_DP, 0.0001f)
        assertEquals(40f, GridSnapper.MIN_CONTROL_SIZE_DP, 0.0001f)
        assertEquals(0.48f, GridSnapper.DEFAULT_SCALE, 0.0001f)
        assertEquals(0.48f, GridSnapper.snapScale(0.48f), 0.001f)
        assertEquals(0.56f, GridSnapper.snapScale(0.53f), 0.001f)
        assertEquals(0.40f, GridSnapper.snapScale(0.1f), 0.001f)
        assertEquals(2.0f, GridSnapper.snapScale(5f), 0.001f)
        assertEquals(48f, GridSnapper.controlSizeDp(GridSnapper.DEFAULT_SCALE), 0.001f)
        assertEquals(40f, GridSnapper.controlSizeDp(GridSnapper.MIN_SCALE), 0.001f)
        assertEquals(0.80f, GridSnapper.snapOpacity(0.79f), 0.001f)

        // Right + bottom anchored control: edges land exactly on grid steps.
        val anchored = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = true,
            xSteps = 5,
            bottomSteps = 3,
            scale = GridSnapper.DEFAULT_SCALE
        )
        val bounds = anchored.resolveBoundsPx(
            canvasWidthPx = 1000f,
            canvasHeightPx = 500f,
            density = 2f
        )
        assertEquals(96, bounds.width)
        assertEquals(96, bounds.height)
        assertEquals(1000 - 5 * 16 - 96, bounds.left)
        assertEquals(500 - 3 * 16 - 96, bounds.top)

        // A neighbor one control width closer to the bottom edge docks flush (no overlap).
        val below = anchored.copy(bottomSteps = 3 + anchored.sizeSteps())
        val belowBounds = below.resolveBoundsPx(1000f, 500f, 2f)
        assertEquals(bounds.top, belowBounds.top + belowBounds.height)

        // A neighbor one control width further inboard docks flush against the left edge.
        val inboard = anchored.copy(xSteps = 5 + anchored.widthSteps())
        val inboardBounds = inboard.resolveBoundsPx(1000f, 500f, 2f)
        assertEquals(bounds.left, inboardBounds.left + inboardBounds.width)

        // Normalization snaps scale and keeps step offsets valid.
        val unnormalized = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = true,
            xSteps = 5,
            bottomSteps = -2,
            scale = 1.23f
        )
        val normalized = GridSnapper.normalizePlacement(unnormalized)
        assertEquals(1.2f, normalized.scale, 0.001f)
        assertTrue(normalized.anchorRight)
        assertEquals(5, normalized.xSteps)
        assertEquals(0, normalized.bottomSteps)
    }

    @Test
    fun shizukuStatus_resolvesStagesAndModeLabelsCorrectly() {
        assertEquals(
            ShizukuConnectionStage.NOT_INSTALLED,
            ShizukuStatus(isShizukuInstalled = false, isBinderAlive = false).stage
        )
        assertEquals(
            ShizukuConnectionStage.SERVICE_STOPPED,
            ShizukuStatus(isShizukuInstalled = true, isBinderAlive = false).stage
        )
        assertEquals(
            ShizukuConnectionStage.PERMISSION_REQUIRED,
            ShizukuStatus(isShizukuInstalled = true, isBinderAlive = true, isPermissionGranted = false).stage
        )
        assertEquals(
            ShizukuConnectionStage.CONNECTING,
            ShizukuStatus(
                isShizukuInstalled = true,
                isBinderAlive = true,
                isPermissionGranted = true,
                isServiceConnected = false
            ).stage
        )
        val shellConnected = ShizukuStatus(
            isShizukuInstalled = true,
            isBinderAlive = true,
            isPermissionGranted = true,
            isServiceConnected = true,
            remoteUid = 2000
        )
        assertEquals(ShizukuConnectionStage.CONNECTED, shellConnected.stage)
        assertTrue(shellConnected.modeLabel.contains("2000"))

        val rootFallback = shellConnected.copy(
            remoteUid = 0,
            uinputWritable = true,
            backendMode = "INJECT_EVENTS_ONLY"
        )
        assertFalse(rootFallback.isHardwareSpoofed)
        assertTrue(rootFallback.modeLabel.contains("Root UID 0"))
        assertTrue(rootFallback.modeLabel.contains("INJECT_EVENTS_ONLY"))

        val standby = shellConnected.copy(
            virtualDeviceId = -1,
            backendMode = "STANDBY"
        )
        assertFalse(standby.isHardwareSpoofed)
        assertTrue(standby.modeLabel.contains("Standby"))
        assertTrue(standby.modeLabel.contains("Overlay Off"))

        val hardwareSpoofed = shellConnected.copy(
            virtualDeviceId = 14,
            backendMode = "UHID_XBOX"
        )
        assertTrue(hardwareSpoofed.isHardwareSpoofed)
        assertTrue(hardwareSpoofed.modeLabel.contains("Spoofed Xbox Pad #14"))
        assertTrue(hardwareSpoofed.modeLabel.contains("UHID_XBOX"))
        assertEquals(
            rikka.shizuku.ShizukuProvider.MANAGER_APPLICATION_ID,
            com.example.shizuku.ShizukuBridgeManager.SHIZUKU_PACKAGE
        )
    }

    @Test
    fun engineCallback_emitsStateUpdatesForShizukuForwarding() {
        val engine = XInputControllerEngine()
        val captured = mutableListOf<XInputState>()
        engine.onStateUpdated = { captured.add(it) }

        engine.setButtonPressed(ControlType.BUTTON_X, true)
        engine.updateLeftStick(0.5f, -0.5f)
        engine.resetAll()

        assertEquals(3, captured.size)
        assertTrue((captured[0].buttonsMask and XInputState.XINPUT_GAMEPAD_X) != 0)
        assertEquals(0.5f, captured[1].thumbLX, 0.001f)
        assertEquals(0, captured[2].buttonsMask)
        assertEquals(0f, captured[2].thumbLX, 0.001f)
    }

    @Test
    fun virtualXboxHidProtocol_encodes14ByteReportsAndRegisterPayloads() {
        val neutral = com.example.shizuku.VirtualXboxHidProtocol.buildUhidReportBytes(
            0, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f
        )
        assertEquals(14, neutral.size)
        assertEquals(0x01, neutral[0])
        assertEquals(0, neutral[1])
        assertEquals(0, neutral[2])
        assertEquals(0, neutral[3]) // Null hat

        val active = com.example.shizuku.VirtualXboxHidProtocol.buildUhidReportBytes(
            buttonsMask = XInputState.XINPUT_GAMEPAD_A or
                XInputState.XINPUT_GAMEPAD_X or
                XInputState.XINPUT_GAMEPAD_RIGHT_SHOULDER or
                XInputState.XINPUT_GAMEPAD_START,
            leftTrigger = 1.0f,
            rightTrigger = 0.5f,
            thumbLX = 1.0f,
            thumbLY = -1.0f,
            thumbRX = 0.5f,
            thumbRY = 0f,
            hatX = 1f,
            hatY = -1f
        )
        assertEquals(14, active.size)
        // Byte 1 bits: A (bit 0 = 1), X (bit 3 = 8), RB (bit 7 = 128) => 137
        assertEquals(1 or 8 or 128, active[1])
        // Byte 2 bits: L2 (bit 8 -> bit 0 = 1), R2 (bit 9 -> bit 1 = 2), START (bit 11 -> bit 3 = 8) => 11
        assertEquals(1 or 2 or 8, active[2])
        // Hat NE = 2
        assertEquals(2, active[3])
        // LT = 255, RT = 128
        assertEquals(255, active[12])
        assertEquals(128, active[13])

        val uhidReg = com.example.shizuku.VirtualXboxHidProtocol.buildUhidRegisterJson(1)
        assertTrue(uhidReg.contains("\"command\":\"register\""))
        assertTrue(uhidReg.contains("\"Xbox Wireless Controller\""))
        assertTrue(uhidReg.contains("\"bus\":\"bluetooth\""))

        val uhidReport = com.example.shizuku.VirtualXboxHidProtocol.buildUhidReportJson(1, active)
        assertTrue(uhidReport.contains("\"command\":\"report\""))
        assertTrue(uhidReport.contains("\"report\":[1,137,11,2,"))

        val uinputReg = com.example.shizuku.VirtualXboxHidProtocol.buildUinputRegisterJson(1)
        assertTrue(uinputReg.contains("\"UI_SET_ABSBIT\""))
        assertTrue(uinputReg.contains("\"Microsoft X-Box 360 pad\""))
        assertTrue(uinputReg.contains("\"abs_info\":["))
        assertTrue(uinputReg.contains("\"fuzz\":0,\"flat\":0"))
        assertFalse(uinputReg.contains("\"fuzz\":16"))
        assertFalse(uinputReg.contains("\"flat\":128"))

        val uinputInject = com.example.shizuku.VirtualXboxHidProtocol.buildUinputInjectJson(1, listOf(1, 304, 1, 0, 0, 0))
        assertTrue(uinputInject.contains("\"command\":\"inject\""))
        assertTrue(uinputInject.contains("\"events\":[1,304,1,0,0,0]"))
    }

    @Test
    fun fpsMouseLookFilter_isSmoothResponsiveAndRefreshRateIndependentForMobileShooterFeel() {
        val preset = testPreset()
        assertTrue(preset.triggerDragAimEnabled)
        assertEquals(4.0f, com.example.xinput.TouchMouseLookFilter.DEFAULT_SENSITIVITY, 0.0001f)
        assertEquals(4.0f, preset.fpsLookSensitivity, 0.0001f)

        // 0. Perceptual 1-10 displayed scale calibration (stored levels 0-9):
        //    - Stored level 3 matches legacy 6.0x threshold (21.3 / 6.0 = 3.55 dp)
        //    - Each +1 step boosts perceptual turn speed by 25% (fullStickDp scales by 1 / 1.25)
        assertEquals(
            21.3f / 6.0f,
            com.example.xinput.TouchMouseLookFilter.fullStickDp(3.0f),
            0.0001f
        )
        for (level in 0..8) {
            val slowerDp = com.example.xinput.TouchMouseLookFilter.fullStickDp(level.toFloat())
            val fasterDp = com.example.xinput.TouchMouseLookFilter.fullStickDp((level + 1).toFloat())
            assertEquals(1.25f, slowerDp / fasterDp, 0.0001f)
        }

        // 1. Sub-threshold settle stays exact zero, and uneven sub-frame bursts + 0-delta multi-touch
        //    events produce the exact same VSync output without timestamp-jitter chop
        val zeroFilter = com.example.xinput.TouchMouseLookFilter()
        zeroFilter.onPointerDown(1000L)
        val (zx, zy) = zeroFilter.onPointerMove(0.004f, -0.004f, 1016L, sensitivity = 5.0f)
        assertEquals(0f, zx, 0.0001f)
        assertEquals(0f, zy, 0.0001f)

        val steadyFilter = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
        steadyFilter.accumulateDelta(1.4f, 0f, sensitivity = 3.0f)
        val steadyOut = steadyFilter.stepFrame(16.67f, sensitivity = 3.0f, antiDeadzone = 0.14f)!!

        val burstyFilter = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
        burstyFilter.accumulateDelta(1.1f, 0f, sensitivity = 3.0f)
        burstyFilter.accumulateDelta(0f, 0f, sensitivity = 3.0f) // 0-delta multi-touch event must not drop output
        burstyFilter.accumulateDelta(0.3f, 0f, sensitivity = 3.0f)
        val burstyOut = burstyFilter.stepFrame(16.67f, sensitivity = 3.0f, antiDeadzone = 0.14f)!!
        assertEquals(steadyOut.first, burstyOut.first, 0.0001f)
        assertEquals(steadyOut.second, burstyOut.second, 0.0001f)

        // 2. Same physical thumb speed at 60Hz (16.67ms VSync) vs 120Hz (8.33ms VSync) reaches matching deflection
        val filter60 = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
        val filter120 = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }

        var out60 = 0f to 0f
        for (frame in 1..8) {
            filter60.accumulateDelta(1.4f, 0f, sensitivity = 3.0f)
            out60 = filter60.stepFrame(16f, sensitivity = 3.0f, antiDeadzone = 0.14f)!!
        }
        var out120 = 0f to 0f
        for (frame in 1..16) {
            filter120.accumulateDelta(0.7f, 0f, sensitivity = 3.0f)
            out120 = filter120.stepFrame(8f, sensitivity = 3.0f, antiDeadzone = 0.14f)!!
        }
        assertEquals(out60.first, out120.first, 0.025f)
        assertEquals(0f, out60.second, 0.001f)

        // 3. Sensitivity clamps to [0, 9] stored levels (displayed 1-10)
        val belowMin = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(1.4f, 0f, 16L, sensitivity = -2.0f, antiDeadzone = 0.14f)
        val atMin = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(1.4f, 0f, 16L, sensitivity = 0.0f, antiDeadzone = 0.14f)
        assertEquals(atMin.first, belowMin.first, 0.001f)

        val aboveMax = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(1.4f, 0f, 16L, sensitivity = 12.5f, antiDeadzone = 0.14f)
        val atMax = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(1.4f, 0f, 16L, sensitivity = 9.0f, antiDeadzone = 0.14f)
        assertEquals(atMax.first, aboveMax.first, 0.001f)
        assertTrue(atMax.first > atMin.first)

        // 4. Vertical pitch gain gives responsive up/down look compared to equal horizontal motion
        val horizOnly = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(1.2f, 0f, 16L, sensitivity = 3.0f, antiDeadzone = 0.14f)
        val vertOnly = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            .onPointerMove(0f, 1.2f, 16L, sensitivity = 3.0f, antiDeadzone = 0.14f)
        assertTrue("Vertical look (${vertOnly.second}) should be boosted over horizontal (${horizOnly.first})",
            kotlin.math.abs(vertOnly.second) > kotlin.math.abs(horizOnly.first))

        // 5. Fast flick saturates smoothly to max deflection in diagonal direction
        val flickFilter = com.example.xinput.TouchMouseLookFilter()
        flickFilter.onPointerDown(0L)
        val (fx, fy) = flickFilter.onPointerMove(18f, -18f, 16L, sensitivity = 5.0f, antiDeadzone = 0.14f)
        assertTrue(fx > 0.50f)
        assertTrue(fy < -0.75f)
        assertTrue(kotlin.math.hypot(fx, fy) > 0.99f)

        // 6. VSync spring decay glides anchor back to exact zero cleanly and then stops emitting
        var settledToZero = false
        for (step in 1..25) {
            val decayed = flickFilter.stepFrame(16.67f, sensitivity = 5.0f, antiDeadzone = 0.14f)
            if (decayed != null && decayed.first == 0f && decayed.second == 0f) {
                settledToZero = true
                break
            }
        }
        assertTrue(settledToZero)
        assertEquals(null, flickFilter.stepFrame(16.67f, sensitivity = 5.0f))

        // 7. Smooth anti-deadzone ramp, step-3 (= legacy 6.0x) pan, and default step-5 responsiveness
        fun steadyOutputForSpeed(dpPerSec: Float, sensitivity: Float): Float {
            val f = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
            val stepDp = dpPerSec * 0.016f
            var out = 0f
            for (frame in 1..10) {
                f.accumulateDelta(stepDp, 0f, sensitivity = sensitivity)
                out = f.stepFrame(16f, sensitivity = sensitivity, antiDeadzone = 0.14f)?.first ?: 0f
            }
            return out
        }
        val creep = steadyOutputForSpeed(4f, sensitivity = 1.0f)
        val slowAim = steadyOutputForSpeed(45f, sensitivity = 3.0f)
        val normalPanAt3 = steadyOutputForSpeed(120f, sensitivity = 3.0f)
        val normalPanAt5 = steadyOutputForSpeed(120f, sensitivity = 5.0f)
        assertTrue("Micro creep ($creep) should ramp smoothly from zero instead of jumping straight to 0.14", creep in 0.02f..0.139f)
        assertTrue("Slow aim ($slowAim) should clear deadzone smoothly", slowAim in 0.25f..0.60f)
        assertTrue("Normal thumb pan at step 3 (= legacy 6.0x) ($normalPanAt3) should be crisp", normalPanAt3 > 0.70f)
        assertTrue("Default step 5 ($normalPanAt5) should be faster than step 3 ($normalPanAt3)", normalPanAt5 >= normalPanAt3)

        // 8. Direction reversal snaps cleanly past zero on the first opposing swipe
        val reversalFilter = com.example.xinput.TouchMouseLookFilter().apply { onPointerDown(0L) }
        for (i in 1..4) {
            reversalFilter.accumulateDelta(6.4f, 0f, sensitivity = 5.0f)
            reversalFilter.stepFrame(16f, sensitivity = 5.0f, antiDeadzone = 0.14f)
        }
        reversalFilter.accumulateDelta(-6.4f, 0f, sensitivity = 5.0f)
        val (revX, _) = reversalFilter.stepFrame(16f, sensitivity = 5.0f, antiDeadzone = 0.14f)!!
        assertTrue("Immediate reversal should turn negative on first opposing swipe ($revX)", revX < -0.25f)
    }

    @Test
    fun controlDragHelper_snapsEdgesToGridStepsAndDocksControls() {
        // Density 2 -> 8dp step = 16px; a 48dp control is 96px on a 2000x1024 canvas.
        val start = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 10
        )
        val moved = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 160f,
            totalDeltaYPx = -80f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1024f,
            densityPx = 2f
        )
        assertFalse(moved.anchorRight)
        assertEquals(20, moved.xSteps)
        assertEquals(15, moved.bottomSteps)

        val movedBounds = moved.resolveBoundsPx(2000f, 1024f, 2f)
        assertEquals(0, movedBounds.left % 16)
        assertEquals(0, movedBounds.top % 16)

        // Dragging across the middle flips the anchor to the closest edge.
        val rightSide = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 1400f,
            totalDeltaYPx = 0f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1000f,
            densityPx = 2f
        )
        assertTrue(rightSide.anchorRight)

        // Hit testing uses anchored bounds. L3 sits directly next to LEFT_STICK.
        val preset = testPreset(
            controls = listOf(
                ControlPlacement(
                    type = ControlType.LEFT_STICK,
                    anchorRight = false,
                    xSteps = 10,
                    bottomSteps = 10,
                    visible = true
                ),
                ControlPlacement(
                    type = ControlType.BUTTON_L3,
                    anchorRight = false,
                    xSteps = 16,
                    bottomSteps = 10,
                    visible = true
                )
            )
        )
        // Canvas 1000x500 px at density 2: 16px step, 48dp control is 96px.
        // L3 xSteps 16 -> left 256, center 304; bottomSteps 10 -> top 500 - 160 - 96 = 244, center 292.
        val hitL3 = com.example.ui.gamepad.ControlDragHelper.findHitControl(
            touchX = 304f,
            touchY = 292f,
            controls = preset.controls,
            selectedControl = ControlType.LEFT_STICK,
            canvasWidthPx = 1000f,
            canvasHeightPx = 500f,
            effectiveScaleMultiplier = 1f,
            densityPx = 2.0f
        )
        assertEquals(ControlType.BUTTON_L3, hitL3?.type)

        val hitStick = com.example.ui.gamepad.ControlDragHelper.findHitControl(
            touchX = 208f,
            touchY = 292f,
            controls = preset.controls,
            selectedControl = ControlType.BUTTON_L3,
            canvasWidthPx = 1000f,
            canvasHeightPx = 500f,
            effectiveScaleMultiplier = 1f,
            densityPx = 2.0f
        )
        assertEquals(ControlType.LEFT_STICK, hitStick?.type)
    }

    @Test
    fun controlDragHelper_anchorsByHorizontalThirdAndUsesOneVerticalGrid() {
        val start = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 10
        )
        // Density 2 -> 16px steps; a 48dp control is 96px. On a 1010px tall canvas the one
        // bottom-anchored vertical grid reaches every row. The top row grows by the 2px
        // remainder so the control reaches the top edge while its bottom stays on the grid.
        val topDocked = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 0f,
            totalDeltaYPx = -2000f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1010f,
            densityPx = 2f
        )
        assertEquals(57, topDocked.bottomSteps)
        val topBounds = topDocked.resolveBoundsPx(2000f, 1010f, 2f)
        assertEquals(0, topBounds.top)
        assertEquals(98, topBounds.height)
        assertEquals(0, (1010 - (topBounds.top + topBounds.height)) % 16)
        // A control one row below the top edge keeps its full grid-aligned height.
        val belowTopBounds = topDocked.copy(bottomSteps = 56).resolveBoundsPx(2000f, 1010f, 2f)
        assertEquals(18, belowTopBounds.top)
        assertEquals(96, belowTopBounds.height)

        // A neighbor stacked above a row near the vertical center stays on the same grid.
        val centerRow = start.copy(bottomSteps = 28)
        val centerRowBounds = centerRow.resolveBoundsPx(2000f, 1010f, 2f)
        val aboveRow = centerRow.copy(bottomSteps = 34)
        val aboveBounds = aboveRow.resolveBoundsPx(2000f, 1010f, 2f)
        assertEquals(centerRowBounds.top, aboveBounds.top + aboveBounds.height)

        // Left third -> left anchor.
        val leftSide = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 100f,
            totalDeltaYPx = 0f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1024f,
            densityPx = 2f
        )
        assertFalse(leftSide.anchorCenterX)
        assertFalse(leftSide.anchorRight)

        // Middle third -> center anchor.
        val centered = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 792f,
            totalDeltaYPx = -304f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1024f,
            densityPx = 2f
        )
        assertTrue(centered.anchorCenterX)
        assertFalse(centered.anchorRight)
        assertEquals(0, centered.xSteps)
        assertEquals(29, centered.bottomSteps)
        val centeredBounds = centered.resolveBoundsPx(2000f, 1024f, 2f)
        assertEquals(1000f, centeredBounds.centerX, 0.001f)
        assertEquals(512f, centeredBounds.centerY, 0.001f)
        val largerCentered = centered.resolveBoundsPx(2560f, 1600f, 2f)
        assertEquals(1280f, largerCentered.centerX, 0.001f)
        assertEquals(1040, largerCentered.top)

        // Off-center middle third stores a signed center offset.
        val nearCenter = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 820f,
            totalDeltaYPx = -304f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1024f,
            densityPx = 2f
        )
        assertTrue(nearCenter.anchorCenterX)
        assertEquals(2, nearCenter.xSteps)
        assertEquals(1000f + 2f * 16f, nearCenter.resolveBoundsPx(2000f, 1024f, 2f).centerX, 0.001f)

        // Right third -> right anchor.
        val rightSide = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = start,
            totalDeltaXPx = 1600f,
            totalDeltaYPx = 0f,
            canvasWidthPx = 2000f,
            canvasHeightPx = 1024f,
            densityPx = 2f
        )
        assertTrue(rightSide.anchorRight)
        assertFalse(rightSide.anchorCenterX)

    }

    @Test
    fun controlDragHelper_snapsHorizontallyBesideCenterAnchoredControl() {
        // Density 2 -> 16px step, 48dp control is 96px on a 1000x1000 canvas.
        val centered = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorCenterX = true,
            xSteps = 0,
            bottomSteps = 10
        )
        val centeredBounds = centered.resolveBoundsPx(1000f, 1000f, 2f)
        assertEquals(452, centeredBounds.left)

        val side = ControlPlacement(
            type = ControlType.BUTTON_B,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 10
        )
        val moved = com.example.ui.gamepad.ControlDragHelper.computeDraggedPlacement(
            start = side,
            totalDeltaXPx = 388f,
            totalDeltaYPx = 0f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            densityPx = 2f,
            neighbors = listOf(centered)
        )
        val movedBounds = moved.resolveBoundsPx(1000f, 1000f, 2f)
        assertEquals(centeredBounds.left + centeredBounds.width, movedBounds.left)
        assertEquals(centeredBounds.top, movedBounds.top)
        assertTrue(moved.anchorCenterX)
        assertEquals(6, moved.xSteps)
        val flush = ControlEdgeFlush.between(
            bounds = movedBounds,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            neighbors = listOf(centeredBounds, movedBounds)
        )
        assertTrue(flush.left)
        assertTrue(flush.grouped)
    }

    @Test
    fun editorPreviewScale_matchesCanvasToRealLandscapeScreen() {
        // Landscape phone screen 2400x1080: a 656x298 canvas is about 27% of the screen.
        val phoneScale = com.example.ui.gamepad.ControlDragHelper.editorPreviewScale(
            canvasWidthPx = 656f,
            canvasHeightPx = 298f,
            screenWidthPx = 2400f,
            screenHeightPx = 1080f
        )
        assertEquals(656f / 2400f, phoneScale, 0.0001f)

        // Portrait window metrics still use the landscape width as the reference.
        val portraitMetricsScale = com.example.ui.gamepad.ControlDragHelper.editorPreviewScale(
            canvasWidthPx = 656f,
            canvasHeightPx = 298f,
            screenWidthPx = 1080f,
            screenHeightPx = 2400f
        )
        assertEquals(phoneScale, portraitMetricsScale, 0.0001f)

        // A larger tablet screen scales the same canvas down more.
        val tabletScale = com.example.ui.gamepad.ControlDragHelper.editorPreviewScale(
            canvasWidthPx = 656f,
            canvasHeightPx = 298f,
            screenWidthPx = 2560f,
            screenHeightPx = 1600f
        )
        assertTrue(tabletScale < phoneScale)

        assertEquals(
            1f,
            com.example.ui.gamepad.ControlDragHelper.editorPreviewScale(
                canvasWidthPx = 0f,
                canvasHeightPx = 0f,
                screenWidthPx = 1000f,
                screenHeightPx = 500f
            ),
            0.0001f
        )
    }

    @Test
    fun controlEdgeFlush_squaresCornersOnDockedEdges() {
        val corner = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = false,
            xSteps = 0,
            bottomSteps = 0
        )
        val bounds = corner.resolveBoundsPx(1000f, 500f, 2f)
        val flush = ControlEdgeFlush.fromBounds(bounds, 1000f, 500f)
        assertTrue(flush.left)
        assertTrue(flush.bottom)
        assertFalse(flush.right)
        assertFalse(flush.top)

        val radii = com.example.ui.gamepad.controlCornerRadii(
            bounds.width.toFloat(),
            bounds.height.toFloat(),
            ButtonShape.CIRCLE,
            flush
        )
        assertEquals(0f, radii[0], 0.001f)
        assertEquals(0f, radii[2], 0.001f)
        assertEquals(0f, radii[3], 0.001f)
        assertTrue(radii[1] > 0f)

        val freeRadii = com.example.ui.gamepad.controlCornerRadii(
            200f, 200f, ButtonShape.CIRCLE, ControlEdgeFlush.NONE
        )
        freeRadii.forEach { radius -> assertEquals(100f, radius, 0.001f) }

        val rightAnchored = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = true,
            xSteps = 0,
            bottomSteps = 10
        )
        val rightFlush = ControlEdgeFlush.fromBounds(
            rightAnchored.resolveBoundsPx(1000f, 500f, 2f), 1000f, 500f
        )
        assertTrue(rightFlush.right)
        assertFalse(rightFlush.left)
        assertFalse(rightFlush.bottom)
    }

    @Test
    fun controlEdgeFlush_flattensSharedEdgesBetweenSameSizeControls() {
        // Density 2 -> 16px step, 48dp controls are 96px on a 2000x1000 canvas.
        val left = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 10
        )
        val right = ControlPlacement(
            type = ControlType.BUTTON_B,
            anchorRight = false,
            xSteps = 16,
            bottomSteps = 10
        )
        val above = ControlPlacement(
            type = ControlType.BUTTON_X,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 16
        )
        val leftBounds = left.resolveBoundsPx(2000f, 1000f, 2f)
        val rightBounds = right.resolveBoundsPx(2000f, 1000f, 2f)
        val aboveBounds = above.resolveBoundsPx(2000f, 1000f, 2f)
        val all = listOf(leftBounds, rightBounds, aboveBounds)

        val leftFlush = ControlEdgeFlush.between(leftBounds, 2000f, 1000f, all)
        assertTrue(leftFlush.right)
        assertTrue(leftFlush.top)
        assertFalse(leftFlush.left)
        assertFalse(leftFlush.bottom)

        val rightFlush = ControlEdgeFlush.between(rightBounds, 2000f, 1000f, all)
        assertTrue(rightFlush.left)
        assertFalse(rightFlush.top)
        assertFalse(rightFlush.right)
        assertFalse(rightFlush.bottom)

        val aboveFlush = ControlEdgeFlush.between(aboveBounds, 2000f, 1000f, all)
        assertTrue(aboveFlush.bottom)
        assertFalse(aboveFlush.top)

        // A different-sized touching control still shares the edge and flattens it.
        val bigger = ControlPlacement(
            type = ControlType.BUTTON_Y,
            anchorRight = false,
            xSteps = 16,
            bottomSteps = 10,
            scale = 1.5f
        )
        val biggerBounds = bigger.resolveBoundsPx(2000f, 1000f, 2f)
        assertEquals(leftBounds.left + leftBounds.width, biggerBounds.left)
        val differentSizeFlush = ControlEdgeFlush.between(
            leftBounds, 2000f, 1000f, listOf(leftBounds, biggerBounds)
        )
        assertTrue(differentSizeFlush.right)
        assertTrue(differentSizeFlush.grouped)

        // A neighbor that shares only part of the edge still flattens that edge.
        val offset = right.copy(bottomSteps = 15)
        val offsetBounds = offset.resolveBoundsPx(2000f, 1000f, 2f)
        assertEquals(leftBounds.left + leftBounds.width, offsetBounds.left)
        val partialFlush = ControlEdgeFlush.between(
            leftBounds, 2000f, 1000f, listOf(leftBounds, offsetBounds)
        )
        assertTrue(partialFlush.right)
        assertTrue(partialFlush.grouped)
        assertTrue(leftFlush.grouped)
        assertFalse(ControlEdgeFlush.between(
            rightBounds, 2000f, 1000f, listOf(rightBounds)
        ).grouped)

        val radii = com.example.ui.gamepad.controlCornerRadii(
            leftBounds.width.toFloat(),
            leftBounds.height.toFloat(),
            ButtonShape.CIRCLE,
            leftFlush
        )
        assertEquals(0f, radii[0], 0.001f)
        assertEquals(0f, radii[1], 0.001f)
        assertEquals(0f, radii[2], 0.001f)
        assertEquals(48f, radii[3], 0.001f)
    }

    @Test
    fun marqueeAndGroupDrag_selectAndMoveTemporaryGroup() {
        val preset = ControllerPreset(
            id = "group-test",
            name = "Group Test",
            description = "",
            category = PresetCategory.CUSTOM,
            isBuiltIn = false,
            controls = listOf(
                ControlPlacement(
                    type = ControlType.BUTTON_A,
                    anchorRight = false,
                    xSteps = 10,
                    bottomSteps = 10,
                    visible = true
                ),
                ControlPlacement(
                    type = ControlType.BUTTON_B,
                    anchorRight = false,
                    xSteps = 16,
                    bottomSteps = 10,
                    visible = true
                ),
                ControlPlacement(
                    type = ControlType.BUTTON_X,
                    anchorRight = true,
                    xSteps = 5,
                    bottomSteps = 60,
                    visible = true
                )
            )
        )
        // Density 2 -> 16px step, 96px control. A: 160..256 x 744..840, B: 256..352 x 744..840.
        val marquee = com.example.ui.gamepad.ControlDragHelper.SelectionRect.fromPoints(
            60f, 700f, 400f, 950f
        )
        val hits = com.example.ui.gamepad.ControlDragHelper.marqueeHitControls(
            rect = marquee,
            controls = preset.controls,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            densityPx = 2f
        )
        assertEquals(
            setOf(ControlType.BUTTON_A, ControlType.BUTTON_B),
            hits.map { it.type }.toSet()
        )

        val emptyHits = com.example.ui.gamepad.ControlDragHelper.marqueeHitControls(
            rect = com.example.ui.gamepad.ControlDragHelper.SelectionRect.fromPoints(
                600f, 100f, 650f, 150f
            ),
            controls = preset.controls,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            densityPx = 2f
        )
        assertTrue(emptyHits.isEmpty())

        val moved = com.example.ui.gamepad.ControlDragHelper.computeGroupDraggedPlacements(
            starts = hits,
            leaderType = ControlType.BUTTON_A,
            totalDeltaXPx = 160f,
            totalDeltaYPx = -80f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            densityPx = 2f
        )
        val movedA = moved[ControlType.BUTTON_A]!!
        val movedB = moved[ControlType.BUTTON_B]!!
        assertTrue(movedA.anchorCenterX)
        assertTrue(movedB.anchorCenterX)
        assertEquals(-8, movedA.xSteps)
        assertEquals(15, movedA.bottomSteps)
        assertEquals(-2, movedB.xSteps)
        assertEquals(15, movedB.bottomSteps)

        val aBefore = hits.first { it.type == ControlType.BUTTON_A }.resolveBoundsPx(1000f, 1000f, 2f)
        val aAfter = movedA.resolveBoundsPx(1000f, 1000f, 2f)
        val bBefore = hits.first { it.type == ControlType.BUTTON_B }.resolveBoundsPx(1000f, 1000f, 2f)
        val bAfter = movedB.resolveBoundsPx(1000f, 1000f, 2f)
        assertEquals(164, aAfter.left - aBefore.left)
        assertEquals(-80, aAfter.top - aBefore.top)
        assertEquals(aAfter.left - aBefore.left, bAfter.left - bBefore.left)
        assertEquals(aAfter.top - aBefore.top, bAfter.top - bBefore.top)
    }

    @Test
    fun marqueeGroupDrag_preservesSpacingWhenMemberIsDockedToCenter() {
        val leader = ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = false,
            xSteps = 10,
            bottomSteps = 10,
            visible = true
        )
        val centered = ControlPlacement(
            type = ControlType.BUTTON_B,
            anchorCenterX = true,
            xSteps = -2,
            bottomSteps = 0,
            visible = true
        )
        val starts = listOf(leader, centered)
        val leaderBefore = leader.resolveBoundsPx(1000f, 1000f, 2f)
        val centeredBefore = centered.resolveBoundsPx(1000f, 1000f, 2f)
        assertEquals(420, centeredBefore.left)

        val moved = com.example.ui.gamepad.ControlDragHelper.computeGroupDraggedPlacements(
            starts = starts,
            leaderType = ControlType.BUTTON_A,
            totalDeltaXPx = 48f,
            totalDeltaYPx = 0f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 1000f,
            densityPx = 2f
        )
        val leaderAfter = moved.getValue(ControlType.BUTTON_A).resolveBoundsPx(1000f, 1000f, 2f)
        val centeredAfter = moved.getValue(ControlType.BUTTON_B).resolveBoundsPx(1000f, 1000f, 2f)
        assertEquals(48, leaderAfter.left - leaderBefore.left)
        assertEquals(48, centeredAfter.left - centeredBefore.left)
        assertEquals(
            centeredBefore.left - leaderBefore.left,
            centeredAfter.left - leaderAfter.left
        )
        assertEquals(centeredBefore.top, centeredAfter.top)
    }

    @Test
    fun buttonShapeAndToggle_computeEffectiveDimensionsAndPreserveDefaults() {
        // Face button A defaults to CIRCLE at 48dp and toggleable = false
        val defaultA = ControlPlacement(type = ControlType.BUTTON_A)
        assertEquals(ButtonShape.CIRCLE, defaultA.resolvedShape())
        assertFalse(defaultA.toggleable)
        assertEquals(48f, defaultA.effectiveWidthDp(), 0.01f)
        assertEquals(48f, defaultA.effectiveHeightDp(), 0.01f)

        // The smallest allowed control is 40dp
        val smallestA = defaultA.copy(scale = GridSnapper.MIN_SCALE)
        assertEquals(40f, smallestA.effectiveWidthDp(), 0.01f)
        assertEquals(40f, smallestA.effectiveHeightDp(), 0.01f)

        // PILL expands width on whole grid steps while keeping grid-aligned height
        val pillA = defaultA.copy(shape = ButtonShape.PILL, toggleable = true, scale = 1.5f)
        assertEquals(ButtonShape.PILL, pillA.resolvedShape())
        assertTrue(pillA.toggleable)
        val pillHeightSteps = GridSnapper.controlSizeSteps(1.5f)
        assertEquals(pillHeightSteps * GridSnapper.GRID_STEP_DP, pillA.effectiveHeightDp(), 0.01f)
        assertEquals(
            GridSnapper.pillWidthSteps(pillHeightSteps) * GridSnapper.GRID_STEP_DP,
            pillA.effectiveWidthDp(),
            0.01f
        )

        // Every control type shares the same 48dp default base size and circle default shape
        val allTypes = ControlType.entries
        allTypes.forEach { type ->
            assertEquals(48f, type.baseWidthDp, 0.01f)
            assertEquals(48f, type.baseHeightDp, 0.01f)
            assertEquals(ButtonShape.CIRCLE, type.defaultShape)
            assertEquals(48f to 48f, type.sizeDpFor(ButtonShape.CIRCLE))
            assertEquals(48f to 48f, type.sizeDpFor(ButtonShape.ROUNDED))
            assertEquals(48f to 48f, type.sizeDpFor(ButtonShape.SQUARE))
            if (type.supportsShape) {
                assertEquals(72f to 48f, type.sizeDpFor(ButtonShape.PILL))
            } else {
                assertEquals(48f to 48f, type.sizeDpFor(ButtonShape.PILL))
            }
        }

        val squareRt = ControlPlacement(
            type = ControlType.TRIGGER_RT,
            shape = ButtonShape.SQUARE
        )
        assertEquals(48f, squareRt.effectiveWidthDp(), 0.01f)
        assertEquals(48f, squareRt.effectiveHeightDp(), 0.01f)

        // D-Pad has no custom sizing: same 48dp base, circle default, shape optional
        assertTrue(ControlType.DPAD.supportsShape)
        assertFalse(ControlType.DPAD.supportsToggle)
        val defaultDpad = ControlPlacement(type = ControlType.DPAD)
        assertEquals(ButtonShape.CIRCLE, defaultDpad.resolvedShape())
        assertEquals(48f, defaultDpad.effectiveWidthDp(), 0.01f)
        assertEquals(48f, defaultDpad.effectiveHeightDp(), 0.01f)
        val pillDpad = defaultDpad.copy(shape = ButtonShape.PILL)
        assertEquals(ButtonShape.PILL, pillDpad.resolvedShape())
        assertEquals(72f, pillDpad.effectiveWidthDp(), 0.01f)
        assertEquals(48f, pillDpad.effectiveHeightDp(), 0.01f)

        // Non-shapeable sticks ignore shape overrides and stay square at 48dp
        val stick = ControlPlacement(
            type = ControlType.LEFT_STICK,
            shape = ButtonShape.PILL
        )
        assertFalse(ControlType.LEFT_STICK.supportsShape)
        assertFalse(ControlType.LEFT_STICK.supportsToggle)
        assertEquals(48f, stick.effectiveWidthDp(), 0.01f)
        assertEquals(48f, stick.effectiveHeightDp(), 0.01f)
    }

    @Test
    fun profileBackupCodec_roundTripsFullProfilesBindingsAndSinglePreset() {
        val customPreset = testPreset()
            .copy(
                id = "preset_custom_abc123",
                name = "Arena Custom",
                opacity = 0.85f
            )
            .let { base ->
                base.updatePlacement(
                    base.placementFor(ControlType.BUTTON_A).copy(
                        shape = ButtonShape.PILL,
                        toggleable = true,
                        scale = 1.28f
                    )
                )
            }
        val otherPreset = testPreset(id = "preset_other", name = "Other Preset")
        val bindings = listOf(
            AppPresetBinding(
                packageName = "com.example.game",
                appLabel = "Arena Shooter",
                presetId = customPreset.id
            )
        )

        val encoded = ProfileBackupCodec.encodeBackup(
            presets = listOf(otherPreset, customPreset),
            bindings = bindings,
            defaultPresetId = customPreset.id,
            exportedAtEpochMs = 1700000000000L
        )
        val decoded = ProfileBackupCodec.decodeBackup(encoded)

        assertEquals(2, decoded.presets.size)
        assertEquals(customPreset.id, decoded.defaultPresetId)
        assertEquals(1, decoded.bindings.size)
        assertEquals("com.example.game", decoded.bindings.first().packageName)

        val restoredCustom = decoded.presets.first { it.id == customPreset.id }
        assertEquals("Arena Custom", restoredCustom.name)
        assertEquals(0.85f, restoredCustom.opacity, 0.001f)
        val restoredA = restoredCustom.placementFor(ControlType.BUTTON_A)
        assertEquals(ButtonShape.PILL, restoredA.shape)
        assertTrue(restoredA.toggleable)
        assertEquals(1.28f, restoredA.scale, 0.001f)

        // Single-preset export roundtrip
        val singleJson = ProfileBackupCodec.encodeSinglePreset(customPreset, exportedAtEpochMs = 1700000000000L)
        val decodedSingle = ProfileBackupCodec.decodeBackup(singleJson)
        assertEquals(1, decodedSingle.presets.size)
        assertEquals(customPreset.id, decodedSingle.presets.first().id)

        // Invalid JSON raises IllegalArgumentException
        var threw = false
        try {
            ProfileBackupCodec.decodeBackup("{not valid json")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun profileBackupCodec_roundTripsAndSanitizesAdsButtonBindings() {
        val preset = testPreset(id = "preset_ads", name = "ADS Shooter")
            .let { base ->
                base.updatePlacement(
                    base.placementFor(ControlType.TRIGGER_RT).copy(adsButton = ControlType.TRIGGER_LT)
                )
            }
            .let { base ->
                base.updatePlacement(
                    base.placementFor(ControlType.BUTTON_A).copy(adsButton = ControlType.LEFT_STICK)
                )
            }

        val encoded = ProfileBackupCodec.encodeSinglePreset(preset, exportedAtEpochMs = 1700000000000L)
        val restored = ProfileBackupCodec.decodeBackup(encoded).presets.single()
        assertEquals(ControlType.TRIGGER_LT, restored.placementFor(ControlType.TRIGGER_RT).adsButton)
        assertEquals(ControlType.LEFT_STICK, restored.placementFor(ControlType.BUTTON_A).adsButton)

        val withInvalidAds = preset
            .updatePlacement(
                preset.placementFor(ControlType.TRIGGER_LT).copy(adsButton = ControlType.TRIGGER_LT)
            )
            .updatePlacement(
                preset.placementFor(ControlType.TRIGGER_RT).copy(adsButton = ControlType.SETTINGS)
            )
            .updatePlacement(
                preset.placementFor(ControlType.SETTINGS).copy(adsButton = ControlType.BUTTON_A)
            )
        val normalized = ProfileBackupCodec.normalizePreset(withInvalidAds)
        assertEquals(ControlType.LEFT_STICK, normalized.placementFor(ControlType.BUTTON_A).adsButton)
        assertEquals(null, normalized.placementFor(ControlType.TRIGGER_LT).adsButton)
        assertEquals(null, normalized.placementFor(ControlType.TRIGGER_RT).adsButton)
        assertEquals(null, normalized.placementFor(ControlType.SETTINGS).adsButton)
    }

    @Test
    fun sliderStepping_snapsOpacitySensitivityAndDeadzoneToStepGrid() {
        assertEquals(0.80f, GridSnapper.snapOpacity(0.79f), 0.0001f)
        assertEquals(0.15f, GridSnapper.snapOpacity(0.05f), 0.0001f)
        assertEquals(1.00f, GridSnapper.snapOpacity(1.20f), 0.0001f)

        assertEquals(3.0f, com.example.xinput.TouchMouseLookFilter.snapSensitivity(2.58f), 0.0001f)
        assertEquals(0.0f, com.example.xinput.TouchMouseLookFilter.snapSensitivity(0.40f), 0.0001f)
        assertEquals(5.0f, com.example.xinput.TouchMouseLookFilter.snapSensitivity(5.0f), 0.0001f)
        assertEquals(7.0f, com.example.xinput.TouchMouseLookFilter.snapSensitivity(7.40f), 0.0001f)
        assertEquals(9.0f, com.example.xinput.TouchMouseLookFilter.snapSensitivity(12.50f), 0.0001f)
        assertEquals("1 / 10", com.example.xinput.TouchMouseLookFilter.formatSensitivityLabel(0.0f))
        assertEquals("5 / 10", com.example.xinput.TouchMouseLookFilter.formatSensitivityLabel(4.0f))
        assertEquals("6 / 10", com.example.xinput.TouchMouseLookFilter.formatSensitivityLabel(5.0f))
        assertEquals("4 / 10", com.example.xinput.TouchMouseLookFilter.formatSensitivityLabel(2.58f))
        assertEquals("10 / 10", com.example.xinput.TouchMouseLookFilter.formatSensitivityLabel(9.0f))

        assertEquals(0.14f, com.example.xinput.TouchMouseLookFilter.snapAntiDeadzone(0.149f), 0.0001f)
        assertEquals(0.00f, com.example.xinput.TouchMouseLookFilter.snapAntiDeadzone(-0.10f), 0.0001f)
        assertEquals(0.28f, com.example.xinput.TouchMouseLookFilter.snapAntiDeadzone(0.50f), 0.0001f)

        assertEquals(0.50f, GridSnapper.snapTouchSplit(0.50f), 0.0001f)
        assertEquals(0.55f, GridSnapper.snapTouchSplit(0.53f), 0.0001f)
        assertEquals(0.45f, GridSnapper.snapTouchSplit(0.47f), 0.0001f)
        assertEquals(0.10f, GridSnapper.snapTouchSplit(0.01f), 0.0001f)
        assertEquals(0.90f, GridSnapper.snapTouchSplit(0.99f), 0.0001f)
    }

    @Test
    fun dpadFlickController_supportsSwipeFromAnywhereLeashReversalAndTapFallback() {
        val density = 2f
        val size = 232 // 116dp * 2

        // 1. Touch dead-center and flick up by 10dp (20px) -> immediate UP
        val flick = com.example.ui.gamepad.DPadFlickController()
        flick.onDown(116f, 116f)
        val tinyWobble = flick.onMove(116f, 110f, density, uptimeMs = 10L)
        assertFalse(tinyWobble.isFlickActive)
        assertEquals(DPadDirectionState(), tinyWobble.direction)

        val flickUp = flick.onMove(122f, 92f, density, uptimeMs = 20L) // slightly angled ~14 deg up-right -> clean UP
        assertTrue(flickUp.isFlickActive)
        assertTrue(flickUp.directionChanged)
        assertEquals(DPadDirectionState(up = true), flickUp.direction)

        // Very fast lift at 30ms (only 10ms elapsed) preserves minimum flick pulse
        val fastUpOutcome = flick.onUp(size, size, uptimeMs = 30L)
        assertTrue(fastUpOutcome.shouldDeferClearMs in 1L..45L)
        assertEquals(null, fastUpOutcome.tapPulseDirection)

        // 2. Touch left edge and swipe right -> fires RIGHT (never misfires LEFT)
        flick.onDown(24f, 116f)
        val swipeRight = flick.onMove(52f, 116f, density, uptimeMs = 100L)
        assertTrue(swipeRight.isFlickActive)
        assertEquals(DPadDirectionState(right = true), swipeRight.direction)

        // Continue dragging far right (90px past anchor -> leash follows), then jitter back 4dp (8px) -> stays RIGHT
        flick.onMove(160f, 116f, density, uptimeMs = 130L)
        val jitterHold = flick.onMove(152f, 116f, density, uptimeMs = 140L)
        assertEquals(DPadDirectionState(right = true), jitterHold.direction)

        // Slide back left past leashed anchor + threshold -> flips to LEFT smoothly without lifting
        val reverseLeft = flick.onMove(80f, 116f, density, uptimeMs = 160L)
        assertEquals(DPadDirectionState(left = true), reverseLeft.direction)

        // Held long enough -> instant clear on release
        val heldOutcome = flick.onUp(size, size, uptimeMs = 240L)
        assertEquals(0L, heldOutcome.shouldDeferClearMs)

        // 3. Deliberate 45-degree diagonal flick triggers both DOWN and RIGHT
        flick.onDown(116f, 116f)
        val diag = flick.onMove(140f, 140f, density, uptimeMs = 300L)
        assertEquals(DPadDirectionState(down = true, right = true), diag.direction)

        // 4. Quick tap on outer bottom arm without swiping yields a tap pulse on lift
        flick.onDown(116f, 200f)
        val quickTapOutcome = flick.onUp(size, size, uptimeMs = 340L)
        assertEquals(DPadDirectionState(down = true), quickTapOutcome.tapPulseDirection)

        // 5. Stationary hold on outer left arm engages after dwell timer
        flick.onDown(24f, 116f)
        assertEquals(DPadDirectionState(left = true), flick.onHoldDwellElapsed(size, size, uptimeMs = 490L))

        // 6. Pill-proportioned D-Pad outer tap normalization maps top/right icons cleanly
        assertEquals(
            DPadDirectionState(up = true),
            com.example.ui.gamepad.DPadFlickController.outerArmDirectionAt(168f, 40f, width = 336, height = 232)
        )
        assertEquals(
            DPadDirectionState(right = true),
            com.example.ui.gamepad.DPadFlickController.outerArmDirectionAt(290f, 116f, width = 336, height = 232)
        )
    }

    @Test
    fun buttonIconSize_neverExceedsHalfOfButtonHeightAcrossAllShapesAndScales() {
        val iconButtons = listOf(
            ControlType.TRIGGER_LT, ControlType.TRIGGER_RT,
            ControlType.BUTTON_LB, ControlType.BUTTON_RB,
            ControlType.BUTTON_L3, ControlType.BUTTON_R3,
            ControlType.BUTTON_BACK, ControlType.BUTTON_START,
            ControlType.SETTINGS
        )
        val scales = listOf(0.55f, 0.85f, 1.0f, 1.35f, 1.65f)
        iconButtons.forEach { type ->
            ButtonShape.entries.forEach { shape ->
                scales.forEach { scale ->
                    val placement = ControlPlacement(
                        type = type,
                        scale = scale,
                        shape = shape
                    )
                    val w = placement.effectiveWidthDp()
                    val h = placement.effectiveHeightDp()
                    val iconSize = com.example.ui.gamepad.buttonIconSizeDp(w, h)
                    assertTrue(
                        "Icon height ($iconSize) must be <= 50% of button height ($h) for $type/$shape/$scale",
                        iconSize <= h * 0.50f + 0.0001f
                    )
                    assertTrue(
                        "Icon size ($iconSize) must also fit within button width ($w) for $type/$shape/$scale",
                        iconSize <= w * 0.50f + 0.0001f
                    )
                }
            }
        }
    }

    @Test
    fun physicalControllerDetector_detectsRealControllersAndExcludesVirtualAndOwnDevices() {
        val gamepadSource = android.view.InputDevice.SOURCE_GAMEPAD
        val joystickSource = android.view.InputDevice.SOURCE_JOYSTICK
        val keyboardOnlySource = android.view.InputDevice.SOURCE_KEYBOARD

        // 1. Real USB/Bluetooth gamepad is detected
        assertTrue(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 12,
                name = "DualSense Wireless Controller",
                vendorId = 0x054C,
                productId = 0x0CE6,
                sources = gamepadSource or joystickSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )

        // 2. Real analog-only joystick with motion axes is detected
        assertTrue(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 15,
                name = "Flight Stick",
                vendorId = 0x046D,
                productId = 0xC215,
                sources = joystickSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )

        // 3. Joystick source without analog axes (e.g. sensor/remote) or keyboard-only is ignored
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 16,
                name = "Accelerometer",
                vendorId = 0,
                productId = 0,
                sources = joystickSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = false,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 17,
                name = "USB Keyboard",
                vendorId = 0x1234,
                productId = 0x5678,
                sources = keyboardOnlySource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = false,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )

        // 4. Virtual, disabled, invalid deviceId, or OverPad's own virtualDeviceId are excluded
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 18,
                name = "Virtual Pad",
                vendorId = 0x045E,
                productId = 0x0B20,
                sources = gamepadSource,
                isVirtual = true,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 19,
                name = "Disabled Pad",
                vendorId = 0x045E,
                productId = 0x0B20,
                sources = gamepadSource,
                isVirtual = false,
                isEnabled = false,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 22,
                name = com.example.shizuku.VirtualXboxHidProtocol.UHID_NAME,
                vendorId = com.example.shizuku.VirtualXboxHidProtocol.MICROSOFT_VID,
                productId = com.example.shizuku.VirtualXboxHidProtocol.XBOX_UHID_PID,
                sources = gamepadSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = 22,
                isOwnVirtualOverlayStarting = true
            )
        )

        // 5. During startup race window before virtualDeviceId arrives, OverPad's own UHID/UINPUT signature is ignored
        assertFalse(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 23,
                name = com.example.shizuku.VirtualXboxHidProtocol.UHID_NAME,
                vendorId = com.example.shizuku.VirtualXboxHidProtocol.MICROSOFT_VID,
                productId = com.example.shizuku.VirtualXboxHidProtocol.XBOX_UHID_PID,
                sources = gamepadSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = true
            )
        )
        // ...whereas a real Xbox controller when overlay is NOT starting IS detected
        assertTrue(
            com.example.shizuku.PhysicalControllerDetector.isPhysicalControllerCandidate(
                deviceId = 24,
                name = com.example.shizuku.VirtualXboxHidProtocol.UHID_NAME,
                vendorId = com.example.shizuku.VirtualXboxHidProtocol.MICROSOFT_VID,
                productId = com.example.shizuku.VirtualXboxHidProtocol.XBOX_UHID_PID,
                sources = gamepadSource,
                isVirtual = false,
                isEnabled = true,
                hasJoystickAxis = true,
                ownVirtualDeviceId = -1,
                isOwnVirtualOverlayStarting = false
            )
        )
    }

    @Test
    fun appVersionName_usesSemanticVersioningAndNeverWholeNumbers() {
        val semverRegex = Regex("""^\d+\.\d+\.\d+(?:[-+][0-9A-Za-z.-]+)?$""")
        assertTrue(
            "Expected semantic versionName, got '${BuildConfig.VERSION_NAME}'",
            semverRegex.matches(BuildConfig.VERSION_NAME)
        )
        assertTrue(BuildConfig.VERSION_CODE >= 17)
    }

    @Test
    fun leftMoveZoneController_sustainsContinuousSingleDirectionDragAndReversesSmoothly() {
        val controller = com.example.ui.gamepad.LeftMoveZoneController()
        val density = 2f // 44dp = 88px, leash = 66dp = 132px

        val down = controller.onDown(200f, 300f)
        assertTrue(down.active)
        assertEquals(0f, down.normX, 0.0001f)
        assertEquals(0f, down.normY, 0.0001f)

        // Simulate 180 frames (3 seconds at 60Hz) dragging continuously up-left, then holding at edge
        var x = 200f
        var y = 300f
        for (frame in 1..180) {
            if (frame <= 120) {
                x -= 6f
                y -= 3f
            }
            val out = controller.onMove(x, y, density)
            assertTrue("Move zone must remain active on frame $frame", out.active)
            if (frame >= 20) {
                val mag = kotlin.math.hypot(out.normX, out.normY)
                assertEquals("Full-tilt magnitude must hold continuously at frame $frame", 1.0f, mag, 0.001f)
                assertTrue("X must remain negative while dragging/holding left", out.normX < -0.8f)
                assertTrue("Y must remain negative while dragging/holding up", out.normY < -0.35f)
            }
        }

        // Reverse direction by 160px rightwards -> soft leash lets it flip cleanly to positive X
        val reversed = controller.onMove(x + 160f, y, density)
        assertTrue(reversed.active)
        assertTrue("Expected positive X on reversal, got ${reversed.normX}", reversed.normX > 0.25f)

        val up = controller.onUp()
        assertFalse(up.active)
        assertEquals(0f, up.normX, 0.0001f)
        assertEquals(0f, up.normY, 0.0001f)
    }

    @Test
    fun controlIcons_areAlphabeticalAndPersistInBackup() {
        val options = ControlIcon.alphabeticalOptions()
        assertEquals(
            listOf(
                "Ammo Clip",
                "Arrow Down",
                "Arrow Left",
                "Arrow Right",
                "Arrow Up",
                "Axe",
                "Backpack",
                "Binoculars",
                "Bomb",
                "Boot",
                "Bow",
                "Breath",
                "Bullet",
                "Campfire",
                "Car",
                "Chest",
                "Coin",
                "Crosshairs",
                "Crouch",
                "Crown",
                "Diamond",
                "Door",
                "Eye",
                "Fist",
                "Flag",
                "Flashlight",
                "Gamepad",
                "GPS",
                "Grenade",
                "Hammer",
                "Health Kit",
                "Heart",
                "Helmet",
                "Home",
                "Horse",
                "Jump",
                "Key",
                "Knife",
                "Ladder",
                "Lock",
                "Map",
                "Molotov",
                "Paw",
                "Phone",
                "Photo",
                "Pistol",
                "Potion",
                "Quest Marker",
                "Refresh",
                "Refresh Reverse",
                "Rocket",
                "Save",
                "Shield",
                "Skull",
                "Sprint",
                "Star",
                "Steering Wheel",
                "Stopwatch",
                "Swap",
                "Sword",
                "Syringe",
                "Trophy",
                "Use",
                "Wingsuit",
                "Wrench"
            ),
            options.map { it.displayName }
        )
        assertEquals(65, ControlIcon.entries.size)

        val preset = testPreset(id = "preset_icons", name = "Custom Icons")
            .let { base ->
                base.updatePlacement(
                    base.placementFor(ControlType.BUTTON_A).copy(
                        icon = ControlIcon.PISTOL,
                        icon2 = ControlIcon.SWORD,
                        icon3 = ControlIcon.AXE,
                        icon4 = ControlIcon.HEART
                    )
                )
            }
            .let { base ->
                base.updatePlacement(
                    base.placementFor(ControlType.DPAD).copy(
                        dpadUpIcon = ControlIcon.ARROW_UP,
                        dpadUpIcon2 = ControlIcon.FLAG,
                        dpadDownIcon = ControlIcon.GRENADE,
                        dpadDownIcon2 = ControlIcon.BOMB,
                        dpadLeftIcon = ControlIcon.ARROW_LEFT,
                        dpadRightIcon = ControlIcon.ARROW_RIGHT,
                        dpadRightIcon2 = ControlIcon.SHIELD
                    )
                )
            }

        val encoded = ProfileBackupCodec.encodeSinglePreset(preset, exportedAtEpochMs = 1700000000000L)
        val restored = ProfileBackupCodec.decodeBackup(encoded).presets.single()
        assertEquals(ControlIcon.PISTOL, restored.placementFor(ControlType.BUTTON_A).icon)
        assertEquals(ControlIcon.SWORD, restored.placementFor(ControlType.BUTTON_A).icon2)
        assertEquals(ControlIcon.AXE, restored.placementFor(ControlType.BUTTON_A).icon3)
        assertEquals(ControlIcon.HEART, restored.placementFor(ControlType.BUTTON_A).icon4)
        assertEquals(ControlIcon.ARROW_UP, restored.placementFor(ControlType.DPAD).dpadUpIcon)
        assertEquals(ControlIcon.FLAG, restored.placementFor(ControlType.DPAD).dpadUpIcon2)
        assertEquals(ControlIcon.GRENADE, restored.placementFor(ControlType.DPAD).dpadDownIcon)
        assertEquals(ControlIcon.BOMB, restored.placementFor(ControlType.DPAD).dpadDownIcon2)
        assertEquals(ControlIcon.ARROW_LEFT, restored.placementFor(ControlType.DPAD).dpadLeftIcon)
        assertEquals(ControlIcon.ARROW_RIGHT, restored.placementFor(ControlType.DPAD).dpadRightIcon)
        assertEquals(ControlIcon.SHIELD, restored.placementFor(ControlType.DPAD).dpadRightIcon2)

        assertEquals(
            listOf(ControlIcon.PISTOL, ControlIcon.SWORD),
            controlIconPair(ControlIcon.PISTOL, ControlIcon.SWORD)
        )
        assertEquals(
            listOf(ControlIcon.PISTOL, ControlIcon.SWORD, ControlIcon.AXE, ControlIcon.HEART),
            controlIconPair(
                ControlIcon.PISTOL,
                ControlIcon.SWORD,
                ControlIcon.AXE,
                ControlIcon.HEART
            )
        )
        var selection = toggleControlIconSelection(emptyList(), ControlIcon.SWORD)
        selection = toggleControlIconSelection(selection, ControlIcon.PISTOL)
        assertEquals(listOf(ControlIcon.SWORD, ControlIcon.PISTOL), selection)
        selection = toggleControlIconSelection(selection, ControlIcon.AXE)
        assertEquals(listOf(ControlIcon.SWORD, ControlIcon.PISTOL, ControlIcon.AXE), selection)
        selection = toggleControlIconSelection(selection, ControlIcon.PISTOL)
        assertEquals(listOf(ControlIcon.SWORD, ControlIcon.AXE), selection)
        selection = toggleControlIconSelection(selection, ControlIcon.HEART)
        selection = toggleControlIconSelection(selection, ControlIcon.BOW)
        assertEquals(
            listOf(ControlIcon.AXE, ControlIcon.HEART, ControlIcon.BOW, ControlIcon.KEY),
            toggleControlIconSelection(selection, ControlIcon.KEY)
        )
        assertEquals(
            listOf(ControlIcon.SWORD, ControlIcon.AXE),
            toggleControlIconSelection(
                listOf(ControlIcon.PISTOL, ControlIcon.SWORD),
                ControlIcon.AXE,
                maxIcons = 2
            )
        )

        val smallStack = calculateControlIconStackLayout(4, 48f, 48f, horizontal = false)
        assertTrue(smallStack.visibleCount < 4)
        val largeStack = calculateControlIconStackLayout(4, 96f, 96f, horizontal = false)
        assertEquals(4, largeStack.visibleCount)
        val pillRow = calculateControlIconStackLayout(4, 120f, 48f, horizontal = true)
        assertEquals(4, pillRow.visibleCount)

        val withStrayIcons = preset
            .updatePlacement(
                preset.placementFor(ControlType.BUTTON_B).copy(
                    dpadUpIcon = ControlIcon.PAW,
                    icon = ControlIcon.HEART,
                    icon2 = ControlIcon.KEY
                )
            )
            .updatePlacement(
                preset.placementFor(ControlType.DPAD).copy(
                    icon = ControlIcon.BULLET,
                    icon2 = ControlIcon.AXE,
                    icon3 = ControlIcon.KEY,
                    icon4 = ControlIcon.BOW,
                    dpadDownIcon = null,
                    dpadDownIcon2 = ControlIcon.TROPHY
                )
            )
        val normalized = ProfileBackupCodec.normalizePreset(withStrayIcons)
        assertEquals(null, normalized.placementFor(ControlType.BUTTON_B).dpadUpIcon)
        assertEquals(ControlIcon.HEART, normalized.placementFor(ControlType.BUTTON_B).icon)
        assertEquals(ControlIcon.KEY, normalized.placementFor(ControlType.BUTTON_B).icon2)
        assertEquals(null, normalized.placementFor(ControlType.DPAD).icon)
        assertEquals(null, normalized.placementFor(ControlType.DPAD).icon2)
        assertEquals(null, normalized.placementFor(ControlType.DPAD).icon3)
        assertEquals(null, normalized.placementFor(ControlType.DPAD).icon4)
        assertEquals(ControlIcon.ARROW_UP, normalized.placementFor(ControlType.DPAD).dpadUpIcon)
        assertEquals(ControlIcon.TROPHY, normalized.placementFor(ControlType.DPAD).dpadDownIcon)
        assertEquals(null, normalized.placementFor(ControlType.DPAD).dpadDownIcon2)
    }

    @Test
    fun controlIconsAndLabels_useVectorIconsForBumpersTriggersAndSimpleLRLabels() {
        assertEquals("L", ControlType.BUTTON_L3.shortLabel)
        assertEquals("R", ControlType.BUTTON_R3.shortLabel)
        assertFalse(ControlType.BUTTON_L3.hasCustomIcon())
        assertFalse(ControlType.BUTTON_R3.hasCustomIcon())

        assertTrue(ControlType.BUTTON_LB.hasCustomIcon())
        assertTrue(ControlType.BUTTON_RB.hasCustomIcon())
        assertTrue(ControlType.TRIGGER_LT.hasCustomIcon())
        assertTrue(ControlType.TRIGGER_RT.hasCustomIcon())
        assertTrue(ControlType.BUTTON_BACK.hasCustomIcon())
        assertTrue(ControlType.BUTTON_START.hasCustomIcon())
        assertTrue(ControlType.SETTINGS.hasCustomIcon())
    }
}
