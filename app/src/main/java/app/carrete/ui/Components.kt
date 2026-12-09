@file:OptIn(ExperimentalFoundationApi::class)

package app.carrete.ui

import app.carrete.data.FilmKind
import app.carrete.I18n
import app.carrete.tr
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.carrete.data.Mark
import app.carrete.data.label
import app.carrete.data.MarkType
import app.carrete.data.Roll
import app.carrete.data.loadedDate
import app.carrete.data.filmKind
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import androidx.compose.ui.graphics.Canvas as GCanvas

// ---------- Texturas ----------

/** Textura de grano procedural (cuero, cartón, LCD) que se repite en mosaico. */
@Composable
fun rememberGrain(seed: Int = 1, count: Int = 2600, light: Float = 0.07f, dark: Float = 0.2f, size: Int = 160): Brush =
    remember(seed, count, light, dark, size) {
        val bmp = ImageBitmap(size, size)
        val c = GCanvas(bmp)
        val rnd = Random(seed)
        val p = Paint()
        val s = size.toFloat()
        repeat(count) {
            val x = rnd.nextFloat() * s
            val y = rnd.nextFloat() * s
            val r = 0.5f + rnd.nextFloat() * 1.7f
            p.color = if (rnd.nextBoolean()) Color.White.copy(alpha = rnd.nextFloat() * light)
            else Color.Black.copy(alpha = rnd.nextFloat() * dark)
            for (dx in -1..1) for (dy in -1..1) c.drawCircle(Offset(x + dx * s, y + dy * s), r, p)
        }
        ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
    }

val hhmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val dayFmt: DateTimeFormatter get() = DateTimeFormatter.ofPattern("d MMM", I18n.locale)
fun Long.local() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

/** Textura de plástico mate: grano muy fino y uniforme. */
@Composable
fun rememberPlastic(): Brush = rememberGrain(seed = 5, count = 7000, light = 0.035f, dark = 0.09f, size = 128)

// ---------- Fondos de pantalla ----------

@Composable
fun BodyScreen(content: @Composable BoxScope.() -> Unit) {
    val plastic = rememberPlastic()
    Box(
        Modifier
            .fillMaxSize()
            .background(Pal.Body)
            .then(if (Pal.spot) Modifier.background(plastic) else Modifier)
            .drawBehind {
                if (Pal.rams) {
                    // superficie lisa, apenas una luz cenital
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Pal.night) 0.04f else 0.25f), Color.Transparent)))
                } else {
                    // plástico mate: luz suave desde arriba
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent, Color.Black.copy(alpha = 0.25f))))
                }
            }
            .systemBarsPadding()
            .imePadding(),
        content = content,
    )
}

/** Hoja oscura con cabecera (volver · título · acción), como las vistas de lista. */
@Composable
fun SheetScreen(
    title: String,
    onBack: (() -> Unit)?,
    action: Pair<String, () -> Unit>? = null,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val plastic = rememberPlastic()
    val texture = if (Pal.spot) Modifier.background(plastic) else Modifier
    val corner = if (Pal.spot) 14.dp else 18.dp
    Box(Modifier.fillMaxSize().background(Pal.Body).then(texture).systemBarsPadding().imePadding()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
                .background(Pal.Slate)
                .then(texture)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.widthIn(min = 64.dp)) {
                    if (onBack != null) {
                        if (Pal.rams) TransportBar(listOf(TransportKey(tr("Volver"), null, onBack)), Modifier.width(84.dp), height = 44.dp)
                        else BlackKey("‹", onBack, labelSize = 22)
                    }
                }
                Text(
                    title, Modifier.weight(1f).padding(horizontal = 8.dp), color = Pal.TextMuted, textAlign = TextAlign.Center,
                    style = LabelStyle.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.widthIn(min = 64.dp), contentAlignment = Alignment.CenterEnd) {
                    if (action != null) {
                        if (Pal.rams) TransportBar(listOf(TransportKey(action.first.removePrefix("+ "), null, action.second, accent = true)), Modifier.width(112.dp), height = 44.dp)
                        else BlackKey(action.first, action.second, accent = Pal.Gold)
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), content = content)
            if (bottomBar != null) Column(Modifier.fillMaxWidth().padding(16.dp), content = bottomBar)
        }
    }
}

