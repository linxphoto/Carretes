package app.carrete.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import app.carrete.data.Mark
import app.carrete.data.MarkType
import app.carrete.data.Roll
import app.carrete.data.code
import app.carrete.data.tag
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Metadatos resueltos para un fotograma concreto del carrete. */
data class FrameInfo(
    val frame: Int,
    val timestamp: Long,
    val tzMinutes: Int,
    val lat: Double?,
    val lon: Double?,
    val alt: Double?,
    val aperture: Double?,
    val shutter: Double?,
    val lens: String,
    val note: String,
    /** true si el fotograma no tiene marca propia y hereda hora/lugar de la anterior. */
    val approximate: Boolean,
)

object FrameMapper {
    /**
     * Construye la info de cada fotograma 1..upTo. Los fotogramas sin marca heredan la hora y el
     * lugar de la marca anterior (+1 s por fotograma para que Lightroom mantenga el orden).
     */
    fun build(roll: Roll, marks: List<Mark>, upTo: Int = roll.exposures): List<FrameInfo> {
        val byFrame = HashMap<Int, Mark>()
        marks.filter { it.type == MarkType.SHOT && it.frame != null }
            .sortedBy { it.timestamp }
            .forEach { byFrame[it.frame!!] = it }
        val first = minOf(1, byFrame.keys.minOrNull() ?: 1)
        val last = maxOf(upTo, byFrame.keys.maxOrNull() ?: 0)
        val nowTz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        var ref: Mark? = marks.firstOrNull { it.type == MarkType.LOADED }
        var refFrame = 0
        val out = ArrayList<FrameInfo>()
        for (f in first..last) {
            val m = byFrame[f]
            if (m != null) {
                ref = m
                refFrame = f
                out += FrameInfo(
                    f, m.timestamp, m.tzMinutes, m.lat, m.lon, m.alt, m.aperture, m.shutter,
                    m.lens.ifBlank { roll.lens }, m.note, approximate = false,
                )
            } else {
                val r = ref
                val ts = (r?.timestamp ?: roll.loadedAt) + (f - refFrame) * 1000L
                out += FrameInfo(
                    f, ts, r?.tzMinutes ?: nowTz, r?.lat, r?.lon, r?.alt, null, null,
                    roll.lens, "", approximate = true,
                )
            }
        }
        return out
    }
}

object Meta {
    val exifDate: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    fun zoned(ts: Long, tzMinutes: Int): OffsetDateTime =
        Instant.ofEpochMilli(ts).atOffset(ZoneOffset.ofTotalSeconds(tzMinutes * 60))

    fun offset(tzMinutes: Int): String {
        val sign = if (tzMinutes < 0) "-" else "+"
        val a = abs(tzMinutes)
        return String.format(Locale.US, "%s%02d:%02d", sign, a / 60, a % 60)
    }

    fun make(camera: String): String = camera.trim().substringBefore(' ').ifBlank { camera.trim() }

    fun caption(roll: Roll, info: FrameInfo): String {
        val film = "${roll.stock} @ ISO ${roll.iso} · ${roll.tag} #${info.frame}"
        return if (info.note.isBlank()) film else "${info.note} — $film"
    }

