package app.carrete.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class RollStatus { LOADED, EXPOSED, DEVELOPED }

enum class MarkType { LOADED, SHOT, NOTE, REWOUND }

enum class FilmKind(private val es: String) {
    BW("B/N"), COLOR("Color"), SLIDE("Diapositiva"), CINE("Cine");

    val label: String get() = app.carrete.tr(es)
}

@Entity(tableName = "rolls")
data class Roll(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: Int,
    val stock: String,
    val iso: Int,
    val kind: String = FilmKind.COLOR.name,
    val format: String = "35mm",
    val exposures: Int = 36,
    val camera: String = "",
    val lens: String = "",
    val status: RollStatus = RollStatus.LOADED,
    val loadedAt: Long = System.currentTimeMillis(),
    val rewoundAt: Long? = null,
    val developedAt: Long? = null,
    val lab: String = "",
    val notes: String = "",
)

val Roll.filmKind: FilmKind
    get() = runCatching { FilmKind.valueOf(kind) }.getOrDefault(FilmKind.COLOR)

/** Año en que se cargó el carrete: la numeración empieza de nuevo cada año. */
val Roll.year: Int
    get() = Instant.ofEpochMilli(loadedAt).atZone(ZoneId.systemDefault()).year

/** «#2026-1», para mostrar. En archivos y metadatos se usa [tag] («R2026-01»), porque # da problemas en nombres de archivo. */
val Roll.label: String
    get() = "#$year-$number"

/** Fecha de carga, «2026-12-09». */
val Roll.loadedDate: String
    get() = DateTimeFormatter.ofPattern("yyyy-MM-dd").format(Instant.ofEpochMilli(loadedAt).atZone(ZoneId.systemDefault()))

/** Nombre base por defecto de los archivos: «R2026-01_2026-12-09_» (fecha de carga); después va el número de fotograma. */
val Roll.fileBase: String
    get() = "${tag}_" + DateTimeFormatter.ofPattern("yyyy-MM-dd").format(Instant.ofEpochMilli(loadedAt).atZone(ZoneId.systemDefault())) + "_"

/** «R2026-01», para nombres de archivo y metadatos (sin espacios, se ordena bien). */
val Roll.tag: String
    get() = "R$year-" + number.toString().padStart(2, '0')

/** «R2026-01_2026-12-09» (fecha de carga, AAAA-MM-DD para que se ordene bien). */
val Roll.code: String
    get() = "${tag}_" + DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .format(Instant.ofEpochMilli(loadedAt).atZone(ZoneId.systemDefault()))

@Entity(
    tableName = "marks",
    foreignKeys = [ForeignKey(
        entity = Roll::class,
        parentColumns = ["id"],
        childColumns = ["rollId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("rollId")],
)
data class Mark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rollId: Long,
    val type: MarkType,
    val frame: Int?,
    val timestamp: Long,
    /** Desfase horario en minutos en el momento de la marca (para EXIF OffsetTimeOriginal). */
    val tzMinutes: Int,
    val lat: Double? = null,
    val lon: Double? = null,
    val alt: Double? = null,
    /** Número f, p. ej. 8.0 */
    val aperture: Double? = null,
    /** Tiempo de obturación en segundos, p. ej. 0.004 = 1/250 */
    val shutter: Double? = null,
    val lens: String = "",
    val note: String = "",
    val photoPath: String? = null,
)

data class RollCount(val rollId: Long, val count: Int)

@Dao
interface CarreteDao {
    @Query("SELECT * FROM rolls ORDER BY number DESC")
    fun rolls(): Flow<List<Roll>>

    @Query("SELECT * FROM rolls WHERE id = :id")
    fun roll(id: Long): Flow<Roll?>

    @Query("SELECT * FROM rolls WHERE id = :id")
    suspend fun getRoll(id: Long): Roll?

    @Query("SELECT MAX(number) FROM rolls")
    suspend fun maxNumber(): Int?

    @Query("SELECT MAX(number) FROM rolls WHERE loadedAt >= :from AND loadedAt < :to")
    suspend fun maxNumberBetween(from: Long, to: Long): Int?

    @Insert
    suspend fun insertRoll(roll: Roll): Long

    @Update
    suspend fun updateRoll(roll: Roll)

    @Delete
    suspend fun deleteRoll(roll: Roll)

    @Query("SELECT * FROM marks WHERE rollId = :rollId ORDER BY timestamp ASC")
    fun marks(rollId: Long): Flow<List<Mark>>

    @Query("SELECT * FROM marks WHERE rollId = :rollId ORDER BY timestamp ASC")
    suspend fun getMarks(rollId: Long): List<Mark>

    @Query("SELECT * FROM marks WHERE id = :id")
    suspend fun getMark(id: Long): Mark?

    @Query("SELECT MAX(frame) FROM marks WHERE rollId = :rollId AND type = 'SHOT'")
    suspend fun maxFrame(rollId: Long): Int?

    @Query("SELECT rollId, COUNT(*) AS count FROM marks WHERE type = 'SHOT' GROUP BY rollId")
    fun shotCounts(): Flow<List<RollCount>>

    @Insert
    suspend fun insertMark(mark: Mark): Long

    @Update
    suspend fun updateMark(mark: Mark)

    @Delete
    suspend fun deleteMark(mark: Mark)

    @Query("DELETE FROM marks WHERE rollId = :rollId")
    suspend fun deleteMarksOf(rollId: Long)

    @Query("SELECT photoPath FROM marks WHERE photoPath IS NOT NULL")
    suspend fun photoPaths(): List<String>

    @Query("SELECT photoPath FROM marks WHERE photoPath IS NOT NULL AND rollId = :rollId")
    suspend fun photoPathsOf(rollId: Long): List<String>

    @Query("SELECT photoPath FROM marks WHERE photoPath IS NOT NULL AND rollId IN (SELECT id FROM rolls WHERE status = 'DEVELOPED')")
    suspend fun developedPhotoPaths(): List<String>

    @Query("UPDATE marks SET photoPath = NULL WHERE rollId IN (SELECT id FROM rolls WHERE status = 'DEVELOPED')")
    suspend fun clearDevelopedPhotos()
}

@Database(entities = [Roll::class, Mark::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CarreteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "carrete.db")
                .build().also { instance = it }
        }
    }
}

