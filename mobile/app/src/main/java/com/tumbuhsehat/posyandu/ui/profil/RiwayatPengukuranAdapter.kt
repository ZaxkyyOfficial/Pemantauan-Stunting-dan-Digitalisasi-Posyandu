package com.tumbuhsehat.posyandu.ui.profil

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.databinding.ItemRiwayatPengukuranBinding

data class RiwayatItem(
    val pengukuranId: Int,
    val tanggalUkur: String,
    val usiaUkur: String,
    val bbTb: String,
    val statusGizi: String,
    val isDanger: Boolean
)

class RiwayatPengukuranAdapter :
    ListAdapter<RiwayatItem, RiwayatPengukuranAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemRiwayatPengukuranBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RiwayatItem) {
            val context = binding.root.context
            binding.tvTanggalUkur.text = item.tanggalUkur
            binding.tvUsiaUkur.text = item.usiaUkur
            binding.tvBbTb.text = item.bbTb
            binding.tvStatusGizi.text = item.statusGizi

            if (item.isDanger) {
                binding.tvStatusGizi.setTextColor(ContextCompat.getColor(context, R.color.error))
            } else {
                binding.tvStatusGizi.setTextColor(ContextCompat.getColor(context, R.color.primary))
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRiwayatPengukuranBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    companion object {
        private val DiffCallback = object : DiffUtil.ItemCallback<RiwayatItem>() {
            override fun areItemsTheSame(oldItem: RiwayatItem, newItem: RiwayatItem): Boolean {
                return oldItem.pengukuranId == newItem.pengukuranId
            }

            override fun areContentsTheSame(oldItem: RiwayatItem, newItem: RiwayatItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}
