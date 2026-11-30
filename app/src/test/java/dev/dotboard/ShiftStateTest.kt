package dev.dotboard

import dev.dotboard.keyboard.ShiftState
import dev.dotboard.keyboard.ShiftState.Mode
import org.junit.Assert.assertEquals
import org.junit.Test

class ShiftStateTest {
    @Test fun singleTapIsOneShot() {
        val s = ShiftState()
        s.onShiftTap(1000)
        assertEquals(Mode.MANUAL, s.mode)
        s.onCharacterTyped()
        assertEquals(Mode.OFF, s.mode)
    }

    @Test fun doubleTapLocksAndSurvivesTyping() {
        val s = ShiftState()
        s.onShiftTap(1000)
        s.onShiftTap(1200)
        assertEquals(Mode.LOCKED, s.mode)
        s.onCharacterTyped()
        assertEquals(Mode.LOCKED, s.mode)
        s.onShiftTap(5000)
        assertEquals(Mode.OFF, s.mode)
    }

    @Test fun slowSecondTapTurnsOff() {
        val s = ShiftState()
        s.onShiftTap(1000)
        s.onShiftTap(2000)
        assertEquals(Mode.OFF, s.mode)
    }

    @Test fun unlockingIsNotHalfADoubleTap() {
        val s = ShiftState()
        s.lock()
        s.onShiftTap(1000)
        assertEquals(Mode.OFF, s.mode)
        s.onShiftTap(1100)
        assertEquals(Mode.MANUAL, s.mode)
    }

    @Test fun autoCapsDoesNotOverrideUser() {
        val s = ShiftState()
        s.applyAutoCaps(true)
        assertEquals(Mode.AUTO, s.mode)
        s.applyAutoCaps(false)
        assertEquals(Mode.OFF, s.mode)
        s.lock()
        s.applyAutoCaps(false)
        assertEquals(Mode.LOCKED, s.mode)
    }

    @Test fun doubleTapFromAutoLocks() {
        val s = ShiftState()
        s.applyAutoCaps(true)
        s.onShiftTap(1000) // auto -> off
        assertEquals(Mode.OFF, s.mode)
        s.onShiftTap(1150) // quick second tap -> lock
        assertEquals(Mode.LOCKED, s.mode)
    }
}
