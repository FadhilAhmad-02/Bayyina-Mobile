package id.ac.unimal.bayyina

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Looper
import org.junit.Assert.*
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.*
import org.mockito.Mockito.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = android.app.Application::class)
class QuranAudioPlayerTest {
    private lateinit var player: QuranAudioPlayer
    private val context get() = RuntimeEnvironment.getApplication()
    private val loaded = CopyOnWriteArrayList<Int>()
    private val players = mutableListOf<FakeMedia>()
    private val updates = mutableListOf<AudioPlayback>()
    private var allowed = true
    private fun file() = File(context.cacheDir, "test.mp3").apply { writeBytes(ByteArray(256)) }
    private class FakeMedia {
        val media: MediaPlayer = mock(MediaPlayer::class.java)
        lateinit var prepared: MediaPlayer.OnPreparedListener
        lateinit var completed: MediaPlayer.OnCompletionListener
        lateinit var failed: MediaPlayer.OnErrorListener
        init {
            doAnswer { prepared = it.arguments[0] as MediaPlayer.OnPreparedListener; null }.`when`(media).setOnPreparedListener(any())
            doAnswer { completed = it.arguments[0] as MediaPlayer.OnCompletionListener; null }.`when`(media).setOnCompletionListener(any())
            doAnswer { failed = it.arguments[0] as MediaPlayer.OnErrorListener; null }.`when`(media).setOnErrorListener(any())
        }
    }
    private fun setup(load: (QuranTrack) -> File = { loaded.add(it.ayah); file() }) {
        player = QuranAudioPlayer(context, load, {}, { allowed }, { updates.add(it) }, { FakeMedia().also { players.add(it) }.media })
    }
    private fun queue(first: Int=1, last: Int=7) = (first..last).map { QuranTrack(1, it, "Al-Fatihah") }
    private fun await(test: () -> Boolean) {
        repeat(200) { shadowOf(Looper.getMainLooper()).idle(); if(test()) return; Thread.sleep(10) }
        fail("Timed out waiting for audio state")
    }
    private fun ready(number: Int): FakeMedia { await { players.size >= number }; return players[number-1].also { it.prepared.onPrepared(it.media) } }
    @After fun finish() { if (::player.isInitialized) player.close() }
    @Test fun fullSurahPlaysEveryAyahInOrderAndStopsAtLast() {
        setup(); player.start(queue())
        for (n in 1..7) {
            val p = ready(n); assertEquals(AudioState.PLAYING, player.state)
            verify(p.media).start(); p.completed.onCompletion(p.media)
        }
        assertEquals((1..7).toList(), loaded.toList()); assertEquals(AudioState.COMPLETED, player.state)
        assertEquals(7, players.size); assertEquals(6, updates.last().index)
        val attrs = ArgumentCaptor.forClass(AudioAttributes::class.java)
        verify(players.first().media).setAudioAttributes(attrs.capture())
        assertEquals(AudioAttributes.USAGE_MEDIA, attrs.value.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, attrs.value.contentType)
    }
    @Test fun selectedRangeAndSingleAyahDoNotPlayOutsideSelection() {
        setup(); player.start(queue(3,4))
        for(n in 1..2) { val p=ready(n); p.completed.onCompletion(p.media) }
        assertEquals(listOf(3,4), loaded.toList()); assertEquals(AudioState.COMPLETED, player.state)
        player.start(queue(7,7)); val p=ready(3); p.completed.onCompletion(p.media)
        assertEquals(listOf(3,4,7), loaded.toList()); assertEquals(AudioState.COMPLETED, player.state)
    }
    @Test fun pauseResumeAndSkipPreserveCorrectPosition() {
        setup(); player.start(queue()); val first = ready(1)
        player.pause(); assertEquals(AudioState.PAUSED, player.state); verify(first.media).pause()
        player.resume(); verify(first.media, times(2)).start()
        player.next(); ready(2); player.previous(); ready(3)
        assertEquals(listOf(1,2,1), loaded.toList())
    }
    @Test fun stopAndReplacementIgnoreStalePlayerCallbacks() {
        setup(); player.start(queue()); val old = ready(1)
        player.start(queue(5,5)); val current=ready(2)
        old.completed.onCompletion(old.media); old.failed.onError(old.media,1,-1004); old.prepared.onPrepared(old.media)
        assertEquals(AudioState.PLAYING, player.state); assertEquals(listOf(1,5), loaded.toList())
        player.stop(); current.completed.onCompletion(current.media); current.prepared.onPrepared(current.media)
        assertEquals(AudioState.IDLE, player.state); assertEquals(2,players.size)
        verify(current.media, times(1)).start()
    }
    @Test fun stoppedDownloadCannotStartLate() {
        val started=CountDownLatch(1); val release=CountDownLatch(1)
        setup {
            started.countDown()
            try { release.await(3,TimeUnit.SECONDS) } catch (_: InterruptedException) {}
            file()
        }
        player.start(queue()); assertTrue(started.await(2,TimeUnit.SECONDS)); player.stop(); release.countDown()
        Thread.sleep(50); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(AudioState.IDLE,player.state); assertTrue(players.isEmpty())
    }
    @Test fun guestAndExpiredSessionCannotStartOrResume() {
        setup(); allowed=false; player.start(queue()); assertEquals(AudioState.ERROR,player.state); assertTrue(loaded.isEmpty())
        allowed=true; player.start(queue()); ready(1); player.pause(); allowed=false; player.resume()
        assertEquals(AudioState.ERROR,player.state); verify(players.first().media,times(1)).start()
    }
    @Test fun networkFailureCanRetrySameAyahAndFocusLossPauses() {
        var attempts=0
        setup { attempts++; if(attempts==1) throw java.io.IOException("Periksa internet."); file() }
        player.start(queue(4,5)); await { player.state==AudioState.ERROR }
        player.resume(); ready(1); assertTrue(updates.last().message.contains("ayat 4"))
        val manager=context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
        shadowOf(manager).lastAudioFocusRequest.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertEquals(AudioState.PAUSED,player.state)
    }
    @Test fun focusDeniedDoesNotStartAudioAndCanBeRetried() {
        setup()
        val manager=context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
        shadowOf(manager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        player.start(queue(1,1)); val failed=ready(1)
        assertEquals(AudioState.ERROR,player.state); verify(failed.media,never()).start()
        shadowOf(manager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        player.resume(); ready(2); assertEquals(AudioState.PLAYING,player.state)
    }
    @Test fun preparingTimeoutShowsRetryAndLatePreparedCannotPlay() {
        setup(); player.start(queue(1,1)); await { players.size==1 }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(16))
        assertEquals(AudioState.ERROR,player.state)
        players[0].prepared.onPrepared(players[0].media)
        verify(players[0].media,never()).start()
    }
    @Test fun prefetchOnlyDownloadsNextWithinSelectionWithoutStartingIt() {
        val downloaded=CopyOnWriteArrayList<Int>()
        player=QuranAudioPlayer(context, { file() }, {}, {true}, {updates.add(it)},
            {FakeMedia().also {players.add(it)}.media}, prefetch={downloaded.add(it.ayah)})
        player.start(queue(4,5)); val current=ready(1)
        await {downloaded.size==1}; assertEquals(listOf(5),downloaded.toList()); assertEquals(1,players.size)
        current.completed.onCompletion(current.media); val last=ready(2)
        last.completed.onCompletion(last.media)
        assertEquals(AudioState.COMPLETED,player.state); assertEquals(listOf(5),downloaded.toList())
    }
}
