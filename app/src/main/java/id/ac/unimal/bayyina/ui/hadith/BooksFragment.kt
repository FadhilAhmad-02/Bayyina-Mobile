package id.ac.unimal.bayyina.ui.hadith

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.content.HadithBook
import id.ac.unimal.bayyina.databinding.FragmentBooksBinding
import id.ac.unimal.bayyina.databinding.ItemBookBinding
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BooksViewModel(app: Application) : AndroidViewModel(app) {
    private val content = app.container.content
    private val _books = MutableLiveData<UiState<List<HadithBook>>>()
    val books: LiveData<UiState<List<HadithBook>>> = _books

    init { load() }

    fun load() {
        _books.value = UiState.Loading
        viewModelScope.launch {
            _books.value = try {
                UiState.Success(withContext(Dispatchers.IO) { content.books() })
            } catch (e: Exception) {
                UiState.Error(R.string.error_content)
            }
        }
    }
}

/** Tab Hadits: daftar 9 kitab hadis. */
class BooksFragment : Fragment() {
    private var _binding: FragmentBooksBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BooksViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBooksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = BookAdapter { book -> startActivity(HadithListActivity.intent(requireContext(), book.id)) }
        binding.recyclerView.adapter = adapter
        viewModel.books.observe(viewLifecycleOwner) { state ->
            when (state) {
                UiState.Loading -> binding.state.showLoading()
                is UiState.Error -> binding.state.showError(state.messageRes) { viewModel.load() }
                is UiState.Success -> {
                    adapter.submitList(state.data)
                    if (state.data.isEmpty()) binding.state.showEmpty(R.string.hadith_books_empty) else binding.state.hide()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.nav_hadith)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class BookAdapter(private val onClick: (HadithBook) -> Unit) : ListAdapter<HadithBook, BookAdapter.Holder>(Diff) {
    class Holder(val binding: ItemBookBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemBookBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val book = getItem(position)
        val ctx = holder.itemView.context
        holder.binding.name.text = ctx.getString(R.string.hadith_book_name, book.name)
        holder.binding.count.text = ctx.getString(R.string.hadith_count, book.available)
        holder.binding.root.setOnClickListener { onClick(book) }
    }

    private object Diff : DiffUtil.ItemCallback<HadithBook>() {
        override fun areItemsTheSame(a: HadithBook, b: HadithBook) = a.id == b.id
        override fun areContentsTheSame(a: HadithBook, b: HadithBook) = a == b
    }
}
