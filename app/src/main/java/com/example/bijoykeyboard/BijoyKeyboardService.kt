package com.example.bijoykeyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class BijoyKeyboardService : InputMethodService() {

    private data class ClipEntry(
        val text: String,
        val pinned: Boolean = false
    )

    private class KeyPressDrawable(
        private val normalBgColor: Int,
        private val pressedBgColor: Int,
        private val cornerRadiusPx: Float,
        private val glowOffsetPx: Float,
        private val glowBlurRadiusPx: Float,
        private val strokeColor: Int? = null,
        private val strokeWidthPx: Float = 0f
    ) : Drawable() {

        private var isPressedState = false

        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val topGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#6660A5FA")
            maskFilter = BlurMaskFilter(glowBlurRadiusPx, BlurMaskFilter.Blur.NORMAL)
        }

        fun setPressed(pressed: Boolean) {
            if (isPressedState != pressed) {
                isPressedState = pressed
                invalidateSelf()
            }
        }

        override fun draw(canvas: Canvas) {
            val rect = RectF(bounds)

            if (isPressedState) {
                val glowRect = RectF(
                    rect.left + 2f,
                    rect.top - glowOffsetPx,
                    rect.right - 2f,
                    rect.top + glowOffsetPx + 4f
                )
                canvas.drawRoundRect(glowRect, cornerRadiusPx, cornerRadiusPx, topGlowPaint)
            }

            basePaint.color = if (isPressedState) pressedBgColor else normalBgColor
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, basePaint)

            if (strokeColor != null && strokeWidthPx > 0f) {
                borderPaint.color = strokeColor
                borderPaint.strokeWidth = strokeWidthPx
                canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, borderPaint)
            }
        }

        override fun setAlpha(alpha: Int) {
            basePaint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            basePaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private val facebookUrl = "https://www.facebook.com/rahmotullah.ru.bd"

    private var isBijoyMode = true
    private var isSymbolMode = false
    private var isShiftOn = false
    private var isCtrlOn = false
    private var isAltOn = false

    private var rowHeightDp = 46
    private var keyTextSp = 16f
    private val minRowHeightDp = 34
    private val maxRowHeightDp = 64

    private var isSettingsOpen = false
    private var activeSettingsTab = "clipboard" // "clipboard", "size", or "count"

    private val clipboardItems = mutableListOf<ClipEntry>()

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
    private var floatingSettingsCard: LinearLayout? = null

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

    private val symRow1 = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")
    private val symRow2 = listOf("-", "_", "=", "+", "[", "]", "{", "}", ";", ":")
    private val symRow3 = listOf("'", "\"", "/", "?", "<", ">", "~")

    private val symShiftRow1 = listOf("§", "±", "×", "÷", "≠", "≈", "≤", "≥", "←", "→")
    private val symShiftRow2 = listOf("↑", "↓", "•", "°", "™", "©", "®", "€", "£", "¥")
    private val symShiftRow3 = listOf("★", "☆", "✓", "✗", "¶", "†", "‡")

    override fun onCreateInputView(): View {
        val inflated = layoutInflater.inflate(R.layout.keyboard_view, null)
        rowNumbers = inflated.findViewById(R.id.rowNumbers)
        row1 = inflated.findViewById(R.id.row1)
        row2 = inflated.findViewById(R.id.row2)
        row3 = inflated.findViewById(R.id.row3)
        row4 = inflated.findViewById(R.id.row4)

        loadSavedPrefs()
        syncSystemClipboard()

        val rootFrame = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }
        rootFrame.addView(inflated)

        // একটু ন্যারো কিন্তু উঁচু/লম্বা ডায়ালগ বক্স যাতে স্ক্রল করতে সুবিধা হয়
        floatingSettingsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F3F4F6"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#9CA3AF"))
            }
            elevation = dp(8).toFloat()
            val lp = FrameLayout.LayoutParams(
                dp(278),
                dp(240)
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                setMargins(dp(16), dp(2), dp(16), dp(2))
            }
            layoutParams = lp
        }

        rootFrame.addView(floatingSettingsCard)
        renderKeyboard()
        return rootFrame
    }

    private fun createKeyStateDrawable(
        normalBgColor: Int,
        pressedBgColor: Int,
        radiusDp: Int,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 0
    ): KeyPressDrawable {
        return KeyPressDrawable(
            normalBgColor = normalBgColor,
            pressedBgColor = pressedBgColor,
            cornerRadiusPx = dp(radiusDp).toFloat(),
            glowOffsetPx = dp(4).toFloat(),
            glowBlurRadiusPx = dp(7).toFloat(),
            strokeColor = strokeColor,
            strokeWidthPx = dp(strokeWidthDp).toFloat()
        )
    }

    private fun attachPressBlurFeedback(
        view: View,
        normalBgColor: Int,
        pressedBgColor: Int,
        radiusDp: Int,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 0,
        extraTouchListener: ((View, MotionEvent) -> Boolean)? = null
    ) {
        val drawable = createKeyStateDrawable(
            normalBgColor = normalBgColor,
            pressedBgColor = pressedBgColor,
            radiusDp = radiusDp,
            strokeColor = strokeColor,
            strokeWidthDp = strokeWidthDp
        )
        view.background = drawable

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> drawable.setPressed(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drawable.setPressed(false)
            }
            extraTouchListener?.invoke(v, event) ?: false
        }
    }

    private fun createRoundedButton(
        label: CharSequence,
        bgColor: Int,
        pressedBgColor: Int,
        txtColor: Int,
        textSp: Float,
        radiusDp: Int = 8,
        padH: Int = 4,
        padV: Int = 0,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 0
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
            setTextColor(txtColor)
            attachPressBlurFeedback(
                view = this,
                normalBgColor = bgColor,
                pressedBgColor = pressedBgColor,
                radiusDp = radiusDp,
                strokeColor = strokeColor,
                strokeWidthDp = strokeWidthDp
            )
        }
    }

    private fun loadSavedPrefs() {
        val prefs = getSharedPreferences("bijoy_kb_prefs", Context.MODE_PRIVATE)
        rowHeightDp = prefs.getInt("row_height_dp", 46).coerceIn(minRowHeightDp, maxRowHeightDp)
        keyTextSp = (13f + ((rowHeightDp - minRowHeightDp) / 6f)).coerceIn(13f, 19f)

        val savedClips = prefs.getStringSet("saved_clips", emptySet()) ?: emptySet()
        savedClips.forEach { raw ->
            val isPinned = raw.startsWith("1|")
            val content = if (raw.startsWith("1|") || raw.startsWith("0|")) raw.drop(2) else raw
            if (content.isNotEmpty()) {
                clipboardItems.add(ClipEntry(content, isPinned))
            }
        }
        sortClipboardItems()
    }

    private fun savePrefs() {
        val prefs = getSharedPreferences("bijoy_kb_prefs", Context.MODE_PRIVATE)
        val encoded = clipboardItems.take(25).map { entry ->
            val prefix = if (entry.pinned) "1|" else "0|"
            prefix + entry.text
        }.toSet()
        prefs.edit()
            .putInt("row_height_dp", rowHeightDp)
            .putStringSet("saved_clips", encoded)
            .apply()
    }

    private fun sortClipboardItems() {
        val pinnedList = clipboardItems.filter { it.pinned }
        val normalList = clipboardItems.filter { !it.pinned }
        clipboardItems.clear()
        clipboardItems.addAll(pinnedList)
        clipboardItems.addAll(normalList)
    }

    private fun buildModifierMetaState(ctrl: Boolean, alt: Boolean, shift: Boolean): Int {
        var meta = 0
        if (ctrl) {
            meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        }
        if (alt) {
            meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        }
        if (shift) {
            meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        }
        return meta
    }

    // ফিজিক্যাল কিবোর্ডের মতো metaState সহ KeyEvent পাঠানো
    private fun sendPhysicalStyleKeyEvent(keyCode: Int, ctrl: Boolean, alt: Boolean, shift: Boolean): Boolean {
        val ic = currentInputConnection ?: return false
        val now = SystemClock.uptimeMillis()
        val meta = buildModifierMetaState(ctrl = ctrl, alt = alt, shift = shift)

        val downEvent = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_DOWN,
            keyCode,
            0,
            meta,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            KeyEvent.FLAG_FROM_SYSTEM
        )
        val upEvent = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_UP,
            keyCode,
            0,
            meta,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            KeyEvent.FLAG_FROM_SYSTEM
        )

        val dOk = ic.sendKeyEvent(downEvent)
        val uOk = ic.sendKeyEvent(upEvent)
        return dOk || uOk
    }

    private fun clearModifiersAndRender() {
        val hadModifier = isCtrlOn || isAltOn || isShiftOn
        isCtrlOn = false
        isAltOn = false
        isShiftOn = false
        if (hadModifier) {
            renderKeyboard()
        }
    }

    private fun openCountDialog() {
        isSettingsOpen = true
        activeSettingsTab = "count"
        renderFloatingSettings()
    }

    private fun handleModifierCombo(
        keyCode: Int,
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean,
        fromSoftwareKey: Boolean
    ): Boolean {
        // Ctrl + Alt + B -> ল্যাঙ্গুয়েজ চেঞ্জ
        if (ctrlActive && altActive && keyCode == KeyEvent.KEYCODE_B) {
            toggleLanguageMode()
            clearModifiersAndRender()
            return true
        }

        // Alt + C -> কাউন্ট ডায়ালগ বক্স
        if (altActive && !ctrlActive && keyCode == KeyEvent.KEYCODE_C) {
            openCountDialog()
            clearModifiersAndRender()
            return true
        }

        // Ctrl + Space -> ল্যাঙ্গুয়েজ চেঞ্জ
        if (ctrlActive && !altActive && keyCode == KeyEvent.KEYCODE_SPACE) {
            toggleLanguageMode()
            clearModifiersAndRender()
            return true
        }

        if (ctrlActive && !altActive) {
            when (keyCode) {
                KeyEvent.KEYCODE_A -> {
                    performSelectAll()
                    clearModifiersAndRender()
                    return true
                }
                KeyEvent.KEYCODE_C -> {
                    performCopy()
                    clearModifiersAndRender()
                    return true
                }
                KeyEvent.KEYCODE_V -> {
                    performPaste()
                    clearModifiersAndRender()
                    return true
                }
                KeyEvent.KEYCODE_X -> {
                    performCut()
                    clearModifiersAndRender()
                    return true
                }
            }
        }

        // সফটওয়্যার কিবোর্ডে Ctrl বা Alt অন থাকলে অন্য কি-এর জন্য ফিজিক্যাল কিবোর্ডের মতো metaState সহ KeyEvent পাঠান
        if (fromSoftwareKey && (ctrlActive || altActive)) {
            val sent = sendPhysicalStyleKeyEvent(
                keyCode = keyCode,
                ctrl = ctrlActive,
                alt = altActive,
                shift = shiftActive
            )
            clearModifiersAndRender()
            return sent
        }

        return false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        val ctrlActive = event.isCtrlPressed || isCtrlOn
        val altActive = event.isAltPressed || isAltOn
        val shiftActive = event.isShiftPressed || isShiftOn

        if (ctrlActive || altActive) {
            if (handleModifierCombo(
                    keyCode = keyCode,
                    ctrlActive = ctrlActive,
                    altActive = altActive,
                    shiftActive = shiftActive,
                    fromSoftwareKey = false
                )
            ) {
                return true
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
            isAltOn ||
            event.isMetaPressed
        ) {
            return super.onKeyDown(keyCode, event)
        }

        if (!isBijoyMode) {
            return super.onKeyDown(keyCode, event)
        }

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

    private fun toggleLanguageMode() {
        isBijoyMode = !isBijoyMode
        isSymbolMode = false
        resetBijoyComposer()
        renderKeyboard()
        val modeMsg = if (isBijoyMode) "বিজয় বাংলা" else "English"
        Toast.makeText(this, modeMsg, Toast.LENGTH_SHORT).show()
    }

    private fun showKeyboardSwitcher() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        if (imm != null) {
            imm.showInputMethodPicker()
        } else {
            toggleLanguageMode()
        }
    }

    private fun openFacebookProfile() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(facebookUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, facebookUrl, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderKeyboard() {
        val h = dp(rowHeightDp)
        val numberRowHeight = ((h * 2) / 3).coerceAtLeast(dp(24))

        listOf(row1, row2, row3, row4).forEach { row ->
            row.layoutParams?.let { lp ->
                if (lp.height != h) {
                    lp.height = h
                    row.layoutParams = lp
                }
            }
            row.removeAllViews()
        }

        rowNumbers.layoutParams?.let { lp ->
            if (lp.height != numberRowHeight) {
                lp.height = numberRowHeight
                rowNumbers.layoutParams = lp
            }
        }
        rowNumbers.removeAllViews()

        val numbers = if (isBijoyMode) bnNumbers else enNumbers
        numbers.forEach { key ->
            rowNumbers.addView(createKeyButton(key, 1f, isSpecial = false, isNumberRow = true) {
                handleOnScreenKey(key)
            })
        }

        if (isSymbolMode) {
            val sRow1 = if (isShiftOn) symShiftRow1 else symRow1
            val sRow2 = if (isShiftOn) symShiftRow2 else symRow2
            val sRow3 = if (isShiftOn) symShiftRow3 else symRow3

            sRow1.forEach { key ->
                row1.addView(createKeyButton(key, 1f, isSpecial = false) {
                    commitText(key)
                })
            }

            row2.addView(createKeyButton("⚙", 0.95f, isSpecial = true, isActive = isSettingsOpen) {
                toggleFloatingSettings()
            })
            sRow2.forEach { key ->
                row2.addView(createKeyButton(key, 1f, isSpecial = false) {
                    commitText(key)
                })
            }
            if (isBijoyMode) {
                row2.addView(createKeyButton("ৎ", 0.95f, isSpecial = true) {
                    handleOnScreenKey("ৎ")
                })
            }

            row3.addView(createKeyButton("⇧", 1.2f, isSpecial = true, isActive = isShiftOn) {
                isShiftOn = !isShiftOn
                renderKeyboard()
            })
            sRow3.forEach { key ->
                row3.addView(createKeyButton(key, 1f, isSpecial = false) {
                    commitText(key)
                })
            }
            row3.addView(createRepeatingBackspaceButton("⌫", 1.25f))
        } else {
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

            row2.addView(createKeyButton("⚙", 0.95f, isSpecial = true, isActive = isSettingsOpen) {
                toggleFloatingSettings()
            })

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

            if (isBijoyMode) {
                val khondoLabel = if (isShiftOn) "ঃ" else "ৎ"
                row2.addView(createKeyButton(khondoLabel, 0.95f, isSpecial = true) {
                    handleOnScreenKey(khondoLabel)
                    autoDisableShift()
                })
            }

            row3.addView(createKeyButton("⇧", 1.2f, isSpecial = true, isActive = isShiftOn) {
                isShiftOn = !isShiftOn
                renderKeyboard()
            })

            val keys3 = when {
                !isBijoyMode -> if (isShiftOn) enRow3.map { it.uppercase() } else enRow3
                isShiftOn -> bnShiftRow3
                else -> bnRow3
            }
            keys3.forEach { key ->
                val lower = key.lowercase()
                when (lower) {
                    "c" -> {
                        // সাধারণ ট্যাপে 'C' উঠবে, কয়েক সেকেন্ড ধরে রাখলে (800ms) কপি হবে
                        row3.addView(createLongPressKeyButton(
                            label = key,
                            weight = 1f,
                            isSpecial = false,
                            longPressDurationMs = 800L,
                            onShortTap = {
                                handleOnScreenKey(key)
                                autoDisableShift()
                            },
                            onLongPress = {
                                if (!isCtrlOn && !isAltOn) {
                                    performCopy()
                                    autoDisableShift()
                                } else {
                                    handleOnScreenKey(key)
                                }
                            }
                        ))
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

            row3.addView(createRepeatingBackspaceButton("⌫", 1.25f))
        }

        // Ctrl বাটন এবং তার ঠিক পাশেই Alt বাটন
        row4.addView(createKeyButton("Ctrl", 1.0f, isSpecial = true, isActive = isCtrlOn) {
            isCtrlOn = !isCtrlOn
            renderKeyboard()
        })

        row4.addView(createKeyButton("Alt", 1.0f, isSpecial = true, isActive = isAltOn) {
            isAltOn = !isAltOn
            renderKeyboard()
        })

        val symBtnLabel = if (isSymbolMode) "কAঅ" else "?123"
        row4.addView(createKeyButton(symBtnLabel, 1.1f, isSpecial = true, isActive = isSymbolMode) {
            isSymbolMode = !isSymbolMode
            isShiftOn = false
            renderKeyboard()
        })

        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা ⇄" else "English ⇄"
        row4.addView(createSwipeSpaceButton(spaceLabel, 3.65f))

        row4.addView(createKeyButton(",", 0.9f, isSpecial = true) {
            resetBijoyComposer()
            commitText(",")
        })

        val rightSymbol = if (isBijoyMode) "।" else "."
        row4.addView(createKeyButton(rightSymbol, 0.9f, isSpecial = true) {
            handleOnScreenKey(rightSymbol)
        })

        row4.addView(createKeyButton("↵", 1.25f, isSpecial = true) {
            resetBijoyComposer()
            handleEnter()
        })

        if (isSettingsOpen) {
            renderFloatingSettings()
        }
    }

    private fun toggleFloatingSettings() {
        isSettingsOpen = !isSettingsOpen
        val card = floatingSettingsCard ?: return
        if (isSettingsOpen) {
            if (activeSettingsTab == "count") {
                activeSettingsTab = "clipboard"
            }
            syncSystemClipboard()
            card.visibility = View.VISIBLE
            renderFloatingSettings()
        } else {
            card.visibility = View.GONE
        }
    }

    private fun renderFloatingSettings() {
        val card = floatingSettingsCard ?: return
        if (!isSettingsOpen) {
            card.visibility = View.GONE
            return
        }
        card.visibility = View.VISIBLE
        card.removeAllViews()

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(28)
            ).apply {
                bottomMargin = dp(4)
            }
        }

        val headlineTv = TextView(this).apply {
            text = "DEVELOPED🛠️ BY RAHMOTULLAH, CST-6,RU👉"
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3.1f).apply {
                rightMargin = dp(3)
            }
        }

        // অরিজিনাল ফেসবুক লোগোর স্টাইলে বোল্ড সবুজ 'f'
        val fbGreen = Color.parseColor("#16A34A")
        val fbSpannable = SpannableString("f").apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(fbGreen), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(URLSpan(facebookUrl), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val circleSize = dp(26)
        val fbCircleBtn = createRoundedButton(
            label = fbSpannable,
            bgColor = Color.WHITE,
            pressedBgColor = Color.parseColor("#F0FDF4"),
            txtColor = fbGreen,
            textSp = 15.5f,
            radiusDp = 999,
            padH = 0,
            padV = 0,
            strokeColor = Color.parseColor("#86EFAC"),
            strokeWidthDp = 1
        ).apply {
            layoutParams = LinearLayout.LayoutParams(circleSize, circleSize).apply {
                rightMargin = dp(3)
            }
            setOnClickListener { openFacebookProfile() }
        }

        val closeBtn = createRoundedButton(
            label = "✕",
            bgColor = Color.parseColor("#DC2626"),
            pressedBgColor = Color.parseColor("#EF4444"),
            txtColor = Color.WHITE,
            textSp = 11f,
            radiusDp = 8,
            padH = 0,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.5f)
            setOnClickListener {
                isSettingsOpen = false
                card.visibility = View.GONE
            }
        }

        headerRow.addView(headlineTv)
        headerRow.addView(fbCircleBtn)
        headerRow.addView(closeBtn)
        card.addView(headerRow)

        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(26)
            ).apply {
                bottomMargin = dp(4)
            }
        }

        val clipBtn = createRoundedButton(
            label = "ক্লিপবোর্ড (${clipboardItems.size})",
            bgColor = if (activeSettingsTab == "clipboard") Color.parseColor("#16A34A") else Color.parseColor("#D1D5DB"),
            pressedBgColor = if (activeSettingsTab == "clipboard") Color.parseColor("#22C55E") else Color.parseColor("#E5E7EB"),
            txtColor = if (activeSettingsTab == "clipboard") Color.WHITE else Color.parseColor("#111827"),
            textSp = 10f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.15f).apply {
                rightMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "clipboard"
                syncSystemClipboard()
                renderFloatingSettings()
            }
        }

        val sizeBtn = createRoundedButton(
            label = "সাইজ (${rowHeightDp})",
            bgColor = if (activeSettingsTab == "size") Color.parseColor("#16A34A") else Color.parseColor("#D1D5DB"),
            pressedBgColor = if (activeSettingsTab == "size") Color.parseColor("#22C55E") else Color.parseColor("#E5E7EB"),
            txtColor = if (activeSettingsTab == "size") Color.WHITE else Color.parseColor("#111827"),
            textSp = 10f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "size"
                renderFloatingSettings()
            }
        }

        // সেটিংস ডায়ালগ বক্সে কিবোর্ড সিলেক্ট বাটন
        val switchKbBtn = createRoundedButton(
            label = "⌨ চেন্জ",
            bgColor = Color.parseColor("#2563EB"),
            pressedBgColor = Color.parseColor("#3B82F6"),
            txtColor = Color.WHITE,
            textSp = 10f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f).apply {
                leftMargin = dp(2)
            }
            setOnClickListener {
                showKeyboardSwitcher()
            }
        }

        tabRow.addView(clipBtn)
        tabRow.addView(sizeBtn)
        tabRow.addView(switchKbBtn)
        card.addView(tabRow)

        if (activeSettingsTab == "count") {
            val ic = currentInputConnection
            val selectedText = ic?.getSelectedText(0)?.toString()
            val textToCount = if (!selectedText.isNullOrEmpty()) {
                selectedText
            } else {
                val before = ic?.getTextBeforeCursor(10000, 0)?.toString() ?: ""
                val after = ic?.getTextAfterCursor(10000, 0)?.toString() ?: ""
                before + after
            }

            val totalChars = textToCount.length
            val noSpaceChars = textToCount.replace("\\s".toRegex(), "").length
            val wordCount = if (textToCount.trim().isEmpty()) {
                0
            } else {
                textToCount.trim().split("\\s+".toRegex()).size
            }
            val sourceLabel = if (!selectedText.isNullOrEmpty()) "সিলেক্টেড টেক্সট" else "সম্পূর্ণ ইনপুট"

            val countBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), Color.parseColor("#D1D5DB"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }

            val countTv = TextView(this).apply {
                text = "কাউন্ট ($sourceLabel)\n\n" +
                    "শব্দ (Words): $wordCount\n" +
                    "অক্ষর (Chars): $totalChars\n" +
                    "স্পেস ছাড়া: $noSpaceChars\n\n" +
                    "শর্টকাট: Alt + C"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
            }

            countBox.addView(countTv)
            card.addView(countBox)
        } else if (activeSettingsTab == "size") {
            val arrowRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(68)
                )
            }

            val downArrowBtn = createRoundedButton(
                label = "▼ ছোট",
                bgColor = Color.parseColor("#2563EB"),
                pressedBgColor = Color.parseColor("#3B82F6"),
                txtColor = Color.WHITE,
                textSp = 12f,
                radiusDp = 9,
                padH = 4,
                padV = 0
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    rightMargin = dp(4)
                }
                setOnClickListener {
                    if (rowHeightDp > minRowHeightDp) {
                        rowHeightDp = (rowHeightDp - 4).coerceAtLeast(minRowHeightDp)
                        keyTextSp = (13f + ((rowHeightDp - minRowHeightDp) / 6f)).coerceIn(13f, 19f)
                        savePrefs()
                        renderKeyboard()
                    }
                }
            }

            val statusTv = TextView(this).apply {
                text = "${rowHeightDp}dp"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f)
            }

            val upArrowBtn = createRoundedButton(
                label = "▲ বড়",
                bgColor = Color.parseColor("#2563EB"),
                pressedBgColor = Color.parseColor("#3B82F6"),
                txtColor = Color.WHITE,
                textSp = 12f,
                radiusDp = 9,
                padH = 4,
                padV = 0
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    leftMargin = dp(4)
                }
                setOnClickListener {
                    if (rowHeightDp < maxRowHeightDp) {
                        rowHeightDp = (rowHeightDp + 4).coerceAtMost(maxRowHeightDp)
                        keyTextSp = (13f + ((rowHeightDp - minRowHeightDp) / 6f)).coerceIn(13f, 19f)
                        savePrefs()
                        renderKeyboard()
                    }
                }
            }

            arrowRow.addView(downArrowBtn)
            arrowRow.addView(statusTv)
            arrowRow.addView(upArrowBtn)
            card.addView(arrowRow)
        } else {
            if (clipboardItems.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = "ক্লিপবোর্ড খালি। C ধরে রাখলে কপি বা V ধরে রাখলে পেস্ট হবে।"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(Color.parseColor("#374151"))
                    setPadding(dp(2), dp(6), dp(2), dp(4))
                }
                card.addView(emptyTv)
            } else {
                val scrollView = ScrollView(this).apply {
                    isVerticalScrollBarEnabled = true
                    isScrollbarFadingEnabled = false
                    overScrollMode = View.OVER_SCROLL_ALWAYS
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                }

                val listContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }

                clipboardItems.forEach { entry ->
                    val rowBox = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(28)
                        ).apply {
                            bottomMargin = dp(3)
                        }
                    }

                    val prefix = if (entry.pinned) "📌 " else ""
                    val pasteItemBtn = createRoundedButton(
                        label = prefix + entry.text.replace("\n", " "),
                        bgColor = if (entry.pinned) Color.parseColor("#FEF3C7") else Color.WHITE,
                        pressedBgColor = if (entry.pinned) Color.parseColor("#FDE68A") else Color.parseColor("#E5E7EB"),
                        txtColor = Color.parseColor("#111827"),
                        textSp = 11f,
                        radiusDp = 8,
                        padH = 5,
                        padV = 0
                    ).apply {
                        maxLines = 1
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 2.8f).apply {
                            rightMargin = dp(2)
                        }
                        setOnClickListener {
                            commitText(entry.text)
                        }
                    }

                    val pinBtn = createRoundedButton(
                        label = if (entry.pinned) "📌" else "📍",
                        bgColor = if (entry.pinned) Color.parseColor("#F59E0B") else Color.parseColor("#E5E7EB"),
                        pressedBgColor = if (entry.pinned) Color.parseColor("#FBBF24") else Color.parseColor("#D1D5DB"),
                        txtColor = Color.parseColor("#111827"),
                        textSp = 10f,
                        radiusDp = 8,
                        padH = 0,
                        padV = 0
                    ).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.55f).apply {
                            rightMargin = dp(2)
                        }
                        setOnClickListener {
                            val targetIdx = clipboardItems.indexOf(entry)
                            if (targetIdx >= 0) {
                                clipboardItems[targetIdx] = entry.copy(pinned = !entry.pinned)
                                sortClipboardItems()
                                savePrefs()
                                renderFloatingSettings()
                            }
                        }
                    }

                    val delBtn = createRoundedButton(
                        label = "🗑",
                        bgColor = Color.parseColor("#DC2626"),
                        pressedBgColor = Color.parseColor("#EF4444"),
                        txtColor = Color.WHITE,
                        textSp = 10f,
                        radiusDp = 8,
                        padH = 0,
                        padV = 0
                    ).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.55f)
                        setOnClickListener {
                            clipboardItems.remove(entry)
                            savePrefs()
                            renderFloatingSettings()
                        }
                    }

                    rowBox.addView(pasteItemBtn)
                    rowBox.addView(pinBtn)
                    rowBox.addView(delBtn)
                    listContainer.addView(rowBox)
                }

                scrollView.addView(listContainer)
                card.addView(scrollView)
            }
        }
    }

    private fun createSwipeSpaceButton(label: String, weight: Float): Button {
        val btn = createKeyButton(label, weight, isSpecial = false, isActive = false, onClick = {})
        val swipeThreshold = dp(36).toFloat()
        var downX = 0f
        var swipeSwitched = false

        val drawable = createKeyStateDrawable(
            normalBgColor = Color.WHITE,
            pressedBgColor = Color.parseColor("#E5E7EB"),
            radiusDp = 4
        )
        btn.background = drawable

        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    swipeSwitched = false
                    v.isPressed = true
                    drawable.setPressed(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swipeSwitched && abs(event.x - downX) >= swipeThreshold) {
                        swipeSwitched = true
                        toggleLanguageMode()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    drawable.setPressed(false)
                    if (!swipeSwitched) {
                        if (isCtrlOn || isAltOn) {
                            handleModifierCombo(
                                keyCode = KeyEvent.KEYCODE_SPACE,
                                ctrlActive = isCtrlOn,
                                altActive = isAltOn,
                                shiftActive = isShiftOn,
                                fromSoftwareKey = true
                            )
                        } else {
                            resetBijoyComposer()
                            commitText(" ")
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    drawable.setPressed(false)
                    true
                }
                else -> false
            }
        }
        return btn
    }

    private fun createRepeatingBackspaceButton(label: String, weight: Float): Button {
        val normalBg = Color.parseColor("#9CA3AF")
        val pressedBg = Color.parseColor("#B4BCC8")
        val btn = createKeyButton(label, weight, isSpecial = true, isActive = false, onClick = {})
        val handler = Handler(Looper.getMainLooper())
        var isHeld = false

        val drawable = createKeyStateDrawable(
            normalBgColor = normalBg,
            pressedBgColor = pressedBg,
            radiusDp = 4
        )
        btn.background = drawable

        val repeatRunnable = object : Runnable {
            override fun run() {
                if (!isHeld) return
                handleBackspace()
                handler.postDelayed(this, 65L)
            }
        }

        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isCtrlOn || isAltOn) {
                        v.isPressed = true
                        drawable.setPressed(true)
                        handleModifierCombo(
                            keyCode = KeyEvent.KEYCODE_DEL,
                            ctrlActive = isCtrlOn,
                            altActive = isAltOn,
                            shiftActive = isShiftOn,
                            fromSoftwareKey = true
                        )
                        return@setOnTouchListener true
                    }
                    isHeld = true
                    v.isPressed = true
                    drawable.setPressed(true)
                    handleBackspace()
                    handler.postDelayed(repeatRunnable, 360L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isHeld = false
                    v.isPressed = false
                    drawable.setPressed(false)
                    handler.removeCallbacks(repeatRunnable)
                    true
                }
                else -> false
            }
        }
        return btn
    }

    private fun performSelectAll() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val selected = ic.getSelectedText(0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
        val totalLength = before.length + selected.length + after.length

        if (totalLength > 0) {
            ic.setSelection(0, totalLength)
            Toast.makeText(this, "সব সিলেক্ট হয়েছে", Toast.LENGTH_SHORT).show()
        } else {
            ic.performContextMenuAction(android.R.id.selectAll)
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
            ?: clipboardItems.firstOrNull()?.text

        if (!clipText.isNullOrEmpty()) {
            addClipboardItem(clipText)
            commitText(clipText)
        }
    }

    private fun syncSystemClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrEmpty() && clipboardItems.none { it.text == text }) {
            clipboardItems.add(ClipEntry(text, pinned = false))
            sortClipboardItems()
            savePrefs()
        }
    }

    private fun addClipboardItem(text: String) {
        val existing = clipboardItems.find { it.text == text }
        val wasPinned = existing?.pinned ?: false
        clipboardItems.removeAll { it.text == text }
        clipboardItems.add(ClipEntry(text, pinned = wasPinned))
        if (clipboardItems.size > 25) {
            val removableIndex = clipboardItems.indexOfLast { !it.pinned }
            if (removableIndex >= 0) {
                clipboardItems.removeAt(removableIndex)
            }
        }
        sortClipboardItems()
        savePrefs()
    }

    private fun labelToKeyCode(label: String): Int? {
        return when (label.lowercase()) {
            "q", "ঙ", "ং" -> KeyEvent.KEYCODE_Q
            "w", "য", "য়" -> KeyEvent.KEYCODE_W
            "e", "ড", "ঢ" -> KeyEvent.KEYCODE_E
            "r", "প", "ফ" -> KeyEvent.KEYCODE_R
            "t", "ট", "ঠ" -> KeyEvent.KEYCODE_T
            "y", "চ", "ছ" -> KeyEvent.KEYCODE_Y
            "u", "জ", "ঝ" -> KeyEvent.KEYCODE_U
            "i", "হ", "ঞ" -> KeyEvent.KEYCODE_I
            "o", "গ", "ঘ" -> KeyEvent.KEYCODE_O
            "p", "ড়", "ঢ়" -> KeyEvent.KEYCODE_P
            "a", "ৃ", "র্" -> KeyEvent.KEYCODE_A
            "s", "ু", "ূ" -> KeyEvent.KEYCODE_S
            "d", "ি", "ী" -> KeyEvent.KEYCODE_D
            "f", "া", "অ" -> KeyEvent.KEYCODE_F
            "g", "্", "।" -> KeyEvent.KEYCODE_G
            "h", "ব", "ভ" -> KeyEvent.KEYCODE_H
            "j", "ক", "খ" -> KeyEvent.KEYCODE_J
            "k", "ত", "থ" -> KeyEvent.KEYCODE_K
            "l", "দ", "ধ" -> KeyEvent.KEYCODE_L
            "z", "্র", "্য" -> KeyEvent.KEYCODE_Z
            "x", "ও", "ৗ" -> KeyEvent.KEYCODE_X
            "c", "ে", "ৈ" -> KeyEvent.KEYCODE_C
            "v", "র", "ল" -> KeyEvent.KEYCODE_V
            "b", "ন", "ণ" -> KeyEvent.KEYCODE_B
            "n", "স", "ষ" -> KeyEvent.KEYCODE_N
            "m", "ম", "শ" -> KeyEvent.KEYCODE_M
            "0", "০" -> KeyEvent.KEYCODE_0
            "1", "১" -> KeyEvent.KEYCODE_1
            "2", "২" -> KeyEvent.KEYCODE_2
            "3", "৩" -> KeyEvent.KEYCODE_3
            "4", "৪" -> KeyEvent.KEYCODE_4
            "5", "৫" -> KeyEvent.KEYCODE_5
            "6", "৬" -> KeyEvent.KEYCODE_6
            "7", "৭" -> KeyEvent.KEYCODE_7
            "8", "৮" -> KeyEvent.KEYCODE_8
            "9", "৯" -> KeyEvent.KEYCODE_9
            " " -> KeyEvent.KEYCODE_SPACE
            else -> null
        }
    }

    private fun handleOnScreenKey(label: String) {
        if (isCtrlOn || isAltOn) {
            val mappedKeyCode = labelToKeyCode(label)
            if (mappedKeyCode != null) {
                if (handleModifierCombo(
                        keyCode = mappedKeyCode,
                        ctrlActive = isCtrlOn,
                        altActive = isAltOn,
                        shiftActive = isShiftOn,
                        fromSoftwareKey = true
                    )
                ) {
                    return
                }
            } else {
                clearModifiersAndRender()
            }
        }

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

        val before = ic.getTextBeforeCursor(8, 0)?.toString() ?: ""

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
                commitText(sworoborno)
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
            if (before.isNotEmpty()) {
                val lastChar = before.last().toString()
                val rest = before.dropLast(1)
                if (lastChar in postKarsAndModifiers && rest.isNotEmpty()) {
                    val targetChar = rest.last().toString()
                    ic.deleteSurroundingText(2, 0)
                    commitText("র্" + targetChar + lastChar)
                } else {
                    ic.deleteSurroundingText(1, 0)
                    commitText("র্" + lastChar)
                }
            }
            return true
        }

        if (pendingKar.isNotEmpty()) {
            val kar = pendingKar
            pendingKar = ""
            commitText(mapped + kar)
            return true
        }

        if (mapped.startsWith(virama)) {
            val lastChar = if (before.isNotEmpty()) before.last().toString() else ""
            if (lastChar in setOf("ে", "ি", "ৈ", "ৗ", "ো", "ৌ")) {
                ic.deleteSurroundingText(1, 0)
                commitText(mapped + lastChar)
            } else {
                commitText(mapped)
            }
            return true
        }

        val lastChar = if (before.isNotEmpty()) before.last().toString() else ""
        if (lastChar == "ে" && mapped == "া") {
            ic.deleteSurroundingText(1, 0)
            commitText("ো")
            return true
        }
        if (lastChar == "ে" && mapped == "ৗ") {
            ic.deleteSurroundingText(1, 0)
            commitText("ৌ")
            return true
        }

        commitText(mapped)
        return true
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
        isNumberRow: Boolean = false,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, keyTextSp)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)

            val normalBg = when {
                isActive -> Color.parseColor("#16A34A")
                isSpecial -> Color.parseColor("#9CA3AF")
                isNumberRow -> Color.parseColor("#DCE2EA")
                else -> Color.WHITE
            }
            val pressedBg = when {
                isActive -> Color.parseColor("#22C55E")
                isSpecial -> Color.parseColor("#B4BCC8")
                isNumberRow -> Color.parseColor("#C7D0DC")
                else -> Color.parseColor("#E8EEF6")
            }
            val txtColor = if (isActive) Color.WHITE else Color.parseColor("#111827")

            setTextColor(txtColor)
            attachPressBlurFeedback(
                view = this,
                normalBgColor = normalBg,
                pressedBgColor = pressedBg,
                radiusDp = 4
            )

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
        val normalBg = if (isSpecial) Color.parseColor("#9CA3AF") else Color.WHITE
        val pressedBg = if (isSpecial) Color.parseColor("#B4BCC8") else Color.parseColor("#E8EEF6")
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

        attachPressBlurFeedback(
            view = btn,
            normalBgColor = normalBg,
            pressedBgColor = pressedBg,
            radiusDp = 4,
            extraTouchListener = { v, event ->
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
                        if (abs(event.x - startX) > touchSlop || abs(event.y - startY) > touchSlop) {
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
        )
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
        if (isCtrlOn || isAltOn) {
            handleModifierCombo(
                keyCode = KeyEvent.KEYCODE_ENTER,
                ctrlActive = isCtrlOn,
                altActive = isAltOn,
                shiftActive = isShiftOn,
                fromSoftwareKey = true
            )
            return
        }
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
