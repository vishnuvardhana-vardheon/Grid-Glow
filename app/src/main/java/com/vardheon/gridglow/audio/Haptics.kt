package com.vardheon.gridglow.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class Haptics(context: Context) {
    var enabled = true
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun go(effect: VibrationEffect) {
        if (!enabled) return
        runCatching { vibrator?.vibrate(effect) }
    }

    fun tick() = go(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK) else VibrationEffect.createOneShot(8, 60))
    fun place() = go(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK) else VibrationEffect.createOneShot(15, 120))
    fun clear(lines: Int) = go(VibrationEffect.createWaveform(
        LongArray(lines.coerceIn(1, 5) * 2) { if (it % 2 == 0) 0L else 28L }.also { it[0] = 0 },
        IntArray(lines.coerceIn(1, 5) * 2) { if (it % 2 == 0) 0 else (140 + it * 20).coerceAtMost(255) }, -1))
    fun heavy() = go(VibrationEffect.createWaveform(longArrayOf(0, 60, 40, 120), intArrayOf(0, 255, 0, 180), -1))
    fun error() = go(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK) else VibrationEffect.createOneShot(30, 90))
}
