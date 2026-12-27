package com.example.xinput

import android.view.KeyEvent
import com.example.model.ControlType
import com.example.model.SPRINT_BUTTON_CONTROLS
import com.example.model.StickDoubleTapMode
import com.example.model.isStickDoubleTapSource
import com.example.model.isValidAdsBinding
import com.example.model.isValidStickDoubleTapBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.hypot

data class DPadDirectionState(
    val up: Boolean = false,
    val down: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false
)

data class StickDoubleTapBinding(
    val button: ControlType,
    val mode: StickDoubleTapMode = StickDoubleTapMode.PRESS_ONCE
)

enum class DriverCapabilityStatus(val title: String, val detail: String) {
    SANDBOX_AND_OVERLAY_READY(
        title = "Virtual XInput Engine Active",
        detail = "Generating 120Hz XInput 1.4 reports & Android gamepad axes. System-wide kernel /dev/uinput injection requires root or ADB shell permissions on standard Android; test live in Sandbox or forward via UDP Bridge."
    ),
    UINPUT_WRITABLE(
        title = "Kernel /dev/uinput Writable",
        detail = "Direct virtual Xbox 360 HID descriptor path (/dev/uinput) is accessible on this device."
    )
}

/**
 * Thread-safe multi-source XInput state aggregator.
 * Simultaneously merges Left Stick, Right Stick, FPS Right-Side Look Drag,
 * LT/RT Trigger Hold+Drag Aim, D-Pad, and fixed gamepad buttons without pointer conflicts.
 */
