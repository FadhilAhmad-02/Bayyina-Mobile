package id.ac.unimal.bayyina.ui.quran

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.AudioState
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.content.Ayah
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.databinding.ActivitySurahDetailBinding
import id.ac.unimal.bayyina.databinding.DialogAudioRangeBinding
import id.ac.unimal.bayyina.ui.collection.PlaylistPicker
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.shareText
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading

/** Halaman detail: semua ayat satu surah, audio murattal, bookmark, dan tambah ke playlist. */
class SurahDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySurahDetailBinding
    private val viewModel: SurahDetailViewModel by viewModels()
    private lateinit var headerAdapter: SurahHeaderAdapter
    private lateinit var ayahAdapter: AyahAdapter
    private var bookmarkItem: MenuItem? = null
    private var pendingScrollAyah = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySurahDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (savedInstanceState == null) pendingScrollAyah = intent.getIntExtra(EXTRA_AYAH, 0)

        headerAdapter = SurahHeaderAdapter(onPlayAll = { viewModel.playAll() }, onPlayRange = { showRangeDialog() })
        ayahAdapter = AyahAdapter(
            onPlay = { ayah -> viewModel.playRange(ayah.number, ayah.number) },
            onAddToPlaylist = { ayah -> addAyahToPlaylist(ayah) },
            onShare = { ayah -> shareAyah(ayah) }
        )
        binding.recyclerView.adapter = ConcatAdapter(headerAdapter, ayahAdapter)

        binding.audioToggle.setOnClickListener { viewModel.togglePause() }
        binding.audioNext.setOnClickListener { viewModel.next() }
        binding.audioPrevious.setOnClickListener { viewModel.previous() }
        binding.audioStop.setOnClickListener { viewModel.stop() }

        viewModel.detail.observe(this) { state ->
            when (state) {
                UiState.Loading -> {
                    binding.state.showLoading()
                    binding.recyclerView.visibility = View.GONE
                }
                is UiState.Error -> {
                    binding.state.showError(state.messageRes) { viewModel.load() }
                    binding.recyclerView.visibility = View.GONE
                }
                is UiState.Success -> {
                    binding.state.hide()
                    binding.recyclerView.visibility = View.VISIBLE
                    title = state.data.surah.latinName
                    headerAdapter.submit(state.data.surah)
                    ayahAdapter.submitList(state.data.ayahs) { scrollToPendingAyah() }
                }
            }
        }

        viewModel.bookmarked.observe(this) { updateBookmarkIcon(it) }
        viewModel.message.observe(this) { event ->
            event.consume()?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).setAnchorView(anchor()).show() }
        }
        viewModel.playback.observe(this) { playback ->
            val active = playback.state in listOf(AudioState.PLAYING, AudioState.LOADING)
            binding.audioPanel.visibility = if (playback.state == AudioState.IDLE) View.GONE else View.VISIBLE
            binding.audioProgress.visibility = if (playback.state == AudioState.LOADING) View.VISIBLE else View.INVISIBLE
            val position = if (playback.count > 1) "\n" + getString(R.string.audio_position, playback.index + 1, playback.count) else ""
            binding.audioLabel.text = playback.message + position
            binding.audioToggle.setIconResource(if (active) R.drawable.ic_pause else R.drawable.ic_play)
            binding.audioToggle.contentDescription = getString(
                when (playback.state) {
                    AudioState.ERROR -> R.string.action_retry
                    AudioState.PAUSED -> R.string.audio_resume
                    else -> R.string.audio_pause
                }
            )
            binding.audioToggle.isEnabled = playback.state != AudioState.COMPLETED
            binding.audioPrevious.isEnabled = playback.index > 0
            binding.audioNext.isEnabled = playback.index < playback.count - 1
            ayahAdapter.setPlaying(if (active) playback.track?.ayah else null)
            val all = (viewModel.detail.value as? UiState.Success)?.data?.surah?.ayahCount
            headerAdapter.setPlayingAll(active && all != null && viewModel.activeRange == (1 to all))
            // Layar tetap menyala selama audio diputar.
            if (active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun anchor(): View? = binding.audioPanel.takeIf { it.visibility == View.VISIBLE }

    private fun scrollToPendingAyah() {
        val ayah = pendingScrollAyah
        if (ayah <= 0) return
        pendingScrollAyah = 0
        val index = ayahAdapter.currentList.indexOfFirst { it.number == ayah }
        if (index >= 0) (binding.recyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(index + 1, 0)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_surah_detail, menu)
        bookmarkItem = menu.findItem(R.id.action_bookmark)
        updateBookmarkIcon(viewModel.bookmarked.value == true)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_bookmark -> { viewModel.toggleBookmark(); true }
        R.id.action_add_surah -> { addSurahToPlaylist(); true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun updateBookmarkIcon(saved: Boolean) {
        bookmarkItem?.setIcon(if (saved) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border)
        bookmarkItem?.setTitle(if (saved) R.string.action_bookmark_remove else R.string.action_bookmark_add)
    }

    private fun currentSurah() = (viewModel.detail.value as? UiState.Success)?.data?.surah

    private fun addSurahToPlaylist() {
        val surah = currentSurah() ?: return
        PlaylistPicker.show(
            this, PlaylistItem.TYPE_SURAH, surah.number.toString(),
            getString(R.string.playlist_item_surah_title, surah.latinName),
            getString(R.string.surah_info, surah.meaning, surah.ayahCount)
        )
    }

    private fun addAyahToPlaylist(ayah: Ayah) {
        val surah = currentSurah() ?: return
        PlaylistPicker.show(
            this, PlaylistItem.TYPE_AYAH, ayah.reference,
            getString(R.string.playlist_item_ayah_title, surah.latinName, ayah.number),
            ayah.arabic + "\n\n" + ayah.translation
        )
    }

    private fun shareAyah(ayah: Ayah) {
        val surah = currentSurah() ?: return
        shareText(
            getString(R.string.action_share),
            getString(R.string.share_ayah_format, surah.latinName, ayah.number, ayah.arabic, ayah.translation)
        )
    }

    private fun showRangeDialog() {
        val surah = currentSurah() ?: return
        val dialogBinding = DialogAudioRangeBinding.inflate(layoutInflater)
        dialogBinding.startInput.setText("1")
        dialogBinding.endInput.setText(surah.ayahCount.toString())
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.audio_range_title)
            .setMessage(getString(R.string.audio_range_message, surah.ayahCount))
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.audio_play, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val start = dialogBinding.startInput.text?.toString().orEmpty()
                val end = dialogBinding.endInput.text?.toString().orEmpty()
                val error = Validators.ayahRange(start, end, surah.ayahCount)
                if (error != null) {
                    dialogBinding.rangeError.text = getString(error, surah.ayahCount)
                    dialogBinding.rangeError.visibility = View.VISIBLE
                } else {
                    viewModel.playRange(start.trim().toInt(), end.trim().toInt())
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    override fun onStop() {
        // Jeda saat aplikasi ditinggalkan, tetapi tidak saat layar diputar.
        if (!isChangingConfigurations) viewModel.pause()
        super.onStop()
    }

    companion object {
        const val EXTRA_SURAH = "surah"
        const val EXTRA_AYAH = "ayah"

        fun intent(context: Context, surah: Int, ayah: Int = 0): Intent =
            Intent(context, SurahDetailActivity::class.java).putExtra(EXTRA_SURAH, surah).putExtra(EXTRA_AYAH, ayah)
    }
}
