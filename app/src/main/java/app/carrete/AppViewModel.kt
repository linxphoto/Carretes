package app.carrete

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.carrete.data.AppDatabase
import app.carrete.data.Mark
import app.carrete.data.MarkType
import app.carrete.data.Prefs
import app.carrete.data.Roll
import app.carrete.data.RollStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.carrete.util.Photos
import java.util.TimeZone

data class MeterReading(val aperture: Double, val shutter: Double, val iso: Int, val ev: Double, val at: Long = System.currentTimeMillis()) {
    val fresh: Boolean get() = System.currentTimeMillis() - at < 15 * 60_000
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).dao()
    val prefs = Prefs(app)

    init {
        // Limpia en silencio las fotos que se quedaron sin marca (repetidas, marcas borradas…).
        viewModelScope.launch { deleteOrphanPhotos() }
    }

    val rolls: StateFlow<List<Roll>> = dao.rolls().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val shotCounts: StateFlow<Map<Long, Int>> = dao.shotCounts()
        .map { l -> l.associate { it.rollId to it.count } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val loadedRolls: StateFlow<List<Roll>> = rolls
        .map { l -> l.filter { it.status == RollStatus.LOADED }.sortedBy { it.number } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val activeId = MutableStateFlow(prefs.activeRollId)

    val activeRoll: StateFlow<Roll?> = combine(loadedRolls, activeId) { l, id -> l.firstOrNull { it.id == id } ?: l.lastOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val location = MutableStateFlow<Location?>(null)
    val meter = MutableStateFlow<MeterReading?>(null)

    fun setActive(id: Long) {
        activeId.value = id
        prefs.activeRollId = id
    }

    fun cycleActive() {
        val l = loadedRolls.value
        if (l.size < 2) return
        val i = l.indexOfFirst { it.id == activeRoll.value?.id }
        setActive(l[(i + 1) % l.size].id)
    }

    fun roll(id: Long): Flow<Roll?> = dao.roll(id)
    fun marks(rollId: Long): Flow<List<Mark>> = dao.marks(rollId)
    suspend fun getMark(id: Long) = dao.getMark(id)
    suspend fun getMarks(rollId: Long) = dao.getMarks(rollId)
    /** Siguiente número dentro del año en curso; cada enero se vuelve a empezar. */
    suspend fun nextRollNumber(): Int {
        val zone = java.time.ZoneId.systemDefault()
        val year = java.time.LocalDate.now(zone).year
        val from = java.time.LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return maxOf((dao.maxNumberBetween(from, to) ?: 0) + 1, prefs.firstRollNumber(year))
    }
    suspend fun nextFrame(rollId: Long): Int = (dao.maxFrame(rollId) ?: 0) + 1

    fun newMark(rollId: Long, type: MarkType, frame: Int?): Mark {
        val now = System.currentTimeMillis()
        val loc = if (prefs.useGps) location.value else null
        return Mark(
            rollId = rollId, type = type, frame = frame, timestamp = now,
            tzMinutes = TimeZone.getDefault().getOffset(now) / 60000,
            lat = loc?.latitude, lon = loc?.longitude,
            alt = loc?.takeIf { it.hasAltitude() }?.altitude,
        )
    }

    fun loadRoll(roll: Roll, onDone: (Long) -> Unit) = viewModelScope.launch {
        val id = dao.insertRoll(roll)
        dao.insertMark(newMark(id, MarkType.LOADED, null))
        prefs.rememberGear(roll.camera, roll.lens)
        setActive(id)
        onDone(id)
    }

    fun updateRoll(roll: Roll) = viewModelScope.launch {
        dao.updateRoll(roll)
        prefs.rememberGear(roll.camera, roll.lens)
    }

    fun deleteRoll(roll: Roll) = viewModelScope.launch {
        val photos = dao.photoPathsOf(roll.id)
        dao.deleteMarksOf(roll.id)
        withContext(Dispatchers.IO) { photos.forEach(Photos::delete) }
        dao.deleteRoll(roll)
    }

    fun rewind(roll: Roll) = viewModelScope.launch {
        dao.updateRoll(roll.copy(status = RollStatus.EXPOSED, rewoundAt = System.currentTimeMillis()))
        dao.insertMark(newMark(roll.id, MarkType.REWOUND, null))
    }

    fun setStatus(roll: Roll, status: RollStatus) = viewModelScope.launch {
        dao.updateRoll(
            roll.copy(
                status = status,
                developedAt = if (status == RollStatus.DEVELOPED) System.currentTimeMillis() else roll.developedAt,
            )
        )
    }

    fun saveMark(mark: Mark, onDone: () -> Unit = {}) = viewModelScope.launch {
        if (mark.id == 0L) dao.insertMark(mark) else {
            // Si se ha repetido la foto, la anterior ya no sirve.
            val old = dao.getMark(mark.id)?.photoPath
            dao.updateMark(mark)
            if (old != null && old != mark.photoPath) withContext(Dispatchers.IO) { Photos.delete(old) }
        }
        onDone()
    }

    fun deleteMark(mark: Mark, onDone: () -> Unit = {}) = viewModelScope.launch {
        dao.deleteMark(mark)
        withContext(Dispatchers.IO) { Photos.delete(mark.photoPath) }
        onDone()
    }

/** Mueve el fotograma [from] y todos los siguientes [delta] posiciones (+1 o −1). Devuelve cuántas marcas cambian. */
    suspend fun shiftFrames(rollId: Long, from: Int, delta: Int): Int {
        val shots = dao.getMarks(rollId).filter { it.type == MarkType.SHOT && it.frame != null }
        val moved = shots.filter { it.frame!! >= from }
        if (delta < 0 && (from + delta < 1 || shots.any { it.frame == from + delta })) return 0
        moved.forEach { dao.updateMark(it.copy(frame = it.frame!! + delta)) }
        return moved.size
    }

        // ---------- Fotos de referencia ----------

    suspend fun photoUsage(): Long = withContext(Dispatchers.IO) { Photos.usage(getApplication()) }

    suspend fun developedPhotoUsage(): Long = withContext(Dispatchers.IO) {
        dao.developedPhotoPaths().sumOf { java.io.File(it).length() }
    }

    /** Borra las fotos de los carretes revelados; las marcas y sus datos se conservan. */
    suspend fun deleteDevelopedPhotos(): Int {
        val paths = dao.developedPhotoPaths()
        dao.clearDevelopedPhotos()
        return withContext(Dispatchers.IO) { paths.count { java.io.File(it).delete() } }
    }

    suspend fun deleteOrphanPhotos(): Int {
        val inUse = dao.photoPaths()
        return withContext(Dispatchers.IO) { Photos.deleteOrphans(getApplication(), inUse) }
    }

    fun addNote(rollId: Long, text: String) = viewModelScope.launch {
        dao.insertMark(newMark(rollId, MarkType.NOTE, null).copy(note = text.trim()))
    }

    /** Marca rápida (pulsación larga en MARCAR): siguiente fotograma + hora + GPS + última lectura. */
    fun quickMark(roll: Roll, onDone: (Int) -> Unit) = viewModelScope.launch {
        val frame = nextFrame(roll.id)
        val m = meter.value?.takeIf { it.fresh }
        dao.insertMark(newMark(roll.id, MarkType.SHOT, frame).copy(aperture = m?.aperture, shutter = m?.shutter, lens = roll.lens))
        onDone(frame)
    }

    @SuppressLint("MissingPermission")
    fun refreshLocation() {
        val ctx = getApplication<Application>()
        if (!prefs.useGps || !ctx.hasLocationPermission()) return
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        val providers = lm.getProviders(true)
        providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { if (location.value == null || it.time > location.value!!.time) location.value = it }
        val provider = when {
            LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            else -> providers.firstOrNull()
        } ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, ctx.mainExecutor) { loc -> if (loc != null) location.value = loc }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, LocationListener { loc -> location.value = loc }, Looper.getMainLooper())
            }
        }
    }
}

fun Context.hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

fun Context.hasLocationPermission() =
    hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