    fun keywords(roll: Roll): List<String> = listOf(
        "film", roll.stock, "${roll.tag}", roll.camera, roll.format,
    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Pares etiqueta-exiftool → valor para un fotograma. */
    fun exiftoolTags(roll: Roll, info: FrameInfo, artist: String): List<Pair<String, String>> {
        val t = ArrayList<Pair<String, String>>()
        val z = zoned(info.timestamp, info.tzMinutes)
        t += "DateTimeOriginal" to exifDate.format(z)
        t += "CreateDate" to exifDate.format(z)
        t += "OffsetTimeOriginal" to offset(info.tzMinutes)
        if (roll.camera.isNotBlank()) {
            t += "Make" to make(roll.camera)
            t += "Model" to roll.camera.trim()
        }
        if (info.lens.isNotBlank()) t += "LensModel" to info.lens.trim()
        info.aperture?.let { t += "FNumber" to Exposure.apertureExif(it) }
        info.shutter?.let { t += "ExposureTime" to Exposure.shutterExif(it) }
        t += "ISO" to roll.iso.toString()
        if (info.lat != null && info.lon != null) {
            t += "GPSLatitude" to String.format(Locale.US, "%.6f", abs(info.lat))
            t += "GPSLatitudeRef" to (if (info.lat >= 0) "N" else "S")
            t += "GPSLongitude" to String.format(Locale.US, "%.6f", abs(info.lon))
            t += "GPSLongitudeRef" to (if (info.lon >= 0) "E" else "W")
            info.alt?.let {
                t += "GPSAltitude" to String.format(Locale.US, "%.1f", abs(it))
                t += "GPSAltitudeRef#" to (if (it >= 0) "0" else "1")
            }
        }
        val cap = caption(roll, info)
        t += "ImageDescription" to cap
        t += "XMP-dc:Description" to cap
        t += "XMP-dc:Title" to "${roll.tag} #${info.frame}"
        if (artist.isNotBlank()) {
            t += "Artist" to artist
            t += "XMP-dc:Creator" to artist
        }
        return t
    }
}

/**
 * Nombre de archivo por fotograma: base + número con ceros a la izquierda.
 * Con base "R245_", 2 dígitos y primer número 1 → fotograma 1 = R245_01, fotograma 12 = R245_12.
 */
data class Naming(val base: String, val digits: Int, val first: Int) {
    fun number(frame: Int): Int = (frame - 1 + first).coerceAtLeast(0)
    fun name(frame: Int): String = base + number(frame).toString().padStart(digits, '0')
}

object Xmp {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun gps(v: Double, pos: Char, neg: Char): String {
        val a = abs(v)
        val deg = a.toInt()
        return String.format(Locale.US, "%d,%.5f%c", deg, (a - deg) * 60, if (v >= 0) pos else neg)
    }

