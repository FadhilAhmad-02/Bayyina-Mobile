package id.ac.unimal.bayyina

import id.ac.unimal.bayyina.data.prayer.PrayerRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PrayerParseTest {
    @Test fun parsesAlAdhanResponse() {
        val data = JSONObject(
            """{"timings":{"Fajr":"05:01","Sunrise":"06:17","Dhuhr":"12:22 (WIB)","Asr":"15:45","Maghrib":"18:23","Isha":"19:35"},
               "date":{"readable":"09 Dec 2026"},"meta":{"timezone":"Asia/Jakarta"}}"""
        )
        val day = PrayerRepository.parse("Lhokseumawe", data)
        assertEquals(6, day.times.size)
        assertEquals("12:22", day.times.first { it.key == "Dhuhr" }.time)
        assertEquals("Asia/Jakarta", day.timezone)
        assertEquals("09 Dec 2026", day.dateReadable)
    }
}
