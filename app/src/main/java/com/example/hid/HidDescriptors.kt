package com.example.hid

/**
 * Standard USB/Bluetooth HID descriptor combining:
 * - Report ID 1: 3-button Relative Mouse + Vertical Wheel + Horizontal AC Pan (5 bytes)
 * - Report ID 2: Consumer Control bitmap for Play/Pause, Volume Up, Volume Down (1 byte)
 * - Report ID 3: Standard 6KRO Keyboard (modifiers + reserved + 6 keys, 8 bytes)
 */
object HidDescriptors {
  const val REPORT_ID_MOUSE: Int = 1
  const val REPORT_ID_CONSUMER: Int = 2
  const val REPORT_ID_KEYBOARD: Int = 3

  const val BUTTON_LEFT: Int = 0x01
  const val BUTTON_RIGHT: Int = 0x02

  const val CONSUMER_PLAY_PAUSE: Int = 0x01
  const val CONSUMER_VOLUME_UP: Int = 0x02
  const val CONSUMER_VOLUME_DOWN: Int = 0x04

  const val MOD_LEFT_CTRL: Int = 0x01
  const val MOD_LEFT_SHIFT: Int = 0x02

  const val KEY_ENTER: Int = 0x28
  const val KEY_BACKSPACE: Int = 0x2A
  const val KEY_TAB: Int = 0x2B
  const val KEY_SPACE: Int = 0x2C
  const val KEY_MINUS: Int = 0x2D
  const val KEY_EQUAL: Int = 0x2E

