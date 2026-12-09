package id.ac.unimal.bayyina.ui.quran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.content.Surah
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SurahListViewModel(app: Application) : AndroidViewModel(app) {
    private val content = app.container.content

    private val source = MutableLiveData<UiState<List<Surah>>>()
    private val query = MutableLiveData("")

    /** Daftar surah yang sudah difilter sesuai kata kunci pencarian. */
    val surahs: LiveData<UiState<List<Surah>>> = MediatorLiveData<UiState<List<Surah>>>().apply {
        fun update() {
            val state = source.value ?: return
            value = if (state is UiState.Success) UiState.Success(filter(state.data, query.value.orEmpty())) else state
        }
        addSource(source) { update() }
        addSource(query) { update() }
    }

    val currentQuery: String get() = query.value.orEmpty()

    init { load() }

    fun load() {
        source.value = UiState.Loading
        viewModelScope.launch {
            source.value = try {
                UiState.Success(withContext(Dispatchers.IO) { content.surahs() })
            } catch (e: Exception) {
                UiState.Error(R.string.error_content)
            }
        }
    }

    fun search(text: String) {
        if (text != query.value) query.value = text
    }

    companion object {
        private fun normalize(value: String) = value.lowercase().replace(Regex("[^a-z0-9]"), "")

        /** Cocokkan nomor surah, nama latin (tanpa tanda baca), arti, atau nama Arab. */
        fun filter(list: List<Surah>, raw: String): List<Surah> {
            val text = raw.trim()
            if (text.isEmpty()) return list
            val key = normalize(text)
            return list.filter { s ->
                s.number.toString() == text ||
                    (key.isNotEmpty() && normalize(s.latinName).contains(key)) ||
                    s.meaning.contains(text, ignoreCase = true) ||
                    s.arabicName.contains(text)
            }
        }
    }
}
