package id.ac.unimal.bayyina.ui.reflection

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.EmotionEngine
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.content.Ayah
import id.ac.unimal.bayyina.databinding.ActivityReflectionBinding
import id.ac.unimal.bayyina.ui.quran.SurahDetailActivity
import id.ac.unimal.bayyina.util.decodeSampledBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Menyimpan foto dan hasil analisis agar tidak hilang saat layar diputar. */
class ReflectionViewModel(app: Application) : AndroidViewModel(app) {
    private val _photo = MutableLiveData<Bitmap?>(null)
    val photo: LiveData<Bitmap?> = _photo
    private val _emotion = MutableLiveData<String?>(null)
    val emotion: LiveData<String?> = _emotion
    var analyzing = false

    fun setPhoto(bitmap: Bitmap) { _photo.value = bitmap; _emotion.value = null; analyzing = true }
    fun setEmotion(label: String) { _emotion.value = label; analyzing = false }

    companion object {
        /** Ekspresi → ayat yang menemani (surah, ayat). */
        val RECOMMENDATION = mapOf(
            "anger" to (3 to 134), "contempt" to (49 to 11), "disgust" to (41 to 34), "fear" to (3 to 173),
            "happy" to (14 to 7), "neutral" to (13 to 28), "sad" to (94 to 5), "surprise" to (3 to 190)
        )
        val LABELS = mapOf(
            "anger" to R.string.emotion_anger, "contempt" to R.string.emotion_contempt, "disgust" to R.string.emotion_disgust,
            "fear" to R.string.emotion_fear, "happy" to R.string.emotion_happy, "neutral" to R.string.emotion_neutral,
            "sad" to R.string.emotion_sad, "surprise" to R.string.emotion_surprise
        )
    }
}

/**
 * Ruang refleksi: foto dari kamera (izin CAMERA diminta saat runtime) atau galeri,
 * lalu model TensorFlow.js di WebView memperkirakan ekspresi secara lokal.
 */
class ReflectionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityReflectionBinding
    private val viewModel: ReflectionViewModel by viewModels()
    private var engine: EmotionEngine? = null
    private var engineReady = false

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else onCameraDenied()
    }
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) analyze(bitmap)
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadFromGallery(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReflectionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.menu_reflection)

        binding.cameraButton.setOnClickListener { requestCamera() }
        binding.galleryButton.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.recommendButton.setOnClickListener { showRecommendation() }

        viewModel.photo.observe(this) { bitmap ->
            binding.preview.setImageBitmap(bitmap)
            binding.placeholderIcon.visibility = if (bitmap == null) View.VISIBLE else View.GONE
        }
        viewModel.emotion.observe(this) { label ->
            binding.recommendButton.isEnabled = label != null
            if (label != null) {
                val name = ReflectionViewModel.LABELS[label]?.let { getString(it) } ?: label
                binding.result.text = getString(R.string.expression_result, name)
            }
        }

        setButtonsEnabled(false)
        binding.result.setText(R.string.reflection_loading_model)
        engine = EmotionEngine(this, { ready, messageRes ->
            engineReady = ready
            setButtonsEnabled(ready)
            binding.progress.visibility = View.GONE
            if (viewModel.emotion.value == null) binding.result.setText(messageRes)
            // Setelah rotasi, foto yang belum selesai dianalisis diproses ulang.
            if (ready && viewModel.analyzing) viewModel.photo.value?.let { engine?.predict(it) }
        }, { label ->
            viewModel.setEmotion(label)
            binding.progress.visibility = View.GONE
            setButtonsEnabled(true)
        })
        binding.webHolder.addView(engine!!.view, FrameLayout.LayoutParams(1, 1))
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        binding.cameraButton.isEnabled = enabled
        binding.galleryButton.isEnabled = enabled
        binding.recommendButton.isEnabled = enabled && viewModel.emotion.value != null
    }

    private fun requestCamera() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> openCamera()
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.permission_camera_title)
                    .setMessage(R.string.permission_camera_rationale)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.action_continue) { _, _ -> cameraPermission.launch(Manifest.permission.CAMERA) }
                    .show()
            }
            else -> cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun openCamera() {
        try {
            takePicture.launch(null)
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.camera_unavailable, Snackbar.LENGTH_LONG).show()
        }
    }

    /** Izin kamera ditolak: fitur galeri tetap bisa dipakai. */
    private fun onCameraDenied() {
        Snackbar.make(binding.root, R.string.permission_camera_denied, Snackbar.LENGTH_LONG)
            .setAction(R.string.action_settings) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
            .show()
    }

    private fun loadFromGallery(uri: Uri) {
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { runCatching { decodeSampledBitmap(uri) }.getOrNull() }
            if (bitmap == null) Snackbar.make(binding.root, R.string.photo_unreadable, Snackbar.LENGTH_LONG).show()
            else analyze(bitmap)
        }
    }

    private fun analyze(bitmap: Bitmap) {
        viewModel.setPhoto(bitmap)
        binding.result.setText(R.string.analyzing_photo)
        binding.progress.visibility = View.VISIBLE
        setButtonsEnabled(false)
        if (engineReady) engine?.predict(bitmap)
    }

    private fun showRecommendation() {
        val label = viewModel.emotion.value ?: return
        val (surah, ayahNumber) = ReflectionViewModel.RECOMMENDATION[label] ?: return
        lifecycleScope.launch {
            val ayah: Ayah? = withContext(Dispatchers.IO) {
                runCatching { container.content.ayah(surah, ayahNumber) }.getOrNull()
            }
            val surahName = withContext(Dispatchers.IO) { runCatching { container.content.surah(surah).latinName }.getOrDefault("") }
            if (ayah == null) {
                Snackbar.make(binding.root, R.string.error_content, Snackbar.LENGTH_LONG).show()
                return@launch
            }
            MaterialAlertDialogBuilder(this@ReflectionActivity)
                .setTitle(getString(R.string.reflection_recommend_title, surahName, ayahNumber))
                .setMessage(ayah.arabic + "\n\n" + ayah.translation + "\n\n" + getString(R.string.reflection_recommend_note))
                .setPositiveButton(R.string.action_open_surah) { _, _ ->
                    startActivity(SurahDetailActivity.intent(this@ReflectionActivity, surah, ayahNumber))
                }
                .setNegativeButton(R.string.action_close, null)
                .show()
        }
    }

    override fun onDestroy() {
        engine?.destroy()
        engine = null
        super.onDestroy()
    }
}
