package id.ac.unimal.bayyina

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.*
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class AudioFileStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val track = QuranTrack(2, 255, "Al-Baqarah")
    private val mp3 = byteArrayOf(0xff.toByte(), 0xfb.toByte(), 0x90.toByte()) + ByteArray(2048)
    private fun response(code: Int = 200, type: String = "audio/mpeg", body: ByteArray = mp3, length: Long = body.size.toLong()): HttpURLConnection {
        val c = mock(HttpURLConnection::class.java)
        `when`(c.responseCode).thenReturn(code); `when`(c.contentType).thenReturn(type)
        `when`(c.contentLengthLong).thenReturn(length); `when`(c.inputStream).thenAnswer { ByteArrayInputStream(body) }
        return c
    }
    @Test fun failedPrimaryFallsBackAndValidFileIsReused() {
        val urls = mutableListOf<String>()
        val store = AudioFileStore(temp.root) { urls.add(it.toString()); if (urls.size == 1) response(503) else response() }
        val sources = listOf("https://primary.test/ayat.mp3", "https://backup.test/002255.mp3")
        val file = store.load(track, sources)
        assertArrayEquals(mp3, file.readBytes()); assertEquals(sources, urls)
        assertEquals(file, store.load(track, sources)); assertEquals(2, urls.size)
        assertFalse(temp.root.listFiles()!!.any { it.extension == "part" })
    }
    @Test fun htmlAndTruncatedDownloadsNeverBecomeCachedAudio() {
        for (reply in listOf(response(type="text/html"), response(body=ByteArray(256)), response(length=5000))) {
            val store = AudioFileStore(temp.root) { reply }
            try { store.load(track, listOf("https://audio.test/1.mp3")); fail("Expected invalid audio to fail") } catch (_: IOException) {}
            assertEquals(0, temp.root.listFiles()!!.size)
        }
    }
    @Test fun redirectToInsecureHttpIsRejected() {
        val redirect = response(302)
        `when`(redirect.getHeaderField("Location")).thenReturn("http://insecure.test/1.mp3")
        val urls = mutableListOf<URL>()
        val store = AudioFileStore(temp.root) { urls.add(it); redirect }
        try { store.load(track, listOf("https://audio.test/1.mp3")); fail("Expected HTTPS-only policy") } catch (_: IOException) {}
        assertEquals(1, urls.size); assertEquals(0, temp.root.listFiles()!!.size)
    }
    @Test fun cacheEvictsOldAudioAndDoesNotExceed32MiB() {
        repeat(5) { i -> java.io.RandomAccessFile(java.io.File(temp.root, "old-$i.mp3"), "rw").use { it.setLength(8L*1024*1024) } }
        val file = AudioFileStore(temp.root) { response() }.load(track, listOf("https://audio.test/1.mp3"))
        assertTrue(file.exists()); assertTrue(temp.root.listFiles()!!.sumOf { it.length() } <= 32L*1024*1024)
    }
}
