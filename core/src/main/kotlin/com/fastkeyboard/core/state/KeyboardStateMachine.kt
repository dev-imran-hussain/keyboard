package com.fastkeyboard.core.state

import com.fastkeyboard.core.model.EditorActionType
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.KeyboardState
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.core.model.PanelMode
import com.fastkeyboard.core.model.ShiftState
import com.fastkeyboard.core.model.StylishFontStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Deterministic Fast-Path state machine for keyboard UI and input mode transitions.
 */
class KeyboardStateMachine(
    initialState: KeyboardState = KeyboardState()
) {
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<KeyboardState> = _state.asStateFlow()

    private val _composingRevision = AtomicLong(0L)
    val currentRevision: Long get() = _composingRevision.get()

    private var lastShiftTapTimeMs: Long = 0L

    fun onStartSession(
        editorAction: EditorActionType,
        isPasswordField: Boolean,
        isIncognito: Boolean,
        supportsGifContent: Boolean = false
    ) {
        _composingRevision.incrementAndGet()
        _state.update {
            it.copy(
                editorAction = editorAction,
                isPasswordField = isPasswordField,
                isIncognito = isIncognito,
                supportsGifContent = supportsGifContent,
                keyboardMode = KeyboardMode.ALPHA,
                panelMode = PanelMode.NONE,
                shiftState = ShiftState.LOWERCASE,
                isInputViewVisible = true,
                isCursorGestureActive = false,
                composingWord = ""
            )
        }
    }

    fun onFinishSession() {
        _composingRevision.incrementAndGet()
        _state.update {
            it.copy(
                isInputViewVisible = false,
                panelMode = PanelMode.NONE,
                isCursorGestureActive = false,
                composingWord = "",
                shiftState = if (it.shiftState == ShiftState.CAPS_LOCK) ShiftState.CAPS_LOCK else ShiftState.LOWERCASE
            )
        }
    }

    fun onShiftTap(nowMs: Long, doubleTapWindowMs: Long = 350L) {
        _state.update { current ->
            val nextShift = when (current.shiftState) {
                ShiftState.LOWERCASE -> ShiftState.SHIFTED_ONCE
                ShiftState.SHIFTED_ONCE -> {
                    if (nowMs - lastShiftTapTimeMs <= doubleTapWindowMs) {
                        ShiftState.CAPS_LOCK
                    } else {
                        ShiftState.LOWERCASE
                    }
                }
                ShiftState.CAPS_LOCK -> ShiftState.LOWERCASE
            }
            lastShiftTapTimeMs = nowMs
            current.copy(shiftState = nextShift)
        }
    }

    fun onShiftLongPress() {
        _state.update { current ->
            val nextShift = if (current.shiftState == ShiftState.CAPS_LOCK) {
                ShiftState.LOWERCASE
            } else {
                ShiftState.CAPS_LOCK
            }
            current.copy(shiftState = nextShift)
        }
    }

    fun onCharacterCommitted(isLetter: Boolean) {
        _composingRevision.incrementAndGet()
        if (!isLetter) return
        _state.update { current ->
            if (current.shiftState == ShiftState.SHIFTED_ONCE) {
                current.copy(shiftState = ShiftState.LOWERCASE)
            } else {
                current
            }
        }
    }

    fun onBackspace() {
        _composingRevision.incrementAndGet()
    }

    fun updateComposingWord(word: String) {
        _composingRevision.incrementAndGet()
        _state.update { it.copy(composingWord = word) }
    }

    fun setKeyboardMode(mode: KeyboardMode) {
        _state.update { it.copy(keyboardMode = mode, panelMode = PanelMode.NONE) }
    }

    fun setPanelMode(panel: PanelMode) {
        _state.update { it.copy(panelMode = panel) }
    }

    fun toggleNumberPad() {
        _state.update { current ->
            val next = if (current.keyboardMode == KeyboardMode.NUMBER_PAD) {
                KeyboardMode.ALPHA
            } else {
                KeyboardMode.NUMBER_PAD
            }
            current.copy(keyboardMode = next, panelMode = PanelMode.NONE)
        }
    }

    fun toggleSymbolsMode() {
        _state.update { current ->
            val nextMode = when (current.keyboardMode) {
                KeyboardMode.ALPHA -> KeyboardMode.SYMBOLS_PAGE_1
                KeyboardMode.SYMBOLS_PAGE_1,
                KeyboardMode.SYMBOLS_PAGE_2,
                KeyboardMode.NUMBER_PAD -> KeyboardMode.ALPHA
            }
            current.copy(keyboardMode = nextMode)
        }
    }

    fun toggleSymbolsAltPage() {
        _state.update { current ->
            val nextMode = when (current.keyboardMode) {
                KeyboardMode.SYMBOLS_PAGE_1 -> KeyboardMode.SYMBOLS_PAGE_2
                KeyboardMode.SYMBOLS_PAGE_2 -> KeyboardMode.SYMBOLS_PAGE_1
                else -> KeyboardMode.SYMBOLS_PAGE_1
            }
            current.copy(keyboardMode = nextMode)
        }
    }

    fun setLanguage(language: LanguageId) {
        _composingRevision.incrementAndGet()
        _state.update {
            it.copy(
                activeLanguage = language,
                keyboardMode = KeyboardMode.ALPHA,
                shiftState = ShiftState.LOWERCASE,
                composingWord = ""
            )
        }
    }

    fun setIncognito(enabled: Boolean) {
        _state.update { it.copy(isIncognito = enabled) }
    }

    fun setFormFactor(formFactor: LayoutFormFactor) {
        _state.update { it.copy(formFactor = formFactor) }
    }

    fun setGamingMode(enabled: Boolean) {
        _state.update { it.copy(isGamingMode = enabled) }
    }

    fun setCursorGestureActive(active: Boolean) {
        _state.update { it.copy(isCursorGestureActive = active) }
    }

    fun setStylishFont(style: StylishFontStyle) {
        _state.update { it.copy(activeFontStyle = style) }
    }
}
