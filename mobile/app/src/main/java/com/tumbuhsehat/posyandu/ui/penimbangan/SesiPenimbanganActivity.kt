package com.tumbuhsehat.posyandu.ui.penimbangan

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivitySesiPenimbanganBinding
import com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity
import com.tumbuhsehat.posyandu.ui.kms.KmsDigitalActivity
import com.tumbuhsehat.posyandu.ui.login.LoginActivity
import com.tumbuhsehat.posyandu.ui.pengukuran.InputAntropometriActivity

class SesiPenimbanganActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySesiPenimbanganBinding
    private val viewModel: SesiPenimbanganViewModel by viewModels()
    private lateinit var antreanAdapter: AntreanPenimbanganAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySesiPenimbanganBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupSearch()
        setupFilterChips()
        setupBottomNavigation()
        binding.fabTambahBalita.setOnClickListener {
            startActivity(Intent(this, com.tumbuhsehat.posyandu.ui.tambah.TambahBalitaActivity::class.java))
        }
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNavigation.selectedItemId = R.id.nav_penimbangan
    }

    private fun setupRecyclerView() {
        antreanAdapter = AntreanPenimbanganAdapter(
            onTimbangClick = { item ->
                val intent = Intent(this, InputAntropometriActivity::class.java).apply {
                    putExtra(InputAntropometriActivity.EXTRA_ANAK_ID, item.anak.id)
                    putExtra("anak_id", item.anak.id)
                }
                startActivity(intent)
            },
            onProfilClick = { item ->
                val intent = Intent(this, com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity::class.java).apply {
                    putExtra(com.tumbuhsehat.posyandu.ui.profil.DetailRekamJejakBalitaActivity.EXTRA_ANAK_ID, item.anak.id)
                    putExtra("anak_id", item.anak.id)
                }
                startActivity(intent)
            }
        )
        binding.rvAntrean.layoutManager = LinearLayoutManager(this)
        binding.rvAntrean.adapter = antreanAdapter
    }

    private fun setupSearch() {
        binding.etSearchBalita.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.setSearchQuery(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupFilterChips() {
        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipFilterSemua
            when (checkedId) {
                R.id.chipFilterSemua -> viewModel.setFilter(FilterStatus.SEMUA)
                R.id.chipFilterPerluDiukur -> viewModel.setFilter(FilterStatus.PERLU_DIUKUR)
                R.id.chipFilterSelesai -> viewModel.setFilter(FilterStatus.SELESAI)
                R.id.chipFilterFaltering -> viewModel.setFilter(FilterStatus.FALTERING)
            }
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.selectedItemId = R.id.nav_penimbangan

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_penimbangan -> true
                R.id.nav_home -> {
                    val intent = Intent(this, DashboardActivity::class.java).apply {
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
        viewModel.antreanList.observe(this) { list ->
            antreanAdapter.submitList(list)
            if (list.isEmpty()) {
                binding.rvAntrean.visibility = View.GONE
                binding.tvEmptyAntrean.visibility = View.VISIBLE
            } else {
                binding.rvAntrean.visibility = View.VISIBLE
                binding.tvEmptyAntrean.visibility = View.GONE
            }
        }

        viewModel.totalAntrean.observe(this) { total ->
            binding.tvTotalAntrean.text = (total ?: 0).toString()
        }

        viewModel.totalSelesai.observe(this) { selesai ->
            binding.tvSelesaiDitimbang.text = (selesai ?: 0).toString()
        }

        viewModel.totalMenunggu.observe(this) { menunggu ->
            binding.tvMenungguDitimbang.text = (menunggu ?: 0).toString()
        }
    }
}
