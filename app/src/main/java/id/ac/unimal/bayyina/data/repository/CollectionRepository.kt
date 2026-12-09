package id.ac.unimal.bayyina.data.repository

import id.ac.unimal.bayyina.data.local.AppDatabase
import id.ac.unimal.bayyina.data.local.Bookmark
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.data.local.PlaylistWithCount
import id.ac.unimal.bayyina.data.local.UserStats
import kotlinx.coroutines.flow.Flow

/** CRUD playlist (entitas utama), isi playlist, bookmark, dan poin kuis — semua per pengguna. */
class CollectionRepository(db: AppDatabase, private val auth: AuthRepository) {
    private val playlists = db.playlistDao()
    private val bookmarks = db.bookmarkDao()
    private val stats = db.statsDao()
    private val uid get() = auth.uid

    // ---- Playlist ----
    fun observePlaylists(): Flow<List<PlaylistWithCount>> = playlists.observeAll(uid)
    suspend fun allPlaylists(): List<Playlist> = playlists.getAll(uid)
    fun observePlaylist(id: Long): Flow<Playlist?> = playlists.observe(id, uid)
    suspend fun playlist(id: Long): Playlist? = playlists.get(id, uid)

    suspend fun createPlaylist(name: String, description: String, category: String, targetDate: Long): Long {
        val now = System.currentTimeMillis()
        return playlists.insert(
            Playlist(
                ownerUid = uid, name = name, description = description, category = category,
                targetDate = targetDate, createdAt = now, updatedAt = now
            )
        )
    }

    suspend fun updatePlaylist(id: Long, name: String, description: String, category: String, targetDate: Long): Boolean {
        val old = playlists.get(id, uid) ?: return false
        return playlists.update(
            old.copy(
                name = name, description = description, category = category,
                targetDate = targetDate, updatedAt = System.currentTimeMillis()
            )
        ) > 0
    }

    suspend fun deletePlaylist(id: Long): Boolean = playlists.deleteWithItems(id, uid) > 0

    // ---- Isi playlist ----
    fun observeItems(playlistId: Long): Flow<List<PlaylistItem>> = playlists.observeItems(playlistId)

    /** @return false jika bacaan sudah ada di playlist tersebut. */
    suspend fun addItem(playlistId: Long, type: String, reference: String, title: String, preview: String): Boolean {
        playlists.get(playlistId, uid) ?: return false
        val now = System.currentTimeMillis()
        val id = playlists.insertItem(
            PlaylistItem(playlistId = playlistId, type = type, reference = reference, title = title, preview = preview.take(600), createdAt = now)
        )
        if (id > 0) playlists.touch(playlistId, now)
        return id > 0
    }

    suspend fun removeItem(playlistId: Long, itemId: Long): Boolean {
        playlists.get(playlistId, uid) ?: return false
        return playlists.deleteItem(itemId, playlistId) > 0
    }

    // ---- Bookmark ----
    fun observeBookmarks(): Flow<List<Bookmark>> = bookmarks.observeAll(uid)
    fun observeBookmarked(surah: Int): Flow<Boolean> = bookmarks.observeExists(uid, surah)

    suspend fun addBookmark(surah: Int, name: String, arabic: String) {
        bookmarks.insert(Bookmark(ownerUid = uid, surahNumber = surah, surahName = name, arabicName = arabic, createdAt = System.currentTimeMillis()))
    }

    suspend fun removeBookmarkBySurah(surah: Int) = bookmarks.deleteBySurah(uid, surah)
    suspend fun removeBookmark(id: Long) = bookmarks.delete(id, uid)

    // ---- Poin kuis ----
    fun observePoints(): Flow<Int?> = stats.observePoints(uid)

    /** Menambah/mengurangi poin, minimal 0. */
    suspend fun addPoints(delta: Int): Int {
        val value = ((stats.points(uid) ?: 0) + delta).coerceAtLeast(0)
        stats.save(UserStats(uid, value))
        return value
    }
}
