package app.carrete.util

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Escala de pasos de un dial de velocidades o de diafragmas. */
enum class Steps(private val es: String) {
    FULL("Enteros"), HALF("Medios"), THIRD("Tercios");

    val label: String get() = app.carrete.tr(es)
}

object Exposure {
    /** Aperturas en tercios de paso. */
    val APERTURES = listOf(
        1.0, 1.1, 1.2, 1.4, 1.6, 1.8, 2.0, 2.2, 2.5, 2.8, 3.2, 3.5, 4.0, 4.5, 5.0, 5.6, 6.3, 7.1,
        8.0, 9.0, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 20.0, 22.0, 25.0, 29.0, 32.0, 45.0, 64.0,
    )

    /** Velocidades de pasos completos, como en el dial de la mayoría de cámaras. */
    val SHUTTERS = listOf(
        1 / 8000.0, 1 / 4000.0, 1 / 2000.0, 1 / 1000.0, 1 / 500.0, 1 / 250.0, 1 / 125.0, 1 / 60.0,
        1 / 30.0, 1 / 15.0, 1 / 8.0, 1 / 4.0, 1 / 2.0, 1.0, 2.0, 4.0, 8.0, 15.0, 30.0, 60.0, 120.0, 240.0,
    )

    /** Velocidades nominales por escala, de la más lenta a la más rápida. */
    val SHUTTER_FULL = listOf(
        30.0, 15.0, 8.0, 4.0, 2.0, 1.0, 1 / 2.0, 1 / 4.0, 1 / 8.0, 1 / 15.0, 1 / 30.0, 1 / 60.0, 1 / 125.0,
        1 / 250.0, 1 / 500.0, 1 / 1000.0, 1 / 2000.0, 1 / 4000.0, 1 / 8000.0,
    )
    val SHUTTER_HALF = listOf(
        30.0, 20.0, 15.0, 10.0, 8.0, 6.0, 4.0, 3.0, 2.0, 1.5, 1.0, 0.7, 1 / 2.0, 1 / 3.0, 1 / 4.0, 1 / 6.0, 1 / 8.0,
        1 / 10.0, 1 / 15.0, 1 / 20.0, 1 / 30.0, 1 / 45.0, 1 / 60.0, 1 / 90.0, 1 / 125.0, 1 / 180.0, 1 / 250.0,
        1 / 350.0, 1 / 500.0, 1 / 750.0, 1 / 1000.0, 1 / 1500.0, 1 / 2000.0, 1 / 3000.0, 1 / 4000.0, 1 / 6000.0, 1 / 8000.0,
    )
    val SHUTTER_THIRD = listOf(
        30.0, 25.0, 20.0, 15.0, 13.0, 10.0, 8.0, 6.0, 5.0, 4.0, 3.2, 2.5, 2.0, 1.6, 1.3, 1.0, 0.8, 0.6, 0.5, 0.4,
        1 / 3.0, 1 / 4.0, 1 / 5.0, 1 / 6.0, 1 / 8.0, 1 / 10.0, 1 / 13.0, 1 / 15.0, 1 / 20.0, 1 / 25.0, 1 / 30.0,
        1 / 40.0, 1 / 50.0, 1 / 60.0, 1 / 80.0, 1 / 100.0, 1 / 125.0, 1 / 160.0, 1 / 200.0, 1 / 250.0, 1 / 320.0,
        1 / 400.0, 1 / 500.0, 1 / 640.0, 1 / 800.0, 1 / 1000.0, 1 / 1250.0, 1 / 1600.0, 1 / 2000.0, 1 / 2500.0,
        1 / 3200.0, 1 / 4000.0, 1 / 5000.0, 1 / 6400.0, 1 / 8000.0,
    )

    /** Aperturas nominales por escala, de la más abierta a la más cerrada. */
    val APERTURE_FULL = listOf(1.0, 1.4, 2.0, 2.8, 4.0, 5.6, 8.0, 11.0, 16.0, 22.0, 32.0, 45.0, 64.0)
    val APERTURE_HALF = listOf(
        1.0, 1.2, 1.4, 1.7, 2.0, 2.4, 2.8, 3.3, 4.0, 4.8, 5.6, 6.7, 8.0, 9.5, 11.0, 13.0, 16.0, 19.0, 22.0,
        27.0, 32.0, 38.0, 45.0, 54.0, 64.0,
    )

