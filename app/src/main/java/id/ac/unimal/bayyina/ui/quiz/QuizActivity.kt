package id.ac.unimal.bayyina.ui.quiz

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.databinding.ActivityQuizBinding
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.hide
import id.ac.unimal.bayyina.util.showError
import id.ac.unimal.bayyina.util.showLoading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom

data class QuizQuestion(
    val arabic: String,
    val choices: List<String>,
    val correctIndex: Int,
    /** null = belum dijawab; selain itu indeks pilihan pengguna. */
    val answeredIndex: Int? = null
)

class QuizViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app.container
    private val _question = MutableLiveData<UiState<QuizQuestion>>()
    val question: LiveData<UiState<QuizQuestion>> = _question
    val points: LiveData<Int?> = container.collection.observePoints().asLiveData()

    init { next() }

    fun next() {
        _question.value = UiState.Loading
        viewModelScope.launch {
            _question.value = try {
                withContext(Dispatchers.IO) {
                    val ayahs = container.content.randomAyahs(4)
                    val labels = ayahs.map { "${container.content.surah(it.surah).latinName} : ${it.number}" }
                    val correct = SecureRandom().nextInt(ayahs.size)
                    UiState.Success(QuizQuestion(ayahs[correct].arabic, labels, correct))
                }
            } catch (e: Exception) {
                UiState.Error(R.string.error_content)
            }
        }
    }

    fun answer(index: Int) {
        val current = (_question.value as? UiState.Success)?.data ?: return
        if (current.answeredIndex != null) return
        _question.value = UiState.Success(current.copy(answeredIndex = index))
        viewModelScope.launch {
            runCatching { container.collection.addPoints(if (index == current.correctIndex) 5 else -1) }
        }
    }
}

/** Kuis "Find The Ayat": tebak surah dan ayat dari teks Arab. Poin tersimpan di Room. */
class QuizActivity : AppCompatActivity() {
    private lateinit var binding: ActivityQuizBinding
    private val viewModel: QuizViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuizBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setTitle(R.string.menu_quiz)

        val buttons = listOf(binding.choice1, binding.choice2, binding.choice3, binding.choice4)
        buttons.forEachIndexed { index, button -> button.setOnClickListener { viewModel.answer(index) } }
        binding.nextButton.setOnClickListener { viewModel.next() }

        viewModel.points.observe(this) { binding.points.text = getString(R.string.points_count, it ?: 0) }
        viewModel.question.observe(this) { state ->
            when (state) {
                UiState.Loading -> {
                    binding.state.showLoading()
                    binding.content.visibility = View.INVISIBLE
                }
                is UiState.Error -> {
                    binding.state.showError(state.messageRes) { viewModel.next() }
                    binding.content.visibility = View.INVISIBLE
                }
                is UiState.Success -> {
                    binding.state.hide()
                    binding.content.visibility = View.VISIBLE
                    val q = state.data
                    binding.arabic.text = q.arabic
                    buttons.forEachIndexed { i, button ->
                        button.visibility = if (i < q.choices.size) View.VISIBLE else View.GONE
                        button.text = q.choices.getOrNull(i).orEmpty()
                        button.isEnabled = q.answeredIndex == null
                        val icon = when {
                            q.answeredIndex == null -> null
                            i == q.correctIndex -> R.drawable.ic_check
                            i == q.answeredIndex -> R.drawable.ic_error
                            else -> null
                        }
                        button.icon = icon?.let { ContextCompat.getDrawable(this, it) }
                    }
                    val answered = q.answeredIndex
                    binding.nextButton.visibility = if (answered == null) View.GONE else View.VISIBLE
                    binding.feedback.text = when {
                        answered == null -> ""
                        answered == q.correctIndex -> getString(R.string.quiz_correct)
                        else -> getString(R.string.quiz_wrong, q.choices[q.correctIndex])
                    }
                }
            }
        }
    }
}
