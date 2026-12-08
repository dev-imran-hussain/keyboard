package com.fastkeyboard.ime.layout

import android.graphics.RectF
import com.fastkeyboard.core.model.EditorActionType
import com.fastkeyboard.core.model.KeyCode
import com.fastkeyboard.core.model.KeySpec
import com.fastkeyboard.core.model.KeyType
import com.fastkeyboard.core.model.KeyboardMode
import com.fastkeyboard.core.model.LanguageId
import com.fastkeyboard.core.model.LayoutFormFactor
import com.fastkeyboard.ime.input.AndroidInputController

data class PositionedKey(
    val spec: KeySpec,
    val rect: RectF,
    val rowIndex: Int
)

internal data class KeyBox(
    val spec: KeySpec,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val rowIndex: Int
)

/**
 * Computes deterministic key rectangles for English/Hinglish QWERTY,
 * Hindi Devanagari, and two full symbol pages.
 */
class KeyboardLayoutManager {

    fun buildRows(
        mode: KeyboardMode,
        editorAction: EditorActionType,
        showNumberRow: Boolean = true,
        activeLanguage: LanguageId = LanguageId.ENGLISH,
        formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED
    ): List<List<KeySpec>> {
        val baseRows = when (mode) {
            KeyboardMode.ALPHA -> when (activeLanguage) {
                LanguageId.HINDI -> buildHindiRows(editorAction, showNumberRow)
                LanguageId.ENGLISH,
                LanguageId.HINGLISH -> buildQwertyRows(editorAction, showNumberRow, activeLanguage)
            }
            KeyboardMode.SYMBOLS_PAGE_1 -> buildSymbolsPage1Rows(editorAction, activeLanguage)
            KeyboardMode.SYMBOLS_PAGE_2 -> buildSymbolsPage2Rows(editorAction, activeLanguage)
            KeyboardMode.NUMBER_PAD -> buildNumberPadRows(editorAction)
        }
        if (formFactor != LayoutFormFactor.SPLIT || mode == KeyboardMode.NUMBER_PAD) {
            return baseRows
        }
        // In Split mode, divide the bottom Spacebar into independent left/right thumb Space keys
        return baseRows.mapIndexed { idx, row ->
            if (idx == baseRows.lastIndex) {
                row.flatMap { spec ->
                    if (spec.type == KeyType.SPACE) {
                        val halfWeight = (spec.weight / 2f).coerceAtLeast(1.5f)
                        listOf(
                            spec.copy(id = "space_left", weight = halfWeight),
                            spec.copy(id = "space_right", weight = halfWeight)
                        )
                    } else {
                        listOf(spec)
                    }
                }
            } else {
                row
            }
        }
    }

    fun layoutKeys(
        viewWidthPx: Int,
        viewHeightPx: Int,
        horizontalGapPx: Float,
        verticalGapPx: Float,
        outerPaddingPx: Float,
        mode: KeyboardMode,
        editorAction: EditorActionType,
        showNumberRow: Boolean = true,
        activeLanguage: LanguageId = LanguageId.ENGLISH,
        formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
        splitGapPx: Float = 0f
    ): List<List<PositionedKey>> {
        return layoutKeyBoxes(
            viewWidthPx = viewWidthPx,
            viewHeightPx = viewHeightPx,
            horizontalGapPx = horizontalGapPx,
            verticalGapPx = verticalGapPx,
            outerPaddingPx = outerPaddingPx,
            mode = mode,
            editorAction = editorAction,
            showNumberRow = showNumberRow,
            activeLanguage = activeLanguage,
            formFactor = formFactor,
            splitGapPx = splitGapPx
        ).map { row ->
            row.map { box ->
                PositionedKey(
                    spec = box.spec,
                    rect = RectF(box.left, box.top, box.right, box.bottom),
                    rowIndex = box.rowIndex
                )
            }
        }
    }

