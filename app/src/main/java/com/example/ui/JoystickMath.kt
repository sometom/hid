package com.example.ui

import kotlin.math.hypot
import kotlin.math.pow

internal data class JoystickOutput(
  val knobOffsetX: Float,
  val knobOffsetY: Float,
  val normalizedRadius: Float,
  val velocityX: Float,
  val velocityY: Float,
  val pastDeadzone: Boolean,
)

/**
 * Pure radial thumbstick math mapping raw thumb offset from the floating anchor
 * to a clamped knob position and smooth cursor velocity (counts per second).
 */
internal object JoystickMath {
  const val DEFAULT_DEADZONE_FRACTION = 0.10f
  const val DEFAULT_RESPONSE_EXPONENT = 1.8f
  const val DEFAULT_MAX_SPEED_COUNTS_PER_SEC = 1050f

  fun compute(
    rawDx: Float,
    rawDy: Float,
    maxRadius: Float,
    deadzoneFraction: Float = DEFAULT_DEADZONE_FRACTION,
    exponent: Float = DEFAULT_RESPONSE_EXPONENT,
    maxSpeedCountsPerSec: Float = DEFAULT_MAX_SPEED_COUNTS_PER_SEC,
  ): JoystickOutput {
    if (maxRadius <= 0f) {
      return JoystickOutput(0f, 0f, 0f, 0f, 0f, false)
    }

    val rawDist = hypot(rawDx, rawDy)
    if (rawDist <= 0.0001f) {
      return JoystickOutput(0f, 0f, 0f, 0f, 0f, false)
    }

    val dirX = rawDx / rawDist
    val dirY = rawDy / rawDist
    val clampedDist = rawDist.coerceAtMost(maxRadius)
    val knobX = dirX * clampedDist
    val knobY = dirY * clampedDist

    val normalized = (clampedDist / maxRadius).coerceIn(0f, 1f)
    val safeDeadzone = deadzoneFraction.coerceIn(0f, 0.9f)
    if (normalized <= safeDeadzone) {
      return JoystickOutput(knobX, knobY, 0f, 0f, 0f, false)
    }

    val scaled = ((normalized - safeDeadzone) / (1f - safeDeadzone)).coerceIn(0f, 1f)
    val speed = scaled.pow(exponent) * maxSpeedCountsPerSec
    return JoystickOutput(
      knobOffsetX = knobX,
      knobOffsetY = knobY,
      normalizedRadius = scaled,
      velocityX = dirX * speed,
      velocityY = dirY * speed,
      pastDeadzone = true,
    )
  }

  fun clampAnchor(
    touchCoord: Float,
    minMargin: Float,
    surfaceSize: Float,
  ): Float {
    val maxCoord = (surfaceSize - minMargin).coerceAtLeast(minMargin)
    return touchCoord.coerceIn(minMargin, maxCoord)
  }
}
