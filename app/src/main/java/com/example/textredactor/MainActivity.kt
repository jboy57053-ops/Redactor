package com.example.textredactor

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Surface
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

const val EXTRA_FROM_SCREENSHOT_REDACTOR = "extra_from_screenshot_redactor"
const val ACCESSIBILITY_TRIGGER_DOUBLE_TAP = "double_tap"
const val ACCESSIBILITY_TRIGGER_SINGLE_TAP = "single_tap"
private const val MAX_HISTORY_ITEMS = 100
private const val MAX_CUSTOM_ANGLES = 15
private const val MAX_SENSITIVE_WORDS = 100

private const val PREFS_NAME = "text_redactor_prefs"

private const val KEY_LETTERS_1 = "letters_1"
private const val KEY_ENDS_1 = "ends_1"
private const val KEY_STARTS_1 = "starts_1"
private const val KEY_CONTAINS_1 = "contains_1"
private const val KEY_MODE_1 = "mode_1"
private const val KEY_COLOR_1 = "color_1"

private const val KEY_LETTERS_2 = "letters_2"
private const val KEY_ENDS_2 = "ends_2"
private const val KEY_STARTS_2 = "starts_2"
private const val KEY_CONTAINS_2 = "contains_2"
private const val KEY_MODE_2 = "mode_2"
private const val KEY_COLOR_2 = "color_2"

private const val KEY_MAX_DIMENSION = "max_dimension"
private const val KEY_PDF_IMAGE_RESOLUTION = "pdf_image_resolution"
private const val KEY_AUTO_DELETE_ORIGINAL = "auto_delete_original"
private const val KEY_SCAN_FIVE_ANGLES = "scan_five_angles"
private const val KEY_SCAN_ANGLES_LIST = "scan_angles_list"
private const val KEY_DONT_SAVE_IF_NO_REDACTION = "dont_save_if_no_redaction"
private const val KEY_EXTRACT_TEXT_INFO = "extract_text_info_on_redacted"
private const val KEY_SENSITIVE_WORDS_LIST = "sensitive_words_list"
private const val KEY_BOUNDING_BOX_SCALE = "bounding_box_scale"
private const val KEY_SCREENSHOT_REDUCTION_PERCENT = "screenshot_reduction_percent"
private const val KEY_ACCESSIBILITY_TRIGGER_MODE = "accessibility_trigger_mode"
private const val KEY_SEPARATE_THREE_ROLE_COUNT = "separate_three_role_count"
private const val KEY_REDACTION_HISTORY = "redaction_history"

const val MODE_SAL = "Sal Mode"
const val MODE_LETRA = "Letra Mode"
private const val MAX_SELECTED_PHOTOS = 85

private val DIMENSION_PRESETS = listOf(400, 600, 800, 1200, 1500, 2000, 2500, 3000)
private val PDF_RESOLUTION_PRESETS = listOf(450, 960, 2100, 2400, 3000, 3500)
private val SCREENSHOT_REDUCTION_PERCENT_PRESETS = listOf(0, 10, 20, 25, 30, 40, 50, 60, 75)
private val COLOR_OPTIONS = listOf("White", "Black", "Red", "Green", "Blue")
private val BOUNDING_BOX_SCALE_STEPS = listOf(1f, 1.2f, 1.35f, 1.5f, 1.75f, 1.85f, 1.9f, 2f, 2.25f, 2.5f)
private val DEFAULT_SCAN_ANGLES = listOf(0, 45, 90, 315, 270)

private data class StagedCameraShot(
    val file: File,
    val uri: Uri
)

data class RedactionBreakdown(
    val startsWithCount: Int,
    val endsWithCount: Int,
    val containsCount: Int
) {
    val totalCount: Int
        get() = startsWithCount + endsWithCount + containsCount
}

private object PptxSlideCache {
    @Volatile
    private var cachedUri: Uri? = null

    @Volatile
    private var cachedSlides: List<List<String>> = emptyList()

    @Synchronized
    fun getOrLoad(context: Context, uri: Uri): List<List<String>> {
        if (cachedUri == uri && cachedSlides.isNotEmpty()) {
            return cachedSlides
        }
        val parsed = extractPptxSlides(context, uri)
        cachedUri = uri
        cachedSlides = parsed
        return parsed
    }

    @Synchronized
    fun clear() {
        cachedUri = null
        cachedSlides = emptyList()
    }
}

private fun formatScaleLabel(value: Float): String {
    val roundedInt = value.roundToInt()
    return if (abs(value - roundedInt.toFloat()) < 0.0001f) {
        roundedInt.toString()
    } else {
        value.toString().trimEnd('0').trimEnd('.')
    }
}

fun colorNameToAndroidColor(colorName: String): Int {
    return when (colorName) {
        "White" -> Color.WHITE
        "Black" -> Color.BLACK
        "Red" -> Color.RED
        "Green" -> Color.GREEN
        "Blue" -> Color.BLUE
        else -> Color.BLACK
    }
}

private data class ColoredRect(
    val rect: Rect,
    val colorInt: Int
)

private data class CharEntry(
    val ch: Char,
    val lowerCh: Char,
    val box: Rect?
)

private data class IndexedChar(
    val entryIndex: Int,
    val lowerCh: Char
)

data class FilterConfig(
    val letters: String,
    val endsWith: Boolean,
    val startsWith: Boolean,
    val contains: Boolean,
    val mode: String,
    val colorName: String
)

data class SavedSettings(
    val f1: FilterConfig,
    val f2: FilterConfig,
    val maxDimension: Int,
    val pdfImageResolution: Int,
    val autoDeleteOriginal: Boolean,
    val scanFiveAngles: Boolean = false,
    val scanAngles: List<Int> = DEFAULT_SCAN_ANGLES,
    val dontSaveIfNoRedaction: Boolean = false,
    val extractTextInfoOnRedacted: Boolean = false,
    val sensitiveWords: List<String> = emptyList(),
    val boundingBoxScale: Float = 2f,
    val screenshotReductionPercent: Int = 0,
    val accessibilityTriggerMode: String = ACCESSIBILITY_TRIGGER_DOUBLE_TAP,
    val separateThreeRoleCount: Boolean = false,
    val historyFileNames: List<String> = emptyList()
)

fun shouldExtractTextInfoOnRedacted(context: Context): Boolean {
    return loadSavedPrefs(context).extractTextInfoOnRedacted
}

fun buildActiveFilters(saved: SavedSettings): List<FilterConfig> {
    return buildList {
        if (saved.f1.letters.isNotBlank() && (saved.f1.endsWith || saved.f1.startsWith || saved.f1.contains)) {
            add(saved.f1.copy(letters = saved.f1.letters.trim().lowercase()))
        }
        if (saved.f2.letters.isNotBlank() && (saved.f2.endsWith || saved.f2.startsWith || saved.f2.contains)) {
            add(saved.f2.copy(letters = saved.f2.letters.trim().lowercase()))
        }
    }
}

private enum class SelectionSource {
    NONE,
    IMAGES,
    FOLDER_IMAGES,
    DOCUMENT,
    CAMERA_QUEUE
}

class MainActivity : ComponentActivity() {
    private var screenshotTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_FROM_SCREENSHOT_REDACTOR, false) == true) {
            screenshotTick++
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color(0xFF0F1115)
                ) {
                    BatchPhotoRedactorScreen(screenshotTick = screenshotTick)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FROM_SCREENSHOT_REDACTOR, false)) {
            screenshotTick++
        }
    }
}

private fun encodeAngles(angles: List<Int>): String {
    return angles.filter { it in 0..360 }.take(MAX_CUSTOM_ANGLES).joinToString(",")
}

private fun decodeAngles(raw: String?): List<Int> {
    if (raw.isNullOrBlank()) return DEFAULT_SCAN_ANGLES
    val parsed = raw.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 0..360 }
        .take(MAX_CUSTOM_ANGLES)
    return if (parsed.isNotEmpty()) parsed else DEFAULT_SCAN_ANGLES
}

private fun encodeSensitiveWords(words: List<String>): String {
    return words
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_SENSITIVE_WORDS)
        .joinToString("\n")
}

private fun decodeSensitiveWords(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split("\n")
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_SENSITIVE_WORDS)
}

private fun encodeHistory(names: List<String>): String {
    return names.take(MAX_HISTORY_ITEMS).joinToString("\n") { it.replace("\n", " ") }
}

private fun decodeHistory(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_HISTORY_ITEMS)
}

fun appendRedactedHistoryNames(context: Context, newNames: List<String>): List<String> {
    if (newNames.isEmpty()) return loadSavedPrefs(context).historyFileNames
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing = decodeHistory(prefs.getString(KEY_REDACTION_HISTORY, ""))
    val updated = (newNames.reversed() + existing).distinct().take(MAX_HISTORY_ITEMS)
    prefs.edit().putString(KEY_REDACTION_HISTORY, encodeHistory(updated)).apply()
    return updated
}

