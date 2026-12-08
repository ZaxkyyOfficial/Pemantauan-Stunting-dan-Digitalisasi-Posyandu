package com.tumbuhsehat.posyandu.ui.kms

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.databinding.ItemResepMpasiBinding
import java.util.Locale

class ResepMpasiAdapter(
    private var items: List<ResepMpasi> = emptyList(),
    private val onItemClick: ((ResepMpasi) -> Unit)? = null
) : RecyclerView.Adapter<ResepMpasiAdapter.ViewHolder>() {

    fun submitList(newItems: List<ResepMpasi>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemResepMpasiBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemResepMpasiBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(resep: ResepMpasi) {
            binding.tvNamaResep.text = resep.nama
            binding.tvKategoriUsia.text = resep.rentangUsia
            binding.tvDeskripsi.text = resep.deskripsi
            binding.tvKalori.text = String.format(Locale.US, "%d kkal", resep.kalori)
            binding.tvProtein.text = String.format(Locale.US, "%.2f g protein", resep.protein)
            binding.tvZatBesi.text = String.format(Locale.US, "%.2f mg Fe", resep.zatBesi)
            binding.tvEstimasiBiaya.text = binding.root.context.getString(R.string.estimasi_biaya_format, resep.estimasiBiaya)
            binding.tvCaraOlah.text = "Bahan: ${resep.bahanUtama}\nCara: ${resep.caraOlah}"

            binding.root.setOnClickListener {
                onItemClick?.invoke(resep)
            }
        }
    }
}
