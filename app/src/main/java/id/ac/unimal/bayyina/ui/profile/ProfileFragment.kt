package id.ac.unimal.bayyina.ui.profile

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.BuildConfig
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.prayer.PrayerReminder
import id.ac.unimal.bayyina.data.repository.AuthException
import id.ac.unimal.bayyina.databinding.DialogEditNameBinding
import id.ac.unimal.bayyina.databinding.FragmentProfileBinding
import id.ac.unimal.bayyina.ui.auth.LoginActivity
import id.ac.unimal.bayyina.ui.prayer.PrayerActivity
import id.ac.unimal.bayyina.util.Event
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.clearErrorOnType
import id.ac.unimal.bayyina.util.decodeSampledBitmap
import id.ac.unimal.bayyina.util.setErrorRes
import id.ac.unimal.bayyina.util.textValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app.container
    private val uid = container.auth.uid

    private val _name = MutableLiveData(container.auth.currentUser?.displayName.orEmpty())
    val name: LiveData<String> = _name
    val email: String get() = container.auth.currentUser?.email.orEmpty()
    val points: LiveData<Int?> = container.collection.observePoints().asLiveData()

    private val _photo = MutableLiveData<Bitmap?>()
    val photo: LiveData<Bitmap?> = _photo

    private val _busy = MutableLiveData(false)
    val busy: LiveData<Boolean> = _busy

    private val _message = MutableLiveData<Event<Int>>()
    val message: LiveData<Event<Int>> = _message

    init {
        viewModelScope.launch {
            _photo.value = withContext(Dispatchers.IO) { runCatching { container.preferences.loadPhoto(uid) }.getOrNull() }
        }
    }

    fun updateName(newName: String) {
        _busy.value = true
        viewModelScope.launch {
            try {
                container.auth.updateName(newName)
                _name.value = newName
                _message.value = Event(R.string.profile_name_updated)
            } catch (e: AuthException) {
                _message.value = Event(e.messageRes)
            } catch (e: Exception) {
                _message.value = Event(R.string.auth_error_generic)
            } finally {
                _busy.value = false
            }
        }
    }

    fun updatePhoto(uri: Uri) {
        _busy.value = true
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val decoded = getApplication<Application>().decodeSampledBitmap(uri, 512) ?: return@runCatching null
                    container.preferences.savePhoto(uid, decoded)
                    decoded
                }.getOrNull()
            }
            if (bitmap != null) {
                _photo.value = bitmap
                _message.value = Event(R.string.profile_photo_updated)
            } else {
                _message.value = Event(R.string.photo_unreadable)
            }
            _busy.value = false
        }
    }

    fun logout() {
        PrayerReminder.disable(getApplication<Application>())
        container.auth.logout()
    }
}

/** Tab Akun: profil, ubah nama & foto, mode gelap, pengingat, tentang, dan logout. */
class ProfileFragment : Fragment() {
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ProfileViewModel by viewModels()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.updatePhoto(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.email.text = viewModel.email
        viewModel.name.observe(viewLifecycleOwner) { binding.name.text = it.ifBlank { getString(R.string.profile_no_name) } }
        viewModel.points.observe(viewLifecycleOwner) { binding.points.text = getString(R.string.points_count, it ?: 0) }
        viewModel.photo.observe(viewLifecycleOwner) { bitmap ->
            if (bitmap != null) {
                binding.avatar.imageTintList = null // foto asli tanpa pewarnaan ikon
                binding.avatar.setImageBitmap(bitmap)
                binding.avatar.setPadding(0, 0, 0, 0)
            }
        }
        viewModel.busy.observe(viewLifecycleOwner) { busy ->
            binding.editNameButton.isEnabled = !busy
            binding.photoButton.isEnabled = !busy
        }
        viewModel.message.observe(viewLifecycleOwner) { event ->
            event.consume()?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show() }
        }

        binding.editNameButton.setOnClickListener { showEditName() }
        binding.photoButton.setOnClickListener {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.themeButton.setOnClickListener { showThemeDialog() }
        binding.reminderButton.setOnClickListener { startActivity(Intent(requireContext(), PrayerActivity::class.java)) }
        binding.aboutButton.setOnClickListener { showAbout() }
        binding.logoutButton.setOnClickListener { confirmLogout() }
        updateThemeLabel()
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.nav_profile)
    }

    private fun themeLabel(mode: Int) = when (mode) {
        AppCompatDelegate.MODE_NIGHT_NO -> R.string.theme_light
        AppCompatDelegate.MODE_NIGHT_YES -> R.string.theme_dark
        else -> R.string.theme_system
    }

    private fun updateThemeLabel() {
        val mode = requireContext().container.preferences.themeMode
        binding.themeButton.text = getString(R.string.profile_theme, getString(themeLabel(mode)))
    }

    private fun showThemeDialog() {
        val prefs = requireContext().container.preferences
        val modes = listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)
        val labels = modes.map { getString(themeLabel(it)) }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.theme_title)
            .setSingleChoiceItems(labels, modes.indexOf(prefs.themeMode).coerceAtLeast(0)) { dialog, which ->
                dialog.dismiss()
                prefs.themeMode = modes[which] // Activity dibuat ulang otomatis dengan tema baru.
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun showEditName() {
        val dialogBinding = DialogEditNameBinding.inflate(layoutInflater)
        dialogBinding.nameInput.setText(viewModel.name.value)
        dialogBinding.nameLayout.clearErrorOnType()
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.profile_edit_name)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = dialogBinding.nameInput.textValue()
                val error = Validators.name(name)
                dialogBinding.nameLayout.setErrorRes(error)
                if (error == null) {
                    viewModel.updateName(name)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.app_name)
            .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.logout_title)
            .setMessage(R.string.logout_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_logout) { _, _ ->
                viewModel.logout()
                startActivity(
                    Intent(requireContext(), LoginActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
