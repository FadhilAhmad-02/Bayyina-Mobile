package id.ac.unimal.bayyina.util

import id.ac.unimal.bayyina.R

/**
 * Validasi form. Mengembalikan string resource pesan error, atau null bila valid.
 * Murni Kotlin (tanpa Android API) sehingga dapat diuji dengan unit test biasa.
 */
object Validators {
    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    const val NAME_MAX = 60
    const val PLAYLIST_NAME_MAX = 50
    const val DESCRIPTION_MAX = 300
    const val PASSWORD_MIN = 8

    fun email(value: String): Int? = when {
        value.isBlank() -> R.string.error_required
        !EMAIL.matches(value.trim()) -> R.string.error_email_format
        else -> null
    }

    fun password(value: String): Int? = when {
        value.isEmpty() -> R.string.error_required
        value.length < PASSWORD_MIN -> R.string.error_password_short
        else -> null
    }

    fun passwordConfirm(password: String, confirm: String): Int? = when {
        confirm.isEmpty() -> R.string.error_required
        password != confirm -> R.string.error_password_mismatch
        else -> null
    }

    fun name(value: String): Int? = when {
        value.isBlank() -> R.string.error_required
        value.trim().length < 3 -> R.string.error_name_short
        value.trim().length > NAME_MAX -> R.string.error_too_long
        else -> null
    }

    fun playlistName(value: String): Int? = when {
        value.isBlank() -> R.string.error_required
        value.trim().length < 3 -> R.string.error_name_short
        value.trim().length > PLAYLIST_NAME_MAX -> R.string.error_too_long
        else -> null
    }

    fun description(value: String): Int? = when {
        value.isBlank() -> R.string.error_required
        value.trim().length > DESCRIPTION_MAX -> R.string.error_too_long
        else -> null
    }

    fun required(value: String?): Int? = if (value.isNullOrBlank()) R.string.error_required else null

    /**
     * Target tanggal wajib diisi dan tidak boleh lampau. Saat mengedit, tanggal lama
     * yang sudah lewat tetap boleh disimpan selama tidak diubah.
     */
    fun targetDate(selected: Long?, todayUtc: Long, original: Long? = null): Int? = when {
        selected == null -> R.string.error_date_required
        selected < todayUtc && selected != original -> R.string.error_date_past
        else -> null
    }

    /** Nomor ayat untuk rentang audio. */
    fun ayahRange(start: String, end: String, max: Int): Int? {
        val a = start.trim().toIntOrNull() ?: return R.string.error_number
        val b = end.trim().toIntOrNull() ?: return R.string.error_number
        return when {
            a < 1 || b < 1 || a > max || b > max -> R.string.error_ayah_out_of_range
            a > b -> R.string.error_ayah_order
            else -> null
        }
    }

    /** Nama kota: huruf, spasi, titik, atau tanda hubung. */
    fun city(value: String): Int? = when {
        value.isBlank() -> R.string.error_required
        !Regex("^[A-Za-z .'-]{3,40}$").matches(value.trim()) -> R.string.error_city_format
        else -> null
    }
}
