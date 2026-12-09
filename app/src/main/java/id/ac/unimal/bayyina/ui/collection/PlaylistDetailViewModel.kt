package id.ac.unimal.bayyina.ui.collection

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.util.Event
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** Playlist beserta isinya; null pada data berarti playlist sudah dihapus. */
data class PlaylistDetail(val playlist: Playlist?, val items: List<PlaylistItem>)

class PlaylistDetailViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = app.container.collection
    val playlistId: Long = handle.get<Long>(PlaylistDetailActivity.EXTRA_ID) ?: 0L

    val detail: LiveData<UiState<PlaylistDetail>> =
        combine(repository.observePlaylist(playlistId), repository.observeItems(playlistId)) { p, items ->
            val state: UiState<PlaylistDetail> = UiState.Success(PlaylistDetail(p, items))
            state
        }.onStart { emit(UiState.Loading) }
            .catch { emit(UiState.Error(R.string.error_database)) }
            .asLiveData()

    private val _deleted = MutableLiveData<Event<Boolean>>()
    /** true = playlist berhasil dihapus (layar ditutup). */
    val deleted: LiveData<Event<Boolean>> = _deleted

    private val _message = MutableLiveData<Event<Int>>()
    val message: LiveData<Event<Int>> = _message

    fun deletePlaylist() {
        viewModelScope.launch {
            val ok = runCatching { repository.deletePlaylist(playlistId) }.getOrDefault(false)
            if (ok) _deleted.value = Event(true) else _message.value = Event(R.string.error_database)
        }
    }

    fun removeItem(item: PlaylistItem) {
        viewModelScope.launch {
            val ok = runCatching { repository.removeItem(playlistId, item.id) }.getOrDefault(false)
            _message.value = Event(if (ok) R.string.playlist_item_removed else R.string.error_database)
        }
    }
}
