package id.ac.unimal.bayyina.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.databinding.ActivityLoginBinding
import id.ac.unimal.bayyina.ui.main.MainActivity
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.clearErrorOnType
import id.ac.unimal.bayyina.util.hideKeyboard
import id.ac.unimal.bayyina.util.setErrorRes
import id.ac.unimal.bayyina.util.textValue

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Sesi Firebase tersimpan: pengguna yang sudah login langsung ke beranda.
        if (container.auth.isLoggedIn) { openMain(); return }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.emailLayout.clearErrorOnType()
        binding.passwordLayout.clearErrorOnType()
        binding.passwordInput.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        binding.submitButton.setOnClickListener { submit() }
        binding.switchButton.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        viewModel.state.observe(this) { state ->
            val loading = state == UiState.Loading
            binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
            binding.submitButton.isEnabled = !loading
            binding.switchButton.isEnabled = !loading
            when (state) {
                is UiState.Success -> openMain()
                is UiState.Error -> {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.login_failed)
                        .setMessage(state.messageRes)
                        .setPositiveButton(R.string.action_ok, null)
                        .setOnDismissListener { viewModel.clearError() }
                        .show()
                }
                else -> Unit
            }
        }
    }

    private fun submit() {
        val email = binding.emailInput.textValue()
        val password = binding.passwordInput.text?.toString().orEmpty()
        val emailError = Validators.email(email)
        val passwordError = Validators.password(password)
        binding.emailLayout.setErrorRes(emailError)
        binding.passwordLayout.setErrorRes(passwordError)
        if (emailError != null || passwordError != null) return
        hideKeyboard()
        viewModel.login(email, password)
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
