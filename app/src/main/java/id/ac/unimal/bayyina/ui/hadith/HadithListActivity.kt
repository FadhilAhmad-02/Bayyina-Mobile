package id.ac.unimal.bayyina.ui.hadith

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.content.ContentRepository
import id.ac.unimal.bayyina.data.content.Hadith
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.databinding.ActivityListBinding
import id.ac.unimal.bayyina.databinding.ItemHadithBinding
import id.ac.unimal.bayyina.ui.collection.PlaylistPicker
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.shareText
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HadithListViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val content = app.container.content
    val bookId: String = handle.get<String>(HadithListActivity.EXTRA_BOOK).orEmpty()
    /** Jika > 0, hanya menampilkan satu hadis (dibuka dari playlist). */
    private val singleNumber: Int = handle.get<Int>(HadithListActivity.EXTRA_NUMBER) ?: 0

    private val _title = MutableLiveData<String>()
    val title: LiveData<String> = _title

    private val items = mutableListOf<Hadith>()
    private val _state = MutableLiveData<UiState<List<Hadith>>>()
    val state: LiveData<UiState<List<Hadith>>> = _state

    private val _loadMoreFailed = MutableLiveData<Boolean>(false)
    val loadMoreFailed: LiveData<Boolean> = _loadMoreFailed

    private var page = 0
    private var loading = false
    private var hasMore = true

    init { loadNext() }

    /** Memuat 20 hadis berikutnya (dipanggil saat daftar digulir ke bawah). */
    fun loadNext() {
        if (loading || !hasMore) return
        loading = true
        if (items.isEmpty()) _state.value = UiState.Loading
        viewModelScope.launch {
            try {
                val (name, next) = withContext(Dispatchers.IO) {
                    val book = content.book(bookId)
                    val list = if (singleNumber > 0) listOf(content.hadith(bookId, singleNumber))
                    else content.hadiths(bookId, page)
                    book.name to list
                }
                _title.value = name
                items.addAll(next)
                page++
                hasMore = singleNumber == 0 && next.size == ContentRepository.PAGE_SIZE
                _state.value = UiState.Success(items.toList())
                _loadMoreFailed.value = false
            } catch (e: Exception) {
                if (items.isEmpty()) _state.value = UiState.Error(R.string.error_content) else _loadMoreFailed.value = true
            } finally {
                loading = false
            }
        }
    }

    fun retry() {
        hasMore = true
        loadNext()
    }
}

/** Daftar hadis satu kitab (RecyclerView, dimuat bertahap per 20 hadis). */
class HadithListActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private val viewModel: HadithListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.nav_hadith)

        val adapter = HadithAdapter(
            onAdd = { hadith ->
                PlaylistPicker.show(
                    this, PlaylistItem.TYPE_HADITH, hadith.reference,
                    getString(R.string.playlist_item_hadith_title, viewModel.title.value.orEmpty(), hadith.number),
                    hadith.arabic + "\n\n" + hadith.translation
                )
            },
            onShare = { hadith ->
                shareText(getString(R.string.action_share), getString(R.string.share_hadith_format, viewModel.title.value.orEmpty(), hadith.number, hadith.arabic, hadith.translation))
            }
        )
        binding.recyclerView.adapter = adapter
        binding.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val manager = recyclerView.layoutManager as LinearLayoutManager
                if (dy > 0 && manager.findLastVisibleItemPosition() >= adapter.itemCount - 4) viewModel.loadNext()
            }
        })

        viewModel.title.observe(this) { name -> title = getString(R.string.hadith_book_name, name) }
        viewModel.state.observe(this) { state ->
            when (state) {
                UiState.Loading -> binding.state.showLoading()
                is UiState.Error -> binding.state.showError(state.messageRes) { viewModel.retry() }
                is UiState.Success -> {
                    adapter.submitList(state.data)
                    if (state.data.isEmpty()) binding.state.showEmpty(R.string.hadith_empty) else binding.state.hide()
                }
            }
        }
        viewModel.loadMoreFailed.observe(this) { failed ->
            if (failed) Snackbar.make(binding.root, R.string.hadith_load_more_failed, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.action_retry) { viewModel.retry() }.show()
        }
    }

    companion object {
        const val EXTRA_BOOK = "book"
        const val EXTRA_NUMBER = "number"

        fun intent(context: Context, book: String, number: Int = 0): Intent =
            Intent(context, HadithListActivity::class.java).putExtra(EXTRA_BOOK, book).putExtra(EXTRA_NUMBER, number)
    }
}

class HadithAdapter(
    private val onAdd: (Hadith) -> Unit,
    private val onShare: (Hadith) -> Unit
) : ListAdapter<Hadith, HadithAdapter.Holder>(Diff) {
    class Holder(val binding: ItemHadithBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemHadithBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val h = getItem(position)
        val ctx = holder.itemView.context
        with(holder.binding) {
            number.text = ctx.getString(R.string.hadith_number, h.number)
            arabic.text = h.arabic
            translation.text = h.translation.ifBlank { ctx.getString(R.string.translation_missing) }
            playlistButton.setOnClickListener { onAdd(h) }
            shareButton.setOnClickListener { onShare(h) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Hadith>() {
        override fun areItemsTheSame(a: Hadith, b: Hadith) = a.book == b.book && a.number == b.number
        override fun areContentsTheSame(a: Hadith, b: Hadith) = a == b
    }
}
