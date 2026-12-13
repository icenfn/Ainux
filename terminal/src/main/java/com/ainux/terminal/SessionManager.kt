package com.ainux.terminal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ainux only allows a single Linux instance to run at a time. */
object SessionManager {

    private val _session = MutableStateFlow<TerminalSession?>(null)
    val session: StateFlow<TerminalSession?> = _session.asStateFlow()

    fun set(session: TerminalSession?) {
        _session.value = session
    }

    fun current(): TerminalSession? = _session.value
}