fun loadSavedPrefs(context: Context): SavedSettings {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val f1 = FilterConfig(
        letters = prefs.getString(KEY_LETTERS_1, "M") ?: "M",
        endsWith = prefs.getBoolean(KEY_ENDS_1, true),
        startsWith = prefs.getBoolean(KEY_STARTS_1, false),
        contains = prefs.getBoolean(KEY_CONTAINS_1, false),
        mode = prefs.getString(KEY_MODE_1, MODE_SAL) ?: MODE_SAL,
        colorName = prefs.getString(KEY_COLOR_1, "Black") ?: "Black"
    )
    val f2 = FilterConfig(
        letters = prefs.getString(KEY_LETTERS_2, "") ?: "",
        endsWith = prefs.getBoolean(KEY_ENDS_2, false),
        startsWith = prefs.getBoolean(KEY_STARTS_2, true),
        contains = prefs.getBoolean(KEY_CONTAINS_2, false),
        mode = prefs.getString(KEY_MODE_2, MODE_SAL) ?: MODE_SAL,
        colorName = prefs.getString(KEY_COLOR_2, "Black") ?: "Black"
    )
    val savedDim = prefs.getInt(KEY_MAX_DIMENSION, 1200)
    val validDim = if (savedDim in DIMENSION_PRESETS) {
        savedDim
    } else {
        DIMENSION_PRESETS.minByOrNull { abs(it - savedDim) } ?: 1200
    }

    val savedPdfRes = prefs.getInt(KEY_PDF_IMAGE_RESOLUTION, 2100)
    val validPdfRes = if (savedPdfRes in PDF_RESOLUTION_PRESETS) savedPdfRes else 2100

    val autoDelete = prefs.getBoolean(KEY_AUTO_DELETE_ORIGINAL, false)
    val scanFiveAngles = prefs.getBoolean(KEY_SCAN_FIVE_ANGLES, false)
    val scanAngles = decodeAngles(prefs.getString(KEY_SCAN_ANGLES_LIST, null))
    val dontSaveIfNoRedaction = prefs.getBoolean(KEY_DONT_SAVE_IF_NO_REDACTION, false)
    val extractTextInfo = prefs.getBoolean(KEY_EXTRACT_TEXT_INFO, false)
    val sensitiveWords = decodeSensitiveWords(prefs.getString(KEY_SENSITIVE_WORDS_LIST, ""))

    val rawScale = prefs.getFloat(KEY_BOUNDING_BOX_SCALE, 2f)
    val validScale = BOUNDING_BOX_SCALE_STEPS.minByOrNull { abs(it - rawScale) } ?: 2f

    val savedReduction = prefs.getInt(KEY_SCREENSHOT_REDUCTION_PERCENT, 0)
    val validReduction = if (savedReduction in SCREENSHOT_REDUCTION_PERCENT_PRESETS) {
        savedReduction
    } else {
        SCREENSHOT_REDUCTION_PERCENT_PRESETS.minByOrNull { abs(it - savedReduction) } ?: 0
    }

    val savedTrigger = prefs.getString(KEY_ACCESSIBILITY_TRIGGER_MODE, ACCESSIBILITY_TRIGGER_DOUBLE_TAP)
    val validTrigger = if (savedTrigger == ACCESSIBILITY_TRIGGER_SINGLE_TAP) {
        ACCESSIBILITY_TRIGGER_SINGLE_TAP
    } else {
        ACCESSIBILITY_TRIGGER_DOUBLE_TAP
    }

    val separateRoleCount = prefs.getBoolean(KEY_SEPARATE_THREE_ROLE_COUNT, false)
    val history = decodeHistory(prefs.getString(KEY_REDACTION_HISTORY, ""))

    return SavedSettings(
        f1 = f1,
        f2 = f2,
        maxDimension = validDim,
        pdfImageResolution = validPdfRes,
        autoDeleteOriginal = autoDelete,
        scanFiveAngles = scanFiveAngles,
        scanAngles = scanAngles,
        dontSaveIfNoRedaction = dontSaveIfNoRedaction,
        extractTextInfoOnRedacted = extractTextInfo,
        sensitiveWords = sensitiveWords,
        boundingBoxScale = validScale,
        screenshotReductionPercent = validReduction,
        accessibilityTriggerMode = validTrigger,
        separateThreeRoleCount = separateRoleCount,
        historyFileNames = history
    )
}

private fun savePrefs(
    context: Context,
    f1: FilterConfig,
    f2: FilterConfig,
    maxDimension: Int,
    pdfImageResolution: Int,
    autoDeleteOriginal: Boolean,
    scanFiveAngles: Boolean,
    scanAngles: List<Int>,
    dontSaveIfNoRedaction: Boolean,
    extractTextInfoOnRedacted: Boolean,
    sensitiveWords: List<String>,
    boundingBoxScale: Float,
    screenshotReductionPercent: Int,
    accessibilityTriggerMode: String,
    separateThreeRoleCount: Boolean,
    historyFileNames: List<String>
) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LETTERS_1, f1.letters)
        .putBoolean(KEY_ENDS_1, f1.endsWith)
        .putBoolean(KEY_STARTS_1, f1.startsWith)
        .putBoolean(KEY_CONTAINS_1, f1.contains)
        .putString(KEY_MODE_1, f1.mode)
        .putString(KEY_COLOR_1, f1.colorName)
        .putString(KEY_LETTERS_2, f2.letters)
        .putBoolean(KEY_ENDS_2, f2.endsWith)
        .putBoolean(KEY_STARTS_2, f2.startsWith)
        .putBoolean(KEY_CONTAINS_2, f2.contains)
        .putString(KEY_MODE_2, f2.mode)
        .putString(KEY_COLOR_2, f2.colorName)
        .putInt(KEY_MAX_DIMENSION, maxDimension)
        .putInt(KEY_PDF_IMAGE_RESOLUTION, pdfImageResolution)
        .putBoolean(KEY_AUTO_DELETE_ORIGINAL, autoDeleteOriginal)
        .putBoolean(KEY_SCAN_FIVE_ANGLES, scanFiveAngles)
        .putString(KEY_SCAN_ANGLES_LIST, encodeAngles(scanAngles))
        .putBoolean(KEY_DONT_SAVE_IF_NO_REDACTION, dontSaveIfNoRedaction)
        .putBoolean(KEY_EXTRACT_TEXT_INFO, extractTextInfoOnRedacted)
        .putString(KEY_SENSITIVE_WORDS_LIST, encodeSensitiveWords(sensitiveWords))
        .putFloat(KEY_BOUNDING_BOX_SCALE, boundingBoxScale)
        .putInt(KEY_SCREENSHOT_REDUCTION_PERCENT, screenshotReductionPercent)
        .putString(KEY_ACCESSIBILITY_TRIGGER_MODE, accessibilityTriggerMode)
        .putBoolean(KEY_SEPARATE_THREE_ROLE_COUNT, separateThreeRoleCount)
        .putString(KEY_REDACTION_HISTORY, encodeHistory(historyFileNames))
        .apply()
}

private fun exportSettingsToJson(settings: SavedSettings): String {
    fun filterToJson(f: FilterConfig) = JSONObject().apply {
        put("letters", f.letters)
        put("endsWith", f.endsWith)
        put("startsWith", f.startsWith)
        put("contains", f.contains)
        put("mode", f.mode)
        put("colorName", f.colorName)
    }
    return JSONObject().apply {
        put("version", 3)
        put("f1", filterToJson(settings.f1))
        put("f2", filterToJson(settings.f2))
        put("maxDimension", settings.maxDimension)
        put("pdfImageResolution", settings.pdfImageResolution)
        put("autoDeleteOriginal", settings.autoDeleteOriginal)
        put("scanFiveAngles", settings.scanFiveAngles)
        put("scanAngles", JSONArray(settings.scanAngles))
        put("dontSaveIfNoRedaction", settings.dontSaveIfNoRedaction)
        put("extractTextInfoOnRedacted", settings.extractTextInfoOnRedacted)
        put("sensitiveWords", JSONArray(settings.sensitiveWords))
        put("boundingBoxScale", settings.boundingBoxScale.toDouble())
        put("screenshotReductionPercent", settings.screenshotReductionPercent)
        put("accessibilityTriggerMode", settings.accessibilityTriggerMode)
        put("separateThreeRoleCount", settings.separateThreeRoleCount)
    }.toString(2)
}