    internal fun layoutKeyBoxes(
        viewWidthPx: Int,
        viewHeightPx: Int,
        horizontalGapPx: Float,
        verticalGapPx: Float,
        outerPaddingPx: Float,
        mode: KeyboardMode,
        editorAction: EditorActionType,
        showNumberRow: Boolean = true,
        activeLanguage: LanguageId = LanguageId.ENGLISH,
        formFactor: LayoutFormFactor = LayoutFormFactor.DOCKED,
        splitGapPx: Float = 0f
    ): List<List<KeyBox>> {
        if (viewWidthPx <= 0 || viewHeightPx <= 0) return emptyList()

        val rows = buildRows(mode, editorAction, showNumberRow, activeLanguage, formFactor)
        if (rows.isEmpty()) return emptyList()

        val usableHeight = (viewHeightPx - outerPaddingPx * 2f).coerceAtLeast(1f)
        val totalVGap = verticalGapPx * (rows.size - 1)
        val rowHeight = ((usableHeight - totalVGap) / rows.size).coerceAtLeast(1f)
        val usableWidth = (viewWidthPx - outerPaddingPx * 2f).coerceAtLeast(1f)

        val isSplit = formFactor == LayoutFormFactor.SPLIT && mode != KeyboardMode.NUMBER_PAD
        val isLatinAlpha = mode == KeyboardMode.ALPHA && activeLanguage != LanguageId.HINDI
        val alphaSecondRowIndex = if (showNumberRow) 2 else 1

        return rows.mapIndexed { rowIndex, rowKeys ->
            val top = outerPaddingPx + rowIndex * (rowHeight + verticalGapPx)
            val bottom = top + rowHeight

            if (isSplit && rowKeys.size >= 2) {
                val splitIdx = if (rowIndex == rows.lastIndex) {
                    val spaceRightIdx = rowKeys.indexOfFirst { it.id == "space_right" }
                    if (spaceRightIdx > 0) spaceRightIdx else rowKeys.size / 2
                } else {
                    (rowKeys.size + 1) / 2
                }
                val leftKeys = rowKeys.subList(0, splitIdx)
                val rightKeys = rowKeys.subList(splitIdx, rowKeys.size)
                val effectiveSplitGap = splitGapPx.coerceIn(0f, usableWidth * 0.35f)
                val sideUsableWidth = ((usableWidth - effectiveSplitGap) / 2f).coerceAtLeast(1f)

                val leftTotalWeight = leftKeys.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
                val rightTotalWeight = rightKeys.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
                val maxSideWeight = maxOf(leftTotalWeight, rightTotalWeight)
                val maxKeysPerSide = maxOf(leftKeys.size, rightKeys.size)
                val unitW = ((sideUsableWidth - horizontalGapPx * (maxKeysPerSide - 1).coerceAtLeast(0)) / maxSideWeight)
                    .coerceAtLeast(1f)

                val positioned = ArrayList<KeyBox>(rowKeys.size)
                var lx = outerPaddingPx
                for (spec in leftKeys) {
                    val kw = unitW * spec.weight
                    positioned.add(KeyBox(spec, lx, top, lx + kw, bottom, rowIndex))
                    lx += kw + horizontalGapPx
                }

                val rightStartX = viewWidthPx - outerPaddingPx -
                    (unitW * rightTotalWeight + horizontalGapPx * (rightKeys.size - 1).coerceAtLeast(0))
                var rx = rightStartX.coerceAtLeast(lx + effectiveSplitGap * 0.5f)
                for (spec in rightKeys) {
                    val kw = unitW * spec.weight
                    positioned.add(KeyBox(spec, rx, top, rx + kw, bottom, rowIndex))
                    rx += kw + horizontalGapPx
                }
                positioned
            } else {
                val totalWeight = rowKeys.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
                val rowTargetWeight = if (
                    isLatinAlpha &&
                    rowIndex == alphaSecondRowIndex &&
                    totalWeight < 10f
                ) {
                    10f
                } else {
                    totalWeight
                }

                val effectiveUnitWidth = (usableWidth - horizontalGapPx * (rowKeys.size - 1)) / rowTargetWeight
                val actualRowContentWidth =
                    effectiveUnitWidth * totalWeight + horizontalGapPx * (rowKeys.size - 1)
                var currentX = outerPaddingPx + ((usableWidth - actualRowContentWidth) / 2f).coerceAtLeast(0f)

                rowKeys.map { spec ->
                    val keyWidth = effectiveUnitWidth * spec.weight
                    val box = KeyBox(
                        spec = spec,
                        left = currentX,
                        top = top,
                        right = currentX + keyWidth,
                        bottom = bottom,
                        rowIndex = rowIndex
                    )
                    currentX += keyWidth + horizontalGapPx
                    box
                }
            }
        }
    }

