package com.tumbuhsehat.posyandu.ui.dashboard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.databinding.ItemPenimbanganTerakhirBinding

data class PenimbanganItem(
    val pengukuranId: Int,
    val anakId: Int,
    val childName: String,
    val initials: String,
    val measurementDetails: String,
    val statusGizi: String,
    val isStuntedOrDanger: Boolean,
    val syncStatusText: String
)

class PenimbanganTerakhirAdapter(
    private val onItemClick: (PenimbanganItem) -> Unit
) : ListAdapter<PenimbanganItem, PenimbanganTerakhirAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemPenimbanganTerakhirBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: PenimbanganItem) {
            val context = binding.root.context

            binding.tvAvatarInitials.text = item.initials
            binding.tvChildName.text = item.childName
            binding.tvMeasurementDetails.text = item.measurementDetails
            binding.tvStatusBadge.text = item.statusGizi
            binding.tvSyncStatus.text = item.syncStatusText

            if (item.isStuntedOrDanger) {
                binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_chip_danger)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
            } else {
                binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_chip_normal)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary))
            }

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPenimbanganTerakhirBinding.inflate(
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
        private val DiffCallback = object : DiffUtil.ItemCallback<PenimbanganItem>() {
            override fun areItemsTheSame(oldItem: PenimbanganItem, newItem: PenimbanganItem): Boolean {
                return oldItem.pengukuranId == newItem.pengukuranId
            }

            override fun areContentsTheSame(oldItem: PenimbanganItem, newItem: PenimbanganItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}
