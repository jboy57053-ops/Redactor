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
private const val KEY_LETTERS_2 = "letters_2"
private const val KEY_RULE_2 = "rule_2"
private const val KEY_MODE = "redaction_mode"

private const val MODE_SAL = "Sal Mode"
private const val MODE_LETRA = "Letra Mode"

data class RedactionRule(
    val letters: String,
    val ruleType: String
)

private data class SavedSettings(
    val letters1: String,
    val rule1: String,
    val letters2: String,
    val rule2: String,
    val mode: String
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
        letters2 = prefs.getString(KEY_LETTERS_2, "") ?: "",
        rule2 = prefs.getString(KEY_RULE_2, "Starts with") ?: "Starts with",
        mode = prefs.getString(KEY_MODE, MODE_SAL) ?: MODE_SAL
    )
}

private fun savePrefs(
    context: Context,
    l1: String,
    r1: String,
    l2: String,
    r2: String,
    mode: String
) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LETTERS_1, l1)
        .putString(KEY_RULE_1, r1)
        .putString(KEY_LETTERS_2, l2)
        .putString(KEY_RULE_2, r2)
        .putString(KEY_MODE, mode)
        .apply()
}

@Composable
fun BatchPhotoRedactorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initial = remember { loadSavedPrefs(context) }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showOptions by remember { mutableStateOf(false) }

    var letters1 by remember { mutableStateOf(initial.letters1) }
    var rule1 by remember { mutableStateOf(initial.rule1) }
    var letters2 by remember { mutableStateOf(initial.letters2) }
    var rule2 by remember { mutableStateOf(initial.rule2) }
    var selectedMode by remember { mutableStateOf(initial.mode) }

    var isProcessing by remember { mutableStateOf(false) }

    val rules = listOf("Ends with", "Starts with", "Contains")
    val modes = listOf(MODE_SAL, MODE_LETRA)

    fun persistOptions(
        newL1: String = letters1,
        newR1: String = rule1,
        newL2: String = letters2,
        newR2: String = rule2,
        newMode: String = selectedMode
    ) {
        savePrefs(context, newL1, newR1, newL2, newR2, newMode)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            currentIndex = 0
            previewBitmap = loadSafeScaledBitmap(context, uris[0], maxDimension = 1600)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Select Image Button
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

        // Clean Change Options Button (No extra instructional or summary text)
        OutlinedButton(
            onClick = { showOptions = !showOptions },
            enabled = !isProcessing,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Change Options")
        }

        // Options Panel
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
                    // Sal Mode / Letra Mode Toggle Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        modes.forEach { mode ->
                            val isSelected = selectedMode == mode
                            if (isSelected) {
                                Button(
                                    onClick = {
                                        selectedMode = mode
                                        persistOptions(newMode = mode)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(mode)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        selectedMode = mode
                                        persistOptions(newMode = mode)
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

                    // Filter 1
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

                    HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF2A2F3A))

                    // Filter 2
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
                }
            }
        }

        // Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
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
                            previewBitmap = loadSafeScaledBitmap(context, selectedUris[currentIndex], 1600)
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
                            previewBitmap = loadSafeScaledBitmap(context, selectedUris[currentIndex], 1600)
                        }
                    },
                    enabled = currentIndex < selectedUris.size - 1 && !isProcessing
                ) {
                    Text("Next >")
                }
            }
        }

        // Redact & Save Button
        Button(
            onClick = {
                if (selectedUris.isEmpty()) return@Button

                val activeRules = buildList {
                    if (letters1.isNotBlank()) add(RedactionRule(letters1.trim().lowercase(), rule1))
                    if (letters2.isNotBlank()) add(RedactionRule(letters2.trim().lowercase(), rule2))
                }

                if (activeRules.isEmpty()) return@Button

                isProcessing = true
                val urisToProcess = selectedUris.toList()
                val modeToUse = selectedMode

                scope.launch(Dispatchers.IO) {
                    var savedCount = 0
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                    try {
                        for ((index, uri) in urisToProcess.withIndex()) {
                            val bmp = loadSafeScaledBitmap(context, uri, maxDimension = 2200)
                            val redactedBmp = redactBitmapSync(recognizer, bmp, activeRules, modeToUse)

                            val filename = "Redacted_${System.currentTimeMillis()}_${index + 1}.png"
                            saveImageToPictures(context, filename) { out ->
                                redactedBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            savedCount++

                            if (index == urisToProcess.lastIndex) {
                                withContext(Dispatchers.Main) {
                                    currentIndex = index
                                    previewBitmap = redactedBmp
                                }
                            } else {
                                redactedBmp.recycle()
                            }
                            if (bmp !== redactedBmp && !bmp.isRecycled) {
                                bmp.recycle()
                            }
                        }

                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Saved ($savedCount)", Toast.LENGTH_SHORT).show()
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
    }
}

private fun findMatchedCharIndices(cleanWord: String, rules: List<RedactionRule>): Set<Int> {
    val matchedIndices = mutableSetOf<Int>()
    for (rule in rules) {
        val q = rule.letters
        if (q.isEmpty() || cleanWord.length < q.length) continue

        when (rule.ruleType) {
            "Starts with" -> {
                if (cleanWord.startsWith(q)) {
                    for (i in q.indices) matchedIndices.add(i)
                }
            }
            "Ends with" -> {
                if (cleanWord.endsWith(q)) {
                    val start = cleanWord.length - q.length
                    for (i in start until cleanWord.length) matchedIndices.add(i)
                }
            }
            "Contains" -> {
                var searchFrom = 0
                while (searchFrom <= cleanWord.length - q.length) {
                    val idx = cleanWord.indexOf(q, searchFrom)
                    if (idx == -1) break
                    for (i in idx until idx + q.length) matchedIndices.add(i)
                    searchFrom = idx + 1
                }
            }
        }
    }
    return matchedIndices
}

private fun drawLetraRedaction(
    element: Text.Element,
    matchedCleanIndices: Set<Int>,
    cleanLength: Int,
    canvas: Canvas,
    paint: Paint
) {
    val rawText = element.text
    val leadingTrim = rawText.indexOfFirst { it.isLetterOrDigit() }.coerceAtLeast(0)
    val symbols = element.symbols

    // Prefer exact ML Kit character symbol bounding boxes when counts align
    if (symbols.size == rawText.length) {
        for (cleanIdx in matchedCleanIndices) {
            val rawIdx = leadingTrim + cleanIdx
            if (rawIdx in symbols.indices) {
                symbols[rawIdx].boundingBox?.let { rect ->
                    canvas.drawRect(rect, paint)
                }
            }
        }
    } else {
        // Fallback proportional slice across the word box if symbol count differs
        val box = element.boundingBox ?: return
        if (cleanLength <= 0) return
        val charWidth = box.width().toFloat() / cleanLength.toFloat()
        for (cleanIdx in matchedCleanIndices) {
            val left = (box.left + cleanIdx * charWidth).toInt()
            val right = (box.left + (cleanIdx + 1) * charWidth).toInt()
            canvas.drawRect(Rect(left, box.top, right, box.bottom), paint)
        }
    }
}

private fun redactBitmapSync(
    recognizer: TextRecognizer,
    source: Bitmap,
    rules: List<RedactionRule>,
    mode: String
): Bitmap {
    val resultBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(resultBitmap)
    val blackPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(source, 0)))

    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            for (element in line.elements) {
                val cleanWord = element.text
                    .replace(Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$"), "")
                    .lowercase()
                if (cleanWord.isEmpty()) continue

                val matchedIndices = findMatchedCharIndices(cleanWord, rules)
                if (matchedIndices.isNotEmpty()) {
                    if (mode == MODE_LETRA) {
                        drawLetraRedaction(element, matchedIndices, cleanWord.length, canvas, blackPaint)
                    } else {
                        element.boundingBox?.let { rect ->
                            canvas.drawRect(rect, blackPaint)
                        }
                    }
                }
            }
        }
    }
    return resultBitmap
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