// ---------- Botones ----------

@Composable
fun BlackKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Pal.Text,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    labelSize: Int = 13,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val spot = Pal.spot
    val rams = Pal.rams
    // En Spotmeter la tecla de acento es naranja con texto oscuro, como la tecla ASA/TIME.
    val filled = spot && accent == Pal.Gold
    // En Rams la acción principal es una tecla oscura con texto claro; el resto, teclas gris claro.
    val dark = rams && accent == Pal.Gold
    val shape = RoundedCornerShape(if (spot) 6.dp else 12.dp)
    val base = when {
        filled -> Color(0xFF241A0E)
        dark -> Pal.Body
        else -> accent
    }
    val tint = if (enabled) base else base.copy(alpha = 0.35f)
    val face = when {
        // en Rams oscuro la tecla principal se invierte: clara con texto oscuro
        dark && Pal.night && pressed -> listOf(Color(0xFFC9C6BF), Color(0xFFC9C6BF))
        dark && Pal.night -> listOf(Color(0xFFE6E3DC), Color(0xFFD6D3CC))
        dark && pressed -> listOf(Color(0xFF1C1C1A), Color(0xFF1C1C1A))
        dark -> listOf(Color(0xFF2E2E2C), Color(0xFF2A2A28))
        rams && pressed -> listOf(Pal.KeyDeep, Pal.KeyDeep)
        rams -> listOf(Pal.Key, Pal.KeyLo)
        filled && pressed -> listOf(Color(0xFFD06A12), Color(0xFFE88530))
        filled -> listOf(Color(0xFFF7A14A), Color(0xFFE07818))
        pressed -> listOf(Color(0xFF1C1D20), Color(0xFF2C2D30))
        else -> listOf(Color(0xFF3A3B3F), Color(0xFF242528))
    }
    Box(
        modifier
            .heightIn(min = if (spot) 42.dp else 46.dp)
            .shadow(if (pressed || rams) 0.dp else 3.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(if (enabled || !filled) face else listOf(Color(0xFF5A4A3A), Color(0xFF4A3C2E))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.03f))), shape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                if (label.isNotEmpty()) Spacer(Modifier.width(8.dp))
            }
            if (label.isNotEmpty()) {
                Text(
                    if (rams) label.lowercase() else label.uppercase(), color = tint, textAlign = TextAlign.Center, softWrap = false, maxLines = 1,
                    style = if (rams) TextStyle(fontSize = (labelSize + 1).sp, fontWeight = FontWeight.Medium)
                    else LabelStyle.copy(fontSize = labelSize.sp, letterSpacing = 2.sp),
                )
            }
        }
    }
}

