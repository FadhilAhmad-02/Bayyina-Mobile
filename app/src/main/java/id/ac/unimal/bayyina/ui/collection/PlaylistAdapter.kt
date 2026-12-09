package id.ac.unimal.bayyina.ui.collection

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.local.PlaylistWithCount
import id.ac.unimal.bayyina.data.local.categoryEnum
import id.ac.unimal.bayyina.databinding.ItemPlaylistBinding

class PlaylistAdapter(private val onClick: (PlaylistWithCount) -> Unit) :
    ListAdapter<PlaylistWithCount, PlaylistAdapter.Holder>(Diff) {

    class Holder(val binding: ItemPlaylistBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPlaylistBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        val p = item.playlist
        val ctx = holder.itemView.context
        with(holder.binding) {
            categoryChip.setText(p.categoryEnum().labelRes())
            itemCount.text = ctx.resources.getQuantityString(R.plurals.reading_count, item.itemCount, item.itemCount)
            name.text = p.name
            description.text = p.description
            target.text = ctx.targetText(p)
            root.setOnClickListener { onClick(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<PlaylistWithCount>() {
        override fun areItemsTheSame(a: PlaylistWithCount, b: PlaylistWithCount) = a.playlist.id == b.playlist.id
        override fun areContentsTheSame(a: PlaylistWithCount, b: PlaylistWithCount) = a == b
    }
}