private fun importSettingsFromJson(jsonText: String, fallback: SavedSettings): SavedSettings {
    val root = JSONObject(jsonText)
    fun jsonToFilter(obj: JSONObject?, default: FilterConfig): FilterConfig {
        if (obj == null) return default
        return FilterConfig(
            letters = obj.optString("letters", default.letters),
            endsWith = obj.optBoolean("endsWith", default.endsWith),
            startsWith = obj.optBoolean("startsWith", default.startsWith),
            contains = obj.optBoolean("contains", default.contains),
            mode = obj.optString("mode", default.mode).let {
                if (it == MODE_LETRA) MODE_LETRA else MODE_SAL
            },
            colorName = obj.optString("colorName", default.colorName).let {
                if (it in COLOR_OPTIONS) it else "Black"
            }
        )
    }

    val anglesArray = root.optJSONArray("scanAngles")
    val parsedAngles = if (anglesArray != null) {
        buildList {
            for (i in 0 until anglesArray.length()) {
                val v = anglesArray.optInt(i, -1)
                if (v in 0..360) add(v)
            }
        }.take(MAX_CUSTOM_ANGLES).ifEmpty { DEFAULT_SCAN_ANGLES }
    } else {
        fallback.scanAngles
    }

    val parsedSensitiveWords = root.optJSONArray("sensitiveWords")?.let { arr ->
        buildList {
            for (i in 0 until arr.length()) {
                val w = arr.optString(i, "").trim().lowercase()
                if (w.isNotEmpty()) add(w)
            }
        }.distinct().take(MAX_SENSITIVE_WORDS)
    } ?: fallback.sensitiveWords

    val dim = root.optInt("maxDimension", fallback.maxDimension)
    val validDim = if (dim in DIMENSION_PRESETS) dim else fallback.maxDimension

    val pdfRes = root.optInt("pdfImageResolution", fallback.pdfImageResolution)
    val validPdfRes = if (pdfRes in PDF_RESOLUTION_PRESETS) pdfRes else fallback.pdfImageResolution

    val reduction = root.optInt("screenshotReductionPercent", fallback.screenshotReductionPercent)
    val validReduction = if (reduction in SCREENSHOT_REDUCTION_PERCENT_PRESETS) {
        reduction
    } else {
        fallback.screenshotReductionPercent
    }

    val rawScale = root.optDouble("boundingBoxScale", fallback.boundingBoxScale.toDouble()).toFloat()
    val validScale = BOUNDING_BOX_SCALE_STEPS.minByOrNull { abs(it - rawScale) } ?: fallback.boundingBoxScale

    val trigger = root.optString("accessibilityTriggerMode", fallback.accessibilityTriggerMode)
    val validTrigger = if (trigger == ACCESSIBILITY_TRIGGER_SINGLE_TAP) {
        ACCESSIBILITY_TRIGGER_SINGLE_TAP
    } else {
        ACCESSIBILITY_TRIGGER_DOUBLE_TAP
    }

    return SavedSettings(
        f1 = jsonToFilter(root.optJSONObject("f1"), fallback.f1),
        f2 = jsonToFilter(root.optJSONObject("f2"), fallback.f2),
        maxDimension = validDim,
        pdfImageResolution = validPdfRes,
        autoDeleteOriginal = root.optBoolean("autoDeleteOriginal", fallback.autoDeleteOriginal),
        scanFiveAngles = root.optBoolean("scanFiveAngles", fallback.scanFiveAngles),
        scanAngles = parsedAngles,
        dontSaveIfNoRedaction = root.optBoolean("dontSaveIfNoRedaction", fallback.dontSaveIfNoRedaction),
        extractTextInfoOnRedacted = root.optBoolean(
            "extractTextInfoOnRedacted",
            fallback.extractTextInfoOnRedacted
        ),
        sensitiveWords = parsedSensitiveWords,
        boundingBoxScale = validScale,
        screenshotReductionPercent = validReduction,
        accessibilityTriggerMode = validTrigger,
        separateThreeRoleCount = root.optBoolean("separateThreeRoleCount", fallback.separateThreeRoleCount),
        historyFileNames = fallback.historyFileNames
    )
}

private fun saveExtractedTextToDocuments(context: Context, baseName: String, words: List<String>) {
    val cleanBase = baseName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_")
    val fileName = "$cleanBase.txt"
    val content = if (words.isEmpty()) "(No words detected)" else words.joinToString(separator = "\n")

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/TextRedactor")
        }
        val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            return
        }
    }

    @Suppress("DEPRECATION")
    val docsDir = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
        "TextRedactor"
    ).apply { mkdirs() }
    File(docsDir, fileName).writeText(content, Charsets.UTF_8)
}

private fun resolveDisplayFileName(context: Context, uri: Uri, fallbackPrefix: String): String {
    try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1) {
                    val name = cursor.getString(idx)?.trim()
                    if (!name.isNullOrEmpty()) return name
                }
            }
        }
    } catch (_: Exception) {
    }
    val tail = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
    return if (!tail.isNullOrBlank()) tail else "$fallbackPrefix.bin"
}

private fun isImageFileNameOrMime(name: String, mime: String?): Boolean {
    val cleanMime = mime?.lowercase().orEmpty()
    if (cleanMime.startsWith("image/")) return true
    val lowerName = name.lowercase()
    return lowerName.endsWith(".jpg") ||
        lowerName.endsWith(".jpeg") ||
        lowerName.endsWith(".png") ||
        lowerName.endsWith(".webp") ||
        lowerName.endsWith(".heic") ||
        lowerName.endsWith(".heif")
}

private fun collectImageUrisFromFolder(context: Context, treeUri: Uri): List<Uri> {
    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val result = mutableListOf<Uri>()
    val queue = ArrayDeque<String>()
    queue.add(rootDocId)
    val visited = mutableSetOf<String>()

    while (queue.isNotEmpty() && result.size < MAX_SELECTED_PHOTOS) {
        val docId = queue.removeFirst()
        if (!visited.add(docId)) continue

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        try {
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext() && result.size < MAX_SELECTED_PHOTOS) {
                    val childId = if (idIdx != -1) cursor.getString(idIdx) else null ?: continue
                    val childName = if (nameIdx != -1) cursor.getString(nameIdx).orEmpty() else ""
                    val childMime = if (mimeIdx != -1) cursor.getString(mimeIdx) else null

                    if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        queue.add(childId)
                    } else if (isImageFileNameOrMime(childName, childMime)) {
                        result.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId))
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    return result
}

private fun createTempCameraCaptureFile(context: Context, shotIndex: Int): File {
    val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
    return File(dir, "CameraCapture_${System.currentTimeMillis()}_$shotIndex.jpg")
}

private data class AccelerometerOrientation(
    val rotation: Int,
    val uiRotationDegrees: Float
)

