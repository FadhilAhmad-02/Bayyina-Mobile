package id.ac.unimal.bayyina.data.prayer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import id.ac.unimal.bayyina.R
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Kesalahan yang ditampilkan ke pengguna lewat string resource. */
class AppError(val messageRes: Int, cause: Throwable? = null) : Exception(cause)

data class PrayerTime(val key: String, val labelRes: Int, val time: String)

data class PrayerDay(
    val city: String,
    val dateReadable: String,
    val timezone: String,
    val times: List<PrayerTime>,
    /** true bila data diambil dari simpanan terakhir karena internet tidak tersedia. */
    val fromCache: Boolean = false
)

/** Jadwal salat dari REST API AlAdhan (metode 20 = Kementerian Agama RI). */
class PrayerRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    var city: String
        get() = prefs.getString(KEY_CITY, DEFAULT_CITY) ?: DEFAULT_CITY
        set(value) { prefs.edit().putString(KEY_CITY, value).apply() }

    /** Blocking: panggil dari Dispatchers.IO. */
    fun fetch(city: String = this.city): PrayerDay {
        if (!isOnline()) return cached(city) ?: throw AppError(R.string.error_offline)
        val date = LocalDate.now(ZoneId.of("Asia/Jakarta")).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
        val url = URL(
            "https://api.aladhan.com/v1/timingsByCity/$date?city=${URLEncoder.encode(city, "UTF-8")}" +
                "&country=Indonesia&method=20"
        )
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            val code = connection.responseCode
            if (code == 400 || code == 404) throw AppError(R.string.prayer_error_city)
            if (code != 200) throw AppError(R.string.prayer_error_server)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            if (root.optInt("code") != 200) throw AppError(R.string.prayer_error_city)
            val day = parse(city, root.getJSONObject("data"))
            prefs.edit().putString(KEY_CACHE_JSON, root.getJSONObject("data").toString()).putString(KEY_CACHE_CITY, city).apply()
            return day
        } catch (e: AppError) {
            throw e
        } catch (e: IOException) {
            return cached(city) ?: throw AppError(R.string.error_network, e)
        } catch (e: Exception) {
            throw AppError(R.string.prayer_error_server, e)
        } finally {
            connection.disconnect()
        }
    }

    private fun cached(city: String): PrayerDay? {
        if (prefs.getString(KEY_CACHE_CITY, null) != city) return null
        val json = prefs.getString(KEY_CACHE_JSON, null) ?: return null
        return runCatching { parse(city, JSONObject(json)).copy(fromCache = true) }.getOrNull()
    }

    private fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        const val DEFAULT_CITY = "Lhokseumawe"
        private const val KEY_CITY = "city"
        private const val KEY_CACHE_JSON = "cache_json"
        private const val KEY_CACHE_CITY = "cache_city"

        /** Urutan dan label waktu salat yang ditampilkan. Sunrise bukan waktu salat (tanpa pengingat). */
        val ORDER = listOf(
            "Fajr" to R.string.prayer_fajr,
            "Sunrise" to R.string.prayer_sunrise,
            "Dhuhr" to R.string.prayer_dhuhr,
            "Asr" to R.string.prayer_asr,
            "Maghrib" to R.string.prayer_maghrib,
            "Isha" to R.string.prayer_isha
        )

        fun parse(city: String, data: JSONObject): PrayerDay {
            val timings = data.getJSONObject("timings")
            val times = ORDER.map { (key, label) -> PrayerTime(key, label, timings.getString(key).substringBefore(' ').trim()) }
            return PrayerDay(
                city = city,
                dateReadable = data.optJSONObject("date")?.optString("readable").orEmpty(),
                timezone = data.optJSONObject("meta")?.optString("timezone").orEmpty().ifBlank { "Asia/Jakarta" },
                times = times
            )
        }
    }
}
