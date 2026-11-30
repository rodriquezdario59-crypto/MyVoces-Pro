package com.neuraltts.studio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NeuralTtsScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralTtsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("neural_tts_prefs", Context.MODE_PRIVATE) }

    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var showApiDialog by remember { mutableStateOf(apiKey.isBlank()) }

    var text by remember { mutableStateOf("") }
    val maxChars = 8000

    var selectedVoice by remember { mutableStateOf(TtsCatalog.voices.first()) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    var selectedStyle by remember { mutableStateOf(TtsCatalog.styles.first()) }

    var isGenerating by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var generatedWavBytes by remember { mutableStateOf<ByteArray?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
        }
    }

    fun playWav(bytes: ByteArray) {
        try {
            mediaPlayer?.release()
            val cacheFile = File(context.cacheDir, "preview_tts.wav").apply {
                writeBytes(bytes)
            }
            mediaPlayer = MediaPlayer().apply {
                setDataSource(cacheFile.absolutePath)
                prepare()
                setOnCompletionListener { isPlaying = false }
                start()
            }
            isPlaying = true
        } catch (e: Exception) {
            Toast.makeText(context, "Playback error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun performDownload(bytes: ByteArray) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "NeuralTTS_${selectedVoice.id}_${selectedStyle.label.replace(" ", "_")}_$timestamp.wav"
            val savedPath = WavUtils.saveWavToDownloads(context, bytes, fileName)
            Toast.makeText(context, "Saved WAV: $savedPath", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            generatedWavBytes?.let { performDownload(it) }
        } else {
            Toast.makeText(context, "Storage permission required to save WAV", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Neural TTS Studio", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showApiDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "API Key Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 8,000-character Text Box
            OutlinedTextField(
                value = text,
                onValueChange = { incoming ->
                    text = if (incoming.length <= maxChars) incoming else incoming.take(maxChars)
                },
                label = { Text("Script to narrate (max 8,000 chars)") },
                placeholder = { Text("Paste or write your text here...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${text.length} / $maxChars characters")
                        if (text.isNotEmpty()) {
                            TextButton(
                                onClick = { text = "" },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(20.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            )

            // 20 Neural Voices Dropdown
            Text("Voice (20 Neural Voices)", style = MaterialTheme.typography.titleSmall)
            ExposedDropdownMenuBox(
                expanded = voiceMenuExpanded,
                onExpandedChange = { voiceMenuExpanded = !voiceMenuExpanded }
            ) {
                OutlinedTextField(
                    value = "${selectedVoice.displayName} (${selectedVoice.gender}) — ${selectedVoice.description}",
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    TtsCatalog.voices.forEach { voice ->
                        DropdownMenuItem(
                            text = {
                                Text("${voice.displayName} (${voice.gender}) — ${voice.description}")
                            },
                            onClick = {
                                selectedVoice = voice
                                voiceMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // 5 Narrator Styles
            Text("Narrator Style", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TtsCatalog.styles) { style ->
                    FilterChip(
                        selected = selectedStyle == style,
                        onClick = { selectedStyle = style },
                        label = { Text(style.label) }
                    )
                }
            }

            // Generate Button
            Button(
                onClick = {
                    if (apiKey.isBlank()) {
                        showApiDialog = true
                        return@Button
                    }
                    if (text.isBlank()) {
                        Toast.makeText(context, "Please enter text first.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    scope.launch {
                        isGenerating = true
                        generatedWavBytes = null
                        mediaPlayer?.stop()
                        isPlaying = false
                        try {
                            val wav = GeminiTtsClient.synthesizeFullText(
                                apiKey = apiKey,
                                text = text,
                                voiceId = selectedVoice.id,
                                styleInstruction = selectedStyle.promptInstruction
                            ) { current, total ->
                                statusText = "Generating audio ($current/$total)..."
                            }
                            generatedWavBytes = wav
                            statusText = "Ready (${wav.size / 1024} KB WAV)"
                            playWav(wav)
                        } catch (e: Exception) {
                            statusText = "Error: ${e.message}"
                        } finally {
                            isGenerating = false
                        }
                    }
                },
                enabled = !isGenerating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(statusText.ifBlank { "Generating..." })
                } else {
                    Icon(Icons.Default.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generate & Read Aloud")
                }
            }

            if (statusText.isNotBlank() && !isGenerating) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusText.startsWith("Error"))
                        MaterialTheme.colorScheme.error
                    else
                        MaterialTheme.colorScheme.primary
                )
            }

            // Playback & WAV Download Controls
            generatedWavBytes?.let { wavBytes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isPlaying) {
                                mediaPlayer?.pause()
                                isPlaying = false
                            } else {
                                if (mediaPlayer != null) {
                                    mediaPlayer?.start()
                                    isPlaying = true
                                } else {
                                    playWav(wavBytes)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "Pause" else "Play")
                    }

                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                performDownload(wavBytes)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Download .WAV")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showApiDialog) {
        var tempKey by remember { mutableStateOf(apiKey) }
        AlertDialog(
            onDismissRequest = { if (apiKey.isNotBlank()) showApiDialog = false },
            title = { Text("Gemini API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter your Google AI Studio API key to power the 20 neural voices.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tempKey,
                        onValueChange = { tempKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    apiKey = tempKey.trim()
                    prefs.edit().putString("gemini_api_key", apiKey).apply()
                    showApiDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                if (apiKey.isNotBlank()) {
                    TextButton(onClick = { showApiDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}