    fun shutterScale(steps: Steps) = when (steps) { Steps.FULL -> SHUTTER_FULL; Steps.HALF -> SHUTTER_HALF; Steps.THIRD -> SHUTTER_THIRD }
    fun apertureScale(steps: Steps) = when (steps) { Steps.FULL -> APERTURE_FULL; Steps.HALF -> APERTURE_HALF; Steps.THIRD -> APERTURES }

    /** «1/400», «2», «0.7"» → segundos; null si no se entiende. */
    fun parseShutter(t: String): Double? {
        val x = t.trim().removeSuffix("\"").removeSuffix("s").trim().replace(',', '.')
        if (x.isEmpty()) return null
        return if (x.startsWith("1/")) x.drop(2).toDoubleOrNull()?.takeIf { it > 0 }?.let { 1 / it } else x.toDoubleOrNull()?.takeIf { it > 0 }
    }

    val ISOS = listOf(
        6, 12, 25, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 3200, 6400,
    )

    /** EV a ISO 100 a partir de los valores de exposición que eligió el autoexposímetro del móvil. */
    fun ev100(aperture: Double, seconds: Double, iso: Double): Double =
        log2(aperture * aperture / seconds) - log2(iso / 100.0)

    /** EV a ISO 100 a partir de iluminancia (fotómetro de luz incidente, C = 250). */
    fun ev100FromLux(lux: Float): Double = log2(lux.coerceAtLeast(0.01f) / 2.5)

    fun evAt(ev100: Double, iso: Int): Double = ev100 + log2(iso / 100.0)

    fun shutterFor(ev100: Double, iso: Int, aperture: Double): Double =
        aperture * aperture / 2.0.pow(evAt(ev100, iso))

    fun apertureFor(ev100: Double, iso: Int, seconds: Double): Double =
        sqrt(seconds * 2.0.pow(evAt(ev100, iso)))

    fun <T : Number> nearestIndex(list: List<T>, value: Double): Int =
        list.indices.minByOrNull { abs(ln(list[it].toDouble()) - ln(value)) } ?: 0

    fun formatShutter(s: Double): String = when {
        s >= 1.0 -> if (abs(s - s.roundToInt()) < 0.05) "${s.roundToInt()}\"" else String.format(Locale.US, "%.1f\"", s)
        s >= 0.3 -> String.format(Locale.US, "%.1f\"", s)
        else -> "1/${(1 / s).roundToInt()}"
    }

    /** Para EXIF / exiftool: "1/250" o "2". */
    fun shutterExif(s: Double): String =
        if (s >= 0.3) String.format(Locale.US, "%.1f", s).removeSuffix(".0") else "1/${(1 / s).roundToInt()}"

    fun formatAperture(n: Double): String =
        "f/" + if (n < 10) String.format(Locale.US, "%.1f", n).removeSuffix(".0") else n.roundToInt().toString()

    fun apertureExif(n: Double): String = String.format(Locale.US, "%.1f", n)

    fun formatEv(ev: Double): String = String.format(Locale.US, "%.1f", ev)
}

object Sun {
    /** Amanecer y atardecer (algoritmo NOAA simplificado, precisión ~1–2 min). */
    fun times(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): Pair<LocalTime?, LocalTime?> {
        val g = 2 * PI / 365.0 * (date.dayOfYear - 1)
        val eq = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) -
            0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val latR = Math.toRadians(lat)
        val cosH = cos(Math.toRadians(90.833)) / (cos(latR) * cos(decl)) - tan(latR) * tan(decl)
        if (cosH > 1 || cosH < -1) return null to null
        val h = Math.toDegrees(acos(cosH))
        val rise = 720 - 4 * (lon + h) - eq
        val set = 720 - 4 * (lon - h) - eq
        val midnight = date.atStartOfDay(ZoneOffset.UTC)
        fun at(min: Double) = midnight.plusSeconds((min * 60).roundToLong())
            .withZoneSameInstant(zone).toLocalTime()
        return at(rise) to at(set)
    }
}
