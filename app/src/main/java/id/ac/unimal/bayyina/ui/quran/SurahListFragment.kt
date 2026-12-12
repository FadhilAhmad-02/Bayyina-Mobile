package id.ac.unimal.bayyina.ui.quran

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.divider.MaterialDividerItemDecoration
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.databinding.FragmentSurahListBinding
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showEmpty
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading

/** Daftar 114 surah (RecyclerView) dengan pencarian (SearchView). */
class SurahListFragment : Fragment() {
    private var _binding: FragmentSurahListBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SurahListViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSurahListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = SurahAdapter { surah -> startActivity(SurahDetailActivity.intent(requireContext(), surah.number)) }
        binding.recyclerView.adapter = adapter
        binding.recyclerView.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), MaterialDividerItemDecoration.VERTICAL).apply {
                dividerInsetStart = (76 * resources.displayMetrics.density).toInt()
                dividerInsetEnd = (16 * resources.displayMetrics.density).toInt()
                isLastItemDecorated = false
            }
        )

        binding.searchView.setQuery(viewModel.currentQuery, false)
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                binding.searchView.clearFocus()
                return true
            }
            override fun onQueryTextChange(newText: String?): Boolean {
                viewModel.search(newText.orEmpty())
                return true
            }
        })

        viewModel.surahs.observe(viewLifecycleOwner) { state ->
            when (state) {
                UiState.Loading -> {
                    binding.state.showLoading()
                    binding.recyclerView.visibility = View.GONE
                    binding.resultCount.text = ""
                }
                is UiState.Error -> {
                    binding.state.showError(state.messageRes) { viewModel.load() }
                    binding.recyclerView.visibility = View.GONE
                    binding.resultCount.text = ""
                }
                is UiState.Success -> {
                    adapter.submitList(state.data)
                    binding.resultCount.text = getString(R.string.surah_count, state.data.size)
                    if (state.data.isEmpty()) {
                        binding.state.showEmpty(R.string.surah_not_found)
                        binding.recyclerView.visibility = View.GONE
                    } else {
                        binding.state.hide()
                        binding.recyclerView.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.nav_quran)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