/** Tecla gris grande con icono, como las de una cámara. */
@Composable
fun HardKey(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 78.dp,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val tint = Pal.Text.copy(alpha = if (enabled) 0.88f else 0.3f)
    if (Pal.rams) {
        // Tecla gris claro, rótulo en minúscula alineado a la izquierda.
        val keyShape = RoundedCornerShape(7.dp)
        // Baquelita: superficie lisa y algo brillante, con un moteado muy suave y un reflejo arriba.
        val mottle = rememberGrain(seed = 41, count = 700, light = 0.035f, dark = 0.03f, size = 192)
        Box(
            modifier
                .height(height)
                .graphicsLayer { val sc = if (pressed) 0.98f else 1f; scaleX = sc; scaleY = sc }
                .shadow(if (pressed) 0.dp else 2.dp, keyShape)
                .clip(keyShape)
                .background(Brush.verticalGradient(if (pressed) listOf(Pal.KeyDeep, Pal.Key) else listOf(Pal.KeyHi, Pal.Key, Pal.KeyLo)))
                .background(mottle)
                .drawBehind {
                    if (!pressed) {
                        // reflejo brillante en la mitad superior
                        drawRoundRect(
                            Brush.verticalGradient(0f to Color.White.copy(alpha = if (Pal.night) 0.10f else 0.55f), 1f to Color.White.copy(alpha = 0f), endY = size.height * 0.5f),
                            topLeft = Offset(size.width * 0.04f, size.height * 0.06f),
                            size = Size(size.width * 0.92f, size.height * 0.42f),
                            cornerRadius = CornerRadius(5.dp.toPx()),
                        )
                    }
                    // sombra interior en el borde inferior
                    drawRect(Brush.verticalGradient(0.8f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.08f)))
                }
                .border(1.dp, Brush.verticalGradient(if (Pal.night) listOf(Color.White.copy(alpha = 0.14f), Color(0xFF161615)) else listOf(Color.White.copy(alpha = 0.9f), Color(0xFFB8B5AE))), keyShape)
                .combinedClickable(interactionSource = src, indication = null, enabled = enabled, onLongClick = onLongClick, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (icon != null) Icon(icon, null, tint = tint.copy(alpha = tint.alpha * 0.6f), modifier = Modifier.size(18.dp).align(Alignment.TopEnd))
            Text(label.lowercase(), color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
        return
    }
    // Spotmeter: tecla plana con la etiqueta impresa encima, como en los fotómetros de mano.
    val keyShape = RoundedCornerShape(6.dp)
    Column(modifier.height(height), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(label, color = tint, style = LabelStyle.copy(fontSize = 12.sp, letterSpacing = 1.5.sp), maxLines = 1, softWrap = false)
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .graphicsLayer { val s = if (pressed) 0.97f else 1f; scaleX = s; scaleY = s }
                .shadow(if (pressed) 1.dp else 4.dp, keyShape)
                .clip(keyShape)
                .background(Brush.verticalGradient(if (pressed) listOf(Color(0xFF1B1C1F), Color(0xFF2B2C2F)) else listOf(Color(0xFF3B3C40), Color(0xFF222326))))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.6f))), keyShape)
                .combinedClickable(interactionSource = src, indication = null, enabled = enabled, onLongClick = onLongClick, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Icon(icon, null, tint = tint.copy(alpha = tint.alpha * 0.75f), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun MarkButton(onClick: () -> Unit, onLongClick: () -> Unit, enabled: Boolean, size: Dp = 156.dp) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    if (Pal.rams) {
        // Dial de aluminio: anillo oscuro, filo naranja y un reflejo suave. Sin rótulo: la forma ya lo dice.
        Box(
            Modifier.size(size).clip(CircleShape).background(if (Pal.night) Color(0xFF0E0E0D) else Color(0xFF2A2A28)).padding(size * 0.06f)
                .semantics { contentDescription = tr("Disparar") },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(if (enabled) Pal.Gold else Pal.TextMuted)
                    .padding(3.dp)
                    .graphicsLayer { val s = if (pressed) 0.97f else 1f; scaleX = s; scaleY = s }
                    .clip(CircleShape)
                    .drawBehind {
                        drawCircle(Brush.radialGradient(if (Pal.night) listOf(Color(0xFFCDCDCA), Color(0xFFAAAAA6), Color(0xFF8E8E8A)) else listOf(Color(0xFFE4E4E1), Color(0xFFC4C4C0), Color(0xFFA9A9A5)), center = Offset(this.size.width * 0.4f, this.size.height * 0.35f), radius = this.size.width * 0.75f))
                        // anillos concéntricos del cepillado
                        var r = this.size.width * 0.48f
                        while (r > this.size.width * 0.1f) {
                            drawCircle(Color.Black.copy(alpha = 0.035f), radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                            r -= 3.5f
                        }
                        // reflejo arriba a la izquierda
                        if (!pressed) {
                            val w = this.size.width
                            drawOval(
                                Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = if (Pal.night) 0.30f else 0.55f), Color.White.copy(alpha = 0f)),
                                    center = Offset(w * 0.36f, w * 0.24f), radius = w * 0.26f,
                                ),
                                topLeft = Offset(w * 0.12f, w * 0.08f), size = Size(w * 0.48f, w * 0.32f),
                            )
                        }
                        // sombra en la parte baja, para que parezca convexo
                        drawCircle(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.10f)))
                    }
                    .combinedClickable(interactionSource = src, indication = null, onLongClick = onLongClick, onClick = onClick),
            )
        }
        return
    }
    // Spotmeter: botón redondo de plástico negro con el rótulo impreso.
    val colors = if (enabled) listOf(Color(0xFF3A3B3E), Color(0xFF1E1F21), Color(0xFF111213))
    else listOf(Color(0xFF6A6A6A), Color(0xFF444444), Color(0xFF262626))
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF0C0C0D), Color(0xFF26272A))))
            .padding(size * 0.12f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { val s = if (pressed) 0.96f else 1f; scaleX = s; scaleY = s }
                .shadow(if (pressed) 2.dp else 16.dp, CircleShape)
                .clip(CircleShape)
                .drawBehind {
                    drawCircle(Brush.radialGradient(colors, center = Offset(this.size.width * 0.38f, this.size.height * 0.3f), radius = this.size.width * 0.8f))
                }
                .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.4f))), CircleShape)
                .combinedClickable(interactionSource = src, indication = null, onLongClick = onLongClick, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Place, null, tint = if (enabled) Pal.Gold else Pal.Paper, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                Text(tr("DISPARAR"), color = Pal.Text, style = LabelStyle.copy(fontSize = 15.sp))
            }
        }
    }
}

