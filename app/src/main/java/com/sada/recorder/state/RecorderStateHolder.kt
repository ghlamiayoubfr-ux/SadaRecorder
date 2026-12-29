package com.sada.recorder.state

import com.sada.recorder.data.LiveRecorderState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object RecorderStateHolder {
    private val _state = MutableStateFlow(LiveRecorderState())
    val state: StateFlow<LiveRecorderState> = _state.asStateFlow()

    fun update(transform: (LiveRecorderState) -> LiveRecorderState) {
        _state.update(transform)
    }

    fun clearBanner() {
        _state.update { it.copy(lastMessage = null, lastError = null) }
    }
}
