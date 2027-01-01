package com.example.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.example.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure native Canvas 3x3 directional zone touchpad driving the Bluetooth mouse cursor:
 * - 9 soft muted distinct tints (light/dark aware) with subtle hairline dividers
 * - Outer 8 zones accelerate smoothly in 8 normalized directions while held (90 -> 480 counts/s)
 * - Sliding seamlessly across outer zones preserves momentum; center zone rests & resets speed
 * - Quick tap inside center left-clicks; 360 ms center hold locks left-drag until lifted
 */
class ZonePadView(
  context: Context,
  private val themeColors: ThemeColors,
  private val onMouseMove: (dx: Int, dy: Int) -> Unit,
  private val onSetLeftDrag: (down: Boolean) -> Unit,
  private val onLeftClick: () -> Unit,
) : View(context) {

  private val cornerRadiusPx = dpF(context, 24f)
  private val idleStrokePx = dpF(context, 1f)
  private val dragStrokePx = dpF(context, 2.5f)
  private val dividerStrokePx = dpF(context, 1f)
  private val haloRadiusPx = dpF(context, 26f)
  private val haloInnerRadiusPx = dpF(context, 7f)
  private val centerDotRadiusPx = dpF(context, 4.5f)
  private val chevronArmPx = dpF(context, 8f)
  private val flashRadiusPx = dpF(context, 48f)

  private val cellPaints =
    Array(9) { idx ->
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColors.zoneColors.getOrElse(idx) { themeColors.surfaceContainerLow }
        style = Paint.Style.FILL
      }
    }
  private val activeOverlayPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
    }
  private val dividerPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.16f)
      style = Paint.Style.STROKE
      strokeWidth = dividerStrokePx
    }
  private val borderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
    }
  private val chevronPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.34f)
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 2f)
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
  private val centerDotPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.32f)
      style = Paint.Style.FILL
    }
  private val haloFillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
    }
  private val haloStrokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 2f)
    }
  private val haloCorePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
    }
  private val flashPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.primary
      style = Paint.Style.FILL
    }

  private val boundsRect = RectF()
  private val clipPath = Path()
  private val cellRects = Array(9) { RectF() }
  private val chevronPaths = Array(9) { Path() }
  private var centerX = 0f
  private var centerY = 0f
  private var colDivider1 = 0f
  private var colDivider2 = 0f
  private var rowDivider1 = 0f
  private var rowDivider2 = 0f

  private val handler = Handler(Looper.getMainLooper())
  private var activePointerId = MotionEvent.INVALID_POINTER_ID
  private var activeCell = ZoneCell(1, 1)
  private var touchX = 0f
  private var touchY = 0f
  private var holdDurationSec = 0f
  private var accumDx = 0f
  private var accumDy = 0f
  private var lastTickMs = 0L
  private var hasLeftCenter = false
  private var isDragging = false

  private var touchAlpha = 0f
  private var touchFadeAnimator: ValueAnimator? = null
  private var flashCenterX = 0f
  private var flashCenterY = 0f
  private var flashAlpha = 0f
  private var flashAnimator: ValueAnimator? = null

  private val tickTask =
    object : Runnable {
      override fun run() {
        val now = SystemClock.uptimeMillis()
        val dtSec = ((now - lastTickMs).coerceIn(1L, 50L)) / 1000f
        lastTickMs = now

        if (!activeCell.isCenter) {
          holdDurationSec += dtSec
          val output =
            ZonePadMath.compute(
              x = touchX,
              y = touchY,
              width = width.toFloat(),
              height = height.toFloat(),
              holdDurationSec = holdDurationSec,
            )
          accumDx += output.velocityX * dtSec
          accumDy += output.velocityY * dtSec
          val sx = accumDx.toInt().coerceIn(-127, 127)
          val sy = accumDy.toInt().coerceIn(-127, 127)
          if (sx != 0 || sy != 0) {
            accumDx -= sx
            accumDy -= sy
            onMouseMove(sx, sy)
          }
        }
        handler.postDelayed(this, TICK_INTERVAL_MS)
      }
    }

  private val longPressTask = Runnable {
    if (!hasLeftCenter && activePointerId != MotionEvent.INVALID_POINTER_ID) {
      isDragging = true
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      onSetLeftDrag(true)
      invalidate()
    }
  }

  init {
    contentDescription = context.getString(R.string.cd_zone_pad_surface)
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    centerX = w * 0.5f
    centerY = h * 0.5f
    val inset = dragStrokePx * 0.5f
    boundsRect.set(inset, inset, w - inset, h - inset)
    clipPath.reset()
    clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

    val cellW = w / 3f
    val cellH = h / 3f
    colDivider1 = cellW
    colDivider2 = cellW * 2f
    rowDivider1 = cellH
    rowDivider2 = cellH * 2f

    for (row in 0..2) {
      for (col in 0..2) {
        val idx = row * 3 + col
        val left = col * cellW
        val top = row * cellH
        val rect = cellRects[idx]
        rect.set(left, top, left + cellW, top + cellH)

        val path = chevronPaths[idx]
        path.reset()
        if (col != 1 || row != 1) {
          buildChevron(
            path = path,
            cx = rect.centerX(),
            cy = rect.centerY(),
            dx = (col - 1).toFloat(),
            dy = (row - 1).toFloat(),
          )
        }
      }
    }
  }

  private fun buildChevron(path: Path, cx: Float, cy: Float, dx: Float, dy: Float) {
    val angle = atan2(dy.toDouble(), dx.toDouble())
    val tipOffset = chevronArmPx * 0.35f
    val tipX = cx + (cos(angle) * tipOffset).toFloat()
    val tipY = cy + (sin(angle) * tipOffset).toFloat()
    val backAngle1 = angle + Math.PI * 0.75
    val backAngle2 = angle - Math.PI * 0.75
    path.moveTo(
      tipX + (cos(backAngle1) * chevronArmPx).toFloat(),
      tipY + (sin(backAngle1) * chevronArmPx).toFloat(),
    )
    path.lineTo(tipX, tipY)
    path.lineTo(
      tipX + (cos(backAngle2) * chevronArmPx).toFloat(),
      tipY + (sin(backAngle2) * chevronArmPx).toFloat(),
    )
  }

  override fun onDetachedFromWindow() {
    handler.removeCallbacks(tickTask)
    handler.removeCallbacks(longPressTask)
    touchFadeAnimator?.cancel()
    flashAnimator?.cancel()
    if (isDragging) {
      isDragging = false
      onSetLeftDrag(false)
    }
    activePointerId = MotionEvent.INVALID_POINTER_ID
    holdDurationSec = 0f
    accumDx = 0f
    accumDy = 0f
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    canvas.save()
    canvas.clipPath(clipPath)

    // Base 3x3 soft muted zone fills
    for (i in 0 until 9) {
      canvas.drawRect(cellRects[i], cellPaints[i])
    }

    // Active zone soft highlight
    if (touchAlpha > 0.005f) {
      activeOverlayPaint.color = if (isDragging) themeColors.primary else themeColors.onSurface
      val overlayStrength = if (isDragging) 0.22f else 0.10f
      activeOverlayPaint.alpha = (overlayStrength * touchAlpha * 255f).toInt()
      canvas.drawRect(cellRects[activeCell.index], activeOverlayPaint)
    }

    // Hairline grid dividers
    canvas.drawLine(colDivider1, 0f, colDivider1, height.toFloat(), dividerPaint)
    canvas.drawLine(colDivider2, 0f, colDivider2, height.toFloat(), dividerPaint)
    canvas.drawLine(0f, rowDivider1, width.toFloat(), rowDivider1, dividerPaint)
    canvas.drawLine(0f, rowDivider2, width.toFloat(), rowDivider2, dividerPaint)

    // Subtle directional chevrons in outer zones and dot in center
    for (i in 0 until 9) {
      if (i == 4) {
        canvas.drawCircle(centerX, centerY, centerDotRadiusPx, centerDotPaint)
      } else {
        canvas.drawPath(chevronPaths[i], chevronPaint)
      }
    }

    // Center tap flash ripple
    if (flashAlpha > 0.005f) {
      flashPaint.alpha = (flashAlpha * 255f).toInt()
      canvas.drawCircle(flashCenterX, flashCenterY, flashRadiusPx, flashPaint)
    }

    // Smooth gliding touch halo under finger
    if (touchAlpha > 0.005f) {
      val accent = themeColors.primary
      haloFillPaint.color = accent
      haloFillPaint.alpha = ((if (isDragging) 0.24f else 0.14f) * touchAlpha * 255f).toInt()
      canvas.drawCircle(touchX, touchY, haloRadiusPx, haloFillPaint)

      haloStrokePaint.color = accent
      haloStrokePaint.alpha = ((if (isDragging) 0.90f else 0.55f) * touchAlpha * 255f).toInt()
      canvas.drawCircle(touchX, touchY, haloRadiusPx, haloStrokePaint)

      haloCorePaint.color = accent
      haloCorePaint.alpha = ((if (isDragging) 0.95f else 0.72f) * touchAlpha * 255f).toInt()
      canvas.drawCircle(touchX, touchY, haloInnerRadiusPx, haloCorePaint)
    }

    canvas.restore()

    borderPaint.color = if (isDragging) themeColors.primary else themeColors.outlineVariant
    borderPaint.strokeWidth = if (isDragging) dragStrokePx else idleStrokePx
    canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        touchFadeAnimator?.cancel()
        activePointerId = event.getPointerId(0)
        touchX = event.x.coerceIn(0f, width.toFloat())
        touchY = event.y.coerceIn(0f, height.toFloat())
        activeCell = ZonePadMath.cellAt(touchX, touchY, width.toFloat(), height.toFloat())
        holdDurationSec = 0f
        accumDx = 0f
        accumDy = 0f
        hasLeftCenter = !activeCell.isCenter
        isDragging = false
        touchAlpha = 1f
        lastTickMs = SystemClock.uptimeMillis()

        handler.removeCallbacks(tickTask)
        handler.removeCallbacks(longPressTask)
        handler.postDelayed(tickTask, TICK_INTERVAL_MS)
        if (activeCell.isCenter) {
          handler.postDelayed(longPressTask, LONG_PRESS_MS)
        }
        invalidate()
        return true
      }

      MotionEvent.ACTION_MOVE -> {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return true

        touchX = event.getX(index).coerceIn(0f, width.toFloat())
        touchY = event.getY(index).coerceIn(0f, height.toFloat())
        val newCell = ZonePadMath.cellAt(touchX, touchY, width.toFloat(), height.toFloat())
        if (newCell != activeCell) {
          performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          if (!newCell.isCenter && !hasLeftCenter) {
            hasLeftCenter = true
            handler.removeCallbacks(longPressTask)
          }
          if (newCell.isCenter) {
            holdDurationSec = 0f
            accumDx = 0f
            accumDy = 0f
          }
          activeCell = newCell
        }
        invalidate()
        return true
      }

      MotionEvent.ACTION_POINTER_UP -> {
        val pointerId = event.getPointerId(event.actionIndex)
        if (pointerId == activePointerId) {
          finishTouchGesture(isCancel = false)
        }
        return true
      }

      MotionEvent.ACTION_UP -> {
        finishTouchGesture(isCancel = false)
        return true
      }

      MotionEvent.ACTION_CANCEL -> {
        finishTouchGesture(isCancel = true)
        return true
      }
    }
    return super.onTouchEvent(event)
  }

  private fun finishTouchGesture(isCancel: Boolean) {
    if (activePointerId == MotionEvent.INVALID_POINTER_ID) return
    activePointerId = MotionEvent.INVALID_POINTER_ID
    handler.removeCallbacks(longPressTask)
    handler.removeCallbacks(tickTask)
    holdDurationSec = 0f
    accumDx = 0f
    accumDy = 0f

    if (isDragging) {
      isDragging = false
      onSetLeftDrag(false)
    } else if (!isCancel && !hasLeftCenter) {
      triggerTapFlash(centerX, centerY)
      performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
      onLeftClick()
    }

    fadeOutTouch()
  }

  private fun fadeOutTouch() {
    touchFadeAnimator?.cancel()
    if (touchAlpha <= 0.01f) {
      touchAlpha = 0f
      invalidate()
      return
    }
    touchFadeAnimator =
      ValueAnimator.ofFloat(touchAlpha, 0f).apply {
        duration = FADE_OUT_MS
        addUpdateListener {
          touchAlpha = it.animatedValue as Float
          invalidate()
        }
        start()
      }
  }

  private fun triggerTapFlash(x: Float, y: Float) {
    flashCenterX = x
    flashCenterY = y
    flashAnimator?.cancel()
    flashAnimator =
      ValueAnimator.ofFloat(0.30f, 0f).apply {
        duration = TAP_FLASH_MS
        addUpdateListener {
          flashAlpha = it.animatedValue as Float
          invalidate()
        }
        start()
      }
  }

  companion object {
    private const val TICK_INTERVAL_MS = 12L
    private const val LONG_PRESS_MS = 360L
    private const val FADE_OUT_MS = 140L
    private const val TAP_FLASH_MS = 170L
  }
}
