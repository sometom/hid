package com.example.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build

/**
 * Resolves native Android 12+ Material You dynamic system colors (light and dark)
 * with a clean teal/slate fallback on Android 7-11 — zero external theme libraries.
 */
data class ThemeColors(
  val isDark: Boolean,
  val background: Int,
  val surfaceContainerLow: Int,
  val surfaceContainerHigh: Int,
  val primary: Int,
  val onPrimary: Int,
  val primaryContainer: Int,
  val onPrimaryContainer: Int,
  val secondaryContainer: Int,
  val onSecondaryContainer: Int,
  val onSurface: Int,
  val onSurfaceVariant: Int,
  val outlineVariant: Int,
  val errorContainer: Int,
  val onErrorContainer: Int,
  val statusConnected: Int,
  val zoneColors: List<Int>,
) {
  companion object {
    fun resolve(context: Context): ThemeColors {
      val nightMode =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
      val isDark = nightMode == Configuration.UI_MODE_NIGHT_YES

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (isDark) {
          ThemeColors(
            isDark = true,
            background = context.getColor(android.R.color.system_neutral1_900),
            surfaceContainerLow = context.getColor(android.R.color.system_neutral1_800),
            surfaceContainerHigh = context.getColor(android.R.color.system_neutral2_800),
            primary = context.getColor(android.R.color.system_accent1_200),
            onPrimary = context.getColor(android.R.color.system_accent1_800),
            primaryContainer = context.getColor(android.R.color.system_accent1_700),
            onPrimaryContainer = context.getColor(android.R.color.system_accent1_100),
            secondaryContainer = context.getColor(android.R.color.system_accent2_700),
            onSecondaryContainer = context.getColor(android.R.color.system_accent2_100),
            onSurface = context.getColor(android.R.color.system_neutral1_50),
            onSurfaceVariant = context.getColor(android.R.color.system_neutral2_200),
            outlineVariant = context.getColor(android.R.color.system_neutral2_600),
            errorContainer = 0xFF93000A.toInt(),
            onErrorContainer = 0xFFFFDAD6.toInt(),
            statusConnected = 0xFF4ADE80.toInt(),
            zoneColors = DARK_ZONE_COLORS,
          )
        } else {
          ThemeColors(
            isDark = false,
            background = context.getColor(android.R.color.system_neutral1_50),
            surfaceContainerLow = context.getColor(android.R.color.system_neutral1_100),
            surfaceContainerHigh = context.getColor(android.R.color.system_neutral2_100),
            primary = context.getColor(android.R.color.system_accent1_600),
            onPrimary = Color.WHITE,
            primaryContainer = context.getColor(android.R.color.system_accent1_100),
            onPrimaryContainer = context.getColor(android.R.color.system_accent1_900),
            secondaryContainer = context.getColor(android.R.color.system_accent2_100),
            onSecondaryContainer = context.getColor(android.R.color.system_accent2_900),
            onSurface = context.getColor(android.R.color.system_neutral1_900),
            onSurfaceVariant = context.getColor(android.R.color.system_neutral2_700),
            outlineVariant = context.getColor(android.R.color.system_neutral2_300),
            errorContainer = 0xFFFFDAD6.toInt(),
            onErrorContainer = 0xFF410002.toInt(),
            statusConnected = 0xFF16A34A.toInt(),
            zoneColors = LIGHT_ZONE_COLORS,
          )
        }
      }

      return if (isDark) {
        ThemeColors(
          isDark = true,
          background = 0xFF0E1417.toInt(),
          surfaceContainerLow = 0xFF161D21.toInt(),
          surfaceContainerHigh = 0xFF212A2F.toInt(),
          primary = 0xFF5AD5F4.toInt(),
          onPrimary = 0xFF003642.toInt(),
          primaryContainer = 0xFF004E5F.toInt(),
          onPrimaryContainer = 0xFFB5EBFF.toInt(),
          secondaryContainer = 0xFF283A42.toInt(),
          onSecondaryContainer = 0xFFCFE6F0.toInt(),
          onSurface = 0xFFE6EDF0.toInt(),
          onSurfaceVariant = 0xFFAAB8BF.toInt(),
          outlineVariant = 0xFF3F484C.toInt(),
          errorContainer = 0xFF93000A.toInt(),
          onErrorContainer = 0xFFFFDAD6.toInt(),
          statusConnected = 0xFF4ADE80.toInt(),
          zoneColors = DARK_ZONE_COLORS,
        )
      } else {
        ThemeColors(
          isDark = false,
          background = 0xFFF6FAFC.toInt(),
          surfaceContainerLow = 0xFFECF2F5.toInt(),
          surfaceContainerHigh = 0xFFE1E9ED.toInt(),
          primary = 0xFF00677D.toInt(),
          onPrimary = Color.WHITE,
          primaryContainer = 0xFFB5EBFF.toInt(),
          onPrimaryContainer = 0xFF001F28.toInt(),
          secondaryContainer = 0xFFD0E6F0.toInt(),
          onSecondaryContainer = 0xFF0A2029.toInt(),
          onSurface = 0xFF171C1E.toInt(),
          onSurfaceVariant = 0xFF4C626B.toInt(),
          outlineVariant = 0xFFBFC8CC.toInt(),
          errorContainer = 0xFFFFDAD6.toInt(),
          onErrorContainer = 0xFF410002.toInt(),
          statusConnected = 0xFF16A34A.toInt(),
          zoneColors = LIGHT_ZONE_COLORS,
        )
      }
    }

    // Row-major 3x3 soft muted distinct tints (NW, N, NE, W, CENTER, E, SW, S, SE)
    private val LIGHT_ZONE_COLORS =
      listOf(
        0xFFF6E2D5.toInt(), // NW: Muted Apricot
        0xFFF5D8DC.toInt(), // N:  Soft Coral
        0xFFE8DCF3.toInt(), // NE: Dusty Lavender
        0xFFF5EED2.toInt(), // W:  Soft Amber
        0xFFE3E8EC.toInt(), // C:  Calm Neutral Slate
        0xFFDCE1F5.toInt(), // E:  Muted Periwinkle
        0xFFDCEFE2.toInt(), // SW: Soft Sage
        0xFFD4ECEC.toInt(), // S:  Calm Teal
        0xFFD6E6F4.toInt(), // SE: Dusty Sky
      )

    private val DARK_ZONE_COLORS =
      listOf(
        0xFF3A2D26.toInt(), // NW: Muted Apricot
        0xFF3C292F.toInt(), // N:  Soft Coral
        0xFF312A3E.toInt(), // NE: Dusty Lavender
        0xFF383424.toInt(), // W:  Soft Amber
        0xFF232B30.toInt(), // C:  Calm Neutral Slate
        0xFF272E42.toInt(), // E:  Muted Periwinkle
        0xFF24352B.toInt(), // SW: Soft Sage
        0xFF213436.toInt(), // S:  Calm Teal
        0xFF243140.toInt(), // SE: Dusty Sky
      )
  }
}

fun dp(context: Context, value: Float): Int =
  (value * context.resources.displayMetrics.density + 0.5f).toInt()

fun dpF(context: Context, value: Float): Float =
  value * context.resources.displayMetrics.density

fun roundedShape(
  context: Context,
  fillColor: Int,
  radiusDp: Float,
  strokeDp: Float = 0f,
  strokeColor: Int = 0,
): GradientDrawable =
  GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dpF(context, radiusDp)
    setColor(fillColor)
    if (strokeDp > 0f) {
      setStroke(dp(context, strokeDp), strokeColor)
    }
  }

fun rippleRounded(
  context: Context,
  fillColor: Int,
  rippleColor: Int,
  radiusDp: Float,
): RippleDrawable =
  RippleDrawable(
    ColorStateList.valueOf(rippleColor),
    roundedShape(context, fillColor, radiusDp),
    null,
  )

fun withAlpha(color: Int, alphaFraction: Float): Int {
  val a = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
  return (color and 0x00FFFFFF) or (a shl 24)
}
