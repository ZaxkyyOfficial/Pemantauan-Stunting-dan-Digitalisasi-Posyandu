package com.tumbuhsehat.posyandu.ui.pengukuran

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.snackbar.Snackbar
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.databinding.ActivityInputAntropometriBinding
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

class InputAntropometriActivity : AppCompatActivity() {

    private lateinit var binding: ActivityInputAntropometriBinding
    private val viewModel: InputAntropometriViewModel by viewModels()

    private var childrenList: List<AnakEntity> = emptyList()

    companion object {
        const val EXTRA_ANAK_ID = "extra_anak_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityInputAntropometriBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupDatePicker()
        setupChildDropdown()
        setupSteppers()
        setupLiveCalculations()
        setupSubmitButton()
        observeViewModel()

        val preselectedAnakId = intent.getIntExtra("anak_id", intent.getIntExtra(EXTRA_ANAK_ID, -1))
        if (preselectedAnakId != -1) {
            viewModel.selectChildById(preselectedAnakId)
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupDatePicker() {
        val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        binding.etTanggalUkur.setText(today)

        binding.etTanggalUkur.setOnClickListener {
            showDatePickerDialog()
        }
    }

    private fun showDatePickerDialog() {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val dialog = DatePickerDialog(this, { _, selectedYear, selectedMonth, selectedDay ->
            val formattedDate = String.format(Locale.US, "%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
            binding.etTanggalUkur.setText(formattedDate)
            viewModel.selectedChild.value?.let { applyChildDefaults(it) }
            triggerInstantCalc()
        }, year, month, day)

        dialog.show()
    }

    private fun hitungUsiaBulan(tanggalLahir: String, tanggalUkur: String): Int {
        return try {
            val lahir = LocalDate.parse(tanggalLahir, DateTimeFormatter.ofPattern("yyyy-MM-dd"))
            val ukur = LocalDate.parse(tanggalUkur, DateTimeFormatter.ofPattern("yyyy-MM-dd"))
            val period = Period.between(lahir, ukur)
            (period.years * 12) + period.months
        } catch (_: Exception) {
            0
        }
    }

    private fun getRealisticDefaults(usiaBulan: Int, jenisKelamin: String): Triple<Float, Float, Float> {
        val m = usiaBulan.coerceIn(0, 60)
        val isMale = jenisKelamin.equals("L", ignoreCase = true)
        val bb = when {
            m == 0 -> if (isMale) 3.30f else 3.20f
            m == 14 -> if (isMale) 9.00f else 8.90f
            m <= 12 -> (if (isMale) 3.30f else 3.20f) + (m * 0.48f)
            m <= 24 -> (if (isMale) 8.90f else 8.60f) + ((m - 12) * 0.18f)
            else -> 11.50f + ((m - 24) * 0.16f)
        }
        val tb = when {
            m == 0 -> if (isMale) 49.90f else 49.10f
            m == 14 -> if (isMale) 75.00f else 74.50f
            m <= 12 -> (if (isMale) 49.90f else 49.10f) + (m * 2.00f)
            m <= 24 -> 73.50f + ((m - 12) * 0.80f)
            else -> 85.50f + ((m - 24) * 0.65f)
        }
        val lk = when {
            m == 0 -> if (isMale) 34.50f else 33.90f
            m == 14 -> 46.00f
            m <= 12 -> 34.50f + (m * 0.90f)
            m <= 24 -> 45.30f + ((m - 12) * 0.15f)
            else -> 46.70f + ((m - 24) * 0.08f)
        }
        val bbRounded = (bb * 100).roundToInt() / 100f
        val tbRounded = (tb * 100).roundToInt() / 100f
        val lkRounded = (lk * 100).roundToInt() / 100f
        return Triple(bbRounded, tbRounded, lkRounded)
    }

    private fun applyChildDefaults(child: AnakEntity) {
        val tglUkur = binding.etTanggalUkur.text.toString().trim().ifEmpty {
            LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        }
        val usiaBulan = hitungUsiaBulan(child.tanggalLahir, tglUkur)
        val (defBb, defTb, defLk) = getRealisticDefaults(usiaBulan, child.jenisKelamin)

        binding.etBeratBadan.setText(String.format(Locale.US, "%.2f", defBb))
        binding.etTinggiBadan.setText(String.format(Locale.US, "%.2f", defTb))
        binding.etLingkarKepala.setText(String.format(Locale.US, "%.2f", defLk))
    }

    private fun setupChildDropdown() {
        viewModel.childrenList.observe(this) { list ->
            childrenList = list
            val childNames = list.map { "${it.namaLengkap} (${if (it.jenisKelamin == "L") "Laki-laki" else "Perempuan"})" }
            val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, childNames)
            binding.actvPilihAnak.setAdapter(adapter)

            binding.actvPilihAnak.setOnItemClickListener { _, _, position, _ ->
                if (position < list.size) {
                    val child = list[position]
                    viewModel.selectChild(child)
                    applyChildDefaults(child)
                    triggerInstantCalc()
                }
            }
        }
    }

    private fun setupSteppers() {
        binding.btnBbMinus.setOnClickListener {
            val current = binding.etBeratBadan.text.toString().toFloatOrNull() ?: 0f
            val updated = (current - 0.10f).coerceAtLeast(0f)
            binding.etBeratBadan.setText(String.format(Locale.US, "%.2f", updated))
            binding.etBeratBadan.setSelection(binding.etBeratBadan.text.length)
        }
        binding.btnBbPlus.setOnClickListener {
            val current = binding.etBeratBadan.text.toString().toFloatOrNull() ?: 0f
            val updated = current + 0.10f
            binding.etBeratBadan.setText(String.format(Locale.US, "%.2f", updated))
            binding.etBeratBadan.setSelection(binding.etBeratBadan.text.length)
        }
        binding.btnTbMinus.setOnClickListener {
            val current = binding.etTinggiBadan.text.toString().toFloatOrNull() ?: 0f
            val updated = (current - 0.50f).coerceAtLeast(0f)
            binding.etTinggiBadan.setText(String.format(Locale.US, "%.2f", updated))
            binding.etTinggiBadan.setSelection(binding.etTinggiBadan.text.length)
        }
        binding.btnTbPlus.setOnClickListener {
            val current = binding.etTinggiBadan.text.toString().toFloatOrNull() ?: 0f
            val updated = current + 0.50f
            binding.etTinggiBadan.setText(String.format(Locale.US, "%.2f", updated))
            binding.etTinggiBadan.setSelection(binding.etTinggiBadan.text.length)
        }
        binding.btnLkMinus.setOnClickListener {
            val current = binding.etLingkarKepala.text.toString().toFloatOrNull() ?: 0f
            val updated = (current - 0.10f).coerceAtLeast(0f)
            binding.etLingkarKepala.setText(String.format(Locale.US, "%.2f", updated))
            binding.etLingkarKepala.setSelection(binding.etLingkarKepala.text.length)
        }
        binding.btnLkPlus.setOnClickListener {
            val current = binding.etLingkarKepala.text.toString().toFloatOrNull() ?: 0f
            val updated = current + 0.10f
            binding.etLingkarKepala.setText(String.format(Locale.US, "%.2f", updated))
            binding.etLingkarKepala.setSelection(binding.etLingkarKepala.text.length)
        }
    }

    private fun setupLiveCalculations() {
        binding.etBeratBadan.doAfterTextChanged { triggerInstantCalc() }
        binding.etTinggiBadan.doAfterTextChanged { triggerInstantCalc() }
    }

    private fun triggerInstantCalc() {
        val berat = binding.etBeratBadan.text.toString().toFloatOrNull() ?: 0f
        val tinggi = binding.etTinggiBadan.text.toString().toFloatOrNull() ?: 0f
        val tgl = binding.etTanggalUkur.text.toString().trim()

        if (berat > 0f && tinggi > 0f && tgl.isNotEmpty()) {
            viewModel.hitungInstan(tgl, berat, tinggi)
        }
    }

    private fun setupSubmitButton() {
        binding.btnSimpanHitung.setOnClickListener {
            val beratStr = binding.etBeratBadan.text.toString().trim()
            val tinggiStr = binding.etTinggiBadan.text.toString().trim()
            val lingkarStr = binding.etLingkarKepala.text.toString().trim()
            val tglUkur = binding.etTanggalUkur.text.toString().trim()

            if (viewModel.selectedChild.value == null) {
                binding.tilPilihAnak.error = "Silakan pilih sasaran balita"
                return@setOnClickListener
            } else {
                binding.tilPilihAnak.error = null
            }

            if (beratStr.isEmpty()) {
                binding.etBeratBadan.error = "Wajib diisi"
                return@setOnClickListener
            }

            if (tinggiStr.isEmpty()) {
                binding.etTinggiBadan.error = "Wajib diisi"
                return@setOnClickListener
            }

            val berat = beratStr.toFloatOrNull() ?: 0f
            val tinggi = tinggiStr.toFloatOrNull() ?: 0f
            val lingkar = lingkarStr.toFloatOrNull()

            viewModel.hitungDanSimpan(
                tanggalUkur = tglUkur,
                beratBadan = berat,
                tinggiBadan = tinggi,
                lingkarKepala = lingkar
            )
        }
    }

    private fun observeViewModel() {
        viewModel.selectedChild.observe(this) { child ->
            if (child != null) {
                val label = "${child.namaLengkap} (${if (child.jenisKelamin == "L") "Laki-laki" else "Perempuan"})"
                binding.actvPilihAnak.setText(label, false)
                val curBb = binding.etBeratBadan.text.toString().trim()
                val curTb = binding.etTinggiBadan.text.toString().trim()
                if (curBb.isEmpty() || curTb.isEmpty() || curBb.toFloatOrNull() == 0f) {
                    applyChildDefaults(child)
                }
                triggerInstantCalc()
            }
        }

        viewModel.isLoading.observe(this) { loading ->
            binding.btnSimpanHitung.isEnabled = !loading
            if (loading) {
                binding.btnSimpanHitung.text = "Memproses..."
            } else {
                binding.btnSimpanHitung.text = getString(R.string.simpan_antrean_lokal)
            }
        }

        viewModel.errorMessage.observe(this) { msg ->
            if (!msg.isNullOrEmpty()) {
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG).show()
            }
        }

        viewModel.saveSuccess.observe(this) { success ->
            if (success == true) {
                Snackbar.make(
                    binding.root,
                    "Data berhasil disimpan ke Antrean Lokal (Room DB)!",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }

        viewModel.analysisResult.observe(this) { hasil ->
            if (hasil != null) {
                binding.cardHasilAnalisis.visibility = View.VISIBLE
                binding.tvUsiaAnalisis.text = "Usia: ${hasil.usiaBulan} Bln"
                binding.tvZscoreBbu.text = hasil.zscoreBbu?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                binding.tvStatusGizi.text = hasil.statusGizi
                if (hasil.statusGizi in listOf("Gizi Buruk", "Gizi Kurang")) {
                    binding.tvStatusGizi.setTextColor(ContextCompat.getColor(this, R.color.terracotta))
                } else {
                    binding.tvStatusGizi.setTextColor(ContextCompat.getColor(this, R.color.sage))
                }
                binding.tvZscoreTbu.text = hasil.zscoreTbu?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                binding.tvStatusStunting.text = hasil.statusStunting
                if (hasil.statusStunting in listOf("Stunted", "Severely Stunted")) {
                    binding.tvStatusStunting.setTextColor(ContextCompat.getColor(this, R.color.terracotta))
                } else {
                    binding.tvStatusStunting.setTextColor(ContextCompat.getColor(this, R.color.sage))
                }
                binding.tvZscoreBbtb.text = hasil.zscoreBbtb?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                val statusWasting = if (hasil.zscoreBbtb == null) {
                    "-"
                } else if (hasil.zscoreBbtb < -2f) {
                    "Wasted"
                } else {
                    "Normal"
                }
                binding.tvStatusWasting.text = statusWasting
                if (statusWasting == "Wasted") {
                    binding.tvStatusWasting.setTextColor(ContextCompat.getColor(this, R.color.terracotta))
                } else {
                    binding.tvStatusWasting.setTextColor(ContextCompat.getColor(this, R.color.sage))
                }
                if (hasil.indikasiFaltering) {
                    binding.layoutFalteringAlert.visibility = View.VISIBLE
                    binding.tvFalteringDetail.text = hasil.detailFaltering
                } else {
                    binding.layoutFalteringAlert.visibility = View.GONE
                }
            }
        }
    }
}
