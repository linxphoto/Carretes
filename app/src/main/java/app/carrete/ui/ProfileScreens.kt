package app.carrete.ui

import app.carrete.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.carrete.data.CameraProfile
import app.carrete.data.LensProfile
import app.carrete.data.Prefs
import app.carrete.util.Exposure
import app.carrete.util.Steps

/** Lista de cámaras y objetivos con su perfil; al tocar uno se edita. */
@Composable
fun GearProfiles(p: Prefs, cameras: List<String>, lenses: List<String>) {
    var version by remember { mutableStateOf(0) }
    var editCam by remember { mutableStateOf<String?>(null) }
    var editLens by remember { mutableStateOf<String?>(null) }

    if (cameras.isEmpty() && lenses.isEmpty()) {
        Text(tr("Añade cámaras y objetivos arriba para crear sus perfiles."), color = Pal.TextMuted, fontSize = 13.sp)
        return
    }
    Text(
        tr("Al disparar, las ruedas solo ofrecen las velocidades de la cámara y los diafragmas del objetivo elegido. Sin perfil se muestran todos los valores en tercios."),
        color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
    )
    cameras.forEach { c ->
        val cp = remember(c, version) { p.cameraProfile(c) }
        InfoRow(c, cp?.let { cameraSummary(it) } ?: tr("sin perfil")) { editCam = c }
    }
    lenses.forEach { l ->
        val lp = remember(l, version) { p.lensProfile(l) }
        InfoRow(l, lp?.let { lensSummary(it) } ?: tr("sin perfil")) { editLens = l }
    }

    editCam?.let { name ->
        CameraProfileDialog(
            initial = p.cameraProfile(name) ?: CameraProfile(name),
            lenses = lenses,
            onDismiss = { editCam = null },
            onSave = { p.saveCameraProfile(it); version++; editCam = null },
            onDelete = { p.deleteCameraProfile(name); version++; editCam = null },
        )
    }
    editLens?.let { name ->
        LensProfileDialog(
            initial = p.lensProfile(name) ?: guessLens(name),
            onDismiss = { editLens = null },
            onSave = { p.saveLensProfile(it); version++; editLens = null },
            onDelete = { p.deleteLensProfile(name); version++; editLens = null },
        )
    }
}

private fun cameraSummary(c: CameraProfile): String {
    val extra = if (c.extras.isEmpty()) "" else " + " + c.extras.joinToString(", ") { Exposure.formatShutter(it) }
    val l = if (c.lenses.isEmpty()) "" else tr(" · %s obj.", c.lenses.size)
    return "${c.steps.label.lowercase()} · ${Exposure.formatShutter(c.slowest)}–${Exposure.formatShutter(c.fastest)}$extra$l"
}

private fun lensSummary(l: LensProfile) =
    "${Exposure.formatAperture(l.maxAperture)}–${Exposure.formatAperture(l.minAperture)} · ${l.steps.label.lowercase()}"

/** Intenta leer la apertura máxima del nombre («85mm 1.4», «50mm f/1.8»). */
private fun guessLens(name: String): LensProfile {
    val m = Regex("""(?:f/?\s*|\s)(\d(?:[.,]\d)?)\b""").findAll(name.lowercase()).lastOrNull()
    val max = m?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.7..8.0 } ?: 2.0
    return LensProfile(name, maxAperture = max, minAperture = 16.0)
}

@Composable
private fun CameraProfileDialog(
    initial: CameraProfile,
    lenses: List<String>,
    onDismiss: () -> Unit,
    onSave: (CameraProfile) -> Unit,
    onDelete: () -> Unit,
) {
    var steps by remember { mutableStateOf(initial.steps) }
    var slowest by remember { mutableStateOf(initial.slowest) }
    var fastest by remember { mutableStateOf(initial.fastest) }
    var extras by remember { mutableStateOf(initial.extras.joinToString(", ") { Exposure.shutterExif(it) }) }
    var sel by remember { mutableStateOf(initial.lenses.toSet()) }
    val scale = Exposure.shutterScale(steps)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initial.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Pasos del dial de velocidades"), color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                ChipRow(Steps.entries.map { it.label }, steps.label) { l -> steps = Steps.entries.first { it.label == l } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Thumbwheel(tr("Más lenta"), scale, Exposure.nearestIndex(scale, slowest), { slowest = scale[it] }, { Exposure.formatShutter(it) }, Modifier.weight(1f))
                    Thumbwheel(tr("Más rápida"), scale, Exposure.nearestIndex(scale, fastest), { fastest = scale[it] }, { Exposure.formatShutter(it) }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                CarreteField(tr("Velocidades sueltas (p. ej. 1/400)"), extras, { extras = it })
                if (lenses.isNotEmpty()) {
                    Text(tr("Objetivos que usas con ella"), color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                    MultiChipRow(lenses, sel) { o -> sel = if (o in sel) sel - o else sel + o }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ex = extras.split(',', ';', ' ').mapNotNull { Exposure.parseShutter(it) }
                val (a, b) = if (slowest >= fastest) slowest to fastest else fastest to slowest
                onSave(CameraProfile(initial.name, steps, a, b, ex, lenses.filter { it in sel }))
            }) { Text(tr("GUARDAR")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(tr("QUITAR PERFIL")) }
                TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) }
            }
        },
    )
}

@Composable
private fun LensProfileDialog(
    initial: LensProfile,
    onDismiss: () -> Unit,
    onSave: (LensProfile) -> Unit,
    onDelete: () -> Unit,
) {
    var steps by remember { mutableStateOf(initial.steps) }
    var maxA by remember { mutableStateOf(initial.maxAperture) }
    var minA by remember { mutableStateOf(initial.minAperture) }
    // la apertura máxima se elige siempre en tercios (f/1.8, f/3.5…); la escala del anillo afecta al resto
    val all = Exposure.APERTURES
    val scale = Exposure.apertureScale(steps)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initial.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Pasos del anillo de diafragmas"), color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                ChipRow(Steps.entries.map { it.label }, steps.label) { l -> steps = Steps.entries.first { it.label == l } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Thumbwheel(tr("Máxima"), all, Exposure.nearestIndex(all, maxA), { maxA = all[it] }, { Exposure.formatAperture(it) }, Modifier.weight(1f))
                    Thumbwheel(tr("Mínima"), scale, Exposure.nearestIndex(scale, minA), { minA = scale[it] }, { Exposure.formatAperture(it) }, Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val (a, b) = if (maxA <= minA) maxA to minA else minA to maxA
                onSave(LensProfile(initial.name, a, b, steps))
            }) { Text(tr("GUARDAR")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(tr("QUITAR PERFIL")) }
                TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) }
            }
        },
    )
}
