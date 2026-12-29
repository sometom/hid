package com.example.ui

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.example.hid.HidDescriptors
import com.example.hid.HidKeymap

/**
 * Invisible zero-dependency soft keyboard bridge that forwards committed characters,
 * Backspace, Enter, Space, and Tab directly to the Bluetooth HID keyboard handler.
 */
class HidKeyboardInputView(
  context: Context,
  private val onSendText: (String) -> Unit,
  private val onSendKeyTap: (usageId: Int, shift: Boolean) -> Unit,
  private val onKeyboardDismissed: () -> Unit,
) : View(context) {

  init {
    isFocusable = true
    isFocusableInTouchMode = true
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }

  override fun onCheckIsTextEditor(): Boolean = true

  override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
      onKeyboardDismissed()
    }
    return super.onKeyPreIme(keyCode, event)
  }

  override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
    outAttrs.inputType =
      InputType.TYPE_CLASS_TEXT or
        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_SEND
    return object : BaseInputConnection(this, false) {
      override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        val value = text?.toString()
        if (!value.isNullOrEmpty()) {
          onSendText(value)
        }
        return true
      }

      override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val count = beforeLength.coerceIn(0, 32)
        for (i in 0 until count) {
          onSendKeyTap(HidDescriptors.KEY_BACKSPACE, false)
        }
        return true
      }

      override fun performEditorAction(actionCode: Int): Boolean {
        onSendKeyTap(HidDescriptors.KEY_ENTER, false)
        return true
      }

      override fun sendKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
          when (event.keyCode) {
            KeyEvent.KEYCODE_DEL -> {
              onSendKeyTap(HidDescriptors.KEY_BACKSPACE, false)
              return true
            }
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
              onSendKeyTap(HidDescriptors.KEY_ENTER, false)
              return true
            }
            KeyEvent.KEYCODE_SPACE -> {
              onSendKeyTap(HidDescriptors.KEY_SPACE, false)
              return true
            }
            KeyEvent.KEYCODE_TAB -> {
              onSendKeyTap(HidDescriptors.KEY_TAB, false)
              return true
            }
            else -> {
              val unicode = event.unicodeChar
              if (unicode != 0) {
                val stroke = HidKeymap.lookup(unicode.toChar())
                if (stroke != null) {
                  onSendKeyTap(stroke.usageId, stroke.shift)
                  return true
                }
              }
            }
          }
        }
        return super.sendKeyEvent(event)
      }
    }
  }
}
