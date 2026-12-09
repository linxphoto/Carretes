package app.carrete.ui

import app.carrete.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import app.carrete.AppViewModel
import app.carrete.data.label
import app.carrete.data.FilmKind
import app.carrete.data.FilmStock
import app.carrete.data.FilmStocks
import app.carrete.data.MarkType
import app.carrete.data.Roll
import app.carrete.data.RollStatus
import app.carrete.data.filmKind
import app.carrete.toast
import app.carrete.util.Exporter
import app.carrete.util.Naming
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- Cargar carrete (slate) ----------------

@Composable
fun SlateScreen(vm: AppViewModel, nav: NavController) {
    var number by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(FilmKind.COLOR) }
    var iso by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("35mm") }
    var exposures by remember { mutableStateOf("36") }
    var camera by remember { mutableStateOf(vm.prefs.cameras.firstOrNull() ?: "") }
    var lens by remember { mutableStateOf(vm.prefs.lenses.firstOrNull() ?: "") }
    var notes by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { number = vm.nextRollNumber().toString() }

    val valid = stock.isNotBlank() && number.toIntOrNull() != null && iso.toIntOrNull() != null
    SheetScreen(
        title = "SLATE",
        onBack = { nav.popBackStack() },
        bottomBar = {
            BlackKey(
                tr("Cargar carrete"), accent = Pal.Gold, enabled = valid, labelSize = 16,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                onClick = {
                    val roll = Roll(
                        number = number.toInt(), stock = stock.trim(), iso = iso.toInt(), kind = kind.name,
                        format = format, exposures = exposures.toIntOrNull() ?: 36,
                        camera = camera.trim(), lens = lens.trim(), notes = notes.trim(),
                    )
                    vm.refreshLocation()
                    vm.loadRoll(roll) { nav.popBackStack() }
                },
            )
        },
    ) {
        Text(tr("NUEVO CARRETE"), color = Pal.Text, style = DisplayStyle, fontSize = 32.sp)
        Spacer(Modifier.height(18.dp))

        FilmTile(kind, onClick = { picking = true }) {
            Column(Modifier.weight(1f).padding(16.dp)) {
                Text(tr("PELÍCULA"), color = Pal.TextMuted, style = LabelStyle.copy(fontSize = 11.sp))
                Text(stock.ifBlank { tr("Elegir película…") }, color = if (stock.isBlank()) Pal.TextMuted else Pal.Text, style = DisplayStyle, fontSize = 22.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        ChipRow(FilmKind.entries.map { it.label }, kind.label) { l -> kind = FilmKind.entries.first { it.label == l } }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CarreteField(tr("Nº carrete %s", java.time.LocalDate.now().year), number, { number = it.filter(Char::isDigit) }, Modifier.weight(1f), KeyboardType.Number)
            CarreteField("ISO / EI", iso, { iso = it.filter(Char::isDigit) }, Modifier.weight(1f), KeyboardType.Number)
            CarreteField(tr("Exp."), exposures, { exposures = it.filter(Char::isDigit) }, Modifier.weight(0.8f), KeyboardType.Number)
        }
        ChipRow(listOf("35mm", "120", "Half-frame", "4x5", "Pola"), format) {
            format = it
            // 120: 10 disparos (6x7) por defecto; para otros tamaños se ajusta a mano
            exposures = when (it) { "120" -> "10"; "Half-frame" -> "72"; "4x5" -> "1"; "Pola" -> "8"; else -> "36" }
        }
        CarreteField(tr("Cámara"), camera, { camera = it })
        ChipRow(vm.prefs.cameras, camera) { camera = it }
        CarreteField(tr("Objetivo"), lens, { lens = it })
        ChipRow(vm.prefs.lenses, lens) { lens = it }
        CarreteField(tr("Notas (push/pull, caducidad…)"), notes, { notes = it }, lines = 2)
        Spacer(Modifier.height(20.dp))
    }

    if (picking) {
        StockPicker(
            onDismiss = { picking = false },
            onPick = { s ->
                stock = s.name; iso = s.iso.toString(); kind = s.kind; picking = false
                s.format?.let { f -> format = f; if (f == "Pola") exposures = "8" }
            },
            onCustom = { name -> stock = name; picking = false },
        )
    }
}

@Composable
private fun StockPicker(onDismiss: () -> Unit, onPick: (FilmStock) -> Unit, onCustom: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = remember(q) { FilmStocks.all.filter { q.isBlank() || it.name.contains(q, ignoreCase = true) } }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Pal.Slate)
                .padding(16.dp)
        ) {
            CarreteField(tr("Buscar o escribir"), q, { q = it })
            if (q.isNotBlank()) {
                BlackKey(tr("Usar «%s»", q.trim()), { onCustom(q.trim()) }, Modifier.fillMaxWidth(), accent = Pal.Gold)
                Spacer(Modifier.height(10.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list) { s ->
                    FilmTile(s.kind, onClick = { onPick(s) }) {
                        Text(s.name, color = Pal.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp))
                        Text("ISO ${s.iso}", color = Pal.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 14.dp))
                    }
                }
            }
        }
    }
}

