package com.tumbuhsehat.posyandu.ui.profil

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivityProfilKaderBinding
import com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity
import com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity
import com.tumbuhsehat.posyandu.ui.login.LoginActivity
import com.tumbuhsehat.posyandu.ui.penimbangan.SesiPenimbanganActivity
import com.tumbuhsehat.posyandu.ui.tambah.TambahBalitaActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

open class ProfilKaderActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfilKaderBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var adapter: SasaranBalitaAdapter

    private var totalSasaranCount: Int = 0
    private var sudahDitimbangCount: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfilKaderBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        setupUI()
        setupRecyclerView()
        setupBottomNavigation()
        observeData()
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNavigation.selectedItemId = R.id.nav_profil
    }

    private fun setupUI() {
        val namaKader = sessionManager.kaderNama
        val emailKader = sessionManager.kaderEmail
        val posyandu = sessionManager.posyanduNama
        val desa = sessionManager.wilayahDesa

        binding.tvKaderNama.text = namaKader
        binding.tvKaderEmail.text = emailKader
        binding.tvPosyanduWilayah.text = "$posyandu - $desa"
        binding.tvSubSasaran.text = "Terdaftar di $posyandu"

        val inisial = namaKader.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .map { it.first() }
            .joinToString("")
            .uppercase()
        binding.tvInisialKader.text = if (inisial.isNotBlank()) inisial else "KD"

        binding.btnTambahBalitaProfil.setOnClickListener {
            val intent = Intent(this, TambahBalitaActivity::class.java)
            startActivity(intent)
        }

        binding.btnLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }
    }

    private fun setupRecyclerView() {
        adapter = SasaranBalitaAdapter { anak ->
            val intent = Intent(this, DetailRekamJejakBalitaActivity::class.java).apply {
                putExtra("anak_id", anak.id)
                putExtra(DetailRekamJejakBalitaActivity.EXTRA_ANAK_ID, anak.id)
            }
            startActivity(intent)
        }
        binding.rvSasaranBalita.layoutManager = LinearLayoutManager(this)
        binding.rvSasaranBalita.adapter = adapter
    }

    private fun observeData() {
        val db = AppDatabase.getDatabase(this)
        val posyanduId = if (sessionManager.posyanduId > 0) sessionManager.posyanduId else 1
        val currentMonthPrefix = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))

        db.anakDao().getAnakByPosyandu(posyanduId).observe(this) { listAnak ->
            totalSasaranCount = listAnak.size
            binding.tvTotalSasaran.text = totalSasaranCount.toString()
            adapter.submitList(listAnak)

            val isEmpty = listAnak.isNullOrEmpty()
            binding.tvEmptySasaran.visibility = if (isEmpty) View.VISIBLE else View.GONE
            binding.rvSasaranBalita.visibility = if (isEmpty) View.GONE else View.VISIBLE

            updateTertundaCount()
        }

        db.pengukuranDao().getCountDitimbangBulanIniByPosyandu(currentMonthPrefix, posyanduId).observe(this) { count ->
            sudahDitimbangCount = count ?: 0
            binding.tvSudahDitimbang.text = sudahDitimbangCount.toString()
            updateTertundaCount()
        }
    }

    private fun updateTertundaCount() {
        val tertunda = maxOf(0, totalSasaranCount - sudahDitimbangCount)
        binding.tvTertunda.text = tertunda.toString()
    }

    private fun showLogoutConfirmationDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Keluar Akun")
            .setMessage("Apakah Anda yakin ingin keluar dari akun kader? Seluruh data lokal tetap tersimpan di Room DB.")
            .setPositiveButton("Ya, Keluar") { _, _ ->
                performLogout()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun performLogout() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                sessionManager.clearSession()
                try {
                    cacheDir.deleteRecursively()
                } catch (_: Exception) {}
            }
            val intent = Intent(this@ProfilKaderActivity, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.selectedItemId = R.id.nav_profil
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, DashboardActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_penimbangan -> {
                    startActivity(Intent(this, SesiPenimbanganActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_mpasi -> {
                    startActivity(Intent(this, KmsDigitalActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_profil -> true
                else -> false
            }
        }
    }
}