    /** Sidecar XMP con los metadatos de un fotograma (lo leen Lightroom, Bridge, Capture One y exiftool). */
    fun sidecar(roll: Roll, info: FrameInfo, artist: String): String {
        val date = Meta.zoned(info.timestamp, info.tzMinutes).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val attrs = ArrayList<Pair<String, String>>()
        attrs += "exif:DateTimeOriginal" to date
        attrs += "xmp:CreateDate" to date
        attrs += "photoshop:DateCreated" to date
        if (roll.camera.isNotBlank()) {
            attrs += "tiff:Make" to Meta.make(roll.camera)
            attrs += "tiff:Model" to roll.camera.trim()
        }
        if (info.lens.isNotBlank()) {
            attrs += "exifEX:LensModel" to info.lens.trim()
            attrs += "aux:Lens" to info.lens.trim()
        }
        info.aperture?.let { attrs += "exif:FNumber" to "${Math.round(it * 10)}/10" }
        info.shutter?.let { attrs += "exif:ExposureTime" to Exposure.shutterExif(it) }
        attrs += "exifEX:PhotographicSensitivity" to roll.iso.toString()
        if (info.lat != null && info.lon != null) {
            attrs += "exif:GPSVersionID" to "2.2.0.0"
            attrs += "exif:GPSLatitude" to gps(info.lat, 'N', 'S')
            attrs += "exif:GPSLongitude" to gps(info.lon, 'E', 'W')
            info.alt?.let {
                attrs += "exif:GPSAltitude" to "${Math.round(abs(it) * 10)}/10"
                attrs += "exif:GPSAltitudeRef" to if (it >= 0) "0" else "1"
            }
        }
        val caption = Meta.caption(roll, info)
        return buildString {
            appendLine("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>")
            appendLine("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\" x:xmptk=\"Carrete\">")
            appendLine(" <rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">")
            appendLine("  <rdf:Description rdf:about=\"\"")
            appendLine("    xmlns:dc=\"http://purl.org/dc/elements/1.1/\"")
            appendLine("    xmlns:xmp=\"http://ns.adobe.com/xap/1.0/\"")
            appendLine("    xmlns:photoshop=\"http://ns.adobe.com/photoshop/1.0/\"")
            appendLine("    xmlns:tiff=\"http://ns.adobe.com/tiff/1.0/\"")
            appendLine("    xmlns:exif=\"http://ns.adobe.com/exif/1.0/\"")
            appendLine("    xmlns:exifEX=\"http://cipa.jp/exif/1.0/\"")
            appendLine("    xmlns:aux=\"http://ns.adobe.com/exif/1.0/aux/\"")
            attrs.forEach { (k, v) -> appendLine("    $k=\"${esc(v)}\"") }
            appendLine("  >")
            appendLine("   <exif:ISOSpeedRatings><rdf:Seq><rdf:li>${roll.iso}</rdf:li></rdf:Seq></exif:ISOSpeedRatings>")
            appendLine("   <dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">${roll.tag} #${info.frame}</rdf:li></rdf:Alt></dc:title>")
            appendLine("   <dc:description><rdf:Alt><rdf:li xml:lang=\"x-default\">${esc(caption)}</rdf:li></rdf:Alt></dc:description>")
            if (artist.isNotBlank()) appendLine("   <dc:creator><rdf:Seq><rdf:li>${esc(artist)}</rdf:li></rdf:Seq></dc:creator>")
            appendLine("   <dc:subject><rdf:Bag>")
            Meta.keywords(roll).forEach { appendLine("    <rdf:li>${esc(it)}</rdf:li>") }
            appendLine("   </rdf:Bag></dc:subject>")
            appendLine("  </rdf:Description>")
            appendLine(" </rdf:RDF>")
            appendLine("</x:xmpmeta>")
            appendLine("<?xpacket end=\"w\"?>")
        }
    }
}

object Exporter {
    fun baseName(roll: Roll): String =
        "${roll.tag}_" + roll.stock.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')

    /**
     * Genera en una carpeta temporal: un .xmp por fotograma (nombre base + numeración),
     * CSV, JSON, scripts de exiftool y LEEME. Devuelve la carpeta.
     */
    fun write(context: Context, roll: Roll, marks: List<Mark>, artist: String, naming: Naming): File {
        val name = baseName(roll)
        val dir = File(context.cacheDir, "export/$name").apply { deleteRecursively(); mkdirs() }
        val frames = FrameMapper.build(roll, marks)
        frames.forEach { f -> File(dir, naming.name(f.frame) + ".xmp").writeText(Xmp.sidecar(roll, f, artist)) }
        File(dir, "$name.csv").writeText(csv(roll, frames, naming))
        File(dir, "$name.json").writeText(json(roll, marks, frames).toString(2))
        File(dir, "${name}_por_orden.sh").apply { writeText(bash(roll, frames, artist)); setExecutable(true) }
        File(dir, "${name}_por_orden.ps1").writeText(powershell(roll, frames, artist))
        File(dir, "aplicar_xmp.sh").apply { writeText(applyXmpSh()); setExecutable(true) }
        File(dir, "aplicar_xmp.ps1").writeText(applyXmpPs())
        File(dir, "LEEME_$name.txt").writeText(readme(roll, name, naming))
        return dir
    }

    /** Empaqueta la carpeta en un ZIP (los .sh conservan permiso de ejecución al descomprimir en Mac). */
    fun zip(dir: File): File {
        val zip = File(dir.parentFile, dir.name + ".zip")
        java.util.zip.ZipOutputStream(zip.outputStream().buffered()).use { out ->
            dir.listFiles().orEmpty().sortedBy { it.name }.forEach { f ->
                out.putNextEntry(java.util.zip.ZipEntry("${dir.name}/${f.name}"))
                f.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        return zip
    }

    fun shareZip(context: Context, zip: File, title: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", zip)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Copia los archivos exportados a una carpeta elegida por el usuario (p. ej. la de los escaneos). */
    fun copyToTree(context: Context, dir: File, tree: Uri): Int {
        val target = DocumentFile.fromTreeUri(context, tree) ?: return 0
        var n = 0
        dir.listFiles().orEmpty().forEach { f ->
            target.findFile(f.name)?.delete()
            val doc = target.createFile("application/octet-stream", f.name) ?: return@forEach
            context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out -> f.inputStream().use { it.copyTo(out) } }
            n++
        }
        return n
    }

    private fun applyXmpSh() = """
        #!/usr/bin/env bash
        # Copia los metadatos de cada .xmp al escaneo que se llama igual (R245_01.xmp -> R245_01.jpg / .tif).
        # Uso: ./aplicar_xmp.sh <carpeta con escaneos y .xmp>
        set -eu
        DIR="${'$'}{1:-.}"
        command -v exiftool >/dev/null 2>&1 || { echo "Falta exiftool: https://exiftool.org" >&2; exit 1; }
        exiftool -overwrite_original -P -tagsfromfile %d%f.xmp -all:all \
          -ext jpg -ext jpeg -ext tif -ext tiff -ext dng "${'$'}DIR"
    """.trimIndent() + "\n"

    private fun applyXmpPs() = """
        # Copia los metadatos de cada .xmp al escaneo que se llama igual (R245_01.xmp -> R245_01.jpg / .tif).
        # Uso: powershell -ExecutionPolicy Bypass -File .\aplicar_xmp.ps1 -Dir C:\ruta\escaneos
        param([string]${'$'}Dir = '.')
        & exiftool -overwrite_original -P -tagsfromfile '%d%f.xmp' -all:all -ext jpg -ext jpeg -ext tif -ext tiff -ext dng ${'$'}Dir
    """.trimIndent() + "\n"

    private fun csvCell(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun csv(roll: Roll, frames: List<FrameInfo>, naming: Naming): String = buildString {
        appendLine("file,roll,frame,datetime,offset,latitude,longitude,altitude,aperture,shutter,iso,film,camera,lens,note,approximate")
        frames.forEach { f ->
            val z = Meta.zoned(f.timestamp, f.tzMinutes)
            appendLine(listOf(
                naming.name(f.frame), "${roll.tag}", f.frame.toString(), Meta.exifDate.format(z), Meta.offset(f.tzMinutes),
                f.lat?.let { String.format(Locale.US, "%.6f", it) } ?: "",
                f.lon?.let { String.format(Locale.US, "%.6f", it) } ?: "",
                f.alt?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                f.aperture?.let { Exposure.apertureExif(it) } ?: "",
                f.shutter?.let { Exposure.shutterExif(it) } ?: "",
                roll.iso.toString(), roll.stock, roll.camera, f.lens, f.note, f.approximate.toString(),
            ).joinToString(",") { csvCell(it) })
        }
    }

    private fun json(roll: Roll, marks: List<Mark>, frames: List<FrameInfo>): JSONObject = JSONObject().apply {
        put("app", "Carrete")
        put("roll", JSONObject().apply {
            put("number", roll.number); put("code", roll.code); put("stock", roll.stock); put("iso", roll.iso)
            put("kind", roll.kind); put("format", roll.format); put("exposures", roll.exposures)
            put("camera", roll.camera); put("lens", roll.lens); put("status", roll.status.name)
            put("loadedAt", roll.loadedAt); put("rewoundAt", roll.rewoundAt ?: JSONObject.NULL)
            put("lab", roll.lab); put("notes", roll.notes)
        })
        put("marks", JSONArray().apply {
            marks.forEach { m ->
                put(JSONObject().apply {
                    put("type", m.type.name); put("frame", m.frame ?: JSONObject.NULL)
                    put("timestamp", m.timestamp); put("offset", Meta.offset(m.tzMinutes))
                    put("lat", m.lat ?: JSONObject.NULL); put("lon", m.lon ?: JSONObject.NULL)
                    put("alt", m.alt ?: JSONObject.NULL); put("aperture", m.aperture ?: JSONObject.NULL)
                    put("shutter", m.shutter ?: JSONObject.NULL); put("lens", m.lens); put("note", m.note)
                })
            }
        })
        put("frames", JSONArray().apply {
            frames.forEach { f ->
                put(JSONObject().apply {
                    put("frame", f.frame)
                    put("datetime", Meta.zoned(f.timestamp, f.tzMinutes).toString())
                    put("lat", f.lat ?: JSONObject.NULL); put("lon", f.lon ?: JSONObject.NULL)
                    put("aperture", f.aperture ?: JSONObject.NULL); put("shutter", f.shutter ?: JSONObject.NULL)
                    put("note", f.note); put("approximate", f.approximate)
                })
            }
        })
    }

    private fun commonArgs(roll: Roll): List<String> {
        val a = mutableListOf("-overwrite_original", "-P", "-ISO=${roll.iso}")
        Meta.keywords(roll).forEach { k ->
            a += "-XMP-dc:Subject-=$k"
            a += "-XMP-dc:Subject+=$k"
        }
        return a
    }

    private fun frameArgs(roll: Roll, f: FrameInfo, artist: String) =
        Meta.exiftoolTags(roll, f, artist).filter { it.first != "ISO" }.map { (k, v) -> "-$k=$v" }

    private fun shq(s: String) = "'" + s.replace("'", "'\\''") + "'"
    private fun psq(s: String) = "'" + s.replace("'", "''") + "'"

    private fun bash(roll: Roll, frames: List<FrameInfo>, artist: String): String = buildString {
        appendLine("#!/usr/bin/env bash")
        appendLine("# Carrete · ${roll.tag} · ${roll.stock} · ${roll.camera}")
        appendLine("# Escribe fecha, GPS, cámara, objetivo, exposición y notas en los escaneos del laboratorio.")
        appendLine("# Uso:   ./${baseName(roll)}_lightroom.sh <carpeta_escaneos> [primer_fotograma] [--inverso]")
        appendLine("# Requiere exiftool (https://exiftool.org — en Mac: brew install exiftool)")
        appendLine("set -eu")
        appendLine("DIR=\"\${1:-.}\"")
        appendLine("START=\"\${2:-1}\"")
        appendLine("ORDER=\"sort\"")
        appendLine("[ \"\${3:-}\" = \"--inverso\" ] && ORDER=\"sort -r\"")
        appendLine("command -v exiftool >/dev/null 2>&1 || { echo \"Falta exiftool: https://exiftool.org\" >&2; exit 1; }")
        appendLine()
        appendLine("COMMON=(" + commonArgs(roll).joinToString(" ") { shq(it) } + ")")
        appendLine()
        appendLine("frame_args() {")
        appendLine("  case \"$1\" in")
        frames.forEach { f ->
            appendLine("    ${f.frame}) ARGS=(" + frameArgs(roll, f, artist).joinToString(" ") { shq(it) } + ") ;;")
        }
        appendLine("    *) ARGS=(" + shq("-XMP-dc:Title=${roll.tag}") + ") ;;")
        appendLine("  esac")
        appendLine("}")
        appendLine()
        appendLine("i=0")
        appendLine("while IFS= read -r f; do")
        appendLine("  n=$((START + i))")
        appendLine("  frame_args \"\$n\"")
        appendLine("  echo \"#\$n  ->  \$(basename \"\$f\")\"")
        appendLine("  exiftool -q \"\${COMMON[@]}\" \"\${ARGS[@]}\" \"\$f\" || echo \"  ! error en \$f\" >&2")
        appendLine("  i=$((i + 1))")
        appendLine("done < <(find \"\$DIR\" -maxdepth 1 -type f \\( -iname '*.jpg' -o -iname '*.jpeg' -o -iname '*.tif' -o -iname '*.tiff' -o -iname '*.dng' \\) | LC_ALL=C \$ORDER)")
        appendLine("echo \"Hecho: \$i archivos. En Lightroom Classic: Metadatos > Leer metadatos de archivos si ya estaban importados.\"")
    }

    private fun powershell(roll: Roll, frames: List<FrameInfo>, artist: String): String = buildString {
        appendLine("# Carrete · ${roll.tag} · ${roll.stock} · ${roll.camera}")
        appendLine("# Uso:  powershell -ExecutionPolicy Bypass -File .\\${baseName(roll)}_lightroom.ps1 -Dir C:\\ruta\\escaneos [-Start 1] [-Inverso]")
        appendLine("# Requiere exiftool.exe en el PATH (https://exiftool.org)")
        appendLine("param([string]\$Dir = '.', [int]\$Start = 1, [switch]\$Inverso)")
        appendLine("\$common = @(" + commonArgs(roll).joinToString(", ") { psq(it) } + ")")
        appendLine("\$frames = @{")
        frames.forEach { f ->
            appendLine("  ${f.frame} = @(" + frameArgs(roll, f, artist).joinToString(", ") { psq(it) } + ")")
        }
        appendLine("}")
        appendLine("\$default = @(" + psq("-XMP-dc:Title=${roll.tag}") + ")")
        appendLine("\$files = Get-ChildItem -LiteralPath \$Dir -File | Where-Object { \$_.Extension -match '^\\.(jpe?g|tiff?|dng)$' } | Sort-Object Name -Descending:\$Inverso")
        appendLine("\$i = 0")
        appendLine("foreach (\$f in \$files) {")
        appendLine("  \$n = \$Start + \$i")
        appendLine("  \$a = if (\$frames.ContainsKey(\$n)) { \$frames[\$n] } else { \$default }")
        appendLine("  Write-Host \"#\$n  ->  \$(\$f.Name)\"")
        appendLine("  & exiftool -q @common @a \$f.FullName")
        appendLine("  \$i++")
        appendLine("}")
        appendLine("Write-Host \"Hecho: \$i archivos.\"")
    }

    private fun readme(roll: Roll, name: String, naming: Naming) = """
        CARRETE · ${roll.tag} · ${roll.stock} (ISO ${roll.iso}) · ${roll.camera} ${roll.lens}

        Archivos:
          ${naming.name(1)}.xmp … ${naming.name(roll.exposures)}.xmp
                                 Un sidecar XMP por fotograma (fecha, GPS, cámara, objetivo,
                                 f, velocidad, ISO, título, nota y palabras clave).
          $name.csv              Un fotograma por fila, con el nombre de archivo asignado.
          $name.json             Todos los datos del carrete y sus marcas.
          aplicar_xmp.sh / .ps1  Copia cada .xmp al escaneo con el mismo nombre (exiftool).
          ${name}_por_orden.sh / .ps1
                                 Alternativa: asigna por orden alfabético, sin renombrar.

        A) Escaneos con el mismo nombre que los XMP (recomendado)
          1. Renombra los escaneos con el mismo patrón (${naming.name(1)}.jpg, ${naming.name(2)}.jpg…).
             La app puede hacerlo al «Etiquetar escaneos», o usa el renombrado por lotes
             de Lightroom / Bridge / Finder.
          2. Pon los .xmp en la misma carpeta que los escaneos.
          3. DNG o RAW: Lightroom lee los .xmp directamente al importar.
             JPEG o TIFF: Lightroom no lee sidecars de estos formatos, así que ejecuta antes
                ./aplicar_xmp.sh ~/Escaneos/${roll.tag}
             para escribir los datos dentro de cada archivo.
          4. Importa en Lightroom (o Metadatos > Leer metadatos de archivos).

        B) Sin renombrar
             ./${name}_por_orden.sh ~/Escaneos/${roll.tag} [primer_fotograma] [--inverso]
          asigna el primer archivo (por nombre) al fotograma 1, el segundo al 2…

        Requiere exiftool: https://exiftool.org (Mac: brew install exiftool).
        Los fotogramas sin marca heredan la hora y el lugar de la marca anterior.
    """.trimIndent()
}

data class ScanFile(val uri: Uri, val name: String)

object ScanTagger {
    private val exts = listOf(".jpg", ".jpeg", ".tif", ".tiff", ".dng")

    fun list(context: Context, tree: Uri): List<ScanFile> =
        DocumentFile.fromTreeUri(context, tree)?.listFiles().orEmpty()
            .filter { f -> f.isFile && exts.any { (f.name ?: "").lowercase().endsWith(it) } }
            .map { ScanFile(it.uri, it.name ?: "") }
            .sortedBy { it.name.lowercase() }

    fun canWrite(name: String) = name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".dng") }

    /**
     * Escribe el EXIF del fotograma en el escaneo (JPEG/DNG) y, si se pide, lo renombra a
     * [newBaseName] + extensión. Devuelve true si se escribió el EXIF (los TIFF solo se renombran).
     */
    fun process(context: Context, file: ScanFile, roll: Roll, info: FrameInfo, artist: String, newBaseName: String?): Result<Boolean> = runCatching {
        val exifOk = canWrite(file.name) && runCatching { write(context, file, roll, info, artist) }.isSuccess
        if (newBaseName != null) {
            val ext = file.name.substringAfterLast('.', "jpg").lowercase()
            val target = "$newBaseName.$ext"
            if (target != file.name) {
                android.provider.DocumentsContract.renameDocument(context.contentResolver, file.uri, target)
                    ?: error(app.carrete.tr("no se pudo renombrar %s", file.name))
            }
        } else if (!exifOk) error(app.carrete.tr("sin cambios"))
        exifOk
    }

    /** Escribe los metadatos EXIF del fotograma directamente en el escaneo (JPEG/DNG). */
    private fun write(context: Context, file: ScanFile, roll: Roll, info: FrameInfo, artist: String) {
        val resolver = context.contentResolver
        val ext = file.name.substringAfterLast('.', "jpg")
        val tmp = File(context.cacheDir, "scan_tmp.$ext")
        resolver.openInputStream(file.uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        val exif = ExifInterface(tmp.absolutePath)
        val z = Meta.zoned(info.timestamp, info.tzMinutes)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, Meta.exifDate.format(z))
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, Meta.exifDate.format(z))
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, Meta.offset(info.tzMinutes))
        if (roll.camera.isNotBlank()) {
            exif.setAttribute(ExifInterface.TAG_MAKE, Meta.make(roll.camera))
            exif.setAttribute(ExifInterface.TAG_MODEL, roll.camera.trim())
        }
        if (info.lens.isNotBlank()) exif.setAttribute(ExifInterface.TAG_LENS_MODEL, info.lens.trim())
        info.aperture?.let { exif.setAttribute(ExifInterface.TAG_F_NUMBER, Exposure.apertureExif(it)) }
        info.shutter?.let { exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, Exposure.shutterExif(it)) }
        exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, roll.iso.toString())
        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, Meta.caption(roll, info))
        if (artist.isNotBlank()) exif.setAttribute(ExifInterface.TAG_ARTIST, artist)
        if (info.lat != null && info.lon != null) {
            exif.setLatLong(info.lat, info.lon)
            info.alt?.let { exif.setAltitude(it) }
        }
        exif.saveAttributes()
        resolver.openOutputStream(file.uri, "wt")!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
        tmp.delete()
    }
}