// ---------- Pantalla LCD ----------

@Composable
fun LcdPanel(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val grain = rememberGrain(seed = 11, count = 4200, light = 0.06f, dark = 0.10f)
    if (Pal.rams) {
        // Visor oscuro y plano, sin marco ni textura.
        Column(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(WindowCorner))
                .background(Pal.Lcd)
                .combinedClickable(onLongClick = onLongClick, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        return
    }
    // Spotmeter: ventana rectangular empotrada en el cuerpo, sin marco grueso.
    val outer = RoundedCornerShape(8.dp)
    val inner = RoundedCornerShape(3.dp)
    Box(
        modifier
            .shadow(2.dp, outer)
            .clip(outer)
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0B0C), Color(0xFF1A1B1D))))
            .border(1.dp, Color.White.copy(alpha = 0.05f), outer)
            .padding(6.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(inner)
                .background(Brush.verticalGradient(listOf(Pal.Lcd, Pal.LcdDeep)))
                .background(grain)
                .drawWithContent {
                    drawContent()
                    // sombra interior del cristal
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.14f to Color.Transparent))
                    drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.22f), 0.06f to Color.Transparent, 0.94f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.18f)))
                }
                .combinedClickable(onLongClick = onLongClick, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

// ---------- Listas ----------

@Composable
fun SectionLabel(text: String, trailing: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (Pal.rams) text.lowercase() else text.uppercase(), color = Pal.TextMuted,
                style = if (Pal.rams) TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium) else LabelStyle,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) Text(trailing, color = Pal.TextMuted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Pal.Hairline)
    }
}

/** Ficha neutra con una franja del color del tipo de película (ver [accent]). */
@Composable
fun FilmTile(kind: FilmKind, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(WindowCorner)
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .shadow(if (Pal.spot) 3.dp else 1.dp, shape)
            .clip(shape)
            .background(Pal.tile)
            .then(if (Pal.spot) Modifier.border(1.dp, Color.White.copy(alpha = 0.06f), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(8.dp).fillMaxHeight().background(kind.accent))
        content()
    }
}

