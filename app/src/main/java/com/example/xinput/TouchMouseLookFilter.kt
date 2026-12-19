package com.example.xinput

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Translates touchscreen swipe deltas (`dp`) into smooth, frame-rate-independent,
 * mobile-shooter Right Thumbstick (RX, RY) output using a VSync-paced spring anchor.
 *
 * Sensitivity stores a 10-step perceptual (logarithmic) level from 0 to 9, shown as 1 to 10
 * (default stored level = 4, shown as 5):
 * - Stored level 3 matches the legacy 6.0x full-deflection threshold (`21.3 / 6.0 = 3.55 dp`).
 * - Each +1 step increases perceptual turn speed by 25% (`fullStickDp` scales by `1.25^-1`).
 *
 * Feel shaping on top of the scale:
 * - Response curve: stick output follows `(offset / fullStickDp)^RESPONSE_GAMMA`, so slow
 *   fine aim stays gentle at higher sensitivity levels while large swipes still reach 100%.
 * - Adaptive spring: while the finger moves, the trailing anchor holds longer (`MOVE_TAU_MS`)
 *   for faster sustained turns; when movement stops it settles fast (`STOP_TAU_MS`) for a
 *   crisp stop instead of a floaty glide.
 * - Flick boost: fast swipes above `FLICK_START_DP_PER_MS` get up to `FLICK_BOOST_MAX` gain.
 *   Slow movements are untouched. Callers without event timing get no flick boost.
 */
class TouchMouseLookFilter {

    private var offsetX = 0f
    private var offsetY = 0f
    private var lastSampleTimeMs = 0L
    private var lastEmittedZero = true
    private var movingFrames = 0
    private var smoothedSpeedDpPerMs = 0f

    @Synchronized
    fun onPointerDown(uptimeMs: Long = 0L): Pair<Float, Float> {
        offsetX = 0f
        offsetY = 0f
        lastSampleTimeMs = uptimeMs
        lastEmittedZero = true
        movingFrames = 0
        smoothedSpeedDpPerMs = 0f
        return 0f to 0f
    }

    /**
     * Accumulates raw finger displacement (`dp`) without dividing by noisy touch timestamps.
     * Call [stepFrame] once per VSync frame to emit stick output and advance the spring anchor.
     *
     * @param eventDtMs time since the previous touch move event, in milliseconds. Pass a value
     *   `> 0` to enable flick boost; `0` disables it.
     */
    @Synchronized
    fun accumulateDelta(
        dxDp: Float,
        dyDp: Float,
        sensitivity: Float,
        eventDtMs: Float = 0f
    ) {
        if (dxDp == 0f && dyDp == 0f) return
        val boost = flickBoost(dxDp, dyDp, eventDtMs)
        offsetX += dxDp * boost
        offsetY += dyDp * boost * VERTICAL_SENSITIVITY_GAIN
        movingFrames = MOVING_HOLD_FRAMES

        val maxLeash = fullStickDp(sensitivity) * LEASH_HEADROOM
        val mag = hypot(offsetX, offsetY)
        if (mag > maxLeash && mag > 0f) {
            val scale = maxLeash / mag
            offsetX *= scale
            offsetY *= scale
        }
    }

