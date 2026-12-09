package id.ac.unimal.bayyina.ui.bookmark

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.local.Bookmark
import id.ac.unimal.bayyina.databinding.ActivityListBinding
import id.ac.unimal.bayyina.databinding.ItemBookmarkBinding
import id.ac.unimal.bayyina.ui.quran.SurahDetailActivity
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.formatLocalDate
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

class BookmarkViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = app.container.collection

    val bookmarks: LiveData<UiState<List<Bookmark>>> = repository.observeBookmarks()
        .map { val s: UiState<List<Bookmark>> = UiState.Success(it); s }
        .onStart { emit(UiState.Loading) }
        .catch { emit(UiState.Error(R.string.error_database)) }
        .asLiveData()

    fun remove(bookmark: Bookmark) {
        viewModelScope.launch { runCatching { repository.removeBookmark(bookmark.id) } }
    }

    fun restore(bookmark: Bookmark) {
        viewModelScope.launch { runCatching { repository.addBookmark(bookmark.surahNumber, bookmark.surahName, bookmark.arabicName) } }
    }
}

/** Daftar surah yang ditandai (bookmark) milik pengguna aktif. */
class BookmarkActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private val viewModel: BookmarkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.menu_bookmark)

        val adapter = BookmarkAdapter(
            onOpen = { startActivity(SurahDetailActivity.intent(this, it.surahNumber)) },
            onDelete = { confirmDelete(it) }
        )
        binding.recyclerView.adapter = adapter

        viewModel.bookmarks.observe(this) { state ->
            when (state) {
                UiState.Loading -> binding.state.showLoading()
                is UiState.Error -> binding.state.showError(state.messageRes, null)
                is UiState.Success -> {
                    adapter.submitList(state.data)
                    if (state.data.isEmpty()) binding.state.showEmpty(R.string.bookmark_empty, R.drawable.ic_bookmark_border)
                    else binding.state.hide()
                }
            }
        }
    }

    private fun confirmDelete(bookmark: Bookmark) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.bookmark_delete_title)
            .setMessage(getString(R.string.bookmark_delete_message, bookmark.surahName))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                viewModel.remove(bookmark)
                Snackbar.make(binding.root, R.string.bookmark_removed, Snackbar.LENGTH_LONG)
                    .setAction(R.string.action_undo) { viewModel.restore(bookmark) }
                    .show()
            }
            .show()
    }
}

class BookmarkAdapter(
    private val onOpen: (Bookmark) -> Unit,
    private val onDelete: (Bookmark) -> Unit
) : ListAdapter<Bookmark, BookmarkAdapter.Holder>(Diff) {
    class Holder(val binding: ItemBookmarkBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemBookmarkBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val b = getItem(position)
        val ctx = holder.itemView.context
        with(holder.binding) {
            name.text = ctx.getString(R.string.bookmark_title, b.surahNumber, b.surahName)
            savedAt.text = ctx.getString(R.string.bookmark_saved_at, formatLocalDate(b.createdAt))
            arabic.text = b.arabicName
            root.setOnClickListener { onOpen(b) }
            deleteButton.setOnClickListener { onDelete(b) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Bookmark>() {
        override fun areItemsTheSame(a: Bookmark, b: Bookmark) = a.id == b.id
        override fun areContentsTheSame(a: Bookmark, b: Bookmark) = a == b
    }
}