/** [format]: formato que impone la película (p. ej. «Pola» para instantánea); null = el que elija el usuario. */
data class FilmStock(val name: String, val iso: Int, val kind: FilmKind, val format: String? = null)

object FilmStocks {
    val all: List<FilmStock> = listOf(
        // Blanco y negro
        FilmStock("Kodak Tri-X 400", 400, FilmKind.BW),
        FilmStock("Kodak T-Max 100", 100, FilmKind.BW),
        FilmStock("Kodak T-Max 400", 400, FilmKind.BW),
        FilmStock("Kodak T-Max P3200", 3200, FilmKind.BW),
        FilmStock("Ilford HP5 Plus", 400, FilmKind.BW),
        FilmStock("Ilford FP4 Plus", 125, FilmKind.BW),
        FilmStock("Ilford Delta 100", 100, FilmKind.BW),
        FilmStock("Ilford Delta 400", 400, FilmKind.BW),
        FilmStock("Ilford Delta 3200", 3200, FilmKind.BW),
        FilmStock("Ilford Pan F Plus", 50, FilmKind.BW),
        FilmStock("Ilford XP2 Super", 400, FilmKind.BW),
        FilmStock("Ilford Ortho Plus", 80, FilmKind.BW),
        FilmStock("Kentmere Pan 100", 100, FilmKind.BW),
        FilmStock("Kentmere Pan 400", 400, FilmKind.BW),
        FilmStock("Fomapan 100", 100, FilmKind.BW),
        FilmStock("Fomapan 200", 200, FilmKind.BW),
        FilmStock("Fomapan 400", 400, FilmKind.BW),
        FilmStock("Fujifilm Acros II", 100, FilmKind.BW),
        FilmStock("Rollei Retro 400S", 400, FilmKind.BW),
        FilmStock("Rollei RPX 25", 25, FilmKind.BW),
        FilmStock("Neopan Acros 100", 100, FilmKind.BW),
        // Color negativo
        FilmStock("Kodak Portra 160", 160, FilmKind.COLOR),
        FilmStock("Kodak Portra 400", 400, FilmKind.COLOR),
        FilmStock("Kodak Portra 800", 800, FilmKind.COLOR),
        FilmStock("Kodak Ektar 100", 100, FilmKind.COLOR),
        FilmStock("Kodak Gold 200", 200, FilmKind.COLOR),
        FilmStock("Kodak UltraMax 400", 400, FilmKind.COLOR),
        FilmStock("Kodak ColorPlus 200", 200, FilmKind.COLOR),
        FilmStock("Fujifilm 200", 200, FilmKind.COLOR),
        FilmStock("Fujifilm 400", 400, FilmKind.COLOR),
        FilmStock("Harman Phoenix 200", 200, FilmKind.COLOR),
        FilmStock("Lomography 100", 100, FilmKind.COLOR),
        FilmStock("Lomography 400", 400, FilmKind.COLOR),
        FilmStock("Lomography 800", 800, FilmKind.COLOR),
        FilmStock("CineStill 400D", 400, FilmKind.COLOR),
        FilmStock("CineStill 800T", 800, FilmKind.COLOR),
        FilmStock("CineStill 50D", 50, FilmKind.COLOR),
        // Diapositiva
        FilmStock("Kodak Ektachrome E100", 100, FilmKind.SLIDE),
        FilmStock("Fujifilm Velvia 50", 50, FilmKind.SLIDE),
        FilmStock("Fujifilm Velvia 100", 100, FilmKind.SLIDE),
        FilmStock("Fujifilm Provia 100F", 100, FilmKind.SLIDE),
        // Cine (ECN-2)
        FilmStock("Vision3 50D (5203)", 50, FilmKind.CINE),
        FilmStock("Vision3 250D (5207)", 250, FilmKind.CINE),
        FilmStock("Vision3 200T (5213)", 200, FilmKind.CINE),
        FilmStock("Vision3 500T (5219)", 500, FilmKind.CINE),
        // Instantánea (Polaroid)
        FilmStock("Polaroid SX-70 Color", 160, FilmKind.COLOR, "Pola"),
        FilmStock("Polaroid SX-70 B&W", 160, FilmKind.BW, "Pola"),
        FilmStock("Polaroid 600 Color", 640, FilmKind.COLOR, "Pola"),
        FilmStock("Polaroid 600 B&W", 640, FilmKind.BW, "Pola"),
        FilmStock("Polaroid i-Type Color", 640, FilmKind.COLOR, "Pola"),
        FilmStock("Polaroid i-Type B&W", 640, FilmKind.BW, "Pola"),
    )
}