    /**
     * Advances the trailing spring anchor by one VSync frame (`dtMs`) and returns the
     * screen-oriented stick deflection `(rx, ry)`, or `null` if already settled at zero.
     */
    @Synchronized
    fun stepFrame(
        dtMs: Float,
        sensitivity: Float,
        antiDeadzone: Float = DEFAULT_ANTI_DEADZONE
    ): Pair<Float, Float>? {
        val beforeMag = hypot(offsetX, offsetY)
        if (beforeMag < ZERO_SNAP_DP) {
            offsetX = 0f
            offsetY = 0f
            movingFrames = 0
            smoothedSpeedDpPerMs = 0f
            return if (lastEmittedZero) {
                null
            } else {
                lastEmittedZero = true
                0f to 0f
            }
        }

        val moving = movingFrames > 0
        if (moving) movingFrames -= 1
        val tau = if (moving) MOVE_TAU_MS else STOP_TAU_MS

        val clampedDt = dtMs.coerceIn(1f, 50f)
        val decay = exp(-clampedDt / tau)
        val afterX = offsetX * decay
        val afterY = offsetY * decay

        // Midpoint sampling across the frame keeps 60Hz/90Hz/120Hz steady-state deflection identical
        val midX = 0.5f * (offsetX + afterX)
        val midY = 0.5f * (offsetY + afterY)

        if (hypot(afterX, afterY) < ZERO_SNAP_DP) {
            offsetX = 0f
            offsetY = 0f
            movingFrames = 0
            smoothedSpeedDpPerMs = 0f
        } else {
            offsetX = afterX
            offsetY = afterY
        }

        return mapOffsetToStick(midX, midY, sensitivity, antiDeadzone)
    }

    /**
     * Convenience wrapper for deterministic stepping in unit tests or non-VSync callers.
     */
    @Synchronized
    fun onPointerMove(
        dxDp: Float,
        dyDp: Float,
        uptimeMs: Long,
        sensitivity: Float,
        antiDeadzone: Float = DEFAULT_ANTI_DEADZONE
    ): Pair<Float, Float> {
        val rawDt = if (lastSampleTimeMs == 0L) 16L else (uptimeMs - lastSampleTimeMs)
        val dtMs = rawDt.coerceIn(1L, 50L).toFloat()
        lastSampleTimeMs = uptimeMs

        accumulateDelta(dxDp, dyDp, sensitivity, eventDtMs = dtMs)
        return stepFrame(dtMs, sensitivity, antiDeadzone) ?: (0f to 0f)
    }

    @Synchronized
    fun decayIfIdle(
        nowUptimeMs: Long,
        sensitivity: Float,
        antiDeadzone: Float = DEFAULT_ANTI_DEADZONE
    ): Pair<Float, Float>? {
        val rawDt = (nowUptimeMs - lastSampleTimeMs).coerceIn(1L, 50L).toFloat()
        lastSampleTimeMs = nowUptimeMs
        return stepFrame(rawDt, sensitivity, antiDeadzone)
    }

    @Synchronized
    fun reset(): Pair<Float, Float> {
        offsetX = 0f
        offsetY = 0f
        lastSampleTimeMs = 0L
        lastEmittedZero = true
        movingFrames = 0
        smoothedSpeedDpPerMs = 0f
        return 0f to 0f
    }

    private fun flickBoost(dxDp: Float, dyDp: Float, eventDtMs: Float): Float {
        if (eventDtMs <= 0f) return 1f
        val speedDpPerMs = hypot(dxDp, dyDp) / eventDtMs
        smoothedSpeedDpPerMs = if (smoothedSpeedDpPerMs == 0f) {
            speedDpPerMs
        } else {
            smoothedSpeedDpPerMs + (speedDpPerMs - smoothedSpeedDpPerMs) * FLICK_SPEED_SMOOTHING
        }
        val ramp = ((smoothedSpeedDpPerMs - FLICK_START_DP_PER_MS) /
            (FLICK_FULL_DP_PER_MS - FLICK_START_DP_PER_MS)).coerceIn(0f, 1f)
        return 1f + (FLICK_BOOST_MAX - 1f) * ramp
    }

