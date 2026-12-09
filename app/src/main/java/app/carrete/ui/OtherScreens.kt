package app.carrete.ui

import app.carrete.I18n
import app.carrete.tr
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.compose.runtime.LaunchedEffect
import app.carrete.AppViewModel
import app.carrete.data.label
import app.carrete.toast
import app.carrete.util.FrameMapper
import app.carrete.util.Naming
import app.carrete.util.ScanFile
import app.carrete.util.ScanTagger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// ---------------- Ajustes ----------------

@Composable
fun SettingsScreen(vm: AppViewModel, nav: NavController) {
    val p = vm.prefs
    var artist by remember { mutableStateOf(p.artist) }
    val year = remember { java.time.LocalDate.now().year }
    var first by remember { mutableStateOf(p.firstRollNumber(year).toString()) }
    var cameras by remember { mutableStateOf(p.cameras.joinToString("\n")) }
    var lenses by remember { mutableStateOf(p.lenses.joinToString("\n")) }
    var gps by remember { mutableStateOf(p.useGps) }
    var autoPhoto by remember { mutableStateOf(p.autoPhoto) }
    var offset by remember { mutableFloatStateOf(p.meterOffset) }

    SheetScreen(title = tr("Ajustes"), onBack = { nav.popBackStack() }) {
        Text(tr("AJUSTES"), color = Pal.Text, style = DisplayStyle, fontSize = 32.sp)

        SectionLabel(tr("Estilo"))
        ChipRow(Look.entries.map { it.label }, Pal.look.label) { l ->
            val look = Look.entries.first { it.label == l }
            Pal.look = look
            p.look = look.name
        }
        if (Pal.rams) {
            ChipRow(RamsMode.entries.map { it.label }, Pal.ramsMode.label) { l ->
                val m = RamsMode.entries.first { it.label == l }
                Pal.ramsMode = m
                p.ramsMode = m.name
            }
        }

        SectionLabel(tr("Idioma"))
        ChipRow(I18n.options.map { (code, name) -> if (code == "auto") tr(name) else name },
            I18n.options.first { it.first == I18n.choice }.let { (code, name) -> if (code == "auto") tr(name) else name }) { picked ->
            val code = I18n.options.first { (c, name) -> (if (c == "auto") tr(name) else name) == picked }.first
            I18n.choice = code
            p.lang = code
        }

        SectionLabel(tr("Metadatos"))
        CarreteField(tr("Autor (EXIF Artist / Creator)"), artist, { artist = it; p.artist = it })
        CarreteField(tr("Primer número de carrete de %s", year), first, { v ->
            first = v.filter(Char::isDigit); first.toIntOrNull()?.let { p.setFirstRollNumber(year, it) }
        }, keyboard = KeyboardType.Number)
        Toggle(tr("Guardar ubicación GPS en las marcas"), gps) { gps = it; p.useGps = it; if (it) vm.refreshLocation() }
        Toggle(tr("Foto de referencia automática al marcar"), autoPhoto) { autoPhoto = it; p.autoPhoto = it }

        SectionLabel(tr("Equipo"))
        CarreteField(tr("Cámaras (una por línea)"), cameras, { cameras = it; p.cameras = it.split('\n') }, lines = 3)
        CarreteField(tr("Objetivos (uno por línea)"), lenses, { lenses = it; p.lenses = it.split('\n') }, lines = 3)

        SectionLabel(tr("Perfiles"))
        GearProfiles(
            p,
            cameras.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            lenses.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        )

        SectionLabel(tr("Fotómetro"), trailing = String.format(Locale.US, "%+.1f EV", offset))
        Text(
            tr("Compensación aplicada a todas las lecturas. Positivo = más exposición (útil si tus negativos salen finos)."),
            color = Pal.TextMuted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        val steps = remember { (-9..9).map { it / 3f } }
        Thumbwheel(
            tr("Compensación (EV)"), steps, steps.indexOfFirst { kotlin.math.abs(it - offset) < 0.01f }.coerceAtLeast(0),
            { offset = steps[it]; p.meterOffset = steps[it] },
            { String.format(Locale.US, "%+.1f", it) },
        )

        PhotoStorage(vm)

        val ctx = LocalContext.current
        val version = remember {
            runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        }
        Spacer(Modifier.height(36.dp))
        Text(
            "Carrete $version", color = Pal.TextMuted, fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(40.dp))
    }
}

/** Espacio que ocupan las fotos de referencia y cómo liberarlo. */
@Composable
private fun PhotoStorage(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var total by remember { mutableStateOf<Long?>(null) }
    var developed by remember { mutableStateOf(0L) }
    var refresh by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(refresh) {
        total = vm.photoUsage()
        developed = vm.developedPhotoUsage()
    }

    SectionLabel(tr("Fotos de referencia"), trailing = total?.let { app.carrete.util.Photos.formatSize(it) } ?: "…")
    Text(
        tr("Cada disparo guarda una foto pequeña (1000 px) solo para reconocer la escena. No se exporta. Al borrar una marca o un carrete, su foto se borra también."),
        color = Pal.TextMuted, fontSize = 13.sp,
    )
    Spacer(Modifier.height(10.dp))
    BlackKey(
        if (developed > 0) tr("Borrar fotos de revelados · %s", app.carrete.util.Photos.formatSize(developed)) else tr("Sin fotos de carretes revelados"),
        { confirm = true }, Modifier.fillMaxWidth(), enabled = developed > 0,
    )
    Spacer(Modifier.height(8.dp))
    BlackKey(tr("Limpiar fotos sueltas"), {
        scope.launch {
            val n = vm.deleteOrphanPhotos()
            ctx.toast(if (n == 0) tr("No había fotos sueltas") else tr("%s fotos sueltas borradas", n))
            refresh++
        }
    }, Modifier.fillMaxWidth())

    if (confirm) {
        ConfirmDialog(
            tr("Borrar fotos"), tr("Se borran las fotos de referencia de los carretes revelados. Las marcas, notas y datos de exposición se conservan. No se puede deshacer."),
            tr("Borrar"), onDismiss = { confirm = false },
        ) {
            confirm = false
            scope.launch {
                val n = vm.deleteDevelopedPhotos()
                ctx.toast(tr("%s fotos borradas", n))
                refresh++
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pal.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Pal.Gold, checkedThumbColor = Color.Black),
        )
    }
}

// ---------------- Etiquetar escaneos ----------------

@Composable
fun ScanTagScreen(vm: AppViewModel, nav: NavController, rollId: Long) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val roll by remember(rollId) { vm.roll(rollId) }.collectAsState(initial = null)
    val marks by remember(rollId) { vm.marks(rollId) }.collectAsState(initial = emptyList())
    var files by remember { mutableStateOf<List<ScanFile>>(emptyList()) }
    var start by remember { mutableIntStateOf(1) }
    var reverse by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<Uri?>(null) }
    var rename by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<Naming?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            folder = uri
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            result = null
            scope.launch { files = withContext(Dispatchers.IO) { ScanTagger.list(ctx, uri) } }
        }
    }

    val r = roll ?: run { SheetScreen("", onBack = { nav.popBackStack() }) {}; return }
    val ordered = if (reverse) files.reversed() else files
    val nm = naming ?: vm.prefs.naming(r)
    val infos = remember(r, marks, start, files.size) {
        FrameMapper.build(r, marks, upTo = maxOf(r.exposures, start + files.size)).associateBy { it.frame }
    }

    SheetScreen(title = tr("Escaneos %s", r.label), onBack = { nav.popBackStack() }) {
        Text(tr("ESCANEOS"), color = Pal.Text, style = DisplayStyle, fontSize = 32.sp)
        Text(
            tr("Elige la carpeta con los escaneos del laboratorio de este carrete. Se ordenan por nombre y se asigna cada archivo a un fotograma. Se escriben fecha, GPS, cámara, objetivo, f, velocidad, ISO y tu nota en el EXIF de cada JPEG; luego impórtalos en Lightroom."),
            color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
        )
        BlackKey(
            if (files.isEmpty()) tr("Elegir carpeta") else tr("Cambiar carpeta"),
            { picker.launch(null) }, Modifier.fillMaxWidth(), accent = Pal.Gold, icon = Icons.Outlined.FolderOpen,
        )

        if (files.isNotEmpty()) {
            SectionLabel(tr("Asignación"), trailing = tr("%s archivos", files.size))
            val frameOpts = remember { (0..99).toList() }
            Thumbwheel(tr("Primer escaneo = fotograma"), frameOpts, start, { start = it }, { it.toString() })
            Spacer(Modifier.height(10.dp))
            BlackKey(if (reverse) tr("Orden: Z → A") else tr("Orden: A → Z"), { reverse = !reverse }, Modifier.fillMaxWidth())
            Toggle(tr("Renombrar escaneos con el patrón"), rename) { rename = it }
            if (rename) {
                NamingFields(nm, r.exposures, "jpg") { naming = it; vm.prefs.saveNaming(r.id, it) }
            }
            Spacer(Modifier.height(14.dp))

            ordered.forEachIndexed { i, f ->
                val n = start + i
                val info = infos[n]
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#$n", color = Pal.LcdInk, fontWeight = FontWeight.Black, fontSize = 14.sp,
                        modifier = Modifier.width(52.dp).clip(RoundedCornerShape(4.dp)).background(if (info?.approximate == false) Pal.Lcd else Pal.TextMuted).padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (rename) f.name + "  →  " + nm.name(n) + "." + f.name.substringAfterLast('.', "jpg").lowercase() else f.name,
                            color = Pal.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when {
                                info == null -> tr("sin datos")
                                info.approximate -> "≈ " + info.timestamp.local().format(hhmm) + tr(" (heredado)")
                                else -> info.timestamp.local().format(hhmm) + (if (info.note.isNotBlank()) " · ${info.note}" else "")
                            },
                            color = Pal.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!ScanTagger.canWrite(f.name)) Text("TIFF→xmp", color = Pal.Red, fontSize = 11.sp)
                }
                HorizontalDivider(color = Pal.Hairline)
            }

            Spacer(Modifier.height(18.dp))
            BlackKey(
                if (running) tr("Escribiendo…") else tr("Escribir metadatos"),
                { confirm = true }, Modifier.fillMaxWidth().height(58.dp), accent = Pal.Gold, enabled = !running, labelSize = 15,
            )
        }
        result?.let {
            Text(it, color = Pal.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        }
        Spacer(Modifier.height(40.dp))
    }

    if (confirm) {
        ConfirmDialog(
            tr("Escribir metadatos"),
            tr("Se modificarán %s archivos en su sitio (se sobrescribe su EXIF). Si quieres conservar los originales, trabaja sobre una copia.", files.size),
            tr("ESCRIBIR"),
            { confirm = false },
        ) {
            running = true
            val artist = vm.prefs.artist
            val doRename = rename
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    ordered.mapIndexed { i, f ->
                        val info = infos[start + i]
                        if (info == null) Result.failure(IllegalStateException(tr("sin fotograma")))
                        else ScanTagger.process(ctx, f, r, info, artist, if (doRename) nm.name(start + i) else null)
                    }
                }
                running = false
                val tagged = res.count { it.getOrNull() == true }
                val bad = res.count { it.isFailure }
                result = tr("✓ %s con EXIF", tagged) +
                    (if (doRename) tr(" · %s renombrados", res.size - bad) else "") +
                    (if (bad > 0) tr(" · %s con error", bad) else "") +
                    (if (res.size - bad - tagged > 0) tr(" · TIFF: exporta los XMP y usa aplicar_xmp") else "")
                ctx.toast(tr("%s escaneos etiquetados", tagged))
                folder?.let { uri -> files = withContext(Dispatchers.IO) { ScanTagger.list(ctx, uri) } }
            }
        }
    }
}

