package id.ac.unimal.bayyina.ui.collection

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.launch

/** Form tambah (Create) dan ubah (Update) playlist. */
class PlaylistFormViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = app.container.collection

    /** 0 = playlist baru; selain itu = mode edit. */
    val playlistId: Long = handle.get<Long>(PlaylistFormActivity.EXTRA_ID) ?: 0L
    val isEdit: Boolean get() = playlistId > 0

    /** Data lama untuk mengisi form saat edit (dimuat sekali). */
    private val _original = MutableLiveData<UiState<Playlist?>>()
    val original: LiveData<UiState<Playlist?>> = _original

    /** Tanggal dipilih lewat date picker; disimpan agar tidak hilang saat layar diputar. */
    var selectedDate: Long?
        get() = handle.get<Long>(KEY_DATE)
        set(value) { handle[KEY_DATE] = value }

    var selectedCategory: String?
        get() = handle.get<String>(KEY_CATEGORY)
        set(value) { handle[KEY_CATEGORY] = value }

    /** Apakah form sudah diisi dari data lama (agar tidak menimpa ketikan setelah rotasi). */
    var prefilled: Boolean
        get() = handle.get<Boolean>(KEY_PREFILLED) ?: false
        set(value) { handle[KEY_PREFILLED] = value }

    private val _save = MutableLiveData<UiState<Long>?>(null)
    val save: LiveData<UiState<Long>?> = _save

    init {
        if (isEdit) {
            _original.value = UiState.Loading
            viewModelScope.launch {
                _original.value = try {
                    val p = repository.playlist(playlistId)
                    if (p == null) UiState.Error(R.string.playlist_missing) else UiState.Success(p)
                } catch (e: Exception) {
                    UiState.Error(R.string.error_database)
                }
            }
        } else {
            _original.value = UiState.Success(null)
        }
    }

    fun save(name: String, description: String, category: String, targetDate: Long) {
        if (_save.value == UiState.Loading) return
        _save.value = UiState.Loading
        viewModelScope.launch {
            _save.value = try {
                if (isEdit) {
                    if (repository.updatePlaylist(playlistId, name, description, category, targetDate)) UiState.Success(playlistId)
                    else UiState.Error(R.string.playlist_missing)
                } else {
                    UiState.Success(repository.createPlaylist(name, description, category, targetDate))
                }
            } catch (e: Exception) {
                UiState.Error(R.string.error_database)
            }
        }
    }

    fun clearSaveError() {
        if (_save.value is UiState.Error) _save.value = null
    }

    companion object {
        private const val KEY_DATE = "date"
        private const val KEY_CATEGORY = "category"
        private const val KEY_PREFILLED = "prefilled"
    }
}
