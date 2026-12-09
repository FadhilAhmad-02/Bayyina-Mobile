package id.ac.unimal.bayyina.util

import android.view.View
import androidx.annotation.StringRes
import id.ac.unimal.bayyina.databinding.ViewStateBinding

/** Status tampilan: loading, berhasil, atau error (dengan pesan string resource). */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(@StringRes val messageRes: Int) : UiState<Nothing>
}

/** Pesan sekali tampil (Snackbar/Toast) yang tidak muncul ulang saat layar diputar. */
class Event<out T>(private val content: T) {
    private var handled = false
    fun consume(): T? = if (handled) null else { handled = true; content }
}

// ---- Tampilan loading / kosong / error yang dipakai ulang (layout view_state.xml) ----

fun ViewStateBinding.showLoading() {
    root.visibility = View.VISIBLE
    progress.visibility = View.VISIBLE
    icon.visibility = View.GONE
    message.visibility = View.GONE
    retry.visibility = View.GONE
}

fun ViewStateBinding.showEmpty(@StringRes text: Int, iconRes: Int = id.ac.unimal.bayyina.R.drawable.ic_inbox) {
    root.visibility = View.VISIBLE
    progress.visibility = View.GONE
    icon.setImageResource(iconRes)
    icon.visibility = View.VISIBLE
    message.setText(text)
    message.visibility = View.VISIBLE
    retry.visibility = View.GONE
}

fun ViewStateBinding.showError(@StringRes text: Int, onRetry: (() -> Unit)?) {
    root.visibility = View.VISIBLE
    progress.visibility = View.GONE
    icon.setImageResource(id.ac.unimal.bayyina.R.drawable.ic_error)
    icon.visibility = View.VISIBLE
    message.setText(text)
    message.visibility = View.VISIBLE
    retry.visibility = if (onRetry != null) View.VISIBLE else View.GONE
    retry.setOnClickListener { onRetry?.invoke() }
}

fun ViewStateBinding.hide() {
    root.visibility = View.GONE
}