    private fun buildQwertyRows(
        editorAction: EditorActionType,
        showNumberRow: Boolean,
        activeLanguage: LanguageId
    ): List<List<KeySpec>> {
        val numberRow = if (showNumberRow) {
            "1234567890".map { ch ->
                charKey(
                    ch = ch,
                    alternates = DIGIT_ALTERNATES[ch].orEmpty()
                )
            }
        } else {
            null
        }

        val topQwertyHints = "1234567890"
        val row1 = "qwertyuiop".mapIndexed { idx, ch ->
            val digitHint = if (!showNumberRow) topQwertyHints[idx].toString() else null
            val baseAlts = LETTER_ALTERNATES[ch].orEmpty()
            val mergedAlts = if (!showNumberRow && digitHint != null) {
                listOf(digitHint) + baseAlts
            } else {
                baseAlts
            }
            val shiftedAlts = mergedAlts.map { alt ->
                if (alt.length == 1 && alt[0].isLetter()) alt.uppercase() else alt
            }
            charKey(
                ch = ch,
                hintLabel = digitHint,
                alternates = mergedAlts,
                shiftedAlternates = shiftedAlts
            )
        }

        val row2 = "asdfghjkl".map { ch ->
            val alts = LETTER_ALTERNATES[ch].orEmpty()
            charKey(
                ch = ch,
                alternates = alts,
                shiftedAlternates = alts.map { if (it.length == 1 && it[0].isLetter()) it.uppercase() else it }
            )
        }

        val row3 = buildList {
            add(
                KeySpec(
                    id = "shift",
                    code = KeyCode.SHIFT,
                    primaryLabel = "⇧",
                    type = KeyType.SHIFT,
                    weight = 1.5f
                )
            )
            "zxcvbnm".forEach { ch ->
                val alts = LETTER_ALTERNATES[ch].orEmpty()
                add(
                    charKey(
                        ch = ch,
                        alternates = alts,
                        shiftedAlternates = alts.map { if (it.length == 1 && it[0].isLetter()) it.uppercase() else it }
                    )
                )
            }
            add(
                KeySpec(
                    id = "backspace",
                    code = KeyCode.BACKSPACE,
                    primaryLabel = "⌫",
                    type = KeyType.BACKSPACE,
                    weight = 1.5f
                )
            )
        }

        val row4 = buildBottomRow(
            modeKeyCode = KeyCode.MODE_SYMBOLS,
            modeKeyLabel = "?123",
            spaceLabel = if (activeLanguage == LanguageId.HINGLISH) "Hinglish" else "English",
            commaChar = ',',
            periodChar = '.',
            periodAlternates = listOf("?", "!", "…", "-", "/", "@"),
            editorAction = editorAction,
            activeLanguage = activeLanguage
        )

        return buildList {
            if (numberRow != null) add(numberRow)
            add(row1)
            add(row2)
            add(row3)
            add(row4)
        }
    }

