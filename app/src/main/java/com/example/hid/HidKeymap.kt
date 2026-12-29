package com.example.hid

data class HidKeyStroke(
  val usageId: Int,
  val shift: Boolean = false,
)

/**
 * Pure US-ASCII character to USB HID Keyboard/Keypad usage ID lookup table.
 */
object HidKeymap {

  fun lookup(ch: Char): HidKeyStroke? =
    when (ch) {
      in 'a'..'z' -> HidKeyStroke(0x04 + (ch - 'a'), shift = false)
      in 'A'..'Z' -> HidKeyStroke(0x04 + (ch - 'A'), shift = true)
      in '1'..'9' -> HidKeyStroke(0x1E + (ch - '1'), shift = false)
      '0' -> HidKeyStroke(0x27, shift = false)
      '\n', '\r' -> HidKeyStroke(HidDescriptors.KEY_ENTER, shift = false)
      '\b' -> HidKeyStroke(HidDescriptors.KEY_BACKSPACE, shift = false)
      '\t' -> HidKeyStroke(HidDescriptors.KEY_TAB, shift = false)
      ' ' -> HidKeyStroke(HidDescriptors.KEY_SPACE, shift = false)
      '!' -> HidKeyStroke(0x1E, shift = true)
      '@' -> HidKeyStroke(0x1F, shift = true)
      '#' -> HidKeyStroke(0x20, shift = true)
      '$' -> HidKeyStroke(0x21, shift = true)
      '%' -> HidKeyStroke(0x22, shift = true)
      '^' -> HidKeyStroke(0x23, shift = true)
      '&' -> HidKeyStroke(0x24, shift = true)
      '*' -> HidKeyStroke(0x25, shift = true)
      '(' -> HidKeyStroke(0x26, shift = true)
      ')' -> HidKeyStroke(0x27, shift = true)
      '-' -> HidKeyStroke(0x2D, shift = false)
      '_' -> HidKeyStroke(0x2D, shift = true)
      '=' -> HidKeyStroke(0x2E, shift = false)
      '+' -> HidKeyStroke(0x2E, shift = true)
      '[' -> HidKeyStroke(0x2F, shift = false)
      '{' -> HidKeyStroke(0x2F, shift = true)
      ']' -> HidKeyStroke(0x30, shift = false)
      '}' -> HidKeyStroke(0x30, shift = true)
      '\\' -> HidKeyStroke(0x31, shift = false)
      '|' -> HidKeyStroke(0x31, shift = true)
      ';' -> HidKeyStroke(0x33, shift = false)
      ':' -> HidKeyStroke(0x33, shift = true)
      '\'' -> HidKeyStroke(0x34, shift = false)
      '"' -> HidKeyStroke(0x34, shift = true)
      '`' -> HidKeyStroke(0x35, shift = false)
      '~' -> HidKeyStroke(0x35, shift = true)
      ',' -> HidKeyStroke(0x36, shift = false)
      '<' -> HidKeyStroke(0x36, shift = true)
      '.' -> HidKeyStroke(0x37, shift = false)
      '>' -> HidKeyStroke(0x37, shift = true)
      '/' -> HidKeyStroke(0x38, shift = false)
      '?' -> HidKeyStroke(0x38, shift = true)
      else -> null
    }
}
