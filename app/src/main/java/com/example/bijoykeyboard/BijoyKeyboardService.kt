package com.example.bijoykeyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class BijoyKeyboardService : InputMethodService() {

    private enum class KeyboardSize(val label: String, val rowHeightDp: Int, val textSp: Float) {
        SMALL("ছোট", 38, 14f),
        MEDIUM("মাঝারি", 46, 16f),
        LARGE("বড়", 54, 18f)
    }

    private var isBijoyMode = true
    private var isShiftOn = false
    private var isCtrlOn = false
    private var currentSize = KeyboardSize.MEDIUM
    private var isSettingsOpen = false
    private var activeSettingsTab = "clipboard" // "clipboard" or "size"

    private val clipboardHistory = mutableListOf<String>()

    // বিজয় কম্পোজার স্টেট
    private var gPressed = false
    private var pendingKar: String = ""

    private val preConsonantKars = setOf("ি", "ে", "ৈ")
    private val postKarsAndModifiers = setOf("ে", "ি", "ৈ", "ৗ", "ো", "ৌ", "া", "ী", "ূ", "ু", "ৃ", "়")
    private val virama = "্"

    // ফিজিক্যাল কিবোর্ড Normal ম্যাপিং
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

    // ফিজিক্যাল কিবোর্ড Shift ম্যাপিং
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
    private lateinit var keysContainer: LinearLayout
    private lateinit var settingsPanel: LinearLayout

    private val mainRows: List<LinearLayout> by lazy {
        listOf(rowNumbers, row1, row2, row3, row4)
    }

    private val enNumbers = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val bnNumbers = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")

    private val enRow1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    private val enRow2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    private val enRow3 = listOf("z", "x", "c", "v", "b", "n", "m")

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

        keysContainer = (rowNumbers.parent as? LinearLayout) ?: LinearLayout(this)

        // ডান পাশে সেটিংস ও ক্লিপবোর্ড প্যানেল যুক্ত করা
        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#E5E7EB"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                dp(190),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        if (keysContainer.orientation == LinearLayout.VERTICAL && keysContainer.parent is LinearLayout) {
            val outer = keysContainer.parent as LinearLayout
            outer.orientation = LinearLayout.HORIZONTAL
            settingsPanel.layoutParams = LinearLayout.LayoutParams(
                dp(190),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            outer.addView(settingsPanel)
        } else if (keysContainer.orientation == LinearLayout.VERTICAL) {
            // fallback wrapper যদি layout_root সরাসরি vertical LinearLayout হয়
            val parentGroup = keysContainer.parent as? android.view.ViewGroup
            if (parentGroup != null) {
                val idx = parentGroup.indexOfChild(keysContainer)
                parentGroup.removeViewAt(idx)
                val rowWrapper = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                keysContainer.layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                rowWrapper.addView(keysContainer)
                rowWrapper.addView(settingsPanel)
                parentGroup.addView(rowWrapper, idx)
            }
        }

        syncSystemClipboard()
        applyRowHeights()
        renderKeyboard()
        return rootView
    }

    private fun applyRowHeights() {
        val h = dp(currentSize.rowHeightDp)
        mainRows.forEach { row ->
            val lp = row.layoutParams ?: LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                h
            )
            lp.height = h
            row.layoutParams = lp
        }
        if (::settingsPanel.isInitialized) {
            val totalHeight = h * mainRows.size
            val spLp = settingsPanel.layoutParams ?: LinearLayout.LayoutParams(dp(190), totalHeight)
            spLp.height = totalHeight
            settingsPanel.layoutParams = spLp
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        val ctrlActive = event.isCtrlPressed || isCtrlOn

        if (ctrlActive && keyCode == KeyEvent.KEYCODE_SPACE) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            isCtrlOn = false
            resetBijoyComposer()
            renderKeyboard()
            return true
        }

        // Ctrl + C / V / X ফিজিক্যাল শর্টকাট
        if (ctrlActive) {
            when (keyCode) {
                KeyEvent.KEYCODE_C -> {
                    performCopy()
                    isCtrlOn = false
                    renderKeyboard()
                    return true
                }
                KeyEvent.KEYCODE_V -> {
                    performPaste()
                    isCtrlOn = false
                    renderKeyboard()
                    return true
                }
                KeyEvent.KEYCODE_X -> {
                    performCut()
                    isCtrlOn = false
                    renderKeyboard()
                    return true
                }
            }
        }

        if (
            keyCode == KeyEvent.KEYCODE_DEL ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_TAB ||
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
        applyRowHeights()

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

        // সাইডে খণ্ড ত ('ৎ') বাটন (বিজয় মোডে) এবং সেটিংস বাটন
        if (isBijoyMode) {
            val khondoLabel = if (isShiftOn) "ঃ" else "ৎ"
            row2.addView(createKeyButton(khondoLabel, 0.9f, isSpecial = true) {
                handleOnScreenKey(khondoLabel)
                autoDisableShift()
            })
        }
        row2.addView(createKeyButton("⚙", 0.9f, isSpecial = true, isActive = isSettingsOpen) {
            isSettingsOpen = !isSettingsOpen
            renderKeyboard()
        })

        // ৩য় সারি: Z, X (লং-প্রেস = Cut), C (ট্যাপ = Copy), V (লং-প্রেস = Paste) ইত্যাদি + ডান পাশে নিচে Shift, Ctrl, Backspace
        val keys3 = when {
            !isBijoyMode -> if (isShiftOn) enRow3.map { it.uppercase() } else enRow3
            isShiftOn -> bnShiftRow3
            else -> bnRow3
        }
        keys3.forEach { key ->
            val lower = key.lowercase()
            when (lower) {
                "c" -> {
                    row3.addView(createKeyButton(key, 1f, isSpecial = false) {
                        performCopy()
                        autoDisableShift()
                    })
                }
                "v" -> {
                    row3.addView(createLongPressKeyButton(
                        label = key,
                        weight = 1f,
                        isSpecial = false,
                        longPressDurationMs = 450L,
                        onShortTap = {
                            handleOnScreenKey(key)
                            autoDisableShift()
                        },
                        onLongPress = {
                            performPaste()
                            autoDisableShift()
                        }
                    ))
                }
                "x" -> {
                    row3.addView(createLongPressKeyButton(
                        label = key,
                        weight = 1f,
                        isSpecial = false,
                        longPressDurationMs = 450L,
                        onShortTap = {
                            handleOnScreenKey(key)
                            autoDisableShift()
                        },
                        onLongPress = {
                            performCut()
                            autoDisableShift()
                        }
                    ))
                }
                else -> {
                    row3.addView(createKeyButton(key, 1f, isSpecial = false) {
                        handleOnScreenKey(key)
                        autoDisableShift()
                    })
                }
            }
        }

        val shiftLabel = if (isShiftOn) "⇧" else "⇧"
        row3.addView(createKeyButton(shiftLabel, 1.15f, isSpecial = true, isActive = isShiftOn) {
            isShiftOn = !isShiftOn
            renderKeyboard()
        })

        row3.addView(createKeyButton("Ctrl", 1.1f, isSpecial = true, isActive = isCtrlOn) {
            isCtrlOn = !isCtrlOn
            renderKeyboard()
        })

        row3.addView(createKeyButton("⌫", 1.25f, isSpecial = true) {
            handleBackspace()
        })

        // ৪র্থ সারি (নিচের সারি): ভাষা, বিরামচিহ্ন, স্পেস, ডান পাশে এন্টার
        val langLabel = if (isBijoyMode) "EN" else "বিজয়"
        row4.addView(createKeyButton(langLabel, 1.4f, isSpecial = true, isActive = true) {
            isBijoyMode = !isBijoyMode
            isShiftOn = false
            isCtrlOn = false
            resetBijoyComposer()
            renderKeyboard()
        })

        val leftSymbol = if (isBijoyMode) "ঃ" else ","
        row4.addView(createKeyButton(leftSymbol, 0.95f, isSpecial = true) {
            handleOnScreenKey(leftSymbol)
        })

        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা (Space)" else "English (Space)"
        row4.addView(createKeyButton(spaceLabel, 3.8f, isSpecial = false) {
            resetBijoyComposer()
            commitText(" ")
        })

        val rightSymbol = if (isBijoyMode) "।" else "."
        row4.addView(createKeyButton(rightSymbol, 0.95f, isSpecial = true) {
            handleOnScreenKey(rightSymbol)
        })

        row4.addView(createKeyButton("↵", 1.45f, isSpecial = true) {
            resetBijoyComposer()
            handleEnter()
        })

        renderSettingsPanel()
    }

    private fun renderSettingsPanel() {
        if (!::settingsPanel.isInitialized) return
        if (!isSettingsOpen) {
            settingsPanel.visibility = View.GONE
            return
        }

        settingsPanel.visibility = View.VISIBLE
        settingsPanel.removeAllViews()

        // ট্যাব বার: ক্লিপবোর্ড ও কিবোর্ড সাইজ
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(30)
            ).apply {
                bottomMargin = dp(4)
            }
        }

        val clipTab = Button(this).apply {
            text = "ক্লিপবোর্ড"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 0)
            setBackgroundColor(if (activeSettingsTab == "clipboard") Color.parseColor("#16A34A") else Color.parseColor("#D1D5DB"))
            setTextColor(if (activeSettingsTab == "clipboard") Color.WHITE else Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "clipboard"
                syncSystemClipboard()
                renderSettingsPanel()
            }
        }

        val sizeTab = Button(this).apply {
            text = "সাইজ"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 0)
            setBackgroundColor(if (activeSettingsTab == "size") Color.parseColor("#16A34A") else Color.parseColor("#D1D5DB"))
            setTextColor(if (activeSettingsTab == "size") Color.WHITE else Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "size"
                renderSettingsPanel()
            }
        }

        tabRow.addView(clipTab)
        tabRow.addView(sizeTab)
        settingsPanel.addView(tabRow)

        if (activeSettingsTab == "size") {
            val title = TextView(this).apply {
                text = "কিবোর্ড লেআউট সাইজ:"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
                setPadding(0, dp(2), 0, dp(4))
            }
            settingsPanel.addView(title)

            KeyboardSize.entries.forEach { sz ->
                val active = (sz == currentSize)
                val btn = Button(this).apply {
                    text = if (active) "✓ ${sz.label}" else sz.label
                    isAllCaps = false
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 0, 0, 0)
                    setBackgroundColor(if (active) Color.parseColor("#2563EB") else Color.WHITE)
                    setTextColor(if (active) Color.WHITE else Color.parseColor("#111827"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(32)
                    ).apply {
                        bottomMargin = dp(4)
                    }
                    setOnClickListener {
                        currentSize = sz
                        renderKeyboard()
                    }
                }
                settingsPanel.addView(btn)
            }
        } else {
            syncSystemClipboard()
            val scroll = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }
            val listBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }

            if (clipboardHistory.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = "ক্লিপবোর্ড খালি।\nC চেপে কপি বা V ধরে পেস্ট করুন।"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(Color.parseColor("#374151"))
                    setPadding(dp(2), dp(4), dp(2), dp(4))
                }
                listBox.addView(emptyTv)
            } else {
                clipboardHistory.forEach { clipText ->
                    val itemBtn = Button(this).apply {
                        text = clipText.replace("\n", " ")
                        maxLines = 1
                        isAllCaps = false
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setBackgroundColor(Color.WHITE)
                        setTextColor(Color.parseColor("#111827"))
                        setPadding(dp(6), dp(2), dp(6), dp(2))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(30)
                        ).apply {
                            bottomMargin = dp(3)
                        }
                        setOnClickListener {
                            commitText(clipText)
                        }
                    }
                    listBox.addView(itemBtn)
                }
            }

            scroll.addView(listBox)
            settingsPanel.addView(scroll)

            val clearBtn = Button(this).apply {
                text = "ক্লিপবোর্ড মুছুন"
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setBackgroundColor(Color.parseColor("#DC2626"))
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(28)
                ).apply {
                    topMargin = dp(3)
                }
                setOnClickListener {
                    clipboardHistory.clear()
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("", ""))
                    renderSettingsPanel()
                }
            }
            settingsPanel.addView(clearBtn)
        }
    }

    private fun performCopy() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        val textToCopy = if (!selected.isNullOrEmpty()) {
            selected
        } else {
            ic.getTextBeforeCursor(500, 0)?.toString() ?: ""
        }

        if (textToCopy.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BijoyKeyboard", textToCopy))
            addClipboardItem(textToCopy)
            Toast.makeText(this, "কপি হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun performCut() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BijoyKeyboard", selected))
            addClipboardItem(selected)
            ic.commitText("", 1)
            Toast.makeText(this, "কাট হয়েছে", Toast.LENGTH_SHORT).show()
        } else {
            val before = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
            if (before.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("BijoyKeyboard", before))
                addClipboardItem(before)
                ic.deleteSurroundingText(before.length, 0)
                Toast.makeText(this, "কাট হয়েছে", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun performPaste() {
        syncSystemClipboard()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            ?: clipboardHistory.firstOrNull()

        if (!clipText.isNullOrEmpty()) {
            addClipboardItem(clipText)
            commitText(clipText)
        }
    }

    private fun syncSystemClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrEmpty()) {
            addClipboardItem(text)
        }
    }

    private fun addClipboardItem(text: String) {
        clipboardHistory.remove(text)
        clipboardHistory.add(0, text)
        if (clipboardHistory.size > 20) {
            clipboardHistory.removeAt(clipboardHistory.lastIndex)
        }
        if (::settingsPanel.isInitialized && isSettingsOpen && activeSettingsTab == "clipboard") {
            renderSettingsPanel()
        }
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

        if (mapped in preConsonantKars && pendingKar.isEmpty()) {
            pendingKar = mapped
            return true
        }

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

        if (pendingKar.isNotEmpty()) {
            val nextBefore = beforeFull + mapped + pendingKar
            pendingKar = ""
            replaceBeforeAndAfter(ic, beforeFull, afterFull, nextBefore)
            return true
        }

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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, currentSize.textSp)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)

            val bgColor = when {
                isActive -> Color.parseColor("#16A34A")
                isSpecial -> Color.parseColor("#9CA3AF")
                else -> Color.WHITE
            }
            val txtColor = if (isActive) Color.WHITE else Color.parseColor("#111827")

            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(4).toFloat()
            }
            setTextColor(txtColor)

            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }

            setOnClickListener { onClick() }
        }
    }

    private fun createLongPressKeyButton(
        label: String,
        weight: Float,
        isSpecial: Boolean,
        longPressDurationMs: Long = 450L,
        onShortTap: () -> Unit,
        onLongPress: () -> Unit
    ): Button {
        val btn = createKeyButton(label, weight, isSpecial, isActive = false, onClick = {})
        val handler = Handler(Looper.getMainLooper())
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var longPressTriggered = false
        var startX = 0f
        var startY = 0f

        val longPressRunnable = Runnable {
            longPressTriggered = true
            onLongPress()
        }

        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longPressTriggered = false
                    startX = event.x
                    startY = event.y
                    v.isPressed = true
                    handler.postDelayed(longPressRunnable, longPressDurationMs)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(event.x - startX) > touchSlop || Math.abs(event.y - startY) > touchSlop) {
                        handler.removeCallbacks(longPressRunnable)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    if (!longPressTriggered) {
                        onShortTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    true
                }
                else -> false
            }
        }
        return btn
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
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