    private fun buildHindiRows(
        editorAction: EditorActionType,
        showNumberRow: Boolean
    ): List<List<KeySpec>> {
        val numberRow = if (showNumberRow) {
            "1234567890".mapIndexed { idx, ch ->
                val devDigit = DEVANAGARI_DIGITS[idx]
                charKey(
                    ch = ch,
                    hintLabel = devDigit,
                    alternates = listOf(devDigit) + DIGIT_ALTERNATES[ch].orEmpty()
                )
            }
        } else {
            null
        }

        val row1Pairs = listOf(
            "ौ" to "औ",
            "ै" to "ऐ",
            "ा" to "आ",
            "ी" to "ई",
            "ू" to "ऊ",
            "ब" to "भ",
            "ह" to "ङ",
            "ग" to "घ",
            "द" to "ध",
            "ज" to "झ",
            "ड" to "ढ"
        )
        val row1 = row1Pairs.map { (primary, shifted) ->
            devanagariKey(
                primary = primary,
                shifted = shifted,
                alternates = HINDI_ALTERNATES[primary].orEmpty()
            )
        }

        val row2Pairs = listOf(
            "ो" to "ओ",
            "े" to "ए",
            "्" to "अ",
            "ि" to "इ",
            "ु" to "उ",
            "प" to "फ",
            "र" to "ऱ",
            "क" to "ख",
            "त" to "थ",
            "च" to "छ",
            "ट" to "ठ"
        )
        val row2 = row2Pairs.map { (primary, shifted) ->
            devanagariKey(
                primary = primary,
                shifted = shifted,
                alternates = HINDI_ALTERNATES[primary].orEmpty()
            )
        }

        val row3Pairs = listOf(
            "ं" to "ँ",
            "म" to "ण",
            "न" to "ऩ",
            "व" to "ळ",
            "ल" to "ष",
            "स" to "श",
            "य" to "ज्ञ",
            "श" to "क्ष",
            "ण" to "श्र"
        )
        val row3 = buildList {
            add(
                KeySpec(
                    id = "shift",
                    code = KeyCode.SHIFT,
                    primaryLabel = "⇧",
                    type = KeyType.SHIFT,
                    weight = 1.0f
                )
            )
            row3Pairs.forEach { (primary, shifted) ->
                add(
                    devanagariKey(
                        primary = primary,
                        shifted = shifted,
                        alternates = HINDI_ALTERNATES[primary].orEmpty()
                    )
                )
            }
            add(
                KeySpec(
                    id = "backspace",
                    code = KeyCode.BACKSPACE,
                    primaryLabel = "⌫",
                    type = KeyType.BACKSPACE,
                    weight = 1.0f
                )
            )
        }

        val row4 = buildBottomRow(
            modeKeyCode = KeyCode.MODE_SYMBOLS,
            modeKeyLabel = "?123",
            spaceLabel = "हिन्दी",
            commaChar = ',',
            periodChar = '।',
            periodAlternates = listOf(".", "?", "!", "॥", "ः"),
            editorAction = editorAction,
            activeLanguage = LanguageId.HINDI
        )

        return buildList {
            if (numberRow != null) add(numberRow)
            add(row1)
            add(row2)
            add(row3)
            add(row4)
        }
    }

