package id.ac.unimal.bayyina.ui.collection

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistItem
import id.ac.unimal.bayyina.data.local.categoryEnum
import id.ac.unimal.bayyina.databinding.ItemPlaylistHeaderBinding
import id.ac.unimal.bayyina.databinding.ItemPlaylistEntryBinding
import id.ac.unimal.bayyina.util.formatLocalDate

/** Kartu atribut playlist (nama, kategori, deskripsi, target, dibuat/diubah). */
class PlaylistHeaderAdapter : RecyclerView.Adapter<PlaylistHeaderAdapter.Holder>() {
    class Holder(val binding: ItemPlaylistHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    private var playlist: Playlist? = null
    private var count = 0

    fun submit(playlist: Playlist, count: Int) {
        val wasEmpty = this.playlist == null
        this.playlist = playlist
        this.count = count
        if (wasEmpty) notifyItemInserted(0) else notifyItemChanged(0)
    }

    override fun getItemCount() = if (playlist == null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPlaylistHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val p = playlist ?: return
        val ctx = holder.itemView.context
        with(holder.binding) {
            categoryChip.setText(p.categoryEnum().labelRes())
            name.text = p.name
            description.text = p.description
            target.text = ctx.targetText(p)
            meta.text = ctx.getString(
                R.string.playlist_meta,
                ctx.resources.getQuantityString(R.plurals.reading_count, count, count),
                formatLocalDate(p.createdAt),
                formatLocalDate(p.updatedAt)
            )
        }
    }
}

class PlaylistEntryAdapter(
    private val onOpen: (PlaylistItem) -> Unit,
    private val onRemove: (PlaylistItem) -> Unit
) : ListAdapter<PlaylistItem, PlaylistEntryAdapter.Holder>(Diff) {

    class Holder(val binding: ItemPlaylistEntryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPlaylistEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        with(holder.binding) {
            typeIcon.setImageResource(
                when (item.type) {
                    PlaylistItem.TYPE_HADITH -> R.drawable.ic_book
                    PlaylistItem.TYPE_SURAH -> R.drawable.ic_quran
                    else -> R.drawable.ic_bookmark
                }
            )
            title.text = item.title
            preview.text = item.preview
            root.setOnClickListener { onOpen(item) }
            deleteButton.setOnClickListener { onRemove(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<PlaylistItem>() {
        override fun areItemsTheSame(a: PlaylistItem, b: PlaylistItem) = a.id == b.id
        override fun areContentsTheSame(a: PlaylistItem, b: PlaylistItem) = a == b
    }
}
