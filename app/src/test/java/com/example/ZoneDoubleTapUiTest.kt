package com.example

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.PresetCategory
import com.example.model.StickDoubleTapMode
import com.example.ui.gamepad.FpsRightLookZoneSurface
import com.example.ui.gamepad.LeftMoveZoneSurface
import com.example.xinput.StickDoubleTapBinding
import com.example.xinput.XInputControllerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ZoneDoubleTapUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var engineClockMs = 500_000L

    private fun zonePreset(
        leftMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP,
        rightMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
    ): ControllerPreset = ControllerPreset(
        id = "zone_test",
        name = "Zone Test",
        description = "",
        category = PresetCategory.CUSTOM,
        isBuiltIn = false,
        leftMoveZoneEnabled = true,
        fpsRightZoneEnabled = true,
        controls = listOf(
            ControlPlacement(
                type = ControlType.LEFT_STICK,
                visible = false,
                doubleTapButton = ControlType.BUTTON_A,
                doubleTapMode = leftMode
            ),
            ControlPlacement(
                type = ControlType.RIGHT_STICK,
                visible = false,
                doubleTapButton = ControlType.BUTTON_B,
                doubleTapMode = rightMode
            )
        )
    )

    private fun newEngine(
        leftMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP,
        rightMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
    ): XInputControllerEngine {
        engineClockMs = 500_000L
        val engine = XInputControllerEngine(clockMs = { engineClockMs })
        engine.configureStickDoubleTapBindings(
            mapOf(
                ControlType.LEFT_STICK to StickDoubleTapBinding(
                    button = ControlType.BUTTON_A,
                    mode = leftMode
                ),
                ControlType.RIGHT_STICK to StickDoubleTapBinding(
                    button = ControlType.BUTTON_B,
                    mode = rightMode
                )
            )
        )
        return engine
    }

    private fun setZones(
        engine: XInputControllerEngine,
        leftMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP,
        rightMode: StickDoubleTapMode = StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP
    ) {
        composeRule.setContent {
            val preset = zonePreset(leftMode = leftMode, rightMode = rightMode)
            Box(modifier = Modifier.fillMaxSize()) {
                LeftMoveZoneSurface(
                    preset = preset,
                    engine = engine,
                    showGuideOverlay = false,
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .testTag("left_zone")
                )
                FpsRightLookZoneSurface(
                    preset = preset,
                    engine = engine,
                    showGuideOverlay = false,
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .fillMaxHeight()
                        .align(Alignment.CenterEnd)
                        .testTag("right_zone")
                )
            }
        }
    }

    private fun performDoubleTap(tag: String, otherThumbOnLeftZone: Boolean = false) {
        engineClockMs += 1_000L
        if (!otherThumbOnLeftZone) {
            composeRule.onNodeWithTag(tag).performTouchInput {
                advanceEventTime(5_000L)
                down(center)
                advanceEventTime(30L)
                up()
                advanceEventTime(80L)
                down(center)
                advanceEventTime(30L)
                up()
            }
        } else {
            composeRule.onRoot().performTouchInput {
                advanceEventTime(5_000L)
                down(0, percentOffset(0.25f, 0.5f))
                advanceEventTime(30L)
                down(1, percentOffset(0.75f, 0.5f))
                advanceEventTime(30L)
                up(1)
                advanceEventTime(80L)
                down(1, percentOffset(0.75f, 0.5f))
                advanceEventTime(30L)
                up(1)
                advanceEventTime(30L)
                up(0)
            }
        }
        composeRule.waitForIdle()
    }

    private fun recordButtonTransitions(
        engine: XInputControllerEngine,
        keyCode: Int
    ): MutableList<Boolean> {
        val transitions = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
        engine.onStateUpdated = { state ->
            val down = state.isPressed(keyCode)
            synchronized(transitions) {
                if (transitions.lastOrNull() != down) transitions.add(down)
            }
        }
        return transitions
    }

    private fun waitForTransitions(
        transitions: MutableList<Boolean>,
        expected: List<Boolean>
    ): Boolean = runBlocking {
        withTimeoutOrNull(2_000L) {
            while (true) {
                val tail = synchronized(transitions) { transitions.takeLast(expected.size) }
                if (transitions.size >= expected.size && tail == expected) break
                delay(5L)
            }
            true
        } == true
    }

    @Test
    fun rightLookZoneTogglesOnFirstDoubleTap() {
        val engine = newEngine()
        val transitions = recordButtonTransitions(engine, KeyEvent.KEYCODE_BUTTON_B)
        setZones(engine)

        performDoubleTap("right_zone")
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A))

        performDoubleTap("right_zone")
        val pulsedOff = waitForTransitions(transitions, listOf(false, true, false))
        assertTrue("Right toggle off should release, send one press, then release", pulsedOff)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
    }

    @Test
    fun leftMoveZoneTogglesOnFirstDoubleTap() {
        val engine = newEngine()
        val transitions = recordButtonTransitions(engine, KeyEvent.KEYCODE_BUTTON_A)
        setZones(engine)

        performDoubleTap("left_zone")
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A))
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))

        performDoubleTap("left_zone")
        val pulsedOff = waitForTransitions(transitions, listOf(false, true, false))
        assertTrue("Left toggle off should release, send one press, then release", pulsedOff)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A))
    }

    @Test
    fun rightLookZoneHoldUntilThumbLiftedReleasesOnLift() {
        val engine = newEngine(rightMode = StickDoubleTapMode.HOLD_UNTIL_LIFT)
        val transitions = recordButtonTransitions(engine, KeyEvent.KEYCODE_BUTTON_B)
        setZones(engine, rightMode = StickDoubleTapMode.HOLD_UNTIL_LIFT)

        performDoubleTap("right_zone")
        val pulsed = waitForTransitions(transitions, listOf(true, false))
        assertTrue("Right hold-until-lift should press on double tap and release on lift", pulsed)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
    }

    @Test
    fun leftMoveZoneHoldUntilThumbLiftedReleasesOnLift() {
        val engine = newEngine(leftMode = StickDoubleTapMode.HOLD_UNTIL_LIFT)
        val transitions = recordButtonTransitions(engine, KeyEvent.KEYCODE_BUTTON_A)
        setZones(engine, leftMode = StickDoubleTapMode.HOLD_UNTIL_LIFT)

        performDoubleTap("left_zone")
        val pulsed = waitForTransitions(transitions, listOf(true, false))
        assertTrue("Left hold-until-lift should press on double tap and release on lift", pulsed)
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A))
    }

    @Test
    fun rightLookZoneTogglesOnFirstDoubleTapWhileLeftThumbIsDown() {
        val engine = newEngine()
        setZones(engine)

        performDoubleTap("right_zone", otherThumbOnLeftZone = true)
        assertTrue(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_B))
        assertFalse(engine.state.value.isPressed(KeyEvent.KEYCODE_BUTTON_A))
    }
}
