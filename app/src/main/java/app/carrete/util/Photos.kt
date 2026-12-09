package app.carrete.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File

/** Fotos de referencia de cada disparo: pequeñas, solo para reconocer la escena. */
object Photos {
    const val MAX_SIDE = 1000
    const val QUALITY = 50

    fun dir(context: Context): File = File(context.filesDir, "marks").apply { mkdirs() }

    /** Reduce la foto a [MAX_SIDE] px de lado mayor y la recomprime al [QUALITY] %, con la orientación ya aplicada. */
    fun shrink(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (longSide <= 0) return
        var sample = 1
        while (longSide / (sample * 2) >= MAX_SIDE) sample *= 2
        val src = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val rotation = runCatching { ExifInterface(file.path).rotationDegrees }.getOrDefault(0)
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(src.width, src.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation.toFloat()) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        if (out !== src) src.recycle()
        out.recycle()
    }

    fun delete(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }

    /** Bytes que ocupan todas las fotos guardadas. */
    fun usage(context: Context): Long = dir(context).listFiles()?.sumOf { it.length() } ?: 0L

    /**
     * Borra los archivos que ya no pertenecen a ninguna marca (de marcas borradas, fotos repetidas
     * o disparos sin guardar). Se respetan los de la última hora por si hay una marca a medio hacer.
     */
    fun deleteOrphans(context: Context, inUse: Collection<String>): Int {
        val keep = inUse.toHashSet()
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000
        return dir(context).listFiles()
            ?.filter { it.absolutePath !in keep && it.lastModified() < cutoff }
            ?.count { it.delete() } ?: 0
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        else -> "${bytes / 1024} KB"
    }
}
