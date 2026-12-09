package id.ac.unimal.bayyina.ui.collection

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ConcatAdapter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.databinding.ActivityPlaylistDetailBinding
import id.ac.unimal.bayyina.ui.hadith.HadithListActivity
import id.ac.unimal.bayyina.ui.quran.SurahDetailActivity
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading

/** Detail playlist: semua atribut, isi bacaan, edit (Update) dan hapus (Delete) dengan konfirmasi. */
class PlaylistDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlaylistDetailBinding
    private val viewModel: PlaylistDetailViewModel by viewModels()
    private val headerAdapter = PlaylistHeaderAdapter()
    private lateinit var entryAdapter: PlaylistEntryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlaylistDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.playlist_detail_title)

        entryAdapter = PlaylistEntryAdapter(onOpen = { open(it) }, onRemove = { confirmRemove(it) })
        binding.recyclerView.adapter = ConcatAdapter(headerAdapter, entryAdapter)

        viewModel.detail.observe(this) { state ->
            when (state) {
                UiState.Loading -> binding.state.showLoading()
                is UiState.Error -> {
                    binding.state.showError(state.messageRes, null)
                    binding.recyclerView.visibility = View.GONE
                }
                is UiState.Success -> {
                    val playlist = state.data.playlist
                    if (playlist == null) {
                        // Playlist sudah tidak ada (mis. dihapus): tutup layar.
                        finish()
                        return@observe
                    }
                    title = playlist.name
                    headerAdapter.submit(playlist, state.data.items.size)
                    entryAdapter.submitList(state.data.items)
                    binding.recyclerView.visibility = View.VISIBLE
                    if (state.data.items.isEmpty()) binding.state.showEmpty(R.string.playlist_items_empty) else binding.state.hide()
                }
            }
        }
        viewModel.deleted.observe(this) { event ->
            if (event.consume() == true) {
                Toast.makeText(this, R.string.playlist_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        viewModel.message.observe(this) { event ->
            event.consume()?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show() }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_playlist_detail, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_edit -> {
            startActivity(PlaylistFormActivity.intent(this, viewModel.playlistId))
            true
        }
        R.id.action_delete -> {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.playlist_delete_title)
                .setMessage(R.string.playlist_delete_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.deletePlaylist() }
                .show()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun confirmRemove(item: PlaylistItem) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.playlist_item_remove_title)
            .setMessage(getString(R.string.playlist_item_remove_message, item.title))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.removeItem(item) }
            .show()
    }

    private fun open(item: PlaylistItem) {
        when (item.type) {
            PlaylistItem.TYPE_SURAH -> item.reference.toIntOrNull()?.let { startActivity(SurahDetailActivity.intent(this, it)) }
            PlaylistItem.TYPE_AYAH -> {
                val parts = item.reference.split(':').mapNotNull { it.toIntOrNull() }
                if (parts.size == 2) startActivity(SurahDetailActivity.intent(this, parts[0], parts[1]))
            }
            PlaylistItem.TYPE_HADITH -> {
                val book = item.reference.substringBefore(':')
                val number = item.reference.substringAfter(':').toIntOrNull() ?: return
                startActivity(HadithListActivity.intent(this, book, number))
            }
        }
    }

    companion object {
        const val EXTRA_ID = "playlist_id"

        fun intent(context: Context, id: Long): Intent =
            Intent(context, PlaylistDetailActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
