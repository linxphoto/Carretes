package app.carrete.ui

import app.carrete.tr
import android.Manifest
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import app.carrete.util.Photos
import android.util.Size
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import app.carrete.AppViewModel
import app.carrete.data.label
import app.carrete.data.Mark
import app.carrete.data.MarkType
import app.carrete.hasPermission
import app.carrete.toast
import app.carrete.util.Exposure
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalTime
import java.util.Locale

private val FRAMES = (0..99).toList()

@Composable
fun MarkScreen(vm: AppViewModel, nav: NavController, rollId: Long, markId: Long) {
    val ctx = LocalContext.current
    val roll by remember(rollId) { vm.roll(rollId) }.collectAsState(initial = null)
    val loc by vm.location.collectAsState()
    var existing by remember { mutableStateOf<Mark?>(null) }
    var frame by remember { mutableIntStateOf(1) }
    var note by remember { mutableStateOf("") }
    var aperture by remember { mutableStateOf<Double?>(null) }
    var shutter by remember { mutableStateOf<Double?>(null) }
    var lens by remember { mutableStateOf<String?>(null) }
    var photo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var hasCam by remember { mutableStateOf(ctx.hasPermission(Manifest.permission.CAMERA)) }
    val camPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    val time = remember { LocalTime.now().format(hhmm) }
    val scope = rememberCoroutineScope()
    val imageCapture = remember {
        // Basta una resolución modesta: luego se reduce a 1000 px (Photos.shrink).
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()
            )
            .build()
    }

    LaunchedEffect(markId) {
        vm.refreshLocation()
        if (markId > 0) {
            vm.getMark(markId)?.let { m ->
                existing = m
                frame = m.frame ?: 0
                note = m.note
                aperture = m.aperture
                shutter = m.shutter
                lens = m.lens
                photo = m.photoPath
            }
        } else {
            frame = vm.nextFrame(rollId)
            vm.meter.value?.takeIf { it.fresh }?.let { m ->
                aperture = m.aperture
                shutter = m.shutter
            }
            if (!hasCam) camPermission.launch(Manifest.permission.CAMERA)
        }
    }

    val isNote = existing?.type == MarkType.NOTE

    // Al volver del fotómetro con una lectura nueva, las ruedas la recogen.
    val meter by vm.meter.collectAsState()
    LaunchedEffect(meter) {
        meter?.takeIf { it.fresh && existing == null }?.let { aperture = it.aperture; shutter = it.shutter }
    }

    // Perfiles: la cámara del carrete fija las velocidades; el objetivo elegido, los diafragmas.
    LaunchedEffect(roll?.id) { if (lens == null && markId <= 0) roll?.let { lens = it.lens } }
    val camProfile = remember(roll?.camera) { roll?.camera?.takeIf { it.isNotBlank() }?.let { vm.prefs.cameraProfile(it) } }
    val lensOptions = remember(camProfile, roll?.lens, lens) {
        (camProfile?.lenses.orEmpty() + listOfNotNull(roll?.lens, lens)).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    val lensProfile = remember(lens) { lens?.takeIf { it.isNotBlank() }?.let { vm.prefs.lensProfile(it) } }
    val apList = lensProfile?.apertures() ?: Exposure.APERTURES
    val shList = camProfile?.shutters() ?: Exposure.SHUTTER_THIRD
    // Sin valor, las ruedas esperan en f/5.6 y 1/125 (o lo más cercano del perfil) y se activan al tocarlas.
    val apIdx = Exposure.nearestIndex(apList, aperture ?: 5.6)
    val shIdx = Exposure.nearestIndex(shList, shutter ?: (1 / 125.0))

    fun save(photoPath: String?) {
        val base = existing ?: vm.newMark(rollId, MarkType.SHOT, frame)
        val m = base.copy(
            frame = if (isNote) null else frame,
            note = note.trim(),
            aperture = aperture?.let { apList[apIdx] },
            shutter = shutter?.let { shList[shIdx] },
            lens = lens?.takeIf { it.isNotBlank() } ?: base.lens.ifBlank { roll?.lens ?: "" },
            photoPath = photoPath,
        )
        vm.saveMark(m) {
            if (existing == null) ctx.toast(tr("Disparo %s anotado", frame))
            nav.popBackStack()
        }
    }

    // "Repetir": descarta la foto; si aún no estaba guardada en la marca, se borra ya.
    fun retake() {
        photo?.takeIf { it != existing?.photoPath }?.let(Photos::delete)
        photo = null
    }

    fun capture(then: (String?) -> Unit) {
        val f = File(Photos.dir(ctx), "m_${System.currentTimeMillis()}.jpg")
        busy = true
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(f).build(),
            ContextCompat.getMainExecutor(ctx),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    scope.launch {
                        withContext(Dispatchers.Default) { runCatching { Photos.shrink(f) } }
                        busy = false
                        then(f.absolutePath)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    ctx.toast(tr("No se pudo tomar la foto"))
                    then(null)
                }
            },
        )
    }

    BodyScreen {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isNote) tr("NOTA") else tr("DISPARO · %s", time),
                    color = Pal.Text, style = DisplayStyle, fontSize = 22.sp, modifier = Modifier.weight(1f),
                )
                BlackKey(tr("Cancelar"), { nav.popBackStack() })
            }

            // Zona central desplazable; el botón de guardar queda fijo abajo.
            // Visor arriba; nota y ruedas abajo, junto al botón. Si no cabe (teclado abierto), se desplaza.
            BoxWithConstraints(Modifier.weight(1f)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                if (!isNote) {
                    FilmStrip(
                        aspect = 1f, // cuadrado: vale para horizontales, verticales y polas
                        caption = {
                            val l = loc
                            Text(
                                when {
                                    existing != null -> tr("editando marca")
                                    l != null -> tr("ahora") + String.format(Locale.US, " · %.4f, %.4f", l.latitude, l.longitude)
                                    else -> tr("ahora · buscando ubicación…")
                                },
                                color = Pal.TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f),
                            )
                            Text(roll?.label ?: "", color = Pal.Paper, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        },
                    ) {
                        val p = photo
                        when {
                            p != null -> AsyncImage(File(p), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            hasCam -> Box(Modifier.fillMaxSize().clickable(enabled = !busy) { capture { new ->
                                // Una foto repetida antes de guardar ya no sirve.
                                photo?.takeIf { it != existing?.photoPath }?.let(Photos::delete)
                                photo = new
                            } }) {
                                CameraBox(Modifier.fillMaxSize(), extraUseCase = imageCapture)
                                Text(
                                    tr("toca para foto de referencia"), color = Pal.Paper.copy(alpha = 0.8f), fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
                                )
                            }
                            else -> Box(Modifier.fillMaxSize().clickable { camPermission.launch(Manifest.permission.CAMERA) }, contentAlignment = Alignment.Center) {
                                Text(tr("Permite la cámara para guardar una foto de referencia"), color = Pal.TextMuted, fontSize = 13.sp)
                            }
                        }
                    }

                }

                Column {
                BasicTextField(
                    value = note,
                    onValueChange = { note = it },
                    textStyle = TextStyle(color = Pal.PaperInk, fontSize = 16.sp),
                    cursorBrush = SolidColor(Pal.Red),
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .fillMaxWidth()
                        .heightIn(min = if (isNote) 120.dp else 52.dp)
                        .clip(RoundedCornerShape(WindowCorner))
                        .background(Pal.Card)
                        .padding(horizontal = 14.dp, vertical = 15.dp),
                    decorationBox = { inner ->
                        Box {
                            if (note.isEmpty()) Text(tr("Nota (opcional)"), color = Pal.PaperMuted, fontSize = 16.sp)
                            inner()
                        }
                    },
                )
                if (!isNote) {
                    if (lensOptions.size > 1) {
                        Text(if (Pal.rams) tr("Objetivo").lowercase() else tr("OBJETIVO"), color = Pal.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                        ChipRow(lensOptions, lens) { lens = it }
                    }
                    // Tres ruedas de pulgar en una fila: fotograma (contador de la cámara), apertura y velocidad.
                    Row(Modifier.padding(top = if (lensOptions.size > 1) 2.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Thumbwheel(tr("Fotograma"), FRAMES, frame, { frame = it }, { it.toString() }, Modifier.weight(1f))
                        Thumbwheel(
                            tr("Apertura"), apList, apIdx, { aperture = apList[it] }, Exposure::formatAperture, Modifier.weight(1f),
                            active = aperture != null, onActivate = { aperture = apList[apIdx] }, onClear = { aperture = null },
                        )
                        Thumbwheel(
                            tr("Velocidad"), shList, shIdx, { shutter = shList[it] }, Exposure::formatShutter, Modifier.weight(1f),
                            active = shutter != null, onActivate = { shutter = shList[shIdx] }, onClear = { shutter = null },
                        )
                    }
                }
                if (existing != null) {
                    Spacer(Modifier.height(12.dp))
                    BlackKey(tr("Eliminar marca"), { confirmDelete = true }, Modifier.fillMaxWidth(), accent = Pal.Red)
                }
                Spacer(Modifier.height(4.dp))
                }
            }
            }

            val onSave = {
                if (!isNote && photo == null && hasCam && existing == null && vm.prefs.autoPhoto) {
                    capture { save(it) }
                } else {
                    save(photo)
                }
            }
            // Repetir · Guardar · Fotómetro
            if (Pal.rams) {
                TransportBar(
                    listOf(
                        TransportKey(tr("Repetir"), null, { retake() }, enabled = !isNote && photo != null),
                        TransportKey(if (busy) "…" else tr("Guardar"), null, onSave, enabled = !busy, weight = 1.7f, accent = true),
                        TransportKey(tr("Fotómetro"), null, { nav.navigate("meter") }, enabled = !isNote),
                    ),
                    Modifier.padding(top = 8.dp, bottom = 16.dp),
                    height = 62.dp,
                )
            } else Row(
                Modifier.padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                BlackKey(tr("Repetir"), { retake() }, Modifier.weight(1f).height(62.dp), enabled = !isNote && photo != null, labelSize = 11)
                BlackKey(
                    if (busy) "…" else tr("Guardar"), enabled = !busy, accent = Pal.Gold, labelSize = 16,
                    modifier = Modifier.weight(1.5f).height(62.dp), onClick = onSave,
                )
                BlackKey(tr("Fotómetro"), { nav.navigate("meter") }, Modifier.weight(1f).height(62.dp), enabled = !isNote, labelSize = 11)
            }
        }
    }

    val e = existing
    if (confirmDelete && e != null) {
        ConfirmDialog(tr("Eliminar marca"), tr("Se borrará esta marca del carrete."), tr("ELIMINAR"), { confirmDelete = false }) {
            vm.deleteMark(e) { nav.popBackStack() }
        }
    }
}