@Composable
fun RollCard(roll: Roll, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier, tag: String? = null) {
    val kind = roll.filmKind
    // Se reconoce por película + cámara (izquierda, grandes); número y fecha quedan a la derecha, discretos.
    FilmTile(kind, modifier, onClick) {
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(roll.stock, color = Pal.Text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(roll.label, color = Pal.TextMuted, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1)
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(roll.camera.ifBlank { "—" }, color = Pal.Text, fontWeight = FontWeight.Normal, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                if (tag != null) {
                    Text(tag, color = kind.accent, style = LabelStyle.copy(fontSize = 10.sp, letterSpacing = 1.5.sp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(roll.loadedDate, color = Pal.TextMuted, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.5.sp, maxLines = 1)
            }
        }
        // Separador fino y contador «hechas/total», alineado en todas las fichas.
        Box(Modifier.padding(vertical = 14.dp).width(1.dp).fillMaxHeight().background(Pal.TextMuted.copy(alpha = 0.25f)))
        Row(Modifier.width(76.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.Center) {
            Text("$count", color = kind.accent, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, modifier = Modifier.alignByBaseline())
            Text("/${roll.exposures}", color = Pal.TextMuted, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
    }
}

@Composable
fun MarkCard(mark: Mark, onClick: (() -> Unit)?, onLongClick: (() -> Unit)? = null) {
    val title = when (mark.type) {
        MarkType.LOADED -> mark.note.ifBlank { tr("Cargado") }
        MarkType.REWOUND -> mark.note.ifBlank { tr("Rebobinado") }
        MarkType.NOTE -> mark.note.ifBlank { tr("Nota") }
        MarkType.SHOT -> mark.note.ifBlank { tr("Marca") }
    }
    val detail = buildList {
        add(mark.timestamp.local().format(hhmm))
        add(mark.timestamp.local().format(dayFmt))
        if (mark.type == MarkType.SHOT) {
            mark.aperture?.let { add(app.carrete.util.Exposure.formatAperture(it)) }
            mark.shutter?.let { add(app.carrete.util.Exposure.formatShutter(it)) }
        }
        if (mark.type == MarkType.NOTE) add("nota")
        if (mark.lat == null) add(tr("sin GPS"))
    }.joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(WindowCorner))
            .background(Pal.Card)
            .then(if (onClick != null || onLongClick != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick ?: {}) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(if (mark.type == MarkType.SHOT) Pal.Red else Pal.PaperMuted))
        Column(Modifier.width(62.dp).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("NO."), color = Pal.PaperMuted, style = LabelStyle.copy(fontSize = 10.sp, letterSpacing = 1.5.sp))
            Text(mark.frame?.toString() ?: "—", color = Pal.PaperInk, style = DisplayStyle, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(title, color = Pal.PaperInk, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Pal.PaperMuted, fontSize = 12.sp)
        }
        if (mark.photoPath != null) {
            AsyncImage(
                model = File(mark.photoPath), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.padding(8.dp).size(48.dp).clip(RoundedCornerShape(4.dp)),
            )
        }
        if (onClick != null) Text("›", color = Pal.PaperMuted, fontSize = 22.sp, modifier = Modifier.padding(end = 12.dp, start = 4.dp))
    }
}

@Composable
fun InfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label.uppercase(), color = Pal.Text, style = LabelStyle.copy(fontSize = 14.sp, letterSpacing = 1.sp), modifier = Modifier.weight(1f))
            Text(
                value.ifBlank { "—" } + if (onClick != null) " ›" else "",
                color = Pal.Gold, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                modifier = Modifier.weight(1.3f),
            )
        }
        HorizontalDivider(color = Pal.Hairline)
    }
}

// ---------- Entradas ----------

@Composable
fun CarreteField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    lines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp),
        label = { Text(label) },
        singleLine = lines == 1,
        minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = KeyboardCapitalization.Sentences),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pal.Gold,
            unfocusedBorderColor = Pal.TextMuted.copy(alpha = 0.4f),
            focusedLabelColor = Pal.Gold,
            unfocusedLabelColor = Pal.TextMuted,
            focusedTextColor = Pal.Text,
            unfocusedTextColor = Pal.Text,
            cursorColor = Pal.Gold,
        ),
    )
}

@Composable
fun ChipRow(options: List<String>, selected: String?, onPick: (String) -> Unit) {
    if (options.isEmpty()) return
    if (Pal.rams) {
        // Teclas sueltas como las de la pantalla principal; la elegida queda «enclavada» (hundida, con piloto naranja).
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 3.dp, horizontal = 1.dp),
            modifier = Modifier.padding(bottom = 9.dp),
        ) {
            items(options) { o -> LatchKey(o, o == selected) { onPick(o) } }
        }
        return
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        items(options) { o ->
            val sel = o == selected
            Text(
                o,
                color = if (sel) Color.Black else Pal.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) Pal.Gold else Pal.SlateHi)
                    .clickable { onPick(o) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

// ---------- Película ----------

@Composable
fun FilmStrip(modifier: Modifier = Modifier, aspect: Float = 1.5f, caption: @Composable RowScope.() -> Unit, content: @Composable BoxScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(WindowCorner)).background(Color(0xFF0E0E0E))) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspect).clipToBounds().background(Color.Black), content = content)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, content = caption)
    }
}

