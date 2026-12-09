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

    // যে কারগুলো আগে টাইপ করলে পরের ব্যঞ্জনবর্ণের সাথে যোগ হবে
    private val preConsonantKars = setOf("ি", "ে", "ৈ")

    // বাংলা ব্যঞ্জনবর্ণ (নুকতাযুক্ত বর্ণসহ)
    private val banglaConsonants = setOf(
        "ক", "খ", "গ", "ঘ", "ঙ",
        "চ", "ছ", "জ", "ঝ", "ঞ",
        "ট", "ঠ", "ড", "ঢ", "ণ",
        "ত", "থ", "দ", "ধ", "ন",
        "প", "ফ", "ব", "ভ", "ম",
        "য", "র", "ল", "শ", "ষ", "স", "হ",
        "ড়", "ঢ়", "য়"
    )

    private val virama = "্"
    private val nukta = "়"

    // ফিজিক্যাল বা ব্লুটুথ কিবোর্ডের জন্য বিজয় কি-ম্যাপিং (Normal)
    private val physicalBijoyNormal: Map<Int, String> = mapOf(
        KeyEvent.KEYCODE_A to "অ",
        KeyEvent.KEYCODE_B to "দ",
        KeyEvent.KEYCODE_C to "ে",
        KeyEvent.KEYCODE_D to "ু",
        KeyEvent.KEYCODE_E to "ড",
        KeyEvent.KEYCODE_F to "ি",
        KeyEvent.KEYCODE_G to "্",
        KeyEvent.KEYCODE_H to "ম",
        KeyEvent.KEYCODE_I to "গ",
        KeyEvent.KEYCODE_J to "ব",
        KeyEvent.KEYCODE_K to "ক",
        KeyEvent.KEYCODE_L to "র",
        KeyEvent.KEYCODE_M to "ল",
        KeyEvent.KEYCODE_N to "ত",
        KeyEvent.KEYCODE_O to "প",
        KeyEvent.KEYCODE_P to "চ",
        KeyEvent.KEYCODE_Q to "ঙ",
        KeyEvent.KEYCODE_R to "ন",
        KeyEvent.KEYCODE_S to "এ",
        KeyEvent.KEYCODE_T to "ট",
        KeyEvent.KEYCODE_U to "য়",
        KeyEvent.KEYCODE_V to "ো",
        KeyEvent.KEYCODE_W to "ঠ",
        KeyEvent.KEYCODE_X to "ষ",
        KeyEvent.KEYCODE_Y to "জ",
        KeyEvent.KEYCODE_Z to "য",
        KeyEvent.KEYCODE_0 to "০",
        KeyEvent.KEYCODE_1 to "১",
        KeyEvent.KEYCODE_2 to "২",
        KeyEvent.KEYCODE_3 to "৩",
        KeyEvent.KEYCODE_4 to "৪",
        KeyEvent.KEYCODE_5 to "৫",
        KeyEvent.KEYCODE_6 to "৬",
        KeyEvent.KEYCODE_7 to "৭",
        KeyEvent.KEYCODE_8 to "৮",
        KeyEvent.KEYCODE_9 to "৯"
    )

    // ফিজিক্যাল বা ব্লুটুথ কিবোর্ডের জন্য বিজয় কি-ম্যাপিং (Shift সহ)
    private val physicalBijoyShift: Map<Int, String> = mapOf(
        KeyEvent.KEYCODE_A to "আ",
        KeyEvent.KEYCODE_B to "ঋ",
        KeyEvent.KEYCODE_C to "ৈ",
        KeyEvent.KEYCODE_D to "ূ",
        KeyEvent.KEYCODE_E to "ঢ",
        KeyEvent.KEYCODE_F to "ী",
        KeyEvent.KEYCODE_G to "ঁ",
        KeyEvent.KEYCODE_H to "হ",
        KeyEvent.KEYCODE_I to "ঘ",
        KeyEvent.KEYCODE_J to "ভ",
        KeyEvent.KEYCODE_K to "খ",
        KeyEvent.KEYCODE_L to "ধ",
        KeyEvent.KEYCODE_M to "শ",
        KeyEvent.KEYCODE_N to "থ",
        KeyEvent.KEYCODE_O to "ফ",
        KeyEvent.KEYCODE_P to "ছ",
        KeyEvent.KEYCODE_Q to "ং",
        KeyEvent.KEYCODE_R to "ণ",
        KeyEvent.KEYCODE_S to "ঐ",
        KeyEvent.KEYCODE_T to "ঞ",
        KeyEvent.KEYCODE_U to "্য",
        KeyEvent.KEYCODE_V to "ৌ",
        KeyEvent.KEYCODE_W to "ঃ",
        KeyEvent.KEYCODE_X to "স",
        KeyEvent.KEYCODE_Y to "ঝ",
        KeyEvent.KEYCODE_Z to "্র"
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

    private val bnRow1 = listOf("ঙ", "ঠ", "ড", "ন", "ট", "জ", "য়", "গ", "প", "চ")
    private val bnRow2 = listOf("অ", "এ", "ু", "ি", "্", "ম", "ব", "ক", "র")
    private val bnRow3 = listOf("য", "ষ", "ে", "ো", "দ", "ত", "ল")

    private val bnShiftRow1 = listOf("ং", "ঃ", "ঢ", "ণ", "ঞ", "ঝ", "্য", "ঘ", "ফ", "ছ")
    private val bnShiftRow2 = listOf("আ", "ঐ", "ূ", "ী", "ঁ", "হ", "ভ", "খ", "ধ")
    private val bnShiftRow3 = listOf("্র", "স", "ৈ", "ৌ", "ঋ", "থ", "শ")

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

    /**
     * ফিজিক্যাল বা ব্লুটুথ কিবোর্ড থেকে কি-প্রেস হ্যান্ডলিং
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        // Ctrl + Space চাপলে বাংলা (বিজয়) এবং English মোড পরিবর্তন হবে
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_SPACE) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            renderKeyboard()
            return true
        }

        // কন্ট্রোল/নেভিগেশন কিগুলো সিস্টেমকে দিয়ে দেওয়া (Backspace, Enter, Arrow, Tab ইত্যাদি)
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

        // English মোডে ফিজিক্যাল কিবোর্ডের স্বাভাবিক ইনপুট ব্যবহার
        if (!isBijoyMode) {
            return super.onKeyDown(keyCode, event)
        }

        // বিজয় মোডে ফিজিক্যাল কিবোর্ড ম্যাপিং
        val shiftActive = event.isShiftPressed || isShiftOn
        val mappedChar = if (shiftActive) {
            physicalBijoyShift[keyCode] ?: physicalBijoyNormal[keyCode]
        } else {
            physicalBijoyNormal[keyCode]
        }

        if (mappedChar != null) {
            handleInput(mappedChar)
            if (isShiftOn) {
                isShiftOn = false
                renderKeyboard()
            }
            return true
        }

        // স্পেস বা সাধারণ চিহ্ন
        if (keyCode == KeyEvent.KEYCODE_SPACE) {
            commitText(" ")
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (!isBijoyMode) {
            return super.onKeyUp(keyCode, event)
        }
        if (physicalBijoyNormal.containsKey(keyCode) || physicalBijoyShift.containsKey(keyCode)) {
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
                handleInput(key)
            })
        }

        val keys1 = when {
            !isBijoyMode -> if (isShiftOn) enRow1.map { it.uppercase() } else enRow1
            isShiftOn -> bnShiftRow1
            else -> bnRow1
        }
        keys1.forEach { key ->
            row1.addView(createKeyButton(key, 1f, isSpecial = false) {
                handleInput(key)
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
                handleInput(key)
                autoDisableShift()
            })
        }

        val shiftLabel = if (isShiftOn) "⇧ ON" else "⇧"
        val shiftBtn = createKeyButton(shiftLabel, 1.4f, isSpecial = true, isActive = isShiftOn) {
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
                handleInput(key)
                autoDisableShift()
            })
        }

        val backspaceBtn = createKeyButton("⌫", 1.4f, isSpecial = true) {
            handleBackspace()
        }
        row3.addView(backspaceBtn)

        val langLabel = if (isBijoyMode) "EN" else "বিজয়"
        val langBtn = createKeyButton(langLabel, 1.5f, isSpecial = true, isActive = true) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            renderKeyboard()
        }
        row4.addView(langBtn)

        val leftSymbol = if (isBijoyMode) virama else ","
        row4.addView(createKeyButton(leftSymbol, 1f, isSpecial = true) {
            handleInput(leftSymbol)
        })

        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা (Space)" else "English (Space)"
        row4.addView(createKeyButton(spaceLabel, 4.2f, isSpecial = false) {
            commitText(" ")
        })

        val rightSymbol = if (isBijoyMode) "।" else "."
        row4.addView(createKeyButton(rightSymbol, 1f, isSpecial = true) {
            handleInput(rightSymbol)
        })

        val enterBtn = createKeyButton("↵", 1.5f, isSpecial = true) {
            handleEnter()
        }
        row4.addView(enterBtn)
    }

    /**
     * বিজয় মোডে আগে চাপা কারচিহ্ন (ি, ে, ৈ) পরের ব্যঞ্জনবর্ণের সাথে যোগ করা
     * এবং নুকতা (়) সুরক্ষিত রাখা
     */
    private fun handleInput(input: String) {
        val ic = currentInputConnection ?: return

        if (!isBijoyMode) {
            commitText(input)
            return
        }

        // ১. আগে 'ি', 'ে' বা 'ৈ' কার চাপলে কার্সারের আগে তা বসানো
        if (input in preConsonantKars) {
            commitText(input)
            return
        }

        val beforeCursor = ic.getTextBeforeCursor(8, 0)?.toString() ?: ""

        // ২. কার্সারের ঠিক আগে 'ি', 'ে' বা 'ৈ' থাকলে ব্যঞ্জনবর্ণের সাথে যুক্ত করা
        if (beforeCursor.isNotEmpty() && input in banglaConsonants) {
            val lastChar = beforeCursor.last().toString()
            if (lastChar in preConsonantKars) {
                ic.deleteSurroundingText(1, 0)
                // input যদি নিজেই নুকতাযুক্ত হয় (যেমন 'য়', 'ড়', 'ঢ়'), তবে তার গঠন অক্ষুণ্ণ রেখে কার যুক্ত হবে
                commitText(input + lastChar)
                return
            }

            // যুক্তবর্ণের শেষে কারচিহ্ন বসানো (যেমন: আগে 'ি', তারপর 'ক', '্', এবং এখন 'খ' -> "ক্ষি")
            val karClass = preConsonantKars.joinToString("")
            val conjunctPattern = Regex("([$karClass])([^\\s$virama]+$virama)$")
            val match = conjunctPattern.find(beforeCursor)
            if (match != null) {
                val kar = match.groupValues[1]
                val prefixPart = match.groupValues[2]
                ic.deleteSurroundingText(kar.length + prefixPart.length, 0)
                commitText(prefixPart + input + kar)
                return
            }
        }

        // ৩. আগে হসন্ত ('্') থাকলে এবং তার আগে 'ি'/'ে'/'ৈ' থাকলে হসন্তের সাথে যুক্ত করা
        if (input == virama && beforeCursor.isNotEmpty()) {
            val lastChar = beforeCursor.last().toString()
            if (lastChar in preConsonantKars) {
                ic.deleteSurroundingText(1, 0)
                commitText(input + lastChar)
                return
            }
        }

        // ৪. নুকতা ('়') ইনপুট হলে আগের অক্ষরের সাথে সরাসরি যুক্ত রাখা
        if (input == nukta) {
            commitText(nukta)
            return
        }

        commitText(input)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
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
                setMargins(3, 2, 3, 2)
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
