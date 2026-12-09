package app.carrete.data

import app.carrete.util.Exposure
import app.carrete.util.Steps
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ln

/** Perfil de cámara: qué velocidades tiene su dial y qué objetivos se usan con ella. */
data class CameraProfile(
    val name: String,
    val steps: Steps = Steps.FULL,
    val slowest: Double = 1.0,
    val fastest: Double = 1 / 1000.0,
    val extras: List<Double> = emptyList(),
    val lenses: List<String> = emptyList(),
) {
    /** Velocidades de la más lenta a la más rápida. */
    fun shutters(): List<Double> =
        (Exposure.shutterScale(steps).filter { it <= slowest * 1.02 && it >= fastest * 0.98 } + extras)
            .distinctBy { Math.round(ln(it) * 100) }.sortedDescending()

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("steps", steps.name).put("slowest", slowest).put("fastest", fastest)
        .put("extras", JSONArray(extras)).put("lenses", JSONArray(lenses))

    companion object {
        fun fromJson(o: JSONObject) = CameraProfile(
            name = o.getString("name"),
            steps = runCatching { Steps.valueOf(o.optString("steps")) }.getOrDefault(Steps.FULL),
            slowest = o.optDouble("slowest", 1.0),
            fastest = o.optDouble("fastest", 1 / 1000.0),
            extras = o.optJSONArray("extras")?.let { a -> (0 until a.length()).map { a.getDouble(it) } } ?: emptyList(),
            lenses = o.optJSONArray("lenses")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
        )
    }
}

/** Perfil de objetivo: apertura máxima, mínima y escala del anillo. */
data class LensProfile(
    val name: String,
    val maxAperture: Double = 2.0,
    val minAperture: Double = 16.0,
    val steps: Steps = Steps.FULL,
) {
    /** Aperturas de la más abierta a la más cerrada; incluye la máxima aunque no caiga en la escala (p. ej. f/1.8). */
    fun apertures(): List<Double> {
        val scale = Exposure.apertureScale(steps).filter { it >= maxAperture * 0.98 && it <= minAperture * 1.02 }
        return (listOf(maxAperture) + scale).distinctBy { Math.round(it * 10) }
            .filter { it == maxAperture || abs(it - maxAperture) > 0.05 }.sorted()
    }

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("max", maxAperture).put("min", minAperture).put("steps", steps.name)

    companion object {
        fun fromJson(o: JSONObject) = LensProfile(
            name = o.getString("name"),
            maxAperture = o.optDouble("max", 2.0),
            minAperture = o.optDouble("min", 16.0),
            steps = runCatching { Steps.valueOf(o.optString("steps")) }.getOrDefault(Steps.FULL),
        )
    }
}
