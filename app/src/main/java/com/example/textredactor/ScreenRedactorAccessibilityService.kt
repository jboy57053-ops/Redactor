package com.example.textredactor

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

data class ScreenRedactionResult(
    val bitmap: Bitmap,
    val filteredWordsCount: Int,
    val timestampMs: Long
)

object LatestScreenCapture {
    val latestResult = AtomicReference<ScreenRedactionResult?>(null)
}

class ScreenRedactorAccessibilityService : AccessibilityService() {

    private val captureExecutor = Executors.newSingleThreadExecutor()
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
                override fun onClicked(controller: AccessibilityButtonController) {
                    triggerScreenRedaction(Display.DEFAULT_DISPLAY)
                }
            }
            buttonCallback = callback
            accessibilityButtonController.registerAccessibilityButtonCallback(callback)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not needed for button-triggered screen capture
    }

    override fun onInterrupt() {
        // No-op
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun triggerScreenRedaction(displayId: Int) {
        takeScreenshot(
            displayId,
            captureExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    var hwBitmap: Bitmap? = null
                    var capturedBitmap: Bitmap? = null
                    var redactedBitmap: Bitmap? = null

                    try {
                        hwBitmap = Bitmap.wrapHardwareBuffer(
                            screenshot.hardwareBuffer,
                            screenshot.colorSpace
                        )
                        if (hwBitmap != null) {
                            capturedBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, true)
                        }
                    } finally {
                        try {
                            screenshot.hardwareBuffer.close()
                        } catch (_: Exception) {
                        }
                        if (hwBitmap != null && !hwBitmap.isRecycled) {
                            hwBitmap.recycle()
                        }
                    }

                    val source = capturedBitmap ?: return
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                    try {
                        val saved = loadSavedPrefs(applicationContext)
                        val activeFilters = buildActiveFilters(saved)
                        if (activeFilters.isNotEmpty()) {
                            val (resultBmp, wordsCount) = redactBitmapSync(
                                recognizer = recognizer,
                                source = source,
                                filters = activeFilters
                            )
                            redactedBitmap = resultBmp

                            val filename = "Redacted_Screen_${System.currentTimeMillis()}.png"
                            saveImageToPictures(applicationContext, filename) { out ->
                                redactedBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }

                            val previous = LatestScreenCapture.latestResult.getAndSet(
                                ScreenRedactionResult(
                                    bitmap = redactedBitmap.copy(Bitmap.Config.ARGB_8888, false),
                                    filteredWordsCount = wordsCount,
                                    timestampMs = System.currentTimeMillis()
                                )
                            )
                            previous?.bitmap?.let {
                                if (!it.isRecycled) it.recycle()
                            }

                            val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                )
                                putExtra(EXTRA_FROM_SCREENSHOT_REDACTOR, true)
                            }
                            applicationContext.startActivity(launchIntent)
                        }
                    } finally {
                        recognizer.close()
                        if (!source.isRecycled) {
                            source.recycle()
                        }
                        if (redactedBitmap != null && !redactedBitmap.isRecycled) {
                            redactedBitmap.recycle()
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    // Screenshot failed on current screen or API restriction
                }
            }
        )
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            buttonCallback?.let {
                accessibilityButtonController.unregisterAccessibilityButtonCallback(it)
            }
        }
        buttonCallback = null
        captureExecutor.shutdown()
        super.onDestroy()
    }
}
