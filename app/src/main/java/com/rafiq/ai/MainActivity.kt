package com.rafiq.ai

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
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

    private fun background(
        color: String,
        radius: Float = 20f
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(color))
            cornerRadius = radius * resources.displayMetrics.density
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ai = AIEngine(applicationContext)

        window.statusBarColor = Color.parseColor("#101018")
        window.navigationBarColor = Color.parseColor("#101018")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.parseColor("#101018"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val title = TextView(this).apply {
            text = "✦ رفيق AI"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#BD95FF"))
            setPadding(0, dp(15), 0, dp(15))
        }

        root.addView(title)

        status = TextView(this).apply {
            text = "🟠 لم يتم تشغيل النموذج"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFBE55"))
            setPadding(0, dp(8), 0, dp(12))
        }

        root.addView(status)

        importButton = Button(this).apply {
            text = "📂 اختيار نموذج الذكاء الاصطناعي"
            textSize = 16f
            setTextColor(Color.WHITE)
            background = background("#6334CD")
            setOnClickListener {
                if (!busy && !ready) {
                    picker.launch(arrayOf("*/*"))
                }
            }
        }

        root.addView(importButton)

        scroll = ScrollView(this)

        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }

        scroll.addView(messages)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = background("#222235", 25f)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }

        input = EditText(this).apply {
            hint = "اكتب رسالتك هنا..."
            textSize = 17f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            background = null
            maxLines = 5
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        bottom.addView(
            input,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        )

        send = Button(this).apply {
            text = "↑"
            textSize = 24f
            setTextColor(Color.WHITE)
            background = background("#8548ED", 30f)
            isEnabled = false

            setOnClickListener {
                sendMessage()
            }
        }

        bottom.addView(
            send,
            LinearLayout.LayoutParams(dp(55), dp(55))
        )

        root.addView(bottom)

        setContentView(root)

        addMessage(
            "مرحباً، أنا رفيقك 🤖\n" +
            "اختر ملف النموذج لتشغيل الذكاء الاصطناعي.",
            false
        )

        if (ai.hasModel()) {
            loadModel()
        }
    }

    private fun importModel(uri: Uri) {

        if (busy || ready) return

        busy = true
        importButton.isEnabled = false
        send.isEnabled = false

        status.text = "⏳ جاري استيراد النموذج..."

        Thread {
            val temp = File(filesDir, "gemma.tmp")

            try {
                val target = File(filesDir, "gemma.task")

                val source = contentResolver.openInputStream(uri)
                    ?: throw Exception("تعذر فتح الملف")

                source.use { stream ->
                    temp.outputStream().use { output ->
                        stream.copyTo(output)
                    }
                }

                if (temp.length() < 1024L * 1024L) {
                    throw Exception("الملف صغير أو غير صالح")
                }

                if (!temp.renameTo(target)) {
                    throw Exception("تعذر حفظ النموذج")
                }

                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        busy = false
                        loadModel()
                    }
                }

            } catch (e: Exception) {

                temp.delete()

                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        busy = false
                        importButton.isEnabled = true

                        status.text = "❌ فشل الاستيراد"

                        addMessage(
                            "خطأ: ${e.message}",
                            false
                        )
                    }
                }
            }
        }.start()
    }

    private fun loadModel() {

        busy = true
        ready = false

        send.isEnabled = false
        importButton.isEnabled = false

        status.text = "⏳ جاري تشغيل الذكاء الاصطناعي..."

        ai.loadModel { success, message ->

            if (!isDestroyed && !isFinishing) {

                busy = false
                ready = success

                send.isEnabled = success
                importButton.isEnabled = !success

                if (success) {

                    status.text = "🟢 الذكاء الاصطناعي جاهز"
                    status.setTextColor(
                        Color.parseColor("#50E89B")
                    )

                    importButton.visibility = View.GONE

                    addMessage(
                        "تم تشغيل النموذج بنجاح، اسألني الآن.",
                        false
                    )

                } else {

                    status.text = "❌ تعذر تشغيل النموذج"

                    status.setTextColor(
                        Color.parseColor("#FF7777")
                    )

                    addMessage(message, false)
                }
            }
        }
    }

    private fun sendMessage() {

        val question = input.text.toString().trim()

        if (question.isEmpty() || busy || !ready) return

        addMessage(question, true)

        input.text.clear()

        busy = true
        send.isEnabled = false

        status.text = "🧠 جاري التفكير..."

        ai.ask(question) { answer ->

            if (!isDestroyed && !isFinishing) {

                addMessage(answer, false)

                busy = false
                send.isEnabled = true

                status.text = "🟢 الذكاء الاصطناعي جاهز"
            }
        }
    }

    private fun addMessage(
        text: String,
        isUser: Boolean
    ) {

        val bubble = TextView(this).apply {

            this.text = text

            textSize = 17f

            setTextColor(Color.WHITE)

            setTextIsSelectable(true)

            setPadding(
                dp(16),
