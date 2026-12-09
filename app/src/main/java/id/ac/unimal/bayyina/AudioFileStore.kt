package id.ac.unimal.bayyina

import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** Download complete MP3s before handing them to Android's decoder. Never cache error pages. */
class AudioFileStore(
    private val directory: File,
    private val connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    @Volatile private var active: HttpURLConnection? = null
    fun cancel() { active?.disconnect() }
    fun invalidate(track: QuranTrack) { File(directory, "alafasy-${track.surah}-${track.ayah}.mp3").delete() }

    fun load(track: QuranTrack, sources: List<String>): File {
        directory.mkdirs()
        val target = File(directory, "alafasy-${track.surah}-${track.ayah}.mp3")
        if (target.exists() && validMp3(target)) { target.setLastModified(System.currentTimeMillis()); return target }
        var failure: Exception? = null
        for (source in sources.distinct()) {
            interrupted()
            val temp = File.createTempFile("ayah-", ".part", directory)
            try {
                download(source, temp)
                if (!validMp3(temp)) throw IOException("Sumber audio tidak mengirim berkas MP3.")
                if (!temp.renameTo(target)) throw IOException("Audio tidak dapat disimpan sementara.")
                prune(target)
                return target
            } catch (e: Exception) {
                interrupted()
                failure = e
            } finally { temp.delete() }
        }
        throw IOException("Audio belum dapat diunduh. Periksa internet lalu tekan Coba lagi.", failure)
    }

    private fun download(source: String, target: File) {
        var url = URL(source)
        val deadline = System.nanoTime() + 45_000_000_000L
        repeat(6) {
            interrupted()
            if (url.protocol != "https") throw IOException("Sumber audio harus HTTPS.")
            val connection = connect(url)
            active = connection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", "Bayyina-Android/1.4.0")
                connection.setRequestProperty("Accept", "audio/mpeg, application/octet-stream;q=0.9")
                val code = connection.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    url = URL(url, connection.getHeaderField("Location") ?: throw IOException("Alamat audio tidak valid."))
                    return@repeat
                }
                if (code != 200) throw IOException("Penyedia audio merespons HTTP $code.")
                if (connection.contentLengthLong > MAX_FILE) throw IOException("Berkas audio terlalu besar.")
                val type = connection.contentType.orEmpty().lowercase()
                if (type.contains("text/") || type.contains("json")) throw IOException("Sumber mengirim halaman kesalahan.")
                var count = 0L
                connection.inputStream.use { input -> target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        interrupted()
                        if (System.nanoTime() > deadline) throw IOException("Unduhan audio terlalu lama.")
                        val n = input.read(buffer)
                        if (n < 0) break
                        count += n
                        if (count > MAX_FILE) throw IOException("Berkas audio terlalu besar.")
                        output.write(buffer, 0, n)
                    }
                } }
                if (connection.contentLengthLong > 0 && count != connection.contentLengthLong) throw IOException("Unduhan audio belum lengkap.")
                return
            } finally {
                if (active === connection) active = null
                connection.disconnect()
            }
        }
        throw IOException("Pengalihan sumber audio terlalu banyak.")
    }

    private fun interrupted() { if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Audio dibatalkan.") }
    private fun validMp3(file: File): Boolean {
        if (file.length() < 128) return false
        return file.inputStream().use { input ->
            val bytes = ByteArray(3); input.read(bytes)
            String(bytes, Charsets.US_ASCII) == "ID3" || ((bytes[0].toInt() and 255) == 255 && (bytes[1].toInt() and 224) == 224)
        }
    }
    private fun prune(keep: File) {
        val files = directory.listFiles()?.filter { it.extension == "mp3" }?.sortedBy { it.lastModified() } ?: return
        var size = files.sumOf { it.length() }
        for (file in files) if (size > MAX_CACHE && file != keep) { val length = file.length(); if (file.delete()) size -= length }
    }
    companion object { private const val MAX_FILE = 8L * 1024 * 1024; private const val MAX_CACHE = 32L * 1024 * 1024 }
}
