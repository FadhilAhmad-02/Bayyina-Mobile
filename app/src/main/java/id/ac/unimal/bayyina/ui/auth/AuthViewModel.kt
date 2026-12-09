package id.ac.unimal.bayyina.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.repository.AuthException
import id.ac.unimal.bayyina.util.UiState
import kotlinx.coroutines.launch

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = app.container.auth

    private val _state = MutableLiveData<UiState<Unit>?>(null)
    /** null = belum ada proses; Loading/Success/Error = hasil login atau registrasi. */
    val state: LiveData<UiState<Unit>?> = _state

    fun login(email: String, password: String) = launchAuth { auth.login(email, password) }

    fun register(name: String, email: String, password: String) = launchAuth { auth.register(name, email, password) }

    private fun launchAuth(block: suspend () -> Unit) {
        if (_state.value == UiState.Loading) return
        _state.value = UiState.Loading
        viewModelScope.launch {
            _state.value = try {
                block()
                UiState.Success(Unit)
            } catch (e: AuthException) {
                UiState.Error(e.messageRes)
            } catch (e: Exception) {
                UiState.Error(R.string.auth_error_generic)
            }
        }
    }

    fun clearError() {
        if (_state.value is UiState.Error) _state.value = null
    }
}
