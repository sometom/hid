package com.example

import com.example.hid.DeviceType
import com.example.hid.HidDescriptors
import com.example.hid.HidKeyStroke
import com.example.hid.HidKeymap
import com.example.hid.PairedHostDevice
import com.example.hid.sortPairedDevices
import com.example.ui.ZoneCell
import com.example.ui.ZonePadMath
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
  fun `zone pad maps all 9 zones and clamps out of bounds coordinates`() {
    assertEquals(ZoneCell(0, 0), ZonePadMath.cellAt(10f, 10f, 300f, 300f))
    assertEquals(ZoneCell(1, 0), ZonePadMath.cellAt(150f, 10f, 300f, 300f))
    assertEquals(ZoneCell(2, 0), ZonePadMath.cellAt(290f, 10f, 300f, 300f))
    assertEquals(ZoneCell(0, 1), ZonePadMath.cellAt(10f, 150f, 300f, 300f))
    assertEquals(ZoneCell(1, 1), ZonePadMath.cellAt(150f, 150f, 300f, 300f))
    assertEquals(ZoneCell(2, 1), ZonePadMath.cellAt(290f, 150f, 300f, 300f))
    assertEquals(ZoneCell(0, 2), ZonePadMath.cellAt(10f, 290f, 300f, 300f))
    assertEquals(ZoneCell(1, 2), ZonePadMath.cellAt(150f, 290f, 300f, 300f))
    assertEquals(ZoneCell(2, 2), ZonePadMath.cellAt(290f, 290f, 300f, 300f))

    assertEquals(ZoneCell(0, 0), ZonePadMath.cellAt(-50f, -20f, 300f, 300f))
    assertEquals(ZoneCell(2, 2), ZonePadMath.cellAt(500f, 400f, 300f, 300f))
    assertEquals(ZoneCell(1, 1), ZonePadMath.cellAt(50f, 50f, 0f, 0f))
  }

  @Test
  fun `zone pad center returns zero velocity and diagonals match cardinal speed`() {
    val center = ZonePadMath.compute(150f, 150f, 300f, 300f, holdDurationSec = 1.0f)
    assertTrue(center.cell.isCenter)
    assertEquals(0f, center.velocityX, 0.0001f)
    assertEquals(0f, center.velocityY, 0.0001f)
    assertEquals(0f, center.speedCountsPerSec, 0.0001f)

    val east = ZonePadMath.compute(250f, 150f, 300f, 300f, holdDurationSec = 0.5f)
    val northEast = ZonePadMath.compute(250f, 50f, 300f, 300f, holdDurationSec = 0.5f)
    assertEquals(east.speedCountsPerSec, hypot(northEast.velocityX, northEast.velocityY), 0.01f)
    assertTrue(northEast.velocityX > 0f && northEast.velocityY < 0f)
  }

  @Test
  fun `zone pad accelerates smoothly from start speed to capped max speed`() {
    val start = ZonePadMath.speedForHoldDuration(0f)
    val early = ZonePadMath.speedForHoldDuration(0.3f)
    val mid = ZonePadMath.speedForHoldDuration(0.6f)
    val capped = ZonePadMath.speedForHoldDuration(1.1f)
    val longHold = ZonePadMath.speedForHoldDuration(5.0f)

    assertEquals(ZonePadMath.INITIAL_SPEED_COUNTS_PER_SEC, start, 0.01f)
    assertTrue(early > start)
    assertTrue(mid > early)
    assertTrue(capped > mid)
    assertEquals(ZonePadMath.MAX_SPEED_COUNTS_PER_SEC, capped, 0.01f)
    assertEquals(ZonePadMath.MAX_SPEED_COUNTS_PER_SEC, longHold, 0.01f)
  }
}
