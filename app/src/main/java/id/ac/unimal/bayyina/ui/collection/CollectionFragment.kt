package id.ac.unimal.bayyina.ui.collection

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.local.PlaylistCategory
import id.ac.unimal.bayyina.databinding.FragmentCollectionBinding
import id.ac.unimal.bayyina.ui.bookmark.BookmarkActivity
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading

/** Tab Koleksi: daftar playlist (Read) dengan pencarian, filter kategori, dan pengurutan. */
class CollectionFragment : Fragment() {
    private var _binding: FragmentCollectionBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CollectionViewModel by viewModels()

    private val chipCategories by lazy {
        mapOf(
            R.id.chip_all to null,
            R.id.chip_hafalan to PlaylistCategory.HAFALAN,
            R.id.chip_murajaah to PlaylistCategory.MURAJAAH,
            R.id.chip_kajian to PlaylistCategory.KAJIAN,
            R.id.chip_lainnya to PlaylistCategory.LAINNYA
        )
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCollectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = PlaylistAdapter { item ->
            startActivity(PlaylistDetailActivity.intent(requireContext(), item.playlist.id))
        }
        binding.recyclerView.adapter = adapter

        binding.addFab.setOnClickListener { startActivity(PlaylistFormActivity.intent(requireContext())) }
        binding.bookmarkButton.setOnClickListener { startActivity(Intent(requireContext(), BookmarkActivity::class.java)) }

        binding.searchView.setQuery(viewModel.currentQuery, false)
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean { binding.searchView.clearFocus(); return true }
            override fun onQueryTextChange(newText: String?): Boolean { viewModel.search(newText.orEmpty()); return true }
        })

        binding.categoryGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            viewModel.setCategory(chipCategories[checkedIds.firstOrNull() ?: R.id.chip_all])
        }

        updateSortLabel(viewModel.currentSort)
        binding.sortButton.setOnClickListener { anchor ->
            PopupMenu(requireContext(), anchor).apply {
                menuInflater.inflate(R.menu.menu_sort, menu)
                setOnMenuItemClickListener { item ->
                    val order = when (item.itemId) {
                        R.id.sort_name -> SortOrder.NAME
                        R.id.sort_target -> SortOrder.TARGET
                        else -> SortOrder.UPDATED
                    }
                    viewModel.setSort(order)
                    updateSortLabel(order)
                    true
                }
            }.show()
        }

        viewModel.playlists.observe(viewLifecycleOwner) { state ->
            when (state) {
                UiState.Loading -> {
                    binding.state.showLoading()
                    binding.recyclerView.visibility = View.GONE
                }
                is UiState.Error -> {
                    binding.state.showError(state.messageRes, null)
                    binding.recyclerView.visibility = View.GONE
                }
                is UiState.Success -> {
                    val result = state.data
                    adapter.submitList(result.items)
                    binding.resultCount.text = getString(R.string.playlist_count, result.items.size, result.total)
                    when {
                        result.total == 0 -> {
                            binding.state.showEmpty(R.string.playlist_empty)
                            binding.recyclerView.visibility = View.GONE
                        }
                        result.items.isEmpty() -> {
                            binding.state.showEmpty(R.string.playlist_not_found)
                            binding.recyclerView.visibility = View.GONE
                        }
                        else -> {
                            binding.state.hide()
                            binding.recyclerView.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    private fun updateSortLabel(order: SortOrder) {
        binding.sortButton.setText(
            when (order) {
                SortOrder.UPDATED -> R.string.sort_updated
                SortOrder.NAME -> R.string.sort_name
                SortOrder.TARGET -> R.string.sort_target
            }
        )
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.nav_collection)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
