package id.ac.unimal.bayyina.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.databinding.ActivityRegisterBinding
import id.ac.unimal.bayyina.ui.main.MainActivity
import id.ac.unimal.bayyina.util.UiState
import id.ac.unimal.bayyina.util.Validators
import id.ac.unimal.bayyina.util.clearErrorOnType
import id.ac.unimal.bayyina.util.hideKeyboard
import id.ac.unimal.bayyina.util.setErrorRes
import id.ac.unimal.bayyina.util.textValue

class RegisterActivity : AppCompatActivity() {
    private lateinit var binding: ActivityRegisterBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        listOf(binding.nameLayout, binding.emailLayout, binding.passwordLayout, binding.confirmLayout)
            .forEach { it.clearErrorOnType() }
        binding.submitButton.setOnClickListener { submit() }
        binding.switchButton.setOnClickListener { finish() }

        viewModel.state.observe(this) { state ->
            val loading = state == UiState.Loading
            binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
            binding.submitButton.isEnabled = !loading
            binding.switchButton.isEnabled = !loading
            when (state) {
                is UiState.Success -> {
                    // Bersihkan tumpukan layar agar tombol back tidak kembali ke form login.
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    finish()
                }
                is UiState.Error -> {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.register_failed)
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
        val name = binding.nameInput.textValue()
        val email = binding.emailInput.textValue()
        val password = binding.passwordInput.text?.toString().orEmpty()
        val confirm = binding.confirmInput.text?.toString().orEmpty()
        val errors = listOf(
            binding.nameLayout to Validators.name(name),
            binding.emailLayout to Validators.email(email),
            binding.passwordLayout to Validators.password(password),
            binding.confirmLayout to Validators.passwordConfirm(password, confirm)
        )
        errors.forEach { (layout, error) -> layout.setErrorRes(error) }
        if (errors.any { it.second != null }) return
        hideKeyboard()
        viewModel.register(name, email, password)
    }
}
