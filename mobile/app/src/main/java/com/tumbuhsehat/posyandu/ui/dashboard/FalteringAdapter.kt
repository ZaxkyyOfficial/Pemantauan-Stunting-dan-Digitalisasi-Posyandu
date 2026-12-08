package com.tumbuhsehat.posyandu.ui.dashboard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.databinding.ItemFalteringCardBinding

data class FalteringItem(
    val anakId: Int,
    val childName: String,
    val childSubtitle: String,
    val falteringBadge: String,
    val deltaWeight: String,
    val falteringDetail: String
)

class FalteringAdapter(
    private val onItemClick: (FalteringItem) -> Unit
) : ListAdapter<FalteringItem, FalteringAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemFalteringCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: FalteringItem) {
            binding.tvChildName.text = item.childName
            binding.tvChildSubtitle.text = item.childSubtitle
            binding.tvFalteringBadge.text = item.falteringBadge
            binding.tvDeltaWeight.text = item.deltaWeight
            binding.tvFalteringDetail.text = item.falteringDetail

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFalteringCardBinding.inflate(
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
        private val DiffCallback = object : DiffUtil.ItemCallback<FalteringItem>() {
            override fun areItemsTheSame(oldItem: FalteringItem, newItem: FalteringItem): Boolean {
                return oldItem.anakId == newItem.anakId
            }

            override fun areContentsTheSame(oldItem: FalteringItem, newItem: FalteringItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}
