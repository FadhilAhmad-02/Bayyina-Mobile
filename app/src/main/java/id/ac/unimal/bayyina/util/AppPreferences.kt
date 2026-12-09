package id.ac.unimal.bayyina.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.appcompat.app.AppCompatDelegate
import java.io.File

/** Pengaturan ringan: tema, bacaan terakhir, dan foto profil (per pengguna). */
class AppPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM / NO / YES */
    var themeMode: Int
        get() = prefs.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) { prefs.edit().putInt("theme_mode", value).apply(); applyTheme() }

    fun applyTheme() = AppCompatDelegate.setDefaultNightMode(themeMode)

    fun saveLastRead(uid: String, surah: Int, name: String) {
        prefs.edit().putInt("last_surah_$uid", surah).putString("last_name_$uid", name).apply()
    }

    /** @return pasangan (nomor surah, nama) atau null jika belum pernah membaca. */
    fun lastRead(uid: String): Pair<Int, String>? {
        val number = prefs.getInt("last_surah_$uid", 0)
        if (number !in 1..114) return null
        return number to (prefs.getString("last_name_$uid", "") ?: "")
    }

    private fun photoFile(uid: String) = File(appContext.filesDir, "profile-$uid.jpg")

    /** Blocking: panggil dari Dispatchers.IO. */
    fun savePhoto(uid: String, bitmap: Bitmap) {
        val target = photoFile(uid)
        val temp = File(appContext.filesDir, "profile-$uid.tmp")
        temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!temp.renameTo(target)) { temp.delete(); throw IllegalStateException("Foto gagal disimpan") }
    }

    /** Blocking: panggil dari Dispatchers.IO. */
    fun loadPhoto(uid: String): Bitmap? = photoFile(uid).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
}
