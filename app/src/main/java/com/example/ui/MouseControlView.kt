package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R

class MouseControlView(
  context: Context,
  private val themeColors: ThemeColors,
  onMouseMove: (dx: Int, dy: Int) -> Unit,
  onSetLeftDrag: (down: Boolean) -> Unit,
  onLeftClick: () -> Unit,
  private val onScroll: (wheelV: Int, wheelH: Int) -> Unit,
  private val onSetRightButton: (down: Boolean) -> Unit,
  private val onRightClick: () -> Unit,
  private val onPlayPause: () -> Unit,
  private val onCtrlZoom: (zoomIn: Boolean) -> Unit,
  onSendText: (String) -> Unit,
  onSendKeyTap: (usageId: Int, shift: Boolean) -> Unit,
) : LinearLayout(context) {

  private val deviceNameView: TextView
  private val joystickView: VirtualJoystickView
  private val keyboardInputView: HidKeyboardInputView
  private var keyboardButtonBg: FrameLayout? = null
  private var keyboardButtonIcon: ImageView? = null
  private var keyboardIdleBg: GradientDrawable? = null
  private var keyboardActiveBg: GradientDrawable? = null
  private var keyboardOpen = false
  private var keyboardOpenedAtMs = 0L
  private var wasImeVisibleByLayout = false
  private val imeThresholdPx = dp(context, 150f)
  private val visibleFrameRect = Rect()
  private var ctrlButtonBg: FrameLayout? = null
  private var ctrlButtonText: TextView? = null
  private var ctrlIdleBg: GradientDrawable? = null
  private var ctrlActiveBg: GradientDrawable? = null
  private var ctrlArmed = false

  private val globalLayoutListener =
    ViewTreeObserver.OnGlobalLayoutListener {
      val root = rootView ?: return@OnGlobalLayoutListener
      root.getWindowVisibleDisplayFrame(visibleFrameRect)
      val keypadHeight = root.height - visibleFrameRect.bottom
      val imeVisible = keypadHeight > imeThresholdPx
      if (imeVisible) {
        wasImeVisibleByLayout = true
        setKeyboardOpenVisual(true)
      } else if (wasImeVisibleByLayout) {
        wasImeVisibleByLayout = false
        keyboardInputView.clearFocus()
        setKeyboardOpenVisual(false)
      }
    }

  init {
    orientation = VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    setBackgroundColor(themeColors.background)
    val hPad = dp(context, 16f)
    val vPad = dp(context, 8f)
    setPadding(hPad, vPad, hPad, vPad)

    setOnApplyWindowInsetsListener { v, insets ->
      val top =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).top
        } else {
          @Suppress("DEPRECATION") insets.systemWindowInsetTop
        }
      val bottom =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          val sysBottom = insets.getInsets(WindowInsets.Type.systemBars()).bottom
          val imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom
          val imeVisible = insets.isVisible(WindowInsets.Type.ime())
          if (imeVisible) {
            setKeyboardOpenVisual(true)
          } else if (keyboardOpen && SystemClock.uptimeMillis() - keyboardOpenedAtMs > 250L) {
            keyboardInputView.clearFocus()
            setKeyboardOpenVisual(false)
          }
          maxOf(sysBottom, imeBottom)
        } else {
          @Suppress("DEPRECATION") insets.systemWindowInsetBottom
        }
      v.setPadding(hPad, top + vPad, hPad, bottom + vPad)
      insets
    }

    // Minimal top status bar: ONLY status dot + connected device's name
    val statusBar =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        setPadding(dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 8f))
      }

    val dotSize = dp(context, 9f)
    val dotView =
      View(context).apply {
        layoutParams = LayoutParams(dotSize, dotSize).apply { marginEnd = dp(context, 10f) }
        contentDescription = context.getString(R.string.cd_connected_dot)
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(themeColors.statusConnected)
          }
      }

    deviceNameView =
      TextView(context).apply {
        tag = "connected_device_name"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(themeColors.onSurface)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      }

    statusBar.addView(dotView)
    statusBar.addView(deviceNameView)
    addView(statusBar)

    // Upper half: clean, text-free floating virtual thumbstick area
    joystickView =
      VirtualJoystickView(context, themeColors, onMouseMove, onSetLeftDrag, onLeftClick).apply {
        tag = "joystick_surface"
        layoutParams =
          LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(context, 6f)
            bottomMargin = dp(context, 14f)
          }
      }
    addView(joystickView)

    // Lower half: compact 3x3 thumb pad (5 primary buttons + Keyboard & Ctrl corners)
    addView(buildThumbPad())

    // Minimal invisible IME bridge for direct phone-keyboard typing over Bluetooth HID
    keyboardInputView =
      HidKeyboardInputView(
        context = context,
        onSendText = onSendText,
        onSendKeyTap = onSendKeyTap,
        onKeyboardDismissed = { hideSoftKeyboard() },
      ).apply {
        layoutParams = LayoutParams(1, 1)
        alpha = 0f
      }
    addView(keyboardInputView)
  }

  fun setDeviceName(name: String) {
    deviceNameView.text = name
  }

  fun resetTransientControls() {
    if (ctrlArmed) {
      ctrlArmed = false
      updateCtrlVisual(false)
    }
    hideSoftKeyboard()
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
  }

  override fun onDetachedFromWindow() {
    if (viewTreeObserver.isAlive) {
      viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
    }
    resetTransientControls()
    super.onDetachedFromWindow()
  }

  private fun toggleSoftKeyboard() {
    if (keyboardOpen) {
      hideSoftKeyboard()
    } else {
      keyboardOpenedAtMs = SystemClock.uptimeMillis()
      keyboardInputView.requestFocus()
      val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
      imm?.showSoftInput(keyboardInputView, InputMethodManager.SHOW_IMPLICIT)
      setKeyboardOpenVisual(true)
    }
  }

  private fun hideSoftKeyboard() {
    wasImeVisibleByLayout = false
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(keyboardInputView.windowToken, 0)
    keyboardInputView.clearFocus()
    setKeyboardOpenVisual(false)
  }

  private fun setKeyboardOpenVisual(open: Boolean) {
    if (keyboardOpen == open && keyboardButtonBg?.background != null) return
    keyboardOpen = open
    keyboardButtonBg?.background = if (open) keyboardActiveBg else keyboardIdleBg
    val iconSz = dp(context, 22f)
    val iconColor = if (open) themeColors.onPrimary else themeColors.onSurfaceVariant
    keyboardButtonIcon?.setImageDrawable(
      IconDrawables.create(IconDrawables.Kind.KEYBOARD, iconColor, iconSz)
    )
  }

  private fun updateCtrlVisual(active: Boolean) {
    ctrlButtonBg?.background = if (active) ctrlActiveBg else ctrlIdleBg
    ctrlButtonText?.setTextColor(if (active) themeColors.onPrimary else themeColors.onSurfaceVariant)
  }

  private fun buildThumbPad(): LinearLayout {
    val btnSize = dp(context, 68f)
    val gap = dp(context, 12f)

    val pad =
      LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams =
          LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 8f)
          }
      }

    // Top: Scroll Up
    pad.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_UP,
        context.getString(R.string.cd_scroll_up),
        "scroll_up_button",
        btnSize,
        wheelV = 1,
        wheelH = 0,
      ).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { bottomMargin = gap }
      }
    )

    // Middle row: Left Scroll, Center Right-Click / Play-Pause, Right Scroll
    val middleRow =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams =
          LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = gap
          }
      }

    middleRow.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_LEFT,
        context.getString(R.string.cd_scroll_left),
        "scroll_left_button",
        btnSize,
        wheelV = 0,
        wheelH = -1,
      ).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    middleRow.addView(
      createCenterButton(btnSize).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    middleRow.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_RIGHT,
        context.getString(R.string.cd_scroll_right),
        "scroll_right_button",
        btnSize,
        wheelV = 0,
        wheelH = 1,
      )
    )
    pad.addView(middleRow)

    // Bottom row: 52dp Keyboard circle (lower-left), Scroll Down, 52dp Ctrl circle (lower-right)
    val bottomRow =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
      }

    bottomRow.addView(
      createCornerSlot(btnSize, createKeyboardButton()).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    bottomRow.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_DOWN,
        context.getString(R.string.cd_scroll_down),
        "scroll_down_button",
        btnSize,
        wheelV = -1,
        wheelH = 0,
      ).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    bottomRow.addView(
      createCornerSlot(btnSize, createCtrlButton())
    )
    pad.addView(bottomRow)

    return pad
  }

  private fun createCornerSlot(slotSizePx: Int, child: View): FrameLayout =
    FrameLayout(context).apply {
      layoutParams = LayoutParams(slotSizePx, slotSizePx)
      addView(child)
    }

  private fun createKeyboardButton(): View {
    val circleSize = dp(context, 52f)
    val idleBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.surfaceContainerHigh)
      }
    val activeBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.primary)
      }
    keyboardIdleBg = idleBg
    keyboardActiveBg = activeBg

    val container =
      FrameLayout(context).apply {
        tag = "keyboard_toggle_button"
        contentDescription = context.getString(R.string.cd_keyboard_toggle)
        layoutParams = FrameLayout.LayoutParams(circleSize, circleSize, Gravity.CENTER)
        background = idleBg
        isClickable = true
        isFocusable = true
        setOnClickListener {
          it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          toggleSoftKeyboard()
        }
      }

    val iconSz = dp(context, 22f)
    val iconView =
      ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
        setImageDrawable(
          IconDrawables.create(IconDrawables.Kind.KEYBOARD, themeColors.onSurfaceVariant, iconSz)
        )
      }
    container.addView(iconView)
    keyboardButtonBg = container
    keyboardButtonIcon = iconView
    return container
  }

  private fun createCtrlButton(): View {
    val circleSize = dp(context, 52f)
    val idleBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.surfaceContainerHigh)
      }
    val activeBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.primary)
      }
    ctrlIdleBg = idleBg
    ctrlActiveBg = activeBg

    val label =
      TextView(context).apply {
        text = context.getString(R.string.label_ctrl)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(themeColors.onSurfaceVariant)
        gravity = Gravity.CENTER
        layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
      }

    val container =
      FrameLayout(context).apply {
        tag = "ctrl_modifier_button"
        contentDescription = context.getString(R.string.cd_ctrl_modifier)
        layoutParams = FrameLayout.LayoutParams(circleSize, circleSize, Gravity.CENTER)
        background = idleBg
        isClickable = true
        isFocusable = true
        addView(label)
        setOnClickListener {
          ctrlArmed = !ctrlArmed
          it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          updateCtrlVisual(ctrlArmed)
        }
      }

    ctrlButtonBg = container
    ctrlButtonText = label
    return container
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun createScrollButton(
    iconKind: IconDrawables.Kind,
    cd: String,
    tagName: String,
    sizePx: Int,
    wheelV: Int,
    wheelH: Int,
  ): View {
    val idleBg = roundedShape(context, themeColors.surfaceContainerHigh, 20f)
    val pressedBg = roundedShape(context, themeColors.primaryContainer, 20f)

    val container =
      FrameLayout(context).apply {
        tag = tagName
        contentDescription = cd
        layoutParams = LayoutParams(sizePx, sizePx)
        background = idleBg
      }

    val iconSz = dp(context, 26f)
    val iconView =
      ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
        setImageDrawable(IconDrawables.create(iconKind, themeColors.onSurface, iconSz))
      }
    container.addView(iconView)

    val emitScrollTick = {
      if (wheelV != 0 && wheelH == 0 && ctrlArmed) {
        onCtrlZoom(wheelV > 0)
        90L
      } else {
        onScroll(wheelV, wheelH)
        65L
      }
    }

    val handler = Handler(Looper.getMainLooper())
    val repeatTask =
      object : Runnable {
        override fun run() {
          val nextDelay = emitScrollTick()
          handler.postDelayed(this, nextDelay)
        }
      }

    container.setOnTouchListener { v, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          v.background = pressedBg
          iconView.setImageDrawable(
            IconDrawables.create(iconKind, themeColors.onPrimaryContainer, iconSz)
          )
          v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          emitScrollTick()
          handler.removeCallbacks(repeatTask)
          handler.postDelayed(repeatTask, 300L)
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(repeatTask)
          v.background = idleBg
          iconView.setImageDrawable(IconDrawables.create(iconKind, themeColors.onSurface, iconSz))
          true
        }
        else -> true
      }
    }
    return container
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun createCenterButton(sizePx: Int): View {
    val idleBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.secondaryContainer)
      }
    val pressedBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.primary)
      }

    val container =
      FrameLayout(context).apply {
        tag = "right_click_button"
        contentDescription = context.getString(R.string.cd_right_click_media)
        layoutParams = LayoutParams(sizePx, sizePx)
        background = idleBg
      }

    val iconSz = dp(context, 24f)
    val iconView =
      ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
        setImageDrawable(
          IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onSecondaryContainer, iconSz)
        )
      }
    container.addView(iconView)

    val handler = Handler(Looper.getMainLooper())
    val doubleTapOrHoldMs = 220L
    var holdingRight = false
    var ignoringSecondUp = false
    var pendingTapRunnable: Runnable? = null

    val holdRunnable = Runnable {
      holdingRight = true
      container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      onSetRightButton(true)
    }

    container.setOnTouchListener { v, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          v.background = pressedBg
          iconView.setImageDrawable(
            IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onPrimary, iconSz)
          )

          val pending = pendingTapRunnable
          if (pending != null) {
            // Double-tap within window: cancel right-click and immediately send Play/Pause
            handler.removeCallbacks(pending)
            pendingTapRunnable = null
            ignoringSecondUp = true
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onPlayPause()
          } else {
            ignoringSecondUp = false
            holdingRight = false
            handler.postDelayed(holdRunnable, doubleTapOrHoldMs)
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(holdRunnable)
          v.background = idleBg
          iconView.setImageDrawable(
            IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onSecondaryContainer, iconSz)
          )

          if (ignoringSecondUp) {
            ignoringSecondUp = false
          } else if (holdingRight) {
            holdingRight = false
            onSetRightButton(false)
          } else if (event.actionMasked == MotionEvent.ACTION_UP) {
            val tapTask = Runnable {
              pendingTapRunnable = null
              v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
              onRightClick()
            }
            pendingTapRunnable = tapTask
            handler.postDelayed(tapTask, doubleTapOrHoldMs)
          }
          true
        }
        else -> true
      }
    }
    return container
  }
}
