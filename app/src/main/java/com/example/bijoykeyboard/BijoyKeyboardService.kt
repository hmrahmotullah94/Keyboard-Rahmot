package com.rahmot.bijoykeyboard


import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.Intent
import android.content.res.Configuration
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
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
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
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Clipboard history storage. SQLite TEXT can store very large strings without
 * SharedPreferences' per-value/Binder transaction limitations.
 */
private class ClipboardHistoryDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "bijoy_clipboard_history.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE clipboard_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "content TEXT NOT NULL, " +
                "pinned INTEGER NOT NULL DEFAULT 0, " +
                "position INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 schema is intentionally retained; future migrations go here.
    }

    fun readAll(): List<BijoyKeyboardService.ClipEntry> {
        val result = mutableListOf<BijoyKeyboardService.ClipEntry>()
        readableDatabase.rawQuery(
            "SELECT content, pinned FROM clipboard_history ORDER BY position ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(BijoyKeyboardService.ClipEntry(cursor.getString(0), cursor.getInt(1) == 1))
            }
        }
        return result
    }

    fun replaceAll(entries: List<BijoyKeyboardService.ClipEntry>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("clipboard_history", null, null)
            val statement = db.compileStatement(
                "INSERT INTO clipboard_history(content, pinned, position) VALUES(?, ?, ?)"
            )
            entries.forEachIndexed { index, entry ->
                statement.clearBindings()
                statement.bindString(1, entry.text)
                statement.bindLong(2, if (entry.pinned) 1L else 0L)
                statement.bindLong(3, index.toLong())
                statement.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}



class BijoyKeyboardService : InputMethodService() {

    data class ClipEntry(
        val text: String,
        val pinned: Boolean = false
    )

    private data class LightThemePalette(
        val id: String,
        val title: String,
        val keyboardBg: Int,
        val keyNormal: Int,
        val keyPressed: Int,
        val numberKeyNormal: Int,
        val numberKeyPressed: Int,
        val specialKeyNormal: Int,
        val specialKeyPressed: Int,
        val activeKeyBg: Int,
        val activeKeyPressed: Int,
        val keyText: Int,
        val activeKeyText: Int,
        val dialogBg: Int,
        val dialogBorder: Int,
        val dialogSurface: Int,
        val dialogText: Int,
        val previewBg: Int,
        val previewShadow: Int,
        val previewBorder: Int
    )

    private val lightThemes: List<LightThemePalette> = listOf(
        LightThemePalette(
            id = "snow_bright",
            title = "স্নো ব্রাইট (উজ্জ্বল সাদা)",
            keyboardBg = Color.parseColor("#E5E7EB"),
            keyNormal = Color.parseColor("#FFFFFF"),
            keyPressed = Color.parseColor("#EFF6FF"),
            numberKeyNormal = Color.parseColor("#F3F4F6"),
            numberKeyPressed = Color.parseColor("#DBEAFE"),
            specialKeyNormal = Color.parseColor("#D1D5DB"),
            specialKeyPressed = Color.parseColor("#E5E7EB"),
            activeKeyBg = Color.parseColor("#16A34A"),
            activeKeyPressed = Color.parseColor("#22C55E"),
            keyText = Color.parseColor("#111827"),
            activeKeyText = Color.WHITE,
            dialogBg = Color.parseColor("#FFFFFF"),
            dialogBorder = Color.parseColor("#CBD5E1"),
            dialogSurface = Color.parseColor("#F8FAFC"),
            dialogText = Color.parseColor("#0F172A"),
            previewBg = Color.parseColor("#FFFFFF"),
            previewShadow = Color.parseColor("#553B82F6"),
            previewBorder = Color.parseColor("#93C5FD")
        ),
        LightThemePalette(
            id = "mint_light",
            title = "মিন্ট হালকা (সবুজ আভা)",
            keyboardBg = Color.parseColor("#DCFCE7"),
            keyNormal = Color.parseColor("#F0FDF4"),
            keyPressed = Color.parseColor("#DCFCE7"),
            numberKeyNormal = Color.parseColor("#E6F9ED"),
            numberKeyPressed = Color.parseColor("#BBF7D0"),
            specialKeyNormal = Color.parseColor("#BBF7D0"),
            specialKeyPressed = Color.parseColor("#86EFAC"),
            activeKeyBg = Color.parseColor("#15803D"),
            activeKeyPressed = Color.parseColor("#16A34A"),
            keyText = Color.parseColor("#052E16"),
            activeKeyText = Color.WHITE,
            dialogBg = Color.parseColor("#F7FEF9"),
            dialogBorder = Color.parseColor("#86EFAC"),
            dialogSurface = Color.parseColor("#ECFDF5"),
            dialogText = Color.parseColor("#064E3B"),
            previewBg = Color.parseColor("#F0FDF4"),
            previewShadow = Color.parseColor("#5522C55E"),
            previewBorder = Color.parseColor("#6EE7B7")
        ),
        LightThemePalette(
            id = "sky_glow",
            title = "স্কাই লাইট (আকাশী হালকা)",
            keyboardBg = Color.parseColor("#E0F2FE"),
            keyNormal = Color.parseColor("#F8FAFC"),
            keyPressed = Color.parseColor("#E0F2FE"),
            numberKeyNormal = Color.parseColor("#EDF7FF"),
            numberKeyPressed = Color.parseColor("#BAE6FD"),
            specialKeyNormal = Color.parseColor("#BAE6FD"),
            specialKeyPressed = Color.parseColor("#7DD3FC"),
            activeKeyBg = Color.parseColor("#0284C7"),
            activeKeyPressed = Color.parseColor("#0EA5E9"),
            keyText = Color.parseColor("#0C4A6E"),
            activeKeyText = Color.WHITE,
            dialogBg = Color.parseColor("#F8FCFF"),
            dialogBorder = Color.parseColor("#7DD3FC"),
            dialogSurface = Color.parseColor("#F0F9FF"),
            dialogText = Color.parseColor("#082F49"),
            previewBg = Color.parseColor("#F0F9FF"),
            previewShadow = Color.parseColor("#550EA5E9"),
            previewBorder = Color.parseColor("#7DD3FC")
        ),
        LightThemePalette(
            id = "peach_sun",
            title = "পিচ সানশাইন (উষ্ণ হালকা)",
            keyboardBg = Color.parseColor("#FEF3C7"),
            keyNormal = Color.parseColor("#FFFBEB"),
            keyPressed = Color.parseColor("#FEF3C7"),
            numberKeyNormal = Color.parseColor("#FFF7ED"),
            numberKeyPressed = Color.parseColor("#FED7AA"),
            specialKeyNormal = Color.parseColor("#FDE68A"),
            specialKeyPressed = Color.parseColor("#FCD34D"),
            activeKeyBg = Color.parseColor("#D97706"),
            activeKeyPressed = Color.parseColor("#F59E0B"),
            keyText = Color.parseColor("#451A03"),
            activeKeyText = Color.WHITE,
            dialogBg = Color.parseColor("#FFFDF7"),
            dialogBorder = Color.parseColor("#FCD34D"),
            dialogSurface = Color.parseColor("#FEF9E7"),
            dialogText = Color.parseColor("#451A03"),
            previewBg = Color.parseColor("#FFFBEB"),
            previewShadow = Color.parseColor("#55F59E0B"),
            previewBorder = Color.parseColor("#FBBF24")
        ),
        LightThemePalette(
            id = "lavender_mist",
            title = "ল্যাভেন্ডার লাইট (সফট পার্পল)",
            keyboardBg = Color.parseColor("#EDE9FE"),
            keyNormal = Color.parseColor("#FAF5FF"),
            keyPressed = Color.parseColor("#F3E8FF"),
            numberKeyNormal = Color.parseColor("#F5F3FF"),
            numberKeyPressed = Color.parseColor("#DDD6FE"),
            specialKeyNormal = Color.parseColor("#DDD6FE"),
            specialKeyPressed = Color.parseColor("#C4B5FD"),
            activeKeyBg = Color.parseColor("#7C3AED"),
            activeKeyPressed = Color.parseColor("#8B5CF6"),
            keyText = Color.parseColor("#2E1065"),
            activeKeyText = Color.WHITE,
            dialogBg = Color.parseColor("#FCFAFF"),
            dialogBorder = Color.parseColor("#C4B5FD"),
            dialogSurface = Color.parseColor("#F5F3FF"),
            dialogText = Color.parseColor("#2E1065"),
            previewBg = Color.parseColor("#FAF5FF"),
            previewShadow = Color.parseColor("#558B5CF6"),
            previewBorder = Color.parseColor("#C4B5FD")
        )
    )

    private var currentTheme: LightThemePalette = lightThemes.first()

    private class KeyPressDrawable(
        private val normalBgColor: Int,
        private val pressedBgColor: Int,
        private val cornerRadiusPx: Float,
        private val glowOffsetPx: Float,
        private val glowBlurRadiusPx: Float,
        private val strokeColor: Int? = null,
        private val strokeWidthPx: Float = 0f,
        private val topRightHintText: String? = null,
        private val topRightHintColor: Int = Color.parseColor("#886B7280"),
        private val topRightHintSizePx: Float = 24f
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
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = topRightHintColor
            textSize = topRightHintSizePx
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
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

            if (!topRightHintText.isNullOrEmpty()) {
                val fm = hintPaint.fontMetrics
                val xPos = rect.right - (cornerRadiusPx + 4f)
                val yPos = rect.top + 3f - fm.ascent
                canvas.drawText(topRightHintText, xPos, yPos, hintPaint)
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
    private val maxClipboardHistory = 20
    private val pasteChunkSize = 2000

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var quickToastView: TextView? = null
    private val hideQuickToastRunnable = Runnable {
        quickToastView?.visibility = View.GONE
    }
    private var pendingPasteRunnable: Runnable? = null
    private var isChunkPasting = false

    private var windowManager: WindowManager? = null
    private var floatingCountWindowView: LinearLayout? = null
    private var floatingCountParams: WindowManager.LayoutParams? = null
    private var floatingCountContentTv: TextView? = null
    private var isFloatingCountOpen = false

    private var wasPhysicalKeyboardActive = false

    private var isBijoyMode = false
    private var isSymbolMode = false
    private var isDialpadMode = false
    private var isShiftOn = false
    private var isShiftLocked = false
    private var lastShiftTapTimeMs = 0L
    private var lastPhysicalShiftPressTimeMs = 0L
    private var isCtrlOn = false
    private var isAltOn = false

    // ফিজিক্যাল কিবোর্ডে Ctrl + Alt ট্র্যাক করার জন্য (কিছু কিবোর্ডে event flag মিস হলে কাজে লাগে)
    private var hardCtrlDown = false
    private var hardAltDown = false
    private var lastShortcutToggleMs = 0L

    private var rowHeightDp = 46
    private var keyTextSp = 16f
    private val minRowHeightDp = 34
    private val maxRowHeightDp = 64

    private var isSettingsOpen = false
    private var activeSettingsTab = "clipboard"
    private var settingsInitialized = false

    private lateinit var settingsHeaderRow: LinearLayout
    private lateinit var settingsHeadlineTv: TextView
    private lateinit var settingsTabRow: LinearLayout
    private lateinit var settingsClipBtn: Button
    private lateinit var settingsSizeBtn: Button
    private lateinit var settingsThemeBtn: Button
    private lateinit var settingsSwitchKbBtn: Button
    private lateinit var settingsBodyFrame: FrameLayout

    private val clipboardItems = mutableListOf<ClipEntry>()
    private var clipboardManager: ClipboardManager? = null
    private var lastClipSignature: String = ""
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        syncSystemClipboard(persistIfAdded = true)
        if (isSettingsOpen && activeSettingsTab == "clipboard") {
            mainHandler.post { renderFloatingSettings() }
        }
    }

    private var gPressed = false
    private var pendingKar: String = ""

    private val preConsonantKars = setOf("ি", "ে", "ৈ")
    private val postKarsAndModifiers = setOf("ে", "ি", "ৈ", "ৗ", "ো", "ৌ", "া", "ী", "ূ", "ু", "ৃ", "়")
    private val virama = "্"

    private fun buildSeparatedFalaAfterRa(falaChar: String, pendingKar: String = ""): String {
        return "\u200D\u09CD$falaChar$pendingKar"
    }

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

        KeyEvent.KEYCODE_1 to ('!' to "!"),
        KeyEvent.KEYCODE_2 to ('@' to "@"),
        KeyEvent.KEYCODE_3 to ('#' to "#"),
        KeyEvent.KEYCODE_4 to ('$' to "$"),
        KeyEvent.KEYCODE_5 to ('%' to "%"),
        KeyEvent.KEYCODE_6 to ('^' to "^"),
        KeyEvent.KEYCODE_7 to ('&' to "ঁ"),
        KeyEvent.KEYCODE_8 to ('*' to "*"),
        KeyEvent.KEYCODE_9 to ('(' to "("),
        KeyEvent.KEYCODE_0 to (')' to ")")

    )

    private var keyboardContainerView: View? = null
    private var rootOverlayFrame: FrameLayout? = null
    private lateinit var rowNumbers: LinearLayout
    private lateinit var row1: LinearLayout
    private lateinit var row2: LinearLayout
    private lateinit var row3: LinearLayout
    private lateinit var row4: LinearLayout
    private var floatingSettingsCard: LinearLayout? = null
    private var keyHoverShadowCard: LinearLayout? = null
    private var keyHoverLabelView: TextView? = null

    private val enNumbers = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val bnNumbers = listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")

    private val bnNumberHoldSymbols = listOf("!", "@", "#", "$", "%", "^", "ঁ", "*", "(", ")")
    private val enNumberHoldSymbols = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")

    private val dialpadTopEmojis = listOf("📞", "💬", "✉", "😊", "📌", "🔍", "✅", "❤️", "👍", "👉")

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

    private fun isPhysicalKeyboardActive(config: Configuration = resources.configuration): Boolean {
        val hasHardKeys = config.keyboard == Configuration.KEYBOARD_QWERTY ||
            config.keyboard == Configuration.KEYBOARD_12KEY
        return hasHardKeys && config.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
    }

    private fun computeKeyboardTotalHeightPx(): Int {
        val h = dp(rowHeightDp)
        val numberRowHeight = ((h * 2) / 3).coerceAtLeast(dp(24))
        return numberRowHeight + (h * 4) + dp(8)
    }

    private fun showQuickToast(message: String, durationMs: Long = 650L) {
        if (isPhysicalKeyboardActive()) {
            try {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
            }
        }
        val tv = quickToastView ?: return
        mainHandler.removeCallbacks(hideQuickToastRunnable)
        tv.text = message
        tv.visibility = View.VISIBLE
        tv.bringToFront()
        mainHandler.postDelayed(hideQuickToastRunnable, durationMs)
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
        wasPhysicalKeyboardActive = isPhysicalKeyboardActive()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(hideQuickToastRunnable)
        pendingPasteRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingPasteRunnable = null
        isChunkPasting = false
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        dismissFloatingCountWindow()
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        val physicalActive = isPhysicalKeyboardActive()
        if (physicalActive) {
            isSettingsOpen = false
            floatingSettingsCard?.visibility = View.GONE
            return false
        }
        return true
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val physicalNow = isPhysicalKeyboardActive(newConfig)
        updateInputViewShown()

        if (wasPhysicalKeyboardActive && !physicalNow) {
            isSettingsOpen = false
            floatingSettingsCard?.visibility = View.GONE
            try {
                requestShowSelf(0)
            } catch (_: Exception) {
            }
        }
        wasPhysicalKeyboardActive = physicalNow

        mainHandler.post {
            if (!physicalNow) {
                renderKeyboard()
                if (isSettingsOpen) {
                    renderFloatingSettings()
                }
            }
            if (isFloatingCountOpen) {
                updateFloatingCountText()
            }
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (!isPhysicalKeyboardActive() && attribute != null && attribute.inputType != EditorInfo.TYPE_NULL) {
            updateInputViewShown()
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateInputViewShown()
        syncSystemClipboard(persistIfAdded = false)
        mainHandler.post {
            renderKeyboard()
            if (isSettingsOpen) {
                renderFloatingSettings()
            } else {
                floatingSettingsCard?.visibility = View.GONE
            }
            if (isFloatingCountOpen) {
                updateFloatingCountText()
            }
        }
    }

    override fun onCreateInputView(): View {
        val inflated = layoutInflater.inflate(R.layout.keyboard_view, null)
        keyboardContainerView = inflated
        rowNumbers = inflated.findViewById(R.id.rowNumbers)
        row1 = inflated.findViewById(R.id.row1)
        row2 = inflated.findViewById(R.id.row2)
        row3 = inflated.findViewById(R.id.row3)
        row4 = inflated.findViewById(R.id.row4)

        loadSavedPrefs()
        syncSystemClipboard(persistIfAdded = false)

        settingsInitialized = false

        val rootFrame = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        rootOverlayFrame = rootFrame
        rootFrame.addView(inflated)

        val pillTv = TextView(this).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(3), dp(10), dp(3))
            elevation = dp(18).toFloat()
            translationZ = dp(18).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC111827"))
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = dp(4)
            }
        }
        quickToastView = pillTv
        rootFrame.addView(pillTv)

        val hoverLabel = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (keyTextSp + 5f).coerceAtMost(24f))
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(currentTheme.keyText)
        }
        keyHoverLabelView = hoverLabel

        val hoverCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            elevation = dp(14).toFloat()
            translationZ = dp(14).toFloat()
            alpha = 0.96f
            background = buildHoverCardDrawable()
            layoutParams = FrameLayout.LayoutParams(dp(44), dp(48))
            addView(hoverLabel)
        }
        keyHoverShadowCard = hoverCard
        rootFrame.addView(hoverCard)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = buildDialogCardDrawable()
            elevation = dp(16).toFloat()
            translationZ = dp(16).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                dp(250),
                (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170))
            ).apply {
                gravity = Gravity.CENTER
            }
        }
        floatingSettingsCard = card
        ensureSettingsCardBuilt()
        rootFrame.addView(card)

        renderKeyboard()
        return rootFrame
    }

    private fun canDrawOverlays(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
    }

    private fun buildCountSummaryText(): String {
        val ic = currentInputConnection
        val selectedText = ic?.getSelectedText(0)?.toString()
        val beforeText = ic?.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val afterText = ic?.getTextAfterCursor(5000, 0)?.toString() ?: ""
        val inputCombined = beforeText + afterText

        val textToCount: String
        val sourceLabel: String
        if (!selectedText.isNullOrEmpty()) {
            textToCount = selectedText
            sourceLabel = "সিলেক্টেড টেক্সট"
        } else if (inputCombined.isNotEmpty()) {
            textToCount = inputCombined
            sourceLabel = "সম্পূর্ণ ইনপুট"
        } else {
            val fallbackClip = clipboardItems.firstOrNull()?.text ?: ""
            textToCount = fallbackClip
            sourceLabel = if (fallbackClip.isNotEmpty()) "সর্বশেষ ক্লিপ" else "ইনপুট খালি"
        }

        val totalChars = textToCount.length
        val noSpaceChars = countNonWhitespaceFast(textToCount)
        val wordCount = countWordsFast(textToCount)

        return "কাউন্ট ($sourceLabel)\n\n" +
            "শব্দ (Words): $wordCount\n" +
            "অক্ষর (Chars): $totalChars\n" +
            "স্পেস ছাড়া: $noSpaceChars\n\n" +
            "শর্টকাট: Alt + C"
    }

    private fun updateFloatingCountText() {
        floatingCountContentTv?.apply {
            text = buildCountSummaryText()
            setTextColor(currentTheme.dialogText)
        }
        floatingCountWindowView?.background = buildDialogCardDrawable()
    }

    private fun dismissFloatingCountWindow() {
        val wm = windowManager
        val view = floatingCountWindowView
        if (wm != null && view != null && view.isAttachedToWindow) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
        floatingCountWindowView = null
        floatingCountParams = null
        floatingCountContentTv = null
        isFloatingCountOpen = false
    }

    private fun dismissAnyOpenDialog(): Boolean {
        var dismissed = false
        if (isFloatingCountOpen || floatingCountWindowView != null) {
            dismissFloatingCountWindow()
            dismissed = true
        }
        if (isSettingsOpen || floatingSettingsCard?.visibility == View.VISIBLE) {
            isSettingsOpen = false
            floatingSettingsCard?.visibility = View.GONE
            if (!isPhysicalKeyboardActive()) {
                renderKeyboard()
            }
            dismissed = true
        }
        return dismissed
    }

    private fun showFloatingCountDialog() {
        if (isFloatingCountOpen && floatingCountWindowView?.isAttachedToWindow == true) {
            updateFloatingCountText()
            return
        }

        if (canDrawOverlays()) {
            val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
            if (wm != null) {
                dismissFloatingCountWindow()

                val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    dp(245),
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(72)
                }

                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = buildDialogCardDrawable()
                    elevation = dp(20).toFloat()
                }

                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(28)
                    ).apply {
                        bottomMargin = dp(6)
                    }
                }

                val titleTv = TextView(this).apply {
                    text = "ফ্লোটিং কাউন্ট (Alt + C)"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(currentTheme.dialogText)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val refreshBtn = createRoundedButton(
                    label = "↻",
                    bgColor = currentTheme.specialKeyNormal,
                    pressedBgColor = currentTheme.specialKeyPressed,
                    txtColor = currentTheme.dialogText,
                    textSp = 11f,
                    radiusDp = 7,
                    padH = 4,
                    padV = 0
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(30), dp(26)).apply {
                        rightMargin = dp(4)
                    }
                    setOnClickListener { updateFloatingCountText() }
                }

                val closeBtn = createRoundedButton(
                    label = "✕",
                    bgColor = Color.parseColor("#DC2626"),
                    pressedBgColor = Color.parseColor("#EF4444"),
                    txtColor = Color.WHITE,
                    textSp = 11f,
                    radiusDp = 7,
                    padH = 4,
                    padV = 0
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(30), dp(26))
                    setOnClickListener { dismissFloatingCountWindow() }
                }

                header.addView(titleTv)
                header.addView(refreshBtn)
                header.addView(closeBtn)

                val bodyBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = GradientDrawable().apply {
                        setColor(currentTheme.dialogSurface)
                        cornerRadius = dp(8).toFloat()
                        setStroke(dp(1), currentTheme.dialogBorder)
                    }
                }

                val contentTv = TextView(this).apply {
                    text = buildCountSummaryText()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(currentTheme.dialogText)
                }
                floatingCountContentTv = contentTv
                bodyBox.addView(contentTv)

                var touchStartX = 0f
                var touchStartY = 0f
                var winStartX = 0
                var winStartY = 0

                val dragListener = View.OnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            touchStartX = event.rawX
                            touchStartY = event.rawY
                            winStartX = params.x
                            winStartY = params.y
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = winStartX + (event.rawX - touchStartX).toInt()
                            params.y = (winStartY + (event.rawY - touchStartY).toInt()).coerceAtLeast(dp(8))
                            if (box.isAttachedToWindow) {
                                wm.updateViewLayout(box, params)
                            }
                            true
                        }
                        else -> false
                    }
                }
                header.setOnTouchListener(dragListener)

                box.addView(header)
                box.addView(bodyBox)

                try {
                    wm.addView(box, params)
                    floatingCountWindowView = box
                    floatingCountParams = params
                    isFloatingCountOpen = true
                    return
                } catch (_: Exception) {
                }
            }
        } else {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
                showQuickToast("ফ্লোটিং ডায়ালগের জন্য Overlay অনুমতি দিন", durationMs = 1400L)
            } catch (_: Exception) {
            }
        }
    }

    private fun activateShiftLock() {
        isShiftLocked = true
        isShiftOn = true
        lastShiftTapTimeMs = 0L
        lastPhysicalShiftPressTimeMs = 0L
        renderKeyboard()
        showQuickToast("Shift Lock চালু")
    }

    private fun handleShiftSingleTap() {
        val now = SystemClock.uptimeMillis()
        if (isShiftLocked || isShiftOn) {
            isShiftOn = false
            isShiftLocked = false
            lastShiftTapTimeMs = 0L
            renderKeyboard()
        } else {
            if (lastShiftTapTimeMs > 0L && (now - lastShiftTapTimeMs) <= 450L) {
                activateShiftLock()
            } else {
                isShiftOn = true
                isShiftLocked = false
                lastShiftTapTimeMs = now
                renderKeyboard()
            }
        }
    }

    private fun createShiftKeyButton(label: String, weight: Float, isActive: Boolean): Button {
        val normalBg = if (isActive) currentTheme.activeKeyBg else currentTheme.specialKeyNormal
        val pressedBg = if (isActive) currentTheme.activeKeyPressed else currentTheme.specialKeyPressed
        val txtColor = if (isActive) currentTheme.activeKeyText else currentTheme.keyText

        val btn = Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, keyTextSp)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            setTextColor(txtColor)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }

        val drawable = createKeyStateDrawable(
            normalBgColor = normalBg,
            pressedBgColor = pressedBg,
            radiusDp = 4
        )
        btn.background = drawable

        val handler = Handler(Looper.getMainLooper())
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val holdDurationMs = 400L
        var holdTriggered = false
        var startX = 0f
        var startY = 0f

        val holdRunnable = Runnable {
            holdTriggered = true
            activateShiftLock()
        }

        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    holdTriggered = false
                    startX = event.x
                    startY = event.y
                    v.isPressed = true
                    drawable.setPressed(true)
                    handler.postDelayed(holdRunnable, holdDurationMs)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - startX) > touchSlop || abs(event.y - startY) > touchSlop) {
                        handler.removeCallbacks(holdRunnable)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    v.isPressed = false
                    drawable.setPressed(false)
                    if (!holdTriggered) {
                        handleShiftSingleTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdRunnable)
                    v.isPressed = false
                    drawable.setPressed(false)
                    true
                }
                else -> false
            }
        }

        return btn
    }

    private fun createSettingsKeyButton(weight: Float): Button {
        val normalBg = if (isSettingsOpen) currentTheme.activeKeyBg else currentTheme.specialKeyNormal
        val pressedBg = if (isSettingsOpen) currentTheme.activeKeyPressed else currentTheme.specialKeyPressed
        val txtColor = if (isSettingsOpen) currentTheme.activeKeyText else currentTheme.keyText

        val btn = Button(this).apply {
            text = "⚙"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, keyTextSp)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            setTextColor(txtColor)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }

        val drawable = createKeyStateDrawable(
            normalBgColor = normalBg,
            pressedBgColor = pressedBg,
            radiusDp = 4
        )
        btn.background = drawable

        val handler = Handler(Looper.getMainLooper())
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val holdDurationMs = 400L
        var holdTriggered = false
        var startX = 0f
        var startY = 0f

        val holdRunnable = Runnable {
            holdTriggered = true
            showKeyboardSwitcher()
        }

        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    holdTriggered = false
                    startX = event.x
                    startY = event.y
                    v.isPressed = true
                    drawable.setPressed(true)
                    handler.postDelayed(holdRunnable, holdDurationMs)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - startX) > touchSlop || abs(event.y - startY) > touchSlop) {
                        handler.removeCallbacks(holdRunnable)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    v.isPressed = false
                    drawable.setPressed(false)
                    if (!holdTriggered) {
                        toggleFloatingSettings()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdRunnable)
                    v.isPressed = false
                    drawable.setPressed(false)
                    true
                }
                else -> false
            }
        }

        return btn
    }

    private fun buildHoverCardDrawable(): GradientDrawable {
        return GradientDrawable().apply {
            setColor(currentTheme.previewBg)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(2), currentTheme.previewBorder)
        }
    }

    private fun buildDialogCardDrawable(): GradientDrawable {
        return GradientDrawable().apply {
            setColor(currentTheme.dialogBg)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(2), currentTheme.dialogBorder)
        }
    }

    private fun showFloatingKeyShadow(anchorView: View, label: String) {
        val root = rootOverlayFrame ?: return
        val card = keyHoverShadowCard ?: return
        val tv = keyHoverLabelView ?: return

        tv.text = label
        tv.setTextColor(currentTheme.keyText)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, (keyTextSp + 5f).coerceAtMost(24f))
        card.background = buildHoverCardDrawable()

        val rootLoc = IntArray(2)
        val viewLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        anchorView.getLocationInWindow(viewLoc)

        val cardW = dp(44)
        val cardH = dp(48)
        val relLeft = (viewLoc[0] - rootLoc[0]) + (anchorView.width / 2) - (cardW / 2) + dp(5)
        val relTop = (viewLoc[1] - rootLoc[1]) - cardH - dp(6)

        val clampedX = relLeft.coerceIn(dp(4), (root.width - cardW - dp(4)).coerceAtLeast(dp(4)))
        val clampedY = relTop.coerceAtLeast(dp(2))

        val lp = (card.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(cardW, cardH)
        lp.width = cardW
        lp.height = cardH
        lp.leftMargin = clampedX
        lp.topMargin = clampedY
        card.layoutParams = lp
        card.visibility = View.VISIBLE
        card.bringToFront()
    }

    private fun hideFloatingKeyShadow() {
        keyHoverShadowCard?.visibility = View.GONE
    }

    private fun createKeyStateDrawable(
        normalBgColor: Int,
        pressedBgColor: Int,
        radiusDp: Int,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 0,
        topRightHintText: String? = null,
        topRightHintColor: Int = Color.parseColor("#886B7280"),
        topRightHintSizePx: Float = 24f
    ): KeyPressDrawable {
        return KeyPressDrawable(
            normalBgColor = normalBgColor,
            pressedBgColor = pressedBgColor,
            cornerRadiusPx = dp(radiusDp).toFloat(),
            glowOffsetPx = dp(4).toFloat(),
            glowBlurRadiusPx = dp(7).toFloat(),
            strokeColor = strokeColor,
            strokeWidthPx = dp(strokeWidthDp).toFloat(),
            topRightHintText = topRightHintText,
            topRightHintColor = topRightHintColor,
            topRightHintSizePx = topRightHintSizePx
        )
    }

    private fun attachPressBlurFeedback(
        view: View,
        normalBgColor: Int,
        pressedBgColor: Int,
        radiusDp: Int,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 0,
        hoverLabel: String? = null,
        topRightHintText: String? = null,
        topRightHintColor: Int = Color.parseColor("#886B7280"),
        topRightHintSizePx: Float = 24f,
        extraTouchListener: ((View, MotionEvent) -> Boolean)? = null
    ) {
        val drawable = createKeyStateDrawable(
            normalBgColor = normalBgColor,
            pressedBgColor = pressedBgColor,
            radiusDp = radiusDp,
            strokeColor = strokeColor,
            strokeWidthDp = strokeWidthDp,
            topRightHintText = topRightHintText,
            topRightHintColor = topRightHintColor,
            topRightHintSizePx = topRightHintSizePx
        )
        view.background = drawable

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    drawable.setPressed(true)
                    if (hoverLabel != null) {
                        showFloatingKeyShadow(v, hoverLabel)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (hoverLabel != null) {
                        showFloatingKeyShadow(v, hoverLabel)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    drawable.setPressed(false)
                    if (hoverLabel != null) {
                        hideFloatingKeyShadow()
                    }
                }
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

    private fun computeFastTextSignature(text: String): String {
        val len = text.length
        if (len == 0) return ""
        val first = text.first().code
        val last = text.last().code
        val mid = text[len / 2].code
        val q1 = text[len / 4].code
        val q3 = text[(len * 3) / 4].code
        return "$len:$first:$q1:$mid:$q3:$last"
    }

    private fun loadSavedPrefs() {
        val prefs = getSharedPreferences("bijoy_kb_prefs", Context.MODE_PRIVATE)
        rowHeightDp = prefs.getInt("row_height_dp", 46).coerceIn(minRowHeightDp, maxRowHeightDp)
        keyTextSp = (13f + ((rowHeightDp - minRowHeightDp) / 6f)).coerceIn(13f, 19f)

        val savedThemeId = prefs.getString("theme_id", lightThemes.first().id)
        currentTheme = lightThemes.find { it.id == savedThemeId } ?: lightThemes.first()

        // SQLite থেকে সম্পূর্ণ ক্লিপবোর্ড ইতিহাস লোড হবে; SharedPreferences-এর পুরোনো ডেটা থাকলে একবার migrate হবে।
        clipboardItems.clear()
        val dbHelper = ClipboardHistoryDb(this)
        val databaseClips = try {
            dbHelper.readAll()
        } catch (_: Exception) {
            emptyList()
        }

        if (databaseClips.isNotEmpty()) {
            clipboardItems.addAll(databaseClips)
        } else {
            val savedClipsList = prefs.getString("saved_clips_ordered", null)
                ?.split("\\u001E")
                ?.filter { it.isNotEmpty() }
                ?: (prefs.getStringSet("saved_clips", emptySet())?.toList() ?: emptyList())

            val unpinnedList = mutableListOf<ClipEntry>()
            val pinnedList = mutableListOf<ClipEntry>()
            savedClipsList.forEach { raw ->
                val isPinned = raw.startsWith("1|")
                val content = if (raw.startsWith("1|") || raw.startsWith("0|")) raw.drop(2) else raw
                if (content.isNotEmpty()) {
                    val entry = ClipEntry(content, isPinned)
                    if (isPinned) {
                        if (pinnedList.none { it.text == content }) pinnedList.add(entry)
                    } else {
                        if (unpinnedList.none { it.text == content }) unpinnedList.add(entry)
                    }
                }
            }
            clipboardItems.addAll(unpinnedList)
            clipboardItems.addAll(pinnedList)
            enforceClipboardOrderAndLimit()
            if (clipboardItems.isNotEmpty()) savePrefs()
        }
        dbHelper.close()
        enforceClipboardOrderAndLimit()
    }

    private fun savePrefs() {
        val snapshotList = clipboardItems.map { it.copy() }
        val heightSnap = rowHeightDp
        val themeSnap = currentTheme.id
        val appCtx = applicationContext

        ioExecutor.execute {
            try {
                val prefs = appCtx.getSharedPreferences("bijoy_kb_prefs", Context.MODE_PRIVATE)
                // সাধারণ সেটিংস SharedPreferences-এ; বড় ক্লিপ SQLite-এ রাখা হয়।
                prefs.edit()
                    .putInt("row_height_dp", heightSnap)
                    .putString("theme_id", themeSnap)
                    .remove("saved_clips_ordered")
                    .remove("saved_clips")
                    .apply()

                ClipboardHistoryDb(appCtx).use { db ->
                    db.replaceAll(snapshotList)
                }
            } catch (_: Exception) {
                // DB write failure হলে অ্যাপের কিবোর্ড যেন বন্ধ না হয়।
            }
        }
    }

    private fun enforceClipboardOrderAndLimit() {
        val unpinned = clipboardItems.filter { !it.pinned }.toMutableList()
        val pinned = clipboardItems.filter { it.pinned }.toMutableList()

        while (unpinned.size + pinned.size > maxClipboardHistory) {
            if (unpinned.isNotEmpty()) {
                unpinned.removeAt(unpinned.lastIndex)
            } else if (pinned.isNotEmpty()) {
                pinned.removeAt(pinned.lastIndex)
            } else {
                break
            }
        }

        clipboardItems.clear()
        clipboardItems.addAll(unpinned)
        clipboardItems.addAll(pinned)
    }

    private fun sortClipboardItems() {
        enforceClipboardOrderAndLimit()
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
        val hadModifier = isCtrlOn || isAltOn || isShiftOn || isShiftLocked
        isCtrlOn = false
        isAltOn = false
        isShiftOn = false
        isShiftLocked = false
        if (hadModifier && !isPhysicalKeyboardActive()) {
            renderKeyboard()
        }
    }

    private fun openCountDialog() {
        showFloatingCountDialog()
    }

    private fun triggerLanguageToggleFromShortcut() {
        val now = SystemClock.uptimeMillis()
        if (now - lastShortcutToggleMs < 180L) return
        lastShortcutToggleMs = now
        toggleLanguageMode()
        clearModifiersAndRender()
    }

    private fun isCtrlPressedEvent(event: KeyEvent): Boolean {
        return event.isCtrlPressed ||
            (event.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_CTRL_LEFT_ON or KeyEvent.META_CTRL_RIGHT_ON)) != 0 ||
            hardCtrlDown ||
            isCtrlOn
    }

    private fun isAltPressedEvent(event: KeyEvent): Boolean {
        return event.isAltPressed ||
            (event.metaState and (KeyEvent.META_ALT_MASK or KeyEvent.META_ALT_LEFT_ON or KeyEvent.META_ALT_RIGHT_ON)) != 0 ||
            hardAltDown ||
            isAltOn
    }

    private fun isShiftPressedEvent(event: KeyEvent): Boolean {
        return event.isShiftPressed ||
            (event.metaState and (KeyEvent.META_SHIFT_MASK or KeyEvent.META_SHIFT_LEFT_ON or KeyEvent.META_SHIFT_RIGHT_ON)) != 0 ||
            isShiftOn ||
            isShiftLocked
    }

    private fun handleModifierCombo(
        keyCode: Int,
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean,
        fromSoftwareKey: Boolean
    ): Boolean {
        // Ctrl + Alt + B অথবা Ctrl + Shift + B দিয়ে বিজয় বাংলা <-> English সুইচ
        if (((ctrlActive && altActive) || (ctrlActive && shiftActive)) && keyCode == KeyEvent.KEYCODE_B) {
            triggerLanguageToggleFromShortcut()
            return true
        }

        if (altActive && !ctrlActive && keyCode == KeyEvent.KEYCODE_C) {
            openCountDialog()
            clearModifiersAndRender()
            return true
        }

        if (ctrlActive && !altActive && keyCode == KeyEvent.KEYCODE_SPACE) {
            triggerLanguageToggleFromShortcut()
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

        if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT || keyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            hardCtrlDown = true
        }
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT || keyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            hardAltDown = true
        }

        // Escape: নিজের Dialog বন্ধ করবে এবং ইভেন্ট অ্যাপে পাঠাবে
if (keyCode == KeyEvent.KEYCODE_ESCAPE) {

    if (event.repeatCount == 0) {
        dismissAnyOpenDialog()
    }

    currentInputConnection?.sendKeyEvent(event)

    // Android-এর default Escape handling বন্ধ রাখবে
    return true
}

        if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            if (event.repeatCount == 0) {
                val now = SystemClock.uptimeMillis()
                if (isShiftLocked) {
                    isShiftLocked = false
                    isShiftOn = false
                    lastPhysicalShiftPressTimeMs = 0L
                    if (!isPhysicalKeyboardActive()) {
                        renderKeyboard()
                    }
                } else if (lastPhysicalShiftPressTimeMs > 0L && (now - lastPhysicalShiftPressTimeMs) <= 450L) {
                    activateShiftLock()
                } else {
                    lastPhysicalShiftPressTimeMs = now
                }
            }
            return super.onKeyDown(keyCode, event)
        }

        val ctrlActive = isCtrlPressedEvent(event)
        val altActive = isAltPressedEvent(event)
        val shiftActive = isShiftPressedEvent(event)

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
            hardAltDown ||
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
            if (isShiftOn && !isShiftLocked) {
                isShiftOn = false
                if (!isPhysicalKeyboardActive()) {
                    renderKeyboard()
                }
            }
            if (handled) return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {

    if (event != null) {
        currentInputConnection?.sendKeyEvent(event)
    }

    return true
}

        if (event != null) {
            val ctrlActive = isCtrlPressedEvent(event)
            val altActive = isAltPressedEvent(event)
            val shiftActive = isShiftPressedEvent(event)
            if (((ctrlActive && altActive) || (ctrlActive && shiftActive)) && keyCode == KeyEvent.KEYCODE_B) {
                triggerLanguageToggleFromShortcut()
                if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT || keyCode == KeyEvent.KEYCODE_CTRL_RIGHT) hardCtrlDown = false
                if (keyCode == KeyEvent.KEYCODE_ALT_LEFT || keyCode == KeyEvent.KEYCODE_ALT_RIGHT) hardAltDown = false
                return true
            }
        }

        if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT || keyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            hardCtrlDown = false
        }
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT || keyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            hardAltDown = false
        }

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
        if (!isPhysicalKeyboardActive()) {
            renderKeyboard()
        }
        val modeMsg = if (isBijoyMode) "বিজয় বাংলা" else "English"
        showQuickToast(modeMsg)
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
            showQuickToast(facebookUrl, durationMs = 1200L)
        }
    }

    private fun renderDialpadKeyboard(h: Int, numberRowHeight: Int) {
        val d0 = if (isBijoyMode) "০" else "0"
        val d1 = if (isBijoyMode) "১" else "1"
        val d2 = if (isBijoyMode) "২" else "2"
        val d3 = if (isBijoyMode) "৩" else "3"
        val d4 = if (isBijoyMode) "৪" else "4"
        val d5 = if (isBijoyMode) "৫" else "5"
        val d6 = if (isBijoyMode) "৬" else "6"
        val d7 = if (isBijoyMode) "৭" else "7"
        val d8 = if (isBijoyMode) "৮" else "8"
        val d9 = if (isBijoyMode) "৯" else "9"
        val dotChar = if (isBijoyMode) "." else "."

        // একদম উপরের লাইনে সংখ্যার বদলে গুরুত্বপূর্ণ ইমোজি + বের হওয়ার বাটন
        rowNumbers.layoutParams?.let { lp ->
            if (lp.height != numberRowHeight) {
                lp.height = numberRowHeight
                rowNumbers.layoutParams = lp
            }
        }
        rowNumbers.addView(
            createKeyButton("123", 1.15f, isSpecial = true, isActive = true, showHover = false) {
                isDialpadMode = false
                renderKeyboard()
            }
        )
        dialpadTopEmojis.forEach { emoji ->
            rowNumbers.addView(
                createKeyButton(emoji, 1f, isSpecial = false, isNumberRow = true, showHover = true) {
                    resetBijoyComposer()
                    commitText(emoji)
                }
            )
        }

        // row2 ও row3 লুকিয়ে রেখে row1 কে h * 3 উচ্চতায় নেওয়া হলো যাতে কোনো সারি নিচে ক্লিপ না হয়
        row1.layoutParams?.let { lp ->
            lp.height = h * 3
            row1.layoutParams = lp
        }
        listOf(row2, row3).forEach { hiddenRow ->
            hiddenRow.layoutParams?.let { lp ->
                lp.height = 0
                hiddenRow.layoutParams = lp
            }
            hiddenRow.visibility = View.GONE
        }

        // লেআউট: বামে +-*/ কলাম, মাঝখানে সংখ্যা (7-8-9, 4-5-6, 1-2-3, নিচে 1-এর নিচে =, 2-এর নিচে 0, 3-এর নিচে .), ডানে লম্বা ⌫ ও ↵
        val centerGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3.6f).apply {
                rightMargin = dp(2)
            }
        }

        val gridRows = listOf(
            listOf("+", d7, d8, d9),
            listOf("-", d4, d5, d6),
            listOf("*", d1, d2, d3),
            listOf("/", "=", d0, dotChar)
        )

        gridRows.forEach { items ->
            val subRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }
            items.forEach { token ->
                val isOp = token in listOf("+", "-", "*", "/", "=")
                subRow.addView(
                    createKeyButton(
                        label = token,
                        weight = 1f,
                        isSpecial = isOp,
                        isNumberRow = !isOp,
                        showHover = true
                    ) {
                        resetBijoyComposer()
                        commitText(token)
                    }
                )
            }
            centerGrid.addView(subRow)
        }

        // ডান পাশে ফোনের মতো লম্বা (উঁচু) Backspace এবং Enter বাটন
        val rightTallColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.15f)
        }

        val tallBackspaceBtn = createRepeatingBackspaceButton("⌫", 1f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }

        val tallEnterBtn = createKeyButton("↩️", 1f, isSpecial = true, isActive = true, showHover = false) {
            resetBijoyComposer()
            handleEnter()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }

        rightTallColumn.addView(tallBackspaceBtn)
        rightTallColumn.addView(tallEnterBtn)

        val mainGridRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        mainGridRow.addView(centerGrid)
        mainGridRow.addView(rightTallColumn)
        row1.addView(mainGridRow)

        // নিচের সারিতে মূল কিবোর্ডে ফেরার বাটন, সেটিংস ও স্পেসবার
        row4.addView(
            createKeyButton("কAঅ", 1.25f, isSpecial = true, isActive = true, showHover = false) {
                isDialpadMode = false
                isSymbolMode = false
                renderKeyboard()
            }
        )
        row4.addView(createSettingsKeyButton(1.0f))
        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা ⇄" else "English ⇄"
        row4.addView(createSwipeSpaceButton(spaceLabel, 3.6f))
        row4.addView(
            createKeyButton(",", 0.95f, isSpecial = true, showHover = true) {
                resetBijoyComposer()
                commitText(",")
            }
        )
    }

    private fun renderKeyboard() {
        if (!::row1.isInitialized) return
        keyboardContainerView?.setBackgroundColor(currentTheme.keyboardBg)
        keyHoverShadowCard?.background = buildHoverCardDrawable()

        val h = dp(rowHeightDp)
        val numberRowHeight = ((h * 2) / 3).coerceAtLeast(dp(24))

        listOf(row1, row2, row3, row4).forEach { row ->
            row.visibility = View.VISIBLE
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

        if (isDialpadMode) {
            renderDialpadKeyboard(h, numberRowHeight)
            floatingSettingsCard?.let { card ->
                val lp = (card.layoutParams as? FrameLayout.LayoutParams)
                    ?: FrameLayout.LayoutParams(dp(250), (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170)))
                lp.width = dp(250)
                lp.height = (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170))
                lp.gravity = Gravity.CENTER
                card.layoutParams = lp
            }
            if (isSettingsOpen) {
                renderFloatingSettings()
            } else {
                floatingSettingsCard?.visibility = View.GONE
            }
            return
        }

        // উপরের নাম্বার লাইনের বাম পাশে নতুন নাম্বার কিবোর্ড (মোবাইল/ক্যালকুলেটর) ওপেন করার বাটন
        rowNumbers.addView(
            createKeyButton("123", 1.15f, isSpecial = true, isActive = false, showHover = false) {
                isDialpadMode = true
                isSymbolMode = false
                renderKeyboard()
            }
        )

        val numbers = if (isBijoyMode) bnNumbers else enNumbers
        val holdSymbols = if (isBijoyMode) bnNumberHoldSymbols else enNumberHoldSymbols

        numbers.forEachIndexed { idx, numKey ->
            val holdSym = holdSymbols.getOrElse(idx) { "" }
            rowNumbers.addView(
                createNumberHoldKeyButton(
                    numberLabel = numKey,
                    holdSymbolLabel = holdSym,
                    weight = 1f,
                    holdDurationMs = 350L
                )
            )
        }

        val shiftActiveVisual = isShiftOn || isShiftLocked
        val shiftLabel = if (isShiftLocked) "⇪" else "⇧"

        if (isSymbolMode) {
            val sRow1 = if (shiftActiveVisual) symShiftRow1 else symRow1
            val sRow2 = if (shiftActiveVisual) symShiftRow2 else symRow2
            val sRow3 = if (shiftActiveVisual) symShiftRow3 else symRow3

            sRow1.forEach { key ->
                row1.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                    commitText(key)
                })
            }

            row2.addView(createSettingsKeyButton(0.95f))
            sRow2.forEach { key ->
                row2.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                    commitText(key)
                })
            }
            if (isBijoyMode) {
                row2.addView(createKeyButton("ৎ", 0.95f, isSpecial = true, showHover = true) {
                    handleOnScreenKey("ৎ")
                })
            }

            row3.addView(createShiftKeyButton(shiftLabel, 1.2f, isActive = shiftActiveVisual))
            sRow3.forEach { key ->
                row3.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                    commitText(key)
                })
            }
            row3.addView(createRepeatingBackspaceButton("⌫", 1.25f))
        } else {
            val keys1 = when {
                !isBijoyMode -> if (shiftActiveVisual) enRow1.map { it.uppercase() } else enRow1
                shiftActiveVisual -> bnShiftRow1
                else -> bnRow1
            }
            keys1.forEach { key ->
                row1.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                    handleOnScreenKey(key)
                    autoDisableShift()
                })
            }

            row2.addView(createSettingsKeyButton(0.95f))

            val keys2 = when {
                !isBijoyMode -> if (shiftActiveVisual) enRow2.map { it.uppercase() } else enRow2
                shiftActiveVisual -> bnShiftRow2
                else -> bnRow2
            }
            keys2.forEach { key ->
                row2.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                    handleOnScreenKey(key)
                    autoDisableShift()
                })
            }

            if (isBijoyMode) {
                val khondoLabel = if (shiftActiveVisual) "ঃ" else "ৎ"
                row2.addView(createKeyButton(khondoLabel, 0.95f, isSpecial = true, showHover = true) {
                    handleOnScreenKey(khondoLabel)
                    autoDisableShift()
                })
            }

            row3.addView(createShiftKeyButton(shiftLabel, 1.2f, isActive = shiftActiveVisual))

            val keys3 = when {
                !isBijoyMode -> if (shiftActiveVisual) enRow3.map { it.uppercase() } else enRow3
                shiftActiveVisual -> bnShiftRow3
                else -> bnRow3
            }
            keys3.forEach { key ->
                val lower = key.lowercase()
                when (lower) {
                    "c" -> {
                        row3.addView(createLongPressKeyButton(
                            label = key,
                            weight = 1f,
                            isSpecial = false,
                            longPressDurationMs = 800L,
                            showHover = true,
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
                            showHover = true,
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
                            showHover = true,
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
                        row3.addView(createKeyButton(key, 1f, isSpecial = false, showHover = true) {
                            handleOnScreenKey(key)
                            autoDisableShift()
                        })
                    }
                }
            }

            row3.addView(createRepeatingBackspaceButton("⌫", 1.25f))
        }

        val symBtnLabel = if (isSymbolMode) "কAঅ" else "?123"
        row4.addView(createKeyButton(symBtnLabel, 1.1f, isSpecial = true, isActive = isSymbolMode, showHover = false) {
            isSymbolMode = !isSymbolMode
            isShiftOn = false
            isShiftLocked = false
            renderKeyboard()
        })

        row4.addView(createKeyButton("Ctrl", 1.0f, isSpecial = true, isActive = isCtrlOn, showHover = false) {
            isCtrlOn = !isCtrlOn
            renderKeyboard()
        })

        row4.addView(createKeyButton("Alt", 1.0f, isSpecial = true, isActive = isAltOn, showHover = false) {
            isAltOn = !isAltOn
            renderKeyboard()
        })

        val spaceLabel = if (isBijoyMode) "বিজয় বাংলা ⇄" else "English ⇄"
        row4.addView(createSwipeSpaceButton(spaceLabel, 3.65f))

        row4.addView(createKeyButton(",", 0.9f, isSpecial = true, showHover = true) {
            resetBijoyComposer()
            commitText(",")
        })

        val rightSymbol = when {
    isBijoyMode && shiftActiveVisual -> "."
    isBijoyMode -> "।"
    else -> if (shiftActiveVisual) "." else "."
}

row4.addView(createKeyButton(rightSymbol, 0.9f, isSpecial = true, showHover = true) {
    resetBijoyComposer()
    commitText(rightSymbol)
    autoDisableShift()
})
        row4.addView(createKeyButton("↩️", 1.25f, isSpecial = true, showHover = false) {
            resetBijoyComposer()
            handleEnter()
        })

        floatingSettingsCard?.let { card ->
            val lp = (card.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(dp(250), (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170)))
            lp.width = dp(250)
            lp.height = (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170))
            lp.gravity = Gravity.CENTER
            card.layoutParams = lp
        }

        if (isSettingsOpen) {
            renderFloatingSettings()
        } else {
            floatingSettingsCard?.visibility = View.GONE
        }
    }

    private fun createNumberHoldKeyButton(
        numberLabel: String,
        holdSymbolLabel: String,
        weight: Float,
        holdDurationMs: Long = 350L
    ): Button {
        val btn = Button(this).apply {
            text = numberLabel
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (keyTextSp - 1f).coerceAtLeast(12f))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            setTextColor(currentTheme.keyText)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }

        val hintColor = Color.argb(
            135,
            Color.red(currentTheme.keyText),
            Color.green(currentTheme.keyText),
            Color.blue(currentTheme.keyText)
        )
        val hintSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            9.5f,
            resources.displayMetrics
        )

        val handler = Handler(Looper.getMainLooper())
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var holdTriggered = false
        var startX = 0f
        var startY = 0f

        val holdRunnable = Runnable {
            if (holdSymbolLabel.isNotEmpty()) {
                holdTriggered = true
                hideFloatingKeyShadow()
                commitText(holdSymbolLabel)
            }
        }

        attachPressBlurFeedback(
            view = btn,
            normalBgColor = currentTheme.numberKeyNormal,
            pressedBgColor = currentTheme.numberKeyPressed,
            radiusDp = 4,
            hoverLabel = numberLabel,
            topRightHintText = holdSymbolLabel,
            topRightHintColor = hintColor,
            topRightHintSizePx = hintSizePx,
            extraTouchListener = { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        holdTriggered = false
                        startX = event.x
                        startY = event.y
                        v.isPressed = true
                        handler.postDelayed(holdRunnable, holdDurationMs)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (abs(event.x - startX) > touchSlop || abs(event.y - startY) > touchSlop) {
                            handler.removeCallbacks(holdRunnable)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(holdRunnable)
                        v.isPressed = false
                        if (!holdTriggered) {
                            handleOnScreenKey(numberLabel)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(holdRunnable)
                        v.isPressed = false
                        true
                    }
                    else -> false
                }
            }
        )

        return btn
    }

    private fun ensureSettingsCardBuilt() {
        val card = floatingSettingsCard ?: return
        if (settingsInitialized && card.childCount >= 3) return

        card.removeAllViews()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(8), dp(7), dp(8), dp(7))
        card.background = buildDialogCardDrawable()
        card.elevation = dp(16).toFloat()
        card.translationZ = dp(16).toFloat()

        settingsHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(28)
            ).apply {
                bottomMargin = dp(4)
            }
        }

        settingsHeadlineTv = TextView(this).apply {
            text = "DEVELOPED🛠️ BY RAHMOTULLAH, CST-6,RU👉"
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(currentTheme.dialogText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3.1f).apply {
                rightMargin = dp(3)
            }
        }

        val fbGreen = Color.parseColor("#16A34A")
        val fbSpannable = SpannableString("f").apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(fbGreen), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(URLSpan(facebookUrl), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val circleSize = dp(24)
        val fbCircleBtn = createRoundedButton(
            label = fbSpannable,
            bgColor = Color.WHITE,
            pressedBgColor = Color.parseColor("#F0FDF4"),
            txtColor = fbGreen,
            textSp = 14f,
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
            textSp = 10.5f,
            radiusDp = 8,
            padH = 0,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.55f)
            setOnClickListener {
                isSettingsOpen = false
                card.visibility = View.GONE
                renderKeyboard()
            }
        }

        settingsHeaderRow.addView(settingsHeadlineTv)
        settingsHeaderRow.addView(fbCircleBtn)
        settingsHeaderRow.addView(closeBtn)
        card.addView(settingsHeaderRow)

        settingsTabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(25)
            ).apply {
                bottomMargin = dp(4)
            }
        }

        settingsClipBtn = createRoundedButton(
            label = "ক্লিপ (${clipboardItems.size})",
            bgColor = currentTheme.activeKeyBg,
            pressedBgColor = currentTheme.activeKeyPressed,
            txtColor = currentTheme.activeKeyText,
            textSp = 8.8f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f).apply {
                rightMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "clipboard"
                renderFloatingSettings()
            }
        }

        settingsSizeBtn = createRoundedButton(
            label = "সাইজ (${rowHeightDp})",
            bgColor = currentTheme.specialKeyNormal,
            pressedBgColor = currentTheme.specialKeyPressed,
            txtColor = currentTheme.dialogText,
            textSp = 8.8f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.85f).apply {
                leftMargin = dp(1)
                rightMargin = dp(1)
            }
            setOnClickListener {
                activeSettingsTab = "size"
                renderFloatingSettings()
            }
        }

        settingsThemeBtn = createRoundedButton(
            label = "থিম",
            bgColor = currentTheme.specialKeyNormal,
            pressedBgColor = currentTheme.specialKeyPressed,
            txtColor = currentTheme.dialogText,
            textSp = 8.8f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.65f).apply {
                leftMargin = dp(1)
                rightMargin = dp(2)
            }
            setOnClickListener {
                activeSettingsTab = "theme"
                renderFloatingSettings()
            }
        }

        settingsSwitchKbBtn = createRoundedButton(
            label = "⌨ পরিবর্তন",
            bgColor = Color.parseColor("#2563EB"),
            pressedBgColor = Color.parseColor("#3B82F6"),
            txtColor = Color.WHITE,
            textSp = 8.8f,
            radiusDp = 8,
            padH = 2,
            padV = 0
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.85f)
            setOnClickListener {
                showKeyboardSwitcher()
            }
        }

        settingsTabRow.addView(settingsClipBtn)
        settingsTabRow.addView(settingsSizeBtn)
        settingsTabRow.addView(settingsThemeBtn)
        settingsTabRow.addView(settingsSwitchKbBtn)
        card.addView(settingsTabRow)

        settingsBodyFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        card.addView(settingsBodyFrame)
        settingsInitialized = true
    }

    private fun toggleFloatingSettings() {
        if (isPhysicalKeyboardActive()) {
            return
        }
        ensureSettingsCardBuilt()
        val card = floatingSettingsCard ?: return
        isSettingsOpen = !isSettingsOpen

        if (isSettingsOpen) {
            if (activeSettingsTab == "count") {
                activeSettingsTab = "clipboard"
            }
            card.visibility = View.VISIBLE
            card.alpha = 1f
            card.bringToFront()
            renderFloatingSettings()
        } else {
            card.visibility = View.GONE
            renderKeyboard()
        }
    }

    private fun countWordsFast(text: String): Int {
        var count = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                inWord = true
                count++
            }
        }
        return count
    }

    private fun countNonWhitespaceFast(text: String): Int {
        var count = 0
        for (ch in text) {
            if (!ch.isWhitespace()) {
                count++
            }
        }
        return count
    }

    private fun renderFloatingSettings() {
        ensureSettingsCardBuilt()
        val card = floatingSettingsCard ?: return
        if (!isSettingsOpen) {
            card.visibility = View.GONE
            return
        }

        val lp = (card.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(dp(250), (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170)))
        lp.width = dp(250)
        lp.height = (computeKeyboardTotalHeightPx() - dp(8)).coerceAtLeast(dp(170))
        lp.gravity = Gravity.CENTER
        card.layoutParams = lp

        card.background = buildDialogCardDrawable()
        card.visibility = View.VISIBLE
        card.alpha = 1f
        card.bringToFront()
        settingsHeadlineTv.setTextColor(currentTheme.dialogText)

        settingsClipBtn.text = "ক্লিপ (${clipboardItems.size}/$maxClipboardHistory)"
        settingsSizeBtn.text = "সাইজ (${rowHeightDp})"

        val applyTabStyle = { btn: Button, selected: Boolean ->
            btn.setTextColor(if (selected) currentTheme.activeKeyText else currentTheme.dialogText)
            attachPressBlurFeedback(
                view = btn,
                normalBgColor = if (selected) currentTheme.activeKeyBg else currentTheme.specialKeyNormal,
                pressedBgColor = if (selected) currentTheme.activeKeyPressed else currentTheme.specialKeyPressed,
                radiusDp = 8
            )
        }
        applyTabStyle(settingsClipBtn, activeSettingsTab == "clipboard")
        applyTabStyle(settingsSizeBtn, activeSettingsTab == "size")
        applyTabStyle(settingsThemeBtn, activeSettingsTab == "theme")

        settingsBodyFrame.removeAllViews()

        if (activeSettingsTab == "theme") {
            val scrollView = ScrollView(this).apply {
                isVerticalScrollBarEnabled = true
                isScrollbarFadingEnabled = false
                overScrollMode = View.OVER_SCROLL_ALWAYS
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val themeContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            lightThemes.forEach { palette ->
                val selected = palette.id == currentTheme.id
                val rowItem = createRoundedButton(
                    label = if (selected) "✓ ${palette.title}" else palette.title,
                    bgColor = if (selected) currentTheme.activeKeyBg else palette.keyNormal,
                    pressedBgColor = if (selected) currentTheme.activeKeyPressed else palette.keyPressed,
                    txtColor = if (selected) currentTheme.activeKeyText else palette.keyText,
                    textSp = 10.5f,
                    radiusDp = 8,
                    padH = 6,
                    padV = 0,
                    strokeColor = palette.previewBorder,
                    strokeWidthDp = 1
                ).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(29)
                    ).apply {
                        bottomMargin = dp(3)
                    }
                    setOnClickListener {
                        currentTheme = palette
                        savePrefs()
                        renderKeyboard()
                        renderFloatingSettings()
                    }
                }
                themeContainer.addView(rowItem)
            }

            scrollView.addView(themeContainer)
            settingsBodyFrame.addView(scrollView)
        } else if (activeSettingsTab == "count") {
            val countBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(currentTheme.dialogSurface)
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), currentTheme.dialogBorder)
                }
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val countTv = TextView(this).apply {
                text = buildCountSummaryText()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.dialogText)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            countBox.addView(countTv)
            settingsBodyFrame.addView(countBox)
        } else if (activeSettingsTab == "size") {
            val arrowRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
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
                setTextColor(currentTheme.dialogText)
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
            settingsBodyFrame.addView(arrowRow)
        } else {
            if (clipboardItems.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = "ক্লিপবোর্ড খালি। C ধরে রাখলে কপি বা V ধরে রাখলে পেস্ট হবে।"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(currentTheme.dialogText)
                    setPadding(dp(2), dp(6), dp(2), dp(4))
                }
                settingsBodyFrame.addView(emptyTv)
            } else {
                val scrollView = ScrollView(this).apply {
                    isVerticalScrollBarEnabled = true
                    isScrollbarFadingEnabled = false
                    overScrollMode = View.OVER_SCROLL_ALWAYS
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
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

                    val previewText = entry.text.take(120).replace('\n', ' ').replace('\r', ' ')
                    val prefix = if (entry.pinned) "📌 " else ""
                    val pasteItemBtn = createRoundedButton(
                        label = prefix + previewText,
                        bgColor = if (entry.pinned) Color.parseColor("#FEF3C7") else currentTheme.dialogSurface,
                        pressedBgColor = if (entry.pinned) Color.parseColor("#FDE68A") else currentTheme.keyPressed,
                        txtColor = currentTheme.dialogText,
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
                        bgColor = if (entry.pinned) Color.parseColor("#F59E0B") else currentTheme.specialKeyNormal,
                        pressedBgColor = if (entry.pinned) Color.parseColor("#FBBF24") else currentTheme.specialKeyPressed,
                        txtColor = currentTheme.dialogText,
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
                                val updated = entry.copy(pinned = !entry.pinned)
                                clipboardItems.removeAt(targetIdx)
                                if (updated.pinned) {
                                    clipboardItems.add(updated)
                                } else {
                                    clipboardItems.add(0, updated)
                                }
                                enforceClipboardOrderAndLimit()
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
                settingsBodyFrame.addView(scrollView)
            }
        }

        settingsBodyFrame.requestLayout()
        settingsBodyFrame.invalidate()
        card.requestLayout()
        card.invalidate()
    }

    private fun createSwipeSpaceButton(label: String, weight: Float): Button {
        val btn = createKeyButton(label, weight, isSpecial = false, isActive = false, showHover = false, onClick = {})
        val swipeThreshold = dp(36).toFloat()
        var downX = 0f
        var swipeSwitched = false

        val drawable = createKeyStateDrawable(
            normalBgColor = currentTheme.keyNormal,
            pressedBgColor = currentTheme.keyPressed,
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
                                shiftActive = isShiftOn || isShiftLocked,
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
        val normalBg = currentTheme.specialKeyNormal
        val pressedBg = currentTheme.specialKeyPressed
        val btn = createKeyButton(label, weight, isSpecial = true, isActive = false, showHover = false, onClick = {})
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
                            shiftActive = isShiftOn || isShiftLocked,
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
            showQuickToast("সব সিলেক্ট হয়েছে")
        } else {
            ic.performContextMenuAction(android.R.id.selectAll)
        }
    }

    private fun setSystemClipboardText(text: String) {
        // Android system clipboard may reject exceptionally large Binder payloads.
        // App history is saved independently, so failure here must not lose the clip.
        try {
            val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            cm?.setPrimaryClip(ClipData.newPlainText("BijoyKeyboard", text))
        } catch (_: Exception) {
            showQuickToast("অ্যাপের হিস্টরিতে সেভ হয়েছে")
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
            val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            setSystemClipboardText(textToCopy)
            addClipboardItem(textToCopy)
            showQuickToast("কপি হয়েছে")
        }
    }

    private fun performCut() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            setSystemClipboardText(selected)
            addClipboardItem(selected)
            ic.commitText("", 1)
            showQuickToast("কাট হয়েছে")
        } else {
            val before = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
            if (before.isNotEmpty()) {
                val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                setSystemClipboardText(before)
                addClipboardItem(before)
                ic.deleteSurroundingText(before.length, 0)
                showQuickToast("কাট হয়েছে")
            }
        }
    }

    private fun performPaste() {
        syncSystemClipboard(persistIfAdded = false)
        val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            ?: clipboardItems.firstOrNull()?.text

        if (!clipText.isNullOrEmpty()) {
            addClipboardItem(clipText)
            commitText(clipText)
        }
    }

    private fun insertClipboardHistoryItem(text: String, pinned: Boolean) {
        if (text.isEmpty()) return
        val signature = computeFastTextSignature(text)
        lastClipSignature = signature

        val existing = clipboardItems.find { it.text == text }
        val effectivePinned = existing?.pinned ?: pinned
        clipboardItems.removeAll { it.text == text }

        if (effectivePinned) {
            clipboardItems.add(ClipEntry(text, pinned = true))
        } else {
            clipboardItems.add(0, ClipEntry(text, pinned = false))
        }

        enforceClipboardOrderAndLimit()
        savePrefs()
    }

    private fun syncSystemClipboard(persistIfAdded: Boolean) {
        val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager) ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val rawText = clip.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        if (rawText.isEmpty()) return

        val signature = computeFastTextSignature(rawText)
        if (signature == lastClipSignature) return
        lastClipSignature = signature

        insertClipboardHistoryItem(rawText, pinned = false)
        if (!persistIfAdded) {
            savePrefs()
        }
    }

    private fun addClipboardItem(text: String) {
        insertClipboardHistoryItem(text, pinned = false)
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
            "0", "০", ")" -> KeyEvent.KEYCODE_0
            "1", "১", "!" -> KeyEvent.KEYCODE_1
            "2", "২", "@" -> KeyEvent.KEYCODE_2
            "3", "৩", "#" -> KeyEvent.KEYCODE_3
            "4", "৪", "$" -> KeyEvent.KEYCODE_4
            "5", "৫", "%" -> KeyEvent.KEYCODE_5
            "6", "৬", "^" -> KeyEvent.KEYCODE_6
            "7", "৭", "ঁ", "&" -> KeyEvent.KEYCODE_7
            "8", "৮", "*" -> KeyEvent.KEYCODE_8
            "9", "৯", "(" -> KeyEvent.KEYCODE_9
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
                        shiftActive = isShiftOn || isShiftLocked,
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

        if (mapped == "্য" || mapped == "্র") {
    val folaTarget = if (mapped == "্য" || rawChar == 'Z') "য" else "র"
    val lastChar = if (before.isNotEmpty()) before.last().toString() else ""

    if (lastChar == "র") {
        val kar = pendingKar
        pendingKar = ""
        commitText(buildSeparatedFalaAfterRa(folaTarget, kar))

    } else if (lastChar in preConsonantKars) {
        // আগে বসানো এ-কার, ই-কার বা ঐ-কার সরিয়ে
        // র-ফলার পরে সঠিক Unicode ক্রমে বসানো
        ic.deleteSurroundingText(1, 0)
        commitText(virama + folaTarget + lastChar)

    } else if (pendingKar.isNotEmpty()) {
        val kar = pendingKar
        pendingKar = ""
        commitText(virama + folaTarget + kar)

    } else {
        commitText(mapped)
    }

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
        showHover: Boolean = true,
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
                isActive -> currentTheme.activeKeyBg
                isSpecial -> currentTheme.specialKeyNormal
                isNumberRow -> currentTheme.numberKeyNormal
                else -> currentTheme.keyNormal
            }
            val pressedBg = when {
                isActive -> currentTheme.activeKeyPressed
                isSpecial -> currentTheme.specialKeyPressed
                isNumberRow -> currentTheme.numberKeyPressed
                else -> currentTheme.keyPressed
            }
            val txtColor = if (isActive) currentTheme.activeKeyText else currentTheme.keyText

            setTextColor(txtColor)
            attachPressBlurFeedback(
                view = this,
                normalBgColor = normalBg,
                pressedBgColor = pressedBg,
                radiusDp = 4,
                hoverLabel = if (showHover) label else null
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
        showHover: Boolean = true,
        onShortTap: () -> Unit,
        onLongPress: () -> Unit
    ): Button {
        val normalBg = if (isSpecial) currentTheme.specialKeyNormal else currentTheme.keyNormal
        val pressedBg = if (isSpecial) currentTheme.specialKeyPressed else currentTheme.keyPressed
        val btn = createKeyButton(label, weight, isSpecial, isActive = false, showHover = false, onClick = {})
        btn.setTextColor(currentTheme.keyText)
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
            hoverLabel = if (showHover) label else null,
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
        if (text.isEmpty()) return
        if (text.length <= pasteChunkSize) {
            currentInputConnection?.commitText(text, 1)
            return
        }

        pendingPasteRunnable?.let { mainHandler.removeCallbacks(it) }
        isChunkPasting = true
        var offset = 0
        val totalLen = text.length
        showQuickToast("পেস্ট হচ্ছে...", durationMs = 1200L)

        val stepRunnable = object : Runnable {
            override fun run() {
                if (offset >= totalLen) {
                    isChunkPasting = false
                    pendingPasteRunnable = null
                    return
                }
                val ic = currentInputConnection
                if (ic == null) {
                    isChunkPasting = false
                    pendingPasteRunnable = null
                    return
                }
                val nextEnd = (offset + pasteChunkSize).coerceAtMost(totalLen)
                ic.commitText(text.substring(offset, nextEnd), 1)
                offset = nextEnd
                if (offset < totalLen) {
                    pendingPasteRunnable = this
                    mainHandler.postDelayed(this, 12L)
                } else {
                    isChunkPasting = false
                    pendingPasteRunnable = null
                }
            }
        }
        pendingPasteRunnable = stepRunnable
        mainHandler.post(stepRunnable)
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
                shiftActive = isShiftOn || isShiftLocked,
                fromSoftwareKey = true
            )
            return
        }

        val editorInfo = currentInputEditorInfo
        val imeAction = editorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine = ((editorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (imeAction == EditorInfo.IME_ACTION_GO) {
            if (ic.performEditorAction(EditorInfo.IME_ACTION_GO)) return
        }

        if (!isMultiLine && (
                imeAction == EditorInfo.IME_ACTION_SEND ||
                    imeAction == EditorInfo.IME_ACTION_SEARCH ||
                    imeAction == EditorInfo.IME_ACTION_DONE
                )
        ) {
            if (ic.performEditorAction(imeAction)) return
        }

        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private fun autoDisableShift() {
        if (isShiftOn && !isShiftLocked) {
            isShiftOn = false
            renderKeyboard()
        }
    }
}
