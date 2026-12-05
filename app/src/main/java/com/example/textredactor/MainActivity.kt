package com.example.textredactor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xslf.usermodel.XSLFTextShape
import java.io.OutputStream

enum class FileType { NONE, IMAGE, PDF, PPTX }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color(0xFF0F1115)
                ) {
                    UniversalRedactorScreen()
                }
            }
        }
    }
}

@Composable
fun UniversalRedactorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("No file selected") }
    var fileType by remember { mutableStateOf(FileType.NONE) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var targetLetters by remember { mutableStateOf("M") }
    var selectedRule by remember { mutableStateOf("Ends with") }
    var isProcessing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Pick an Image, PDF, or PPTX file to begin") }

    val rules = listOf("Ends with", "Starts with", "Contains")

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            selectedUri = it
            val name = getFileName(context, it)
            fileName = name
            val mime = context.contentResolver.getType(it) ?: ""

            when {
                mime.startsWith("image/") || name.endsWith(".png", true) || name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> {
                    fileType = FileType.IMAGE
                    val bmp = loadMutableBitmap(context, it)
                    previewBitmap = bmp
                    statusText = "Image ready (${bmp.width}x${bmp.height} px)"
                }
                mime == "application/pdf" || name.endsWith(".pdf", true) -> {
                    fileType = FileType.PDF
                    previewBitmap = renderFirstPdfPage(context, it)
                    statusText = "PDF loaded: $name (Showing Page 1 preview)"
                }
                mime.contains("presentation") || name.endsWith(".pptx", true) -> {
                    fileType = FileType.PPTX
                    previewBitmap = null
                    statusText = "PowerPoint loaded: $name (Ready to redact slides)"
                }
                else -> {
                    fileType = FileType.NONE
                    previewBitmap = null
                    statusText = "Unsupported file format. Please pick Image, PDF, or PPTX."
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Universal File Redactor",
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
                    contentDescription = "Preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when (fileType) {
                            FileType.PPTX -> "📊 PPTX Presentation Selected"
                            FileType.NONE -> "No File Selected"
                            else -> "Preview Unavailable"
                        },
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = fileName,
                        color = androidx.compose.ui.graphics.Color.Gray,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Text(
            text = statusText,
            fontSize = 13.sp,
            color = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
        )

        // 1. Pick File Button
        Button(
            onClick = {
                filePicker.launch(
                    arrayOf(
                        "image/*",
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("1. Pick Image, PDF, or PPTX")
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

        // 2. Process & Export Button
        Button(
            onClick = {
                val uri = selectedUri ?: return@Button
                if (targetLetters.isBlank()) {
                    Toast.makeText(context, "Enter target letters first", Toast.LENGTH_SHORT).show()
                    return@Button
                }

                isProcessing = true
                statusText = "Processing ${fileType.name}... Please wait."

                scope.launch(Dispatchers.IO) {
                    try {
                        val query = targetLetters.trim().lowercase()
                        when (fileType) {
                            FileType.IMAGE -> {
                                val base = loadMutableBitmap(context, uri)
                                val (redactedBmp, count) = redactBitmapSync(base, query, selectedRule)
                                saveToDownloads(context, "Redacted_${System.currentTimeMillis()}.png", "image/png") { out ->
                                    redactedBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                                }
                                withContext(Dispatchers.Main) {
                                    previewBitmap = redactedBmp
                                    statusText = "Saved PNG to Downloads! ($count words blacked out)"
                                }
                            }
                            FileType.PDF -> {
                                val (firstPagePreview, totalWords, pageCount) = redactAndSavePdf(context, uri, query, selectedRule)
                                withContext(Dispatchers.Main) {
                                    if (firstPagePreview != null) previewBitmap = firstPagePreview
                                    statusText = "Saved PDF to Downloads! ($totalWords words blacked out across $pageCount pages)"
                                }
                            }
                            FileType.PPTX -> {
                                val totalWords = redactAndSavePptx(context, uri, query, selectedRule)
                                withContext(Dispatchers.Main) {
                                    statusText = "Saved PPTX to Downloads! ($totalWords words redacted in slides)"
                                }
                            }
                            FileType.NONE -> {}
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            statusText = "Error: ${e.localizedMessage}"
                        }
                    } finally {
                        withContext(Dispatchers.Main) {
                            isProcessing = false
                        }
                    }
                }
            },
            enabled = !isProcessing && fileType != FileType.NONE,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(if (isProcessing) "Processing & Saving..." else "2. Redact & Save to Downloads")
        }
    }
}

// --- CORE REDACTION ENGINES ---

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

// 1. IMAGE OCR & BLACKOUT
private fun redactBitmapSync(source: Bitmap, query: String, rule: String): Pair<Bitmap, Int> {
    val resultBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(resultBitmap)
    val blackPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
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

// 2. PDF RENDER -> OCR -> REBUILD PDF
private fun redactAndSavePdf(context: Context, uri: Uri, query: String, rule: String): Triple<Bitmap?, Int, Int> {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw Exception("Cannot open PDF")
    val renderer = PdfRenderer(pfd)
    val newPdf = PdfDocument()

    var totalMatches = 0
    var firstPageResult: Bitmap? = null
    val pageCount = renderer.pageCount

    for (i in 0 until pageCount) {
        val page = renderer.openPage(i)
        // Render at 2x scale for crisp OCR text detection
        val width = page.width * 2
        val height = page.height * 2
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()

        val (redactedPage, matches) = redactBitmapSync(bmp, query, rule)
        totalMatches += matches
        if (i == 0) firstPageResult = redactedPage

        val pageInfo = PdfDocument.PageInfo.Builder(width, height, i + 1).create()
        val pdfPage = newPdf.startPage(pageInfo)
        pdfPage.canvas.drawBitmap(redactedPage, 0f, 0f, null)
        newPdf.finishPage(pdfPage)
    }

    renderer.close()
    pfd.close()

    saveToDownloads(context, "Redacted_${System.currentTimeMillis()}.pdf", "application/pdf") { out ->
        newPdf.writeTo(out)
    }
    newPdf.close()

    return Triple(firstPageResult, totalMatches, pageCount)
}

// 3. PPTX SLIDE TEXT PARSER & REDACTOR
private fun redactAndSavePptx(context: Context, uri: Uri, query: String, rule: String): Int {
    val inputStream = context.contentResolver.openInputStream(uri) ?: throw Exception("Cannot open PPTX")
    val ppt = XMLSlideShow(inputStream)
    inputStream.close()

    var totalMatches = 0

    for (slide in ppt.slides) {
        for (shape in slide.shapes) {
            if (shape is XSLFTextShape) {
                for (paragraph in shape.textParagraphs) {
                    for (run in paragraph.textRuns) {
                        val originalText = run.rawText ?: continue
                        // Split by spaces while keeping structure, redact matching words with solid block characters
                        val words = originalText.split(Regex("(?<=\\s)|(?=\\s)"))
                        val updatedText = words.joinToString("") { token ->
                            if (token.isNotBlank() && matchesRule(token, query, rule)) {
                                totalMatches++
                                "█".repeat(token.length)
                            } else {
                                token
                            }
                        }
                        run.setText(updatedText)
                    }
                }
            }
        }
    }

    saveToDownloads(
        context,
        "Redacted_${System.currentTimeMillis()}.pptx",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    ) { out ->
        ppt.write(out)
    }
    ppt.close()

    return totalMatches
}

// --- FILE HELPERS ---

private fun renderFirstPdfPage(context: Context, uri: Uri): Bitmap? {
    return try {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        val renderer = PdfRenderer(pfd)
        val page = renderer.openPage(0)
        val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()
        renderer.close()
        pfd.close()
        bmp
    } catch (e: Exception) {
        null
    }
}

private fun loadMutableBitmap(context: Context, uri: Uri): Bitmap {
    val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
    return raw.copy(Bitmap.Config.ARGB_8888, true)
}

private fun getFileName(context: Context, uri: Uri): String {
    var result = "Selected_File"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) result = cursor.getString(idx)
        }
    }
    return result
}

private fun saveToDownloads(context: Context, filename: String, mimeType: String, writeAction: (OutputStream) -> Unit) {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
    }

    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw Exception("Failed to create file in Downloads")

    context.contentResolver.openOutputStream(uri)?.use { stream ->
        writeAction(stream)
    }
}