// ---------------- Exportación ----------------

/** Campos para el patrón de nombres: base + número con N cifras. */
@Composable
fun NamingFields(naming: Naming, exposures: Int, ext: String, onChange: (Naming) -> Unit) {
    var firstText by remember { mutableStateOf(naming.first.toString()) }
    CarreteField(tr("Nombre base"), naming.base, { v -> onChange(naming.copy(base = v.replace(Regex("[\\\\/:*?\"<>|]"), ""))) })
    Text(tr("CIFRAS"), color = Pal.TextMuted, style = LabelStyle.copy(fontSize = 11.sp), modifier = Modifier.padding(bottom = 6.dp))
    ChipRow(listOf("1", "2", "3", "4"), naming.digits.toString()) { onChange(naming.copy(digits = it.toInt())) }
    CarreteField(tr("Número del fotograma 1"), firstText, { v ->
        firstText = v.filter(Char::isDigit).take(5)
        onChange(naming.copy(first = firstText.toIntOrNull() ?: 0))
    }, keyboard = KeyboardType.Number)
    Text(
        "${naming.name(1)}.$ext · ${naming.name(2)}.$ext … ${naming.name(exposures)}.$ext",
        color = Pal.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp,
    )
}

@Composable
private fun ExportDialog(
    initial: Naming,
    exposures: Int,
    onDismiss: () -> Unit,
    onShare: (Naming) -> Unit,
    onSaveToFolder: (Naming) -> Unit,
) {
    var naming by remember { mutableStateOf(initial) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Exportar para Lightroom")) },
        text = {
            Column {
                Text(
                    tr("Un archivo .xmp por fotograma con este nombre, más CSV, JSON y scripts de exiftool. Ponle el mismo nombre que tendrán los escaneos."),
                    color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp),
                )
                NamingFields(naming, exposures, "xmp") { naming = it }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                androidx.compose.material3.TextButton(onClick = { onShare(naming) }, enabled = naming.base.isNotBlank()) { Text(tr("COMPARTIR ZIP")) }
                androidx.compose.material3.TextButton(onClick = { onSaveToFolder(naming) }, enabled = naming.base.isNotBlank()) { Text(tr("GUARDAR EN CARPETA")) }
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) }
            }
        },
    )
}

// ---------------- Lista de carretes ----------------

