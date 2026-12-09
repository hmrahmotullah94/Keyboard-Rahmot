package com.example.bijoykeyboard

import android.graphics.Color
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

class BijoyKeyboardService : InputMethodService() {

    private var isBijoyMode = true
    private var isShiftOn = false

    // JS লজিকের মতো g-প্রেস ও pendingKar স্টেট
    private var gPressed = false
    private var pendingKar: String = ""

    private val preConsonantKars = setOf("ি", "ে", "ৈ")
    private val postKarsAndModifiers = setOf("ে", "ি", "ৈ", "ৗ", "ো", "ৌ", "া", "ী", "ূ", "ু", "ৃ", "়")
    private val virama = "্"

    private val banglaConsonants = setOf(
        "ক", "খ", "গ", "ঘ", "ঙ",
        "চ", "ছ", "জ", "ঝ", "ঞ",
        "ট", "ঠ", "ড", "ঢ", "ণ",
        "ত", "থ", "দ", "ধ", "ন",
        "প", "ফ", "ব", "ভ", "ম",
        "য", "র", "ল", "শ", "ষ", "স", "হ",
        "ড়", "ঢ়", "য়", "ড়", "ঢ়", "য়", "ৎ"
    )

    // ফিজিক্যাল কিবোর্ড Normal ম্যাপিং (rawChar ভিত্তিক)
    private val physicalNormalMap: Map<Int, Pair<Char, String>> = mapOf(
        KeyEvent.KEYCODE_Q to ('q' to "ঙ"),
        KeyEvent.KEYCODE_W to ('w' to "য"),
        KeyEvent.KEYCODE_E to ('e' to "ড"),
        KeyEvent.KEYCODE_R to ('r' to "প"),
        KeyEvent.KEYCODE_T to ('t' to "ট"),
        KeyEvent.KEYCODE_Y to ('y' to "চ"),
        KeyEvent.KEYCODE_U to ('u' to "জ"),
        KeyEvent.KEYCODE_I to ('i' to "হ"),
        KeyEvent.KEYCODE_O to ('o' to "গ"),
        KeyEvent.KEYCODE_P to ('p' to "ড়"),
        KeyEvent.KEYCODE_BACKSLASH to ('\\' to "ৎ"),

        KeyEvent.KEYCODE_A to ('a' to "ৃ"),
        KeyEvent.KEYCODE_S to ('s' to "ু"),
        KeyEvent.KEYCODE_D to ('d' to "ি"),
        KeyEvent.KEYCODE_F to ('f' to "া"),
        KeyEvent.KEYCODE_G to ('g' to "্"),
        KeyEvent.KEYCODE_H to ('h' to "ব"),
        KeyEvent.KEYCODE_J to ('j' to "ক"),
        KeyEvent.KEYCODE_K to ('k' to "ত"),
        KeyEvent.KEYCODE_L to ('l' to "দ"),

        KeyEvent.KEYCODE_Z to ('z' to "্র"),
        KeyEvent.KEYCODE_X to ('x' to "ও"),
        KeyEvent.KEYCODE_C to ('c' to "ে"),
        KeyEvent.KEYCODE_V to ('v' to "র"),
        KeyEvent.KEYCODE_B to ('b' to "ন"),
        KeyEvent.KEYCODE_N to ('n' to "স"),
        KeyEvent.KEYCODE_M to ('m' to "ম"),

        KeyEvent.KEYCODE_1 to ('1' to "১"),
        KeyEvent.KEYCODE_2 to ('2' to "২"),
        KeyEvent.KEYCODE_3 to ('3' to "৩"),
        KeyEvent.KEYCODE_4 to ('4' to "৪"),
        KeyEvent.KEYCODE_5 to ('5' to "৫"),
        KeyEvent.KEYCODE_6 to ('6' to "৬"),
        KeyEvent.KEYCODE_7 to ('7' to "৭"),
        KeyEvent.KEYCODE_8 to ('8' to "৮"),
        KeyEvent.KEYCODE_9 to ('9' to "৯"),
        KeyEvent.KEYCODE_0 to ('0' to "০"),
        KeyEvent.KEYCODE_SPACE to (' ' to " ")
    )