    private fun mapOffsetToStick(
        ox: Float,
        oy: Float,
        sensitivity: Float,
        antiDeadzone: Float
    ): Pair<Float, Float> {
        val mag = hypot(ox, oy)
        if (mag < ZERO_SNAP_DP) {
            lastEmittedZero = true
            return 0f to 0f
        }

        val clampedBoost = antiDeadzone.coerceIn(0f, MAX_ANTI_DEADZONE)
        val fullDp = fullStickDp(sensitivity)
        val rawScaled = (mag / fullDp).coerceIn(0f, 1f)
        // Power curve: gentle small deflections for fine aim, full 1.0 still reached by big swipes
        val scaled = rawScaled.pow(RESPONSE_GAMMA)

        // Smooth ease-in over sub-millimeter noise, then clean response above it
        val boostRamp = (rawScaled / ANTI_DEADZONE_RAMP_THRESHOLD).coerceIn(0f, 1f)
        val effectiveBoost = clampedBoost * boostRamp * (2f - boostRamp)
        val magnitude = (effectiveBoost + (1f - effectiveBoost) * scaled).coerceIn(0f, 1f)

        val outX = ((ox / mag) * magnitude).coerceIn(-1f, 1f)
        val outY = ((oy / mag) * magnitude).coerceIn(-1f, 1f)
        lastEmittedZero = false
        return outX to outY
    }

    companion object {
        const val MIN_SENSITIVITY = 0.0f
        const val MAX_SENSITIVITY = 9.0f
        const val DEFAULT_SENSITIVITY = 4.0f
        const val SENSITIVITY_STEP = 1.0f
        const val SENSITIVITY_STEPS = 8
        const val SENSITIVITY_LABEL_COUNT = 10

        const val DEFAULT_ANTI_DEADZONE = 0.14f
        const val MIN_ANTI_DEADZONE = 0.00f
        const val MAX_ANTI_DEADZONE = 0.28f
        const val ANTI_DEADZONE_STEP = 0.02f
        const val ANTI_DEADZONE_STEPS = 13

        const val VERTICAL_SENSITIVITY_GAIN = 1.50f
        const val IDLE_HOLD_THRESHOLD_MS = 34L

        const val REFERENCE_LEVEL_FOR_LEGACY_MAX = 3.0f
        const val LEGACY_MAX_FULL_STICK_DP = 21.3f / 6.0f
        const val PERCEPTUAL_STEP_RATIO = 1.25f

        /** Exponent of the response curve. 1.7 keeps fine aim gentle while big swipes hit 100%. */
        const val RESPONSE_GAMMA = 1.7f

        /** Spring hold time while the finger moves, and fast settle time once it stops. */
        const val MOVE_TAU_MS = 42f
        const val STOP_TAU_MS = 15f

        /** Frames to keep the move spring after the last touch delta (bridges one empty frame). */
        const val MOVING_HOLD_FRAMES = 2

        /** Finger speed thresholds for flick boost, in dp per millisecond. */
        const val FLICK_START_DP_PER_MS = 0.35f
        const val FLICK_FULL_DP_PER_MS = 1.0f
        const val FLICK_BOOST_MAX = 1.6f
        const val FLICK_SPEED_SMOOTHING = 0.5f

        fun fullStickDp(sensitivity: Float): Float {
            val clampedLevel = sensitivity.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
            return LEGACY_MAX_FULL_STICK_DP * PERCEPTUAL_STEP_RATIO.pow(REFERENCE_LEVEL_FOR_LEGACY_MAX - clampedLevel)
        }

        fun snapSensitivity(rawSensitivity: Float): Float {
            return rawSensitivity.roundToInt()
                .toFloat()
                .coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
        }

        fun formatSensitivityLabel(sensitivity: Float): String {
            val level = snapSensitivity(sensitivity).toInt() + 1
            return "$level / $SENSITIVITY_LABEL_COUNT"
        }

        fun snapAntiDeadzone(rawAntiDeadzone: Float): Float {
            val stepped = Math.round(rawAntiDeadzone / ANTI_DEADZONE_STEP) * ANTI_DEADZONE_STEP
            return ((stepped * 100f).let { Math.round(it) } / 100f)
                .coerceIn(MIN_ANTI_DEADZONE, MAX_ANTI_DEADZONE)
        }

        private const val LEASH_HEADROOM = 1.45f
        private const val ANTI_DEADZONE_RAMP_THRESHOLD = 0.05f
        private const val ZERO_SNAP_DP = 0.015f
    }
}