@Composable
fun Wordmark() {
    if (Pal.rams) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("carrete", color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(10.dp).clip(CircleShape).background(Pal.Gold))
        }
        return
    }
    // Spotmeter: rótulo serigrafiado en blanco, como los del cuerpo de un fotómetro.
    Text("CARRETE", color = Pal.Text, style = LabelStyle, fontSize = 22.sp, letterSpacing = 8.sp)
}

// ---------- Diálogos ----------

@Composable
fun TextDialog(
    title: String,
    initial: String,
    keyboard: KeyboardType = KeyboardType.Text,
    lines: Int = 1,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { CarreteField("", text, { text = it }, keyboard = keyboard, lines = lines) },
        confirmButton = { TextButton(onClick = { onSave(text.trim()); onDismiss() }) { Text(tr("GUARDAR")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) } },
    )
}


/** Mover este fotograma y todos los siguientes un número arriba o abajo. */
@Composable
fun ShiftFramesDialog(frame: Int, canDown: Boolean, onDismiss: () -> Unit, onShift: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Correr fotogramas desde el %s", frame)) },
        text = {
            Text(
                tr("+1: te saltaste una foto antes de esta. El %1\$s pasa a ser el %2\$s, y así todos los siguientes. El hueco se rellena al exportar con la hora y el lugar del disparo anterior.", frame, frame + 1) +
                    "\n\n" + tr("−1: anotaste un disparo de más. El %1\$s pasa a ser el %2\$s, y así todos los siguientes.", frame, frame - 1) +
                    if (canDown) "" else "\n\n" + tr("(−1 no es posible: el fotograma %s ya tiene marca.)", frame - 1)
            )
        },
        confirmButton = { TextButton(onClick = { onShift(1); onDismiss() }) { Text("+1") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(tr("CANCELAR")) }
                TextButton(onClick = { onShift(-1); onDismiss() }, enabled = canDown) { Text("−1") }
            }
        },
    )
}

/** Tecla de la barra de transporte (como las de un casete). */
/** [accent]: tecla principal, con piloto naranja junto al rótulo. */
data class TransportKey(val label: String, val icon: ImageVector?, val onClick: () -> Unit, val enabled: Boolean = true, val weight: Float = 1f, val accent: Boolean = false, val latched: Boolean = false)

/** Barra de teclas juntas, separadas por una ranura fina, con símbolo y rótulo pequeño. */
@Composable
fun TransportBar(keys: List<TransportKey>, modifier: Modifier = Modifier, height: Dp = 66.dp) {
    if (Pal.spot) {
        // Spotmeter: teclas negras sueltas, como las de la pantalla principal.
        Row(modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.forEach { k -> SpotKeyView(k, Modifier.weight(k.weight).fillMaxHeight()) }
        }
        return
    }
    val outer = RoundedCornerShape(WindowCorner)
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .shadow(2.dp, outer)
            .clip(outer)
            .background(if (Pal.night) Color(0xFF121211) else Color(0xFFB3B0A9))
            .padding(1.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        keys.forEachIndexed { i, k ->
            val l = if (i == 0) WindowCorner - 1.dp else 2.dp
            val r = if (i == keys.lastIndex) WindowCorner - 1.dp else 2.dp
            TransportKeyView(k, RoundedCornerShape(topStart = l, bottomStart = l, topEnd = r, bottomEnd = r), Modifier.weight(k.weight).fillMaxHeight())
        }
    }
}

@Composable
private fun SpotKeyView(k: TransportKey, modifier: Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed = src.collectIsPressedAsState().value || k.latched
    val shape = RoundedCornerShape(6.dp)
    val lit = k.latched || k.accent
    Box(
        modifier
            .shadow(if (pressed) 1.dp else 4.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(if (pressed) listOf(Color(0xFF1B1C1F), Color(0xFF2B2C2F)) else listOf(Color(0xFF3B3C40), Color(0xFF222326))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.6f))), shape)
            .clickable(interactionSource = src, indication = null, enabled = k.enabled, onClick = k.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (lit) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (k.enabled) Pal.Gold else Pal.TextMuted))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                k.label.uppercase(), color = Pal.Text.copy(alpha = if (!k.enabled) 0.3f else if (lit) 1f else 0.75f),
                style = LabelStyle.copy(fontSize = 12.sp, letterSpacing = 1.5.sp), maxLines = 1, softWrap = false,
            )
        }
    }
}