    // ফিজিক্যাল কিবোর্ড Shift ম্যাপিং (rawChar ভিত্তিক)
    private val physicalShiftMap: Map<Int, Pair<Char, String>> = mapOf(
        KeyEvent.KEYCODE_Q to ('Q' to "ং"),
        KeyEvent.KEYCODE_W to ('W' to "য়"),
        KeyEvent.KEYCODE_E to ('E' to "ঢ"),
        KeyEvent.KEYCODE_R to ('R' to "ফ"),
        KeyEvent.KEYCODE_T to ('T' to "ঠ"),
        KeyEvent.KEYCODE_Y to ('Y' to "ছ"),
        KeyEvent.KEYCODE_U to ('U' to "ঝ"),
        KeyEvent.KEYCODE_I to ('I' to "ঞ"),
        KeyEvent.KEYCODE_O to ('O' to "ঘ"),
        KeyEvent.KEYCODE_P to ('P' to "ঢ়"),
        KeyEvent.KEYCODE_BACKSLASH to ('|' to "ঃ"),

        KeyEvent.KEYCODE_A to ('A' to "র্"),
        KeyEvent.KEYCODE_S to ('S' to "ূ"),
        KeyEvent.KEYCODE_D to ('D' to "ী"),
        KeyEvent.KEYCODE_F to ('F' to "অ"),
        KeyEvent.KEYCODE_G to ('G' to "।"),
        KeyEvent.KEYCODE_H to ('H' to "ভ"),
        KeyEvent.KEYCODE_J to ('J' to "খ"),
        KeyEvent.KEYCODE_K to ('K' to "থ"),
        KeyEvent.KEYCODE_L to ('L' to "ধ"),

        KeyEvent.KEYCODE_Z to ('Z' to "্য"),
        KeyEvent.KEYCODE_X to ('X' to "ৗ"),
        KeyEvent.KEYCODE_C to ('C' to "ৈ"),
        KeyEvent.KEYCODE_V to ('V' to "ল"),
        KeyEvent.KEYCODE_B to ('B' to "ণ"),
        KeyEvent.KEYCODE_N to ('N' to "ষ"),
        KeyEvent.KEYCODE_M to ('M' to "শ"),

        KeyEvent.KEYCODE_7 to ('&' to "ঁ")
    )

    private lateinit var rowNumbers: LinearLayout
    private lateinit var row1: LinearLayout
    private lateinit var row2: LinearLayout
    private lateinit var row3: LinearLayout
    private lateinit var row4: LinearLayout

    private val enNumbers = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val bnNumbers = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")

    private val enRow1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    private val enRow2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    private val enRow3 = listOf("z", "x", "c", "v", "b", "n", "m")

    // অন-স্ক্রিন বিজয় সারিগুলো
    private val bnRow1 = listOf("ঙ", "য", "ড", "প", "ট", "চ", "জ", "হ", "গ", "ড়")
    private val bnRow2 = listOf("ৃ", "ু", "ি", "া", "্", "ব", "ক", "ত", "দ")
    private val bnRow3 = listOf("্র", "ও", "ে", "র", "ন", "স", "ম")

    private val bnShiftRow1 = listOf("ং", "য়", "ঢ", "ফ", "ঠ", "ছ", "ঝ", "ঞ", "ঘ", "ঢ়")
    private val bnShiftRow2 = listOf("র্", "ূ", "ী", "অ", "।", "ভ", "খ", "থ", "ধ")
    private val bnShiftRow3 = listOf("্য", "ৗ", "ৈ", "ল", "ণ", "ষ", "শ")

