package id.ac.unimal.bayyina.ui.collection

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistCategory
import id.ac.unimal.bayyina.databinding.ActivityPlaylistFormBinding
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.clearErrorOnType
import id.ac.unimal.bayyina.util.formatUtcDate
import id.ac.unimal.bayyina.util.hideKeyboard
import id.ac.unimal.bayyina.util.setErrorRes
import id.ac.unimal.bayyina.util.textValue
import id.ac.unimal.bayyina.util.todayUtcMillis

/** Form Create/Update playlist dengan validasi semua kolom. */
class PlaylistFormActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlaylistFormBinding
    private val viewModel: PlaylistFormViewModel by viewModels()
    private val categories = PlaylistCategory.entries
    private var originalDate: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlaylistFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(if (viewModel.isEdit) R.string.playlist_edit_title else R.string.playlist_new_title)
        binding.saveButton.setText(if (viewModel.isEdit) R.string.action_save_changes else R.string.action_save)

        binding.categoryInput.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.selectedCategory = categories.firstOrNull { getString(it.labelRes()) == label }?.name
            binding.categoryLayout.error = null
        }

        // Date picker yang masih terbuka setelah rotasi: pasang ulang listener-nya.
        @Suppress("UNCHECKED_CAST")
        val openPicker = supportFragmentManager.findFragmentByTag(DATE_PICKER) as? MaterialDatePicker<Long>
        openPicker?.addOnPositiveButtonClickListener { onDatePicked(it) }
        binding.dateInput.setOnClickListener { pickDate() }
        listOf(binding.nameLayout, binding.descriptionLayout).forEach { it.clearErrorOnType() }
        showDate()

        binding.saveButton.setOnClickListener { submit() }

        viewModel.original.observe(this) { state ->
            when (state) {
                UiState.Loading -> setLoading(true)
                is UiState.Error -> {
                    setLoading(false)
                    Toast.makeText(this, state.messageRes, Toast.LENGTH_LONG).show()
                    finish()
                }
                is UiState.Success -> {
                    setLoading(false)
                    state.data?.let { prefill(it) }
                }
            }
        }

        viewModel.save.observe(this) { state ->
            setLoading(state == UiState.Loading)
            when (state) {
                is UiState.Success -> {
                    Toast.makeText(this, if (viewModel.isEdit) R.string.playlist_updated else R.string.playlist_created, Toast.LENGTH_SHORT).show()
                    finish()
                }
                is UiState.Error -> MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.save_failed)
                    .setMessage(state.messageRes)
                    .setPositiveButton(R.string.action_ok, null)
                    .setOnDismissListener { viewModel.clearSaveError() }
                    .show()
                else -> Unit
            }
        }
    }

    private fun prefill(p: Playlist) {
        originalDate = p.targetDate
        if (viewModel.prefilled) return
        viewModel.prefilled = true
        binding.nameInput.setText(p.name)
        binding.descriptionInput.setText(p.description)
        viewModel.selectedCategory = p.category
        viewModel.selectedDate = p.targetDate
        val index = categories.indexOfFirst { it.name == p.category }
        if (index >= 0) binding.categoryInput.setText(getString(categories[index].labelRes()), false)
        showDate()
    }

    private fun showDate() {
        binding.dateInput.setText(viewModel.selectedDate?.let { formatUtcDate(it) }.orEmpty())
    }

    private fun pickDate() {
        if (supportFragmentManager.findFragmentByTag(DATE_PICKER) != null) return
        val today = todayUtcMillis()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.field_target_date)
            .setSelection(viewModel.selectedDate ?: today)
            .setCalendarConstraints(
                CalendarConstraints.Builder().setValidator(DateValidatorPointForward.from(today)).build()
            )
            .build()
        picker.addOnPositiveButtonClickListener { onDatePicked(it) }
        picker.show(supportFragmentManager, DATE_PICKER)
    }

    private fun onDatePicked(selection: Long) {
        viewModel.selectedDate = selection
        binding.dateLayout.error = null
        showDate()
    }

    override fun onResume() {
        super.onResume()
        // Adapter dipasang ulang agar daftar kategori tidak ikut tersaring setelah layar diputar.
        val labels = categories.map { getString(it.labelRes()) }
        binding.categoryInput.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, labels))
    }

    private fun submit() {
        val name = binding.nameInput.textValue()
        val description = binding.descriptionInput.textValue()
        val category = viewModel.selectedCategory
        val date = viewModel.selectedDate
        val errors = listOf(
            binding.nameLayout to Validators.playlistName(name),
            binding.descriptionLayout to Validators.description(description),
            binding.categoryLayout to Validators.required(category).let { if (it != null) R.string.error_category_required else null },
            binding.dateLayout to Validators.targetDate(date, todayUtcMillis(), originalDate)
        )
        errors.forEach { (layout, error) -> layout.setErrorRes(error) }
        if (errors.any { it.second != null } || category == null || date == null) return
        hideKeyboard()
        viewModel.save(name, description, category, date)
    }

    private fun setLoading(loading: Boolean) {
        binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.saveButton.isEnabled = !loading
    }

    companion object {
        const val EXTRA_ID = "playlist_id"
        private const val DATE_PICKER = "date_picker"

        /** id = 0 untuk playlist baru. */
        fun intent(context: Context, id: Long = 0L): Intent =
            Intent(context, PlaylistFormActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