class XInputControllerEngine(
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private var directLeftStickX = 0f
    private var directLeftStickY = 0f

    private var leftZoneStickX = 0f
    private var leftZoneStickY = 0f

    private var directRightStickX = 0f
    private var directRightStickY = 0f

    private var fpsZoneStickX = 0f
    private var fpsZoneStickY = 0f

    private var dpad = DPadDirectionState()
    private val pressedControls = mutableSetOf<ControlType>()
    private val controlDragVectors = mutableMapOf<ControlType, Pair<Float, Float>>()
    private var adsBindings: Map<ControlType, ControlType> = emptyMap()
    private val stickDoubleTapBindings = mutableMapOf<ControlType, StickDoubleTapBinding>()
    private val toggledDoubleTapSticks = mutableSetOf<ControlType>()
    private val heldDoubleTapSticks = mutableSetOf<ControlType>()
    private val singleTapActiveSticks = mutableSetOf<ControlType>()
    private val singleTapReleaseJobs = mutableMapOf<ControlType, Job>()
    private val toggleOffPulseJobs = mutableMapOf<ControlType, Job>()
    private val lastDoubleTapMs = mutableMapOf<ControlType, Long>()
    private var triggerDragAimEnabled = true
    private var packetCounter = 0L

    private var sprintButton: ControlType? = null
    private var sprintActive = false
    private var sprintForwardSinceMs = -1L
    private var sprintHoldJob: Job? = null

    @Volatile
    private var udpEnabled = false
    @Volatile
    private var udpHost = "127.0.0.1"
    @Volatile
    private var udpPort = 26760
    private var udpSocket: DatagramSocket? = null

    private val _state = MutableStateFlow(XInputState())
    val state: StateFlow<XInputState> = _state.asStateFlow()

    @Volatile
    var onStateUpdated: ((XInputState) -> Unit)? = null

    val driverCapability: DriverCapabilityStatus = detectCapability()

    private fun detectCapability(): DriverCapabilityStatus {
        val uinput = File("/dev/uinput")
        return if (uinput.exists() && uinput.canWrite()) {
            DriverCapabilityStatus.UINPUT_WRITABLE
        } else {
            DriverCapabilityStatus.SANDBOX_AND_OVERLAY_READY
        }
    }

    fun configureUdpRelay(enabled: Boolean, host: String, port: Int) {
        udpEnabled = enabled
        udpHost = host.ifBlank { "127.0.0.1" }
        udpPort = port.coerceIn(1024, 65535)
        if (!enabled) {
            runCatching { udpSocket?.close() }
            udpSocket = null
        }
    }

    fun configureSprintButton(button: ControlType?) {
        val safe = button?.takeIf { it in SPRINT_BUTTON_CONTROLS }
        synchronized(lock) {
            if (sprintButton == safe) return
            sprintHoldJob?.cancel()
            sprintHoldJob = null
            sprintButton = safe
            sprintActive = false
            sprintForwardSinceMs = -1L
            publishLocked()
        }
    }

    fun configureTriggerDragAim(enabled: Boolean) {
        synchronized(lock) {
            if (triggerDragAimEnabled == enabled) return
            triggerDragAimEnabled = enabled
            publishLocked()
        }
    }

    fun configureAdsBindings(bindings: Map<ControlType, ControlType?>) {
        val safe = mutableMapOf<ControlType, ControlType>()
        bindings.forEach { (source, target) ->
            if (target != null && isValidAdsBinding(source, target)) {
                safe[source] = target
            }
        }
        synchronized(lock) {
            if (adsBindings == safe) return
            adsBindings = safe
            publishLocked()
        }
    }

    fun configureStickDoubleTapBindings(bindings: Map<ControlType, StickDoubleTapBinding?>) {
        val safe = mutableMapOf<ControlType, StickDoubleTapBinding>()
        bindings.forEach { (stick, binding) ->
            if (isStickDoubleTapSource(stick) && isValidStickDoubleTapBinding(stick, binding?.button)) {
                safe[stick] = binding!!
            }
        }
        synchronized(lock) {
            if (stickDoubleTapBindings == safe) return
            val changed = (stickDoubleTapBindings.keys + safe.keys)
                .filter { stickDoubleTapBindings[it] != safe[it] }
            changed.forEach { stick ->
                singleTapReleaseJobs.remove(stick)?.cancel()
                toggleOffPulseJobs.remove(stick)?.cancel()
                singleTapActiveSticks.remove(stick)
                heldDoubleTapSticks.remove(stick)
                toggledDoubleTapSticks.remove(stick)
                lastDoubleTapMs.remove(stick)
            }
            stickDoubleTapBindings.clear()
            stickDoubleTapBindings.putAll(safe)
            publishLocked()
        }
    }

    /** Handles a double tap inside a stick area: press once, hold until thumb lift, or hold until next double tap. */
    fun onStickDoubleTap(stick: ControlType) {
        if (!isStickDoubleTapSource(stick)) return
        synchronized(lock) {
            val binding = stickDoubleTapBindings[stick] ?: return
            val now = clockMs()
            val last = lastDoubleTapMs[stick]
            if (last != null && now >= last && now - last < STICK_DOUBLE_TAP_DEBOUNCE_MS) return
            lastDoubleTapMs[stick] = now
            when (binding.mode) {
                StickDoubleTapMode.PRESS_ONCE -> {
                    toggleOffPulseJobs.remove(stick)?.cancel()
                    singleTapReleaseJobs.remove(stick)?.cancel()
                    singleTapActiveSticks.add(stick)
                    publishLocked()
                    singleTapReleaseJobs[stick] = scope.launch {
                        delay(STICK_DOUBLE_TAP_SINGLE_PRESS_MS)
                        synchronized(lock) {
                            singleTapReleaseJobs.remove(stick)
                            if (singleTapActiveSticks.remove(stick)) {
                                publishLocked()
                            }
                        }
                    }
                }
                StickDoubleTapMode.HOLD_UNTIL_LIFT -> {
                    toggleOffPulseJobs.remove(stick)?.cancel()
                    singleTapReleaseJobs.remove(stick)?.cancel()
                    singleTapActiveSticks.remove(stick)
                    heldDoubleTapSticks.add(stick)
                    publishLocked()
                }
                StickDoubleTapMode.HOLD_UNTIL_DOUBLE_TAP -> {
                    singleTapReleaseJobs.remove(stick)?.cancel()
                    if (toggledDoubleTapSticks.remove(stick)) {
                        // Turning the toggle off releases the held button. Send one short
                        // press after it so a game button that toggles on press also flips off.
                        singleTapActiveSticks.remove(stick)
                        publishLocked()
                        toggleOffPulseJobs.remove(stick)?.cancel()
                        toggleOffPulseJobs[stick] = scope.launch {
                            delay(STICK_DOUBLE_TAP_TOGGLE_OFF_GAP_MS)
                            synchronized(lock) {
                                if (toggledDoubleTapSticks.contains(stick)) {
                                    toggleOffPulseJobs.remove(stick)
                                    return@launch
                                }
                                singleTapActiveSticks.add(stick)
                                publishLocked()
                            }
                            delay(STICK_DOUBLE_TAP_SINGLE_PRESS_MS)
                            synchronized(lock) {
                                toggleOffPulseJobs.remove(stick)
                                if (singleTapActiveSticks.remove(stick)) {
                                    publishLocked()
                                }
                            }
                        }
                    } else {
                        toggleOffPulseJobs.remove(stick)?.cancel()
                        singleTapActiveSticks.remove(stick)
                        heldDoubleTapSticks.remove(stick)
                        toggledDoubleTapSticks.add(stick)
                        publishLocked()
                    }
                }
            }
        }
    }

    /** Releases a hold-until-thumb-lifted double-tap button when the thumb leaves the stick area. */
    fun onStickDoubleTapRelease(stick: ControlType) {
        if (!isStickDoubleTapSource(stick)) return
        synchronized(lock) {
            if (heldDoubleTapSticks.remove(stick)) {
                publishLocked()
            }
        }
    }

    fun configureRightTriggerAdsButton(button: ControlType?) {
        synchronized(lock) {
            val safe = button?.takeIf { isValidAdsBinding(ControlType.TRIGGER_RT, it) }
            val next = adsBindings.toMutableMap()
            if (safe == null) {
                next.remove(ControlType.TRIGGER_RT)
            } else {
                next[ControlType.TRIGGER_RT] = safe
            }
            if (next == adsBindings) return
            adsBindings = next
            publishLocked()
        }
    }

    fun updateLeftStick(x: Float, y: Float) {
        synchronized(lock) {
            directLeftStickX = x.coerceIn(-1f, 1f)
            directLeftStickY = y.coerceIn(-1f, 1f)
            publishLocked()
        }
    }

    fun updateLeftMoveZoneStick(x: Float, y: Float) {
        synchronized(lock) {
            leftZoneStickX = x.coerceIn(-1f, 1f)
            leftZoneStickY = y.coerceIn(-1f, 1f)
            publishLocked()
        }
    }

    fun updateRightStickDirect(x: Float, y: Float) {
        synchronized(lock) {
            directRightStickX = x.coerceIn(-1f, 1f)
            directRightStickY = y.coerceIn(-1f, 1f)
            publishLocked()
        }
    }

    fun updateFpsLookZoneStick(x: Float, y: Float) {
        synchronized(lock) {
            fpsZoneStickX = x.coerceIn(-1f, 1f)
            fpsZoneStickY = y.coerceIn(-1f, 1f)
            publishLocked()
        }
    }

    fun updateTriggerWithDragAim(
        trigger: ControlType,
        pressed: Boolean,
        dragStickX: Float = 0f,
        dragStickY: Float = 0f
    ) {
        updateControlWithDrag(trigger, pressed, dragStickX, dragStickY)
    }

    fun updateControlWithDrag(
        control: ControlType,
        pressed: Boolean,
        dragX: Float = 0f,
        dragY: Float = 0f
    ) {
        if (control == ControlType.SETTINGS) return
        synchronized(lock) {
            if (pressed) {
                pressedControls.add(control)
                controlDragVectors[control] = dragX.coerceIn(-1f, 1f) to dragY.coerceIn(-1f, 1f)
            } else {
                pressedControls.remove(control)
                controlDragVectors.remove(control)
            }
            publishLocked()
        }
    }

    fun setButtonPressed(control: ControlType, pressed: Boolean) {
        if (control == ControlType.SETTINGS) return
        synchronized(lock) {
            if (pressed) {
                pressedControls.add(control)
            } else {
                pressedControls.remove(control)
                controlDragVectors.remove(control)
            }
            publishLocked()
        }
    }

    fun updateDPad(direction: DPadDirectionState) {
        synchronized(lock) {
            dpad = direction
            publishLocked()
        }
    }

    fun resetAll() {
        synchronized(lock) {
            directLeftStickX = 0f
            directLeftStickY = 0f
            leftZoneStickX = 0f
            leftZoneStickY = 0f
            directRightStickX = 0f
            directRightStickY = 0f
            fpsZoneStickX = 0f
            fpsZoneStickY = 0f
            dpad = DPadDirectionState()
            pressedControls.clear()
            controlDragVectors.clear()
            singleTapReleaseJobs.values.forEach { it.cancel() }
            singleTapReleaseJobs.clear()
            toggleOffPulseJobs.values.forEach { it.cancel() }
            toggleOffPulseJobs.clear()
            singleTapActiveSticks.clear()
            heldDoubleTapSticks.clear()
            toggledDoubleTapSticks.clear()
            lastDoubleTapMs.clear()
            sprintHoldJob?.cancel()
            sprintHoldJob = null
            sprintActive = false
            sprintForwardSinceMs = -1L
            publishLocked()
        }
    }

    private fun publishLocked() {
        val baseLX = (directLeftStickX + leftZoneStickX).coerceIn(-1f, 1f)
        val baseLY = (directLeftStickY + leftZoneStickY).coerceIn(-1f, 1f)
        val ltLookDragX = if (triggerDragAimEnabled && ControlType.TRIGGER_LT in pressedControls) {
            controlDragVectors[ControlType.TRIGGER_LT]?.first ?: 0f
        } else {
            0f
        }
        val ltLookDragY = if (triggerDragAimEnabled && ControlType.TRIGGER_LT in pressedControls) {
            controlDragVectors[ControlType.TRIGGER_LT]?.second ?: 0f
        } else {
            0f
        }
        val rtLookDragX = if (triggerDragAimEnabled && ControlType.TRIGGER_RT in pressedControls) {
            controlDragVectors[ControlType.TRIGGER_RT]?.first ?: 0f
        } else {
            0f
        }
        val rtLookDragY = if (triggerDragAimEnabled && ControlType.TRIGGER_RT in pressedControls) {
            controlDragVectors[ControlType.TRIGGER_RT]?.second ?: 0f
        } else {
            0f
        }
        val baseRX = (directRightStickX + fpsZoneStickX + ltLookDragX + rtLookDragX).coerceIn(-1f, 1f)
        val baseRY = (directRightStickY + fpsZoneStickY + ltLookDragY + rtLookDragY).coerceIn(-1f, 1f)

        updateSprintStateLocked(baseLX, baseLY)

        val heldControls = pressedControls.toMutableSet()
        var adsLeftX = 0f
        var adsLeftY = 0f
        var adsRightX = 0f
        var adsRightY = 0f
        var adsDpad = DPadDirectionState()
        var adsActive = false

        adsBindings.forEach { (source, target) ->
            var activated = false
            var dragX = 0f
            var dragY = 0f
            when (source) {
                ControlType.LEFT_STICK -> {
                    dragX = baseLX
                    dragY = baseLY
                    activated = hypot(baseLX, baseLY) > ADS_STICK_SOURCE_THRESHOLD
                }
                ControlType.RIGHT_STICK -> {
                    dragX = baseRX
                    dragY = baseRY
                    activated = hypot(baseRX, baseRY) > ADS_STICK_SOURCE_THRESHOLD
                }
                ControlType.DPAD -> {
                    val vector = dpadDragVector(dpad)
                    dragX = vector.first
                    dragY = vector.second
                    activated = dpad.up || dpad.down || dpad.left || dpad.right
                }
                else -> {
                    val vector = controlDragVectors[source]
                    dragX = vector?.first ?: 0f
                    dragY = vector?.second ?: 0f
                    activated = source in pressedControls
                }
            }
            if (!activated) return@forEach
            when (target) {
                ControlType.LEFT_STICK -> {
                    adsLeftX += dragX
                    adsLeftY += dragY
                    adsActive = true
                }
                ControlType.RIGHT_STICK -> {
                    adsRightX += dragX
                    adsRightY += dragY
                    adsActive = true
                }
                ControlType.DPAD -> {
                    adsDpad = mergeDpadFromDrag(adsDpad, dragX, dragY)
                    adsActive = true
                }
                else -> {
                    heldControls.add(target)
                    adsActive = true
                }
            }
        }

        val activeDoubleTapSticks = toggledDoubleTapSticks + heldDoubleTapSticks + singleTapActiveSticks
        activeDoubleTapSticks.forEach { stick ->
            stickDoubleTapBindings[stick]?.button?.let { heldControls.add(it) }
        }

        val combinedLX = (baseLX + adsLeftX).coerceIn(-1f, 1f)
        val combinedLY = (baseLY + adsLeftY).coerceIn(-1f, 1f)
        val combinedRX = (baseRX + adsRightX).coerceIn(-1f, 1f)
        val combinedRY = (baseRY + adsRightY).coerceIn(-1f, 1f)
        val effectiveDpad = DPadDirectionState(
            up = dpad.up || adsDpad.up,
            down = dpad.down || adsDpad.down,
            left = dpad.left || adsDpad.left,
            right = dpad.right || adsDpad.right
        )

        var mask = 0
        val keys = mutableSetOf<Int>()

        if (effectiveDpad.up) {
            mask = mask or XInputState.XINPUT_GAMEPAD_DPAD_UP
            keys += KeyEvent.KEYCODE_DPAD_UP
        }
        if (effectiveDpad.down) {
            mask = mask or XInputState.XINPUT_GAMEPAD_DPAD_DOWN
            keys += KeyEvent.KEYCODE_DPAD_DOWN
        }
        if (effectiveDpad.left) {
            mask = mask or XInputState.XINPUT_GAMEPAD_DPAD_LEFT
            keys += KeyEvent.KEYCODE_DPAD_LEFT
        }
        if (effectiveDpad.right) {
            mask = mask or XInputState.XINPUT_GAMEPAD_DPAD_RIGHT
            keys += KeyEvent.KEYCODE_DPAD_RIGHT
        }

        if (ControlType.BUTTON_START in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_START
            keys += KeyEvent.KEYCODE_BUTTON_START
        }
        if (ControlType.BUTTON_BACK in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_BACK
            keys += KeyEvent.KEYCODE_BUTTON_SELECT
        }
        if (ControlType.BUTTON_L3 in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_LEFT_THUMB
            keys += KeyEvent.KEYCODE_BUTTON_THUMBL
        }
        if (ControlType.BUTTON_R3 in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_RIGHT_THUMB
            keys += KeyEvent.KEYCODE_BUTTON_THUMBR
        }
        if (ControlType.BUTTON_LB in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_LEFT_SHOULDER
            keys += KeyEvent.KEYCODE_BUTTON_L1
        }
        if (ControlType.BUTTON_RB in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_RIGHT_SHOULDER
            keys += KeyEvent.KEYCODE_BUTTON_R1
        }
        if (ControlType.BUTTON_A in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_A
            keys += KeyEvent.KEYCODE_BUTTON_A
        }
        if (ControlType.BUTTON_B in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_B
            keys += KeyEvent.KEYCODE_BUTTON_B
        }
        if (ControlType.BUTTON_X in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_X
            keys += KeyEvent.KEYCODE_BUTTON_X
        }
        if (ControlType.BUTTON_Y in heldControls) {
            mask = mask or XInputState.XINPUT_GAMEPAD_Y
            keys += KeyEvent.KEYCODE_BUTTON_Y
        }
        if (sprintActive) {
            when (sprintButton) {
                ControlType.BUTTON_A -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_A
                    keys += KeyEvent.KEYCODE_BUTTON_A
                }
                ControlType.BUTTON_B -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_B
                    keys += KeyEvent.KEYCODE_BUTTON_B
                }
                ControlType.BUTTON_X -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_X
                    keys += KeyEvent.KEYCODE_BUTTON_X
                }
                ControlType.BUTTON_Y -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_Y
                    keys += KeyEvent.KEYCODE_BUTTON_Y
                }
                ControlType.BUTTON_LB -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_LEFT_SHOULDER
                    keys += KeyEvent.KEYCODE_BUTTON_L1
                }
                ControlType.BUTTON_RB -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_RIGHT_SHOULDER
                    keys += KeyEvent.KEYCODE_BUTTON_R1
                }
                ControlType.BUTTON_L3 -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_LEFT_THUMB
                    keys += KeyEvent.KEYCODE_BUTTON_THUMBL
                }
                ControlType.BUTTON_R3 -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_RIGHT_THUMB
                    keys += KeyEvent.KEYCODE_BUTTON_THUMBR
                }
                ControlType.BUTTON_BACK -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_BACK
                    keys += KeyEvent.KEYCODE_BUTTON_SELECT
                }
                ControlType.BUTTON_START -> {
                    mask = mask or XInputState.XINPUT_GAMEPAD_START
                    keys += KeyEvent.KEYCODE_BUTTON_START
                }
                else -> Unit
            }
        }

        val ltDown = ControlType.TRIGGER_LT in heldControls
        val rtDown = ControlType.TRIGGER_RT in heldControls
        if (ltDown) keys += KeyEvent.KEYCODE_BUTTON_L2
        if (rtDown) keys += KeyEvent.KEYCODE_BUTTON_R2

        val hatX = when {
            effectiveDpad.left && !effectiveDpad.right -> -1f
            effectiveDpad.right && !effectiveDpad.left -> 1f
            else -> 0f
        }
        val hatY = when {
            effectiveDpad.up && !effectiveDpad.down -> -1f
            effectiveDpad.down && !effectiveDpad.up -> 1f
            else -> 0f
        }

        val sources = mutableSetOf<String>()
        if (abs(directLeftStickX) > 0.02f || abs(directLeftStickY) > 0.02f) sources += "Left Stick"
        if (abs(leftZoneStickX) > 0.02f || abs(leftZoneStickY) > 0.02f) sources += "Left Touch Move"
        if (abs(directRightStickX) > 0.02f || abs(directRightStickY) > 0.02f) sources += "Right Stick"
        if (abs(fpsZoneStickX) > 0.02f || abs(fpsZoneStickY) > 0.02f) sources += "FPS Look Zone"
        if (ltDown && (abs(ltLookDragX) > 0.02f || abs(ltLookDragY) > 0.02f)) sources += "LT+Drag Aim"
        if (rtDown && (abs(rtLookDragX) > 0.02f || abs(rtLookDragY) > 0.02f)) sources += "RT+Drag Aim"
        if (adsActive) sources += "ADS Binding"
        if (activeDoubleTapSticks.any { stickDoubleTapBindings[it] != null }) sources += "Double Tap"
        if (sprintActive) sources += "Sprint Button"

        packetCounter += 1L
        val next = XInputState(
            buttonsMask = mask,
            leftTrigger = if (ltDown) 1f else 0f,
            rightTrigger = if (rtDown) 1f else 0f,
            thumbLX = combinedLX,
            thumbLY = combinedLY,
            thumbRX = combinedRX,
            thumbRY = combinedRY,
            dpadUp = effectiveDpad.up,
            dpadDown = effectiveDpad.down,
            dpadLeft = effectiveDpad.left,
            dpadRight = effectiveDpad.right,
            hatX = hatX,
            hatY = hatY,
            activeKeyCodes = keys,
            activeSources = sources,
            packetCounter = packetCounter
        )
        _state.value = next
        onStateUpdated?.invoke(next)

        if (udpEnabled) {
            val packetBytes = next.toBinaryPacket()
            val targetHost = udpHost
            val targetPort = udpPort
            scope.launch {
                runCatching {
                    val socket = udpSocket ?: DatagramSocket().also { udpSocket = it }
                    val address = InetAddress.getByName(targetHost)
                    socket.send(DatagramPacket(packetBytes, packetBytes.size, address, targetPort))
                }
            }
        }
    }

    private fun updateSprintStateLocked(lx: Float, ly: Float) {
        val button = sprintButton
        if (button == null) {
            sprintHoldJob?.cancel()
            sprintHoldJob = null
            sprintForwardSinceMs = -1L
            sprintActive = false
            return
        }
        val neutral = hypot(lx, ly) <= SPRINT_NEUTRAL_THRESHOLD
        val backward = ly >= SPRINT_BACKWARD_THRESHOLD
        if (neutral || backward) {
            sprintHoldJob?.cancel()
            sprintHoldJob = null
            sprintForwardSinceMs = -1L
            sprintActive = false
            return
        }
        if (sprintActive) return
        if (ly <= SPRINT_FORWARD_THRESHOLD) {
            val now = clockMs()
            if (sprintForwardSinceMs < 0L) {
                sprintForwardSinceMs = now
                sprintHoldJob?.cancel()
                sprintHoldJob = scope.launch {
                    delay(SPRINT_HOLD_MS)
                    synchronized(lock) {
                        if (sprintButton != null && sprintForwardSinceMs >= 0L && !sprintActive) {
                            sprintActive = true
                            publishLocked()
                        }
                    }
                }
            } else if (now - sprintForwardSinceMs >= SPRINT_HOLD_MS) {
                sprintHoldJob?.cancel()
                sprintHoldJob = null
                sprintActive = true
            }
        } else {
            sprintHoldJob?.cancel()
            sprintHoldJob = null
            sprintForwardSinceMs = -1L
        }
    }

    private fun dpadDragVector(direction: DPadDirectionState): Pair<Float, Float> {
        val x = (if (direction.right) 1f else 0f) - (if (direction.left) 1f else 0f)
        val y = (if (direction.down) 1f else 0f) - (if (direction.up) 1f else 0f)
        val magnitude = hypot(x, y)
        if (magnitude <= 0f) return 0f to 0f
        return (x / magnitude) to (y / magnitude)
    }

    private fun mergeDpadFromDrag(
        current: DPadDirectionState,
        dragX: Float,
        dragY: Float
    ): DPadDirectionState = DPadDirectionState(
        up = current.up || dragY <= -ADS_DPAD_DRAG_THRESHOLD,
        down = current.down || dragY >= ADS_DPAD_DRAG_THRESHOLD,
        left = current.left || dragX <= -ADS_DPAD_DRAG_THRESHOLD,
        right = current.right || dragX >= ADS_DPAD_DRAG_THRESHOLD
    )

    companion object {
        const val SPRINT_FORWARD_THRESHOLD = -0.85f
        const val SPRINT_BACKWARD_THRESHOLD = 0.15f
        const val SPRINT_NEUTRAL_THRESHOLD = 0.12f
        const val SPRINT_HOLD_MS = 1500L
        const val ADS_STICK_SOURCE_THRESHOLD = 0.15f
        const val ADS_DPAD_DRAG_THRESHOLD = 0.35f
        const val STICK_DOUBLE_TAP_SINGLE_PRESS_MS = 100L
        const val STICK_DOUBLE_TAP_TOGGLE_OFF_GAP_MS = 30L
        const val STICK_DOUBLE_TAP_DEBOUNCE_MS = 100L
    }
}
