package com.neuraltts.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Panel de instalación bajo demanda. No ejecuta inferencia: la pantalla identifica
 * expresamente que el motor requiere completar la integración del pipeline y pruebas.
 */
@Composable
fun ChatterboxModelsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { ChatterboxModelRepository(context) }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableIntStateOf(repository.downloadedArtifacts()) }
    var total by remember { mutableIntStateOf(repository.totalArtifacts()) }
    var status by remember { mutableStateOf(if (repository.isInstalled()) "Archivos descargados. La inferencia aún está en integración." else "Modelos no instalados. La descarga requiere conexión a Internet.") }
    var running by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("CHATTERBOX MULTILINGUAL · MOTOR LOCAL", style = MaterialTheme.typography.titleSmall)
            Text("Preparación de modelos para español. Los archivos se guardan en el almacenamiento privado de MyVoces Pro; no se incluyen dentro del APK.", style = MaterialTheme.typography.bodySmall)
            Text("Archivos: $done / $total · espacio descargado: ${String.format(Locale.US, "%.1f", repository.installedBytes() / 1048576.0)} MB", style = MaterialTheme.typography.bodySmall)
            if (running) LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
            Text(status, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !running && !repository.isInstalled(),
                    onClick = {
                        running = true
                        progress = 0f
                        job = scope.launch {
                            try {
                                repository.install { current, count, message, read, expected ->
                                    done = current
                                    total = count
                                    val fileProgress = if (expected > 0L) read.toFloat() / expected else 0f
                                    progress = ((current + fileProgress) / count).coerceIn(0f, 1f)
                                    status = message
                                }
                                done = repository.downloadedArtifacts()
                                progress = 1f
                                status = "Archivos descargados. El motor de inferencia todavía debe superar compilación y pruebas antes de generar voz."
                            } catch (e: Exception) {
                                status = "Descarga detenida: ${e.message ?: "error"}"
                                done = repository.downloadedArtifacts()
                            } finally {
                                running = false
                                job = null
                            }
                        }
                    }
                ) { Text(if (repository.isInstalled()) "Modelos instalados" else "Descargar modelos") }
                OutlinedButton(
                    enabled = running,
                    onClick = { job?.cancel(); status = "Cancelando descarga…" }
                ) { Text("Cancelar") }
            }
        }
    }
}
