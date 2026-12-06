package com.example.textredactor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

private const val PREFS_NAME = "text_redactor_prefs"
private const val KEY_LETTERS_1 = "letters_1"
private const val KEY_RULE_1 = "rule_1"
private const val KEY_MODE_1 = "mode_1"
private const val KEY_LETTERS_2 = "letters_2"
private const val KEY_RULE_2 = "rule_2"
private const val KEY_MODE_2 = "mode_2"

private const val MODE_SAL = "Sal Mode"
private const val MODE_LETRA = "Letra Mode"
private const val MAX_SELECTED_PHOTOS = 85

data class RedactionRule(
    val letters: String,
    val ruleType: String,
    val mode: String
)

private data class SavedSettings(
    val letters1: String,
    val rule1: String,
    val mode1: String,
    val letters2: String,
    val rule2: String,
    val mode2: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color(0xFF0F1115)
                ) {
                    BatchPhotoRedactorScreen()
                }
            }
        }
    }
}

private fun loadSavedPrefs(context: Context): SavedSettings {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return SavedSettings(
        letters1 = prefs.getString(KEY_LETTERS_1, "M") ?: "M",
        rule1 = prefs.getString(KEY_RULE_1, "Ends with") ?: "Ends with",
        mode1 = prefs.getString(KEY_MODE_1, MODE_SAL) ?: MODE_SAL,
        letters2 = prefs.getString(KEY_LETTERS_2, "") ?: "",
        rule2 = prefs.getString(KEY_RULE_2, "Starts with") ?: "Starts with",
        mode2 = prefs.getString(KEY_MODE_2, MODE_SAL) ?: MODE_SAL
    )
}

private fun savePrefs(
    context: Context,
    l1: String,
    r1: String,
    m1: String,
    l2: String,
    r2: String,
    m2: String
) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LETTERS_1, l1)
        .putString(KEY_RULE_1, r1)
        .putString(KEY_MODE_1, m1)
        .putString(KEY_LETTERS_2, l2)
        .putString(KEY_RULE_2, r2)
        .putString(KEY_MODE_2, m2)
        .apply()
}