@Composable
private fun rememberAccelerometerOrientation(): AccelerometerOrientation {
    val context = LocalContext.current
    var state by remember {
        mutableStateOf(AccelerometerOrientation(rotation = Surface.ROTATION_0, uiRotationDegrees = 0f))
    }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
                val x = event.values.getOrNull(0) ?: 0f
                val y = event.values.getOrNull(1) ?: 0f

                if (abs(x) > abs(y) && abs(x) > 4.5f) {
                    val next = if (x > 0f) {
                        AccelerometerOrientation(rotation = Surface.ROTATION_90, uiRotationDegrees = 90f)
                    } else {
                        AccelerometerOrientation(rotation = Surface.ROTATION_270, uiRotationDegrees = -90f)
                    }
                    if (next != state) {
                        state = next
                    }
                } else if (abs(y) > abs(x) && abs(y) > 4.5f) {
                    val next = AccelerometerOrientation(rotation = Surface.ROTATION_0, uiRotationDegrees = 0f)
                    if (next != state) {
                        state = next
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    return state
}

@Composable
private fun CustomCameraCaptureScreen(
    stagedCount: Int,
    lastPreviewBitmap: Bitmap?,
    onCapturePhoto: (File, Uri) -> Unit,
    onConfirmOk: () -> Unit,
    onCancelAll: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val accelOrientation = rememberAccelerometerOrientation()
    val animatedUiRotation by animateFloatAsState(
        targetValue = accelOrientation.uiRotationDegrees,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "camera_accel_ui_rotation"
    )

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var isCapturing by remember { mutableStateOf(false) }

    LaunchedEffect(accelOrientation.rotation) {
        imageCapture.targetRotation = accelOrientation.rotation
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            try {
                val provider = cameraProviderFuture.get()
                boundProvider = provider
                val preview = Preview.Builder()
                    .setTargetRotation(accelOrientation.rotation)
                    .build()
                    .also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                imageCapture.targetRotation = accelOrientation.rotation
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Camera preview failed: ${e.localizedMessage ?: e.javaClass.simpleName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)
        onDispose {
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { if (!isCapturing) onCancelAll() },
                modifier = Modifier.rotate(animatedUiRotation),
                colors = ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFFD32F2F),
                    contentColor = androidx.compose.ui.graphics.Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Cancel", fontWeight = FontWeight.SemiBold)
            }

            Surface(
                modifier = Modifier.rotate(animatedUiRotation),
                shape = RoundedCornerShape(14.dp),
                color = androidx.compose.ui.graphics.Color(0xCC12151C),
                border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF4A5568))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(androidx.compose.ui.graphics.Color(0xFF1F2430)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (lastPreviewBitmap != null && !lastPreviewBitmap.isRecycled) {
                            Image(
                                bitmap = lastPreviewBitmap.asImageBitmap(),
                                contentDescription = "Last capture preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Text(
                        text = "Pics: $stagedCount",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { if (!isCapturing && stagedCount > 0) onConfirmOk() },
                enabled = !isCapturing && stagedCount > 0,
                modifier = Modifier.rotate(animatedUiRotation),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = {
                    if (isCapturing) return@Button
                    isCapturing = true
                    imageCapture.targetRotation = accelOrientation.rotation
                    val outFile = createTempCameraCaptureFile(context, stagedCount + 1)
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    imageCapture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                isCapturing = false
                                val savedUri = Uri.fromFile(outFile)
                                onCapturePhoto(outFile, savedUri)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                isCapturing = false
                                outFile.delete()
                                Toast.makeText(
                                    context,
                                    "Capture failed: ${exception.localizedMessage ?: exception.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                },
                enabled = !isCapturing,
                modifier = Modifier
                    .size(72.dp)
                    .rotate(animatedUiRotation),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color.White,
                    contentColor = androidx.compose.ui.graphics.Color.Black
                )
            ) {
                Text(if (isCapturing) "..." else "Snap", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.width(64.dp))
        }
    }
}

@Composable
private fun TopRightCameraLogoButton(onClick: () -> Unit, enabled: Boolean) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ComposeCanvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val color = androidx.compose.ui.graphics.Color.White
            val strokeW = size.minDimension * 0.085f
            val bodyTop = h * 0.28f
            val bodyHeight = h * 0.50f
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.10f, bodyTop),
                size = Size(w * 0.80f, bodyHeight),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                style = Stroke(width = strokeW)
            )
            val turretPath = Path().apply {
                moveTo(w * 0.32f, bodyTop)
                lineTo(w * 0.38f, h * 0.16f)
                lineTo(w * 0.62f, h * 0.16f)
                lineTo(w * 0.68f, bodyTop)
            }
            drawPath(
                path = turretPath,
                color = color,
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(
                color = color,
                radius = size.minDimension * 0.15f,
                center = Offset(w * 0.50f, bodyTop + bodyHeight * 0.50f),
                style = Stroke(width = strokeW)
            )
        }
    }
}

@Composable
private fun SensitiveWordsDialog(
    words: List<String>,
    onAddWord: (String) -> Unit,
    onRemoveWord: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var showAddInput by remember { mutableStateOf(false) }
    var wordInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sensitive Words (${words.size}/$MAX_SENSITIVE_WORDS)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (words.size < MAX_SENSITIVE_WORDS) {
                    TextButton(
                        onClick = {
                            wordInput = ""
                            errorText = null
                            showAddInput = true
                        }
                    ) {
                        Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (words.isEmpty()) {
                    Text(
                        text = "No sensitive words added yet. Tap + to add a word.",
                        fontSize = 13.sp,
                        color = androidx.compose.ui.graphics.Color(0xFF9AA3B5)
                    )
                } else {
                    words.forEachIndexed { idx, word ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = androidx.compose.ui.graphics.Color(0xFF1D222D),
                            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = word,
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "✕",
                                    color = androidx.compose.ui.graphics.Color(0xFFFF7A66),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onRemoveWord(idx) }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        }
    )

    if (showAddInput) {
        AlertDialog(
            onDismissRequest = { showAddInput = false },
            title = { Text("Add Sensitive Word") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = wordInput,
                        onValueChange = {
                            wordInput = it
                            errorText = null
                        },
                        singleLine = true,
                        label = { Text("Exact word (e.g. become)") }
                    )
                    if (errorText != null) {
                        Text(
                            text = errorText!!,
                            color = androidx.compose.ui.graphics.Color(0xFFFF7A66),
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleaned = wordInput.trim().lowercase()
                    when {
                        cleaned.isEmpty() -> errorText = "Enter a word"
                        words.contains(cleaned) -> errorText = "Already in the list"
                        words.size >= MAX_SENSITIVE_WORDS -> errorText = "Max $MAX_SENSITIVE_WORDS words"
                        else -> {
                            onAddWord(cleaned)
                            showAddInput = false
                        }
                    }
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddInput = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ScanFromDifferentAnglesSection(
    enabled: Boolean,
    checked: Boolean,
    angles: List<Int>,
    onToggleChecked: (Boolean) -> Unit,
    onAddAngle: (Int) -> Unit,
    onRemoveAngle: (Int) -> Unit
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var angleInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = androidx.compose.ui.graphics.Color(0xFF151820),
        border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF282E3D))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onToggleChecked(!checked) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, enabled = enabled, onCheckedChange = { onToggleChecked(it) })
                Text(
                    text = "Scan From Different Angles",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White
                )
            }

            Text(
                text = "Selected angles",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = androidx.compose.ui.graphics.Color(0xFFCBD2E1)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                angles.forEachIndexed { idx, angle ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = androidx.compose.ui.graphics.Color(0xFF1D222D),
                        border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152)),
                        modifier = Modifier.clickable(enabled = enabled && angles.size > 1) {
                            onRemoveAngle(idx)
                        }
                    ) {
                        Text(
                            text = "${angle}°",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    if (angles.size >= MAX_CUSTOM_ANGLES) {
                        Toast.makeText(context, "Max $MAX_CUSTOM_ANGLES angles", Toast.LENGTH_SHORT).show()
                        return@OutlinedButton
                    }
                    angleInput = ""
                    errorText = null
                    showAddDialog = true
                },
                enabled = enabled && angles.size < MAX_CUSTOM_ANGLES,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Angle (0 to 360)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = angleInput,
                        onValueChange = { raw ->
                            angleInput = raw.filter { it.isDigit() }.take(3)
                            errorText = null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("Integer angle") }
                    )
                    if (errorText != null) {
                        Text(
                            text = errorText!!,
                            color = androidx.compose.ui.graphics.Color(0xFFFF7A66),
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = angleInput.toIntOrNull()
                    if (value == null || value !in 0..360) {
                        errorText = "Enter an integer from 0 to 360"
                    } else {
                        onAddAngle(value)
                        showAddDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ScreenshotResolutionRow(reductionPercent: Int, onCycleReduction: () -> Unit) {
    Surface(
        onClick = onCycleReduction,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = androidx.compose.ui.graphics.Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ScreenshotResolution", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = androidx.compose.ui.graphics.Color(0xFF12151C),
                border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152))
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(
                        text = "-$reductionPercent%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessibilityTriggerModeSelector(selectedMode: String, onSelectMode: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Accessibility Trigger", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isDouble = selectedMode == ACCESSIBILITY_TRIGGER_DOUBLE_TAP
            val isSingle = selectedMode == ACCESSIBILITY_TRIGGER_SINGLE_TAP
            if (isDouble) {
                Button(onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_DOUBLE_TAP) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Double Tap", fontSize = 12.sp, maxLines = 1)
                }
            } else {
                OutlinedButton(onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_DOUBLE_TAP) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Double Tap", fontSize = 12.sp, maxLines = 1)
                }
            }
            if (isSingle) {
                Button(onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_SINGLE_TAP) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Single Tap", fontSize = 12.sp, maxLines = 1)
                }
            } else {
                OutlinedButton(onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_SINGLE_TAP) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Single Tap", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BoundingBoxSizeSliderControl(selectedValue: Float, steps: List<Float>, onValueChange: (Float) -> Unit) {
    val safeIndex = steps.indexOfFirst { abs(it - selectedValue) < 0.0001f }.coerceAtLeast(0)
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    fun indexFromX(xPx: Float): Int {
        if (trackWidthPx <= 0f || steps.size <= 1) return safeIndex
        val fraction = (xPx / trackWidthPx).coerceIn(0f, 1f)
        return (fraction * steps.lastIndex).roundToInt().coerceIn(0, steps.lastIndex)
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Change Bounding-Box Size", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(steps, trackWidthPx) {
                    detectTapGestures { offset ->
                        val nextIdx = indexFromX(offset.x)
                        if (nextIdx != safeIndex) onValueChange(steps[nextIdx])
                    }
                }
                .pointerInput(steps, trackWidthPx) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val nextIdx = indexFromX(change.position.x)
                        if (nextIdx != safeIndex) onValueChange(steps[nextIdx])
                    }
                }
        ) {
            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val thumbW = 16.dp.toPx()
                val horizontalPad = thumbW / 2f
                val usableW = (w - thumbW).coerceAtLeast(1f)
                val count = steps.size
                val stepFraction = if (count > 1) safeIndex.toFloat() / (count - 1).toFloat() else 0f
                val thumbCenterX = horizontalPad + (usableW * stepFraction)

                drawLine(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), Offset(0f, midY), Offset(w, midY), 2.5.dp.toPx(), StrokeCap.Round)
                for (i in 0 until count) {
                    val f = if (count > 1) i.toFloat() / (count - 1).toFloat() else 0f
                    val tx = horizontalPad + (usableW * f)
                    val tickHalfH = if (i == 0 || i == count - 1) 11.dp.toPx() else 7.dp.toPx()
                    drawLine(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f), Offset(tx, midY - tickHalfH), Offset(tx, midY + tickHalfH), 2.dp.toPx(), StrokeCap.Round)
                }
                val thumbH = 34.dp.toPx()
                drawRoundRect(androidx.compose.ui.graphics.Color(0xFFFF7A66), Offset(thumbCenterX - thumbW / 2f, midY - thumbH / 2f), Size(thumbW, thumbH), CornerRadius(4.dp.toPx(), 4.dp.toPx()))
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = androidx.compose.ui.graphics.Color(0xFF12151C),
            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152))
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(formatScaleLabel(steps[safeIndex]), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White)
            }
        }
    }
}

