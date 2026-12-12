package id.ac.unimal.bayyina.ui.prayer

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.prayer.AppError
import id.ac.unimal.bayyina.data.prayer.PrayerDay
import id.ac.unimal.bayyina.data.prayer.PrayerReminder
import id.ac.unimal.bayyina.data.prayer.PrayerTime
import id.ac.unimal.bayyina.databinding.ActivityPrayerBinding
import id.ac.unimal.bayyina.databinding.ItemPrayerTimeBinding
import id.ac.unimal.bayyina.ui.home.HomeViewModel
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.clearErrorOnType
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.hideKeyboard
import id.ac.unimal.bayyina.util.setErrorRes
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading
import id.ac.unimal.bayyina.util.textValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PrayerViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = app.container.prayer
    private val _state = MutableLiveData<UiState<PrayerDay>>()
    val state: LiveData<UiState<PrayerDay>> = _state
    val city: String get() = repository.city

    init { load(repository.city) }

    fun load(city: String) {
        _state.value = UiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val day = withContext(Dispatchers.IO) { repository.fetch(city) }
                if (!day.fromCache) repository.city = city
                PrayerReminder.refreshIfEnabled(getApplication<Application>(), day)
                UiState.Success(day)
            } catch (e: AppError) {
                UiState.Error(e.messageRes)
            } catch (e: Exception) {
                UiState.Error(R.string.prayer_error_server)
            }
        }
    }
}

/**
 * Jadwal salat (REST API) + pengingat notifikasi lokal.
 * Izin POST_NOTIFICATIONS diminta saat runtime (Android 13+); jika ditolak,
 * jadwal tetap bisa dilihat dan aplikasi berjalan normal.
 */
class PrayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPrayerBinding
    private val viewModel: PrayerViewModel by viewModels()
    private val adapter = PrayerTimeAdapter()
    private var updatingSwitch = false

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enableReminders() else onPermissionDenied()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.prayer_title)

        if (savedInstanceState == null) binding.cityInput.setText(viewModel.city)
        binding.cityLayout.clearErrorOnType()
        binding.recyclerView.adapter = adapter
        binding.loadButton.setOnClickListener { submitCity() }
        binding.cityInput.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) { submitCity(); true } else false
        }

        binding.reminderSwitch.setOnCheckedChangeListener { _, checked ->
            if (updatingSwitch) return@setOnCheckedChangeListener
            if (checked) requestReminders() else {
                PrayerReminder.disable(this)
                Snackbar.make(binding.root, R.string.reminder_disabled, Snackbar.LENGTH_SHORT).show()
            }
        }
        binding.testButton.setOnClickListener {
            if (!PrayerReminder.showTest(this)) onPermissionDenied()
        }

        viewModel.state.observe(this) { state ->
            when (state) {
                UiState.Loading -> {
                    binding.state.showLoading()
                    adapter.submit(emptyList(), null)
                    binding.dateText.text = ""
                    binding.loadButton.isEnabled = false
                }
                is UiState.Error -> {
                    binding.loadButton.isEnabled = true
                    adapter.submit(emptyList(), null)
                    binding.dateText.text = ""
                    binding.state.showError(state.messageRes) { viewModel.load(binding.cityInput.textValue().ifBlank { viewModel.city }) }
                }
                is UiState.Success -> {
                    binding.loadButton.isEnabled = true
                    binding.state.hide()
                    val day = state.data
                    binding.dateText.text = getString(R.string.prayer_date_city, day.dateReadable, day.city) +
                        if (day.fromCache) "\n" + getString(R.string.prayer_cached) else ""
                    adapter.submit(day.times, HomeViewModel.nextPrayer(day)?.key)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Sinkronkan saklar dengan status sebenarnya (izin bisa dicabut dari pengaturan HP).
        val enabled = PrayerReminder.isEnabled(this) && PrayerReminder.canNotify(this)
        setSwitch(enabled)
        binding.testButton.isEnabled = enabled
    }

    private fun setSwitch(checked: Boolean) {
        updatingSwitch = true
        binding.reminderSwitch.isChecked = checked
        updatingSwitch = false
    }

    private fun submitCity() {
        val city = binding.cityInput.textValue()
        val error = Validators.city(city)
        binding.cityLayout.setErrorRes(error)
        if (error != null) return
        hideKeyboard()
        viewModel.load(city)
    }

    private fun requestReminders() {
        if ((viewModel.state.value as? UiState.Success)?.data == null) {
            setSwitch(false)
            Snackbar.make(binding.root, R.string.reminder_need_schedule, Snackbar.LENGTH_LONG).show()
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        when {
            !needsPermission -> enableReminders()
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.permission_notification_title)
                    .setMessage(R.string.permission_notification_rationale)
                    .setNegativeButton(R.string.action_cancel) { _, _ -> setSwitch(false) }
                    .setPositiveButton(R.string.action_continue) { _, _ -> launchNotificationPermission() }
                    .setOnCancelListener { setSwitch(false) }
                    .show()
            }
            else -> launchNotificationPermission()
        }
    }

    private fun launchNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun enableReminders() {
        val day = (viewModel.state.value as? UiState.Success)?.data
        if (day == null || !PrayerReminder.canNotify(this)) { onPermissionDenied(); return }
        PrayerReminder.enable(this, day)
        setSwitch(true)
        binding.testButton.isEnabled = true
        Snackbar.make(binding.root, getString(R.string.reminder_enabled, day.city), Snackbar.LENGTH_LONG).show()
    }

    /** Izin ditolak: matikan saklar, jelaskan, tawarkan membuka pengaturan. Aplikasi tetap berjalan. */
    private fun onPermissionDenied() {
        setSwitch(false)
        binding.testButton.isEnabled = false
        Snackbar.make(binding.root, R.string.permission_notification_denied, Snackbar.LENGTH_LONG)
            .setAction(R.string.action_settings) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
            .show()
    }
}

class PrayerTimeAdapter : RecyclerView.Adapter<PrayerTimeAdapter.Holder>() {
    class Holder(val binding: ItemPrayerTimeBinding) : RecyclerView.ViewHolder(binding.root)

    private var items: List<PrayerTime> = emptyList()
    private var nextKey: String? = null

    @android.annotation.SuppressLint("NotifyDataSetChanged") // daftar selalu 6 item, diganti sekaligus
    fun submit(list: List<PrayerTime>, next: String?) {
        items = list
        nextKey = next
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPrayerTimeBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val isNext = item.key == nextKey
        with(holder.binding) {
            label.text = if (isNext) ctx.getString(R.string.prayer_next_label, ctx.getString(item.labelRes)) else ctx.getString(item.labelRes)
            time.text = item.time
            val density = ctx.resources.displayMetrics.density
            card.strokeWidth = ((if (isNext) 2 else 1) * density).toInt()
            card.strokeColor = ContextCompat.getColor(ctx, if (isNext) R.color.highlight_stroke else R.color.outline_soft)
            card.setCardBackgroundColor(
                if (isNext) ContextCompat.getColor(ctx, R.color.highlight_fill) else android.graphics.Color.TRANSPARENT
            )
        }
    }
}
