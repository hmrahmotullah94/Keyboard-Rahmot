private var settingsInitialized = false
private lateinit var settingsHeaderRow: LinearLayout
private lateinit var settingsHeadlineTv: TextView
private lateinit var settingsTabRow: LinearLayout
private lateinit var settingsClipBtn: Button
private lateinit var settingsSizeBtn: Button
private lateinit var settingsThemeBtn: Button
private lateinit var settingsSwitchKbBtn: Button
private lateinit var settingsBodyFrame: FrameLayout

private fun ensureSettingsCardBuilt() {
    val card = floatingSettingsCard ?: return
    if (settingsInitialized) return

    card.orientation = LinearLayout.VERTICAL
    card.setPadding(dp(7), dp(6), dp(7), dp(6))
    card.background = buildDialogCardDrawable()
    card.elevation = dp(10).toFloat()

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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(currentTheme.dialogText)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3.1f).apply {
            rightMargin = dp(3)
        }
    }

    val fbGreen = Color.parseColor("#16A34A")
    val circleSize = dp(26)
    val fbCircleBtn = createRoundedButton(
        label = "f",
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
        textSp = 9.5f,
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
        textSp = 9.5f,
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
        textSp = 9.5f,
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
        textSp = 9.5f,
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
    ensureSettingsCardBuilt()
    val card = floatingSettingsCard ?: return
    isSettingsOpen = !isSettingsOpen

    if (isSettingsOpen) {
        if (activeSettingsTab == "count") {
            activeSettingsTab = "clipboard"
        }
        card.visibility = View.VISIBLE
        card.bringToFront()
        mainHandler.post { renderFloatingSettings() }
    } else {
        card.visibility = View.GONE
    }
}
