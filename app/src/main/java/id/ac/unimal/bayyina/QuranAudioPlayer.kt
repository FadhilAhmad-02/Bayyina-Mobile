package id.ac.unimal.bayyina

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

data class QuranTrack(val surah: Int, val ayah: Int, val name: String) {
    val title: String get() = "$name · ayat $ayah"
}
enum class AudioState { IDLE, LOADING, PLAYING, PAUSED, ERROR, COMPLETED }
data class AudioPlayback(val state: AudioState, val message: String, val index: Int = 0, val count: Int = 0, val track: QuranTrack? = null)

/** Foreground playback: completion advances exactly one ayah; cancelled callbacks cannot restart it. */
class QuranAudioPlayer(
    context: Context,
    private val load: (QuranTrack) -> File,
    private val cancelLoad: () -> Unit,
    private val authorized: () -> Boolean,
    private val changed: (AudioPlayback) -> Unit,
    private val createMedia: () -> MediaPlayer = { MediaPlayer() },
    private val invalidFile: (QuranTrack) -> Unit = {},
    private val prefetch: ((QuranTrack) -> Unit)? = null
) {
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener({ change ->
            // Explicit resume avoids surprise playback after a call or another app's audio.
            if (change < 0 && state in listOf(AudioState.PLAYING, AudioState.LOADING)) pause()
        }, handler).build()
    private var focusHeld = false
    private var media: MediaPlayer? = null
    private var pending: Future<*>? = null
    private var prefetchJob: Future<*>? = null
    private var timeout: Runnable? = null
    private var generation = 0
    private var closed = false
    private var tracks = emptyList<QuranTrack>()
    private var index = 0
    var state: AudioState = AudioState.IDLE
        private set

    fun start(queue: List<QuranTrack>) {
        if (closed) return
        stop()
        if (queue.isEmpty()) return
        tracks = queue.toList(); index = 0
        if (!authorized()) { fail("Masuk ke akun terlebih dahulu untuk memutar audio."); return }
        prepareCurrent()
    }
    fun pause() {
        if (state !in listOf(AudioState.PLAYING, AudioState.LOADING)) return
        if (state == AudioState.PLAYING) runCatching { media?.pause() } else cancelCurrent()
        abandonFocus()
        update(AudioState.PAUSED, "Dijeda · ${tracks[index].title}")
    }
    fun resume() {
        if (state !in listOf(AudioState.PAUSED, AudioState.ERROR) || closed) return
        if (!authorized()) { fail("Sesi berakhir. Masuk kembali untuk memutar audio."); return }
        val current = media
        if (state == AudioState.PAUSED && current != null) {
            if (!gainFocus()) return
            try { current.start(); update(AudioState.PLAYING, "Memutar ${tracks[index].title}") }
            catch (_: Exception) { fail("Audio gagal dilanjutkan. Tekan Coba lagi.") }
        } else prepareCurrent()
    }
    fun previous() { if (tracks.isNotEmpty() && index > 0) { index--; prepareCurrent() } }
    fun next() { if (tracks.isNotEmpty() && index < tracks.lastIndex) { index++; prepareCurrent() } }
    fun stop() { cancelCurrent(); abandonFocus(); tracks = emptyList(); index = 0; update(AudioState.IDLE, "") }
    fun close() { stop(); closed = true; worker.shutdownNow() }

    private fun prepareCurrent() {
        cancelCurrent()
        if (closed || tracks.isEmpty()) return
        if (!authorized()) { fail("Sesi berakhir. Masuk kembali untuk memutar audio."); return }
        val id = generation
        val track = tracks[index]
        update(AudioState.LOADING, "Menyiapkan ${track.title}…")
        pending = worker.submit {
            val result = runCatching { load(track) }
            handler.post {
                if (id != generation || closed) return@post
                pending = null
                if (!authorized()) { fail("Sesi berakhir. Masuk kembali untuk memutar audio."); return@post }
                result.onSuccess { file -> prepareFile(file, id) }
                    .onFailure { fail(it.message ?: "Audio gagal dimuat. Periksa internet lalu tekan Coba lagi.") }
            }
        }
    }
    private fun prepareFile(file: File, id: Int) {
        try {
            val player = createMedia(); media = player
            player.setAudioAttributes(attributes)
            player.setVolume(1f, 1f)
            player.setOnPreparedListener {
                if (id != generation || media !== it || closed) return@setOnPreparedListener
                clearTimeout()
                if (!authorized()) { fail("Sesi berakhir. Masuk kembali untuk memutar audio."); return@setOnPreparedListener }
                if (!gainFocus()) return@setOnPreparedListener
                try {
                    it.start(); update(AudioState.PLAYING, "Memutar ${tracks[index].title}")
                    val next = tracks.getOrNull(index + 1)
                    if (next != null && prefetch != null) prefetchJob = worker.submit { runCatching { prefetch?.invoke(next) } }
                }
                catch (_: Exception) { fail("Audio tidak dapat dimulai. Tekan Coba lagi.") }
            }
            player.setOnCompletionListener {
                if (id == generation && media === it && state == AudioState.PLAYING) {
                    if (index < tracks.lastIndex) { index++; prepareCurrent() }
                    else { cancelCurrent(); abandonFocus(); update(AudioState.COMPLETED, "Selesai · ${tracks.last().title}") }
                }
            }
            player.setOnErrorListener { failed, what, extra ->
                if (id == generation && media === failed) {
                    invalidFile(tracks[index])
                    fail("Audio gagal diputar (kode $what/$extra). Tekan Coba lagi.")
                }
                true
            }
            // Decoding a complete local file avoids device-specific network/TLS streaming failures.
            file.inputStream().use { player.setDataSource(it.fd) }
            timeout = Runnable { if (id == generation && state == AudioState.LOADING) fail("Audio terlalu lama disiapkan. Tekan Coba lagi.") }
            handler.postDelayed(timeout!!, 15_000)
            player.prepareAsync()
        } catch (_: Exception) { fail("Audio tidak dapat dibuka. Tekan Coba lagi.") }
    }
    private fun gainFocus(): Boolean {
        if (focusHeld) return true
        focusHeld = manager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!focusHeld) fail("Suara sedang digunakan aplikasi lain. Tutup pemutar lain lalu tekan Coba lagi.")
        return focusHeld
    }
    private fun abandonFocus() { if (focusHeld) manager.abandonAudioFocusRequest(focus); focusHeld = false }
    private fun clearTimeout() { timeout?.let { handler.removeCallbacks(it) }; timeout = null }
    private fun cancelCurrent() {
        generation++
        clearTimeout(); pending?.cancel(true); pending = null
        prefetchJob?.cancel(true); prefetchJob = null; cancelLoad()
        val old = media; media = null
        runCatching { old?.release() }
    }
    private fun fail(message: String) { cancelCurrent(); abandonFocus(); update(AudioState.ERROR, message) }
    private fun update(value: AudioState, message: String) { state = value; changed(AudioPlayback(value, message, index, tracks.size, tracks.getOrNull(index))) }
}
