package app.carrete.ui

import app.carrete.tr
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.carrete.data.FilmKind

/** Estilos visuales de la app. */
/** Estilos de la app. Los nombres internos (RAMS, SPOT) se guardan en ajustes: no cambiarlos. */
enum class Look(private val es: String) {
    /** Claro y funcional (o su versión oscura): teclas de casete, visor oscuro y dial de aluminio. */
    RAMS("Aluminio"),
    /** Plástico negro mate, LCD amarillo, teclas planas y acento naranja, como un fotómetro de mano de los 80. */
    SPOT("Baquelita");

    val label: String get() = app.carrete.tr(es)
}

enum class RamsMode(private val es: String) {
    AUTO("Automático"), LIGHT("Claro"), DARK("Oscuro");

    val label: String get() = app.carrete.tr(es)
}

/** Paleta: cada color depende del estilo activo; al cambiar [look] toda la interfaz se recompone. */
object Pal {
    var look by mutableStateOf(Look.RAMS)
    val spot: Boolean get() = look == Look.SPOT
    val rams: Boolean get() = look == Look.RAMS
    /** Modo del Rams: automático (sigue al sistema), claro u oscuro. */
    var ramsMode by mutableStateOf(RamsMode.AUTO)
    /** Si el sistema está en modo oscuro (se fija al crear la actividad). */
    var systemDark by mutableStateOf(false)
    /** Rams oscuro activo. */
    val night: Boolean get() = rams && (ramsMode == RamsMode.DARK || (ramsMode == RamsMode.AUTO && systemDark))

    internal fun c(spotmeter: Long, rams: Long, ramsNight: Long) =
        Color(when (look) { Look.SPOT -> spotmeter; Look.RAMS -> if (night) ramsNight else rams })

    /** Color del cuerpo (fondo general). */
    val Body get() = c(0xFF1B1C1E, 0xFFDCD9D2, 0xFF1E1E1D)
    val Lcd get() = c(0xFFDDB94B, 0xFF2C2C2A, 0xFF121211)
    val LcdDeep get() = c(0xFFC49A2A, 0xFF232321, 0xFF0C0C0B)
    val LcdInk get() = c(0xFF2A2310, 0xFFE9E6DF, 0xFFE4E1DA)
    val Paper get() = c(0xFFD8D8D1, 0xFFFAF9F6, 0xFFEAE7E0)
    val PaperInk get() = c(0xFF1B1B1A, 0xFF2A2A28, 0xFFE6E3DC)
    val PaperMuted get() = c(0xFF74746D, 0xFF8B887F, 0xFF8E8B84)
    val Red get() = c(0xFFC93A30, 0xFFC8402A, 0xFFD24A33)
    val RedDeep get() = c(0xFF8A2A1E, 0xFFB5381F, 0xFFB5381F)
    /** Color de acento: naranja. */
    val Gold get() = c(0xFFF28A2E, 0xFFE0552B, 0xFFE8612F)
    val Slate get() = c(0xFF222326, 0xFFE9E7E1, 0xFF262625)
    val SlateHi get() = c(0xFF2F3134, 0xFFD0CDC6, 0xFF353533)
    val Text get() = c(0xFFF1F1EE, 0xFF2A2A28, 0xFFE6E3DC)
    val TextMuted get() = c(0xFF8C8D90, 0xFF7D7A73, 0xFF8C8982)
    val Key get() = c(0xFF3A3B3E, 0xFFE3E0DA, 0xFF3A3A38)
    val KeyDeep get() = c(0xFF222326, 0xFFCDCAC3, 0xFF2B2B29)
    /** Fondo de tarjetas de marcas y notas (oscuro en Rams oscuro; [Paper] queda como texto claro sobre foto). */
    val Card get() = if (night) Color(0xFF2B2B29) else Paper
    /** Extremos del degradado de las teclas Rams. */
    val KeyHi get() = if (night) Color(0xFF454543) else Color(0xFFEEECE7)
    val KeyLo get() = if (night) Color(0xFF31312F) else Color(0xFFD5D2CB)
    /** Líneas divisorias finas. */
    val Hairline get() = if (rams && !night) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.08f)
}

/** Radio común de esquinas para visores, pantallas, ruedas y barras de teclas. */
val WindowCorner = androidx.compose.ui.unit.Dp(8f)

/** Tipografía de los números del LCD: más «de instrumento» en el estilo Spotmeter. */
val LcdStyle: TextStyle
    get() = if (Pal.spot) TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    else TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light)

val LabelStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 3.sp)
val DisplayStyle: TextStyle
    get() = if (Pal.rams) TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    else TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black)

/**
 * Color de cada tipo de película, a juego con el estilo: en Aluminio, los tonos mates de un
 * equipo de alta fidelidad; en Baquelita, colores serigrafiados sobre plástico negro.
 */
val FilmKind.accent: Color
    get() = when (this) {
        FilmKind.BW -> Pal.c(0xFFE6E4DC, 0xFF3A3A37, 0xFFCFCBC2)      // blanco serigrafía · grafito · gris claro
        FilmKind.COLOR -> Pal.c(0xFFF28A2E, 0xFFE0552B, 0xFFE8612F)   // naranja de acento
        FilmKind.SLIDE -> Pal.c(0xFF5DB4C2, 0xFF2F6A96, 0xFF5B93C2)   // cian · azul acero
        FilmKind.CINE -> Pal.c(0xFFD94A3F, 0xFF4F7D5B, 0xFF6FA27C)    // rojo · verde
    }

/** Tinta legible sobre [accent]. */
val FilmKind.onAccent: Color
    get() = if (accent.luminance() > 0.45f) Color(0xFF1B1B1A) else Color(0xFFFAF9F6)

/** Fondo de las fichas de carrete. */
val Pal.tile: Color get() = if (spot) Color(0xFF2A2B2E) else Card

@Composable
fun CarreteTheme(content: @Composable () -> Unit) {
    val scheme = if (Pal.rams && !Pal.night) {
        lightColorScheme(
            primary = Pal.Gold, onPrimary = Color.White, secondary = Pal.Red,
            background = Pal.Body, onBackground = Pal.Text,
            surface = Pal.Slate, onSurface = Pal.Text,
            surfaceContainerHigh = Pal.Slate, onSurfaceVariant = Pal.TextMuted,
        )
    } else {
        darkColorScheme(
            primary = Pal.Gold, onPrimary = Color.Black, secondary = Pal.Red,
            background = Pal.Body, onBackground = Pal.Text,
            surface = Pal.SlateHi, onSurface = Pal.Text,
            surfaceContainerHigh = Pal.SlateHi, onSurfaceVariant = Pal.TextMuted,
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
