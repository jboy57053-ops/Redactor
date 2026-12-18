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
private const val KEY_DONT_SAVE_SCREENSHOT_IF_NO_REDACTION = "dont_save_screenshot_if_no_redaction"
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
    val dontSaveScreenshotIfNoRedaction: Boolean = false,
    val boundingBoxScale: Float = 2f,
    val screenshotReductionPercent: Int = 0,
    val accessibilityTriggerMode: String = ACCESSIBILITY_TRIGGER_DOUBLE_TAP,
    val separateThreeRoleCount: Boolean = false,
    val historyFileNames: List<String> = emptyList()
)

fun shouldSkipSavingScreenshotOnZeroRedaction(context: Context): Boolean {
    return loadSavedPrefs(context).dontSaveScreenshotIfNoRedaction
}

fun shouldSaveScreenshot(context: Context, filteredWordsCount: Int): Boolean {
    return !shouldSkipSavingScreenshotOnZeroRedaction(context) || filteredWordsCount > 0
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
    val dontSaveScreenshotIfNoRedaction = prefs.getBoolean(KEY_DONT_SAVE_SCREENSHOT_IF_NO_REDACTION, false)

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
        dontSaveScreenshotIfNoRedaction = dontSaveScreenshotIfNoRedaction,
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
    dontSaveScreenshotIfNoRedaction: Boolean,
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
        .putBoolean(KEY_DONT_SAVE_SCREENSHOT_IF_NO_REDACTION, dontSaveScreenshotIfNoRedaction)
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
        put("version", 1)
        put("f1", filterToJson(settings.f1))
        put("f2", filterToJson(settings.f2))
        put("maxDimension", settings.maxDimension)
        put("pdfImageResolution", settings.pdfImageResolution)
        put("autoDeleteOriginal", settings.autoDeleteOriginal)
        put("scanFiveAngles", settings.scanFiveAngles)
        put("scanAngles", JSONArray(settings.scanAngles))
        put("dontSaveIfNoRedaction", settings.dontSaveIfNoRedaction)
        put("dontSaveScreenshotIfNoRedaction", settings.dontSaveScreenshotIfNoRedaction)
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
        dontSaveScreenshotIfNoRedaction = root.optBoolean(
            "dontSaveScreenshotIfNoRedaction",
            fallback.dontSaveScreenshotIfNoRedaction
        ),
        boundingBoxScale = validScale,
        screenshotReductionPercent = validReduction,
        accessibilityTriggerMode = validTrigger,
        separateThreeRoleCount = root.optBoolean("separateThreeRoleCount", fallback.separateThreeRoleCount),
        historyFileNames = fallback.historyFileNames
    )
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
        // Fallback below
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
            // Skip unreadable folder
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
                onClick = {
                    if (!isCapturing) onCancelAll()
                },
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
                onClick = {
                    if (!isCapturing && stagedCount > 0) {
                        onConfirmOk()
                    }
                },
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
private fun TopRightCameraLogoButton(
    onClick: () -> Unit,
    enabled: Boolean
) {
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
                style = Stroke(
                    width = strokeW,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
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
                Checkbox(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = { onToggleChecked(it) }
                )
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
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ScreenshotResolutionRow(
    reductionPercent: Int,
    onCycleReduction: () -> Unit
) {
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
            Text(
                text = "ScreenshotResolution",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = androidx.compose.ui.graphics.Color(0xFF12151C),
                border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152))
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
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
private fun AccessibilityTriggerModeSelector(
    selectedMode: String,
    onSelectMode: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Accessibility Trigger",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = androidx.compose.ui.graphics.Color.White
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isDoubleTap = selectedMode == ACCESSIBILITY_TRIGGER_DOUBLE_TAP
            val isSingleTap = selectedMode == ACCESSIBILITY_TRIGGER_SINGLE_TAP

            if (isDoubleTap) {
                Button(
                    onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_DOUBLE_TAP) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Double Tap", fontSize = 12.sp, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_DOUBLE_TAP) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Double Tap", fontSize = 12.sp, maxLines = 1)
                }
            }

            if (isSingleTap) {
                Button(
                    onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_SINGLE_TAP) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Single Tap", fontSize = 12.sp, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = { onSelectMode(ACCESSIBILITY_TRIGGER_SINGLE_TAP) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Single Tap", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BoundingBoxSizeSliderControl(
    selectedValue: Float,
    steps: List<Float>,
    onValueChange: (Float) -> Unit
) {
    val safeIndex = steps.indexOfFirst { abs(it - selectedValue) < 0.0001f }.coerceAtLeast(0)
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    fun indexFromX(xPx: Float): Int {
        if (trackWidthPx <= 0f || steps.size <= 1) return safeIndex
        val fraction = (xPx / trackWidthPx).coerceIn(0f, 1f)
        return (fraction * (steps.lastIndex)).roundToInt().coerceIn(0, steps.lastIndex)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Change Bounding-Box Size",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = androidx.compose.ui.graphics.Color.White
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(steps, trackWidthPx) {
                    detectTapGestures { offset ->
                        val nextIdx = indexFromX(offset.x)
                        if (nextIdx != safeIndex) {
                            onValueChange(steps[nextIdx])
                        }
                    }
                }
                .pointerInput(steps, trackWidthPx) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val nextIdx = indexFromX(change.position.x)
                        if (nextIdx != safeIndex) {
                            onValueChange(steps[nextIdx])
                        }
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

                val lineColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
                val tickColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)

                drawLine(
                    color = lineColor,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                for (i in 0 until count) {
                    val f = if (count > 1) i.toFloat() / (count - 1).toFloat() else 0f
                    val tx = horizontalPad + (usableW * f)
                    val tickHalfH = if (i == 0 || i == count - 1) 11.dp.toPx() else 7.dp.toPx()
                    drawLine(
                        color = tickColor,
                        start = Offset(tx, midY - tickHalfH),
                        end = Offset(tx, midY + tickHalfH),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                val thumbH = 34.dp.toPx()
                drawRoundRect(
                    color = androidx.compose.ui.graphics.Color(0xFFFF7A66),
                    topLeft = Offset(thumbCenterX - thumbW / 2f, midY - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = androidx.compose.ui.graphics.Color(0xFF12151C),
            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF3A4152))
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatScaleLabel(steps[safeIndex]),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White
                )
            }
        }
    }
}

@Composable
private fun ThreeBarsMenuButton(
    onClick: () -> Unit,
    enabled: Boolean
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ComposeCanvas(modifier = Modifier.size(width = 24.dp, height = 18.dp)) {
            val barColor = androidx.compose.ui.graphics.Color.White
            val barHeight = size.height * 0.16f
            val spacing = (size.height - barHeight * 3f) / 2f
            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

            for (i in 0 until 3) {
                val top = i * (barHeight + spacing)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
private fun GearIconButton(
    onClick: () -> Unit,
    enabled: Boolean
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ComposeCanvas(modifier = Modifier.size(24.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension * 0.34f
            val innerR = size.minDimension * 0.14f
            val toothLen = size.minDimension * 0.13f
            val toothWidth = size.minDimension * 0.15f
            val color = androidx.compose.ui.graphics.Color.White

            for (i in 0 until 8) {
                val angle = (i * 45.0) * (PI / 180.0)
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val tx = cx + cosA * (outerR + toothLen * 0.35f)
                val ty = cy + sinA * (outerR + toothLen * 0.35f)
                drawCircle(
                    color = color,
                    radius = toothWidth * 0.55f,
                    center = Offset(tx, ty)
                )
            }

            drawCircle(
                color = color,
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = size.minDimension * 0.12f)
            )
            drawCircle(
                color = color,
                radius = innerR,
                center = Offset(cx, cy),
                style = Stroke(width = size.minDimension * 0.1f)
            )
        }
    }
}

@Composable
private fun EyeIconButton(
    isClosed: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ComposeCanvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val color = androidx.compose.ui.graphics.Color.White
            val strokeW = size.minDimension * 0.09f

            val eyePath = Path().apply {
                moveTo(w * 0.12f, h * 0.5f)
                cubicTo(w * 0.30f, h * 0.20f, w * 0.70f, h * 0.20f, w * 0.88f, h * 0.5f)
                cubicTo(w * 0.70f, h * 0.80f, w * 0.30f, h * 0.80f, w * 0.12f, h * 0.5f)
                close()
            }

            drawPath(
                path = eyePath,
                color = color,
                style = Stroke(
                    width = strokeW,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            if (!isClosed) {
                drawCircle(
                    color = color,
                    radius = size.minDimension * 0.13f,
                    center = Offset(w * 0.5f, h * 0.5f)
                )
            } else {
                drawLine(
                    color = color,
                    start = Offset(w * 0.18f, h * 0.82f),
                    end = Offset(w * 0.82f, h * 0.18f),
                    strokeWidth = strokeW * 1.15f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun WavyProgressIndicator(
    progress: Float,
    isActiveWave: Boolean,
    modifier: Modifier = Modifier
) {
    val speedFactor by animateFloatAsState(
        targetValue = if (isActiveWave) 1f else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "wave_speed_1s_easing"
    )
    val amplitudeFactor by animateFloatAsState(
        targetValue = if (isActiveWave) 1f else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "wave_amplitude_1s_easing"
    )

    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isActiveWave) {
        if (!isActiveWave) return@LaunchedEffect
        var lastNanos = 0L
        val baseRadiansPerSecond = (2.0 * PI * 1.15).toFloat()
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSeconds = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dtSeconds * baseRadiansPerSecond * speedFactor) % (2.0 * PI).toFloat()
                }
                lastNanos = frameNanos
            }
        }
    }

    val clampedProgress = progress.coerceIn(0f, 1f)

    ComposeCanvas(modifier = modifier.height(24.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val activeW = w * clampedProgress

        if (activeW < w - 1f) {
            drawLine(
                color = androidx.compose.ui.graphics.Color(0xFF28312E),
                start = Offset(activeW.coerceAtLeast(0f), midY),
                end = Offset(w, midY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        if (activeW > 1f) {
            val baseAmp = (h * 0.24f).coerceAtLeast(2.5f)
            val waveAmp = baseAmp * amplitudeFactor
            val wavelength = 28.dp.toPx().coerceAtLeast(14f)
            val path = Path()
            val steps = ((activeW / 6f).toInt()).coerceAtLeast(4)

            for (s in 0..steps) {
                val x = (activeW * s) / steps.toFloat()
                val theta = ((2.0 * PI * x) / wavelength) - phase
                val y = midY + (sin(theta).toFloat() * waveAmp)
                if (s == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }

            drawPath(
                path = path,
                color = androidx.compose.ui.graphics.Color(0xFFFF7A66),
                style = Stroke(
                    width = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
private fun ColorPickerDialog(
    onSelectColor: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Choose a color",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                COLOR_OPTIONS.forEach { colorName ->
                    OutlinedButton(
                        onClick = {
                            onSelectColor(colorName)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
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
    val visualTransformation = if (hideLetters) {
        PasswordVisualTransformation('•')
    } else {
        VisualTransformation.None
    }

    OutlinedTextField(
        value = letters,
        onValueChange = onLettersChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = visualTransformation,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = endsWith,
            onClick = onToggleEnds,
            label = { Text("Ends with", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = startsWith,
            onClick = onToggleStarts,
            label = { Text("Starts with", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = contains,
            onClick = onToggleContains,
            label = { Text("Contains", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        modes.forEach { m ->
            if (mode == m) {
                Button(
                    onClick = { onModeChange(m) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(m)
                }
            } else {
                OutlinedButton(
                    onClick = { onModeChange(m) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(m)
                }
            }
        }
    }

    OutlinedButton(
        onClick = onOpenColorDialog,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text("Change bounding box color")
    }
}

fun scaleBitmapToMaxDimension(source: Bitmap, maxDimension: Int): Bitmap {
    if (maxDimension <= 0) {
        return source.copy(Bitmap.Config.ARGB_8888, false)
    }
    val w = source.width
    val h = source.height
    if (w <= maxDimension && h <= maxDimension) {
        return source.copy(Bitmap.Config.ARGB_8888, false)
    }
    val scale = maxDimension.toFloat() / maxOf(w, h).toFloat()
    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
    val targetH = (h * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, targetW, targetH, true)
}

fun reduceBitmapByPercentage(source: Bitmap, reductionPercent: Int): Bitmap {
    val clampedReduction = reductionPercent.coerceIn(0, 90)
    if (clampedReduction == 0) {
        return source.copy(Bitmap.Config.ARGB_8888, false)
    }
    val keepFactor = (100f - clampedReduction) / 100f
    val targetW = (source.width * keepFactor).roundToInt().coerceAtLeast(1)
    val targetH = (source.height * keepFactor).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, targetW, targetH, true)
}

private fun createOcrEnhancedBitmap(source: Bitmap): Bitmap {
    val boosted = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(boosted)
    val contrast = 1.45f
    val translate = -0.22f * 255f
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

private fun replacePreviewBitmap(current: Bitmap?, next: Bitmap?): Bitmap? {
    if (current != null && current !== next && !current.isRecycled) {
        current.recycle()
    }
    return next
}

private fun resolveMediaStoreImageUri(context: Context, uri: Uri): Uri {
    if (uri.authority == MediaStore.AUTHORITY && !uri.path.orEmpty().contains("/picker/")) {
        return uri
    }

    val lastSegment = uri.lastPathSegment.orEmpty()
    val numericId = lastSegment.substringAfterLast(':').toLongOrNull()
    if (numericId != null) {
        return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, numericId)
    }

    try {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Images.Media._ID),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                if (idIdx != -1) {
                    val id = cursor.getLong(idIdx)
                    return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        }
    } catch (_: Exception) {
        // Fallback to original URI
    }

    return uri
}

private fun tryDeleteDirectly(context: Context, uri: Uri): Boolean {
    val targetUri = resolveMediaStoreImageUri(context, uri)
    return try {
        val deleted = context.contentResolver.delete(targetUri, null, null)
        if (deleted > 0) {
            true
        } else if (DocumentsContract.isDocumentUri(context, uri)) {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } else {
            false
        }
    } catch (_: SecurityException) {
        false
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
    var dontSaveScreenshotIfNoRedaction by remember { mutableStateOf(initial.dontSaveScreenshotIfNoRedaction) }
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

    fun collectCurrentFilters(): List<FilterConfig> {
        return buildList {
            if (letters1.isNotBlank() && (ends1 || starts1 || contains1)) {
                add(
                    FilterConfig(
                        letters = letters1.trim().lowercase(),
                        endsWith = ends1,
                        startsWith = starts1,
                        contains = contains1,
                        mode = mode1,
                        colorName = color1
                    )
                )
            }
            if (letters2.isNotBlank() && (ends2 || starts2 || contains2)) {
                add(
                    FilterConfig(
                        letters = letters2.trim().lowercase(),
                        endsWith = ends2,
                        startsWith = starts2,
                        contains = contains2,
                        mode = mode2,
                        colorName = color2
                    )
                )
            }
        }
    }

    fun clearStagedCameraShots() {
        stagedCameraShots.forEach { shot ->
            try {
                shot.file.delete()
            } catch (_: Exception) {
            }
        }
        stagedCameraShots = emptyList()
    }

    LaunchedEffect(isDrawerOpen) {
        if (!isDrawerOpen) {
            hideTargetLetters = true
        }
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
            if (reducedCapture !== displayCapture && !reducedCapture.isRecycled) {
                reducedCapture.recycle()
            }
            previewBitmap = replacePreviewBitmap(previewBitmap, displayCapture)
            val wasSkipped = dontSaveScreenshotIfNoRedaction && captured.filteredWordsCount == 0
            summaryResultText = if (wasSkipped) {
                "0 Words have been filtered (Screenshot not saved)"
            } else {
                "${captured.filteredWordsCount} Words have been filtered (Screen Capture)"
            }
            if (!captured.bitmap.isRecycled) {
                captured.bitmap.recycle()
            }
        }
    }

    val animatedProgressFraction by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "page_progress_easing"
    )

    val targetOffsetX = if (isDrawerOpen) 0 else -(if (drawerWidthPx > 0) drawerWidthPx else 1200)
    val animatedDrawerOffsetX by animateIntOffsetAsState(
        targetValue = IntOffset(targetOffsetX, 0),
        animationSpec = tween(
            durationMillis = if (isDrawerOpen) 220 else 200,
            easing = FastOutSlowInEasing
        ),
        label = "drawer_slide_offset"
    )

    fun persistCurrent(
        l1: String = letters1,
        e1: Boolean = ends1,
        s1: Boolean = starts1,
        c1: Boolean = contains1,
        m1: String = mode1,
        col1: String = color1,
        l2: String = letters2,
        e2: Boolean = ends2,
        s2: Boolean = starts2,
        c2: Boolean = contains2,
        m2: String = mode2,
        col2: String = color2,
        dim: Int = maxDimension,
        pdfRes: Int = pdfImageResolution,
        autoDel: Boolean = autoDeleteOriginal,
        fiveAngles: Boolean = scanFiveAngles,
        angles: List<Int> = scanAngles,
        skipSaveIfZero: Boolean = dontSaveIfNoRedaction,
        skipScreenshotIfZero: Boolean = dontSaveScreenshotIfNoRedaction,
        boxScale: Float = boundingBoxScale,
        screenshotReduction: Int = screenshotReductionPercent,
        triggerMode: String = accessibilityTriggerMode,
        separateRoles: Boolean = separateThreeRoleCount,
        history: List<String> = historyFileNames
    ) {
        savePrefs(
            context = context,
            f1 = FilterConfig(l1, e1, s1, c1, m1, col1),
            f2 = FilterConfig(l2, e2, s2, c2, m2, col2),
            maxDimension = dim,
            pdfImageResolution = pdfRes,
            autoDeleteOriginal = autoDel,
            scanFiveAngles = fiveAngles,
            scanAngles = angles,
            dontSaveIfNoRedaction = skipSaveIfZero,
            dontSaveScreenshotIfNoRedaction = skipScreenshotIfZero,
            boundingBoxScale = boxScale,
            screenshotReductionPercent = screenshotReduction,
            accessibilityTriggerMode = triggerMode,
            separateThreeRoleCount = separateRoles,
            historyFileNames = history
        )
    }

    fun currentSavedSettingsSnapshot(): SavedSettings = SavedSettings(
        f1 = FilterConfig(letters1, ends1, starts1, contains1, mode1, color1),
        f2 = FilterConfig(letters2, ends2, starts2, contains2, mode2, color2),
        maxDimension = maxDimension,
        pdfImageResolution = pdfImageResolution,
        autoDeleteOriginal = autoDeleteOriginal,
        scanFiveAngles = scanFiveAngles,
        scanAngles = scanAngles,
        dontSaveIfNoRedaction = dontSaveIfNoRedaction,
        dontSaveScreenshotIfNoRedaction = dontSaveScreenshotIfNoRedaction,
        boundingBoxScale = boundingBoxScale,
        screenshotReductionPercent = screenshotReductionPercent,
        accessibilityTriggerMode = accessibilityTriggerMode,
        separateThreeRoleCount = separateThreeRoleCount,
        historyFileNames = historyFileNames
    )

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val json = exportSettingsToJson(currentSavedSettingsSnapshot())
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Settings exported", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Export failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("Empty file")
                val imported = importSettingsFromJson(raw, currentSavedSettingsSnapshot())
                withContext(Dispatchers.Main) {
                    letters1 = imported.f1.letters
                    ends1 = imported.f1.endsWith
                    starts1 = imported.f1.startsWith
                    contains1 = imported.f1.contains
                    mode1 = imported.f1.mode
                    color1 = imported.f1.colorName
                    letters2 = imported.f2.letters
                    ends2 = imported.f2.endsWith
                    starts2 = imported.f2.startsWith
                    contains2 = imported.f2.contains
                    mode2 = imported.f2.mode
                    color2 = imported.f2.colorName
                    maxDimension = imported.maxDimension
                    pdfImageResolution = imported.pdfImageResolution
                    autoDeleteOriginal = imported.autoDeleteOriginal
                    scanFiveAngles = imported.scanFiveAngles
                    scanAngles = imported.scanAngles
                    dontSaveIfNoRedaction = imported.dontSaveIfNoRedaction
                    dontSaveScreenshotIfNoRedaction = imported.dontSaveScreenshotIfNoRedaction
                    boundingBoxScale = imported.boundingBoxScale
                    screenshotReductionPercent = imported.screenshotReductionPercent
                    accessibilityTriggerMode = imported.accessibilityTriggerMode
                    separateThreeRoleCount = imported.separateThreeRoleCount
                    persistCurrent(
                        l1 = imported.f1.letters,
                        e1 = imported.f1.endsWith,
                        s1 = imported.f1.startsWith,
                        c1 = imported.f1.contains,
                        m1 = imported.f1.mode,
                        col1 = imported.f1.colorName,
                        l2 = imported.f2.letters,
                        e2 = imported.f2.endsWith,
                        s2 = imported.f2.startsWith,
                        c2 = imported.f2.contains,
                        m2 = imported.f2.mode,
                        col2 = imported.f2.colorName,
                        dim = imported.maxDimension,
                        pdfRes = imported.pdfImageResolution,
                        autoDel = imported.autoDeleteOriginal,
                        fiveAngles = imported.scanFiveAngles,
                        angles = imported.scanAngles,
                        skipSaveIfZero = imported.dontSaveIfNoRedaction,
                        skipScreenshotIfZero = imported.dontSaveScreenshotIfNoRedaction,
                        boxScale = imported.boundingBoxScale,
                        screenshotReduction = imported.screenshotReductionPercent,
                        triggerMode = imported.accessibilityTriggerMode,
                        separateRoles = imported.separateThreeRoleCount
                    )
                    Toast.makeText(context, "Settings imported", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Import failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val deletePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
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

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isCameraUiOpen = true
        } else {
            Toast.makeText(
                context,
                "Camera permission is required to open the camera UI",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val totalSelectedItems = when (selectionSource) {
        SelectionSource.IMAGES, SelectionSource.FOLDER_IMAGES -> selectedUris.size
        SelectionSource.CAMERA_QUEUE -> stagedCameraShots.size
        SelectionSource.DOCUMENT -> docPageCount
        SelectionSource.NONE -> 0
    }

    fun handleGearPressed() {
        showAdvanceSettings = !showAdvanceSettings
        if (!showAdvanceSettings) {
            hideTargetLetters = true
        }
    }

    fun closeDrawerImmediately() {
        hideTargetLetters = true
        showAdvanceSettings = false
        isDrawerOpen = false
    }

    fun openCameraWithPermissionCheck() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            isCameraUiOpen = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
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
        val shouldSkipZeroRedactionSave = dontSaveIfNoRedaction && sourceSnapshot == SelectionSource.IMAGES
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
                                loadSafeScaledBitmap(context, urisSnapshot[index], maxDimension = targetMaxDim)
                            SelectionSource.CAMERA_QUEUE ->
                                loadSafeScaledBitmap(context, cameraShotsSnapshot[index].uri, maxDimension = targetMaxDim)
                            SelectionSource.DOCUMENT ->
                                docUriSnapshot?.let {
                                    renderDocumentPageBitmap(context, it, index, targetDimension = targetPdfRes)
                                }
                            SelectionSource.NONE -> null
                        }
                        bmp = sourceBmp

                        if (sourceBmp != null) {
                            val (redactedBmp, breakdown) =
                                redactBitmapWithBreakdown(
                                    recognizer = recognizer,
                                    source = sourceBmp,
                                    filters = activeFilters,
                                    boundingBoxScale = activeBoxScale,
                                    scanAnglesEnabled = shouldScanAngles,
                                    scanAngles = anglesSnapshot
                                )
                            processed = redactedBmp
                            totalStarts += breakdown.startsWithCount
                            totalEnds += breakdown.endsWithCount
                            totalContains += breakdown.containsCount

                            if (shouldSkipZeroRedactionSave && breakdown.totalCount == 0) {
                                skippedZeroCount++
                            } else {
                                val prefix = if (sourceSnapshot == SelectionSource.CAMERA_QUEUE) {
                                    "Redacted_Camera"
                                } else {
                                    "Redacted"
                                }
                                val filename = "${prefix}_${System.currentTimeMillis()}_${index + 1}.png"
                                saveImageToPictures(context, filename) { out ->
                                    redactedBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                                }
                                recordedNames.add(filename)

                                if (shouldDeleteOriginals && index in urisSnapshot.indices) {
                                    val sourceUri = urisSnapshot[index]
                                    if (tryDeleteDirectly(context, sourceUri)) {
                                        directlyDeletedUris.add(sourceUri)
                                    } else {
                                        needsPermissionUris.add(resolveMediaStoreImageUri(context, sourceUri))
                                    }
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
                        // Skip unreadable item without aborting batch
                    } finally {
                        processed?.let {
                            if (!it.isRecycled) it.recycle()
                        }
                        bmp?.let {
                            if (!it.isRecycled) it.recycle()
                        }
                    }

                    val doneCount = index + 1
                    val fraction = doneCount.toFloat() / total.toFloat()
                    val percent = (fraction * 100f).toInt().coerceIn(0, 100)

                    withContext(Dispatchers.Main) {
                        photosProcessedCount = doneCount
                        progressFraction = fraction
                        progressPercent = percent
                    }
                }

                if (sourceSnapshot == SelectionSource.CAMERA_QUEUE) {
                    cameraShotsSnapshot.forEach { shot ->
                        try {
                            shot.file.delete()
                        } catch (_: Exception) {
                        }
                    }
                }

                val historyEntries = buildList {
                    if (sourceSnapshot == SelectionSource.DOCUMENT && !docNameSnapshot.isNullOrBlank()) {
                        add(docNameSnapshot)
                    }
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
                        if (remaining.isEmpty()) {
                            selectionSource = SelectionSource.NONE
                        }
                        val distinctToDelete = needsPermissionUris.distinct()
                        if (distinctToDelete.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                val deleteIntent = MediaStore.createDeleteRequest(
                                    context.contentResolver,
                                    distinctToDelete
                                )
                                pendingDeleteUris = urisSnapshot
                                deletePermissionLauncher.launch(
                                    IntentSenderRequest.Builder(deleteIntent.intentSender).build()
                                )
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Delete prompt failed: ${e.localizedMessage}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    val totalFilteredWords = totalStarts + totalEnds + totalContains
                    val baseSummary = if (shouldSeparateRoles) {
                        "Starts with = $totalStarts | Ends With = $totalEnds | Contains = $totalContains"
                    } else {
                        "$totalFilteredWords Words have been filtered"
                    }
                    summaryResultText = if (skippedZeroCount > 0) {
                        "$baseSummary ($skippedZeroCount not saved)"
                    } else {
                        baseSummary
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            } finally {
                recognizer.close()
                withContext(Dispatchers.Main) {
                    isProcessing = false
                }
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
                    val thumb = loadSafeScaledBitmap(context, savedUri, maxDimension = targetMaxDim)
                    withContext(Dispatchers.Main) {
                        PptxSlideCache.clear()
                        selectedUris = emptyList()
                        selectedDocUri = null
                        selectedDocFileName = null
                        docPageCount = 0
                        selectionSource = SelectionSource.CAMERA_QUEUE
                        stagedCameraShots = stagedCameraShots + StagedCameraShot(file = file, uri = savedUri)
                        currentIndex = stagedCameraShots.lastIndex
                        summaryResultText = ""
                        showProgressUi = false
                        previewBitmap = replacePreviewBitmap(previewBitmap, thumb)
                    }
                }
            },
            onConfirmOk = {
                isCameraUiOpen = false
                startRedactionBatch()
            },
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

    if (activeColorDialogTarget != null) {
        ColorPickerDialog(
            onSelectColor = { chosenColor ->
                if (activeColorDialogTarget == 1) {
                    color1 = chosenColor
                    persistCurrent(col1 = chosenColor)
                } else if (activeColorDialogTarget == 2) {
                    color2 = chosenColor
                    persistCurrent(col2 = chosenColor)
                }
            },
            onDismiss = { activeColorDialogTarget = null }
        )
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_SELECTED_PHOTOS)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            PptxSlideCache.clear()
            clearStagedCameraShots()
            selectionSource = SelectionSource.IMAGES
            selectedUris = uris.take(MAX_SELECTED_PHOTOS)
            selectedDocUri = null
            selectedDocFileName = null
            docPageCount = 0
            currentIndex = 0
            summaryResultText = ""
            showProgressUi = false
            val nextPreview = loadSafeScaledBitmap(context, selectedUris[0], maxDimension = maxDimension)
            previewBitmap = replacePreviewBitmap(previewBitmap, nextPreview)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch(Dispatchers.IO) {
                val foundImages = collectImageUrisFromFolder(context, treeUri)
                val firstPreview = if (foundImages.isNotEmpty()) {
                    loadSafeScaledBitmap(context, foundImages[0], maxDimension = maxDimension)
                } else {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (foundImages.isNotEmpty() && firstPreview != null) {
                        PptxSlideCache.clear()
                        clearStagedCameraShots()
                        selectionSource = SelectionSource.FOLDER_IMAGES
                        selectedUris = foundImages
                        selectedDocUri = null
                        selectedDocFileName = null
                        docPageCount = 0
                        currentIndex = 0
                        summaryResultText = ""
                        showProgressUi = false
                        previewBitmap = replacePreviewBitmap(previewBitmap, firstPreview)
                    } else {
                        Toast.makeText(
                            context,
                            "No images found in selected folder",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val docName = resolveDisplayFileName(context, uri, "Document")
                    if (!isPdfUri(context, uri)) {
                        PptxSlideCache.getOrLoad(context, uri)
                    }
                    val pages = inspectDocumentPageCount(context, uri)
                    val firstPreview = if (pages > 0) {
                        renderDocumentPageBitmap(context, uri, pageIndex = 0, targetDimension = maxDimension)
                    } else {
                        null
                    }
                    withContext(Dispatchers.Main) {
                        if (pages > 0 && firstPreview != null) {
                            clearStagedCameraShots()
                            selectionSource = SelectionSource.DOCUMENT
                            selectedDocUri = uri
                            selectedDocFileName = docName
                            selectedUris = emptyList()
                            docPageCount = pages
                            currentIndex = 0
                            summaryResultText = ""
                            showProgressUi = false
                            previewBitmap = replacePreviewBitmap(previewBitmap, firstPreview)
                        } else {
                            Toast.makeText(
                                context,
                                "Unsupported or empty PDF/PPTX",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "Error: ${e.localizedMessage}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThreeBarsMenuButton(
                    onClick = { isDrawerOpen = true },
                    enabled = !isProcessing
                )

                TopRightCameraLogoButton(
                    onClick = { openCameraWithPermissionCheck() },
                    enabled = !isProcessing
                )
            }

            Button(
                onClick = {
                    multiPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Select Image")
            }

            OutlinedButton(
                onClick = {
                    documentPicker.launch(
                        arrayOf(
                            "application/pdf",
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                        )
                    )
                },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Select PDF / PPTX")
            }

            OutlinedButton(
                onClick = { folderPicker.launch(null) },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Select Photos In Files")
            }

            if (selectionSource == SelectionSource.CAMERA_QUEUE && stagedCameraShots.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = androidx.compose.ui.graphics.Color(0xFF151820),
                    border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF282E3D))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${stagedCameraShots.size} camera photo(s) staged for redaction",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { startRedactionBatch() },
                                enabled = !isProcessing,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("OK")
                            }
                            OutlinedButton(
                                onClick = {
                                    clearStagedCameraShots()
                                    if (selectionSource == SelectionSource.CAMERA_QUEUE) {
                                        selectionSource = SelectionSource.NONE
                                        currentIndex = 0
                                        previewBitmap = replacePreviewBitmap(previewBitmap, null)
                                    }
                                },
                                enabled = !isProcessing,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            if (showProgressUi) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WavyProgressIndicator(
                        progress = animatedProgressFraction,
                        isActiveWave = isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$progressPercent%",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                        Text(
                            text = "$photosProcessedCount / $totalPhotosCount",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFF1A1D24)),
                contentAlignment = Alignment.Center
            ) {
                val activePreview = previewBitmap
                if (activePreview != null && !activePreview.isRecycled) {
                    Image(
                        bitmap = activePreview.asImageBitmap(),
                        contentDescription = "Preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }

            if (totalSelectedItems > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (currentIndex > 0) {
                                val targetIdx = currentIndex - 1
                                currentIndex = targetIdx
                                scope.launch(Dispatchers.IO) {
                                    val bmp = when (selectionSource) {
                                        SelectionSource.IMAGES, SelectionSource.FOLDER_IMAGES ->
                                            loadSafeScaledBitmap(context, selectedUris[targetIdx], maxDimension)
                                        SelectionSource.CAMERA_QUEUE ->
                                            loadSafeScaledBitmap(context, stagedCameraShots[targetIdx].uri, maxDimension)
                                        SelectionSource.DOCUMENT ->
                                            selectedDocUri?.let {
                                                renderDocumentPageBitmap(context, it, targetIdx, maxDimension)
                                            }
                                        SelectionSource.NONE -> null
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (bmp != null) {
                                            previewBitmap = replacePreviewBitmap(previewBitmap, bmp)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = currentIndex > 0 && !isProcessing
                    ) {
                        Text("< Prev")
                    }

                    Text(
                        text = "${currentIndex + 1} / $totalSelectedItems",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.SemiBold
                    )

                    OutlinedButton(
                        onClick = {
                            if (currentIndex < totalSelectedItems - 1) {
                                val targetIdx = currentIndex + 1
                                currentIndex = targetIdx
                                scope.launch(Dispatchers.IO) {
                                    val bmp = when (selectionSource) {
                                        SelectionSource.IMAGES, SelectionSource.FOLDER_IMAGES ->
                                            loadSafeScaledBitmap(context, selectedUris[targetIdx], maxDimension)
                                        SelectionSource.CAMERA_QUEUE ->
                                            loadSafeScaledBitmap(context, stagedCameraShots[targetIdx].uri, maxDimension)
                                        SelectionSource.DOCUMENT ->
                                            selectedDocUri?.let {
                                                renderDocumentPageBitmap(context, it, targetIdx, maxDimension)
                                            }
                                        SelectionSource.NONE -> null
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (bmp != null) {
                                            previewBitmap = replacePreviewBitmap(previewBitmap, bmp)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = currentIndex < totalSelectedItems - 1 && !isProcessing
                    ) {
                        Text("Next >")
                    }
                }
            }

            Button(
                onClick = { startRedactionBatch() },
                enabled = !isProcessing && totalSelectedItems > 0,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isProcessing) "Processing..." else "Redact ($totalSelectedItems)")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isProcessing) {
                        val next = !autoDeleteOriginal
                        autoDeleteOriginal = next
                        persistCurrent(autoDel = next)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = autoDeleteOriginal,
                    enabled = !isProcessing,
                    onCheckedChange = { checked ->
                        autoDeleteOriginal = checked
                        persistCurrent(autoDel = checked)
                    }
                )
                Text(
                    text = "Auto Delete Original Media",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isProcessing) {
                        val next = !dontSaveIfNoRedaction
                        dontSaveIfNoRedaction = next
                        persistCurrent(skipSaveIfZero = next)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = dontSaveIfNoRedaction,
                    enabled = !isProcessing,
                    onCheckedChange = { checked ->
                        dontSaveIfNoRedaction = checked
                        persistCurrent(skipSaveIfZero = checked)
                    }
                )
                Text(
                    text = "Don't Save The Image If No Redaction",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isProcessing) {
                        val next = !dontSaveScreenshotIfNoRedaction
                        dontSaveScreenshotIfNoRedaction = next
                        persistCurrent(skipScreenshotIfZero = next)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = dontSaveScreenshotIfNoRedaction,
                    enabled = !isProcessing,
                    onCheckedChange = { checked ->
                        dontSaveScreenshotIfNoRedaction = checked
                        persistCurrent(skipScreenshotIfZero = checked)
                    }
                )
                Text(
                    text = "Don't Save Screenshot If there's nothing to redact",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 14.sp
                )
            }

            if (summaryResultText.isNotEmpty()) {
                Text(
                    text = summaryResultText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = androidx.compose.ui.graphics.Color.White
                )
            }

            ScanFromDifferentAnglesSection(
                enabled = !isProcessing,
                checked = scanFiveAngles,
                angles = scanAngles,
                onToggleChecked = { next ->
                    scanFiveAngles = next
                    persistCurrent(fiveAngles = next)
                },
                onAddAngle = { angle ->
                    val next = (scanAngles + angle).take(MAX_CUSTOM_ANGLES)
                    scanAngles = next
                    persistCurrent(angles = next)
                },
                onRemoveAngle = { idx ->
                    if (scanAngles.size > 1 && idx in scanAngles.indices) {
                        val next = scanAngles.filterIndexed { i, _ -> i != idx }
                        scanAngles = next
                        persistCurrent(angles = next)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = isDrawerOpen,
            enter = fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = fadeOut(animationSpec = tween(durationMillis = 180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        closeDrawerImmediately()
                    }
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.84f)
                .onSizeChanged { drawerWidthPx = it.width }
                .offset { animatedDrawerOffsetX }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {},
            color = androidx.compose.ui.graphics.Color(0xFF151820),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GearIconButton(
                        onClick = { handleGearPressed() },
                        enabled = true
                    )
                }

                Button(
                    onClick = { closeDrawerImmediately() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Home")
                }

                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Accessibility Button Setup")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportSettingsLauncher.launch("textredactor_settings.json") },
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Export Settings", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { importSettingsLauncher.launch(arrayOf("application/json", "text/*")) },
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Import Settings", fontSize = 12.sp, maxLines = 1)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val currentIdx = PDF_RESOLUTION_PRESETS.indexOf(pdfImageResolution)
                        val nextRes = PDF_RESOLUTION_PRESETS[(currentIdx + 1) % PDF_RESOLUTION_PRESETS.size]
                        pdfImageResolution = nextRes
                        persistCurrent(pdfRes = nextRes)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Image Resolution: $pdfImageResolution")
                }

                OutlinedButton(
                    onClick = {
                        val currentIdx = DIMENSION_PRESETS.indexOf(maxDimension)
                        val nextDim = DIMENSION_PRESETS[(currentIdx + 1) % DIMENSION_PRESETS.size]
                        maxDimension = nextDim
                        persistCurrent(dim = nextDim)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("ChangeMaxDimension: $maxDimension")
                }

                ScreenshotResolutionRow(
                    reductionPercent = screenshotReductionPercent,
                    onCycleReduction = {
                        val currentIdx = SCREENSHOT_REDUCTION_PERCENT_PRESETS.indexOf(screenshotReductionPercent)
                        val nextReduction = SCREENSHOT_REDUCTION_PERCENT_PRESETS[
                            (currentIdx + 1) % SCREENSHOT_REDUCTION_PERCENT_PRESETS.size
                        ]
                        screenshotReductionPercent = nextReduction
                        persistCurrent(screenshotReduction = nextReduction)
                    }
                )

                if (showAdvanceSettings) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = androidx.compose.ui.graphics.Color(0xFF1B1F29)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Show words",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = androidx.compose.ui.graphics.Color.White
                                )
                                EyeIconButton(
                                    isClosed = hideTargetLetters,
                                    onClick = { hideTargetLetters = !hideTargetLetters }
                                )
                            }

                            FilterEditorSection(
                                label = "Target 1",
                                letters = letters1,
                                hideLetters = hideTargetLetters,
                                onLettersChange = {
                                    letters1 = it
                                    persistCurrent(l1 = it)
                                },
                                endsWith = ends1,
                                startsWith = starts1,
                                contains = contains1,
                                onToggleEnds = {
                                    val nextEnds = !ends1
                                    val nextContains = if (nextEnds) false else contains1
                                    ends1 = nextEnds
                                    contains1 = nextContains
                                    persistCurrent(e1 = nextEnds, c1 = nextContains)
                                },
                                onToggleStarts = {
                                    val nextStarts = !starts1
                                    val nextContains = if (nextStarts) false else contains1
                                    starts1 = nextStarts
                                    contains1 = nextContains
                                    persistCurrent(s1 = nextStarts, c1 = nextContains)
                                },
                                onToggleContains = {
                                    val nextContains = !contains1
                                    val nextEnds = if (nextContains) false else ends1
                                    val nextStarts = if (nextContains) false else starts1
                                    contains1 = nextContains
                                    ends1 = nextEnds
                                    starts1 = nextStarts
                                    persistCurrent(e1 = nextEnds, s1 = nextStarts, c1 = nextContains)
                                },
                                mode = mode1,
                                onModeChange = {
                                    mode1 = it
                                    persistCurrent(m1 = it)
                                },
                                onOpenColorDialog = { activeColorDialogTarget = 1 }
                            )

                            HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF2D3340))

                            FilterEditorSection(
                                label = "Target 2",
                                letters = letters2,
                                hideLetters = hideTargetLetters,
                                onLettersChange = {
                                    letters2 = it
                                    persistCurrent(l2 = it)
                                },
                                endsWith = ends2,
                                startsWith = starts2,
                                contains = contains2,
                                onToggleEnds = {
                                    val nextEnds = !ends2
                                    val nextContains = if (nextEnds) false else contains2
                                    ends2 = nextEnds
                                    contains2 = nextContains
                                    persistCurrent(e2 = nextEnds, c2 = nextContains)
                                },
                                onToggleStarts = {
                                    val nextStarts = !starts2
                                    val nextContains = if (nextStarts) false else contains2
                                    starts2 = nextStarts
                                    contains2 = nextContains
                                    persistCurrent(s2 = nextStarts, c2 = nextContains)
                                },
                                onToggleContains = {
                                    val nextContains = !contains2
                                    val nextEnds = if (nextContains) false else ends2
                                    val nextStarts = if (nextContains) false else starts2
                                    contains2 = nextContains
                                    ends2 = nextEnds
                                    starts2 = nextStarts
                                    persistCurrent(e2 = nextEnds, s2 = nextStarts, c2 = nextContains)
                                },
                                mode = mode2,
                                onModeChange = {
                                    mode2 = it
                                    persistCurrent(m2 = it)
                                },
                                onOpenColorDialog = { activeColorDialogTarget = 2 }
                            )

                            HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF2D3340))

                            BoundingBoxSizeSliderControl(
                                selectedValue = boundingBoxScale,
                                steps = BOUNDING_BOX_SCALE_STEPS,
                                onValueChange = { chosenScale ->
                                    boundingBoxScale = chosenScale
                                    persistCurrent(boxScale = chosenScale)
                                }
                            )

                            HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF2D3340))

                            AccessibilityTriggerModeSelector(
                                selectedMode = accessibilityTriggerMode,
                                onSelectMode = { chosenMode ->
                                    accessibilityTriggerMode = chosenMode
                                    persistCurrent(triggerMode = chosenMode)
                                }
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = !separateThreeRoleCount
                                        separateThreeRoleCount = next
                                        persistCurrent(separateRoles = next)
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = separateThreeRoleCount,
                                    onCheckedChange = { checked ->
                                        separateThreeRoleCount = checked
                                        persistCurrent(separateRoles = checked)
                                    }
                                )
                                Text(
                                    text = "Separate The 3 Role Count",
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun isPdfUri(context: Context, uri: Uri): Boolean {
    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
    val path = uri.toString().lowercase()
    return mime.contains("pdf") || path.endsWith(".pdf")
}

private fun inspectDocumentPageCount(context: Context, uri: Uri): Int {
    return if (isPdfUri(context, uri)) {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.pageCount
            }
        } ?: 0
    } else {
        PptxSlideCache.getOrLoad(context, uri).size
    }
}

private fun extractPptxSlides(context: Context, uri: Uri): List<List<String>> {
    val slideEntries = mutableMapOf<Int, List<String>>()
    val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }

    context.contentResolver.openInputStream(uri)?.use { inputStream ->
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val match = Regex("^ppt/slides/slide(\\d+)\\.xml$").find(entry.name)
                    if (match != null) {
                        val slideNum = match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
                        val bytes = readZipEntryBytes(zip)
                        val paragraphs = parseSlideParagraphs(factory, bytes)
                        slideEntries[slideNum] = paragraphs
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    return slideEntries.toSortedMap().values.toList()
}

private fun readZipEntryBytes(zip: ZipInputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    var len = zip.read(buffer)
    while (len != -1) {
        out.write(buffer, 0, len)
        len = zip.read(buffer)
    }
    return out.toByteArray()
}

private fun parseSlideParagraphs(factory: XmlPullParserFactory, xmlBytes: ByteArray): List<String> {
    val parser = factory.newPullParser()
    parser.setInput(xmlBytes.inputStream(), "UTF-8")

    val paragraphs = mutableListOf<String>()
    val currentLine = StringBuilder()
    var event = parser.eventType

    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                if (parser.name == "p") {
                    currentLine.clear()
                } else if (parser.name == "t") {
                    currentLine.append(parser.nextText())
                }
            }
            XmlPullParser.END_TAG -> {
                if (parser.name == "p") {
                    val line = currentLine.toString().trim()
                    if (line.isNotEmpty()) {
                        paragraphs.add(line)
                    }
                }
            }
        }
        event = parser.next()
    }
    return paragraphs
}

private fun renderDocumentPageBitmap(
    context: Context,
    uri: Uri,
    pageIndex: Int,
    targetDimension: Int
): Bitmap? {
    return if (isPdfUri(context, uri)) {
        renderPdfPage(context, uri, pageIndex, targetDimension)
    } else {
        val slides = PptxSlideCache.getOrLoad(context, uri)
        val lines = slides.getOrNull(pageIndex) ?: return null
        renderSlideToBitmap(lines, pageIndex + 1, targetDimension)
    }
}

private fun renderPdfPage(
    context: Context,
    uri: Uri,
    pageIndex: Int,
    targetDimension: Int
): Bitmap? {
    val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
    pfd.use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            if (pageIndex !in 0 until renderer.pageCount) return null
            renderer.openPage(pageIndex).use { page ->
                val longestSide = maxOf(page.width, page.height).coerceAtLeast(1)
                val scale = targetDimension.toFloat() / longestSide.toFloat()
                val w = (page.width * scale).toInt().coerceAtLeast(1)
                val h = (page.height * scale).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            }
        }
    }
}

private fun renderSlideToBitmap(lines: List<String>, slideNumber: Int, targetDimension: Int): Bitmap {
    val width = targetDimension
    val height = (targetDimension * 9f / 16f).toInt().coerceAtLeast(540)
    val scaleFactor = targetDimension / 1600f
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)

    val headerPaint = Paint().apply {
        color = Color.DKGRAY
        textSize = 28f * scaleFactor
        isAntiAlias = true
    }
    val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 38f * scaleFactor
        isAntiAlias = true
    }

    val margin = 48f * scaleFactor
    canvas.drawText("Slide $slideNumber", margin, 56f * scaleFactor, headerPaint)

    var y = 120f * scaleFactor
    val maxWidth = width - (margin * 2f)
    val lineStep = 52f * scaleFactor
    val paraStep = 14f * scaleFactor

    for (line in lines) {
        if (y > height - margin) break
        var start = 0
        while (start < line.length && y <= height - margin) {
            val count = textPaint.breakText(line, start, line.length, true, maxWidth, null)
            if (count <= 0) break
            canvas.drawText(line, start, start + count, margin, y, textPaint)
            y += lineStep
            start += count
        }
        y += paraStep
    }

    return bmp
}

private fun expandRectScaled(rect: Rect, boundsWidth: Int, boundsHeight: Int, scaleFactor: Float): Rect {
    val cx = rect.exactCenterX()
    val cy = rect.exactCenterY()
    val halfW = (rect.width() * scaleFactor) * 0.5f
    val halfH = (rect.height() * scaleFactor) * 0.5f

    val left = (cx - halfW).toInt().coerceIn(0, boundsWidth)
    val top = (cy - halfH).toInt().coerceIn(0, boundsHeight)
    val right = (cx + halfW).toInt().coerceIn(0, boundsWidth)
    val bottom = (cy + halfH).toInt().coerceIn(0, boundsHeight)
    return Rect(left, top, right, bottom)
}

private fun isEnglishAlphabet(ch: Char?): Boolean {
    if (ch == null) return false
    return (ch in 'a'..'z') || (ch in 'A'..'Z')
}

private fun buildLineCharEntries(line: Text.Line): List<CharEntry> {
    val entries = mutableListOf<CharEntry>()
    val elements = line.elements

    for (elemIdx in elements.indices) {
        val element = elements[elemIdx]
        val rawText = element.text
        if (rawText.isEmpty()) continue

        val symbols = element.symbols
        val elemBox = element.boundingBox

        if (symbols.size == rawText.length) {
            for (i in rawText.indices) {
                val c = rawText[i]
                val symBox = symbols[i].boundingBox ?: estimateCharBox(elemBox, i, rawText.length)
                entries.add(CharEntry(ch = c, lowerCh = c.lowercaseChar(), box = symBox))
            }
        } else {
            for (i in rawText.indices) {
                val c = rawText[i]
                val estBox = estimateCharBox(elemBox, i, rawText.length)
                entries.add(CharEntry(ch = c, lowerCh = c.lowercaseChar(), box = estBox))
            }
        }

        if (elemIdx < elements.lastIndex) {
            entries.add(CharEntry(ch = ' ', lowerCh = ' ', box = null))
        }
    }

    return entries
}

private fun estimateCharBox(elemBox: Rect?, index: Int, totalLength: Int): Rect? {
    if (elemBox == null || totalLength <= 0) return null
    val charWidth = elemBox.width().toFloat() / totalLength.toFloat()
    val left = (elemBox.left + index * charWidth).toInt()
    val right = (elemBox.left + (index + 1) * charWidth).toInt().coerceAtLeast(left + 1)
    return Rect(left, elemBox.top, right, elemBox.bottom)
}

private fun expandSpanToAlphabetWord(entries: List<CharEntry>, span: IntRange): IntRange {
    var start = span.first
    while (start > 0 && (isEnglishAlphabet(entries[start - 1].ch) || entries[start - 1].ch.isWhitespace())) {
        start--
    }
    while (start <= span.last && entries[start].ch.isWhitespace()) {
        start++
    }
    var end = span.last
    while (end < entries.lastIndex && (isEnglishAlphabet(entries[end + 1].ch) || entries[end + 1].ch.isWhitespace())) {
        end++
    }
    while (end >= start && entries[end].ch.isWhitespace()) {
        end--
    }
    return start..end
}

private fun findMatchedSpansInEntries(entries: List<CharEntry>, filter: FilterConfig): List<IntRange> {
    val query = filter.letters.trim().lowercase()
    if (entries.isEmpty() || query.isEmpty()) return emptyList()

    val wordTokens = mutableListOf<List<IndexedChar>>()
    val currentToken = mutableListOf<IndexedChar>()

    for (i in entries.indices) {
        val ch = entries[i].ch
        if (ch.isWhitespace()) {
            if (currentToken.isNotEmpty()) {
                wordTokens.add(currentToken.toList())
                currentToken.clear()
            }
        } else {
            currentToken.add(IndexedChar(entryIndex = i, lowerCh = entries[i].lowerCh))
        }
    }
    if (currentToken.isNotEmpty()) {
        wordTokens.add(currentToken.toList())
    }

    val spans = mutableListOf<IntRange>()

    fun addSpan(startEntryIdx: Int, endEntryIdx: Int) {
        val span = startEntryIdx..endEntryIdx
        if (spans.none { it == span }) {
            spans.add(span)
        }
    }

    for (token in wordTokens) {
        if (token.size < query.length) continue
        val wordText = buildString(token.size) {
            for (c in token) append(c.lowerCh)
        }

        if (filter.contains) {
            var searchFrom = 0
            while (searchFrom <= wordText.length - query.length) {
                val idx = wordText.indexOf(query, searchFrom)
                if (idx == -1) break
                addSpan(token[idx].entryIndex, token[idx + query.length - 1].entryIndex)
                searchFrom = idx + 1
            }
            continue
        }

        if (filter.startsWith) {
            var searchFrom = 0
            while (searchFrom <= wordText.length - query.length) {
                val idx = wordText.indexOf(query, searchFrom)
                if (idx == -1) break
                val prevChar = if (idx > 0) wordText[idx - 1] else null
                if (!isEnglishAlphabet(prevChar)) {
                    addSpan(token[idx].entryIndex, token[idx + query.length - 1].entryIndex)
                }
                searchFrom = idx + 1
            }
        }

        if (filter.endsWith) {
            val lastChar = query.last()
            var searchFrom = 0
            while (searchFrom <= wordText.length - query.length) {
                val idx = wordText.indexOf(query, searchFrom)
                if (idx == -1) break
                var runEnd = idx + query.length
                while (runEnd < wordText.length && wordText[runEnd] == lastChar) {
                    runEnd++
                }
                val nextChar = wordText.getOrNull(runEnd)
                if (!isEnglishAlphabet(nextChar)) {
                    addSpan(token[idx].entryIndex, token[runEnd - 1].entryIndex)
                }
                searchFrom = idx + 1
            }
        }
    }

    return spans
}

private fun rotateBitmapForScan(source: Bitmap, angleDegrees: Float): Pair<Bitmap, Matrix> {
    val srcW = source.width
    val srcH = source.height
    val forwardMatrix = Matrix().apply {
        postRotate(angleDegrees, srcW / 2f, srcH / 2f)
    }
    val mappedBounds = RectF(0f, 0f, srcW.toFloat(), srcH.toFloat())
    forwardMatrix.mapRect(mappedBounds)
    forwardMatrix.postTranslate(-mappedBounds.left, -mappedBounds.top)

    val outW = mappedBounds.width().roundToInt().coerceAtLeast(1)
    val outH = mappedBounds.height().roundToInt().coerceAtLeast(1)
    val rotated = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(rotated)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(source, forwardMatrix, null)

    val inverseMatrix = Matrix()
    forwardMatrix.invert(inverseMatrix)
    return Pair(rotated, inverseMatrix)
}

private fun mapRectToSourceSpace(rect: Rect, inverseMatrix: Matrix, sourceWidth: Int, sourceHeight: Int): Rect {
    val corners = floatArrayOf(
        rect.left.toFloat(), rect.top.toFloat(),
        rect.right.toFloat(), rect.top.toFloat(),
        rect.right.toFloat(), rect.bottom.toFloat(),
        rect.left.toFloat(), rect.bottom.toFloat()
    )
    inverseMatrix.mapPoints(corners)

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    var i = 0
    while (i < corners.size) {
        val x = corners[i]
        val y = corners[i + 1]
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
        i += 2
    }

    return Rect(
        minX.toInt().coerceIn(0, sourceWidth),
        minY.toInt().coerceIn(0, sourceHeight),
        maxX.toInt().coerceIn(0, sourceWidth),
        maxY.toInt().coerceIn(0, sourceHeight)
    )
}

private fun entrySpanToRect(
    entries: List<CharEntry>,
    span: IntRange,
    inverseMatrix: Matrix,
    sourceWidth: Int,
    sourceHeight: Int,
    scaleFactor: Float
): Rect? {
    var merged: Rect? = null
    for (idx in span) {
        if (idx in entries.indices) {
            entries[idx].box?.let { charBox ->
                merged = if (merged == null) Rect(charBox) else {
                    merged!!.union(charBox)
                    merged
                }
            }
        }
    }
    val mapped = merged?.let { mapRectToSourceSpace(it, inverseMatrix, sourceWidth, sourceHeight) } ?: return null
    return expandRectScaled(mapped, sourceWidth, sourceHeight, scaleFactor)
}

private fun collectMatchesForAngle(
    recognizer: TextRecognizer,
    angleBitmap: Bitmap,
    inverseMatrix: Matrix,
    sourceWidth: Int,
    sourceHeight: Int,
    filters: List<FilterConfig>,
    boundingBoxScale: Float
): Pair<List<ColoredRect>, RedactionBreakdown> {
    val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(angleBitmap, 0)))
    val rects = mutableListOf<ColoredRect>()
    var startsCount = 0
    var endsCount = 0
    var containsCount = 0

    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            val entries = buildLineCharEntries(line)
            if (entries.isEmpty()) continue

            for (filter in filters) {
                val matchedSpans = findMatchedSpansInEntries(entries, filter)
                if (matchedSpans.isEmpty()) continue

                val colorInt = colorNameToAndroidColor(filter.colorName)
                val targetSpans = if (filter.mode == MODE_SAL) {
                    matchedSpans.map { expandSpanToAlphabetWord(entries, it) }.distinct()
                } else {
                    matchedSpans
                }

                for (span in targetSpans) {
                    entrySpanToRect(
                        entries = entries,
                        span = span,
                        inverseMatrix = inverseMatrix,
                        sourceWidth = sourceWidth,
                        sourceHeight = sourceHeight,
                        scaleFactor = boundingBoxScale
                    )?.let { rect ->
                        rects.add(ColoredRect(rect = rect, colorInt = colorInt))
                        when {
                            filter.contains -> containsCount++
                            filter.startsWith -> startsCount++
                            filter.endsWith -> endsCount++
                        }
                    }
                }
            }
        }
    }

    return Pair(
        rects,
        RedactionBreakdown(
            startsWithCount = startsCount,
            endsWithCount = endsCount,
            containsCount = containsCount
        )
    )
}

fun redactBitmapWithBreakdown(
    recognizer: TextRecognizer,
    source: Bitmap,
    filters: List<FilterConfig>,
    boundingBoxScale: Float = 2f,
    scanFiveAngles: Boolean = false,
    scanAnglesEnabled: Boolean = scanFiveAngles,
    scanAngles: List<Int> = DEFAULT_SCAN_ANGLES
): Pair<Bitmap, RedactionBreakdown> {
    val resultBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(resultBitmap)
    val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    val anglesToScan = if (scanAnglesEnabled) {
        scanAngles.map { it.toFloat() }.ifEmpty { listOf(0f) }
    } else {
        listOf(0f)
    }
    val allRects = mutableListOf<ColoredRect>()
    var totalStarts = 0
    var totalEnds = 0
    var totalContains = 0

    var enhancedSource: Bitmap? = null
    try {
        enhancedSource = createOcrEnhancedBitmap(source)
        for (angle in anglesToScan) {
            if (angle == 0f) {
                val identity = Matrix()
                val (rects, breakdown) = collectMatchesForAngle(
                    recognizer = recognizer,
                    angleBitmap = enhancedSource,
                    inverseMatrix = identity,
                    sourceWidth = resultBitmap.width,
                    sourceHeight = resultBitmap.height,
                    filters = filters,
                    boundingBoxScale = boundingBoxScale
                )
                allRects.addAll(rects)
                totalStarts += breakdown.startsWithCount
                totalEnds += breakdown.endsWithCount
                totalContains += breakdown.containsCount
            } else {
                var rotatedBmp: Bitmap? = null
                try {
                    val (rot, invMatrix) = rotateBitmapForScan(enhancedSource, angle)
                    rotatedBmp = rot
                    val (rects, breakdown) = collectMatchesForAngle(
                        recognizer = recognizer,
                        angleBitmap = rotatedBmp,
                        inverseMatrix = invMatrix,
                        sourceWidth = resultBitmap.width,
                        sourceHeight = resultBitmap.height,
                        filters = filters,
                        boundingBoxScale = boundingBoxScale
                    )
                    allRects.addAll(rects)
                    totalStarts += breakdown.startsWithCount
                    totalEnds += breakdown.endsWithCount
                    totalContains += breakdown.containsCount
                } finally {
                    rotatedBmp?.let {
                        if (!it.isRecycled) it.recycle()
                    }
                }
            }
        }
    } finally {
        if (enhancedSource != null && !enhancedSource.isRecycled) {
            enhancedSource.recycle()
        }
    }

    for (item in allRects) {
        paint.color = item.colorInt
        canvas.drawRect(item.rect, paint)
    }

    return Pair(
        resultBitmap,
        RedactionBreakdown(
            startsWithCount = totalStarts,
            endsWithCount = totalEnds,
            containsCount = totalContains
        )
    )
}

private fun loadSafeScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap {
    val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val width = info.size.width
            val height = info.size.height
            if (width > maxDimension || height > maxDimension) {
                val scale = maxDimension.toFloat() / maxOf(width.toFloat(), height.toFloat())
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            }
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
    return raw.copy(Bitmap.Config.ARGB_8888, true)
}

fun saveImageToPictures(context: Context, filename: String, writeAction: (OutputStream) -> Unit) {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TextRedactor")
        }
    }

    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw Exception("Failed to save image to Gallery")

    context.contentResolver.openOutputStream(uri)?.use { stream ->
        writeAction(stream)
    }
}
