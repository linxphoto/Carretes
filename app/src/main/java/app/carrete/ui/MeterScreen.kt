package app.carrete.ui

import app.carrete.tr
import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.carrete.AppViewModel
import app.carrete.MeterReading
import app.carrete.hasPermission
import app.carrete.toast
import app.carrete.util.Exposure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs

private enum class MeterMode { REFLECTED, INCIDENT }
private enum class Priority { APERTURE, SHUTTER }

/** Lee la exposición que eligió el autoexposímetro de la cámara del móvil y la convierte a EV100. */
private class EvCallback(val out: MutableStateFlow<Double?>) : CameraCaptureSession.CaptureCallback() {
    private var smooth: Double? = null
    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
        val t = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: return
        val s = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: return
        val n = result.get(CaptureResult.LENS_APERTURE) ?: return
        val boost = (result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100) / 100.0
        if (t <= 0L || s <= 0 || n <= 0f) return
        val ev = Exposure.ev100(n.toDouble(), t / 1e9, s * boost)
        val prev = smooth
        smooth = if (prev == null || abs(prev - ev) > 2) ev else prev * 0.75 + ev * 0.25
        out.value = smooth
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun MeterScreen(vm: AppViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val roll by vm.activeRoll.collectAsState()
    var mode by remember { mutableStateOf(MeterMode.REFLECTED) }
    var priority by remember { mutableStateOf(Priority.APERTURE) }
    var isoIdx by remember { mutableIntStateOf(Exposure.nearestIndex(Exposure.ISOS, (roll?.iso ?: 400).toDouble())) }
    var apIdx by remember { mutableIntStateOf(Exposure.APERTURES.indexOf(8.0)) }
    var shIdx by remember { mutableIntStateOf(Exposure.SHUTTERS.indexOf(1 / 125.0)) }
    var hold by remember { mutableStateOf<Double?>(null) }
    var lux by remember { mutableStateOf<Float?>(null) }
    var reticle by remember { mutableStateOf<Offset?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var hasCam by remember { mutableStateOf(ctx.hasPermission(Manifest.permission.CAMERA)) }
    val camPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    val camEvFlow = remember { MutableStateFlow<Double?>(null) }
    val camEv by camEvFlow.collectAsState()
    val callback = remember { EvCallback(camEvFlow) }
    val lightSensor = remember { ctx.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_LIGHT) }

    LaunchedEffect(Unit) { if (!hasCam) camPermission.launch(Manifest.permission.CAMERA) }
    val loc by vm.location.collectAsState()
    LaunchedEffect(Unit) { vm.refreshLocation() }
    val sun = remember(loc) { loc?.let { app.carrete.util.Sun.times(java.time.LocalDate.now(), it.latitude, it.longitude, java.time.ZoneId.systemDefault()) } }
    LaunchedEffect(roll?.iso) { roll?.iso?.let { isoIdx = Exposure.nearestIndex(Exposure.ISOS, it.toDouble()) } }

    DisposableEffect(mode) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        if (mode != MeterMode.INCIDENT || sm == null || lightSensor == null) return@DisposableEffect onDispose { }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { lux = e.values[0] }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val offset = vm.prefs.meterOffset.toDouble()
    val live = when (mode) {
        MeterMode.REFLECTED -> camEv
        MeterMode.INCIDENT -> lux?.let { Exposure.ev100FromLux(it) }
    }?.let { it - offset }
    val ev = hold ?: live
    val iso = Exposure.ISOS[isoIdx]

    var aperture = Exposure.APERTURES[apIdx]
    var shutter = Exposure.SHUTTERS[shIdx]
    var exact = ""
    var outOfRange = false
    if (ev != null) {
        if (priority == Priority.APERTURE) {
            val t = Exposure.shutterFor(ev, iso, aperture)
            shutter = Exposure.SHUTTERS[Exposure.nearestIndex(Exposure.SHUTTERS, t)]
            exact = tr("exacto %s", Exposure.formatShutter(t))
            outOfRange = t < Exposure.SHUTTERS.first() / 1.5 || t > Exposure.SHUTTERS.last() * 1.5
        } else {
            val n = Exposure.apertureFor(ev, iso, shutter)
            aperture = Exposure.APERTURES[Exposure.nearestIndex(Exposure.APERTURES, n)]
            exact = tr("exacto %s", Exposure.formatAperture(n))
            outOfRange = n < Exposure.APERTURES.first() / 1.12 || n > Exposure.APERTURES.last() * 1.12
        }
    }

    SheetScreen(title = tr("Fotómetro"), onBack = { nav.popBackStack() }) {
        SegmentBar(listOf(tr("Reflejada"), tr("Incidente")), if (mode == MeterMode.REFLECTED) tr("Reflejada") else tr("Incidente"), { o ->
            if (o == tr("Reflejada")) { mode = MeterMode.REFLECTED; hold = null }
            else if (lightSensor != null) { mode = MeterMode.INCIDENT; hold = null }
            else ctx.toast(tr("Este móvil no tiene sensor de luz"))
        })
        Spacer(Modifier.height(10.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (mode == MeterMode.REFLECTED) 16f / 10f else 2.4f)
                .clip(RoundedCornerShape(WindowCorner))
                .background(Color.Black)
        ) {
            if (mode == MeterMode.REFLECTED) {
                if (hasCam) {
                    CameraBox(
                        Modifier.fillMaxSize(),
                        configure = { b -> Camera2Interop.Extender(b).setSessionCaptureCallback(callback) },
                        onReady = { c, pv -> camera = c; previewView = pv },
                    )
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { p ->
                                    val pv = previewView ?: return@detectTapGestures
                                    val point = pv.meteringPointFactory.createPoint(p.x, p.y)
                                    camera?.cameraControl?.startFocusAndMetering(
                                        FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AE).disableAutoCancel().build()
                                    )
                                    reticle = p
                                    hold = null
                                }
                            }
                    ) {
                        val c = reticle ?: center
                        drawCircle(Pal.Gold, radius = 34.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
                        drawCircle(Pal.Gold, radius = 3.dp.toPx(), center = c)
                    }
                    Text(
                        tr("toca para medir un punto"), color = Pal.Paper.copy(alpha = 0.8f), fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
                    )
                } else {
                    Text(
                        tr("Permite la cámara para medir la luz reflejada"), color = Pal.TextMuted,
                        modifier = Modifier.align(Alignment.Center).clickable { camPermission.launch(Manifest.permission.CAMERA) },
                    )
                }
            } else {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.WbSunny, null, tint = Pal.Gold, modifier = Modifier.size(36.dp))
                    Text(lux?.let { "${it.toInt()} lux" } ?: "—", color = Pal.Paper, style = DisplayStyle, fontSize = 26.sp)
                    Text(
                        tr("Desde el sujeto, apunta la pantalla hacia la cámara"),
                        color = Pal.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            // Amanecer y atardecer, sobre el visor
            Row(
                Modifier.align(Alignment.TopStart).padding(8.dp)
                    .clip(RoundedCornerShape(WindowCorner - 2.dp)).background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.WbSunny, null, tint = Pal.Paper, modifier = Modifier.size(14.dp))
                Text(" " + (sun?.first?.format(hhmm) ?: "--:--"), color = Pal.Paper, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Outlined.NightsStay, null, tint = Pal.Paper, modifier = Modifier.size(14.dp))
                Text(" " + (sun?.second?.format(hhmm) ?: "--:--"), color = Pal.Paper, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(10.dp))
        LcdPanel(Modifier.fillMaxWidth(), onClick = { hold = if (hold == null) live else null }) {
            Row(Modifier.fillMaxWidth()) {
                Text("EV ${ev?.let(Exposure::formatEv) ?: "--"}", color = Pal.LcdInk, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("ISO $iso", color = Pal.LcdInk, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                val dim = Pal.LcdInk.copy(alpha = 0.55f)
                Text(Exposure.formatAperture(aperture), color = if (priority == Priority.APERTURE) dim else Pal.LcdInk, style = LcdStyle, fontSize = 34.sp)
                Spacer(Modifier.size(18.dp))
                Text(
                    if (ev == null) "--" else Exposure.formatShutter(shutter),
                    color = if (priority == Priority.SHUTTER) dim else Pal.LcdInk, style = LcdStyle, fontSize = 34.sp,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (hold != null) Icons.Outlined.Lock else Icons.Outlined.LockOpen, null, tint = Pal.LcdInk, modifier = Modifier.size(16.dp))
                Text(
                    if (hold != null) tr(" RETENIDO") else tr(" EN VIVO"),
                    color = Pal.LcdInk, fontWeight = FontWeight.Black, fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                Text(if (outOfRange) tr("FUERA DE RANGO") else exact, color = if (outOfRange) Pal.RedDeep else Pal.LcdInk.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))
        SegmentBar(listOf(tr("Diafragma"), tr("Velocidad")), if (priority == Priority.APERTURE) tr("Diafragma") else tr("Velocidad"), { o ->
            priority = if (o == tr("Diafragma")) Priority.APERTURE else Priority.SHUTTER
        }, height = 42.dp)

        // ISO y el valor fijado, en dos ruedas lado a lado
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Thumbwheel("ISO", Exposure.ISOS, isoIdx, { isoIdx = it }, { it.toString() }, Modifier.weight(1f))
            if (priority == Priority.APERTURE) {
                Thumbwheel(tr("Apertura"), Exposure.APERTURES, apIdx, { apIdx = it }, Exposure::formatAperture, Modifier.weight(1f))
            } else {
                Thumbwheel(tr("Velocidad"), Exposure.SHUTTERS.reversed(), Exposure.SHUTTERS.lastIndex - shIdx, { shIdx = Exposure.SHUTTERS.lastIndex - it }, Exposure::formatShutter, Modifier.weight(1f))
            }
        }

        TransportBar(
            listOf(
                TransportKey(if (hold == null) tr("Retener") else tr("Soltar"), null, { hold = if (hold == null) live else null }, latched = hold != null),
                TransportKey(tr("Usar en marca"), null, {
                    val e = ev
                    if (e != null) {
                        vm.meter.value = MeterReading(aperture, shutter, iso, e)
                        val r = roll
                        if (r == null) {
                            ctx.toast(tr("Lectura guardada. Carga un carrete para marcar."))
                        } else if (nav.previousBackStackEntry?.destination?.route?.startsWith("mark/") == true) {
                            nav.popBackStack() // venimos de la pantalla de disparo: volver a ella
                        } else {
                            nav.navigate("mark/${r.id}")
                        }
                    }
                }, enabled = ev != null, weight = 1.6f, accent = true),
            ),
            Modifier.padding(top = 12.dp),
            height = 56.dp,
        )
        Text(
            tr("La lectura se aplica a las marcas de los próximos 15 minutos. Ajusta la calibración en Ajustes si tus negativos salen densos o finos."),
            color = Pal.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 30.dp),
        )
    }
}
