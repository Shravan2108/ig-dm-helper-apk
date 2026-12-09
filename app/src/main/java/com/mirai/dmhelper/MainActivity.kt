package com.mirai.dmhelper

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    companion object {
        const val DEFAULT_SHEET_URL = "https://script.google.com/macros/s/AKfycbwclbNaJgjnaxbKpOqs6F5YSgR6MU6sIIEquB4dKcpSfU1ScBMWOng1yLSF08vG66ZEyw/exec"
        val DEFAULT_DM_MSG = """Heyy! 👋🎬
Got an upcoming MOVIE CAMPAIGN and we’re looking for creators to be a part of it! 👀✨
Your profile caught our attention, so we’d love to get your details for consideration. ❤️
You can simply share your details here in chat: 👇
📌 Latest Instagram Profile
📍 City
🎯 Category
💰 Commercial Rates
📞 Contact Number
Once shortlisted, our team will reach out with the campaign details. 🎥🤝
Would love to have you on board! ✨""".trimIndent()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("dm_prefs", Context.MODE_PRIVATE)

        // Ensure defaults are persisted immediately on first launch
        if (!prefs.contains("sheet_url")) {
            prefs.edit()
                .putString("sheet_url", DEFAULT_SHEET_URL)
                .putString("tab", "Beauty")
                .putString("dm_msg", DEFAULT_DM_MSG)
                .putString("followup_msg", "Heyy {username}! Just bumping this up in case it got missed—would love to get your city, category, commercial rates & contact number for our upcoming Movie Campaign!")
                .apply()
        }

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        val info = TextView(this).apply {
            text = "1. Allow Overlay & Accessibility for IG DM Pilot\n2. Sheet URL & Movie Campaign message pre-filled\n3. Open Instagram & switch ID after every 10 DMs"
            textSize = 14f
        }

        val sheetUrlEt = EditText(this).apply {
            hint = "Google Apps Script Web App URL"
            setText(prefs.getString("sheet_url", DEFAULT_SHEET_URL))
        }

        val tabEt = EditText(this).apply {
            hint = "Sheet Tab (e.g. Beauty)"
            setText(prefs.getString("tab", "Beauty"))
        }

        val msgEt = EditText(this).apply {
            hint = "DM Message"
            setText(prefs.getString("dm_msg", DEFAULT_DM_MSG))
        }

        val followupEt = EditText(this).apply {
            hint = "Auto Follow-up Message (If No Reply)"
            setText(prefs.getString("followup_msg", "Heyy {username}! Just bumping this up in case it got missed—would love to get your city, category, commercial rates & contact number for our upcoming Movie Campaign!"))
        }

        val btnOverlay = Button(this).apply {
            text = "1. Grant Floating Overlay Permission"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
        }

        val btnAcc = Button(this).apply {
            text = "2. Open Accessibility Settings"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnSaveAndOpenIg = Button(this).apply {
            text = "3. Save & Launch Instagram"
            setOnClickListener {
                prefs.edit()
                    .putString("sheet_url", sheetUrlEt.text.toString().trim())
                    .putString("tab", tabEt.text.toString().trim())
                    .putString("dm_msg", msgEt.text.toString().trim())
                    .putString("followup_msg", followupEt.text.toString().trim())
                    .apply()

                val launchIg = packageManager.getLaunchIntentForPackage("com.instagram.android")
                if (launchIg != null) startActivity(launchIg)
            }
        }

        layout.addView(info)
        layout.addView(sheetUrlEt)
        layout.addView(tabEt)
        layout.addView(msgEt)
        layout.addView(followupEt)
        layout.addView(btnOverlay)
        layout.addView(btnAcc)
        layout.addView(btnSaveAndOpenIg)
        scroll.addView(layout)
        setContentView(scroll)
    }
}
