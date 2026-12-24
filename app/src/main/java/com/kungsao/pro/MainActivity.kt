package com.kungsao.pro

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.view.View
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.IOException
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val DEFAULT_BACKEND = "https://kung-sao-9-16-pro-1.onrender.com"
private const val MAX_UPLOAD_BYTES = 200L * 1024L * 1024L

private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(60, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.MINUTES)
    .readTimeout(30, TimeUnit.MINUTES)
    .callTimeout(3, TimeUnit.HOURS)
    .retryOnConnectionFailure(true)
    .build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 11, 28)
        window.navigationBarColor = android.graphics.Color.rgb(16, 11, 28)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF100B1C)
                ) {
                    VideoTranslatorScreen()
                }
            }
        }
    }
}

@Composable
private fun VideoPreview916(uri: Uri?) {
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var isReady by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(uri) {
        onDispose {
            videoView?.stopPlayback()
            videoView = null
            isReady = false
            isPlaying = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "📱 មើលវីដេអូ 9:16 • បង្ហាញរូបភាពដើមទាំងមូល",
            color = Color(0xFF63E6E2),
            fontSize = 16.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (uri == null) {
                Text("សូមជ្រើសរើសវីដេអូជាមុន", color = Color.White)
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        VideoView(context).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            val controls = MediaController(context)
                            controls.setAnchorView(this)
                            setMediaController(controls)
                            setOnPreparedListener { mediaPlayer ->
                                requestLayout()
                                isReady = true
                                playerError = null
                            }
                            setOnCompletionListener { isPlaying = false }
                            setOnErrorListener { _, what, extra ->
                                isReady = false
                                isPlaying = false
                                playerError = "មិនអាចចាក់វីដេអូនេះបាន (កូដ $what/$extra)"
                                true
                            }
                            tag = uri.toString()
                            setVideoURI(uri)
                            videoView = this
                        }
                    },
                    update = { view ->
                        if (view.tag != uri.toString()) {
                            view.tag = uri.toString()
                            isReady = false
                            isPlaying = false
                            playerError = null
                            view.setVideoURI(uri)
                        }
                    }
                )
            }
        }
        if (playerError != null) {
            Text(playerError ?: "", color = Color(0xFFFF8A80), fontSize = 12.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                modifier = Modifier.weight(1f),
                enabled = uri != null && isReady,
                onClick = {
                    videoView?.let { player ->
                        if (player.isPlaying) {
                            player.pause()
                            isPlaying = false
                        } else {
                            player.start()
                            isPlaying = true
                        }
                    }
                }
            ) {
                Text(if (isPlaying) "⏸ ផ្អាក" else "▶ ចាក់")
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                enabled = uri != null && isReady,
                onClick = {
                    videoView?.let { player ->
                        player.seekTo((player.currentPosition - 5000).coerceAtLeast(0))
                    }
                }
            ) { Text("⏪ 5 វិនាទី") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                enabled = uri != null && isReady,
                onClick = {
                    videoView?.let { player ->
                        player.seekTo(player.currentPosition + 5000)
                    }
                }
            ) { Text("⏩ 5 វិនាទី") }
        }
    }
}

private fun readDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
            } ?: uri.lastPathSegment
    } catch (_: Exception) {
        uri.lastPathSegment
    } ?: "video.mp4"
}