@Composable
private fun TransportKeyView(k: TransportKey, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed = src.collectIsPressedAsState().value || k.latched
    val ink = Pal.Text.copy(alpha = if (k.enabled) 0.78f else 0.25f)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(if (pressed) listOf(Pal.KeyDeep, Pal.Key) else listOf(Pal.KeyHi, Pal.Key, Pal.KeyLo)))
            .drawBehind {
                val lip = 5.dp.toPx()
                // filo de luz arriba y canto frontal más oscuro abajo
                if (!pressed) drawRect(Color.White.copy(alpha = if (Pal.night) 0.10f else 0.7f), size = Size(size.width, 1.dp.toPx()))
                drawRect(Color.Black.copy(alpha = if (pressed) 0.02f else 0.07f), topLeft = Offset(0f, size.height - lip), size = Size(size.width, lip))
            }
            .clickable(interactionSource = src, indication = null, enabled = k.enabled, onClick = k.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = if (pressed) 2.dp else 0.dp, bottom = 4.dp)) {
            if (k.icon != null) {
                // el símbolo baja hacia el rótulo; el rótulo se queda en su sitio
                Icon(k.icon, null, tint = ink, modifier = Modifier.size(18.dp).offset(y = 3.dp))
                Spacer(Modifier.height(3.dp))
            }
            if (k.latched) {
                // tecla enclavada: piloto naranja y rótulo a plena tinta
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Pal.Gold))
                    Spacer(Modifier.width(7.dp))
                    Text(k.label.lowercase(), color = Pal.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            } else if (k.accent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (k.enabled) Pal.Gold else Pal.TextMuted))
                    Spacer(Modifier.width(8.dp))
                    Text(k.label.lowercase(), color = Pal.Text.copy(alpha = if (k.enabled) 1f else 0.4f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            } else {
                Text(k.label.lowercase(), color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}


@Composable
internal fun LatchKey(label: String, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val down = pressed || selected
    val shape = RoundedCornerShape(WindowCorner - 1.dp)
    Row(
        Modifier
            .height(38.dp)
            .shadow(if (down) 0.dp else 1.5.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(if (down) listOf(Pal.KeyDeep, Pal.Key) else listOf(Pal.KeyHi, Pal.Key, Pal.KeyLo)))
            .drawBehind {
                val lip = 4.dp.toPx()
                if (down) {
                    // sombra interior arriba: la tecla está hundida
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.10f), 1f to Color.Transparent, endY = 5.dp.toPx()))
                } else {
                    drawRect(Color.White.copy(alpha = if (Pal.night) 0.10f else 0.7f), size = Size(size.width, 1.dp.toPx()))
                    drawRect(Color.Black.copy(alpha = 0.07f), topLeft = Offset(0f, size.height - lip), size = Size(size.width, lip))
                }
            }
            .border(1.dp, if (Pal.night) Color.Black.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.10f), shape)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(start = if (selected) 10.dp else 14.dp, end = 14.dp, top = if (down) 1.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Pal.Gold))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, color = Pal.Text.copy(alpha = if (selected) 1f else 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}


/**
 * Rueda de pulgar (estilo receptores Braun): visor con el valor y, debajo, un cilindro estriado.
 * Arrastrar a la izquierda sube, a la derecha baja; tocar la mitad izquierda/derecha resta/suma uno.
 */
