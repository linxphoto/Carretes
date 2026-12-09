package app.carrete.data

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("carrete", Context.MODE_PRIVATE)

    var activeRollId: Long
        get() = sp.getLong("active", -1L)
        set(v) = sp.edit().putLong("active", v).apply()

    /** Autor que se escribe en EXIF Artist / XMP Creator. */
    var artist: String
        get() = sp.getString("artist", "") ?: ""
        set(v) = sp.edit().putString("artist", v).apply()

    /** Corrección del fotómetro en EV (positivo = sobreexponer). */
    var meterOffset: Float
        get() = sp.getFloat("meterOffset", 0f)
        set(v) = sp.edit().putFloat("meterOffset", v).apply()

    var useGps: Boolean
        get() = sp.getBoolean("gps", true)
        set(v) = sp.edit().putBoolean("gps", v).apply()

    /** Al guardar una marca sin foto, tomar una foto de referencia automáticamente. */
    var autoPhoto: Boolean
        get() = sp.getBoolean("autoPhoto", true)
        set(v) = sp.edit().putBoolean("autoPhoto", v).apply()

    /** Idioma: "auto" (el del móvil), "es", "en" o "fr". */
    var lang: String
        get() = sp.getString("lang", "auto") ?: "auto"
        set(v) = sp.edit().putString("lang", v).apply()

    var ramsMode: String
        get() = sp.getString("rams_mode", "AUTO") ?: "AUTO"
        set(v) = sp.edit().putString("rams_mode", v).apply()

    var look: String
        get() = sp.getString("look", "RAMS") ?: "RAMS"
        set(v) = sp.edit().putString("look", v).apply()

    /** Número del primer carrete de un año (por si ya llevabas carretes ese año antes de usar la app). */
    fun firstRollNumber(year: Int): Int = sp.getInt("firstRoll_$year", 1)
    fun setFirstRollNumber(year: Int, v: Int) = sp.edit().putInt("firstRoll_$year", v).apply()

    var cameras: List<String>
        get() = list("cameras")
        set(v) = putList("cameras", v)

    var lenses: List<String>
        get() = list("lenses")
        set(v) = putList("lenses", v)

    /** Patrón de nombres de exportación de un carrete: base + número con [digits] cifras. */
    fun naming(roll: app.carrete.data.Roll) = app.carrete.util.Naming(
        base = sp.getString("base_${roll.id}", null) ?: roll.fileBase,
        digits = sp.getInt("digits", 2),
        first = sp.getInt("firstNum", 1),
    )

    fun saveNaming(rollId: Long, n: app.carrete.util.Naming) {
        sp.edit().putString("base_$rollId", n.base).putInt("digits", n.digits).putInt("firstNum", n.first).apply()
    }

    // --- Perfiles de cámara y objetivo (clave: nombre sin distinguir mayúsculas) ---

    private fun key(n: String) = n.trim().lowercase()

    var cameraProfiles: List<CameraProfile>
        get() = readArray("cameraProfiles") { CameraProfile.fromJson(it) }
        set(v) = sp.edit().putString("cameraProfiles", org.json.JSONArray(v.map { it.toJson() }).toString()).apply()

    var lensProfiles: List<LensProfile>
        get() = readArray("lensProfiles") { LensProfile.fromJson(it) }
        set(v) = sp.edit().putString("lensProfiles", org.json.JSONArray(v.map { it.toJson() }).toString()).apply()

    fun cameraProfile(name: String): CameraProfile? = cameraProfiles.firstOrNull { key(it.name) == key(name) }
    fun lensProfile(name: String): LensProfile? = lensProfiles.firstOrNull { key(it.name) == key(name) }

    fun saveCameraProfile(p: CameraProfile) { cameraProfiles = cameraProfiles.filter { key(it.name) != key(p.name) } + p }
    fun deleteCameraProfile(name: String) { cameraProfiles = cameraProfiles.filter { key(it.name) != key(name) } }
    fun saveLensProfile(p: LensProfile) { lensProfiles = lensProfiles.filter { key(it.name) != key(p.name) } + p }
    fun deleteLensProfile(name: String) { lensProfiles = lensProfiles.filter { key(it.name) != key(name) } }

    private fun <T> readArray(k: String, f: (org.json.JSONObject) -> T): List<T> = runCatching {
        val a = org.json.JSONArray(sp.getString(k, "[]") ?: "[]")
        (0 until a.length()).mapNotNull { i -> runCatching { f(a.getJSONObject(i)) }.getOrNull() }
    }.getOrDefault(emptyList())

    fun rememberGear(camera: String, lens: String) {
        if (camera.isNotBlank() && camera !in cameras) cameras = listOf(camera.trim()) + cameras
        if (lens.isNotBlank() && lens !in lenses) lenses = listOf(lens.trim()) + lenses
    }

    private fun list(key: String) =
        (sp.getString(key, "") ?: "").split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun putList(key: String, v: List<String>) =
        sp.edit().putString(key, v.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")).apply()
}