@Composable
fun VideoTranslatorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("មិនទាន់ជ្រើសរើសវីដេអូ") }
    var backendUrl by remember { mutableStateOf(DEFAULT_BACKEND) }
    var status by remember { mutableStateOf("រង់ចាំវីដេអូ") }
    var translatedText by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var readyDownloadUrl by remember { mutableStateOf<String?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri ->
        if (pickedUri != null) {
            selectedUri = pickedUri
            selectedName = readDisplayName(context, pickedUri)
            status = "បានជ្រើសរើស៖ $selectedName • កំពុងរៀបចំ Preview"
            translatedText = ""
            progress = 0f
            readyDownloadUrl = null
        } else {
            status = "មិនទាន់បានជ្រើសរើសវីដេអូ"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100B1C))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "🎬 KUNG SAO 9:16 PRO",
            color = Color(0xFF63E6E2),
            fontSize = 24.sp
        )
        Text(
            "បកប្រែវីដេអូទៅជាភាសាខ្មែរ",
            color = Color.White,
            fontSize = 16.sp
        )

        Button(
            onClick = { videoPicker.launch("video/*") },
            enabled = !working,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📂 ជ្រើសរើសវីដេអូពីទូរសព្ទ")
        }

        Text("ឯកសារ៖ $selectedName", color = Color.White, fontSize = 13.sp)
        VideoPreview916(selectedUri)

        OutlinedTextField(
            value = backendUrl,
            onValueChange = { backendUrl = it },
            label = { Text("Render Backend URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Button(
            onClick = {
                val uriToUpload = selectedUri ?: return@Button
                val baseUrl = backendUrl.trim().trimEnd('/')
                if (!baseUrl.startsWith("https://")) {
                    status = "សូមបញ្ចូល Render URL ដែលចាប់ផ្ដើមដោយ https://"
                    return@Button
                }

                working = true
                progress = 0.02f
                translatedText = ""
                readyDownloadUrl = null
                status = "កំពុងរៀបចំឯកសារវីដេអូ…"

                scope.launch {
                    try {
                        val jobId = withContext(Dispatchers.IO) {
                            val mimeType = context.contentResolver.getType(uriToUpload)
                                ?.takeIf { it.startsWith("video/") } ?: "video/mp4"
                            val uploadFile = File.createTempFile(
                                "kung-sao-video-",
                                ".mp4",
                                context.cacheDir
                            )
                            try {
                                val input = context.contentResolver.openInputStream(uriToUpload)
                                    ?: throw IOException("មិនអាចបើកវីដេអូពីទូរសព្ទបានទេ")
                                input.use { source ->
                                    uploadFile.outputStream().use { target ->
                                        source.copyTo(target)
                                    }
                                }

                                if (!uploadFile.exists() || uploadFile.length() <= 0L) {
                                    throw IOException("ឯកសារវីដេអូទទេ ឬមិនអាចអានបាន")
                                }
                                if (uploadFile.length() > MAX_UPLOAD_BYTES) {
                                    throw IOException("វីដេអូធំជាង 200 MB។ សូមកាត់បន្ថយទំហំមុន Upload")
                                }

                                val requestBody = MultipartBody.Builder()
                                    .setType(MultipartBody.FORM)
                                    .addFormDataPart(
                                        "video",
                                        selectedName.replace(Regex("[\\r\\n\"]"), "_"),
                                        uploadFile.asRequestBody(mimeType.toMediaType())
                                    )
                                    .build()

                                val request = Request.Builder()
                                    .url("$baseUrl/api/video/jobs")
                                    .post(requestBody)
                                    .build()

                                httpClient.newCall(request).execute().use { response ->
                                    val responseText = response.body?.string().orEmpty()
                                    if (!response.isSuccessful) {
                                        throw IOException("Upload HTTP ${response.code}: $responseText")
                                    }
                                    val responseJson = JSONObject(responseText)
                                    responseJson.optString("jobId").takeIf { it.isNotBlank() }
                                        ?: throw IOException("Server មិនបានផ្ញើ Job ID មកទេ")
                                }
                            } finally {
                                uploadFile.delete()
                            }
                        }

                        status = "Upload រួចរាល់ • AI កំពុងវិភាគ និងបកប្រែ…"
                        var completed = false
                        var attempts = 0
                        while (!completed && attempts < 14400) {
                            delay(3000)
                            attempts++

                            val responseText = withContext(Dispatchers.IO) {
                                val request = Request.Builder()
                                    .url("$baseUrl/api/video/jobs/$jobId")
                                    .get()
                                    .build()
                                httpClient.newCall(request).execute().use { response ->
                                    val bodyText = response.body?.string().orEmpty()
                                    if (!response.isSuccessful) {
                                        throw IOException("ពិនិត្យស្ថានភាព HTTP ${response.code}: $bodyText")
                                    }
                                    bodyText
                                }
                            }

                            val json = JSONObject(responseText)
                            val serverProgress = json.optInt("progress", -1)
                            if (serverProgress >= 0) {
                                progress = (serverProgress.coerceIn(0, 100) / 100f)
                            } else {
                                progress = (progress + 0.005f).coerceAtMost(0.95f)
                            }

                            when (json.optString("status").lowercase()) {
                                "completed" -> {
                                    val result = json.optJSONObject("result")
                                    val segments = result?.optJSONArray("segments")
                                    val textBuilder = StringBuilder()
                                    if (segments != null) {
                                        for (index in 0 until segments.length()) {
                                            val segment = segments.optJSONObject(index) ?: continue
                                            val khmer = segment.optString("khmer", "").trim()
                                            if (khmer.isNotEmpty()) {
                                                val start = segment.optDouble("start", 0.0)
                                                textBuilder.append("[")
                                                    .append(String.format("%.1f", start))
                                                    .append("s] ")
                                                    .append(khmer)
                                                    .append("\n")
                                            }
                                        }
                                    }
                                    translatedText = textBuilder.toString()
                                        .ifBlank { "Server មិនបានផ្ញើអត្ថបទខ្មែរមកទេ" }

                                    val downloadPath = json.optString("downloadUrl", "")
                                    if (downloadPath.isNotBlank()) {
                                        readyDownloadUrl = if (
                                            downloadPath.startsWith("http://") ||
                                            downloadPath.startsWith("https://")
                                        ) downloadPath else "$baseUrl/${downloadPath.trimStart('/')}"
                                        status = "រួចរាល់ • សូមចុចប៊ូតុង ទាញយក MP4"
                                    } else {
                                        readyDownloadUrl = null
                                        status = "បកប្រែរួចរាល់ ប៉ុន្តែ Server មិនបានផ្ញើតំណ MP4"
                                    }
                                    progress = 1f
                                    completed = true
                                }

                                "failed" -> {
                                    throw IOException(json.optString("error", "ដំណើរការបរាជ័យ"))
                                }

                                else -> {
                                    status = "កំពុងបកប្រែវីដេអូ… ${(progress * 100).toInt()}%"
                                }
                            }
                        }

                        if (!completed) {
                            throw IOException("អស់ពេលរង់ចាំលទ្ធផលពី Server")
                        }
                    } catch (error: Exception) {
                        status = "មានបញ្ហា៖ ${error.message ?: "មិនស្គាល់មូលហេតុ"}"
                    } finally {
                        working = false
                    }
                }
            },
            enabled = selectedUri != null && !working,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (working) "កំពុងដំណើរការ…" else "✨ ចាប់ផ្ដើមបកប្រែវីដេអូ")
        }

        if (working) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Text("${(progress * 100).toInt()}%", color = Color.White)
        }

        Text(status, color = Color(0xFF63E6E2), fontSize = 14.sp)

        if (readyDownloadUrl != null && !working) {
            Button(
                onClick = {
                    try {
                        val downloadRequest = DownloadManager.Request(Uri.parse(readyDownloadUrl!!))
                            .setTitle("Kung Sao Khmer Dubbed MP4")
                            .setDescription("កំពុងទាញយកវីដេអូបកប្រែជាខ្មែរ")
                            .setMimeType("video/mp4")
                            .setNotificationVisibility(
                                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                            )
                            .setDestinationInExternalPublicDir(
                                Environment.DIRECTORY_DOWNLOADS,
                                "Kung-Sao-Khmer-Dubbed.mp4"
                            )
                        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                        manager.enqueue(downloadRequest)
                        status = "បានចាប់ផ្ដើមទាញយក MP4 • ពិនិត្យក្នុង Downloads"
                    } catch (error: Exception) {
                        status = "មិនអាចទាញយក MP4៖ ${error.message}"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("⬇ ទាញយកវីដេអូ MP4")
            }
        }

        if (translatedText.isNotBlank()) {
            Text("អត្ថបទបកប្រែជាភាសាខ្មែរ", color = Color.White, fontSize = 18.sp)
            Text(translatedText, color = Color.White, fontSize = 14.sp)
        }

        Text(
            "ចំណាំ៖ កម្មវិធីនេះអាចជ្រើសរើស/មើលវីដេអូ និងផ្ញើទៅ Backend។ MP4 ដែលទាញយកបានអាស្រ័យលើការដំណើរការ TTS និង FFmpeg នៅ Server។ ការមើល 9:16 បង្ហាញរូបភាពដើមទាំងមូលដោយមិនកាត់ចេញ។",
            color = Color.LightGray,
            fontSize = 12.sp
        )
    }
}