@Composable
fun <T> Thumbwheel(
    title: String,
    items: List<T>,
    index: Int,
    onIndex: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    /** false = sin valor: se muestra la posición de partida atenuada y el primer toque la activa. */
    active: Boolean = true,
    onActivate: () -> Unit = {},
    /** Si se da, tocar el visor deja la rueda sin valor. */
    onClear: (() -> Unit)? = null,
) {
    val idx = index.coerceIn(0, items.lastIndex)
    val cur by rememberUpdatedState(idx)
    val cb by rememberUpdatedState(onIndex)
    val isActive by rememberUpdatedState(active)
    val activate by rememberUpdatedState(onActivate)
    val last = items.lastIndex
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val step = with(LocalDensity.current) { 14.dp.toPx() }
    var phase by remember { mutableFloatStateOf(0f) }
    fun go(v: Int) {
        val n = v.coerceIn(0, last)
        if (n != cur) { cb(n); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    }
    val night = Pal.night || !Pal.rams
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (Pal.rams) title.lowercase() else title.uppercase(), color = Pal.TextMuted,
            style = if (Pal.rams) TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium) else LabelStyle.copy(fontSize = 10.sp, letterSpacing = 1.5.sp),
            modifier = Modifier.padding(bottom = 5.dp),
        )
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(WindowCorner)).background(Pal.Lcd)
                .then(if (onClear != null && active) Modifier.clickable { onClear() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label(items[idx]), color = Pal.LcdInk.copy(alpha = if (active) 1f else 0.3f),
                style = LcdStyle, fontSize = 22.sp, maxLines = 1, softWrap = false,
            )
        }
        Spacer(Modifier.height(6.dp))
        // ranura con el canto de la rueda asomando
        Box(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(WindowCorner))
                .background(if (night) Color(0xFF0E0E0D) else Color(0xFFB3B0A9))
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(WindowCorner - 3.dp))
                .pointerInput(last) {
                    var acc = 0f
                    var v = 0
                    detectHorizontalDragGestures(onDragStart = { acc = 0f; v = cur; if (!isActive) activate() }) { ch, dx ->
                        ch.consume()
                        phase += dx
                        acc += dx
                        while (acc <= -step) { acc += step; v++ }
                        while (acc >= step) { acc -= step; v-- }
                        v = v.coerceIn(0, last)
                        go(v)
                    }
                }
                .pointerInput(last) {
                    detectTapGestures { o ->
                        if (!isActive) { activate(); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
                        else if (o.x < size.width / 2) { phase += step; go(cur - 1) } else { phase -= step; go(cur + 1) }
                    }
                }
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val hi = if (night) Color(0xFF5A5A57) else Color(0xFFF2F0EB)
                    val mid = if (night) Color(0xFF3A3A38) else Pal.Key
                    val lo = if (night) Color(0xFF161615) else Color(0xFF9E9B94)
                    // cuerpo del cilindro: oscuro en los bordes, claro en el centro
                    drawRect(Brush.horizontalGradient(0f to lo, 0.25f to mid, 0.5f to hi, 0.75f to mid, 1f to lo))
                    // estrías: se comprimen hacia los bordes como en un cilindro visto de frente
                    val r = w / 2f
                    val rib = (8.0 * Math.PI / 180.0)
                    val ph = (phase / r).toDouble()
                    var a = -Math.PI / 2 + ((ph % rib) + rib) % rib
                    while (a < Math.PI / 2) {
                        val x = (r + r * kotlin.math.sin(a)).toFloat()
                        val k = kotlin.math.cos(a).toFloat()
                        drawLine(Color.Black.copy(alpha = 0.28f * k + 0.05f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.2f + 1.2f * k)
                        drawLine(Color.White.copy(alpha = (if (night) 0.10f else 0.45f) * k), Offset(x + 1.6f * k + 0.6f, 0f), Offset(x + 1.6f * k + 0.6f, h), strokeWidth = 1f)
                        a += rib
                    }
                    // sombra de la ranura arriba y abajo
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.25f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.2f)))
                },
        )
    }
}


/** Como [ChipRow] pero con varias opciones marcadas a la vez. */
@Composable
fun MultiChipRow(options: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    if (options.isEmpty()) return
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(if (Pal.rams) 6.dp else 8.dp),
        contentPadding = PaddingValues(vertical = 3.dp, horizontal = 1.dp),
        modifier = Modifier.padding(bottom = 9.dp),
    ) {
        items(options) { o ->
            val sel = o in selected
            if (Pal.rams) LatchKey(o, sel) { onToggle(o) }
            else Text(
                o, color = if (sel) Color.Black else Pal.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Pal.Gold else Pal.SlateHi)
                    .clickable { onToggle(o) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}


/** Selector de opciones excluyentes como teclas juntas: la elegida queda enclavada. */
@Composable
fun SegmentBar(options: List<String>, selected: String, onPick: (String) -> Unit, modifier: Modifier = Modifier, height: Dp = 46.dp) {
    TransportBar(options.map { o -> TransportKey(o, null, { onPick(o) }, latched = o == selected) }, modifier, height)
}
