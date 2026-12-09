package id.ac.unimal.bayyina.data.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import id.ac.unimal.bayyina.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Kesalahan autentikasi yang sudah dipetakan ke pesan (string resource). */
class AuthException(val messageRes: Int, cause: Throwable? = null) : Exception(cause)

/** Registrasi, login, dan logout memakai Firebase Authentication (email/password). */
class AuthRepository(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) {

    val currentUser: FirebaseUser? get() = auth.currentUser
    val isLoggedIn: Boolean get() = auth.currentUser != null
    /** UID pengguna aktif; dipakai untuk memisahkan data tiap pengguna di Room. */
    val uid: String get() = auth.currentUser?.uid.orEmpty()

    suspend fun login(email: String, password: String): FirebaseUser = mapErrors {
        auth.signInWithEmailAndPassword(email, password).await().user
            ?: throw AuthException(R.string.auth_error_generic)
    }

    suspend fun register(name: String, email: String, password: String): FirebaseUser = mapErrors {
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw AuthException(R.string.auth_error_generic)
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        user
    }

    suspend fun updateName(name: String): Unit = mapErrors {
        val user = auth.currentUser ?: throw AuthException(R.string.auth_error_session)
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        user.reload().await()
        Unit
    }

    fun logout() = auth.signOut()

    private suspend fun <T> mapErrors(block: suspend () -> T): T = try {
        block()
    } catch (e: AuthException) {
        throw e
    } catch (e: Exception) {
        throw AuthException(messageFor(e), e)
    }

    private fun messageFor(e: Exception): Int = when (e) {
        is FirebaseAuthWeakPasswordException -> R.string.auth_error_weak_password
        is FirebaseAuthUserCollisionException -> R.string.auth_error_email_used
        is FirebaseAuthInvalidUserException -> R.string.auth_error_wrong_credentials
        is FirebaseAuthInvalidCredentialsException -> R.string.auth_error_wrong_credentials
        is FirebaseNetworkException -> R.string.error_network
        is FirebaseTooManyRequestsException -> R.string.auth_error_too_many
        else -> R.string.auth_error_generic
    }
}

/** Menunggu Task Firebase di dalam coroutine. */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) cont.resume(task.result)
        else cont.resumeWithException(task.exception ?: IllegalStateException("Task gagal"))
    }
}
