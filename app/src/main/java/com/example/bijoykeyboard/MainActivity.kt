package com.example.bijoykeyboard

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnEnableKeyboard: Button
    private lateinit var btnSelectKeyboard: Button
    private lateinit var etTestInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        btnEnableKeyboard = findViewById(R.id.btnEnableKeyboard)
        btnSelectKeyboard = findViewById(R.id.btnSelectKeyboard)
        etTestInput = findViewById(R.id.etTestInput)

        // ১. কিবোর্ড চালু করার সেটিংস ওপেন করা
        btnEnableKeyboard.setOnClickListener {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }

        // ২. বর্তমান ইনপুট মেথড পিকার (Select Keyboard) ওপেন করা
        btnSelectKeyboard.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        updateKeyboardStatus()
    }

    override fun onResume() {
        super.onResume()
        updateKeyboardStatus()
    }

    private fun updateKeyboardStatus() {
        val myPackage = packageName
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager

        val enabledMethods = imm.enabledInputMethodList
        val isEnabled = enabledMethods.any { it.packageName == myPackage }

        val defaultIme = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: ""
        val isSelected = defaultIme.startsWith("$myPackage/")

        val statusMessage = when {
            isSelected -> "অবস্থা: কিবোর্ড চালু ও সিলেক্ট করা আছে। নিচে টাইপ করে পরীক্ষা করতে পারেন।"
            isEnabled -> "অবস্থা: কিবোর্ড চালু আছে, এবার '২. কিবোর্ড সিলেক্ট করুন' বাটনে চাপুন।"
            else -> "অবস্থা: কিবোর্ড এখনো চালু করা হয়নি। প্রথমে '১. কিবোর্ড চালু করুন' বাটনে চাপুন।"
        }

        tvStatus.text = statusMessage
        btnSelectKeyboard.isEnabled = isEnabled
    }
}
