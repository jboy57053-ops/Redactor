package com.example.textredactor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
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

data class RedactionRule(
    val letters: String,
    val ruleType: String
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

private fun loadSavedPrefs(context: Context): Quadruple<String, String, String, String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val l1 = prefs.getString(KEY_LETTERS_1, "M") ?: "M"
    val r1 = prefs.getString(KEY_RULE_1, "Ends with") ?: "Ends with"
    val l2 = prefs.getString(KEY_LETTERS_2, "") ?: ""
    val r2 = prefs.getString(KEY_RULE_2, "Starts with") ?: "Starts with"
    return Quadruple(l1, r1, l2, r2)
}

private fun savePrefs(context: Context, l1: String, r1: String, l2: String, r2: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LETTERS_1, l1)
        .putString(KEY_RULE_1, r1)
        .putString(KEY_LETTERS_2, l2)
        .putString(KEY_RULE_2, r2)
        .apply()
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
fun BatchPhotoRedactorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initial = remember { loadSavedPrefs(context) }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showOptions by remember { mutableStateOf(false) }

    var letters1 by remember { mutableStateOf(initial.first) }
    var rule1 by remember { mutableStateOf(initial.second) }
    var letters2 by remember { mutableStateOf(initial.third) }
    var rule2 by remember { mutableStateOf(initial.fourth) }

    var isProcessing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("Select one or multiple photos to begin") }

    val rules = listOf("Ends with", "Starts with", "Contains")

    fun persistOptions(
        newL1: String = letters1,
        newR1: String = rule1,
        newL2: String = letters2,
        newR2: String = rule2
    ) {
        savePrefs(context, newL1, newR1, newL2, newR2)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            currentIndex = 0
            previewBitmap = loadSafeScaledBitmap(context, uris[0], maxDimension = 1600)
            progressText = "${uris.size} photo(s) selected — showing 1 of ${uris.size}"
        }
    }

    val activeRulesSummary = buildList {
        if (letters1.isNotBlank()) add("$rule1 \"${letters1.trim()}\"")
        if (letters2.isNotBlank()) add("$rule2 \"${letters2.trim()}\"")
    }.ifEmpty { listOf("No active filter set") }.joinToString("  |  ")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Batch Photo Redactor",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = androidx.compose.ui.graphics.Color.White
        )

        // 1. Select Image Button right up front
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

        // Current saved filter summary + Change Options toggle button
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = androidx.compose.ui.graphics.Color(0xFF1A1D24)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Active Filters (Saved)",
                        fontSize = 11.sp,
                        color = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
                    )
                    Text(
                        text = activeRulesSummary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                }

                OutlinedButton(
                    onClick = { showOptions = !showOptions },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (showOptions) "Hide Options" else "Change Options")
                }
            }
        }

        // Hidden until "Change Options" is tapped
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
                    // Filter Slot 1
                    Text(
                        text = "Filter 1",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    OutlinedTextField(
                        value = letters1,
                        onValueChange = {
                            letters1 = it
                            persistOptions(newL1 = it)
                        },
                        label = { Text("Target Letter(s) #1 (e.g. M)") },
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

                    // Filter Slot 2
                    Text(
                        text = "Filter 2 (Optional)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    OutlinedTextField(
                        value = letters2,
                        onValueChange = {
                            letters2 = it
                            persistOptions(newL2 = it)
                        },
                        label = { Text("Target Letter(s) #2 (e.g. S)") },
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
                .height(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(androidx.compose.ui.graphics.Color(0xFF1A1D24)),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap!!.asImageBitmap(),
                    contentDescription = "Photo Preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text(
                    text = "No Photos Selected",
                    color = androidx.compose.ui.graphics.Color.Gray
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
                            progressText = "Photo ${currentIndex + 1} of ${selectedUris.size}"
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
                            progressText = "Photo ${currentIndex + 1} of ${selectedUris.size}"
                        }
                    },
                    enabled = currentIndex < selectedUris.size - 1 && !isProcessing
                ) {
                    Text("Next >")
                }
            }
        }

        Text(
            text = progressText,
            fontSize = 13.sp,
            color = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
        )

        // Redact & Save Button
        Button(
            onClick = {
                if (selectedUris.isEmpty()) return@Button

                val activeRules = buildList {
                    if (letters1.isNotBlank()) add(RedactionRule(letters1.trim().lowercase(), rule1))
                    if (letters2.isNotBlank()) add(RedactionRule(letters2.trim().lowercase(), rule2))
                }

                if (activeRules.isEmpty()) {
                    Toast.makeText(
                        context,
                        "Enter at least one target letter in Change Options first",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@Button
                }

                isProcessing = true
                val urisToProcess = selectedUris.toList()

                scope.launch(Dispatchers.IO) {
                    var totalWordsRedacted = 0
                    var savedCount = 0
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                    try {
                        for ((index, uri) in urisToProcess.withIndex()) {
                            withContext(Dispatchers.Main) {
                                progressText = "Processing photo ${index + 1} of ${urisToProcess.size}..."
                            }

                            val bmp = loadSafeScaledBitmap(context, uri, maxDimension = 2200)
                            val (redactedBmp, wordsCount) = redactBitmapSync(recognizer, bmp, activeRules)
                            totalWordsRedacted += wordsCount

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
                            progressText = "Done! Saved $savedCount photo(s) to Pictures/TextRedactor ($totalWordsRedacted words blacked out)"
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            progressText = "Error: ${e.localizedMessage}"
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
            Text(
                if (isProcessing) "Processing Photos..."
                else "Redact & Save All (${selectedUris.size})"
            )
        }
    }
}

private fun matchesSingleRule(cleanWord: String, query: String, rule: String): Boolean {
    if (cleanWord.isEmpty() || query.isEmpty()) return false
    return when (rule) {
        "Ends with" -> cleanWord.endsWith(query)
        "Starts with" -> cleanWord.startsWith(query)
        "Contains" -> cleanWord.contains(query)
        else -> false
    }
}

private fun matchesAnyRule(rawWord: String, rules: List<RedactionRule>): Boolean {
    val cleanWord = rawWord
        .replace(Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$"), "")
        .lowercase()
    if (cleanWord.isEmpty()) return false
    return rules.any { matchesSingleRule(cleanWord, it.letters, it.ruleType) }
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

    var matchCount = 0
    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            for (element in line.elements) {
                if (matchesAnyRule(element.text, rules)) {
                    element.boundingBox?.let { rect ->
                        canvas.drawRect(rect, blackPaint)
                        matchCount++
                    }
                }
            }
        }
    }
    return Pair(resultBitmap, matchCount)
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
