package com.tumbuhsehat.posyandu.ui.profil

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.remote.RetrofitClient
import com.tumbuhsehat.posyandu.databinding.ActivityProfilBalitaBinding
import com.tumbuhsehat.posyandu.databinding.BottomSheetKonsultasiAiBinding
import com.tumbuhsehat.posyandu.ui.pengukuran.InputAntropometriActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ProfilBalitaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfilBalitaBinding
    private val viewModel: ProfilBalitaViewModel by viewModels()

    private lateinit var adapter: RiwayatPengukuranAdapter
    private var currentAnakId: Int = 1

    companion object {
        const val EXTRA_ANAK_ID = "extra_anak_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfilBalitaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentAnakId = intent.getIntExtra("anak_id", intent.getIntExtra(EXTRA_ANAK_ID, 1))

        setupToolbar()
        setupRecyclerView()
        setupButtons()
        setupBottomNavigation()
        observeViewModel()

        viewModel.loadProfil(currentAnakId)
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNavigation.selectedItemId = R.id.nav_profil
        viewModel.loadProfil(currentAnakId)
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_profil -> {
                    val intent = Intent(this, ProfilKaderActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                    true
                }
                R.id.nav_home -> {
                    val intent = Intent(this, com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                    true
                }
                R.id.nav_penimbangan -> {
                    val intent = Intent(this, com.tumbuhsehat.posyandu.ui.penimbangan.SesiPenimbanganActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                    true
                }
                R.id.nav_mpasi -> {
                    val intent = Intent(this, com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity.EXTRA_ANAK_ID, currentAnakId)
                        putExtra("anak_id", currentAnakId)
                    }
                    startActivity(intent)
                    finish()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = RiwayatPengukuranAdapter()
        binding.rvRiwayatPengukuran.layoutManager = LinearLayoutManager(this)
        binding.rvRiwayatPengukuran.adapter = adapter
    }

    private fun setupButtons() {
        binding.btnInputPengukuran.setOnClickListener {
            val intent = Intent(this, InputAntropometriActivity::class.java).apply {
                putExtra(InputAntropometriActivity.EXTRA_ANAK_ID, currentAnakId)
                putExtra("anak_id", currentAnakId)
            }
            startActivity(intent)
        }

        binding.btnBukaKms.setOnClickListener {
            val intent = Intent(this, com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity::class.java).apply {
                putExtra(com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity.EXTRA_ANAK_ID, currentAnakId)
                putExtra("anak_id", currentAnakId)
            }
            startActivity(intent)
        }

        binding.btnKonsultasiAi.setOnClickListener {
            showAiConsultationBottomSheet()
        }

        binding.btnRekamJejakLengkap.setOnClickListener {
            val intent = Intent(this, DetailRekamJejakBalitaActivity::class.java).apply {
                putExtra(DetailRekamJejakBalitaActivity.EXTRA_ANAK_ID, currentAnakId)
                putExtra("anak_id", currentAnakId)
            }
            startActivity(intent)
        }
    }

    private fun observeViewModel() {
        val sessionManager = SessionManager(this)
        val posyanduLabel = sessionManager.posyanduNama.ifBlank { "Posyandu Mawar" }

        viewModel.anak.observe(this) { anak ->
            if (anak != null) {
                currentAnakId = anak.id
                binding.tvNamaAnak.text = anak.namaLengkap
                val initials = anak.namaLengkap.split(" ")
                    .mapNotNull { it.firstOrNull()?.toString() }
                    .take(2)
                    .joinToString("")
                    .uppercase()
                binding.tvAvatarInitial.text = if (initials.isNotEmpty()) initials else "B"
                val isLaki = anak.jenisKelamin == "L"
                binding.tvGenderBadge.text = if (isLaki) "Laki-laki" else "Perempuan"
                binding.tvSubInfo.text = "$posyanduLabel • ${sessionManager.wilayahDesa}"
                binding.tvTglLahir.text = viewModel.formatToIndoDate(anak.tanggalLahir)
                binding.tvBBLahir.text = anak.beratLahir?.let { String.format(Locale.US, "%.2f kg", it) } ?: "- kg"
                binding.tvPBLahir.text = anak.panjangLahir?.let { String.format(Locale.US, "%.2f cm", it) } ?: "- cm"
                binding.tvNik.text = "NIK: ${anak.nik ?: "-"}"
                binding.tvOrangtua.text = "Nama Orang Tua: Ibu ${anak.namaIbu ?: "-"} & Bapak ${anak.namaAyah ?: "-"}"
                binding.tvProfilSpeechStatus.text = anak.statusSpeech ?: "Sesuai Usia"
                binding.tvProfilMotorikStatus.text = anak.statusMotorik ?: "Normal / Aktif"
                binding.tvProfilMenuSpesifik.text = anak.rekomendasiMenuSpesifik
                    ?: "Nasi Tim Ikan Kembung & Hati Ayam Daun Kelor (415 kkal, 18.5g Protein, 4.2mg Fe) - 3x sehari."
            }
        }

        viewModel.usiaBulan.observe(this) { months ->
            binding.tvUsia.text = "$months Bulan"
        }

        viewModel.latestPengukuran.observe(this) { p ->
            if (p != null) {
                val usia = viewModel.usiaBulan.value ?: 0
                binding.tvPenimbanganTerakhir.text = "Penimbangan ${viewModel.formatToIndoDate(p.tanggalUkur)} (Usia $usia Bln)"
            }
        }

        viewModel.latestHasil.observe(this) { hasil ->
            val colorSage = android.graphics.Color.parseColor("#4E8752")
            val colorTerracotta = android.graphics.Color.parseColor("#C85A32")

            if (hasil != null) {
                val isStunted = hasil.statusStunting in listOf("Stunted", "Severely Stunted") || (hasil.zscoreTbu ?: 0f) < -2f
                val isUnderweight = hasil.statusGizi in listOf("Gizi Kurang", "Gizi Buruk") || (hasil.zscoreBbu ?: 0f) < -2f
                val isWasted = (hasil.zscoreBbtb ?: 0f) < -2f
                val isFaltering = hasil.indikasiFaltering

                val isDanger = isStunted || isUnderweight || isWasted || isFaltering

                if (isDanger) {
                    binding.tvStatusBadge.text = if (isFaltering) getString(R.string.status_faltering_alert) else getString(R.string.perlu_intervensi)
                    binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_chip_danger)
                    binding.tvStatusBadge.setTextColor(colorTerracotta)
                } else {
                    binding.tvStatusBadge.text = getString(R.string.status_gizi_baik)
                    binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_chip_normal)
                    binding.tvStatusBadge.setTextColor(colorSage)
                }
                binding.tvProfilZscoreTbu.text = hasil.zscoreTbu?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                binding.tvProfilStatusTbu.text = hasil.statusStunting ?: "Normal"
                binding.tvProfilZscoreTbu.setTextColor(if (isStunted) colorTerracotta else colorSage)
                binding.tvProfilStatusTbu.setTextColor(if (isStunted) colorTerracotta else colorSage)
                binding.tvProfilZscoreBbu.text = hasil.zscoreBbu?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                binding.tvProfilStatusBbu.text = hasil.statusGizi ?: "Normal"
                binding.tvProfilZscoreBbu.setTextColor(if (isUnderweight || isFaltering) colorTerracotta else colorSage)
                binding.tvProfilStatusBbu.setTextColor(if (isUnderweight || isFaltering) colorTerracotta else colorSage)
                binding.tvProfilZscoreBbtb.text = hasil.zscoreBbtb?.let { String.format(Locale.US, "%.2f SD", it) } ?: "- SD"
                binding.tvProfilStatusBbtb.text = if (hasil.zscoreBbtb == null) "Belum Lengkap" else if (isWasted) "Wasted" else "Gizi Baik"
                binding.tvProfilZscoreBbtb.setTextColor(if (isWasted) colorTerracotta else colorSage)
                binding.tvProfilStatusBbtb.setTextColor(if (isWasted) colorTerracotta else colorSage)
            } else {
                binding.tvProfilZscoreTbu.text = "- SD"
                binding.tvProfilStatusTbu.text = "Belum Ada Data"
                binding.tvProfilZscoreTbu.setTextColor(colorSage)
                binding.tvProfilStatusTbu.setTextColor(colorSage)

                binding.tvProfilZscoreBbu.text = "- SD"
                binding.tvProfilStatusBbu.text = "Belum Ada Data"
                binding.tvProfilZscoreBbu.setTextColor(colorSage)
                binding.tvProfilStatusBbu.setTextColor(colorSage)

                binding.tvProfilZscoreBbtb.text = "- SD"
                binding.tvProfilStatusBbtb.text = "Belum Ada Data"
                binding.tvProfilZscoreBbtb.setTextColor(colorSage)
                binding.tvProfilStatusBbtb.setTextColor(colorSage)

                binding.tvStatusBadge.text = getString(R.string.status_gizi_baik)
                binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_chip_normal)
                binding.tvStatusBadge.setTextColor(colorSage)
            }
        }

        viewModel.riwayatList.observe(this) { list ->
            adapter.submitList(list)
            binding.tvLogCount.text = "Lihat Semua (${list.size})"
        }
    }

    private fun showAiConsultationBottomSheet() {
        val bottomSheet = BottomSheetDialog(this)
        val sheetBinding = BottomSheetKonsultasiAiBinding.inflate(layoutInflater)
        bottomSheet.setContentView(sheetBinding.root)

        sheetBinding.layoutLoadingAi.visibility = View.VISIBLE
        sheetBinding.layoutContentAi.visibility = View.GONE
        bottomSheet.show()

        sheetBinding.btnTutupAi.setOnClickListener {
            bottomSheet.dismiss()
        }

        val sessionManager = SessionManager(this)
        val anak = viewModel.anak.value
        val usia = viewModel.usiaBulan.value ?: 12
        val pengukuran = viewModel.latestPengukuran.value
        val hasil = viewModel.latestHasil.value

        val payload = mapOf(
            "nama_balita" to (anak?.namaLengkap ?: "Balita"),
            "usia_bulan" to usia,
            "jenis_kelamin" to (anak?.jenisKelamin ?: "L"),
            "bb" to (pengukuran?.beratBadan ?: 8.50f),
            "tb" to (pengukuran?.tinggiBadan ?: 75.00f),
            "lk" to (pengukuran?.lingkarKepala ?: 45.00f),
            "zscore_bbu" to (hasil?.zscoreBbu ?: -0.50f),
            "zscore_tbu" to (hasil?.zscoreTbu ?: -1.20f),
            "zscore_bbtb" to (hasil?.zscoreBbtb ?: -0.20f),
            "riwayat_penyakit" to "Tidak ada catatan riwayat penyakit khusus."
        )

        lifecycleScope.launch {
            val response = try {
                withContext(Dispatchers.IO) {
                    val token = sessionManager.bearerToken ?: ""
                    RetrofitClient.apiService.konsultasiStuntingAI(token, payload)
                }
            } catch (_: Exception) {
                null
            }

            sheetBinding.layoutLoadingAi.visibility = View.GONE
            sheetBinding.layoutContentAi.visibility = View.VISIBLE

            val dataMap = (response?.body()?.get("data") as? Map<*, *>)

            val ringkasan = dataMap?.get("ringkasan_klinis") as? String
                ?: "Balita ${anak?.namaLengkap ?: "Anak"} ($usia bulan) dalam pemantauan rutin posyandu. Z-Score TB/U ${hasil?.zscoreTbu?.let { String.format(Locale.US, "%.2f", it) } ?: "-1.20"} SD."
            val modelName = dataMap?.get("model_ai") as? String
                ?: "Clinical Engine (Kemenkes RI & WHO LMS)"
            val tingkatRisiko = dataMap?.get("tingkat_risiko") as? String
                ?: if ((hasil?.zscoreTbu ?: 0f) < -2f) "TINGGI" else "RENDAH"
            val instruksiRujukan = dataMap?.get("instruksi_rujukan") as? String
                ?: if (tingkatRisiko == "TINGGI") "Rujuk ke Dokter Spesialis Anak Puskesmas Dringu untuk konfirmasi stunting dan intervensi PKMK." else "Lanjutkan pemantauan tumbuh kembang bulanan di posyandu."
            val tindakanKader = dataMap?.get("tindakan_kader") as? String
                ?: "Edukasi orang tua mengenai pemenuhan protein hewani (telur, hati ayam, ikan kembung) setiap kali makan."
            val rawMpasi = dataMap?.get("rekomendasi_mpasi") as? List<*>
            val mpasiText = rawMpasi?.filterIsInstance<String>()?.joinToString("\n• ", prefix = "• ")
                ?: "• Hati ayam kampung (kaya zat besi heme)\n• Telur ayam 1 butir per hari\n• Ikan kembung kukus tinggi omega-3\n• Santan matang penambah densitas kalori"

            sheetBinding.tvModelAi.text = modelName
            sheetBinding.tvBadgeRisiko.text = "RISIKO $tingkatRisiko"
            val isHigh = tingkatRisiko.equals("TINGGI", ignoreCase = true)
            sheetBinding.tvBadgeRisiko.setBackgroundResource(if (isHigh) R.drawable.bg_chip_danger else R.drawable.bg_chip_normal)
            sheetBinding.tvBadgeRisiko.setTextColor(ContextCompat.getColor(this@ProfilBalitaActivity, if (isHigh) R.color.chip_danger_text else R.color.sage))

            sheetBinding.tvRingkasanKlinis.text = ringkasan
            sheetBinding.tvInstruksiRujukan.text = instruksiRujukan
            sheetBinding.tvTindakanKader.text = tindakanKader
            sheetBinding.tvMpasiRekomendasi.text = mpasiText

            sheetBinding.btnSalinCatatan.setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText(
                    "Catatan AI Klinis Stunting",
                    "Status: RISIKO $tingkatRisiko\n$ringkasan\nInstruksi Rujukan: $instruksiRujukan\nTindakan Kader: $tindakanKader"
                )
                clipboard.setPrimaryClip(clip)
                Toast.makeText(this@ProfilBalitaActivity, "Catatan klinis disalin ke papan klip", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
