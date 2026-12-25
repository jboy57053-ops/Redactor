package com.example.textredactor

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

private const val DOUBLE_TAP_WINDOW_MS = 400L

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
    private val mainHandler = Handler(Looper.getMainLooper())
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null
    private var lastTapElapsedMs = 0L

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
                override fun onClicked(controller: AccessibilityButtonController) {
                    try {
                        val saved = loadSavedPrefs(applicationContext)
                        if (saved.accessibilityTriggerMode == ACCESSIBILITY_TRIGGER_SINGLE_TAP) {
                            lastTapElapsedMs = 0L
                            triggerScreenRedaction(Display.DEFAULT_DISPLAY)
                        } else {
                            val now = SystemClock.elapsedRealtime()
                            val delta = now - lastTapElapsedMs
                            if (lastTapElapsedMs > 0L && delta in 1L..DOUBLE_TAP_WINDOW_MS) {
                                lastTapElapsedMs = 0L
                                triggerScreenRedaction(Display.DEFAULT_DISPLAY)
                            } else {
                                lastTapElapsedMs = now
                            }
                        }
                    } catch (t: Throwable) {
                        showToast("Screen redaction failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
                    }
                }
            }
            buttonCallback = callback
            accessibilityButtonController.registerAccessibilityButtonCallback(callback, mainHandler)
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
                    var rawArgbBitmap: Bitmap? = null
                    var reducedBitmap: Bitmap? = null
                    var scaledSource: Bitmap? = null
                    var redactedBitmap: Bitmap? = null
                    var recognizer: TextRecognizer? = null

                    try {
                        val colorSpace = screenshot.colorSpace
                        hwBitmap = try {
                            if (colorSpace != null) {
                                Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, colorSpace)
                            } else {
                                Bitmap.wrapHardwareBuffer(
                                    screenshot.hardwareBuffer,
                                    ColorSpace.get(ColorSpace.Named.SRGB)
                                )
                            }
                        } catch (_: Throwable) {
                            null
                        }

                        if (hwBitmap != null) {
                            rawArgbBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, true)
                        }
                    } catch (t: Throwable) {
                        showToast("Screenshot read failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
                        return
                    } finally {
                        try {
                            screenshot.hardwareBuffer.close()
                        } catch (_: Throwable) {
                        }
                        if (hwBitmap != null && !hwBitmap.isRecycled) {
                            hwBitmap.recycle()
                        }
                    }

                    val decoded = rawArgbBitmap
                    if (decoded == null) {
                        showToast("Could not decode screenshot")
                        return
                    }

                    try {
                        val saved = loadSavedPrefs(applicationContext)
                        val activeFilters = buildActiveFilters(saved)
                        val activeSensitiveWords = getActiveSensitiveWords(saved)
                        if (activeFilters.isEmpty()) {
                            showToast("Set at least one filter before using screen redactor")
                            return
                        }

                        reducedBitmap = reduceBitmapByPercentage(decoded, saved.screenshotReductionPercent)
                        val candidateForMaxDim = reducedBitmap ?: decoded
                        scaledSource = scaleBitmapToMaxDimension(candidateForMaxDim, saved.maxDimension)
                        val source = scaledSource ?: candidateForMaxDim

                        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        val (resultBmp, breakdown) = redactBitmapWithBreakdown(
                            recognizer = recognizer,
                            source = source,
                            filters = activeFilters,
                            boundingBoxScale = saved.boundingBoxScale,
                            scanFiveAngles = saved.scanFiveAngles,
                            scanAnglesEnabled = saved.scanFiveAngles,
                            scanAngles = saved.scanAngles,
                            sensitiveWords = activeSensitiveWords,
                            doublePassEnabled = saved.doublePassEnabled
                        )
                        redactedBitmap = resultBmp

                        if (saved.dontSaveIfNoRedaction && breakdown.totalCount == 0) {
                            showToast("No redactions found; screenshot not saved")
                            return
                        }

                        val baseName = "Redacted_Screen_${System.currentTimeMillis()}"
                        val filename = "$baseName.png"
                        var savedOk = false
                        try {
                            saveImageToPictures(applicationContext, filename) { out ->
                                redactedBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            appendRedactedHistoryNames(applicationContext, listOf(filename))
                            savedOk = true
                        } catch (_: Throwable) {
                            // Still show toast even if saving fails
                        }

                        var txtSaved = false
                        if (saved.extractTextInfoOnRedacted && savedOk) {
                            try {
                                val visionText = Tasks.await(
                                    recognizer.process(InputImage.fromBitmap(source, 0))
                                )
                                val detectedWords = visionText.textBlocks
                                    .flatMap { b -> b.lines.flatMap { l -> l.text.split(Regex("\\s+")) } }
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .distinct()
                                saveExtractedTextToDocuments(applicationContext, baseName, detectedWords)
                                txtSaved = true
                            } catch (_: Throwable) {
                            }
                        }

                        val message = if (saved.separateThreeRoleCount) {
                            "Starts with = ${breakdown.startsWithCount}\n" +
                                "Ends With = ${breakdown.endsWithCount}\n" +
                                "Contains = ${breakdown.containsCount}\n" +
                                "Words have been filtered separated on each role" +
                                if (txtSaved) "\nText info exported" else ""
                        } else {
                            "[${breakdown.totalCount}] Words have been filtered check your gallary" +
                                if (txtSaved) " (.txt saved)" else ""
                        }
                        showToast(message)
                    } catch (t: Throwable) {
                        showToast("Redaction error: ${t.localizedMessage ?: t.javaClass.simpleName}")
                    } finally {
                        try {
                            recognizer?.close()
                        } catch (_: Throwable) {
                        }
                        if (scaledSource != null && scaledSource !== reducedBitmap && scaledSource !== decoded && !scaledSource.isRecycled) {
                            scaledSource.recycle()
                        }
                        if (reducedBitmap != null && reducedBitmap !== decoded && !reducedBitmap.isRecycled) {
                            reducedBitmap.recycle()
                        }
                        if (!decoded.isRecycled) {
                            decoded.recycle()
                        }
                        if (redactedBitmap != null && !redactedBitmap.isRecycled) {
                            redactedBitmap.recycle()
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    showToast("Screenshot blocked or failed (code $errorCode)")
                }
            }
        )
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            buttonCallback?.let {
                try {
                    accessibilityButtonController.unregisterAccessibilityButtonCallback(it)
                } catch (_: Throwable) {
                }
            }
        }
        buttonCallback = null
        captureExecutor.shutdown()
        super.onDestroy()
    }
}