@Composable
private fun ThreeBarsMenuButton(onClick: () -> Unit, enabled: Boolean) {
    Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        ComposeCanvas(modifier = Modifier.size(width = 24.dp, height = 18.dp)) {
            val barHeight = size.height * 0.16f
            val spacing = (size.height - barHeight * 3f) / 2f
            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)
            for (i in 0 until 3) {
                drawRoundRect(androidx.compose.ui.graphics.Color.White, Offset(0f, i * (barHeight + spacing)), Size(size.width, barHeight), radius)
            }
        }
    }
}

@Composable
private fun GearIconButton(onClick: () -> Unit, enabled: Boolean) {
    Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        ComposeCanvas(modifier = Modifier.size(24.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension * 0.34f
            val innerR = size.minDimension * 0.14f
            val toothLen = size.minDimension * 0.13f
            val toothWidth = size.minDimension * 0.15f
            for (i in 0 until 8) {
                val angle = (i * 45.0) * (PI / 180.0)
                drawCircle(androidx.compose.ui.graphics.Color.White, toothWidth * 0.55f, Offset(cx + cos(angle).toFloat() * (outerR + toothLen * 0.35f), cy + sin(angle).toFloat() * (outerR + toothLen * 0.35f)))
            }
            drawCircle(androidx.compose.ui.graphics.Color.White, outerR, Offset(cx, cy), style = Stroke(width = size.minDimension * 0.12f))
            drawCircle(androidx.compose.ui.graphics.Color.White, innerR, Offset(cx, cy), style = Stroke(width = size.minDimension * 0.1f))
        }
    }
}

