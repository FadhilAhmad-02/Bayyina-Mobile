package id.ac.unimal.bayyina.ui.quran

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.data.content.Surah
import id.ac.unimal.bayyina.databinding.ItemSurahBinding

class SurahAdapter(private val onClick: (Surah) -> Unit) : ListAdapter<Surah, SurahAdapter.Holder>(Diff) {

    class Holder(val binding: ItemSurahBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemSurahBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val surah = getItem(position)
        val ctx = holder.itemView.context
        with(holder.binding) {
            number.text = surah.number.toString()
            name.text = surah.latinName
            info.text = ctx.getString(R.string.surah_info, surah.meaning, surah.ayahCount)
            arabic.text = surah.arabicName
            root.contentDescription = ctx.getString(R.string.surah_item_description, surah.number, surah.latinName, surah.ayahCount)
            root.setOnClickListener { onClick(surah) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Surah>() {
        override fun areItemsTheSame(a: Surah, b: Surah) = a.number == b.number
        override fun areContentsTheSame(a: Surah, b: Surah) = a == b
    }
}
