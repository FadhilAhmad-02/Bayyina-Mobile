package id.ac.unimal.bayyina.ui.quran

import android.app.Application
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.AudioFileStore
import id.ac.unimal.bayyina.AudioPlayback
import id.ac.unimal.bayyina.AudioState
import id.ac.unimal.bayyina.QuranAudioPlayer
import id.ac.unimal.bayyina.QuranTrack
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.content.Ayah
import id.ac.unimal.bayyina.data.content.ContentRepository
import id.ac.unimal.bayyina.data.content.Surah
import id.ac.unimal.bayyina.util.Event
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class SurahDetail(val surah: Surah, val ayahs: List<Ayah>)

/**
 * Data surah dan pemutar audio disimpan di ViewModel sehingga
 * bacaan maupun audio tidak hilang/berhenti ketika layar diputar.
 */
class SurahDetailViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val container = app.container
    val surahNumber: Int = handle.get<Int>(SurahDetailActivity.EXTRA_SURAH)?.coerceIn(1, 114) ?: 1

    private val _detail = MutableLiveData<UiState<SurahDetail>>()
    val detail: LiveData<UiState<SurahDetail>> = _detail

    val bookmarked: LiveData<Boolean> = container.collection.observeBookmarked(surahNumber).asLiveData()

    private val _playback = MutableLiveData(AudioPlayback(AudioState.IDLE, ""))
    val playback: LiveData<AudioPlayback> = _playback

    private val _message = MutableLiveData<Event<Int>>()
    val message: LiveData<Event<Int>> = _message

    /** Rentang yang sedang diputar: (awal, akhir). */
    var activeRange: Pair<Int, Int>? = null
        private set

    private val audioFiles = AudioFileStore(File(app.cacheDir, "quran-audio"))
    private val player: QuranAudioPlayer by lazy {
        QuranAudioPlayer(
            context = app,
            load = { track -> loadAudio(track) },
            cancelLoad = { audioFiles.cancel() },
            authorized = { container.auth.isLoggedIn },
            changed = { playback -> publish(playback) },
            invalidFile = { audioFiles.invalidate(it) },
            prefetch = { track -> loadAudio(track) }
        )
    }

    init { load() }

    fun load() {
        _detail.value = UiState.Loading
        viewModelScope.launch {
            _detail.value = try {
                val data = withContext(Dispatchers.IO) {
                    SurahDetail(container.content.surah(surahNumber), container.content.ayahs(surahNumber))
                }
                container.preferences.saveLastRead(container.auth.uid, surahNumber, data.surah.latinName)
                UiState.Success(data)
            } catch (e: Exception) {
                UiState.Error(R.string.error_content)
            }
        }
    }

    fun toggleBookmark() {
        val data = (detail.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            if (bookmarked.value == true) {
                container.collection.removeBookmarkBySurah(surahNumber)
                _message.value = Event(R.string.bookmark_removed)
            } else {
                container.collection.addBookmark(surahNumber, data.surah.latinName, data.surah.arabicName)
                _message.value = Event(R.string.bookmark_added)
            }
        }
    }

    // ---- Audio ----

    private fun loadAudio(track: QuranTrack): File {
        val ayah = container.content.ayah(track.surah, track.ayah)
        val fallback = String.format(Locale.ROOT, ContentRepository.FALLBACK_AUDIO, track.surah, track.ayah)
        return audioFiles.load(track, listOf(ayah.audioUrl, fallback).filter { it.startsWith("https://") })
    }

    private fun publish(playback: AudioPlayback) {
        if (Looper.myLooper() == Looper.getMainLooper()) _playback.value = playback else _playback.postValue(playback)
    }

    /** Putar/jeda/lanjutkan rentang ayat. Menekan lagi rentang yang sama berfungsi sebagai jeda/lanjut. */
    fun playRange(start: Int, end: Int) {
        val data = (detail.value as? UiState.Success)?.data ?: return
        val range = start to end
        val state = player.state
        when {
            activeRange == range && state in listOf(AudioState.PLAYING, AudioState.LOADING) -> player.pause()
            activeRange == range && state == AudioState.PAUSED -> player.resume()
            else -> {
                activeRange = range
                player.start((start..end).map { QuranTrack(surahNumber, it, data.surah.latinName) })
            }
        }
    }

    fun playAll() {
        val data = (detail.value as? UiState.Success)?.data ?: return
        playRange(1, data.surah.ayahCount)
    }

    fun togglePause() {
        when (player.state) {
            AudioState.PLAYING, AudioState.LOADING -> player.pause()
            AudioState.PAUSED, AudioState.ERROR -> player.resume()
            else -> Unit
        }
    }

    fun next() = player.next()
    fun previous() = player.previous()
    fun stop() { player.stop(); activeRange = null }
    fun pause() = player.pause()

    override fun onCleared() {
        player.close()
        super.onCleared()
    }
}
