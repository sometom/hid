package com.example.ui

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow

internal data class ZoneCell(
  val col: Int,
  val row: Int,
) {
  val index: Int get() = row * 3 + col
  val isCenter: Boolean get() = col == 1 && row == 1
}

internal data class ZoneOutput(
  val cell: ZoneCell,
  val dirX: Float,
  val dirY: Float,
  val speedCountsPerSec: Float,
  val velocityX: Float,
  val velocityY: Float,
)

/**
 * Pure 3x3 directional zone touchpad math:
 * - Maps touch coordinates into a 3x3 grid (col, row in 0..2).
 * - Center cell (1, 1) rests at zero velocity.
 * - Outer 8 cells move along unit-normalized 8-way directions so diagonals match cardinals.
 * - Continuous outer-zone hold accelerates smoothly from 90 to 480 counts/sec over 1.1 s.
 */
internal object ZonePadMath {
  const val INITIAL_SPEED_COUNTS_PER_SEC = 90f
  const val MAX_SPEED_COUNTS_PER_SEC = 480f
  const val ACCEL_RAMP_SECONDS = 1.1f
  const val ACCEL_EXPONENT = 1.4f

  fun cellAt(x: Float, y: Float, width: Float, height: Float): ZoneCell {
    if (width <= 0f || height <= 0f) return ZoneCell(1, 1)
    val col = floor((x / width) * 3f).toInt().coerceIn(0, 2)
    val row = floor((y / height) * 3f).toInt().coerceIn(0, 2)
    return ZoneCell(col, row)
  }

  fun speedForHoldDuration(
    holdDurationSec: Float,
    startSpeed: Float = INITIAL_SPEED_COUNTS_PER_SEC,
    maxSpeed: Float = MAX_SPEED_COUNTS_PER_SEC,
    rampDurationSec: Float = ACCEL_RAMP_SECONDS,
    exponent: Float = ACCEL_EXPONENT,
  ): Float {
    if (rampDurationSec <= 0f) return maxSpeed
    val t = (holdDurationSec / rampDurationSec).coerceIn(0f, 1f)
    return startSpeed + (maxSpeed - startSpeed) * t.pow(exponent)
  }

  fun compute(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    holdDurationSec: Float,
  ): ZoneOutput {
    val cell = cellAt(x, y, width, height)
    if (cell.isCenter) {
      return ZoneOutput(
        cell = cell,
        dirX = 0f,
        dirY = 0f,
        speedCountsPerSec = 0f,
        velocityX = 0f,
        velocityY = 0f,
      )
    }

    val rawDx = (cell.col - 1).toFloat()
    val rawDy = (cell.row - 1).toFloat()
    val mag = hypot(rawDx, rawDy)
    val dirX = rawDx / mag
    val dirY = rawDy / mag
    val speed = speedForHoldDuration(holdDurationSec)
    return ZoneOutput(
      cell = cell,
      dirX = dirX,
      dirY = dirY,
      speedCountsPerSec = speed,
      velocityX = dirX * speed,
      velocityY = dirY * speed,
    )
  }
}
