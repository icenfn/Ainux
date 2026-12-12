package com.ainux.linux

/**
 * Progress of a running installation. [percent] is -1 when the current stage cannot be measured
 * (for example while a tar stream is being unpacked), which the UI renders as an indeterminate bar.
 */
data class InstallProgress(
    val stage: String,
    val percent: Int = -1,
    val indeterminate: Boolean = true,
    val log: String = ""
) {
    val fraction: Float get() = if (percent < 0) 0f else (percent.coerceIn(0, 100)) / 100f
}

sealed class InstallState {
    data object Idle : InstallState()
    data class Running(val progress: InstallProgress) : InstallState()
    data class Failed(val message: String) : InstallState()
}
