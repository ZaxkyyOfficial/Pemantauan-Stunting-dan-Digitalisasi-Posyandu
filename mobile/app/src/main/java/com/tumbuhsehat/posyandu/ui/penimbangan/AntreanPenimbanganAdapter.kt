package com.tumbuhsehat.posyandu.ui.penimbangan

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.databinding.ItemAntreanPenimbanganBinding
import java.util.Locale

class AntreanPenimbanganAdapter(
    private var items: List<ItemAntreanBalita> = emptyList(),
    private val onTimbangClick: (ItemAntreanBalita) -> Unit,
    private val onProfilClick: (ItemAntreanBalita) -> Unit
) : RecyclerView.Adapter<AntreanPenimbanganAdapter.ViewHolder>() {

    fun submitList(newItems: List<ItemAntreanBalita>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAntreanPenimbanganBinding.inflate(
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

    inner class ViewHolder(private val binding: ItemAntreanPenimbanganBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ItemAntreanBalita) {
            val anak = item.anak
            binding.tvNomorAntrean.text = String.format(Locale.US, "#%02d", item.nomorAntrean)
            binding.tvNamaBalita.text = anak.namaLengkap

            val genderStr = if (anak.jenisKelamin == "L") "Laki-laki" else "Perempuan"
            val ibuStr = anak.namaIbu?.let { " • Ibu $it" } ?: ""
            binding.tvSubInfo.text = "$genderStr • ${item.usiaBulan} Bulan$ibuStr"

            if (item.sudahDitimbang) {
                binding.tvStatusAntrean.text = "Selesai"
                binding.tvStatusAntrean.setBackgroundResource(R.drawable.bg_chip_normal)
                binding.tvStatusAntrean.setTextColor(Color.parseColor("#4E8752"))

                val p = item.latestPengukuran
                if (p != null) {
                    binding.tvDetailPengukuran.text = String.format(Locale.US, "BB: %.2f kg • TB: %.2f cm", p.beratBadan, p.tinggiBadan)
                } else {
                    binding.tvDetailPengukuran.text = "Sudah ditimbang hari ini"
                }
                binding.btnTimbang.text = "Ukur Ulang"
            } else {
                binding.tvStatusAntrean.text = "Menunggu"
                binding.tvStatusAntrean.setBackgroundResource(R.drawable.bg_chip_danger)
                binding.tvStatusAntrean.setTextColor(Color.parseColor("#C85A32"))
                binding.tvDetailPengukuran.text = "Belum melakukan penimbangan hari ini"
                binding.btnTimbang.text = "+ Timbang"
            }

            if (item.isFaltering) {
                binding.tvFalteringBadge.visibility = View.VISIBLE
            } else {
                binding.tvFalteringBadge.visibility = View.GONE
            }

            binding.btnTimbang.setOnClickListener {
                onTimbangClick(item)
            }

            binding.btnRekamMedis.setOnClickListener {
                onProfilClick(item)
            }
        }
    }
}
