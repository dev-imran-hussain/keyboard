package com.fastkeyboard.core.state

import com.fastkeyboard.core.model.EditorActionType
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.core.model.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardStateMachineTest {

    @Test
    fun `single shift tap shifts once and resets after letter commit`() {
        val machine = KeyboardStateMachine()
        assertEquals(ShiftState.LOWERCASE, machine.state.value.shiftState)

        machine.onShiftTap(nowMs = 1000L)
        assertEquals(ShiftState.SHIFTED_ONCE, machine.state.value.shiftState)
        assertTrue(machine.state.value.isUppercaseActive)

        machine.onCharacterCommitted(isLetter = true)
        assertEquals(ShiftState.LOWERCASE, machine.state.value.shiftState)
        assertFalse(machine.state.value.isUppercaseActive)
    }

    @Test
    fun `double shift tap locks caps and persists across letter commits`() {
        val machine = KeyboardStateMachine()

        machine.onShiftTap(nowMs = 1000L)
        machine.onShiftTap(nowMs = 1200L, doubleTapWindowMs = 350L)
        assertEquals(ShiftState.CAPS_LOCK, machine.state.value.shiftState)

        machine.onCharacterCommitted(isLetter = true)
        assertEquals(ShiftState.CAPS_LOCK, machine.state.value.shiftState)

        machine.onShiftTap(nowMs = 2000L)
        assertEquals(ShiftState.LOWERCASE, machine.state.value.shiftState)
    }

    @Test
    fun `non-letter commit preserves single shift state`() {
        val machine = KeyboardStateMachine()
        machine.onShiftTap(nowMs = 1000L)
        machine.onCharacterCommitted(isLetter = false)
        assertEquals(ShiftState.SHIFTED_ONCE, machine.state.value.shiftState)
    }

    @Test
    fun `long press shift toggles caps lock`() {
        val machine = KeyboardStateMachine()
        machine.onShiftLongPress()
        assertEquals(ShiftState.CAPS_LOCK, machine.state.value.shiftState)
        machine.onShiftLongPress()
        assertEquals(ShiftState.LOWERCASE, machine.state.value.shiftState)
    }

    @Test
    fun `toggle symbols switches cleanly between alpha and symbols`() {
        val machine = KeyboardStateMachine()
        assertEquals(KeyboardMode.ALPHA, machine.state.value.keyboardMode)

        machine.toggleSymbolsMode()
        assertEquals(KeyboardMode.SYMBOLS_PAGE_1, machine.state.value.keyboardMode)

        machine.toggleSymbolsAltPage()
        assertEquals(KeyboardMode.SYMBOLS_PAGE_2, machine.state.value.keyboardMode)

        machine.toggleSymbolsMode()
        assertEquals(KeyboardMode.ALPHA, machine.state.value.keyboardMode)
    }

    @Test
    fun `session start sets password incognito and editor action`() {
        val machine = KeyboardStateMachine()
        val initialRev = machine.currentRevision

        machine.onStartSession(
            editorAction = EditorActionType.SEARCH,
            isPasswordField = true,
            isIncognito = true
        )

        val state = machine.state.value
        assertEquals(EditorActionType.SEARCH, state.editorAction)
        assertTrue(state.isPasswordField)
        assertTrue(state.isIncognito)
        assertTrue(state.isInputViewVisible)
        assertTrue(machine.currentRevision > initialRev)
    }

    @Test
    fun `advanced mode transitions update form factor, gaming mode, and reset cursor gesture on finish`() {
        val machine = KeyboardStateMachine()
        machine.setFormFactor(LayoutFormFactor.ONE_HANDED_RIGHT)
        machine.setGamingMode(true)
        machine.setCursorGestureActive(true)

        assertEquals(LayoutFormFactor.ONE_HANDED_RIGHT, machine.state.value.formFactor)
        assertTrue(machine.state.value.isGamingMode)
        assertTrue(machine.state.value.isCursorGestureActive)

        machine.onFinishSession()
        assertFalse(machine.state.value.isCursorGestureActive)
        assertEquals(LayoutFormFactor.ONE_HANDED_RIGHT, machine.state.value.formFactor)
        assertTrue(machine.state.value.isGamingMode)
    }
}
