package org.sysarp.project.ui.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.sysarp.project.service.capture.CaptureState
import org.sysarp.project.service.capture.CapturedNotification
import org.sysarp.project.service.capture.SessionVault
import org.sysarp.project.service.capture.YapeCaptureService
import org.sysarp.project.utils.getCurrentTimeMillis

private val setupSteps = listOf(
    "Abre la app Atajos y ve a Automatización → Nueva automatización.",
    "Elige «Notificación», selecciona la app Yape y marca «Ejecutar inmediatamente».",
    "Agrega la acción «Capturar notificación de Yape» de YapeHub.",
    "En Título y Cuerpo elige las variables Título y Cuerpo de «Notificación».",
    "Guarda. Desde ahora cada yapeo recibido llega a tus vendedores.",
)

@Composable
fun YapeCaptureStatus(service: YapeCaptureService, modifier: Modifier = Modifier) {
    val captures by service.captures.collectAsState()
    val lastSent = captures.firstOrNull { it.state == CaptureState.SENT }
    val needsAttention = captures.any { it.state == CaptureState.FAILED || it.state == CaptureState.PENDING }
    if (lastSent == null || needsAttention) {
        YapeCaptureSetupCard(service, modifier)
        return
    }
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("●", color = Color(0xFF1B873F), style = MaterialTheme.typography.bodyMedium)
        Text(
            "Captura de Yape activa · último yapeo ${minutesAgo(lastSent.receivedAt)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun YapeCaptureSetupCard(service: YapeCaptureService, modifier: Modifier = Modifier) {
    val captures by service.captures.collectAsState()
    val scope = rememberCoroutineScope()
    var retryMessage by remember { mutableStateOf<String?>(null) }
    val hasAdminSession = remember(captures) { SessionVault.load()?.adminId != null }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Captura de Yape en iPhone", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = statusLine(captures, hasAdminSession),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (captures.isEmpty()) {
                setupSteps.forEachIndexed { index, step ->
                    Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Requiere iOS 27 o posterior y que las notificaciones de Yape estén activadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider()
                captures.take(10).forEach { CaptureRow(it) }
                val hasRetryable = captures.any { it.state == CaptureState.FAILED || it.state == CaptureState.PENDING }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasRetryable) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                val sent = service.retryPending(force = true)
                                retryMessage = if (sent == 0) "No hay pagos pendientes que se puedan enviar" else "$sent pago(s) enviados"
                            }
                        }) { Text("Reintentar pendientes") }
                    }
                    OutlinedButton(onClick = { service.clearHistory() }) { Text("Limpiar") }
                }
                retryMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun CaptureRow(capture: CapturedNotification) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(capture.title.ifBlank { capture.app }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(label(capture.state), style = MaterialTheme.typography.labelMedium, color = color(capture.state))
        }
        Text(capture.body, style = MaterialTheme.typography.bodySmall, maxLines = 3)
        Text(
            listOfNotNull(minutesAgo(capture.receivedAt), capture.detail).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun statusLine(captures: List<CapturedNotification>, hasAdminSession: Boolean): String = when {
    !hasAdminSession -> "Inicia sesión como administrador para que los pagos capturados se envíen."
    captures.isEmpty() -> "Aún no llega ninguna notificación. Configura la automatización:"
    else -> "Activa: última notificación ${minutesAgo(captures.first().receivedAt)}."
}

private fun minutesAgo(timestamp: Long): String {
    val minutes = (getCurrentTimeMillis() - timestamp) / 60_000
    return when {
        minutes < 1 -> "hace instantes"
        minutes < 60 -> "hace $minutes min"
        minutes < 24 * 60 -> "hace ${minutes / 60} h"
        else -> "hace ${minutes / (24 * 60)} d"
    }
}

private fun label(state: CaptureState) = when (state) {
    CaptureState.SENT -> "Enviado"
    CaptureState.PENDING -> "Pendiente"
    CaptureState.FAILED -> "Error"
    CaptureState.IGNORED -> "Ignorado"
}

private fun color(state: CaptureState) = when (state) {
    CaptureState.SENT -> Color(0xFF1B873F)
    CaptureState.PENDING -> Color(0xFF8A6D00)
    CaptureState.FAILED -> Color(0xFFC62828)
    CaptureState.IGNORED -> Color(0xFF6B6B6B)
}