    override fun onCreateInputView(): View {
        val rootView = layoutInflater.inflate(R.layout.keyboard_view, null)
        rowNumbers = rootView.findViewById(R.id.rowNumbers)
        row1 = rootView.findViewById(R.id.row1)
        row2 = rootView.findViewById(R.id.row2)
        row3 = rootView.findViewById(R.id.row3)
        row4 = rootView.findViewById(R.id.row4)

        renderKeyboard()
        return rootView
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_SPACE) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            resetBijoyComposer()
            renderKeyboard()
            return true
        }

        if (
            keyCode == KeyEvent.KEYCODE_DEL ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_TAB ||
            event.isCtrlPressed ||
            event.isAltPressed ||
            event.isMetaPressed
        ) {
            return super.onKeyDown(keyCode, event)
        }

        if (!isBijoyMode) {
            return super.onKeyDown(keyCode, event)
        }

        val shiftActive = event.isShiftPressed || isShiftOn
        val entry = if (shiftActive) {
            physicalShiftMap[keyCode] ?: physicalNormalMap[keyCode]
        } else {
            physicalNormalMap[keyCode]
        }

        if (entry != null) {
            val handled = processBijoyKey(entry.first, entry.second)
            if (isShiftOn) {
                isShiftOn = false
                renderKeyboard()
            }
            if (handled) return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (!isBijoyMode) {
            return super.onKeyUp(keyCode, event)
        }
        if (physicalNormalMap.containsKey(keyCode) || physicalShiftMap.containsKey(keyCode)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun renderKeyboard() {
        rowNumbers.removeAllViews()
        row1.removeAllViews()
        row2.removeAllViews()
        row3.removeAllViews()
        row4.removeAllViews()

        val numbers = if (isBijoyMode) bnNumbers else enNumbers
        numbers.forEach { key ->
            rowNumbers.addView(createKeyButton(key, 1f, isSpecial = false) {
                handleOnScreenKey(key)
            })
        }

        val keys1 = when {
            !isBijoyMode -> if (isShiftOn) enRow1.map { it.uppercase() } else enRow1
            isShiftOn -> bnShiftRow1
            else -> bnRow1
        }
        keys1.forEach { key ->
            row1.addView(createKeyButton(key, 1f, isSpecial = false) {
                handleOnScreenKey(key)
                autoDisableShift()
            })
        }

        val keys2 = when {
            !isBijoyMode -> if (isShiftOn) enRow2.map { it.uppercase() } else enRow2
            isShiftOn -> bnShiftRow2
            else -> bnRow2
        }
        keys2.forEach { key ->
            row2.addView(createKeyButton(key, 1f, isSpecial = false) {
                handleOnScreenKey(key)
                autoDisableShift()
            })
        }

        // সাইডে খণ্ড ত ('ৎ') বাটন (বিজয় মোডে)
        if (isBijoyMode) {
            val khondoLabel = if (isShiftOn) "ঃ" else "ৎ"
            row2.addView(createKeyButton(khondoLabel, 0.95f, isSpecial = true) {
                handleOnScreenKey(khondoLabel)
                autoDisableShift()
            })
        }

        val shiftLabel = if (isShiftOn) "⇧ ON" else "⇧"
        val shiftBtn = createKeyButton(shiftLabel, 1.35f, isSpecial = true, isActive = isShiftOn) {
            isShiftOn = !isShiftOn
            renderKeyboard()
        }
        row3.addView(shiftBtn)

        val keys3 = when {
            !isBijoyMode -> if (isShiftOn) enRow3.map { it.uppercase() } else enRow3
            isShiftOn -> bnShiftRow3
            else -> bnRow3
        }
        keys3.forEach { key ->
            row3.addView(createKeyButton(key, 1f, isSpecial = false) {
                handleOnScreenKey(key)
                autoDisableShift()
            })
        }

        val backspaceBtn = createKeyButton("⌫", 1.35f, isSpecial = true) {
            handleBackspace()
        }
        row3.addView(backspaceBtn)

        val langLabel = if (isBijoyMode) "EN" else "বিজয়"
        val langBtn = createKeyButton(langLabel, 1.45f, isSpecial = true, isActive = true) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            resetBijoyComposer()
            renderKeyboard()
        }
        row4.addView(langBtn)

        val leftSymbol = if (isBijoyMode) "ঃ" else ","
        row4.addView(createKeyButton(leftSymbol, 1f, isSpecial = true) {
            handleOnScreenKey(leftSymbol)
        })

        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা (Space)" else "English (Space)"
        row4.addView(createKeyButton(spaceLabel, 4.0f, isSpecial = false) {
            resetBijoyComposer()
            commitText(" ")
        })

        val rightSymbol = if (isBijoyMode) "।" else "."
        row4.addView(createKeyButton(rightSymbol, 1f, isSpecial = true) {
            handleOnScreenKey(rightSymbol)
        })

        val enterBtn = createKeyButton("↵", 1.45f, isSpecial = true) {
            resetBijoyComposer()
            handleEnter()
        }
        row4.addView(enterBtn)
    }

    private fun handleOnScreenKey(label: String) {
        if (!isBijoyMode) {
            commitText(label)
            return
        }

        val rawChar: Char = when (label) {
            "ঙ" -> 'q'; "ং" -> 'Q'
            "য" -> 'w'; "য়" -> 'W'
            "ড" -> 'e'; "ঢ" -> 'E'
            "প" -> 'r'; "ফ" -> 'R'
            "ট" -> 't'; "ঠ" -> 'T'
            "চ" -> 'y'; "ছ" -> 'Y'
            "জ" -> 'u'; "ঝ" -> 'U'
            "হ" -> 'i'; "ঞ" -> 'I'
            "গ" -> 'o'; "ঘ" -> 'O'
            "ড়" -> 'p'; "ঢ়" -> 'P'
            "ৎ" -> '\\'; "ঃ" -> '|'
            "ৃ" -> 'a'; "র্" -> 'A'
            "ু" -> 's'; "ূ" -> 'S'
            "ি" -> 'd'; "ী" -> 'D'
            "া" -> 'f'; "অ" -> 'F'
            "্" -> 'g'; "।" -> 'G'
            "ব" -> 'h'; "ভ" -> 'H'
            "ক" -> 'j'; "খ" -> 'J'
            "ত" -> 'k'; "থ" -> 'K'
            "দ" -> 'l'; "ধ" -> 'L'
            "্র" -> 'z'; "্য" -> 'Z'
            "ও" -> 'x'; "ৗ" -> 'X'
            "ে" -> 'c'; "ৈ" -> 'C'
            "র" -> 'v'; "ল" -> 'V'
            "ন" -> 'b'; "ণ" -> 'B'
            "স" -> 'n'; "ষ" -> 'N'
            "ম" -> 'm'; "শ" -> 'M'
            "০" -> '0'; "১" -> '1'; "২" -> '2'; "৩" -> '3'; "৪" -> '4'
            "৫" -> '5'; "৬" -> '6'; "৭" -> '7'; "৮" -> '8'; "৯" -> '9'
            "ঁ" -> '&'
            else -> '\u0000'
        }

        if (rawChar != '\u0000') {
            processBijoyKey(rawChar, label)
        } else {
            commitText(label)
        }
    }

    private fun processBijoyKey(rawChar: Char, defaultMapped: String): Boolean {
        val ic = currentInputConnection ?: return false
        var mapped = defaultMapped

        val beforeFull = ic.getTextBeforeCursor(32, 0)?.toString() ?: ""
        val afterFull = ic.getTextAfterCursor(32, 0)?.toString() ?: ""

        // g চাপলে হসন্ত / স্বরবর্ণ মোড চালু করা
        if (rawChar == 'g') {
            gPressed = true
            return true
        }

        if (gPressed) {
            val sworoborno = when (rawChar) {
                'd' -> "ই"
                'D' -> "ঈ"
                's' -> "উ"
                'S' -> "ঊ"
                'a' -> "ঋ"
                'c' -> "এ"
                'C' -> "ঐ"
                'x' -> "ও"
                'X' -> "ঔ"
                'f' -> "আ"
                else -> ""
            }

            gPressed = false
            if (sworoborno.isNotEmpty()) {
                pendingKar = ""
                replaceBeforeAndAfter(ic, beforeFull, afterFull, beforeFull + sworoborno)
                return true
            } else {
                mapped = virama + mapped
            }
        }

        // আগে 'ি', 'ে' বা 'ৈ' চাপলে পেন্ডিং কার হিসেবে রাখা
        if (mapped in preConsonantKars && pendingKar.isEmpty()) {
            pendingKar = mapped
            return true
        }

        // রেফ ('A' / 'Shift+A') হ্যান্ডলিং
        if (rawChar == 'A') {
            if (beforeFull.isNotEmpty()) {
                val lastChar = beforeFull.last().toString()
                val restText = beforeFull.dropLast(1)
                val nextBefore = if (lastChar in postKarsAndModifiers && restText.isNotEmpty()) {
                    val targetChar = restText.last().toString()
                    restText.dropLast(1) + "র্" + targetChar + lastChar
                } else {
                    restText + "র্" + lastChar
                }
                replaceBeforeAndAfter(ic, beforeFull, afterFull, nextBefore)
            }
            return true
        }

        // পেন্ডিং কার থাকলে বর্তমান অক্ষর/যুক্তবর্ণের পরে বসানো
        if (pendingKar.isNotEmpty()) {
            val nextBefore = beforeFull + mapped + pendingKar
            pendingKar = ""
            replaceBeforeAndAfter(ic, beforeFull, afterFull, nextBefore)
            return true
        }

        // হসন্ত দিয়ে শুরু হলে (যেমন যুক্তবর্ণের অংশ) আগের কারের আগে হসন্ত বসানো
        if (mapped.startsWith(virama)) {
            val lastChar = if (beforeFull.isNotEmpty()) beforeFull.last().toString() else ""
            val nextBefore = if (lastChar in setOf("ে", "ি", "ৈ", "ৗ", "ো", "ৌ")) {
                beforeFull.dropLast(1) + mapped + lastChar
            } else {
                beforeFull + mapped
            }
            replaceBeforeAndAfter(ic, beforeFull, afterFull, nextBefore)
            return true
        }

        // 'ে' এর পর 'া' -> 'ো' এবং 'ে' এর পর 'ৗ' -> 'ৌ'
        val lastChar = if (beforeFull.isNotEmpty()) beforeFull.last().toString() else ""
        val nextBefore = when {
            lastChar == "ে" && mapped == "া" -> beforeFull.dropLast(1) + "ো"
            lastChar == "ে" && mapped == "ৗ" -> beforeFull.dropLast(1) + "ৌ"
            else -> beforeFull + mapped
        }

        replaceBeforeAndAfter(ic, beforeFull, afterFull, nextBefore)
        return true
    }

    private fun replaceBeforeAndAfter(
        ic: android.view.inputmethod.InputConnection,
        before: String,
        after: String,
        newBefore: String
    ) {
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.commitText(newBefore + after, 1)
        ic.setSelection(newBefore.length, newBefore.length)
        ic.endBatchEdit()
    }

    private fun resetBijoyComposer() {
        gPressed = false
        pendingKar = ""
    }

    private fun createKeyButton(
        label: String,
        weight: Float,
        isSpecial: Boolean,
        isActive: Boolean = false,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)

            val bgColor = when {
                isActive -> Color.parseColor("#16A34A")
                isSpecial -> Color.parseColor("#9CA3AF")
                else -> Color.WHITE
            }
            val txtColor = if (isActive) Color.WHITE else Color.parseColor("#111827")

            setBackgroundColor(bgColor)
            setTextColor(txtColor)

            val params = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply {
                setMargins(2, 2, 2, 2)
            }
            layoutParams = params

            setOnClickListener { onClick() }
        }
    }

    private fun commitText(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        resetBijoyComposer()
        val selectedText = ic.getSelectedText(0)
        if (selectedText.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private fun autoDisableShift() {
        if (isShiftOn) {
            isShiftOn = false
            renderKeyboard()
        }
    }
}