  val COMPOSITE_DESCRIPTOR: ByteArray =
    byteArrayOf(
      // --- Report ID 1: Mouse (Buttons + X + Y + Wheel + AC Pan) ---
      0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
      0x09.toByte(), 0x02.toByte(), // Usage (Mouse)
      0xA1.toByte(), 0x01.toByte(), // Collection (Application)
      0x85.toByte(), REPORT_ID_MOUSE.toByte(), // Report ID (1)
      0x09.toByte(), 0x01.toByte(), // Usage (Pointer)
      0xA1.toByte(), 0x00.toByte(), // Collection (Physical)
      // 3 Buttons (Left, Right, Middle)
      0x05.toByte(), 0x09.toByte(), // Usage Page (Button)
      0x19.toByte(), 0x01.toByte(), // Usage Minimum (Button 1)
      0x29.toByte(), 0x03.toByte(), // Usage Maximum (Button 3)
      0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
      0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
      0x95.toByte(), 0x03.toByte(), // Report Count (3)
      0x75.toByte(), 0x01.toByte(), // Report Size (1)
      0x81.toByte(), 0x02.toByte(), // Input (Data, Var, Abs)
      // 5 bits padding
      0x95.toByte(), 0x01.toByte(), // Report Count (1)
      0x75.toByte(), 0x05.toByte(), // Report Size (5)
      0x81.toByte(), 0x03.toByte(), // Input (Const, Array, Abs)
      // X, Y, Vertical Wheel (-127..127)
      0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
      0x09.toByte(), 0x30.toByte(), // Usage (X)
      0x09.toByte(), 0x31.toByte(), // Usage (Y)
      0x09.toByte(), 0x38.toByte(), // Usage (Wheel)
      0x15.toByte(), 0x81.toByte(), // Logical Minimum (-127)
      0x25.toByte(), 0x7F.toByte(), // Logical Maximum (127)
      0x75.toByte(), 0x08.toByte(), // Report Size (8)
      0x95.toByte(), 0x03.toByte(), // Report Count (3)
      0x81.toByte(), 0x06.toByte(), // Input (Data, Var, Rel)
      // Horizontal Pan (AC Pan) (-127..127)
      0x05.toByte(), 0x0C.toByte(), // Usage Page (Consumer)
      0x0A.toByte(), 0x38.toByte(), 0x02.toByte(), // Usage (AC Pan - 0x0238)
      0x15.toByte(), 0x81.toByte(), // Logical Minimum (-127)
      0x25.toByte(), 0x7F.toByte(), // Logical Maximum (127)
      0x75.toByte(), 0x08.toByte(), // Report Size (8)
      0x95.toByte(), 0x01.toByte(), // Report Count (1)
      0x81.toByte(), 0x06.toByte(), // Input (Data, Var, Rel)
      0xC0.toByte(), // End Collection (Physical)
      0xC0.toByte(), // End Collection (Application)

      // --- Report ID 2: Consumer Control (Play/Pause, Vol+, Vol-) ---
      0x05.toByte(), 0x0C.toByte(), // Usage Page (Consumer)
      0x09.toByte(), 0x01.toByte(), // Usage (Consumer Control)
      0xA1.toByte(), 0x01.toByte(), // Collection (Application)
      0x85.toByte(), REPORT_ID_CONSUMER.toByte(), // Report ID (2)
      0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
      0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
      0x75.toByte(), 0x01.toByte(), // Report Size (1)
      0x95.toByte(), 0x03.toByte(), // Report Count (3)
      0x09.toByte(), 0xCD.toByte(), // Usage (Play/Pause - 0x00CD)
      0x09.toByte(), 0xE9.toByte(), // Usage (Volume Increment - 0x00E9)
      0x09.toByte(), 0xEA.toByte(), // Usage (Volume Decrement - 0x00EA)
      0x81.toByte(), 0x02.toByte(), // Input (Data, Var, Abs)
      // 5 bits padding
      0x95.toByte(), 0x05.toByte(), // Report Count (5)
      0x81.toByte(), 0x03.toByte(), // Input (Const, Array, Abs)
      0xC0.toByte(), // End Collection (Application)

      // --- Report ID 3: Standard 6KRO Keyboard (Modifiers + Reserved + 6 Keys) ---
      0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
      0x09.toByte(), 0x06.toByte(), // Usage (Keyboard)
      0xA1.toByte(), 0x01.toByte(), // Collection (Application)
      0x85.toByte(), REPORT_ID_KEYBOARD.toByte(), // Report ID (3)
      // 8 Modifier bits (Left Ctrl..Right GUI)
      0x05.toByte(), 0x07.toByte(), // Usage Page (Keyboard/Keypad)
      0x19.toByte(), 0xE0.toByte(), // Usage Minimum (224 - Left Control)
      0x29.toByte(), 0xE7.toByte(), // Usage Maximum (231 - Right GUI)
      0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
      0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
      0x75.toByte(), 0x01.toByte(), // Report Size (1)
      0x95.toByte(), 0x08.toByte(), // Report Count (8)
      0x81.toByte(), 0x02.toByte(), // Input (Data, Var, Abs)
      // 1 Reserved byte
      0x95.toByte(), 0x01.toByte(), // Report Count (1)
      0x75.toByte(), 0x08.toByte(), // Report Size (8)
      0x81.toByte(), 0x01.toByte(), // Input (Const, Array, Abs)
      // 6 Keycode bytes (0x00..0x65)
      0x95.toByte(), 0x06.toByte(), // Report Count (6)
      0x75.toByte(), 0x08.toByte(), // Report Size (8)
      0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
      0x25.toByte(), 0x65.toByte(), // Logical Maximum (101)
      0x05.toByte(), 0x07.toByte(), // Usage Page (Keyboard/Keypad)
      0x19.toByte(), 0x00.toByte(), // Usage Minimum (0)
      0x29.toByte(), 0x65.toByte(), // Usage Maximum (101)
      0x81.toByte(), 0x00.toByte(), // Input (Data, Array, Abs)
      0xC0.toByte(), // End Collection (Application)
    )

  fun emptyMouseReport(): ByteArray = byteArrayOf(0, 0, 0, 0, 0)

  fun emptyKeyboardReport(): ByteArray = ByteArray(8)

  fun mouseReport(
    buttons: Int,
    dx: Int,
    dy: Int,
    wheelV: Int = 0,
    wheelH: Int = 0,
  ): ByteArray =
    byteArrayOf(
      (buttons and 0x07).toByte(),
      dx.coerceIn(-127, 127).toByte(),
      dy.coerceIn(-127, 127).toByte(),
      wheelV.coerceIn(-127, 127).toByte(),
      wheelH.coerceIn(-127, 127).toByte(),
    )

  fun consumerReport(mask: Int): ByteArray = byteArrayOf((mask and 0x07).toByte())

  fun keyboardReport(modifiers: Int, keycode: Int = 0): ByteArray =
    byteArrayOf(
      (modifiers and 0xFF).toByte(),
      0,
      (keycode.coerceIn(0, 0x65)).toByte(),
      0,
      0,
      0,
      0,
      0,
    )
}