@Composable
fun RollsScreen(vm: AppViewModel, nav: NavController) {
    val rolls by vm.rolls.collectAsState()
    val counts by vm.shotCounts.collectAsState()
    SheetScreen(title = tr("Carretes"), onBack = { nav.popBackStack() }, action = tr("+ NUEVO") to { nav.navigate("slate") }) {
        Text(tr("CARRETES"), color = Pal.Text, style = DisplayStyle, fontSize = 32.sp)
        listOf(
            RollStatus.LOADED to tr("En la cámara"),
            RollStatus.EXPOSED to tr("Expuestos · esperando lab"),
            RollStatus.DEVELOPED to tr("Revelados"),
        ).forEach { (status, label) ->
            val list = rolls.filter { it.status == status }
            SectionLabel(label, trailing = list.size.toString())
            if (list.isEmpty()) {
                Text("—", color = Pal.TextMuted)
            }
            list.forEach { r ->
                RollCard(r, counts[r.id] ?: 0, onClick = { nav.navigate("roll/${r.id}") }, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

// ---------------- Detalle del carrete ----------------

@Composable
fun RollDetailScreen(vm: AppViewModel, nav: NavController, id: Long) {
    val roll by remember(id) { vm.roll(id) }.collectAsState(initial = null)
    val marks by remember(id) { vm.marks(id) }.collectAsState(initial = emptyList())
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<String?>(null) }
    var noteDialog by remember { mutableStateOf(false) }
    var shiftFrom by remember { mutableStateOf<Int?>(null) }
    val shiftScope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<String?>(null) }
    var exportOpen by remember { mutableStateOf(false) }
    var pendingNaming by remember { mutableStateOf<Naming?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val rr = roll
        val naming = pendingNaming
        if (uri != null && rr != null && naming != null) {
            scope.launch {
                val n = withContext(Dispatchers.IO) {
                    val dir = Exporter.write(ctx, rr, vm.getMarks(rr.id), vm.prefs.artist, naming)
                    Exporter.copyToTree(ctx, dir, uri)
                }
                ctx.toast(tr("%s archivos guardados", n))
            }
        }
    }

    val r = roll ?: run { SheetScreen("", onBack = { nav.popBackStack() }) {}; return }
    val shots = marks.count { it.type == MarkType.SHOT }

    fun export() { exportOpen = true }

    val statusLabel = when (r.status) {
        RollStatus.LOADED -> tr("EN LA CÁMARA")
        RollStatus.EXPOSED -> tr("REBOBINADO")
        RollStatus.DEVELOPED -> tr("REVELADO")
    }
    SheetScreen(title = tr("Carrete %s", r.label), onBack = { nav.popBackStack() }, action = tr("Exportar") to { export() }) {
        Text(statusLabel, color = Pal.TextMuted, style = LabelStyle, modifier = Modifier.padding(bottom = 12.dp))
        RollCard(r, shots, onClick = {}, tag = if (r.status == RollStatus.LOADED) null else statusLabel)
        Spacer(Modifier.height(10.dp))
        val sub = buildList {
            if (r.camera.isNotBlank()) add(r.camera)
            add(tr("cargado %s", r.loadedAt.local().format(dayFmt)) + " · " + r.loadedAt.local().format(hhmm))
            r.rewoundAt?.let { add(tr("rebobinado %s", it.local().format(dayFmt))) }
        }.joinToString(" · ")
        Text(sub, color = Pal.TextMuted, fontSize = 13.sp)

        SectionLabel(tr("Marcas"), trailing = tr("%1\$s de %2\$s", shots, r.exposures))
        if (shots > 0) Text(tr("Mantén pulsado un disparo para correr los fotogramas si te saltaste alguno."), color = Pal.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        marks.forEach { m ->
            MarkCard(
                m, onClick = if (m.type == MarkType.SHOT || m.type == MarkType.NOTE) ({ nav.navigate("mark/${r.id}?markId=${m.id}") }) else null,
                onLongClick = if (m.type == MarkType.SHOT && m.frame != null) ({ shiftFrom = m.frame }) else null,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BlackKey(tr("+ Nota"), { noteDialog = true })
            BlackKey(tr("+ Marca"), { nav.navigate("mark/${r.id}") })
        }

        SectionLabel(tr("El carrete"))
        InfoRow(tr("Película"), r.stock) { edit = "stock" }
        InfoRow("ISO / EI", r.iso.toString()) { edit = "iso" }
        InfoRow(tr("Formato"), tr("%1\$s · %2\$s exp.", r.format, r.exposures)) { edit = "exposures" }
        InfoRow(tr("Tipo"), r.filmKind.label) { edit = "kind" }
        InfoRow(tr("Cámara"), r.camera) { edit = "camera" }
        InfoRow(tr("Objetivo"), r.lens) { edit = "lens" }
        InfoRow(tr("Laboratorio"), r.lab) { edit = "lab" }
        InfoRow(tr("Notas"), r.notes) { edit = "notes" }

        SectionLabel("Lightroom")
        Text(
            tr("Etiqueta los escaneos del laboratorio directamente en el móvil (JPEG), o exporta un script de exiftool para hacerlo en el ordenador (JPEG y TIFF)."),
            color = Pal.TextMuted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        BlackKey(tr("Etiquetar escaneos"), { nav.navigate("scans/${r.id}") }, Modifier.fillMaxWidth(), accent = Pal.Gold, icon = Icons.Outlined.FolderOpen)
        Spacer(Modifier.height(10.dp))
        BlackKey(tr("Exportar XMP + CSV"), { export() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.IosShare)

        SectionLabel(tr("Estado"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (r.status) {
                RollStatus.LOADED -> {
                    BlackKey(tr("Hacer activo"), { vm.setActive(r.id); ctx.toast(tr("%s activo", r.label)); nav.popBackStack("home", false) }, Modifier.fillMaxWidth())
                    BlackKey(tr("Rebobinar"), { confirm = "rewind" }, Modifier.fillMaxWidth())
                }
                RollStatus.EXPOSED -> {
                    BlackKey(tr("Marcar como revelado"), { vm.setStatus(r, RollStatus.DEVELOPED) }, Modifier.fillMaxWidth())
                    BlackKey(tr("Volver a la cámara"), { vm.setStatus(r, RollStatus.LOADED) }, Modifier.fillMaxWidth())
                }
                RollStatus.DEVELOPED -> {
                    BlackKey(tr("Volver a «esperando lab»"), { vm.setStatus(r, RollStatus.EXPOSED) }, Modifier.fillMaxWidth())
                }
            }
            BlackKey(tr("Eliminar carrete"), { confirm = "delete" }, Modifier.fillMaxWidth(), accent = Pal.Red, icon = Icons.Outlined.Delete)
        }
        Spacer(Modifier.height(40.dp))
    }

    when (edit) {
        "stock" -> TextDialog(tr("Película"), r.stock, onDismiss = { edit = null }) { vm.updateRoll(r.copy(stock = it.ifBlank { r.stock })) }
        "iso" -> TextDialog("ISO / EI", r.iso.toString(), KeyboardType.Number, onDismiss = { edit = null }) { v -> v.toIntOrNull()?.let { vm.updateRoll(r.copy(iso = it)) } }
        "exposures" -> TextDialog(tr("Exposiciones"), r.exposures.toString(), KeyboardType.Number, onDismiss = { edit = null }) { v -> v.toIntOrNull()?.let { vm.updateRoll(r.copy(exposures = it)) } }
        "camera" -> TextDialog(tr("Cámara"), r.camera, onDismiss = { edit = null }) { vm.updateRoll(r.copy(camera = it)) }
        "lens" -> TextDialog(tr("Objetivo"), r.lens, onDismiss = { edit = null }) { vm.updateRoll(r.copy(lens = it)) }
        "lab" -> TextDialog(tr("Laboratorio"), r.lab, onDismiss = { edit = null }) { vm.updateRoll(r.copy(lab = it)) }
        "notes" -> TextDialog(tr("Notas"), r.notes, lines = 3, onDismiss = { edit = null }) { vm.updateRoll(r.copy(notes = it)) }
        "kind" -> {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { edit = null },
                title = { Text(tr("Tipo de película")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilmKind.entries.forEach { k ->
                            BlackKey(k.label, { vm.updateRoll(r.copy(kind = k.name)); edit = null }, Modifier.fillMaxWidth(), accent = if (k == r.filmKind) Pal.Gold else Pal.Text)
                        }
                    }
                },
                confirmButton = {},
            )
        }
    }
    if (exportOpen) {
        ExportDialog(
            initial = vm.prefs.naming(r),
            exposures = r.exposures,
            onDismiss = { exportOpen = false },
            onShare = { naming ->
                vm.prefs.saveNaming(r.id, naming)
                exportOpen = false
                scope.launch {
                    val zip = withContext(Dispatchers.IO) {
                        Exporter.zip(Exporter.write(ctx, r, vm.getMarks(r.id), vm.prefs.artist, naming))
                    }
                    Exporter.shareZip(ctx, zip, tr("Carrete %1\$s · %2\$s", r.label, r.stock))
                }
            },
            onSaveToFolder = { naming ->
                vm.prefs.saveNaming(r.id, naming)
                exportOpen = false
                pendingNaming = naming
                folderPicker.launch(null)
            },
        )
    }
    shiftFrom?.let { from ->
        val canDown = from > 1 && marks.none { it.type == MarkType.SHOT && it.frame == from - 1 }
        ShiftFramesDialog(from, canDown, onDismiss = { shiftFrom = null }) { delta ->
            shiftScope.launch {
                val n = vm.shiftFrames(r.id, from, delta)
                ctx.toast(if (n == 0) tr("No se ha cambiado nada") else tr("%1\$s marcas movidas %2\$s", n, if (delta > 0) "+1" else "−1"))
            }
        }
    }
    if (noteDialog) TextDialog(tr("Nueva nota"), "", lines = 3, onDismiss = { noteDialog = false }) { if (it.isNotBlank()) vm.addNote(r.id, it) }
    when (confirm) {
        "rewind" -> ConfirmDialog(tr("Rebobinar %s", r.label), tr("El carrete pasa a «esperando laboratorio»."), tr("REBOBINAR"), { confirm = null }) { vm.rewind(r) }
        "delete" -> ConfirmDialog(
            tr("Eliminar %s", r.label), tr("Se borrarán el carrete y sus %s marcas. No se puede deshacer.", marks.size), tr("ELIMINAR"), { confirm = null },
        ) { vm.deleteRoll(r); nav.popBackStack() }
    }
}

