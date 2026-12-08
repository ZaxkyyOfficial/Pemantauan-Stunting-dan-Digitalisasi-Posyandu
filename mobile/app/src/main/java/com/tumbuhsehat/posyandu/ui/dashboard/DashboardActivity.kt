package com.tumbuhsehat.posyandu.ui.dashboard

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivityDashboardBinding
import com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity
import com.tumbuhsehat.posyandu.ui.login.LoginActivity
import com.tumbuhsehat.posyandu.ui.pengukuran.InputAntropometriActivity
import com.tumbuhsehat.posyandu.ui.penimbangan.SesiPenimbanganActivity
import com.tumbuhsehat.posyandu.ui.profil.ProfilBalitaActivity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding
    private val viewModel: DashboardViewModel by viewModels()

    private lateinit var falteringAdapter: FalteringAdapter
    private lateinit var penimbanganAdapter: PenimbanganTerakhirAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupDateAndHeader()
        setupRecyclerViews()
        setupClickListeners()
        setupBottomNavigation()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNavigation.selectedItemId = R.id.nav_home
        viewModel.loadDashboardData()
    }

    private fun setupDateAndHeader() {
        val session = SessionManager(this)
        val now = LocalDate.now()
        val formatter = DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale("id", "ID"))
        val posyandu = if (session.isLoggedIn && session.posyanduNama.isNotBlank()) {
            session.posyanduNama
        } else {
            "Posyandu Mawar"
        }
        binding.tvTanggal.text = "${now.format(formatter)} • $posyandu"
        val kader = if (session.isLoggedIn && session.kaderNama.isNotBlank()) {
            session.kaderNama
        } else {
            "Kader Siti"
        }
        binding.tvGreeting.text = getString(R.string.greeting_format, kader)
    }

    private fun setupRecyclerViews() {
        falteringAdapter = FalteringAdapter { item ->
            val intent = Intent(this, com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity::class.java).apply {
                putExtra(com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity.EXTRA_ANAK_ID, item.anakId)
                putExtra("anak_id", item.anakId)
            }
            startActivity(intent)
        }
        binding.rvFaltering.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvFaltering.adapter = falteringAdapter

        penimbanganAdapter = PenimbanganTerakhirAdapter { item ->
            val intent = Intent(this, com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity::class.java).apply {
                putExtra(com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity.EXTRA_ANAK_ID, item.anakId)
                putExtra("anak_id", item.anakId)
            }
            startActivity(intent)
        }
        binding.rvPenimbanganTerakhir.layoutManager = LinearLayoutManager(this)
        binding.rvPenimbanganTerakhir.adapter = penimbanganAdapter
    }

    private fun setupClickListeners() {
        binding.btnInputAntropometri.setOnClickListener {
            startActivity(Intent(this, InputAntropometriActivity::class.java))
        }

        binding.btnTambahBalita.setOnClickListener {
            startActivity(Intent(this, com.tumbuhsehat.posyandu.ui.tambah.TambahBalitaActivity::class.java))
        }

        binding.btnTinjau.setOnClickListener {
            binding.scrollView.smoothScrollTo(0, binding.rvFaltering.top)
            Toast.makeText(this, "Meninjau kasus balita faltering aktif", Toast.LENGTH_SHORT).show()
        }

        binding.btnUjiSinyal.setOnClickListener {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            val activeNetwork = cm?.activeNetworkInfo
            val isConnected = activeNetwork != null && activeNetwork.isConnectedOrConnecting
            val statusMsg = if (isConnected) {
                "Sinyal Terhubung (Online). Sinkronisasi siap dilakukan."
            } else {
                "Mode Offline Aktif. Penyimpanan lokal Room DB berjalan normal."
            }
            Snackbar.make(binding.root, statusMsg, Snackbar.LENGTH_LONG).show()
        }

        binding.btnSyncSekarang.setOnClickListener {
            viewModel.syncNow()
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.selectedItemId = R.id.nav_home

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_penimbangan -> {
                    val intent = Intent(this, SesiPenimbanganActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    true
                }
                R.id.nav_mpasi -> {
                    val defaultAnakId = if (viewModel.currentPosyanduId == 2) 3 else 1
                    val intent = Intent(this, KmsDigitalActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(KmsDigitalActivity.EXTRA_ANAK_ID, defaultAnakId)
                        putExtra("anak_id", defaultAnakId)
                    }
                    startActivity(intent)
                    true
                }
                R.id.nav_profil -> {
                    val session = SessionManager(this)
                    if (session.isLoggedIn) {
                        val intent = Intent(this, com.tumbuhsehat.posyandu.ui.profil.ProfilKaderActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(intent)
                    } else {
                        startActivity(Intent(this, LoginActivity::class.java))
                    }
                    true
                }
                else -> false
            }
        }

        binding.bottomNavigation.setOnItemReselectedListener {}
    }

    private fun observeViewModel() {
        viewModel.pendingSyncCount.observe(this) { count ->
            val pending = count ?: 0
            binding.badgePending.text = getString(R.string.data_tertunda_format, pending)
            if (pending > 0) {
                binding.tvAntreanCount.text = getString(R.string.data_antrean_format, pending)
                binding.tvAntreanCount.setBackgroundResource(R.drawable.bg_pill_dark)
                binding.tvSyncStatus.text = getString(R.string.siap_diunggah)
                binding.tvSyncInfo.text = "$pending data penimbangan offline tersimpan di Room DB."
            } else {
                binding.tvAntreanCount.text = getString(R.string.semua_data_tersinkron)
                binding.tvAntreanCount.setBackgroundColor(android.graphics.Color.parseColor("#4E8752"))
                binding.tvSyncStatus.text = "Sinkronisasi Terpadu (Lokal -> Puskesmas -> Cloud)"
                binding.tvSyncInfo.text = "Semua data lokal telah sinkron dengan server puskesmas."
            }
        }

        viewModel.isSyncing.observe(this) { syncing ->
            binding.btnSyncSekarang.isEnabled = !syncing
            if (syncing) {
                binding.btnSyncSekarang.text = getString(R.string.sedang_sinkronisasi)
                binding.progressSync.isIndeterminate = true
                binding.tvSyncStatus.text = "Proses Sinkronisasi..."
            } else {
                binding.btnSyncSekarang.text = getString(R.string.sinkronkan_sekarang)
                binding.progressSync.isIndeterminate = false
                binding.progressSync.progress = 100
            }
        }

        viewModel.syncMessage.observe(this) { msg ->
            if (!msg.isNullOrEmpty()) {
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG).show()
            }
        }

        viewModel.falteringList.observe(this) { list ->
            falteringAdapter.submitList(list)
            binding.tvFalteringCount.text = "${list.size} Balita"
            binding.tvFalteringBadge.text = "${list.size} Kasus"
        }

        viewModel.recentMeasurements.observe(this) { list ->
            penimbanganAdapter.submitList(list)
        }

        viewModel.attendanceStats.observe(this) { (hadir, total) ->
            val target = if (total > 0) total else 2
            val percent = if (target > 0) ((hadir * 100) / target).coerceAtMost(100) else 0

            binding.tvHadirCount.text = "$hadir"
            binding.tvTotalTarget.text = "/ $target"
            binding.tvPersentaseHadir.text = getString(R.string.tercapai_format, percent)
            binding.progressKehadiran.progress = percent
        }
    }
}