@Composable
fun BatchPhotoRedactorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initial = remember { loadSavedPrefs(context) }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showOptions by remember { mutableStateOf(false) }

    var letters1 by remember { mutableStateOf(initial.letters1) }
    var rule1 by remember { mutableStateOf(initial.rule1) }
    var mode1 by remember { mutableStateOf(initial.mode1) }

    var letters2 by remember { mutableStateOf(initial.letters2) }
    var rule2 by remember { mutableStateOf(initial.rule2) }
    var mode2 by remember { mutableStateOf(initial.mode2) }

    var isProcessing by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableStateOf(0f) }
    var progressPercent by remember { mutableStateOf(0) }
    var photosProcessedCount by remember { mutableStateOf(0) }
    var totalPhotosCount by remember { mutableStateOf(0) }
    var showProgressUi by remember { mutableStateOf(false) }
    var summaryResultText by remember { mutableStateOf("") }

    val rules = listOf("Ends with", "Starts with", "Contains")
    val modes = listOf(MODE_SAL, MODE_LETRA)

    fun persistOptions(
        newL1: String = letters1,
        newR1: String = rule1,
        newM1: String = mode1,
        newL2: String = letters2,
        newR2: String = rule2,
        newM2: String = mode2
    ) {
        savePrefs(context, newL1, newR1, newM1, newL2, newR2, newM2)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_SELECTED_PHOTOS)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedUris = uris.take(MAX_SELECTED_PHOTOS)
            currentIndex = 0
            summaryResultText = ""
            showProgressUi = false
            previewBitmap = loadSafeScaledBitmap(context, selectedUris[0], maxDimension = 1400)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
            onClick = { showOptions = !showOptions },
            enabled = !isProcessing,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Change Options")
        }

        if (showOptions) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = androidx.compose.ui.graphics.Color(0xFF161920)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = letters1,
                        onValueChange = {
                            letters1 = it
                            persistOptions(newL1 = it)
                        },
                        label = { Text("Target 1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rules.forEach { rule ->
                            FilterChip(
                                selected = rule1 == rule,
                                onClick = {
                                    rule1 = rule
                                    persistOptions(newR1 = rule)
                                },
                                label = { Text(rule, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        modes.forEach { mode ->
                            if (mode1 == mode) {
                                Button(
                                    onClick = {
                                        mode1 = mode
                                        persistOptions(newM1 = mode)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(mode)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        mode1 = mode
                                        persistOptions(newM1 = mode)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(mode)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF2A2F3A))

                    OutlinedTextField(
                        value = letters2,
                        onValueChange = {
                            letters2 = it
                            persistOptions(newL2 = it)
                        },
                        label = { Text("Target 2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rules.forEach { rule ->
                            FilterChip(
                                selected = rule2 == rule,
                                onClick = {
                                    rule2 = rule
                                    persistOptions(newR2 = rule)
                                },
                                label = { Text(rule, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        modes.forEach { mode ->
                            if (mode2 == mode) {
                                Button(
                                    onClick = {
                                        mode2 = mode
                                        persistOptions(newM2 = mode)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(mode)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        mode2 = mode
                                        persistOptions(newM2 = mode)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(mode)
                                }
                            }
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
                LinearProgressIndicator(
                    progress = progressFraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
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
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap!!.asImageBitmap(),
                    contentDescription = "Preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }

        if (selectedUris.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        if (currentIndex > 0) {
                            currentIndex--
                            previewBitmap = loadSafeScaledBitmap(context, selectedUris[currentIndex], 1400)
                        }
                    },
                    enabled = currentIndex > 0 && !isProcessing
                ) {
                    Text("< Prev")
                }

                Text(
                    text = "${currentIndex + 1} / ${selectedUris.size}",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedButton(
                    onClick = {
                        if (currentIndex < selectedUris.size - 1) {
                            currentIndex++
                            previewBitmap = loadSafeScaledBitmap(context, selectedUris[currentIndex], 1400)
                        }
                    },
                    enabled = currentIndex < selectedUris.size - 1 && !isProcessing
                ) {
                    Text("Next >")
                }
            }
        }

        Button(
            onClick = {
                if (selectedUris.isEmpty()) return@Button

                val activeRules = buildList {
                    if (letters1.isNotBlank()) {
                        add(RedactionRule(letters1.trim().lowercase(), rule1, mode1))
                    }
                    if (letters2.isNotBlank()) {
                        add(RedactionRule(letters2.trim().lowercase(), rule2, mode2))
                    }
                }

                if (activeRules.isEmpty()) return@Button

                val urisToProcess = selectedUris.toList()
                val total = urisToProcess.size

                isProcessing = true
                showProgressUi = true
                summaryResultText = ""
                progressFraction = 0f
                progressPercent = 0
                photosProcessedCount = 0
                totalPhotosCount = total

                scope.launch(Dispatchers.IO) {
                    var totalFilteredWords = 0
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                    try {
                        for ((index, uri) in urisToProcess.withIndex()) {
                            var bmp: Bitmap? = null
                            var keepForPreview = false
                            try {
                                bmp = loadSafeScaledBitmap(context, uri, maxDimension = 1600)
                                val (processed, wordsInPhoto) = redactBitmapSync(recognizer, bmp, activeRules)
                                totalFilteredWords += wordsInPhoto

                                val filename = "Redacted_${System.currentTimeMillis()}_${index + 1}.png"
                                saveImageToPictures(context, filename) { out ->
                                    processed.compress(Bitmap.CompressFormat.PNG, 100, out)
                                }

                                if (index == urisToProcess.lastIndex) {
                                    keepForPreview = true
                                    withContext(Dispatchers.Main) {
                                        currentIndex = index
                                        previewBitmap = processed
                                    }
                                } else if (!processed.isRecycled) {
                                    processed.recycle()
                                }
                            } catch (_: Exception) {
                                // Skip unreadable/problematic photo without crashing the batch
                            } finally {
                                bmp?.let {
                                    if (!keepForPreview && !it.isRecycled) {
                                        it.recycle()
                                    }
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

                        withContext(Dispatchers.Main) {
                            summaryResultText = "$totalFilteredWords Words have been filtered"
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
            },
            enabled = !isProcessing && selectedUris.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(if (isProcessing) "Processing..." else "Redact (${selectedUris.size})")
        }

        if (summaryResultText.isNotEmpty()) {
            Text(
                text = summaryResultText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = androidx.compose.ui.graphics.Color.White
            )
        }
    }
}

private fun expandRect2x(rect: Rect, boundsWidth: Int, boundsHeight: Int): Rect {
    val cx = rect.exactCenterX()
    val cy = rect.exactCenterY()
    val halfW = rect.width().toFloat()
    val halfH = rect.height().toFloat()

    val left = (cx - halfW).toInt().coerceIn(0, boundsWidth)
    val top = (cy - halfH).toInt().coerceIn(0, boundsHeight)
    val right = (cx + halfW).toInt().coerceIn(0, boundsWidth)
    val bottom = (cy + halfH).toInt().coerceIn(0, boundsHeight)
    return Rect(left, top, right, bottom)
}

private fun findMatchedSpans(cleanWord: String, query: String, ruleType: String): List<IntRange> {
    if (cleanWord.isEmpty() || query.isEmpty() || cleanWord.length < query.length) return emptyList()
    val spans = mutableListOf<IntRange>()

    when (ruleType) {
        "Starts with" -> {
            if (cleanWord.startsWith(query)) {
                spans.add(0 until query.length)
            }
        }
        "Ends with" -> {
            if (cleanWord.endsWith(query)) {
                val start = cleanWord.length - query.length
                spans.add(start until cleanWord.length)
            }
        }
        "Contains" -> {
            var searchFrom = 0
            while (searchFrom <= cleanWord.length - query.length) {
                val idx = cleanWord.indexOf(query, searchFrom)
                if (idx == -1) break
                spans.add(idx until (idx + query.length))
                searchFrom = idx + 1
            }
        }
    }
    return spans
}

private fun spanToRect(
    element: Text.Element,
    span: IntRange,
    cleanLength: Int,
    leadingTrim: Int,
    bitmapWidth: Int,
    bitmapHeight: Int
): Rect? {
    val rawText = element.text
    val symbols = element.symbols

    if (symbols.size == rawText.length) {
        var merged: Rect? = null
        for (cleanIdx in span) {
            val rawIdx = leadingTrim + cleanIdx
            if (rawIdx in symbols.indices) {
                symbols[rawIdx].boundingBox?.let { symBox ->
                    merged = if (merged == null) Rect(symBox) else {
                        merged!!.union(symBox)
                        merged
                    }
                }
            }
        }
        if (merged != null) {
            return expandRect2x(merged!!, bitmapWidth, bitmapHeight)
        }
    }

    val box = element.boundingBox ?: return null
    if (cleanLength <= 0) return null
    val charWidth = box.width().toFloat() / cleanLength.toFloat()
    val left = (box.left + span.first * charWidth).toInt()
    val right = (box.left + (span.last + 1) * charWidth).toInt()
    return expandRect2x(Rect(left, box.top, right, box.bottom), bitmapWidth, bitmapHeight)
}

private fun redactBitmapSync(
    recognizer: TextRecognizer,
    source: Bitmap,
    rules: List<RedactionRule>
): Pair<Bitmap, Int> {
    val resultBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(resultBitmap)
    val blackPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(source, 0)))
    var filteredWordsCount = 0

    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            for (element in line.elements) {
                val rawText = element.text
                val leadingTrim = rawText.indexOfFirst { it.isLetterOrDigit() }.coerceAtLeast(0)
                val cleanWord = rawText
                    .replace(Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$"), "")
                    .lowercase()
                if (cleanWord.isEmpty()) continue

                var wordMatched = false
                val rectsToDraw = mutableListOf<Rect>()

                for (rule in rules) {
                    val spans = findMatchedSpans(cleanWord, rule.letters, rule.ruleType)
                    if (spans.isNotEmpty()) {
                        wordMatched = true
                        if (rule.mode == MODE_LETRA) {
                            for (span in spans) {
                                spanToRect(
                                    element = element,
                                    span = span,
                                    cleanLength = cleanWord.length,
                                    leadingTrim = leadingTrim,
                                    bitmapWidth = resultBitmap.width,
                                    bitmapHeight = resultBitmap.height
                                )?.let { rectsToDraw.add(it) }
                            }
                        } else {
                            element.boundingBox?.let { wordBox ->
                                rectsToDraw.add(
                                    expandRect2x(wordBox, resultBitmap.width, resultBitmap.height)
                                )
                            }
                        }
                    }
                }

                if (wordMatched) {
                    filteredWordsCount++
                    for (rect in rectsToDraw) {
                        canvas.drawRect(rect, blackPaint)
                    }
                }
            }
        }
    }

    return Pair(resultBitmap, filteredWordsCount)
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
                val scale = maxDimension.toFloat() / maxOf(width, height)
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

private fun saveImageToPictures(context: Context, filename: String, writeAction: (OutputStream) -> Unit) {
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
