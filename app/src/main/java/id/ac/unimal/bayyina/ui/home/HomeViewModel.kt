package id.ac.unimal.bayyina.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.prayer.AppError
import id.ac.unimal.bayyina.data.prayer.PrayerDay
import id.ac.unimal.bayyina.data.prayer.PrayerReminder
import id.ac.unimal.bayyina.data.prayer.PrayerTime
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.ZoneId

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val prayerRepository = app.container.prayer

    private val _prayer = MutableLiveData<UiState<PrayerDay>>()
    val prayer: LiveData<UiState<PrayerDay>> = _prayer

    init { loadPrayer() }

    fun loadPrayer() {
        if (_prayer.value == UiState.Loading) return
        _prayer.value = UiState.Loading
        viewModelScope.launch {
            _prayer.value = try {
                val day = withContext(Dispatchers.IO) { prayerRepository.fetch() }
                PrayerReminder.refreshIfEnabled(getApplication<Application>(), day)
                UiState.Success(day)
            } catch (e: AppError) {
                UiState.Error(e.messageRes)
            } catch (e: Exception) {
                UiState.Error(R.string.prayer_error_server)
            }
        }
    }

    companion object {
        /** Waktu salat berikutnya (Sunrise dilewati). Null berarti semua sudah lewat: Subuh besok. */
        fun nextPrayer(day: PrayerDay): PrayerTime? {
            val zone = runCatching { ZoneId.of(day.timezone) }.getOrDefault(ZoneId.of("Asia/Jakarta"))
            val now = LocalTime.now(zone)
            return day.times.filter { it.key in PrayerReminder.REMINDER_KEYS }
                .firstOrNull { runCatching { LocalTime.parse(it.time) }.getOrNull()?.isAfter(now) == true }
        }
    }
}
