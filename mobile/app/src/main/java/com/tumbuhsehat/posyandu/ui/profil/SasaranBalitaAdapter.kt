package com.tumbuhsehat.posyandu.ui.profil

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.databinding.ItemSasaranBalitaBinding
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter

class SasaranBalitaAdapter(
    private val onItemClick: (AnakEntity) -> Unit
) : ListAdapter<AnakEntity, SasaranBalitaAdapter.ViewHolder>(DIFF_CALLBACK) {

    inner class ViewHolder(private val binding: ItemSasaranBalitaBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(anak: AnakEntity) {
            val inisial = anak.namaLengkap.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .map { it.first() }
                .joinToString("")
                .uppercase()

            binding.tvInisial.text = if (inisial.isNotBlank()) inisial else "AN"
            binding.tvNamaAnak.text = anak.namaLengkap

            val usiaBulan = hitungUsiaBulan(anak.tanggalLahir)
            val genderText = if (anak.jenisKelamin.equals("L", ignoreCase = true)) "L" else "P"
            binding.tvJenisKelamin.text = "$genderText ($usiaBulan bln)"

            val ibu = if (!anak.namaIbu.isNullOrBlank()) anak.namaIbu else "-"
            val ayah = if (!anak.namaAyah.isNullOrBlank()) anak.namaAyah else "-"
            binding.tvOrangTua.text = "Ibu: $ibu | Ayah: $ayah"

            binding.tvNik.text = "NIK: ${anak.nik ?: "-"}"

            binding.root.setOnClickListener {
                onItemClick(anak)
            }
        }

        private fun hitungUsiaBulan(tanggalLahir: String): Int {
            return try {
                val birthDate = LocalDate.parse(tanggalLahir.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
                val today = LocalDate.now()
                val period = Period.between(birthDate, today)
                period.years * 12 + period.months
            } catch (_: Exception) {
                0
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSasaranBalitaBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AnakEntity>() {
            override fun areItemsTheSame(oldItem: AnakEntity, newItem: AnakEntity): Boolean {
                return oldItem.id == newItem.id
            }

            override fun areContentsTheSame(oldItem: AnakEntity, newItem: AnakEntity): Boolean {
                return oldItem == newItem
            }
        }
    }
}
