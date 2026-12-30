package com.example

import com.example.hid.DeviceType
import com.example.hid.HidDescriptors
import com.example.hid.HidKeyStroke
import com.example.hid.HidKeymap
import com.example.hid.PairedHostDevice
import com.example.hid.sortPairedDevices
import com.example.ui.JoystickMath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class HidLogicTest {

  @Test
  fun `mouse report encodes buttons and clamps deltas`() {
    val report =
      HidDescriptors.mouseReport(
        buttons = HidDescriptors.BUTTON_LEFT or HidDescriptors.BUTTON_RIGHT,
        dx = 200,
        dy = -200,
        wheelV = 1,
        wheelH = -1,
      )
    assertArrayEquals(
      byteArrayOf(0x03.toByte(), 127.toByte(), (-127).toByte(), 1.toByte(), (-1).toByte()),
      report,
    )
  }

  @Test
  fun `consumer report encodes play pause and volume bits`() {
    assertArrayEquals(
      byteArrayOf(0x01.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_PLAY_PAUSE),
    )
    assertArrayEquals(
      byteArrayOf(0x02.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_VOLUME_UP),
    )
    assertArrayEquals(
      byteArrayOf(0x04.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_VOLUME_DOWN),
    )
  }

  @Test
  fun `keyboard report encodes modifiers and keycode in 8-byte boot layout`() {
    assertArrayEquals(
      byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
      HidDescriptors.emptyKeyboardReport(),
    )
    assertArrayEquals(
      byteArrayOf(HidDescriptors.MOD_LEFT_CTRL.toByte(), 0, 0, 0, 0, 0, 0, 0),
      HidDescriptors.keyboardReport(HidDescriptors.MOD_LEFT_CTRL),
    )
    assertArrayEquals(
      byteArrayOf(
        (HidDescriptors.MOD_LEFT_CTRL or HidDescriptors.MOD_LEFT_SHIFT).toByte(),
        0,
        0x06.toByte(),
        0,
        0,
        0,
        0,
        0,
      ),
      HidDescriptors.keyboardReport(
        modifiers = HidDescriptors.MOD_LEFT_CTRL or HidDescriptors.MOD_LEFT_SHIFT,
        keycode = 0x06,
      ),
    )
    assertArrayEquals(
      byteArrayOf(HidDescriptors.MOD_LEFT_CTRL.toByte(), 0, 0x2E.toByte(), 0, 0, 0, 0, 0),
      HidDescriptors.keyboardReport(HidDescriptors.MOD_LEFT_CTRL, HidDescriptors.KEY_EQUAL),
    )
    assertArrayEquals(
      byteArrayOf(HidDescriptors.MOD_LEFT_CTRL.toByte(), 0, 0x2D.toByte(), 0, 0, 0, 0, 0),
      HidDescriptors.keyboardReport(HidDescriptors.MOD_LEFT_CTRL, HidDescriptors.KEY_MINUS),
    )
  }

  @Test
  fun `keymap maps letters digits symbols enter backspace and space`() {
    assertEquals(HidKeyStroke(0x04, shift = false), HidKeymap.lookup('a'))
    assertEquals(HidKeyStroke(0x1D, shift = true), HidKeymap.lookup('Z'))
    assertEquals(HidKeyStroke(0x1E, shift = false), HidKeymap.lookup('1'))
    assertEquals(HidKeyStroke(0x27, shift = false), HidKeymap.lookup('0'))
    assertEquals(HidKeyStroke(0x1E, shift = true), HidKeymap.lookup('!'))
    assertEquals(HidKeyStroke(HidDescriptors.KEY_ENTER, shift = false), HidKeymap.lookup('\n'))
    assertEquals(HidKeyStroke(HidDescriptors.KEY_BACKSPACE, shift = false), HidKeymap.lookup('\b'))
    assertEquals(HidKeyStroke(HidDescriptors.KEY_SPACE, shift = false), HidKeymap.lookup(' '))
    assertNull(HidKeymap.lookup('€'))
  }

  @Test
  fun `sortPairedDevices places last used first and sorts rest alphabetically`() {
    val devices =
      listOf(
        PairedHostDevice("Work PC", "AA:BB:CC:01", DeviceType.COMPUTER, false),
        PairedHostDevice("Android Tablet", "AA:BB:CC:02", DeviceType.PHONE, false),
        PairedHostDevice("Living Room Linux", "AA:BB:CC:03", DeviceType.COMPUTER, false),
      )

    val sorted = sortPairedDevices(devices, lastUsedAddress = "AA:BB:CC:03")

    assertEquals("Living Room Linux", sorted[0].name)
    assertTrue(sorted[0].isLastUsed)
    assertEquals("Android Tablet", sorted[1].name)
    assertFalse(sorted[1].isLastUsed)
    assertEquals("Work PC", sorted[2].name)
    assertFalse(sorted[2].isLastUsed)
  }

  @Test
  fun `joystick returns zero velocity inside deadzone`() {
    val out = JoystickMath.compute(rawDx = 5f, rawDy = 5f, maxRadius = 100f)
    assertFalse(out.pastDeadzone)
    assertEquals(0f, out.velocityX, 0.0001f)
    assertEquals(0f, out.velocityY, 0.0001f)
    assertEquals(0f, out.normalizedRadius, 0.0001f)

    val justOutside = JoystickMath.compute(rawDx = 9f, rawDy = 0f, maxRadius = 100f)
    assertTrue(justOutside.pastDeadzone)
    assertTrue(justOutside.velocityX > 0f)
  }

  @Test
  fun `joystick clamps diagonals and ramps velocity monotonically`() {
    val tiny = JoystickMath.compute(rawDx = 25f, rawDy = 0f, maxRadius = 100f)
    val gentle = JoystickMath.compute(rawDx = 35f, rawDy = 0f, maxRadius = 100f)
    val medium = JoystickMath.compute(rawDx = 65f, rawDy = 0f, maxRadius = 100f)
    val fullDiag = JoystickMath.compute(rawDx = 150f, rawDy = 150f, maxRadius = 100f)

    assertTrue(tiny.pastDeadzone)
    assertTrue(tiny.velocityX > 0f && tiny.velocityX < 10f)
    assertTrue(gentle.pastDeadzone)
    assertTrue(gentle.velocityX > tiny.velocityX)
    assertTrue(medium.velocityX > gentle.velocityX)
    assertEquals(100f, hypot(fullDiag.knobOffsetX, fullDiag.knobOffsetY), 0.01f)
    assertEquals(420f, JoystickMath.DEFAULT_MAX_SPEED_COUNTS_PER_SEC, 0.01f)
    assertEquals(
      420f,
      hypot(fullDiag.velocityX, fullDiag.velocityY),
      0.1f,
    )
  }

  @Test
  fun `joystick clamps floating anchor inside surface bounds`() {
    assertEquals(64f, JoystickMath.clampAnchor(touchCoord = 10f, minMargin = 64f, surfaceSize = 400f), 0.01f)
    assertEquals(336f, JoystickMath.clampAnchor(touchCoord = 395f, minMargin = 64f, surfaceSize = 400f), 0.01f)
    assertEquals(200f, JoystickMath.clampAnchor(touchCoord = 200f, minMargin = 64f, surfaceSize = 400f), 0.01f)
  }
}
