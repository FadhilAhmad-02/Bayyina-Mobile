package id.ac.unimal.bayyina.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PlaylistDao {
    @Query(
        "SELECT p.*, (SELECT COUNT(*) FROM playlist_items i WHERE i.playlistId = p.id) AS itemCount " +
            "FROM playlists p WHERE p.ownerUid = :uid ORDER BY p.updatedAt DESC"
    )
    abstract fun observeAll(uid: String): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE ownerUid = :uid ORDER BY name COLLATE NOCASE")
    abstract suspend fun getAll(uid: String): List<Playlist>

    @Query("SELECT * FROM playlists WHERE id = :id AND ownerUid = :uid")
    abstract fun observe(id: Long, uid: String): Flow<Playlist?>

    @Query("SELECT * FROM playlists WHERE id = :id AND ownerUid = :uid")
    abstract suspend fun get(id: Long, uid: String): Playlist?

    @Insert
    abstract suspend fun insert(playlist: Playlist): Long

    @Update
    abstract suspend fun update(playlist: Playlist): Int

    @Query("DELETE FROM playlists WHERE id = :id AND ownerUid = :uid")
    abstract suspend fun deletePlaylist(id: Long, uid: String): Int

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    abstract suspend fun deleteItemsOf(playlistId: Long)

    /** Menghapus isi lalu playlist-nya dalam satu transaksi. */
    @Transaction
    open suspend fun deleteWithItems(id: Long, uid: String): Int {
        deleteItemsOf(id)
        return deletePlaylist(id, uid)
    }

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY createdAt")
    abstract fun observeItems(playlistId: Long): Flow<List<PlaylistItem>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertItem(item: PlaylistItem): Long

    @Query("DELETE FROM playlist_items WHERE id = :itemId AND playlistId = :playlistId")
    abstract suspend fun deleteItem(itemId: Long, playlistId: Long): Int

    @Query("UPDATE playlists SET updatedAt = :time WHERE id = :id")
    abstract suspend fun touch(id: Long, time: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE ownerUid = :uid ORDER BY createdAt DESC")
    fun observeAll(uid: String): Flow<List<Bookmark>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE ownerUid = :uid AND surahNumber = :surah)")
    fun observeExists(uid: String, surah: Int): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(bookmark: Bookmark): Long

    @Query("DELETE FROM bookmarks WHERE ownerUid = :uid AND surahNumber = :surah")
    suspend fun deleteBySurah(uid: String, surah: Int): Int

    @Query("DELETE FROM bookmarks WHERE id = :id AND ownerUid = :uid")
    suspend fun delete(id: Long, uid: String): Int
}

@Dao
interface StatsDao {
    @Query("SELECT points FROM user_stats WHERE ownerUid = :uid")
    fun observePoints(uid: String): Flow<Int?>

    @Query("SELECT points FROM user_stats WHERE ownerUid = :uid")
    suspend fun points(uid: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(stats: UserStats)
}
