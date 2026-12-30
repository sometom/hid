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

/**
 * Pure native Canvas floating virtual thumbstick that drives the Bluetooth mouse cursor:
 * - Subtle static dot grid and faint center reticle at rest (0% CPU/GPU when idle)
 * - Floating base ring clamped cleanly inside surface bounds on touch down
 * - Radial deadzone + progressive velocity curve driven by a touch-only ~83Hz tick
 * - Quick tap inside deadzone left-clicks; long-press locks left-drag until lifted
 */
class VirtualJoystickView(
  context: Context,
  private val themeColors: ThemeColors,
  private val onMouseMove: (dx: Int, dy: Int) -> Unit,
  private val onSetLeftDrag: (down: Boolean) -> Unit,
  private val onLeftClick: () -> Unit,
) : View(context) {

  private val cornerRadiusPx = dpF(context, 24f)
  private val idleStrokePx = dpF(context, 1f)
  private val dragStrokePx = dpF(context, 2.5f)
  private val baseRadiusPx = dpF(context, 96f)
  private val knobRadiusPx = dpF(context, 26f)
  private val anchorMarginPx = baseRadiusPx + knobRadiusPx * 0.5f + dpF(context, 8f)
  private val flashRadiusPx = dpF(context, 54f)

  private val bgPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.surfaceContainerLow
      style = Paint.Style.FILL
    }
  private val borderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
    }
  private val dotPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.16f)
      strokeWidth = dpF(context, 2.5f)
      strokeCap = Paint.Cap.ROUND
    }
  private val reticlePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.22f)
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 1.5f)
    }
  private val reticleCenterPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = withAlpha(themeColors.onSurfaceVariant, 0.24f)
      style = Paint.Style.FILL
    }
  private val baseFillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.primary
      style = Paint.Style.FILL
    }
  private val baseStrokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
    }
  private val deadzonePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.onSurfaceVariant
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 1f)
    }
  private val stemPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.primary
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 3f)
      strokeCap = Paint.Cap.ROUND
    }
  private val knobFillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
    }
  private val knobStrokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dpF(context, 2f)
    }
  private val flashPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = themeColors.primary
      style = Paint.Style.FILL
    }

  private val boundsRect = RectF()
  private val clipPath = Path()
  private var dotPoints = FloatArray(0)
  private var centerX = 0f
  private var centerY = 0f

  private val handler = Handler(Looper.getMainLooper())
  private var activePointerId = MotionEvent.INVALID_POINTER_ID
  private var anchorX = 0f
  private var anchorY = 0f
  private var knobX = 0f
  private var knobY = 0f
  private var velocityX = 0f
  private var velocityY = 0f
  private var accumDx = 0f
  private var accumDy = 0f
  private var lastTickMs = 0L
  private var hasLeftDeadzone = false
  private var isDragging = false

  private var stickAlpha = 0f
  private var stickFadeAnimator: ValueAnimator? = null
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

        if (velocityX != 0f || velocityY != 0f) {
          accumDx += velocityX * dtSec
          accumDy += velocityY * dtSec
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
    if (!hasLeftDeadzone && activePointerId != MotionEvent.INVALID_POINTER_ID) {
      isDragging = true
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      onSetLeftDrag(true)
      invalidate()
    }
  }

  init {
    contentDescription = context.getString(R.string.cd_joystick_surface)
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    centerX = w * 0.5f
    centerY = h * 0.5f
    boundsRect.set(
      dragStrokePx * 0.5f,
      dragStrokePx * 0.5f,
      w - dragStrokePx * 0.5f,
      h - dragStrokePx * 0.5f,
    )
    clipPath.reset()
    clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

    val spacing = dpF(context, 24f)
    val cols = (w / spacing).toInt().coerceAtLeast(1)
    val rows = (h / spacing).toInt().coerceAtLeast(1)
    val startX = (w - (cols - 1) * spacing) * 0.5f
    val startY = (h - (rows - 1) * spacing) * 0.5f
    val pts = FloatArray(cols * rows * 2)
    var idx = 0
    for (r in 0 until rows) {
      val y = startY + r * spacing
      for (c in 0 until cols) {
        pts[idx++] = startX + c * spacing
        pts[idx++] = y
      }
    }
    dotPoints = pts
  }

  override fun onDetachedFromWindow() {
    handler.removeCallbacks(tickTask)
    handler.removeCallbacks(longPressTask)
    stickFadeAnimator?.cancel()
    flashAnimator?.cancel()
    if (isDragging) {
      isDragging = false
      onSetLeftDrag(false)
    }
    activePointerId = MotionEvent.INVALID_POINTER_ID
    velocityX = 0f
    velocityY = 0f
    accumDx = 0f
    accumDy = 0f
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, bgPaint)

    canvas.save()
    canvas.clipPath(clipPath)

    if (dotPoints.isNotEmpty()) {
      canvas.drawPoints(dotPoints, dotPaint)
    }

    // Subtle resting reticle in the center hints at thumbstick mode while keeping idle UI calm
    if (stickAlpha < 0.99f && centerX > 0f && centerY > 0f) {
      val idleFactor = 1f - stickAlpha
      reticlePaint.alpha = (0.22f * idleFactor * 255f).toInt()
      reticleCenterPaint.alpha = (0.24f * idleFactor * 255f).toInt()
      val reticleRadius = minOf(baseRadiusPx * 0.85f, minOf(centerX, centerY) - dpF(context, 12f))
      if (reticleRadius > 0f) {
        canvas.drawCircle(centerX, centerY, reticleRadius, reticlePaint)
      }
      canvas.drawCircle(centerX, centerY, dpF(context, 4f), reticleCenterPaint)
    }

    if (flashAlpha > 0.005f) {
      flashPaint.alpha = (flashAlpha * 255f).toInt()
      canvas.drawCircle(flashCenterX, flashCenterY, flashRadiusPx, flashPaint)
    }

    if (stickAlpha > 0.005f) {
      // Base ring + subtle fill
      baseFillPaint.alpha = ((if (isDragging) 0.14f else 0.08f) * stickAlpha * 255f).toInt()
      canvas.drawCircle(anchorX, anchorY, baseRadiusPx, baseFillPaint)

      deadzonePaint.alpha = (0.16f * stickAlpha * 255f).toInt()
      canvas.drawCircle(
        anchorX,
        anchorY,
        baseRadiusPx * JoystickMath.DEFAULT_DEADZONE_FRACTION,
        deadzonePaint,
      )

      baseStrokePaint.color = if (isDragging) themeColors.primary else themeColors.onSurfaceVariant
      baseStrokePaint.strokeWidth = if (isDragging) dragStrokePx else dpF(context, 1.5f)
      baseStrokePaint.alpha = ((if (isDragging) 0.85f else 0.35f) * stickAlpha * 255f).toInt()
      canvas.drawCircle(anchorX, anchorY, baseRadiusPx, baseStrokePaint)

      // Connecting stem between anchor and displaced puck
      if (knobX != anchorX || knobY != anchorY) {
        stemPaint.alpha = (0.35f * stickAlpha * 255f).toInt()
        canvas.drawLine(anchorX, anchorY, knobX, knobY, stemPaint)
      }

      // Thumb puck
      knobFillPaint.color = if (isDragging) themeColors.primary else themeColors.primaryContainer
      knobFillPaint.alpha = (0.95f * stickAlpha * 255f).toInt()
      canvas.drawCircle(knobX, knobY, knobRadiusPx, knobFillPaint)

      knobStrokePaint.color = if (isDragging) themeColors.onPrimary else themeColors.primary
      knobStrokePaint.alpha = ((if (isDragging) 0.7f else 0.85f) * stickAlpha * 255f).toInt()
      canvas.drawCircle(
        knobX,
        knobY,
        if (isDragging) knobRadiusPx - dpF(context, 5f) else knobRadiusPx,
        knobStrokePaint,
      )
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
        stickFadeAnimator?.cancel()
        activePointerId = event.getPointerId(0)
        anchorX = JoystickMath.clampAnchor(event.x, anchorMarginPx, width.toFloat())
        anchorY = JoystickMath.clampAnchor(event.y, anchorMarginPx, height.toFloat())
        knobX = anchorX
        knobY = anchorY
        velocityX = 0f
        velocityY = 0f
        accumDx = 0f
        accumDy = 0f
        hasLeftDeadzone = false
        isDragging = false
        stickAlpha = 1f
        lastTickMs = SystemClock.uptimeMillis()

        handler.removeCallbacks(tickTask)
        handler.removeCallbacks(longPressTask)
        handler.postDelayed(tickTask, TICK_INTERVAL_MS)
        handler.postDelayed(longPressTask, LONG_PRESS_MS)
        invalidate()
        return true
      }

      MotionEvent.ACTION_MOVE -> {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return true

        val output =
          JoystickMath.compute(
            rawDx = event.getX(index) - anchorX,
            rawDy = event.getY(index) - anchorY,
            maxRadius = baseRadiusPx,
          )
        knobX = anchorX + output.knobOffsetX
        knobY = anchorY + output.knobOffsetY
        velocityX = output.velocityX
        velocityY = output.velocityY

        if (output.pastDeadzone && !hasLeftDeadzone) {
          hasLeftDeadzone = true
          handler.removeCallbacks(longPressTask)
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
    velocityX = 0f
    velocityY = 0f
    accumDx = 0f
    accumDy = 0f

    if (isDragging) {
      isDragging = false
      onSetLeftDrag(false)
    } else if (!isCancel && !hasLeftDeadzone) {
      triggerTapFlash(anchorX, anchorY)
      performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
      onLeftClick()
    }

    knobX = anchorX
    knobY = anchorY
    fadeOutStick()
  }

  private fun fadeOutStick() {
    stickFadeAnimator?.cancel()
    if (stickAlpha <= 0.01f) {
      stickAlpha = 0f
      invalidate()
      return
    }
    stickFadeAnimator =
      ValueAnimator.ofFloat(stickAlpha, 0f).apply {
        duration = FADE_OUT_MS
        addUpdateListener {
          stickAlpha = it.animatedValue as Float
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
      ValueAnimator.ofFloat(0.28f, 0f).apply {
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
    private const val FADE_OUT_MS = 150L
    private const val TAP_FLASH_MS = 170L
  }
}
