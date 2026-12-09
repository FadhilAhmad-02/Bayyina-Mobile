package id.ac.unimal.bayyina.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.databinding.FragmentHomeBinding
import id.ac.unimal.bayyina.ui.bookmark.BookmarkActivity
import id.ac.unimal.bayyina.ui.prayer.PrayerActivity
import id.ac.unimal.bayyina.ui.quiz.QuizActivity
import id.ac.unimal.bayyina.ui.quran.SurahDetailActivity
import id.ac.unimal.bayyina.ui.reflection.ReflectionActivity
import id.ac.unimal.bayyina.util.LOCALE_ID
import id.ac.unimal.bayyina.util.UiState
import java.text.SimpleDateFormat
import java.util.Date

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: HomeViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        binding.dateText.text = SimpleDateFormat("EEEE, d MMMM yyyy", LOCALE_ID).format(Date())

        binding.prayerCard.setOnClickListener { startActivity(Intent(ctx, PrayerActivity::class.java)) }
        binding.menuPrayer.setOnClickListener { startActivity(Intent(ctx, PrayerActivity::class.java)) }
        binding.menuBookmark.setOnClickListener { startActivity(Intent(ctx, BookmarkActivity::class.java)) }
        binding.menuReflection.setOnClickListener { startActivity(Intent(ctx, ReflectionActivity::class.java)) }
        binding.menuQuiz.setOnClickListener { startActivity(Intent(ctx, QuizActivity::class.java)) }

        viewModel.prayer.observe(viewLifecycleOwner) { state ->
            binding.prayerProgress.visibility = if (state == UiState.Loading) View.VISIBLE else View.GONE
            when (state) {
                UiState.Loading -> {
                    binding.prayerLabel.text = getString(R.string.home_prayer_label, ctx.container.prayer.city)
                    binding.prayerNext.text = getString(R.string.placeholder_dash)
                    binding.prayerStatus.setText(R.string.state_loading)
                }
                is UiState.Success -> {
                    val day = state.data
                    binding.prayerLabel.text = getString(R.string.home_prayer_label, day.city)
                    val next = HomeViewModel.nextPrayer(day)
                    if (next != null) {
                        binding.prayerNext.text = next.time
                        binding.prayerStatus.text = getString(R.string.home_prayer_next, getString(next.labelRes))
                    } else {
                        binding.prayerNext.text = day.times.first().time
                        binding.prayerStatus.setText(R.string.home_prayer_tomorrow)
                    }
                    if (day.fromCache) binding.prayerStatus.append("\n" + getString(R.string.prayer_cached))
                }
                is UiState.Error -> {
                    binding.prayerNext.text = getString(R.string.placeholder_dash)
                    binding.prayerStatus.text = getString(state.messageRes) + "\n" + getString(R.string.home_prayer_retry)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.app_name)
        val app = requireContext().container
        val name = app.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.substringBefore(' ')
        binding.greeting.text = if (name != null) getString(R.string.home_greeting, name) else getString(R.string.home_greeting_default)

        val last = app.preferences.lastRead(app.auth.uid)
        if (last != null) {
            binding.lastReadLabel.setText(R.string.home_continue)
            binding.lastReadTitle.text = getString(R.string.home_last_read, last.second, last.first)
            binding.lastReadCard.setOnClickListener { startActivity(SurahDetailActivity.intent(requireContext(), last.first)) }
        } else {
            binding.lastReadLabel.setText(R.string.home_start)
            binding.lastReadTitle.setText(R.string.home_start_title)
            binding.lastReadCard.setOnClickListener { startActivity(SurahDetailActivity.intent(requireContext(), 1)) }
        }
        // Muat ulang jadwal yang gagal (mis. internet baru tersambung) saat kembali ke beranda.
        if (viewModel.prayer.value is UiState.Error) viewModel.loadPrayer()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
