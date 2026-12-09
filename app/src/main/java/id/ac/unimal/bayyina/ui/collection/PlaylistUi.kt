package id.ac.unimal.bayyina.ui.collection

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistCategory
import id.ac.unimal.bayyina.util.daysUntil
import id.ac.unimal.bayyina.util.formatUtcDate
import kotlinx.coroutines.launch

fun PlaylistCategory.labelRes(): Int = when (this) {
    PlaylistCategory.HAFALAN -> R.string.category_hafalan
    PlaylistCategory.MURAJAAH -> R.string.category_murajaah
    PlaylistCategory.KAJIAN -> R.string.category_kajian
    PlaylistCategory.LAINNYA -> R.string.category_lainnya
}

/** Contoh: "Target 17 Desember 2026 · 8 hari lagi". */
fun Context.targetText(playlist: Playlist): String {
    val days = daysUntil(playlist.targetDate)
    val status = when {
        days > 0 -> getString(R.string.target_days_left, days)
        days == 0L -> getString(R.string.target_today)
        else -> getString(R.string.target_passed, -days)
    }
    return getString(R.string.target_format, formatUtcDate(playlist.targetDate), status)
}

/** Dialog pilih playlist untuk menyimpan surah, ayat, atau hadis. */
object PlaylistPicker {
    fun show(activity: AppCompatActivity, type: String, reference: String, title: String, preview: String) {
        val repository = activity.container.collection
        activity.lifecycleScope.launch {
            val playlists = try {
                repository.allPlaylists()
            } catch (e: Exception) {
                Toast.makeText(activity, R.string.error_database, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val builder = MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.picker_title)
                .setNegativeButton(R.string.action_cancel, null)
                .setNeutralButton(R.string.playlist_new) { _, _ ->
                    activity.startActivity(PlaylistFormActivity.intent(activity))
                }
            if (playlists.isEmpty()) {
                builder.setMessage(R.string.picker_empty).show()
                return@launch
            }
            builder.setItems(playlists.map { it.name }.toTypedArray()) { _, index ->
                val target = playlists[index]
                activity.lifecycleScope.launch {
                    val added = runCatching { repository.addItem(target.id, type, reference, title, preview) }.getOrDefault(false)
                    val message = if (added) activity.getString(R.string.picker_added, target.name)
                    else activity.getString(R.string.picker_duplicate, target.name)
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
                }
            }.show()
        }
    }
}
