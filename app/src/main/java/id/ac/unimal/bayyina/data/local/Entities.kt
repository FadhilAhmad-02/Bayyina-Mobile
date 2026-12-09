package id.ac.unimal.bayyina.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Kategori playlist; disimpan di database sebagai nama enum. */
enum class PlaylistCategory { HAFALAN, MURAJAAH, KAJIAN, LAINNYA }

/**
 * Entitas utama aplikasi. Atribut selain ID: pemilik, nama, deskripsi,
 * kategori, target tanggal selesai, waktu dibuat, dan waktu diubah.
 */
@Entity(tableName = "playlists", indices = [Index("ownerUid")])
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String,
    val name: String,
    val description: String,
    val category: String,
    /** Tanggal target (epoch millis UTC tengah malam), dipilih lewat MaterialDatePicker. */
    val targetDate: Long,
    val createdAt: Long,
    val updatedAt: Long
)

fun Playlist.categoryEnum(): PlaylistCategory =
    runCatching { PlaylistCategory.valueOf(category) }.getOrDefault(PlaylistCategory.LAINNYA)

/** Isi playlist: surah, ayat, atau hadis. */
@Entity(
    tableName = "playlist_items",
    foreignKeys = [ForeignKey(
        entity = Playlist::class,
        parentColumns = ["id"],
        childColumns = ["playlistId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("playlistId"), Index(value = ["playlistId", "type", "reference"], unique = true)]
)
data class PlaylistItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    /** surah, ayat, atau hadits */
    val type: String,
    /** "2" untuk surah, "2:255" untuk ayat, "bukhari:1" untuk hadis */
    val reference: String,
    val title: String,
    val preview: String,
    val createdAt: Long
) {
    companion object {
        const val TYPE_SURAH = "surah"
        const val TYPE_AYAH = "ayat"
        const val TYPE_HADITH = "hadits"
    }
}

data class PlaylistWithCount(
    @Embedded val playlist: Playlist,
    @ColumnInfo(name = "itemCount") val itemCount: Int
)

@Entity(tableName = "bookmarks", indices = [Index(value = ["ownerUid", "surahNumber"], unique = true)])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String,
    val surahNumber: Int,
    val surahName: String,
    val arabicName: String,
    val createdAt: Long
)

/** Poin kuis per pengguna. */
@Entity(tableName = "user_stats")
data class UserStats(
    @PrimaryKey val ownerUid: String,
    val points: Int
)
