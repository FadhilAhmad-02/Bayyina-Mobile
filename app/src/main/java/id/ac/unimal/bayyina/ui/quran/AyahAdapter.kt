package id.ac.unimal.bayyina.ui.quran

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.content.Ayah
import id.ac.unimal.bayyina.data.content.Surah
import id.ac.unimal.bayyina.databinding.ItemAyahBinding
import id.ac.unimal.bayyina.databinding.ItemSurahHeaderBinding

/** Kartu pembuka surah (satu item) di atas daftar ayat. */
class SurahHeaderAdapter(
    private val onPlayAll: () -> Unit,
    private val onPlayRange: () -> Unit
) : RecyclerView.Adapter<SurahHeaderAdapter.Holder>() {
    class Holder(val binding: ItemSurahHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    private var surah: Surah? = null
    private var playingAll = false

    fun submit(surah: Surah) {
        val first = this.surah == null
        this.surah = surah
        if (first) notifyItemInserted(0) else notifyItemChanged(0)
    }

    fun setPlayingAll(playing: Boolean) {
        if (playingAll == playing) return
        playingAll = playing
        if (surah != null) notifyItemChanged(0)
    }

    override fun getItemCount() = if (surah == null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemSurahHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val s = surah ?: return
        val ctx = holder.itemView.context
        with(holder.binding) {
            arabic.text = s.arabicName
            latin.text = s.latinName
            info.text = ctx.getString(R.string.surah_info, s.meaning, s.ayahCount)
            playAll.setText(if (playingAll) R.string.audio_pause_all else R.string.audio_play_all)
            playAll.setIconResource(if (playingAll) R.drawable.ic_pause else R.drawable.ic_play)
            playAll.setOnClickListener { onPlayAll() }
            playRange.setOnClickListener { onPlayRange() }
        }
    }
}

class AyahAdapter(
    private val onPlay: (Ayah) -> Unit,
    private val onAddToPlaylist: (Ayah) -> Unit,
    private val onShare: (Ayah) -> Unit
) : ListAdapter<Ayah, AyahAdapter.Holder>(Diff) {

    class Holder(val binding: ItemAyahBinding) : RecyclerView.ViewHolder(binding.root)

    /** Nomor ayat yang sedang diputar (ikon berubah menjadi jeda). */
    private var playingAyah: Int? = null

    fun setPlaying(ayah: Int?) {
        if (playingAyah == ayah) return
        val old = playingAyah
        playingAyah = ayah
        listOfNotNull(old, ayah).forEach { number ->
            val index = currentList.indexOfFirst { it.number == number }
            if (index >= 0) notifyItemChanged(index)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemAyahBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val ayah = getItem(position)
        val ctx = holder.itemView.context
        val playing = ayah.number == playingAyah
        with(holder.binding) {
            number.text = ayah.number.toString()
            arabic.text = ayah.arabic
            translation.text = ayah.translation.ifBlank { ctx.getString(R.string.translation_missing) }
            playButton.setIconResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            playButton.contentDescription = ctx.getString(
                if (playing) R.string.audio_pause_ayah_n else R.string.audio_play_ayah_n, ayah.number
            )
            playButton.isEnabled = ayah.audioUrl.isNotBlank()
            // Kartu ayat yang sedang diputar diberi garis tepi hijau.
            val density = ctx.resources.displayMetrics.density
            root.strokeWidth = ((if (playing) 2 else 1) * density).toInt()
            root.strokeColor = ContextCompat.getColor(ctx, if (playing) R.color.highlight_stroke else R.color.outline_soft)
            playButton.setOnClickListener { onPlay(ayah) }
            playlistButton.setOnClickListener { onAddToPlaylist(ayah) }
            shareButton.setOnClickListener { onShare(ayah) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Ayah>() {
        override fun areItemsTheSame(a: Ayah, b: Ayah) = a.surah == b.surah && a.number == b.number
        override fun areContentsTheSame(a: Ayah, b: Ayah) = a == b
    }
}
