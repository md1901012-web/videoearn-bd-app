package com.example.crash

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.MainActivity

/**
 * Pure android.* framework diagnostic UI helper (zero Compose, AndroidX, Firebase, Room, or AdMob
 * dependencies) used both by CrashDiagnosticActivity (:crash process) and directly by MainActivity
 * on foreground recovery so Android 16 Background Activity Launch rules can never hide a crash log.
 */
object CrashDiagnosticUi {

    fun attachTo(
        activity: Activity,
        report: String,
        onClearAndRestart: () -> Unit
    ) {
        val dp = { v: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                v.toFloat(),
                activity.resources.displayMetrics
            ).toInt()
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F14"))
            setPadding(dp(16), dp(24), dp(16), dp(16))
            fitsSystemWindows = true
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(
                    dp(16) + bars.left,
                    dp(16) + bars.top,
                    dp(16) + bars.right,
                    dp(16) + bars.bottom
                )
                insets
            }
        }

        val title = TextView(activity).apply {
            text = "VideoEarn BD — Crash Report"
            setTextColor(Color.parseColor("#FF6B6B"))
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
        }

        val subtitle = TextView(activity).apply {
            text = "অ্যাপটি চালু হওয়ার সময় একটি আসল runtime ত্রুটি ধরা পড়েছে। নিচের 'Copy Error Log' বাটনে ট্যাপ করে পুরো লেখাটি পাঠালে একদম নির্দিষ্ট লাইন ফিক্স করা যাবে।"
            setTextColor(Color.parseColor("#D1D9E0"))
            textSize = 13f
            setPadding(0, dp(6), 0, dp(12))
        }

        val scrollView = ScrollView(activity).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#131A22"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#2A3544"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val traceText = TextView(activity).apply {
            text = report
            setTextColor(Color.parseColor("#E6EDF3"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scrollView.addView(traceText)

        val buttonRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val copyBtn = Button(activity).apply {
            text = "Copy Error Log"
            isAllCaps = false
            setTextColor(Color.parseColor("#041410"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1AD1A5"))
                cornerRadius = dp(12).toFloat()
            }
            minimumHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                try {
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("VideoEarn BD Crash Log", report))
                    Toast.makeText(activity, "Error log copied!", Toast.LENGTH_SHORT).show()
                } catch (_: Throwable) {
                    Toast.makeText(activity, "Could not copy log.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val restartBtn = Button(activity).apply {
            text = "Clear & Restart"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#24303F"))
                cornerRadius = dp(12).toFloat()
            }
            minimumHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener { onClearAndRestart() }
        }

        buttonRow.addView(copyBtn)
        buttonRow.addView(restartBtn)

        root.addView(title)
        root.addView(subtitle)
        root.addView(scrollView)
        root.addView(buttonRow)

        activity.setContentView(root)
    }
}

class CrashDiagnosticActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val report = intent?.getStringExtra(CrashHandler.EXTRA_CRASH_REPORT)
            ?.takeIf { it.isNotBlank() }
            ?: CrashHandler.readSavedReport(this)
            ?: "No crash report details available."

        CrashDiagnosticUi.attachTo(
            activity = this,
            report = report,
            onClearAndRestart = {
                CrashHandler.clearPendingReport(this)
                val restartIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(restartIntent)
                finish()
            }
        )
    }
}
