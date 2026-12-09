package id.ac.unimal.bayyina.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val LOCALE_ID: Locale = Locale.forLanguageTag("id-ID")

fun EditText.textValue(): String = text?.toString()?.trim().orEmpty()

fun TextInputLayout.setErrorRes(@StringRes res: Int?) {
    error = res?.let { context.getString(it) }
}

/** Hilangkan pesan error saat pengguna mulai mengetik ulang. */
fun TextInputLayout.clearErrorOnType() {
    editText?.doAfterTextChanged { if (error != null) error = null }
}

fun Activity.hideKeyboard() {
    val view = currentFocus ?: return
    (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(view.windowToken, 0)
}

fun Context.shareText(title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, title))
}

/** Tanggal dari MaterialDatePicker (UTC tengah malam), contoh "17 Desember 2026". */
fun formatUtcDate(millis: Long): String =
    SimpleDateFormat("d MMMM yyyy", LOCALE_ID).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

fun formatLocalDate(millis: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", LOCALE_ID).format(Date(millis))

/** Hari ini dalam format yang sama dengan MaterialDatePicker (UTC tengah malam). */
fun todayUtcMillis(): Long {
    val local = Calendar.getInstance()
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** Selisih hari dari hari ini ke tanggal target (negatif = sudah lewat). */
fun daysUntil(targetUtc: Long): Long = (targetUtc - todayUtcMillis()) / 86_400_000L

/** Membaca gambar dari galeri dengan diperkecil (maks ~1000 px) agar hemat memori. Blocking. */
fun Context.decodeSampledBitmap(uri: Uri, maxSize: Int = 1000): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}
