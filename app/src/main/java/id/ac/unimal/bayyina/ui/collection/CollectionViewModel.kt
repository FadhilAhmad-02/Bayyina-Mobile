package id.ac.unimal.bayyina.ui.collection

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.local.PlaylistCategory
import id.ac.unimal.bayyina.data.local.PlaylistWithCount
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

enum class SortOrder { UPDATED, NAME, TARGET }

/** Hasil daftar playlist: data yang tampil dan jumlah total sebelum difilter. */
data class CollectionResult(val items: List<PlaylistWithCount>, val total: Int)

class CollectionViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = app.container.collection

    // Disimpan di SavedStateHandle: filter tetap sama setelah rotasi maupun proses dimatikan sistem.
    private val query = handle.getStateFlow(KEY_QUERY, "")
    private val category = handle.getStateFlow<String?>(KEY_CATEGORY, null)
    private val sort = handle.getStateFlow(KEY_SORT, SortOrder.UPDATED.name)

    val currentQuery: String get() = query.value
    val currentSort: SortOrder get() = SortOrder.valueOf(sort.value)

    val playlists: LiveData<UiState<CollectionResult>> = combine(
        repository.observePlaylists(), query, category, sort
    ) { list, q, cat, order ->
        val filtered = filter(list, q, cat, SortOrder.valueOf(order))
        val state: UiState<CollectionResult> = UiState.Success(CollectionResult(filtered, list.size))
        state
    }.withLoadingAndErrors().asLiveData()

    fun search(text: String) { handle[KEY_QUERY] = text }
    fun setCategory(value: PlaylistCategory?) { handle[KEY_CATEGORY] = value?.name }
    fun setSort(order: SortOrder) { handle[KEY_SORT] = order.name }

    private fun Flow<UiState<CollectionResult>>.withLoadingAndErrors() =
        onStart { emit(UiState.Loading) }.catch { emit(UiState.Error(R.string.error_database)) }

    companion object {
        private const val KEY_QUERY = "query"
        private const val KEY_CATEGORY = "category"
        private const val KEY_SORT = "sort"

        fun filter(list: List<PlaylistWithCount>, query: String, category: String?, order: SortOrder): List<PlaylistWithCount> {
            val q = query.trim()
            val result = list.filter { item ->
                val p = item.playlist
                (category == null || p.category == category) &&
                    (q.isEmpty() || p.name.contains(q, ignoreCase = true) || p.description.contains(q, ignoreCase = true))
            }
            return when (order) {
                SortOrder.UPDATED -> result.sortedByDescending { it.playlist.updatedAt }
                SortOrder.NAME -> result.sortedBy { it.playlist.name.lowercase() }
                SortOrder.TARGET -> result.sortedBy { it.playlist.targetDate }
            }
        }
    }
}
