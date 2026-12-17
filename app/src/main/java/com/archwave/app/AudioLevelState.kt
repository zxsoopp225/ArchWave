
package com.archwave.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object AudioLevelState {

    private val _level = MutableStateFlow(0f)
    val level = _level.asStateFlow()

    private val _bass = MutableStateFlow(0f)
    val bass = _bass.asStateFlow()

    private val _mid = MutableStateFlow(0f)
    val mid = _mid.asStateFlow()

    private val _treble = MutableStateFlow(0f)
    val treble = _treble.asStateFlow()

    fun update(
        bassValue: Float,
        midValue: Float,
        trebleValue: Float
    ) {
        _bass.value = bassValue.coerceIn(0f, 1f)
        _mid.value = midValue.coerceIn(0f, 1f)
        _treble.value = trebleValue.coerceIn(0f, 1f)

        _level.value = (
                bassValue + midValue + trebleValue
                ).div(3f).coerceIn(0f, 1f)
    }

    fun reset() {
        update(0f, 0f, 0f)
    }
}
