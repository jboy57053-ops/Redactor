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
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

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

@Composable
fun BatchPhotoRedactorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var targetLetters by remember { mutableStateOf("M") }
    var selectedRule by remember { mutableStateOf("Ends with") }
    var isProcessing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("Select one or multiple photos to begin") }

    val rules = listOf("Ends with", "Starts with", "Contains")

    // Multi-photo gallery picker (up to 50 photos at once)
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

        // Previous / Next navigation when multiple photos are selected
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

        // 1. Pick Multiple Photos Button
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
            Text("1. Select Photos (Single or Multiple)")
        }

        // Target Letters Input
        OutlinedTextField(
            value = targetLetters,
            onValueChange = { targetLetters = it },
            label = { Text("Target Letter(s) (e.g. M, S, ING)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        // Rule Selector Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rules.forEach { rule ->
                FilterChip(
                    selected = selectedRule == rule,
                    onClick = { selectedRule = rule },
                    label = { Text(rule) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Batch Redact & Save Button
        Button(
            onClick = {
                if (selectedUris.isEmpty()) return@Button
                if (targetLetters.isBlank()) {
                    Toast.makeText(context, "Enter target letters first", Toast.LENGTH_SHORT).show()
                    return@Button
                }

                isProcessing = true
                val urisToProcess = selectedUris.toList()
                val query = targetLetters.trim().lowercase()
                val rule = selectedRule

                scope.launch(Dispatchers.IO) {
                    var totalWordsRedacted = 0
                    var savedCount = 0
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                    try {
                        for ((index, uri) in urisToProcess.withIndex()) {
                            withContext(Dispatchers.Main) {
                                progressText = "Processing photo ${index + 1} of ${urisToProcess.size}..."
                            }

                            // Cap max dimension at 2200px to keep 3GB RAM devices safe from OutOfMemory crashes
                            val bmp = loadSafeScaledBitmap(context, uri, maxDimension = 2200)
                            val (redactedBmp, wordsCount) = redactBitmapSync(recognizer, bmp, query, rule)
                            totalWordsRedacted += wordsCount

                            val filename = "Redacted_${System.currentTimeMillis()}_${index + 1}.png"
                            saveImageToPictures(context, filename) { out ->
                                redactedBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            savedCount++

                            // Update preview with the latest processed photo, recycle old ones cleanly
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
                else "2. Redact & Save All (${selectedUris.size})"
            )
        }
    }
}

private fun matchesRule(rawWord: String, query: String, rule: String): Boolean {
    val cleanWord = rawWord
        .replace(Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$"), "")
        .lowercase()
    if (cleanWord.isEmpty()) return false

    return when (rule) {
        "Ends with" -> cleanWord.endsWith(query)
        "Starts with" -> cleanWord.startsWith(query)
        "Contains" -> cleanWord.contains(query)
        else -> false
    }
}

private fun redactBitmapSync(
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    source: Bitmap,
    query: String,
    rule: String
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
                if (matchesRule(element.text, query, rule)) {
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
