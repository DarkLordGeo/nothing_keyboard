package dev.dotboard.keyboard

/**
 * Shift / caps-lock state machine.
 *  - tap Shift: off → one-shot shift; shifted → off; locked → off
 *  - double-tap Shift (second tap within [DOUBLE_TAP_MS]) or long-press: caps lock
 *  - typing a character consumes a one-shot or automatic shift
 */
class ShiftState {
    enum class Mode { OFF, AUTO, MANUAL, LOCKED }

    var mode: Mode = Mode.OFF
        private set
    private var lastTapTime = Long.MIN_VALUE / 2

    val isShifted: Boolean get() = mode != Mode.OFF
    val isLocked: Boolean get() = mode == Mode.LOCKED

    fun onShiftTap(now: Long) {
        val isDoubleTap = now - lastTapTime <= DOUBLE_TAP_MS
        lastTapTime = now
        mode = when {
            mode == Mode.LOCKED -> {
                // Leaving caps lock must not count as the first half of a new double tap.
                lastTapTime = Long.MIN_VALUE / 2
                Mode.OFF
            }
            isDoubleTap -> Mode.LOCKED
            mode == Mode.OFF -> Mode.MANUAL
            else -> Mode.OFF // MANUAL or AUTO
        }
    }

    fun lock() {
        mode = Mode.LOCKED
    }

    /** Called after a character is committed. */
    fun onCharacterTyped() {
        if (mode == Mode.MANUAL || mode == Mode.AUTO) mode = Mode.OFF
    }

    /** Applies the editor's caps-mode suggestion without overriding a user choice. */
    fun applyAutoCaps(shouldCap: Boolean) {
        mode = when (mode) {
            Mode.LOCKED, Mode.MANUAL -> mode
            else -> if (shouldCap) Mode.AUTO else Mode.OFF
        }
    }

    fun reset() {
        mode = Mode.OFF
        lastTapTime = Long.MIN_VALUE / 2
    }

    companion object {
        const val DOUBLE_TAP_MS = 350L
    }
}
