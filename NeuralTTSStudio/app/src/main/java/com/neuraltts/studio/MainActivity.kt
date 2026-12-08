package com.neuraltts.studio

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.media.MediaPlayer
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { NeuralTtsScreen() }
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

    var geminiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var showApiDialog by remember { mutableStateOf(geminiKey.isBlank()) }
    var installedEngines by remember { mutableStateOf<List<InstalledTtsBridge.Engine>>(emptyList()) }
    var externalVoices by remember { mutableStateOf<List<InstalledTtsBridge.VoiceOption>>(emptyList()) }
    var selectedExternalVoice by remember { mutableStateOf<String?>(null) }
    var installedEngineError by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try { installedEngines = InstalledTtsBridge.discover(context) }
        catch (e: Exception) { installedEngineError = e.message ?: "No se pudieron consultar los motores Android." }
        prefs.edit().remove("azure_speech_key").remove("azure_region").apply()
    }

    var text by remember { mutableStateOf(prefs.getString("draft_text", "") ?: "") }
    val maxChars = 8000
    var selectedProvider by remember { mutableStateOf(TtsProvider.GEMINI) }
    LaunchedEffect(installedEngines) {
        val priority = listOf(TtsProvider.VOX_SHERPA, TtsProvider.NEKOSPEAK, TtsProvider.POCKET_TTS)
        val firstAvailable = priority.firstOrNull { provider ->
            val aliases = when (provider) {
                TtsProvider.VOX_SHERPA -> listOf("voxsherpa", "sherpa")
                TtsProvider.NEKOSPEAK -> listOf("nekospeak", "neko")
                TtsProvider.POCKET_TTS -> listOf("pockettts", "pocket")
                TtsProvider.ZUEIRA -> emptyList()
                TtsProvider.GEMINI -> emptyList()
            }
            installedEngines.any { engine ->
                val label = engine.label.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
                val pkg = engine.packageName.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
                aliases.any { label.contains(it) || pkg.contains(it) }
            }
        }
        if (firstAvailable != null) selectedProvider = firstAvailable
    }
    fun findInstalledEngine(provider: TtsProvider): InstalledTtsBridge.Engine? {
        val key = provider.installedEngineLabel?.lowercase(Locale.ROOT) ?: return null
        val aliases = when (provider) {
            TtsProvider.VOX_SHERPA -> listOf("voxsherpa", "sherpa")
            TtsProvider.NEKOSPEAK -> listOf("nekospeak", "neko")
            TtsProvider.POCKET_TTS -> listOf("pockettts", "pocket")
            TtsProvider.ZUEIRA -> listOf("zueira", "vozdezueira")
            TtsProvider.GEMINI -> emptyList()
        }
        return installedEngines.firstOrNull { engine ->
            val label = engine.label.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            val pkg = engine.packageName.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            aliases.any { label.contains(it) || pkg.contains(it) }
        }
    }

    var providerMenuExpanded by remember { mutableStateOf(false) }
    var selectedVoice by remember { mutableStateOf(TtsCatalog.voices.first()) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    var selectedExpression by remember { mutableStateOf(TtsCatalog.expressions.first()) }

    var isGenerating by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var generatedAudioType by remember { mutableStateOf(prefs.getString("generated_audio_type", "wav") ?: "wav") }
    var generatedAudioFile by remember {
        mutableStateOf(
            File(context.filesDir, "last_generated_audio.$generatedAudioType")
                .takeIf { it.exists() && it.length() > 44 }
                ?: File(context.filesDir, "last_generated_audio.wav")
                    .takeIf { it.exists() && it.length() > 44 }
        )
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(if (generatedAudioType == "mp3") "audio/mpeg" else "audio/wav")
    ) { destinationUri ->
        if (destinationUri != null) {
            try {
                val source = generatedAudioFile ?: throw IllegalStateException("No hay audio generado.")
                require(source.exists() && source.length() > 44) { "El audio no es válido." }
                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    source.inputStream().use { input -> input.copyTo(output) }
                } ?: throw IllegalStateException("No se pudo guardar en la ubicación elegida.")
                Toast.makeText(context, "Audio guardado en la ubicación elegida.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Error al guardar: " + e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
    var lastProviderName by remember { mutableStateOf(prefs.getString("last_audio_provider", "GEMINI") ?: "GEMINI") }
    var lastVoiceName by remember { mutableStateOf(prefs.getString("last_audio_voice", "Voice") ?: "Voice") }
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    // Zueira es una aplicación independiente: el usuario genera y comparte/guarda allí el MP3,
    // y luego lo importa aquí mediante el selector seguro de documentos de Android.
    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        if (sourceUri != null) {
            try {
                val tempFile = File(context.filesDir, "last_generated_audio.import")
                val outputFile = File(context.filesDir, "last_generated_audio.mp3")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("No se pudo leer el archivo seleccionado.")
                require(tempFile.exists() && tempFile.length() > 44) { "El archivo de audio está vacío o no es válido." }
                mediaPlayer?.release()
                mediaPlayer = null
                isPlaying = false
                if (outputFile.exists()) outputFile.delete()
                if (!tempFile.renameTo(outputFile)) {
                    tempFile.copyTo(outputFile, overwrite = true)
                    tempFile.delete()
                }
                generatedAudioType = "mp3"
                generatedAudioFile = outputFile
                lastProviderName = "ZUEIRA"
                lastVoiceName = "Importada"
                prefs.edit()
                    .putString("generated_audio_type", "mp3")
                    .putString("last_audio_provider", lastProviderName)
                    .putString("last_audio_voice", lastVoiceName)
                    .apply()
                statusText = "MP3 de Voz de Zueira importado correctamente. Ya puedes reproducirlo o descargarlo."
            } catch (e: Exception) {
                statusText = "Error al importar el audio: ${e.message ?: e.javaClass.simpleName}"
                Toast.makeText(context, statusText, Toast.LENGTH_LONG).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { mediaPlayer?.release() }
    }

    fun playAudio(audioFile: File) {
        try {
            mediaPlayer?.release()
            isPlaying = false
            mediaPlayer = MediaPlayer().apply {
                setDataSource(audioFile.absolutePath)
                setOnPreparedListener { player ->
                    player.start()
                    isPlaying = true
                }
                setOnCompletionListener { isPlaying = false }
                setOnErrorListener { _, what, extra ->
                    isPlaying = false
                    statusText = "Error de reproducción ($what/$extra)"
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            isPlaying = false
            Toast.makeText(context, "Error de reproducción: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun performDownload(audioFile: File, format: String) {
        try {
            require(audioFile.exists() && audioFile.length() > 44) { "No hay un audio válido para descargar." }
            val bytes = audioFile.readBytes()
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "MyVoces_${lastProviderName}_${lastVoiceName}_$timestamp.$format"
            val mime = if (format == "mp3") "audio/mpeg" else "audio/wav"
            val savedPath = AudioFileUtils.saveToDownloads(context, bytes, fileName, mime)
            Toast.makeText(context, "Audio descargado en $savedPath", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error al descargar: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MyVoces Pro · Neural Reader", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showApiDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "API settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = if (it.length <= maxChars) it else it.take(maxChars)
                    prefs.edit().putString("draft_text", text).apply()
                },
                label = { Text("Texto para narrar (máximo 8.000 caracteres)") },
                placeholder = { Text("Pega o escribe aquí tu texto...") },
                modifier = Modifier.fillMaxWidth().height(220.dp),
                supportingText = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${text.length} / $maxChars caracteres")
                        if (text.isNotEmpty()) TextButton(onClick = { text = "" }) { Text("Borrar") }
                    }
                }
            )

            Text("Motor de voz", style = MaterialTheme.typography.titleSmall)
            ExposedDropdownMenuBox(
                expanded = providerMenuExpanded,
                onExpandedChange = { providerMenuExpanded = !providerMenuExpanded }
            ) {
                OutlinedTextField(
                    value = selectedProvider.title,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = providerMenuExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                    TtsProvider.values().forEach { provider ->
                        DropdownMenuItem(
                            text = { Column { Text(provider.title); Text(provider.description, style = MaterialTheme.typography.bodySmall) } },
                            onClick = { selectedProvider = provider; providerMenuExpanded = false }
                        )
                    }
                }
            }

            if (installedEngineError.isNotBlank()) Text(installedEngineError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text("Motores Android detectados: " + installedEngines.size, style = MaterialTheme.typography.bodySmall)
            ChatterboxModelsCard()

            Text(
                when (selectedProvider) {
                    TtsProvider.GEMINI -> "20 voces Gemini disponibles · estilos expresivos"
                    else -> findInstalledEngine(selectedProvider)?.let { "Conectado a " + it.label + " · voces españolas del motor" }
                        ?: "Motor no detectado. Comprueba que esté instalado y habilitado en Ajustes de Android."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )

                Text("Voz", style = MaterialTheme.typography.titleSmall)
                ExposedDropdownMenuBox(
                    expanded = voiceMenuExpanded,
                    onExpandedChange = { voiceMenuExpanded = !voiceMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = if (selectedProvider == TtsProvider.GEMINI)
                            "${selectedVoice.displayName} (${selectedVoice.gender}) — ${selectedVoice.description}"
                        else selectedExternalVoice ?: "Voz predeterminada del motor",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceMenuExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = voiceMenuExpanded, onDismissRequest = { voiceMenuExpanded = false }) {
                        if (selectedProvider == TtsProvider.GEMINI) {
                            TtsCatalog.voices.forEach { voice ->
                                DropdownMenuItem(text = { Text("${voice.displayName} (${voice.gender}) — ${voice.description}") }, onClick = { selectedVoice = voice; voiceMenuExpanded = false })
                            }
                        } else {
                            externalVoices.forEach { voice -> DropdownMenuItem(text = { Text(voice.label + " · " + voice.locale) }, onClick = { selectedExternalVoice = voice.name; voiceMenuExpanded = false }) }
                            if (externalVoices.isEmpty()) DropdownMenuItem(text = { Text("Usar voz predeterminada del motor") }, onClick = { selectedExternalVoice = null; voiceMenuExpanded = false })
                        }
                    }
                }

            LaunchedEffect(selectedProvider, installedEngines) {
                externalVoices = emptyList()
                selectedExternalVoice = null
                if (selectedProvider != TtsProvider.GEMINI) {
                    val engine = findInstalledEngine(selectedProvider)
                    if (engine != null) try { externalVoices = InstalledTtsBridge.voices(context, engine.packageName) } catch (_: Exception) { externalVoices = emptyList() }
                }
            }
            Text("Expresión de voz", style = MaterialTheme.typography.titleSmall)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(TtsCatalog.expressions) { expression ->
                    if (selectedExpression == expression) {
                        Button(
                            onClick = { selectedExpression = expression },
                            modifier = Modifier.height(48.dp)
                        ) { Text(expression.label, fontWeight = FontWeight.Bold) }
                    } else {
                        OutlinedButton(
                            onClick = { selectedExpression = expression },
                            modifier = Modifier.height(48.dp)
                        ) { Text(expression.label) }
                    }
                }
            }
            Text(
                if (selectedProvider == TtsProvider.GEMINI)
                    "La expresión se aplica mediante instrucciones de voz Gemini."
                else
                    "En motores instalados se ajustan tono y velocidad; el efecto depende de cada motor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )

            Button(
                onClick = {
                    if (selectedProvider == TtsProvider.GEMINI && geminiKey.isBlank()) { showApiDialog = true; return@Button }
                    if (selectedProvider == TtsProvider.ZUEIRA) {
                        if (text.isBlank()) {
                            Toast.makeText(context, "Escribe o pega un texto primero.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Texto para narrar", text))
                        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.brunopiovan.avozdazueira")
                        if (launchIntent != null) {
                            context.startActivity(launchIntent)
                            statusText = "Voz de Zueira abierta. El texto quedó copiado; genera el audio en esa aplicación."
                        } else Toast.makeText(context, "No se encontró Voz de Zueira instalada.", Toast.LENGTH_LONG).show()
                        return@Button
                    }
                    if (selectedProvider != TtsProvider.GEMINI && findInstalledEngine(selectedProvider) == null) {
                        Toast.makeText(context, "No se detectó " + selectedProvider.title + " como servicio TTS de Android.", Toast.LENGTH_LONG).show()
                        return@Button
                    }
                    if (text.isBlank()) {
                        Toast.makeText(context, "Escribe o pega un texto primero.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    scope.launch {
                        isGenerating = true
                        mediaPlayer?.release()
                        mediaPlayer = null
                        isPlaying = false
                        try {
                            val providerAtStart = selectedProvider
                            val voiceAtStart = if (providerAtStart == TtsProvider.GEMINI) selectedVoice.id else selectedExternalVoice ?: "default"
                            val expressionAtStart = selectedExpression
                            val textAtStart = text
                            val audio: ByteArray
                            when (providerAtStart) {
                                TtsProvider.GEMINI -> {
                                    generatedAudioType = "wav"
                                    audio = GeminiTtsClient.synthesizeFullText(
                                        apiKey = geminiKey, text = textAtStart, voiceId = voiceAtStart,
                                        styleInstruction = expressionAtStart.promptInstruction
                                    ) { current, total -> statusText = "Gemini: generando fragmento $current/$total..." }
                                }
                                else -> {
                                    generatedAudioType = "wav"
                                    val engine = findInstalledEngine(providerAtStart) ?: throw IllegalStateException(providerAtStart.title + " no está disponible.")
                                    audio = InstalledTtsBridge.synthesize(
                                        context, engine.packageName,
                                        if (voiceAtStart == "default") null else voiceAtStart,
                                        textAtStart, File(context.cacheDir, "tts_output.wav"),
                                        pitch = expressionAtStart.pitch,
                                        speechRate = expressionAtStart.speechRate
                                    ) { current, total ->
                                        statusText = providerAtStart.title + ": generando fragmento " + current + "/" + total + "..."
                                    }
                                }
                            }
                            val outputFile = File(context.filesDir, "last_generated_audio.wav")
                            val tempFile = File(context.filesDir, "last_generated_audio.tmp")
                            tempFile.writeBytes(audio)
                            if (outputFile.exists()) outputFile.delete()
                            if (!tempFile.renameTo(outputFile)) {
                                tempFile.copyTo(outputFile, overwrite = true)
                                tempFile.delete()
                            }
                            require(outputFile.exists() && outputFile.length() > 44) { "No se pudo guardar el audio generado." }
                            generatedAudioType = "wav"
                            lastProviderName = providerAtStart.name
                            lastVoiceName = voiceAtStart
                            prefs.edit()
                                .putString("generated_audio_type", "wav")
                                .putString("last_audio_provider", lastProviderName)
                                .putString("last_audio_voice", lastVoiceName)
                                .apply()
                            generatedAudioFile = outputFile
                            statusText = "Audio listo y guardado · ${outputFile.length() / 1024} KB. Pulsa Reproducir o Descargar cuando quieras."
                            // No iniciar la reproducción automáticamente: mantener la pantalla estable
                            // para que el usuario pueda revisar y descargar el audio.
                        } catch (e: Exception) {
                            statusText = "Error: ${e.message ?: e.javaClass.simpleName}"
                        } finally {
                            isGenerating = false
                        }
                    }
                },
                enabled = !isGenerating,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text(statusText.ifBlank { "Generando..." })
                } else {
                    Icon(Icons.Default.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generar y escuchar")
                }
            }

            if (statusText.isNotBlank() && !isGenerating) {
                Text(statusText, style = MaterialTheme.typography.bodySmall,
                    color = if (statusText.startsWith("Error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }

            val audioReady = generatedAudioFile?.let { it.exists() && it.length() > 44 } == true
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("RESULTADO DEL AUDIO", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (audioReady) "Audio disponible (${generatedAudioType.uppercase(Locale.ROOT)}). Ya puedes escucharlo o descargarlo."
                        else "Genera un audio o importa un MP3 creado en Voz de Zueira.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { importAudioLauncher.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Importar audio de Voz de Zueira (MP3)")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            enabled = audioReady,
                            onClick = {
                                val audioFile = generatedAudioFile ?: return@OutlinedButton
                                if (isPlaying) { mediaPlayer?.pause(); isPlaying = false }
                                else playAudio(audioFile)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp)); Text(if (isPlaying) "Pausar" else "Reproducir")
                        }
                        Button(
                            enabled = audioReady,
                            onClick = { generatedAudioFile?.let { performDownload(it, generatedAudioType) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp)); Text("Descargas")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            enabled = audioReady,
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                saveAsLauncher.launch("MyVoces_" + lastProviderName + "_" + stamp + "." + generatedAudioType)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp)); Text("Elegir ubicación")
                        }
                        OutlinedButton(
                            enabled = audioReady,
                            onClick = {
                                generatedAudioFile?.let { source ->
                                    try {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                        val name = "MyVoces_" + lastProviderName + "_" + stamp + "." + generatedAudioType
                                        val mime = if (generatedAudioType == "mp3") "audio/mpeg" else "audio/wav"
                                        val path = AudioFileUtils.saveToMusic(context, source.readBytes(), name, mime)
                                        Toast.makeText(context, "Audio guardado en " + path, Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Error al guardar en Música: " + e.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null)
                            Spacer(Modifier.width(6.dp)); Text("Música")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showApiDialog) {
        var tempGemini by remember { mutableStateOf(geminiKey) }
        AlertDialog(
            onDismissRequest = { showApiDialog = false },
            title = { Text("Conexiones de motores") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gemini TTS · Google AI Studio", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(tempGemini, { tempGemini = it }, label = { Text("Gemini API key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Divider()
                    Text("Los motores instalados se conectan mediante el servicio TTS de Android. Sus claves y modelos permanecen en sus propias aplicaciones.", style = MaterialTheme.typography.bodySmall)
                    Text("La clave Gemini se guarda en las preferencias privadas de esta aplicación. No la compartas ni las publiques en GitHub.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    geminiKey = tempGemini.trim()
                    prefs.edit().putString("gemini_api_key", geminiKey).remove("azure_speech_key").remove("azure_region").apply()
                    showApiDialog = false
                }) { Text("Guardar conexiones") }
            },
            dismissButton = { TextButton(onClick = { showApiDialog = false }) { Text("Cerrar") } }
        )
    }
}
