package com.tumbuhsehat.posyandu.ui.kms

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.formatter.ValueFormatter
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivityKmsDigitalBinding
import com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity
import com.tumbuhsehat.posyandu.ui.login.LoginActivity
import com.tumbuhsehat.posyandu.ui.penimbangan.SesiPenimbanganActivity
import java.util.Locale

class KmsDigitalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityKmsDigitalBinding
    private val viewModel: KmsDigitalViewModel by viewModels()
    private lateinit var resepAdapter: ResepMpasiAdapter

    private var isShowingBbu = true
    private var currentAnakId: Int = 1

    companion object {
        const val EXTRA_ANAK_ID = "extra_anak_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityKmsDigitalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentAnakId = intent.getIntExtra("anak_id", intent.getIntExtra(EXTRA_ANAK_ID, 1))

        setupChart()
        setupResepList()
        setupToggle()
        setupBottomNavigation()
        observeViewModel()

        viewModel.loadData(currentAnakId)
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNavigation.selectedItemId = R.id.nav_mpasi
    }

    private fun setupChart() {
        val chart = binding.lineChartKms
        chart.description.isEnabled = false
        chart.setTouchEnabled(true)
        chart.isDragEnabled = true
        chart.setScaleEnabled(true)
        chart.setPinchZoom(true)
        chart.setDrawGridBackground(false)
        chart.setBackgroundColor(Color.TRANSPARENT)
        chart.setNoDataText("Memuat kurva standar WHO...")
        chart.setNoDataTextColor(Color.parseColor("#41493E"))

        val xAxis = chart.xAxis
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.textColor = Color.parseColor("#41493E")
        xAxis.textSize = 10f
        xAxis.setDrawGridLines(true)
        xAxis.gridColor = Color.parseColor("#E2E8F0")
        xAxis.axisMinimum = 0f
        xAxis.axisMaximum = 24f
        xAxis.granularity = 2f
        xAxis.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                return "${value.toInt()} bln"
            }
        }

        val yAxisLeft = chart.axisLeft
        yAxisLeft.textColor = Color.parseColor("#41493E")
        yAxisLeft.textSize = 10f
        yAxisLeft.setDrawGridLines(true)
        yAxisLeft.gridColor = Color.parseColor("#E2E8F0")
        yAxisLeft.axisMinimum = 1f
        yAxisLeft.axisMaximum = 18f

        chart.axisRight.isEnabled = false
        chart.legend.textColor = Color.parseColor("#0C2E28")
        chart.legend.textSize = 10f
    }

    private fun setupResepList() {
        resepAdapter = ResepMpasiAdapter { resep ->
            val bottomSheet = MpasiDetailBottomSheetFragment.newInstance(resep, currentAnakId)
            bottomSheet.show(supportFragmentManager, MpasiDetailBottomSheetFragment.TAG)
        }
        binding.rvResepMpasi.layoutManager = LinearLayoutManager(this)
        binding.rvResepMpasi.adapter = resepAdapter
    }

    private fun setupToggle() {
        binding.btnBbu.setOnClickListener {
            if (!isShowingBbu) {
                isShowingBbu = true
                binding.btnBbu.setBackgroundColor(getColor(R.color.primary))
                binding.btnBbu.setTextColor(getColor(R.color.white))
                binding.btnTbu.setBackgroundColor(getColor(R.color.surface_container))
                binding.btnTbu.setTextColor(getColor(R.color.on_surface_variant))
                binding.tvChartTitle.text = getString(R.string.kurva_who_bbu)
                binding.lineChartKms.axisLeft.axisMinimum = 1f
                binding.lineChartKms.axisLeft.axisMaximum = 18f
                updateChartData()
            }
        }

        binding.btnTbu.setOnClickListener {
            if (isShowingBbu) {
                isShowingBbu = false
                binding.btnTbu.setBackgroundColor(getColor(R.color.primary))
                binding.btnTbu.setTextColor(getColor(R.color.white))
                binding.btnBbu.setBackgroundColor(getColor(R.color.surface_container))
                binding.btnBbu.setTextColor(getColor(R.color.on_surface_variant))
                binding.tvChartTitle.text = getString(R.string.kurva_who_tbu)
                binding.lineChartKms.axisLeft.axisMinimum = 40f
                binding.lineChartKms.axisLeft.axisMaximum = 100f
                updateChartData()
            }
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.selectedItemId = R.id.nav_mpasi

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_mpasi -> true
                R.id.nav_home -> {
                    val intent = Intent(this, DashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    true
                }
                R.id.nav_penimbangan -> {
                    val intent = Intent(this, SesiPenimbanganActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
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
        val session = SessionManager(this)
        val posyanduLabel = if (session.isLoggedIn && session.posyanduNama.isNotBlank()) session.posyanduNama else "Posyandu Mawar"

        viewModel.anak.observe(this) { anak ->
            if (anak != null) {
                currentAnakId = anak.id
                binding.tvNamaBalita.text = anak.namaLengkap
                val initials = anak.namaLengkap.split(" ")
                    .mapNotNull { it.firstOrNull()?.toString() }
                    .take(2)
                    .joinToString("")
                    .uppercase()
                binding.tvAvatarInitial.text = if (initials.isNotEmpty()) initials else "B"

                val genderText = if (anak.jenisKelamin == "L") "Laki-laki" else "Perempuan"
                val months = viewModel.usiaBulan.value
                binding.tvChildMeta.text = if (months != null) {
                    "$genderText • $posyanduLabel • $months Bulan"
                } else {
                    "$genderText • $posyanduLabel"
                }
            }
        }

        viewModel.usiaBulan.observe(this) { months ->
            val anak = viewModel.anak.value
            val genderText = if (anak?.jenisKelamin == "P") "Perempuan" else "Laki-laki"
            binding.tvChildMeta.text = "$genderText • $posyanduLabel • $months Bulan"
        }

        viewModel.latestMeasurement.observe(this) { p ->
            if (p != null) {
                binding.tvKmsBb.text = String.format(Locale.US, "%.2f kg", p.beratBadan)
                binding.tvKmsTb.text = String.format(Locale.US, "%.2f cm", p.tinggiBadan)
            } else {
                binding.tvKmsBb.text = "- kg"
                binding.tvKmsTb.text = "- cm"
            }
        }

        viewModel.latestStatus.observe(this) { status ->
            binding.tvKmsStatus.text = status ?: "Normal (Terdata)"
        }

        viewModel.lineDataBbu.observe(this) { lineData ->
            if (isShowingBbu) {
                binding.lineChartKms.data = lineData
                binding.lineChartKms.invalidate()
            }
        }

        viewModel.lineDataTbu.observe(this) { lineData ->
            if (!isShowingBbu) {
                binding.lineChartKms.data = lineData
                binding.lineChartKms.invalidate()
            }
        }

        viewModel.resepList.observe(this) { list ->
            resepAdapter.submitList(list)
        }

        viewModel.measurements.observe(this) {}
    }

    private fun updateChartData() {
        val lineData = if (isShowingBbu) {
            viewModel.lineDataBbu.value
        } else {
            viewModel.lineDataTbu.value
        }

        if (lineData != null) {
            binding.lineChartKms.data = lineData
            binding.lineChartKms.animateX(400)
            binding.lineChartKms.invalidate()
        }
    }
}