@Composable
private fun EyeIconButton(isClosed: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        ComposeCanvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val strokeW = size.minDimension * 0.09f
            val eyePath = Path().apply {
                moveTo(w * 0.12f, h * 0.5f)
                cubicTo(w * 0.30f, h * 0.20f, w * 0.70f, h * 0.20f, w * 0.88f, h * 0.5f)
                cubicTo(w * 0.70f, h * 0.80f, w * 0.30f, h * 0.80f, w * 0.12f, h * 0.5f)
                close()
            }
            drawPath(eyePath, androidx.compose.ui.graphics.Color.White, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (!isClosed) {
                drawCircle(androidx.compose.ui.graphics.Color.White, size.minDimension * 0.13f, Offset(w * 0.5f, h * 0.5f))
            } else {
                drawLine(androidx.compose.ui.graphics.Color.White, Offset(w * 0.18f, h * 0.82f), Offset(w * 0.82f, h * 0.18f), strokeW * 1.15f, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun WavyProgressIndicator(progress: Float, isActiveWave: Boolean, modifier: Modifier = Modifier) {
    val speedFactor by animateFloatAsState(if (isActiveWave) 1f else 0f, tween(1000, easing = FastOutSlowInEasing), label = "wave_speed")
    val amplitudeFactor by animateFloatAsState(if (isActiveWave) 1f else 0f, tween(1000, easing = FastOutSlowInEasing), label = "wave_amp")
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isActiveWave) {
        if (!isActiveWave) return@LaunchedEffect
        var lastNanos = 0L
        val baseRadPerSec = (2.0 * PI * 1.15).toFloat()
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dt * baseRadPerSec * speedFactor) % (2.0 * PI).toFloat()
                }
                lastNanos = frameNanos
            }
        }
    }

    val clamped = progress.coerceIn(0f, 1f)
    ComposeCanvas(modifier = modifier.height(24.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val activeW = w * clamped
        if (activeW < w - 1f) {
            drawLine(androidx.compose.ui.graphics.Color(0xFF28312E), Offset(activeW.coerceAtLeast(0f), midY), Offset(w, midY), 3.dp.toPx(), StrokeCap.Round)
        }
        if (activeW > 1f) {
            val waveAmp = (h * 0.24f).coerceAtLeast(2.5f) * amplitudeFactor
            val wavelength = 28.dp.toPx().coerceAtLeast(14f)
            val path = Path()
            val steps = (activeW / 6f).toInt().coerceAtLeast(4)
            for (s in 0..steps) {
                val x = (activeW * s) / steps.toFloat()
                val y = midY + sin(((2.0 * PI * x) / wavelength) - phase).toFloat() * waveAmp
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, androidx.compose.ui.graphics.Color(0xFFFF7A66), style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun ColorPickerDialog(onSelectColor: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a color", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                COLOR_OPTIONS.forEach { colorName ->
                    OutlinedButton(onClick = { onSelectColor(colorName); onDismiss() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Text(colorName)
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun FilterEditorSection(
    label: String,
    letters: String,
    hideLetters: Boolean,
    onLettersChange: (String) -> Unit,
    endsWith: Boolean,
    startsWith: Boolean,
    contains: Boolean,
    onToggleEnds: () -> Unit,
    onToggleStarts: () -> Unit,
    onToggleContains: () -> Unit,
    mode: String,
    onModeChange: (String) -> Unit,
    onOpenColorDialog: () -> Unit
) {
    val modes = listOf(MODE_SAL, MODE_LETRA)
    val visualTransformation = if (hideLetters) PasswordVisualTransformation('•') else VisualTransformation.None

    OutlinedTextField(
        value = letters,
        onValueChange = onLettersChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = visualTransformation,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = endsWith, onClick = onToggleEnds, label = { Text("Ends with", fontSize = 12.sp) }, modifier = Modifier.weight(1f))
        FilterChip(selected = startsWith, onClick = onToggleStarts, label = { Text("Starts with", fontSize = 12.sp) }, modifier = Modifier.weight(1f))
        FilterChip(selected = contains, onClick = onToggleContains, label = { Text("Contains", fontSize = 12.sp) }, modifier = Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        modes.forEach { m ->
            if (mode == m) {
                Button(onClick = { onModeChange(m) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text(m) }
            } else {
                OutlinedButton(onClick = { onModeChange(m) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text(m) }
            }
        }
    }
    OutlinedButton(onClick = onOpenColorDialog, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
        Text("Change bounding box color")
    }
}

fun scaleBitmapToMaxDimension(source: Bitmap, maxDimension: Int): Bitmap {
    if (maxDimension <= 0) return source.copy(Bitmap.Config.ARGB_8888, false)
    val w = source.width
    val h = source.height
    if (w <= maxDimension && h <= maxDimension) return source.copy(Bitmap.Config.ARGB_8888, false)
    val scale = maxDimension.toFloat() / maxOf(w, h).toFloat()
    return Bitmap.createScaledBitmap(source, (w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1), true)
}

fun reduceBitmapByPercentage(source: Bitmap, reductionPercent: Int): Bitmap {
    val clamped = reductionPercent.coerceIn(0, 90)
    if (clamped == 0) return source.copy(Bitmap.Config.ARGB_8888, false)
    val factor = (100f - clamped) / 100f
    return Bitmap.createScaledBitmap(source, (source.width * factor).roundToInt().coerceAtLeast(1), (source.height * factor).roundToInt().coerceAtLeast(1), true)
}

private fun createOcrEnhancedBitmap(source: Bitmap): Bitmap {
    val boosted = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(boosted)
    val contrast = 1.75f
    val translate = -0.14f * 255f
    val matrix = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(matrix)
        isAntiAlias = true
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    return boosted
}

private fun createDimmedWhiteOnBlackBoostBitmap(source: Bitmap): Bitmap {
    val boosted = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(boosted)
    val luminance = ColorMatrix().apply { setSaturation(0f) }
    val lift = ColorMatrix(
        floatArrayOf(
            2.4f, 0f, 0f, 0f, 48f,
            0f, 2.4f, 0f, 0f, 48f,
            0f, 0f, 2.4f, 0f, 48f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    luminance.postConcat(lift)
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(luminance)
        isAntiAlias = true
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    return boosted
}

private fun replacePreviewBitmap(current: Bitmap?, next: Bitmap?): Bitmap? {
    if (current != null && current !== next && !current.isRecycled) current.recycle()
    return next
}

private fun resolveMediaStoreImageUri(context: Context, uri: Uri): Uri {
    if (uri.authority == MediaStore.AUTHORITY && !uri.path.orEmpty().contains("/picker/")) return uri
    val numericId = uri.lastPathSegment.orEmpty().substringAfterLast(':').toLongOrNull()
    if (numericId != null) return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, numericId)
    try {
        context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                if (idx != -1) return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(idx))
            }
        }
    } catch (_: Exception) {
    }
    return uri
}

private fun tryDeleteDirectly(context: Context, uri: Uri): Boolean {
    val targetUri = resolveMediaStoreImageUri(context, uri)
    return try {
        val deleted = context.contentResolver.delete(targetUri, null, null)
        if (deleted > 0) true else if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.deleteDocument(context.contentResolver, uri) else false
    } catch (_: Exception) {
        false
    }
}

@Composable
fun BatchPhotoRedactorScreen(screenshotTick: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { loadSavedPrefs(context) }

    var selectionSource by remember { mutableStateOf(SelectionSource.NONE) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var stagedCameraShots by remember { mutableStateOf<List<StagedCameraShot>>(emptyList()) }
    var isCameraUiOpen by remember { mutableStateOf(false) }
    var selectedDocUri by remember { mutableStateOf<Uri?>(null) }
    var selectedDocFileName by remember { mutableStateOf<String?>(null) }
    var docPageCount by remember { mutableIntStateOf(0) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var isDrawerOpen by remember { mutableStateOf(false) }
    var drawerWidthPx by remember { mutableIntStateOf(0) }
    var showAdvanceSettings by remember { mutableStateOf(false) }
    var hideTargetLetters by remember { mutableStateOf(true) }
    var activeColorDialogTarget by remember { mutableStateOf<Int?>(null) }
    var maxDimension by remember { mutableStateOf(initial.maxDimension) }
    var pdfImageResolution by remember { mutableStateOf(initial.pdfImageResolution) }
    var autoDeleteOriginal by remember { mutableStateOf(initial.autoDeleteOriginal) }
    var scanFiveAngles by remember { mutableStateOf(initial.scanFiveAngles) }
    var scanAngles by remember { mutableStateOf(initial.scanAngles) }
    var dontSaveIfNoRedaction by remember { mutableStateOf(initial.dontSaveIfNoRedaction) }
    var extractTextInfoOnRedacted by remember { mutableStateOf(initial.extractTextInfoOnRedacted) }
    var sensitiveWords by remember { mutableStateOf(initial.sensitiveWords) }
    var showSensitiveWordsDialog by remember { mutableStateOf(false) }
    var boundingBoxScale by remember { mutableFloatStateOf(initial.boundingBoxScale) }
    var screenshotReductionPercent by remember { mutableIntStateOf(initial.screenshotReductionPercent) }
    var accessibilityTriggerMode by remember { mutableStateOf(initial.accessibilityTriggerMode) }
    var separateThreeRoleCount by remember { mutableStateOf(initial.separateThreeRoleCount) }
    var historyFileNames by remember { mutableStateOf(initial.historyFileNames) }
    var pendingDeleteUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    var letters1 by remember { mutableStateOf(initial.f1.letters) }
    var ends1 by remember { mutableStateOf(initial.f1.endsWith) }
    var starts1 by remember { mutableStateOf(initial.f1.startsWith) }
    var contains1 by remember { mutableStateOf(initial.f1.contains) }
    var mode1 by remember { mutableStateOf(initial.f1.mode) }
    var color1 by remember { mutableStateOf(initial.f1.colorName) }

    var letters2 by remember { mutableStateOf(initial.f2.letters) }
    var ends2 by remember { mutableStateOf(initial.f2.endsWith) }
    var starts2 by remember { mutableStateOf(initial.f2.startsWith) }
    var contains2 by remember { mutableStateOf(initial.f2.contains) }
    var mode2 by remember { mutableStateOf(initial.f2.mode) }
    var color2 by remember { mutableStateOf(initial.f2.colorName) }

    var isProcessing by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableStateOf(0f) }
    var progressPercent by remember { mutableIntStateOf(0) }
    var photosProcessedCount by remember { mutableIntStateOf(0) }
    var totalPhotosCount by remember { mutableIntStateOf(0) }
    var showProgressUi by remember { mutableStateOf(false) }
    var summaryResultText by remember { mutableStateOf("") }

    fun collectCurrentFilters(): List<FilterConfig> = buildList {
        if (letters1.isNotBlank() && (ends1 || starts1 || contains1)) {
            add(FilterConfig(letters1.trim().lowercase(), ends1, starts1, contains1, mode1, color1))
        }
        if (letters2.isNotBlank() && (ends2 || starts2 || contains2)) {
            add(FilterConfig(letters2.trim().lowercase(), ends2, starts2, contains2, mode2, color2))
        }
    }

    fun clearStagedCameraShots() {
        stagedCameraShots.forEach { runCatching { it.file.delete() } }
        stagedCameraShots = emptyList()
    }

    LaunchedEffect(isDrawerOpen) {
        if (!isDrawerOpen) hideTargetLetters = true
    }

    DisposableEffect(Unit) {
        onDispose {
            hideTargetLetters = true
            previewBitmap = replacePreviewBitmap(previewBitmap, null)
            clearStagedCameraShots()
            PptxSlideCache.clear()
        }
    }

    LaunchedEffect(screenshotTick) {
        if (screenshotTick <= 0) return@LaunchedEffect
        val captured = LatestScreenCapture.latestResult.getAndSet(null)
        if (captured != null) {
            PptxSlideCache.clear()
            clearStagedCameraShots()
            selectionSource = SelectionSource.NONE
            selectedUris = emptyList()
            selectedDocUri = null
            selectedDocFileName = null
            docPageCount = 0
            currentIndex = 0
            showProgressUi = true
            progressFraction = 1f
            progressPercent = 100
            photosProcessedCount = 1
            totalPhotosCount = 1
            val reducedCapture = reduceBitmapByPercentage(captured.bitmap, screenshotReductionPercent)
            val displayCapture = scaleBitmapToMaxDimension(reducedCapture, maxDimension)
            if (reducedCapture !== displayCapture && !reducedCapture.isRecycled) reducedCapture.recycle()
            previewBitmap = replacePreviewBitmap(previewBitmap, displayCapture)

            val shotName = "Screenshot_${System.currentTimeMillis()}"
            if (extractTextInfoOnRedacted) {
                withContext(Dispatchers.IO) {
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    try {
                        val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(captured.bitmap, 0)))
                        val detectedWords = visionText.textBlocks.flatMap { b -> b.lines.flatMap { l -> l.text.split(Regex("\\s+")) } }
                            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                        saveExtractedTextToDocuments(context, shotName, detectedWords)
                    } catch (_: Exception) {
                    } finally {
                        recognizer.close()
                    }
                }
            }

            summaryResultText = if (extractTextInfoOnRedacted) {
                "${captured.filteredWordsCount} Words have been filtered (Text info exported)"
            } else {
                "${captured.filteredWordsCount} Words have been filtered (Screen Capture)"
            }
            if (!captured.bitmap.isRecycled) captured.bitmap.recycle()
        }
    }

    val animatedProgressFraction by animateFloatAsState(progressFraction, tween(500, easing = FastOutSlowInEasing), label = "page_progress")
    val targetOffsetX = if (isDrawerOpen) 0 else -(if (drawerWidthPx > 0) drawerWidthPx else 1200)
    val animatedDrawerOffsetX by animateIntOffsetAsState(IntOffset(targetOffsetX, 0), tween(if (isDrawerOpen) 220 else 200, easing = FastOutSlowInEasing), label = "drawer_offset")

    fun persistCurrent(
        l1: String = letters1, e1: Boolean = ends1, s1: Boolean = starts1, c1: Boolean = contains1, m1: String = mode1, col1: String = color1,
        l2: String = letters2, e2: Boolean = ends2, s2: Boolean = starts2, c2: Boolean = contains2, m2: String = mode2, col2: String = color2,
        dim: Int = maxDimension, pdfRes: Int = pdfImageResolution, autoDel: Boolean = autoDeleteOriginal,
        fiveAngles: Boolean = scanFiveAngles, angles: List<Int> = scanAngles,
        skipSaveIfZero: Boolean = dontSaveIfNoRedaction, extractInfo: Boolean = extractTextInfoOnRedacted,
        sensWords: List<String> = sensitiveWords,
        boxScale: Float = boundingBoxScale, screenshotReduction: Int = screenshotReductionPercent,
        triggerMode: String = accessibilityTriggerMode, separateRoles: Boolean = separateThreeRoleCount,
        history: List<String> = historyFileNames
    ) {
        savePrefs(
            context, FilterConfig(l1, e1, s1, c1, m1, col1), FilterConfig(l2, e2, s2, c2, m2, col2),
            dim, pdfRes, autoDel, fiveAngles, angles, skipSaveIfZero, extractInfo, sensWords,
            boxScale, screenshotReduction, triggerMode, separateRoles, history
        )
    }

    fun currentSavedSettingsSnapshot() = SavedSettings(
        FilterConfig(letters1, ends1, starts1, contains1, mode1, color1),
        FilterConfig(letters2, ends2, starts2, contains2, mode2, color2),
        maxDimension, pdfImageResolution, autoDeleteOriginal, scanFiveAngles, scanAngles,
        dontSaveIfNoRedaction, extractTextInfoOnRedacted, sensitiveWords, boundingBoxScale,
        screenshotReductionPercent, accessibilityTriggerMode, separateThreeRoleCount, historyFileNames
    )

    val exportSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val json = exportSettingsToJson(currentSavedSettingsSnapshot())
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                withContext(Dispatchers.Main) { Toast.makeText(context, "Settings exported", Toast.LENGTH_SHORT).show() }
            }.onFailure { e ->
                withContext(Dispatchers.Main) { Toast.makeText(context, "Export failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() } ?: error("Empty file")
                val imported = importSettingsFromJson(raw, currentSavedSettingsSnapshot())
                withContext(Dispatchers.Main) {
                    letters1 = imported.f1.letters; ends1 = imported.f1.endsWith; starts1 = imported.f1.startsWith; contains1 = imported.f1.contains; mode1 = imported.f1.mode; color1 = imported.f1.colorName
                    letters2 = imported.f2.letters; ends2 = imported.f2.endsWith; starts2 = imported.f2.startsWith; contains2 = imported.f2.contains; mode2 = imported.f2.mode; color2 = imported.f2.colorName
                    maxDimension = imported.maxDimension; pdfImageResolution = imported.pdfImageResolution; autoDeleteOriginal = imported.autoDeleteOriginal
                    scanFiveAngles = imported.scanFiveAngles; scanAngles = imported.scanAngles
                    dontSaveIfNoRedaction = imported.dontSaveIfNoRedaction; extractTextInfoOnRedacted = imported.extractTextInfoOnRedacted
                    sensitiveWords = imported.sensitiveWords
                    boundingBoxScale = imported.boundingBoxScale; screenshotReductionPercent = imported.screenshotReductionPercent
                    accessibilityTriggerMode = imported.accessibilityTriggerMode; separateThreeRoleCount = imported.separateThreeRoleCount
                    persistCurrent()
                    Toast.makeText(context, "Settings imported", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { e ->
                withContext(Dispatchers.Main) { Toast.makeText(context, "Import failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val deletePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val toRemove = pendingDeleteUris
        pendingDeleteUris = emptyList()
        if (result.resultCode == Activity.RESULT_OK && toRemove.isNotEmpty()) {
            selectedUris = selectedUris.filterNot { it in toRemove }
            if (selectedUris.isEmpty() && selectionSource == SelectionSource.IMAGES) {
                selectionSource = SelectionSource.NONE
                previewBitmap = replacePreviewBitmap(previewBitmap, null)
                currentIndex = 0
            }
            Toast.makeText(context, "Original images deleted", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) isCameraUiOpen = true else Toast.makeText(context, "Camera permission is required", Toast.LENGTH_SHORT).show()
    }

    val totalSelectedItems = when (selectionSource) {
        SelectionSource.IMAGES, SelectionSource.FOLDER_IMAGES -> selectedUris.size
        SelectionSource.CAMERA_QUEUE -> stagedCameraShots.size
        SelectionSource.DOCUMENT -> docPageCount
        SelectionSource.NONE -> 0
    }

    fun startRedactionBatch() {
        if (totalSelectedItems == 0) return
        val activeFilters = collectCurrentFilters()
        if (activeFilters.isEmpty()) {
            Toast.makeText(context, "Set at least one target filter first", Toast.LENGTH_SHORT).show()
            return
        }

        val sourceSnapshot = selectionSource
        val urisSnapshot = selectedUris
        val cameraShotsSnapshot = stagedCameraShots
        val docUriSnapshot = selectedDocUri
        val docNameSnapshot = selectedDocFileName
        val total = totalSelectedItems
        val targetMaxDim = maxDimension
        val targetPdfRes = pdfImageResolution
        val shouldDeleteOriginals = autoDeleteOriginal && sourceSnapshot == SelectionSource.IMAGES
        val shouldScanAngles = scanFiveAngles
        val anglesSnapshot = scanAngles.toList()
        val shouldSkipZeroRedactionSave = dontSaveIfNoRedaction
        val shouldExtractTextInfo = extractTextInfoOnRedacted
        val sensitiveWordsSnapshot = sensitiveWords.toList()
        val activeBoxScale = boundingBoxScale
        val shouldSeparateRoles = separateThreeRoleCount

        isProcessing = true
        showProgressUi = true
        summaryResultText = ""
        progressFraction = 0f
        progressPercent = 0
        photosProcessedCount = 0
        totalPhotosCount = total

        scope.launch(Dispatchers.IO) {
            var totalStarts = 0
            var totalEnds = 0
            var totalContains = 0
            var skippedZeroCount = 0
            var extractedDocsCount = 0
            val directlyDeletedUris = mutableListOf<Uri>()
            val needsPermissionUris = mutableListOf<Uri>()
            val recordedNames = mutableListOf<String>()
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            try {
                for (index in 0 until total) {
                    var bmp: Bitmap? = null
                    var processed: Bitmap? = null
                    try {
                        val sourceBmp = when (sourceSnapshot) {
                            SelectionSource.IMAGES, SelectionSource.FOLDER_IMAGES ->
                                loadSafeScaledBitmap(context, urisSnapshot[index], targetMaxDim)
                            SelectionSource.CAMERA_QUEUE ->
                                loadSafeScaledBitmap(context, cameraShotsSnapshot[index].uri, targetMaxDim)
                            SelectionSource.DOCUMENT ->
                                docUriSnapshot?.let { renderDocumentPageBitmap(context, it, index, targetPdfRes) }
                            SelectionSource.NONE -> null
                        }
                        bmp = sourceBmp

                        if (sourceBmp != null) {
                            val (redactedBmp, breakdown) = redactBitmapWithBreakdown(
                                recognizer = recognizer,
                                source = sourceBmp,
                                filters = activeFilters,
                                boundingBoxScale = activeBoxScale,
                                scanAnglesEnabled = shouldScanAngles,
                                scanAngles = anglesSnapshot,
                                sensitiveWords = sensitiveWordsSnapshot
                            )
                            processed = redactedBmp
                            totalStarts += breakdown.startsWithCount
                            totalEnds += breakdown.endsWithCount
                            totalContains += breakdown.containsCount

                            if (shouldSkipZeroRedactionSave && breakdown.totalCount == 0) {
                                skippedZeroCount++
                            } else {
                                val prefix = if (sourceSnapshot == SelectionSource.CAMERA_QUEUE) "Redacted_Camera" else "Redacted"
                                val baseName = "${prefix}_${System.currentTimeMillis()}_${index + 1}"
                                val filename = "$baseName.png"
                                saveImageToPictures(context, filename) { out -> redactedBmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
                                recordedNames.add(filename)

                                if (shouldExtractTextInfo) {
                                    val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(sourceBmp, 0)))
                                    val detectedWords = visionText.textBlocks
                                        .flatMap { b -> b.lines.flatMap { l -> l.text.split(Regex("\\s+")) } }
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                    saveExtractedTextToDocuments(context, baseName, detectedWords)
                                    extractedDocsCount++
                                }

                                if (shouldDeleteOriginals && index in urisSnapshot.indices) {
                                    val sourceUri = urisSnapshot[index]
                                    if (tryDeleteDirectly(context, sourceUri)) directlyDeletedUris.add(sourceUri)
                                    else needsPermissionUris.add(resolveMediaStoreImageUri(context, sourceUri))
                                }
                            }

                            if (index == total - 1) {
                                val smallPreview = scaleBitmapToMaxDimension(redactedBmp, targetMaxDim)
                                withContext(Dispatchers.Main) {
                                    currentIndex = index
                                    previewBitmap = replacePreviewBitmap(previewBitmap, smallPreview)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        processed?.let { if (!it.isRecycled) it.recycle() }
                        bmp?.let { if (!it.isRecycled) it.recycle() }
                    }

                    val doneCount = index + 1
                    withContext(Dispatchers.Main) {
                        photosProcessedCount = doneCount
                        progressFraction = doneCount.toFloat() / total.toFloat()
                        progressPercent = (progressFraction * 100f).toInt().coerceIn(0, 100)
                    }
                }

                if (sourceSnapshot == SelectionSource.CAMERA_QUEUE) {
                    cameraShotsSnapshot.forEach { runCatching { it.file.delete() } }
                }

                val historyEntries = buildList {
                    if (sourceSnapshot == SelectionSource.DOCUMENT && !docNameSnapshot.isNullOrBlank()) add(docNameSnapshot)
                    addAll(recordedNames)
                }
                val updatedHistory = appendRedactedHistoryNames(context, historyEntries)

                withContext(Dispatchers.Main) {
                    if (sourceSnapshot == SelectionSource.CAMERA_QUEUE) {
                        stagedCameraShots = emptyList()
                        selectionSource = SelectionSource.NONE
                        currentIndex = 0
                    }
                    historyFileNames = updatedHistory
                    if (shouldDeleteOriginals) {
                        val remaining = selectedUris.filterNot { it in directlyDeletedUris }
                        selectedUris = remaining
                        if (remaining.isEmpty()) selectionSource = SelectionSource.NONE
                        val distinctToDelete = needsPermissionUris.distinct()
                        if (distinctToDelete.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            runCatching {
                                val deleteIntent = MediaStore.createDeleteRequest(context.contentResolver, distinctToDelete)
                                pendingDeleteUris = urisSnapshot
                                deletePermissionLauncher.launch(IntentSenderRequest.Builder(deleteIntent.intentSender).build())
                            }
                        }
                    }
                    val totalFilteredWords = totalStarts + totalEnds + totalContains
                    val baseSummary = if (shouldSeparateRoles) {
                        "Starts with = $totalStarts | Ends With = $totalEnds | Contains = $totalContains"
                    } else {
                        "$totalFilteredWords Words have been filtered"
                    }
                    val notes = buildList {
                        if (skippedZeroCount > 0) add("$skippedZeroCount not saved")
                        if (extractedDocsCount > 0) add("$extractedDocsCount .txt saved")
                    }
                    summaryResultText = if (notes.isNotEmpty()) "$baseSummary (${notes.joinToString(", ")})" else baseSummary
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
            } finally {
                recognizer.close()
                withContext(Dispatchers.Main) { isProcessing = false }
            }
        }
    }

    if (isCameraUiOpen) {
        CustomCameraCaptureScreen(
            stagedCount = stagedCameraShots.size,
            lastPreviewBitmap = previewBitmap,
            onCapturePhoto = { file, savedUri ->
                val targetMaxDim = maxDimension
                scope.launch(Dispatchers.IO) {
                    val thumb = loadSafeScaledBitmap(context, savedUri, targetMaxDim)
                    withContext(Dispatchers.Main) {
                        PptxSlideCache.clear()
                        selectedUris = emptyList()
                        selectedDocUri = null
                        selectedDocFileName = null
                        docPageCount = 0
                        selectionSource = SelectionSource.CAMERA_QUEUE
                        stagedCameraShots = stagedCameraShots + StagedCameraShot(file, savedUri)
                        currentIndex = stagedCameraShots.lastIndex
                        summaryResultText = ""
                        showProgressUi = false
                        previewBitmap = replacePreviewBitmap(previewBitmap, thumb)
                    }
                }
            },
            onConfirmOk = { isCameraUiOpen = false; startRedactionBatch() },
            onCancelAll = {
                isCameraUiOpen = false
                clearStagedCameraShots()
                if (selectionSource == SelectionSource.CAMERA_QUEUE) {
                    selectionSource = SelectionSource.NONE
                    currentIndex = 0
                    previewBitmap = replacePreviewBitmap(previewBitmap, null)
                }
            }
        )
        return
    }

    if (showSensitiveWordsDialog) {
        SensitiveWordsDialog(
            words = sensitiveWords,
            onAddWord = { word ->
                val next = (sensitiveWords + word).distinct().take(MAX_SENSITIVE_WORDS)
                sensitiveWords = next
                persistCurrent(sensWords = next)
            },
            onRemoveWord = { idx ->
                if (idx in sensitiveWords.indices) {
                    val next = sensitiveWords.filterIndexed { i, _ -> i != idx }
                    sensitiveWords = next
                    persistCurrent(sensWords = next)
                }
            },
            onDismiss = { showSensitiveWordsDialog = false }
        )
    }

    if (activeColorDialogTarget != null) {
        ColorPickerDialog(
            onSelectColor = { chosen ->
                if (activeColorDialogTarget == 1) { color1 = chosen; persistCurrent(col1 = chosen) }
                else if (activeColorDialogTarget == 2) { color2 = chosen; persistCurrent(col2 = chosen) }
            },
            onDismiss = { activeColorDialogTarget = null }
        )
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_SELECTED_PHOTOS)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            PptxSlideCache.clear(); clearStagedCameraShots()
            selectionSource = SelectionSource.IMAGES; selectedUris = uris.take(MAX_SELECTED_PHOTOS)
            selectedDocUri = null; selectedDocFileName = null; docPageCount = 0; currentIndex = 0
            summaryResultText = ""; showProgressUi = false
            previewBitmap = replacePreviewBitmap(previewBitmap, loadSafeScaledBitmap(context, selectedUris[0], maxDimension))
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch(Dispatchers.IO) {
                val found = collectImageUrisFromFolder(context, treeUri)
                val first = found.firstOrNull()?.let { loadSafeScaledBitmap(context, it, maxDimension) }
                withContext(Dispatchers.Main) {
                    if (found.isNotEmpty() && first != null) {
                        PptxSlideCache.clear(); clearStagedCameraShots()
                        selectionSource = SelectionSource.FOLDER_IMAGES; selectedUris = found
                        selectedDocUri = null; selectedDocFileName = null; docPageCount = 0; currentIndex = 0
                        summaryResultText = ""; showProgressUi = false
                        previewBitmap = replacePreviewBitmap(previewBitmap, first)
                    } else {
                        Toast.makeText(context, "No images found in selected folder", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val docName = resolveDisplayFileName(context, uri, "Document")
                    if (!isPdfUri(context, uri)) PptxSlideCache.getOrLoad(context, uri)
                    val pages = inspectDocumentPageCount(context, uri)
                    val first = if (pages > 0) renderDocumentPageBitmap(context, uri, 0, maxDimension) else null
                    withContext(Dispatchers.Main) {
                        if (pages > 0 && first != null) {
                            clearStagedCameraShots()
                            selectionSource = SelectionSource.DOCUMENT; selectedDocUri = uri; selectedDocFileName = docName
                            selectedUris = emptyList(); docPageCount = pages; currentIndex = 0
                            summaryResultText = ""; showProgressUi = false
                            previewBitmap = replacePreviewBitmap(previewBitmap, first)
                        } else {
                            Toast.makeText(context, "Unsupported or empty PDF/PPTX", Toast.LENGTH_SHORT).show()
                        }
                    }
                }.onFailure { e ->
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ThreeBarsMenuButton(onClick = { isDrawerOpen = true }, enabled = !isProcessing)
                TopRightCameraLogoButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) isCameraUiOpen = true
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    enabled = !isProcessing
                )
            }

            Button(onClick = { multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !isProcessing, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Select Image")
            }
            OutlinedButton(onClick = { documentPicker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.presentationml.presentation")) }, enabled = !isProcessing, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Select PDF / PPTX")
            }
            OutlinedButton(onClick = { folderPicker.launch(null) }, enabled = !isProcessing, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Select Photos In Files")
            }

            if (selectionSource == SelectionSource.CAMERA_QUEUE && stagedCameraShots.isNotEmpty()) {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = androidx.compose.ui.graphics.Color(0xFF151820), border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF282E3D))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${stagedCameraShots.size} camera photo(s) staged for redaction", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { startRedactionBatch() }, enabled = !isProcessing, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("OK") }
                            OutlinedButton(onClick = { clearStagedCameraShots(); selectionSource = SelectionSource.NONE; currentIndex = 0; previewBitmap = replacePreviewBitmap(previewBitmap, null) }, enabled = !isProcessing, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("Clear") }
                        }
                    }
                }
            }

            if (showProgressUi) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WavyProgressIndicator(animatedProgressFraction, isProcessing, Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$progressPercent%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White)
                        Text("$photosProcessedCount / $totalPhotosCount", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color(0xFF1A1D24)), contentAlignment = Alignment.Center) {
                val activePreview = previewBitmap
                if (activePreview != null && !activePreview.isRecycled) {
                    Image(activePreview.asImageBitmap(), contentDescription = "Preview", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }

            if (totalSelectedItems > 1) {
                Row(modifier = Modifier.fillMax
