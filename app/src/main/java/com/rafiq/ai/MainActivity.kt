package com.rafiq.ai

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var ai: AIEngine
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var status: TextView
    private lateinit var importButton: Button

    private var ready = false
    private var busy = false

    private val picker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importModel(uri)
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun shape(color: String): GradientDrawable {
        val drawable = GradientDrawable()
        drawable.setColor(Color.parseColor(color))
        drawable.cornerRadius = dp(22).toFloat()
        return drawable
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ai = AIEngine(applicationContext)

        window.statusBarColor = Color.parseColor("#101018")
        window.navigationBarColor = Color.parseColor("#101018")

        val root = LinearLayout(this)

        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setBackgroundColor(Color.parseColor("#101018"))
        root.setPadding(dp(12), dp(12), dp(12), dp(12))

        val title = TextView(this)

        title.text = "✦ رفيق AI"
        title.textSize = 28f
        title.gravity = Gravity.CENTER
        title.setTextColor(Color.parseColor("#BD95FF"))
        title.setPadding(0, dp(15), 0, dp(15))

        root.addView(title)

        status = TextView(this)

        status.text = "🟠 بانتظار تحميل النموذج"
        status.textSize = 15f
        status.gravity = Gravity.CENTER
        status.setTextColor(Color.parseColor("#FFBE55"))
        status.setPadding(0, dp(8), 0, dp(15))

        root.addView(status)

        importButton = Button(this)

        importButton.text = "📂 اختيار نموذج الذكاء الاصطناعي"
        importButton.textSize = 16f
        importButton.setTextColor(Color.WHITE)
        importButton.background = shape("#7139D8")
