package com.archwave.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.pow

object AudioLevelState {
    const val BAND_COUNT = 48

    private val _spectrum = MutableStateFlow(FloatArray(BAND_COUNT))
    val spectrum = _spectrum.asStateFlow()

    private val _bass = MutableStateFlow(0f)
    val bass = _bass.asStateFlow()

    private val _mid = MutableStateFlow(0f)
    val mid = _mid.asStateFlow()

    private val _treble = MutableStateFlow(0f)
    val treble = _treble.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level = _level.asStateFlow()

    private val smoothed = FloatArray(BAND_COUNT)

    private const val NOISE_GATE = 0.012f
    private const val INPUT_GAIN = 1.18f
    private const val CURVE = 0.82f
    private const val ATTACK = 0.72f
    private const val RELEASE = 0.19f

    @Synchronized
    fun update(rawSpectrum: FloatArray) {
        if (rawSpectrum.size != BAND_COUNT) return

        for (i in 0 until BAND_COUNT) {
            val input = rawSpectrum[i].coerceIn(0f, 1f)

            val target = if (input < NOISE_GATE) {
                0f
            } else {
                (((input - NOISE_GATE) / (1f - NOISE_GATE)) *
                    INPUT_GAIN).coerceIn(0f, 1f).pow(CURVE)
            }

            val factor = if (target > smoothed[i]) ATTACK else RELEASE

            smoothed[i] += (target - smoothed[i]) * factor

            if (smoothed[i] < 0.002f) {
                smoothed[i] = 0f
            }
        }

        val snapshot = smoothed.copyOf()
        _spectrum.value = snapshot

        _bass.value = average(snapshot, 0, 14)
        _mid.value = average(snapshot, 14, 35)
        _treble.value = average(snapshot, 35, BAND_COUNT)
        _level.value = snapshot.average().toFloat().coerceIn(0f, 1f)
    }

    private fun average(values: FloatArray, from: Int, until: Int): Float {
        var sum = 0f
        for (i in from until until) sum += values[i]
        return (sum / (until - from)).coerceIn(0f, 1f)
    }

    @Synchronized
    fun reset() {
        smoothed.fill(0f)
        _spectrum.value = FloatArray(BAND_COUNT)
        _bass.value = 0f
        _mid.value = 0f
        _treble.value = 0f
        _level.value = 0f
    }
}
