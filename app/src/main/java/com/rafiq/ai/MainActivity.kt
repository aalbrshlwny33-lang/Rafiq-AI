package com.rafiq.ai

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.system.Os
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var ai: AIEngine
    private val closed = AtomicBoolean(false)
    private var client: JavaScriptReplyProxy? = null
    private var ready = false
    private var busy = false
    private var phase = "demo"

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (!closed.get() && phase == "picking") {
            val uri = result.data?.data
            if (result.resultCode == Activity.RESULT_OK && uri?.scheme == "content") {
                importModel(uri)
            } else {
                updateStatus("demo")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ai = AIEngine(applicationContext)
        window.statusBarColor = Color.parseColor("#101018")
        window.navigationBarColor = Color.parseColor("#101018")

        val bundled = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#101018"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                blockNetworkLoads = true
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !request.isForMainFrame || request.url.toString() != PAGE

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                    if (request.isForMainFrame && request.method == "GET" && request.url.toString() == PAGE) {
                        bundled.shouldInterceptRequest(request.url)?.let { return it }
                    }
                    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(byteArrayOf()))
                }
            }
        }
        setContentView(webView)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(webView, "RafiqModel", setOf(ORIGIN)) { _, message, origin, main, reply ->
                if (main && origin.scheme == "https" && origin.host == HOST && (origin.port == -1 || origin.port == 443) && !closed.get()) {
                    val payload = runCatching { message.data }.getOrNull()
                    if (payload != null && payload.length <= 30_000) {
                        runCatching { JSONObject(payload) }.getOrNull()?.let { handle(it, reply) }
                    }
                }
            }
            if (ai.hasModel()) loadModel()
        }
        webView.loadUrl(PAGE)
    }

    private fun handle(request: JSONObject, reply: JavaScriptReplyProxy) {
        when (request.optString("type")) {
            "hello" -> {
                client = reply
                postStatus()
            }
            "pick" -> if (!ready && !busy) {
                client = reply
                updateStatus("picking")
                try {
                    picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    })
                } catch (_: ActivityNotFoundException) {
                    updateStatus("no_picker")
                }
            }
            "ask" -> {
                val id = request.optInt("id", -1)
                val question = request.optString("text").trim()
                if (id < 0) return
                if (!ready || busy || question.isEmpty() || question.length > 4000) {
                    answer(reply, id, "تعذر إرسال الرسالة للنموذج. تأكد أنه جاهز وأن الرسالة لا تتجاوز ٤٠٠٠ حرف.", false)
                    return
                }
                client = reply
                updateStatus("thinking")
                ai.ask(question) { text ->
                    if (!closed.get() && !isFinishing) {
                        val ok = text.isNotBlank() && !text.startsWith("تعذر توليد الإجابة:") &&
                            text != "يرجى تحميل النموذج وتشغيله أولاً"
                        val visible = if (ok) text else "تعذر توليد رد محلي. جرّب رسالة أقصر أو أعد فتح التطبيق."
                        answer(reply, id, visible, ok)
                        updateStatus("ready")
                    }
                }
            }
        }
    }

    private fun importModel(uri: Uri) {
        if (!importInProgress.compareAndSet(false, true)) {
            updateStatus("retry_import")
            return
        }
        updateStatus("importing")
        val context = applicationContext
        Thread({
            var temporary: File? = null
            var imported = false
            try {
                val staged = File.createTempFile("gemma_import_", ".tmp", context.filesDir)
                temporary = staged
                val source = context.contentResolver.openInputStream(uri) ?: throw IOException()
                source.use { from ->
                    staged.outputStream().buffered().use { to ->
                        val buffer = ByteArray(256 * 1024)
                        while (!closed.get()) {
                            val count = from.read(buffer)
                            if (count < 0) break
                            to.write(buffer, 0, count)
                        }
                    }
                }
                if (closed.get()) return@Thread
                if (staged.length() == 0L) throw IOException()
                // Publish only a complete copy at the absolute path AIEngine expects.
                Os.rename(staged.absolutePath, File(context.filesDir, "gemma.task").absolutePath)
                imported = true
            } catch (_: Exception) {
                // The original document was opened read-only and is not changed.
            } finally {
                temporary?.delete()
                importInProgress.set(false)
            }
            runOnUiThread {
                if (!closed.get() && !isFinishing) {
                    if (imported) loadModel() else updateStatus("import_error")
                }
            }
        }, "Gemma file import").start()
    }

    private fun loadModel() {
        updateStatus("loading")
        ai.loadModel { success, _ ->
            if (!closed.get() && !isFinishing) updateStatus(if (success) "ready" else "load_error")
        }
    }

    private fun updateStatus(next: String) {
        phase = next
        ready = next == "ready" || next == "thinking"
        busy = next in setOf("picking", "importing", "loading", "thinking")
        postStatus()
    }

    private fun postStatus() {
        client?.let {
            post(it, JSONObject().put("type", "status").put("phase", phase).put("ready", ready).put("busy", busy))
        }
    }

    private fun answer(reply: JavaScriptReplyProxy, id: Int, text: String, ok: Boolean) {
        post(reply, JSONObject().put("type", "answer").put("id", id).put("text", text).put("ok", ok))
    }

    private fun post(reply: JavaScriptReplyProxy, content: JSONObject) {
        // The old page can go away while an import or inference is pending.
        runCatching { reply.postMessage(content.toString()) }
    }

    override fun onDestroy() {
        closed.set(true)
        client = null
        if (::ai.isInitialized) ai.close()
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }

    private companion object {
        const val HOST = "appassets.androidplatform.net"
        const val ORIGIN = "https://$HOST"
        const val PAGE = "$ORIGIN/assets/index.html"
        val importInProgress = AtomicBoolean(false)
    }
}
