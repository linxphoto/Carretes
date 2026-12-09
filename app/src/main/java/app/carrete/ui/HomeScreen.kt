package app.carrete.ui

import app.carrete.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.carrete.AppViewModel
import app.carrete.data.label
import app.carrete.toast

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavController) {
    val roll by vm.activeRoll.collectAsState()
    val loaded by vm.loadedRolls.collectAsState()
    val counts by vm.shotCounts.collectAsState()
    val loc by vm.location.collectAsState()
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var confirmRewind by remember { mutableStateOf(false) }

    BodyScreen {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(22.dp))
            Wordmark()
            Spacer(Modifier.height(30.dp))

            LcdPanel(
                Modifier.fillMaxWidth(),
                onClick = {
                    when {
                        loaded.size > 1 -> vm.cycleActive()
                        roll != null -> nav.navigate("roll/${roll!!.id}")
                        else -> nav.navigate("slate")
                    }
                },
                onLongClick = { roll?.let { nav.navigate("roll/${it.id}") } },
            ) {
                val r = roll
                if (r == null) {
                    Text(tr("SIN CARRETE"), color = Pal.LcdInk, style = LcdStyle, fontSize = 20.sp)
                    Text("— —", color = Pal.LcdInk.copy(alpha = 0.5f), style = LcdStyle, fontSize = 84.sp)
                    Text(tr("pulsa CARGAR para empezar"), color = Pal.LcdInk.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                } else {
                    // Arriba, pequeños: carrete a la izquierda y contador a la derecha. Abajo a la derecha, grandes: cámara y película.
                    // En Spotmeter la letra es más ancha: visor algo más alto.
                    Column(Modifier.fillMaxWidth().padding(vertical = if (Pal.spot) 10.dp else 0.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(r.label, color = Pal.LcdInk, style = LcdStyle, fontSize = if (Pal.spot) 18.sp else 22.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Text("${counts[r.id] ?: 0}/${r.exposures}", color = Pal.LcdInk, style = LcdStyle, fontSize = if (Pal.spot) 18.sp else 22.sp, maxLines = 1)
                        }
                        Spacer(Modifier.height(if (Pal.spot) 26.dp else 10.dp))
                        Text(
                            r.camera.ifBlank { "—" }, color = Pal.LcdInk, style = LcdStyle, fontSize = if (Pal.spot) 20.sp else 26.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth(),
                        )
                        // Una sola línea: en Spotmeter la letra baja sola hasta que el nombre cabe entero.
                        FitText(r.stock, if (Pal.spot) 22f else 30f, if (Pal.spot) 13f else 20f)
                    }
                }
            }
            if (loaded.size > 1) {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    loaded.forEach {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (it.id == roll?.id) Pal.Lcd else Pal.TextMuted.copy(alpha = 0.4f)))
                    }
                }
            }

            val onMark = {
                val r = roll
                if (r == null) ctx.toast(tr("Carga un carrete primero")) else nav.navigate("mark/${r.id}")
            }
            val onQuickMark = {
                val r = roll
                if (r != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.refreshLocation()
                    vm.quickMark(r) { f -> ctx.toast(tr("Disparo %s anotado", f)) }
                }
            }
            // Mismo esquema en todos los estilos: fila de tres teclas, dial de disparo centrado
            // y, abajo, ajustes (izquierda) / fotómetro (derecha) al alcance del pulgar.
            val rams = Pal.rams
            fun lbl(t: String) = if (rams) t else t.uppercase()
            fun ic(v: androidx.compose.ui.graphics.vector.ImageVector) = if (rams) null else v
            val topH = if (rams) 60.dp else 72.dp
            val bottomH = if (rams) 52.dp else 62.dp
            Spacer(Modifier.height(28.dp))
            if (rams) {
                TransportBar(listOf(
                    TransportKey(tr("Cargar"), Icons.Filled.Eject, { nav.navigate("slate") }),
                    TransportKey(tr("Rebobinar"), Icons.Outlined.FastRewind, { confirmRewind = true }, enabled = roll != null, weight = 1.2f),
                    TransportKey(tr("Rollos"), Icons.Filled.ViewAgenda, { nav.navigate("rolls") }),
                ))
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HardKey(lbl(tr("Cargar")), ic(Icons.Outlined.Movie), { nav.navigate("slate") }, Modifier.weight(1f), height = topH)
                HardKey(lbl(tr("Rebobinar")), ic(Icons.Outlined.FastRewind), { confirmRewind = true }, Modifier.weight(1.2f), height = topH, enabled = roll != null)
                HardKey(lbl(tr("Rollos")), ic(Icons.Outlined.ViewAgenda), { nav.navigate("rolls") }, Modifier.weight(1f), height = topH)
            }
            Spacer(Modifier.weight(1f))
            MarkButton(size = 170.dp, enabled = roll != null, onClick = { onMark() }, onLongClick = { onQuickMark() })
            Spacer(Modifier.weight(1f))
            if (rams) Row(Modifier.fillMaxWidth()) {
                TransportBar(listOf(TransportKey(tr("Ajustes"), null, { nav.navigate("settings") })), Modifier.width(140.dp), height = bottomH)
                Spacer(Modifier.weight(1f))
                TransportBar(listOf(TransportKey(tr("Fotómetro"), null, { nav.navigate("meter") })), Modifier.width(140.dp), height = bottomH)
            } else Row(Modifier.fillMaxWidth()) {
                HardKey(lbl(tr("Ajustes")), ic(Icons.Outlined.Settings), { nav.navigate("settings") }, Modifier.width(140.dp), height = bottomH)
                Spacer(Modifier.weight(1f))
                HardKey(lbl(tr("Fotómetro")), ic(Icons.Outlined.Exposure), { nav.navigate("meter") }, Modifier.width(140.dp), height = bottomH)
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    val r = roll
    if (confirmRewind && r != null) {
        ConfirmDialog(
            title = tr("Rebobinar %s", r.label),
            text = tr("El carrete pasa a «expuesto · esperando laboratorio». Podrás seguir editando sus marcas."),
            confirm = tr("REBOBINAR"),
            onDismiss = { confirmRewind = false },
            onConfirm = { vm.rewind(r) },
        )
    }
}


/** Texto de una línea, alineado a la derecha, que reduce su tamaño hasta caber (entre [max] y [min] sp). */
@Composable
private fun FitText(text: String, max: Float, min: Float) {
    var size by remember(text, max) { mutableStateOf(max) }
    Text(
        text, color = Pal.LcdInk, style = LcdStyle, fontSize = size.sp,
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth(),
        onTextLayout = { if (it.hasVisualOverflow && size > min) size = maxOf(min, size - 1f) },
    )
}
