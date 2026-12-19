package com.rafiq.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import java.util.concurrent.Executors

class AIEngine(context: Context) {

    private val appContext = context.applicationContext

    private val executor =
        Executors.newSingleThreadExecutor()

    private val mainHandler =
        Handler(Looper.getMainLooper())

    private var engine: LlmInference? = null

    private val modelFile =
        File(appContext.filesDir, "gemma.task")

    fun hasModel(): Boolean {
        return modelFile.isFile &&
            modelFile.length() > 0
    }

    fun loadModel(
        callback: (Boolean, String) -> Unit
    ) {
        executor.execute {
            try {
                if (!hasModel()) {
                    mainHandler.post {
                        callback(
                            false,
                            "ملف النموذج غير موجود"
                        )
                    }
                    return@execute
                }

                engine?.close()
                engine = null

                val options =
                    LlmInference.LlmInferenceOptions
                        .builder()
                        .setModelPath(modelFile.absolutePath)
                        .setMaxTokens(1024)
                        .build()

                engine = LlmInference.createFromOptions(
                    appContext,
                    options
                )

                mainHandler.post {
                    callback(
                        true,
                        "محرك الذكاء الاصطناعي جاهز"
                    )
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(
                        false,
                        "تعذر تشغيل النموذج: ${e.message}"
                    )
                }
            }
        }
    }

    fun ask(
        question: String,
        callback: (String) -> Unit
    ) {
        executor.execute {
            try {
                val model = engine

                if (model == null) {
                    mainHandler.post {
                        callback(
                            "يرجى تحميل النموذج وتشغيله أولاً"
                        )
                    }
                    return@execute
                }

                val prompt =
                    "أجب باللغة العربية بوضوح:\n$question"

                val response =
                    model.generateResponse(prompt)

                mainHandler.post {
                    callback(response.trim())
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(
                        "تعذر توليد الإجابة: ${e.message}"
                    )
                }
            }
        }
    }

    fun close() {
        executor.execute {
            engine?.close()
            engine = null
        }

        executor.shutdown()
    }
}