    private fun buildSymbolsPage1Rows(
        editorAction: EditorActionType,
        activeLanguage: LanguageId
    ): List<List<KeySpec>> {
        val row1 = "1234567890".map { ch ->
            charKey(ch, alternates = DIGIT_ALTERNATES[ch].orEmpty())
        }
        val row2 = "@#₹_&-+()/".map { ch ->
            charKey(ch, alternates = SYMBOL_ALTERNATES[ch].orEmpty())
        }
        val row3 = buildList {
            add(
                KeySpec(
                    id = "sym_alt",
                    code = KeyCode.MODE_SYMBOLS_ALT,
                    primaryLabel = "=\\<",
                    type = KeyType.MODE_SWITCH,
                    weight = 1.5f
                )
            )
            "*\"':;!?".forEach { ch ->
                add(charKey(ch, alternates = SYMBOL_ALTERNATES[ch].orEmpty()))
            }
            add(
                KeySpec(
                    id = "backspace",
                    code = KeyCode.BACKSPACE,
                    primaryLabel = "⌫",
                    type = KeyType.BACKSPACE,
                    weight = 1.5f
                )
            )
        }
        val row4 = buildBottomRow(
            modeKeyCode = KeyCode.MODE_ALPHA,
            modeKeyLabel = "ABC",
            spaceLabel = "Space",
            commaChar = ',',
            periodChar = '.',
            periodAlternates = listOf("?", "!", "…"),
            editorAction = editorAction,
            activeLanguage = activeLanguage
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildSymbolsPage2Rows(
        editorAction: EditorActionType,
        activeLanguage: LanguageId
    ): List<List<KeySpec>> {
        val row1 = "~`|•√π÷×§∆".map { ch -> charKey(ch) }
        val row2 = "£¢€¥^°={}\\".map { ch -> charKey(ch) }
        val row3 = buildList {
            add(
                KeySpec(
                    id = "sym_primary",
                    code = KeyCode.MODE_SYMBOLS_ALT,
                    primaryLabel = "?123",
                    type = KeyType.MODE_SWITCH,
                    weight = 1.5f
                )
            )
            "%©®™✓[]".forEach { ch -> add(charKey(ch)) }
            add(
                KeySpec(
                    id = "backspace",
                    code = KeyCode.BACKSPACE,
                    primaryLabel = "⌫",
                    type = KeyType.BACKSPACE,
                    weight = 1.5f
                )
            )
        }
        val row4 = buildBottomRow(
            modeKeyCode = KeyCode.MODE_ALPHA,
            modeKeyLabel = "ABC",
            spaceLabel = "Space",
            commaChar = '<',
            periodChar = '>',
            periodAlternates = listOf("»", "≥"),
            editorAction = editorAction,
            activeLanguage = activeLanguage
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildNumberPadRows(editorAction: EditorActionType): List<List<KeySpec>> {
        fun numKey(ch: Char, weight: Float = 1.5f, alts: List<String> = emptyList()) =
            charKey(ch, alternates = alts).copy(weight = weight)

        val row1 = listOf(
            numKey('+', weight = 1.0f, alts = listOf("%", "=")),
            numKey('1', alts = DIGIT_ALTERNATES['1'].orEmpty()),
            numKey('2', alts = DIGIT_ALTERNATES['2'].orEmpty()),
            numKey('3', alts = DIGIT_ALTERNATES['3'].orEmpty()),
            KeySpec(
                id = "backspace",
                code = KeyCode.BACKSPACE,
                primaryLabel = "⌫",
                type = KeyType.BACKSPACE,
                weight = 1.5f
            )
        )
        val row2 = listOf(
            numKey('-', weight = 1.0f, alts = listOf("–", "—", "_")),
            numKey('4', alts = DIGIT_ALTERNATES['4'].orEmpty()),
            numKey('5', alts = DIGIT_ALTERNATES['5'].orEmpty()),
            numKey('6'),
            KeySpec(
                id = "space",
                code = KeyCode.SPACE,
                primaryLabel = "Space",
                type = KeyType.SPACE,
                weight = 1.5f,
                isFunctional = true
            )
        )
        val row3 = listOf(
            numKey('*', weight = 1.0f, alts = listOf("×", "₹", "$")),
            numKey('7', alts = DIGIT_ALTERNATES['7'].orEmpty()),
            numKey('8'),
            numKey('9'),
            numKey('/', weight = 1.5f, alts = listOf("÷", "%", "="))
        )
        val row4 = listOf(
            KeySpec(
                id = "mode_alpha",
                code = KeyCode.MODE_ALPHA,
                primaryLabel = "ABC",
                type = KeyType.MODE_SWITCH,
                weight = 1.0f
            ),
            numKey(',', weight = 1.0f),
            numKey('0', weight = 2.5f, alts = DIGIT_ALTERNATES['0'].orEmpty()),
            numKey('.', weight = 1.0f),
            KeySpec(
                id = "enter",
                code = KeyCode.ENTER,
                primaryLabel = AndroidInputController.editorActionLabel(editorAction),
                type = KeyType.ENTER,
                weight = 1.5f
            )
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildBottomRow(
        modeKeyCode: Int,
        modeKeyLabel: String,
        spaceLabel: String,
        commaChar: Char,
        periodChar: Char,
        periodAlternates: List<String>,
        editorAction: EditorActionType,
        activeLanguage: LanguageId
    ): List<KeySpec> {
        return listOf(
            KeySpec(
                id = "mode_switch",
                code = modeKeyCode,
                primaryLabel = modeKeyLabel,
                type = KeyType.MODE_SWITCH,
                weight = 1.3f
            ),
            KeySpec(
                id = "lang_switch",
                code = KeyCode.LANGUAGE_SWITCH,
                primaryLabel = activeLanguage.displayLabel,
                type = KeyType.LANGUAGE_SWITCH,
                weight = 1.0f
            ),
            charKey(commaChar, alternates = listOf(";", ":", "\"", "'")),
            KeySpec(
                id = "space",
                code = KeyCode.SPACE,
                primaryLabel = spaceLabel,
                type = KeyType.SPACE,
                weight = 4.2f,
                isFunctional = false
            ),
            charKey(periodChar, alternates = periodAlternates),
            KeySpec(
                id = "enter",
                code = KeyCode.ENTER,
                primaryLabel = AndroidInputController.editorActionLabel(editorAction),
                type = KeyType.ENTER,
                weight = 1.5f
            )
        )
    }

    private fun devanagariKey(
        primary: String,
        shifted: String,
        alternates: List<String> = emptyList()
    ): KeySpec {
        return KeySpec(
            id = "hi_${primary}_${shifted}",
            code = primary.codePointAt(0),
            primaryLabel = primary,
            shiftedLabel = shifted,
            hintLabel = shifted,
            type = KeyType.CHARACTER,
            weight = 1.0f,
            alternates = alternates,
            shiftedAlternates = alternates
        )
    }

    private fun charKey(
        ch: Char,
        hintLabel: String? = null,
        alternates: List<String> = emptyList(),
        shiftedAlternates: List<String> = alternates
    ): KeySpec {
        val lower = ch.toString()
        val upper = if (ch.isLetter()) ch.uppercaseChar().toString() else lower
        return KeySpec(
            id = "char_$lower",
            code = ch.code,
            primaryLabel = lower,
            shiftedLabel = upper,
            hintLabel = hintLabel,
            type = KeyType.CHARACTER,
            weight = 1.0f,
            alternates = alternates,
            shiftedAlternates = shiftedAlternates
        )
    }

    companion object {
        private val DEVANAGARI_DIGITS = listOf("१", "२", "३", "४", "५", "६", "७", "८", "९", "०")

        private val HINDI_ALTERNATES = mapOf(
            "ौ" to listOf("ऑ", "ॉ"),
            "ो" to listOf("ऑ", "ॉ"),
            "े" to listOf("ॅ", "ॲ"),
            "्" to listOf("ृ", "ऋ", "़"),
            "ि" to listOf("ृ", "ऋ"),
            "क" to listOf("क़", "क्ष"),
            "ग" to listOf("ग़"),
            "ज" to listOf("ज़", "ज्ञ"),
            "ड" to listOf("ड़", "ढ", "ढ़"),
            "प" to listOf("फ़"),
            "त" to listOf("त्र"),
            "ं" to listOf("ँ", "ः", "ॐ"),
            "न" to listOf("ञ", "ङ"),
            "श" to listOf("ष", "श्र"),
            "र" to listOf("ृ", "ऋ", "ऱ")
        )

        private val DIGIT_ALTERNATES = mapOf(
            '1' to listOf("¹", "½", "⅓", "¼", "⅛"),
            '2' to listOf("²", "⅔"),
            '3' to listOf("³", "¾", "⅜"),
            '4' to listOf("⁴"),
            '5' to listOf("⁵", "⅝"),
            '7' to listOf("⁷", "⅞"),
            '0' to listOf("⁰", "°", "∅")
        )

        private val LETTER_ALTERNATES = mapOf(
            'a' to listOf("@", "á", "à", "â", "ä", "ã", "å", "æ"),
            'c' to listOf("ç", "ć", "č"),
            'd' to listOf("đ", "ð"),
            'e' to listOf("é", "è", "ê", "ë", "ē"),
            'g' to listOf("ğ"),
            'i' to listOf("í", "ì", "î", "ï", "ī"),
            'l' to listOf("ł"),
            'n' to listOf("ñ", "ń"),
            'o' to listOf("ó", "ò", "ô", "ö", "õ", "ø", "ō"),
            'r' to listOf("₹"),
            's' to listOf("$", "ś", "š", "ß"),
            'u' to listOf("ú", "ù", "û", "ü", "ū"),
            'y' to listOf("ý", "ÿ"),
            'z' to listOf("ž", "ź", "ż")
        )

        private val SYMBOL_ALTERNATES = mapOf(
            '₹' to listOf("$", "€", "£", "¥", "¢"),
            '-' to listOf("–", "—", "_"),
            '+' to listOf("±"),
            '=' to listOf("≠", "≈", "≡"),
            '*' to listOf("★", "†", "‡"),
            '"' to listOf("“", "”", "„", "«", "»"),
            '\'' to listOf("‘", "’", "`"),
            '?' to listOf("¿"),
            '!' to listOf("¡"),
            '(' to listOf("[", "{", "<"),
            ')' to listOf("]", "}", ">")
        )
    }
}
