package com.tumbuhsehat.posyandu.ui.profil

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity
import com.tumbuhsehat.posyandu.data.local.entity.EvaluasiKlinisEntity
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import com.tumbuhsehat.posyandu.data.local.entity.TindakanBayiEntity
import com.tumbuhsehat.posyandu.data.remote.RetrofitClient
import com.tumbuhsehat.posyandu.databinding.ActivityDetailRekamJejakBalitaBinding
import com.tumbuhsehat.posyandu.databinding.BottomSheetBukuKiaMilestoneBinding
import com.tumbuhsehat.posyandu.domain.DevelopmentalScoreMapper
import com.tumbuhsehat.posyandu.domain.MilestoneData
import com.tumbuhsehat.posyandu.worker.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DetailRekamJejakBalitaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailRekamJejakBalitaBinding
    private lateinit var database: AppDatabase
    private lateinit var sessionManager: SessionManager

    private var currentAnakId: Int = 1
    private var anak: AnakEntity? = null
    private var latestPengukuran: PengukuranEntity? = null
    private var latestHasil: HasilAnalisisEntity? = null
    private var isShowingBbu = true

    companion object {
        const val EXTRA_ANAK_ID = "extra_anak_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailRekamJejakBalitaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        database = AppDatabase.getDatabase(this)
        sessionManager = SessionManager(this)

        currentAnakId = intent.getIntExtra("anak_id", intent.getIntExtra(EXTRA_ANAK_ID, 1))

        setupToolbar()
        setupChartConfig()
        setupSpeechMotorikChartConfig()
        setupListeners()
        observeData()
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener {
            finish()
        }
    }

    private fun setupSpeechMotorikChartConfig() {
        val chart = binding.lineChartSpeechMotorik
        chart.description.isEnabled = false
        chart.setDrawGridBackground(false)
        chart.setBackgroundColor(Color.TRANSPARENT)
        chart.setTouchEnabled(true)
        chart.isDragEnabled = false
        chart.setScaleEnabled(false)
        chart.setPinchZoom(false)
        chart.isDoubleTapToZoomEnabled = false
        chart.isHighlightPerTapEnabled = true
        chart.setNoDataText("Belum ada riwayat evaluasi speech dan motorik.")
        chart.setNoDataTextColor(Color.parseColor("#475569"))

        val xAxis = chart.xAxis
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.textColor = Color.parseColor("#475569")
        xAxis.textSize = 10f
        xAxis.setDrawGridLines(true)
        xAxis.gridColor = Color.parseColor("#F1F5F9")
        xAxis.granularity = 1f
        xAxis.isGranularityEnabled = true
        xAxis.setAvoidFirstLastClipping(true)

        val yAxisLeft = chart.axisLeft
        yAxisLeft.textColor = Color.parseColor("#334155")
        yAxisLeft.textSize = 10f
        yAxisLeft.setDrawGridLines(true)
        yAxisLeft.gridColor = Color.parseColor("#E2E8F0")
        yAxisLeft.axisMinimum = 0.7f
        yAxisLeft.axisMaximum = 3.3f
        yAxisLeft.granularity = 1f
        yAxisLeft.isGranularityEnabled = true
        yAxisLeft.setLabelCount(5, false)
        yAxisLeft.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                return when {
                    kotlin.math.abs(value - 1f) < 0.05f -> "1 Stimulasi"
                    kotlin.math.abs(value - 2f) < 0.05f -> "2 Sesuai"
                    kotlin.math.abs(value - 3f) < 0.05f -> "3 Aktif"
                    else -> ""
                }
            }
        }

        chart.axisRight.isEnabled = false
        chart.legend.textColor = Color.parseColor("#0C2E28")
        chart.legend.textSize = 10f
        chart.legend.isWordWrapEnabled = true
    }

    private fun setupChartConfig() {
        val chart = binding.lineChartKms
        chart.description.isEnabled = false
        chart.setTouchEnabled(true)
        chart.isDragEnabled = true
        chart.setScaleEnabled(true)
        chart.setPinchZoom(true)
        chart.setDrawGridBackground(false)
        chart.setBackgroundColor(Color.TRANSPARENT)
        chart.setNoDataText("Memuat data pertumbuhan...")
        chart.setNoDataTextColor(Color.parseColor("#475569"))

        val xAxis = chart.xAxis
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.textColor = Color.parseColor("#475569")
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
        yAxisLeft.textColor = Color.parseColor("#475569")
        yAxisLeft.textSize = 10f
        yAxisLeft.setDrawGridLines(true)
        yAxisLeft.gridColor = Color.parseColor("#E2E8F0")

        chart.axisRight.isEnabled = false
        chart.legend.textColor = Color.parseColor("#0C2E28")
        chart.legend.textSize = 10f
    }

    private fun setupListeners() {
        binding.btnToggleBbu.setOnClickListener {
            if (!isShowingBbu) {
                isShowingBbu = true
                binding.btnToggleBbu.setBackgroundColor(getColor(R.color.primary))
                binding.btnToggleBbu.setTextColor(getColor(R.color.white))
                binding.btnToggleTbu.setBackgroundColor(getColor(R.color.white))
                binding.btnToggleTbu.setTextColor(getColor(R.color.primary))
                refreshChart()
            }
        }

        binding.btnToggleTbu.setOnClickListener {
            if (isShowingBbu) {
                isShowingBbu = false
                binding.btnToggleTbu.setBackgroundColor(getColor(R.color.primary))
                binding.btnToggleTbu.setTextColor(getColor(R.color.white))
                binding.btnToggleBbu.setBackgroundColor(getColor(R.color.white))
                binding.btnToggleBbu.setTextColor(getColor(R.color.primary))
                refreshChart()
            }
        }

        binding.btnPanduanKia.setOnClickListener {
            showBukuKiaBottomSheet()
        }

        binding.btnUpdatePerkembangan.setOnClickListener {
            showUpdatePerkembanganDialog()
        }

        binding.btnCatatTindakan.setOnClickListener {
            showCatatTindakanDialog()
        }

        binding.btnAnalisisAi.setOnClickListener {
            runAiConsultation()
        }
    }

    private fun observeData() {
        val posyanduId = sessionManager.posyanduId.coerceAtLeast(1)
        database.anakDao().getAnakByIdLive(currentAnakId, posyanduId).observe(this) { child ->
            if (child != null) {
                anak = child
                renderChildInfo(child)
                refreshChart()
                refreshSpeechMotorikHistory(child)
            }
        }

        database.evaluasiKlinisDao().getHistoryByBalitaLive(currentAnakId).observe(this) { history ->
            renderSpeechMotorikChart(history)
        }

        database.tindakanBayiDao().getTindakanByAnak(currentAnakId).observe(this) { list ->
            renderTindakanList(list)
        }
    }

    private fun renderChildInfo(child: AnakEntity) {
        binding.tvNamaBalita.text = child.namaLengkap
        binding.tvNikBalita.text = if (!child.nik.isNullOrEmpty()) "NIK: ${child.nik}" else "NIK Tidak Terdaftar"
        binding.tvNamaIbu.text = "Ibu ${child.namaIbu ?: "-"}"
        binding.tvNamaPosyandu.text = sessionManager.posyanduNama

        val initials = child.namaLengkap.split(" ")
            .mapNotNull { it.firstOrNull()?.toString() }
            .take(2)
            .joinToString("")
            .uppercase()
        binding.tvInisialBalita.text = if (initials.isNotEmpty()) initials else "B"

        val usia = hitungUsiaBulan(child.tanggalLahir)
        val jk = if (child.jenisKelamin == "L") "Laki-laki" else "Perempuan"
        binding.tvUsiaDanJk.text = "$usia bln • $jk"

        val speech = child.statusSpeech ?: "Sesuai Usia"
        binding.badgeStatusSpeech.text = speech
        applyDevelopmentalChipStyle(binding.badgeStatusSpeech, speech)
        binding.tvCatatanSpeech.text = child.catatanSpeech ?: "Responsif terhadap panggilan dan rangsangan suara."

        val motorik = child.statusMotorik ?: "Normal / Aktif"
        binding.badgeStatusMotorik.text = motorik
        applyDevelopmentalChipStyle(binding.badgeStatusMotorik, motorik)
        binding.tvCatatanMotorik.text = child.catatanMotorik ?: "Aktivitas fisik aktif dan stabil."

        lifecycleScope.launch(Dispatchers.IO) {
            val measurements = database.pengukuranDao().getPengukuranAscByAnakId(child.id)
            latestPengukuran = measurements.lastOrNull()
            if (latestPengukuran != null) {
                latestHasil = database.hasilAnalisisDao().getByPengukuranId(latestPengukuran!!.id)
            }

            withContext(Dispatchers.Main) {
                if (latestPengukuran != null) {
                    val bb = String.format(Locale.US, "%.2f", latestPengukuran!!.beratBadan)
                    val tb = String.format(Locale.US, "%.2f", latestPengukuran!!.tinggiBadan)
                    val zBbu = latestHasil?.zscoreBbu?.let { String.format(Locale.US, "%.2f", it) } ?: "-"
                    val zTbu = latestHasil?.zscoreTbu?.let { String.format(Locale.US, "%.2f", it) } ?: "-"
                    binding.tvKmsSummary.text = "Antropometri Terakhir: BB $bb kg (Z: $zBbu SD) • TB $tb cm (Z: $zTbu SD)"

                    val stunting = latestHasil?.statusStunting ?: "Normal"
                    binding.badgeStatusGizi.text = stunting
                    if (stunting == "Severely Stunted" || stunting == "Stunted") {
                        binding.badgeStatusGizi.setTextColor(getColor(R.color.terracotta))
                    } else {
                        binding.badgeStatusGizi.setTextColor(getColor(R.color.sage))
                    }
                }

                val menu = child.rekomendasiMenuSpesifik ?: generatePersonalizedMenu(
                    usia,
                    latestHasil?.statusStunting,
                    latestHasil?.zscoreBbtb,
                    latestHasil?.indikasiFaltering ?: false
                )
                binding.tvMenuSpesifik.text = menu
            }
        }
    }

    private fun renderTindakanList(list: List<TindakanBayiEntity>) {
        val container = binding.layoutDaftarTindakan
        container.removeAllViews()

        if (list.isEmpty()) {
            binding.tvEmptyTindakan.visibility = View.VISIBLE
            return
        }

        binding.tvEmptyTindakan.visibility = View.GONE
        for (item in list) {
            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(12, 10, 12, 10)
                background = getDrawable(R.drawable.bg_metric_box_white)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 8) }
                layoutParams = params
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            val tvJenis = TextView(this).apply {
                text = item.jenisTindakan
                setTextColor(Color.parseColor("#0C2E28"))
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvTanggal = TextView(this).apply {
                text = item.tanggalTindakan
                setTextColor(Color.parseColor("#64748B"))
                textSize = 11f
            }

            topRow.addView(tvJenis)
            topRow.addView(tvTanggal)
            itemLayout.addView(topRow)

            val tvPetugas = TextView(this).apply {
                text = "Pelaksana: ${item.petugasPelaksana ?: "Kader Posyandu"}"
                setTextColor(Color.parseColor("#334155"))
                textSize = 11f
                setPadding(0, 2, 0, 0)
            }
            itemLayout.addView(tvPetugas)

            if (!item.catatanTindakLanjut.isNullOrBlank()) {
                val tvCatatan = TextView(this).apply {
                    text = "Tindak Lanjut: ${item.catatanTindakLanjut}"
                    setTextColor(Color.parseColor("#475569"))
                    textSize = 11f
                    setPadding(0, 2, 0, 0)
                }
                itemLayout.addView(tvCatatan)
            }

            container.addView(itemLayout)
        }
    }

    private fun refreshChart() {
        val child = anak ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val measurements = database.pengukuranDao().getPengukuranAscByAnakId(child.id)
            val indicator = if (isShowingBbu) "BBU" else "TBU"
            val curves = try {
                database.standarWhoDao().getCurves(indicator, child.jenisKelamin)
            } catch (_: Exception) {
                emptyList()
            }

            val medianEntries = ArrayList<Entry>()
            val minus2Entries = ArrayList<Entry>()
            val minus3Entries = ArrayList<Entry>()
            val plus2Entries = ArrayList<Entry>()

            for (c in curves) {
                if (c.bulanUsia > 24) continue
                val m = c.bulanUsia.toFloat()
                val lVal = c.lValue.toDouble()
                val mVal = c.mValue.toDouble()
                val sVal = c.sValue.toDouble()

                val med = mVal.toFloat()
                val p2 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(2.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 + lVal * sVal * 2.0, 1.0 / lVal)).toFloat()
                }
                val m2 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-2.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 + lVal * sVal * -2.0, 1.0 / lVal)).toFloat()
                }
                val m3 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-3.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 + lVal * sVal * -3.0, 1.0 / lVal)).toFloat()
                }

                medianEntries.add(Entry(m, med))
                plus2Entries.add(Entry(m, p2))
                minus2Entries.add(Entry(m, m2))
                minus3Entries.add(Entry(m, m3))
            }

            val childEntries = ArrayList<Entry>()
            for (p in measurements) {
                val age = hitungUsiaBulan(child.tanggalLahir, p.tanggalUkur).toFloat()
                val value = if (isShowingBbu) p.beratBadan else p.tinggiBadan
                childEntries.add(Entry(age, value))
            }

            withContext(Dispatchers.Main) {
                val dataSets = ArrayList<com.github.mikephil.charting.interfaces.datasets.ILineDataSet>()

                val setPlus2 = LineDataSet(plus2Entries, "+2 SD").apply {
                    color = Color.parseColor("#94A3B8")
                    lineWidth = 1f
                    setDrawCircles(false)
                    setDrawValues(false)
                }
                val setMedian = LineDataSet(medianEntries, "Median 0").apply {
                    color = Color.parseColor("#4E8752")
                    lineWidth = 1.5f
                    setDrawCircles(false)
                    setDrawValues(false)
                }
                val setMinus2 = LineDataSet(minus2Entries, "-2 SD").apply {
                    color = Color.parseColor("#C85A32")
                    lineWidth = 1.2f
                    setDrawCircles(false)
                    setDrawValues(false)
                }
                val setMinus3 = LineDataSet(minus3Entries, "-3 SD").apply {
                    color = Color.parseColor("#991B1B")
                    lineWidth = 1f
                    setDrawCircles(false)
                    setDrawValues(false)
                }

                val labelChild = if (isShowingBbu) "BB Anak (kg)" else "TB Anak (cm)"
                val setChild = LineDataSet(childEntries, labelChild).apply {
                    color = Color.parseColor("#0C2E28")
                    lineWidth = 2.5f
                    circleRadius = 4.5f
                    setCircleColor(Color.parseColor("#0C2E28"))
                    setDrawCircleHole(false)
                    valueTextColor = Color.parseColor("#0C2E28")
                    valueTextSize = 9f
                    valueFormatter = object : ValueFormatter() {
                        override fun getPointLabel(entry: Entry?): String {
                            return entry?.let { String.format(Locale.US, "%.2f", it.y) } ?: ""
                        }
                    }
                }

                dataSets.add(setPlus2)
                dataSets.add(setMedian)
                dataSets.add(setMinus2)
                dataSets.add(setMinus3)
                dataSets.add(setChild)

                binding.lineChartKms.data = LineData(dataSets)
                binding.lineChartKms.invalidate()
            }
        }
    }

    private fun applyDevelopmentalChipStyle(chipView: TextView, statusText: String) {
        val score = DevelopmentalScoreMapper.statusToScore(statusText)
        if (score == 1) {
            chipView.setBackgroundResource(R.drawable.bg_chip_danger)
            chipView.setTextColor(getColor(R.color.chip_danger_text))
        } else {
            chipView.setBackgroundResource(R.drawable.bg_chip_normal)
            chipView.setTextColor(getColor(R.color.chip_normal_text))
        }
    }

    private fun refreshSpeechMotorikHistory(child: AnakEntity) {
        lifecycleScope.launch(Dispatchers.IO) {
            val localHistory = database.evaluasiKlinisDao().getHistoryByBalitaSync(child.id)
            withContext(Dispatchers.Main) {
                renderSpeechMotorikChart(localHistory)
            }

            try {
                val response = RetrofitClient.apiService.getHistoryMotorikSpeech(
                    token = sessionManager.bearerToken,
                    id = child.serverId ?: child.id
                )
                if (response.isSuccessful && response.body() != null) {
                    val rawList = response.body()?.get("data") as? List<*> ?: return@launch
                    var updated = false
                    for (item in rawList) {
                        val map = item as? Map<*, *> ?: continue
                        val serverId = (map["id"] as? Number)?.toInt()
                        val tanggal = map["tanggal_evaluasi"] as? String ?: continue
                        val statusSpeech = map["status_speech"] as? String ?: "Sesuai Usia"
                        val skorSpeech = (map["skor_speech"] as? Number)?.toInt()
                            ?: DevelopmentalScoreMapper.statusToScore(statusSpeech)
                        val catatanSpeech = map["catatan_speech"] as? String
                        val statusMotorik = map["status_motorik"] as? String ?: "Normal / Aktif"
                        val skorMotorik = (map["skor_motorik"] as? Number)?.toInt()
                            ?: DevelopmentalScoreMapper.statusToScore(statusMotorik)
                        val catatanMotorik = map["catatan_motorik"] as? String
                        val petugas = map["petugas_pelaksana"] as? String

                        val existing = (if (serverId != null) database.evaluasiKlinisDao().getByServerId(serverId) else null)
                            ?: database.evaluasiKlinisDao().getByBalitaAndTanggal(child.id, tanggal)
                        if (existing == null || existing.isSynced) {
                            database.evaluasiKlinisDao().insert(
                                EvaluasiKlinisEntity(
                                    id = existing?.id ?: 0,
                                    balitaId = child.id,
                                    tanggal = tanggal,
                                    statusSpeech = statusSpeech,
                                    skorSpeech = skorSpeech,
                                    catatanSpeech = catatanSpeech,
                                    statusMotorik = statusMotorik,
                                    skorMotorik = skorMotorik,
                                    catatanMotorik = catatanMotorik,
                                    petugasPelaksana = petugas,
                                    isSynced = true,
                                    serverId = serverId
                                )
                            )
                            updated = true
                        }
                    }
                    if (updated) {
                        val refreshed = database.evaluasiKlinisDao().getHistoryByBalitaSync(child.id)
                        withContext(Dispatchers.Main) {
                            renderSpeechMotorikChart(refreshed)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun formatChartDateLabel(tanggalStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val formatter = SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID"))
            val parsed = parser.parse(tanggalStr)
            if (parsed != null) formatter.format(parsed) else tanggalStr
        } catch (_: Exception) {
            tanggalStr
        }
    }

    private fun renderSpeechMotorikChart(history: List<EvaluasiKlinisEntity>) {
        val chart = binding.lineChartSpeechMotorik
        if (history.isEmpty()) {
            chart.visibility = View.GONE
            binding.tvEmptySpeechMotorikChart.visibility = View.VISIBLE
            chart.clear()
            return
        }

        chart.visibility = View.VISIBLE
        binding.tvEmptySpeechMotorikChart.visibility = View.GONE

        val dateLabels = history.map { formatChartDateLabel(it.tanggal) }
        val speechEntries = ArrayList<Entry>()
        val motorikEntries = ArrayList<Entry>()

        history.forEachIndexed { idx, item ->
            speechEntries.add(Entry(idx.toFloat(), item.skorSpeech.toFloat()))
            motorikEntries.add(Entry(idx.toFloat(), item.skorMotorik.toFloat()))
        }

        val setSpeech = LineDataSet(speechEntries, "Tren Speech").apply {
            color = Color.parseColor("#0C2E28")
            lineWidth = 2.5f
            circleRadius = 4.5f
            setCircleColor(Color.parseColor("#0C2E28"))
            setDrawCircleHole(false)
            setDrawValues(false)
        }

        val setMotorik = LineDataSet(motorikEntries, "Tren Motorik").apply {
            color = Color.parseColor("#4E8752")
            lineWidth = 2.2f
            enableDashedLine(12f, 6f, 0f)
            circleRadius = 4.5f
            setCircleColor(Color.parseColor("#4E8752"))
            setDrawCircleHole(true)
            circleHoleColor = Color.WHITE
            circleHoleRadius = 2f
            setDrawValues(false)
        }

        chart.xAxis.axisMinimum = -0.3f
        chart.xAxis.axisMaximum = (history.size - 1).coerceAtLeast(0).toFloat() + 0.3f
        chart.xAxis.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                val idx = kotlin.math.round(value).toInt()
                return if (kotlin.math.abs(value - idx) < 0.05f && idx in dateLabels.indices) {
                    dateLabels[idx]
                } else {
                    ""
                }
            }
        }

        chart.data = LineData(setSpeech, setMotorik)
        chart.invalidate()
    }

    private fun showBukuKiaBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = BottomSheetBukuKiaMilestoneBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        val usiaBulan = anak?.let { hitungUsiaBulan(it.tanggalLahir) } ?: 12
        val currentMilestone = MilestoneData.getMilestoneForAge(usiaBulan)

        sheetBinding.tvKiaActiveAgeBadge.text = "Usia Balita: $usiaBulan bln • Acuan ${currentMilestone.label}"
        sheetBinding.tvKiaCurrentMilestoneTitle.text = "Acuan Saat Ini: ${currentMilestone.label}"
        sheetBinding.tvKiaCurrentSpeech.text = currentMilestone.speech
        sheetBinding.tvKiaCurrentMotorik.text = currentMilestone.motorik

        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val gapBottom = (10 * density).toInt()

        sheetBinding.layoutKiaAllMilestones.removeAllViews()
        for (item in MilestoneData.MILESTONES) {
            val isCurrent = item.id == currentMilestone.id
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                setBackgroundResource(if (isCurrent) R.drawable.bg_chip_normal else R.drawable.bg_metric_box_white)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, gapBottom) }
            }

            val tvLabel = TextView(this).apply {
                text = if (isCurrent) "${item.label} [Usia Saat Ini]" else item.label
                setTextColor(getColor(R.color.spruce))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tvSpeech = TextView(this).apply {
                text = "Speech: ${item.speech}"
                setTextColor(getColor(R.color.on_surface))
                textSize = 14f
                setLineSpacing(4f * density, 1f)
                setPadding(0, (4 * density).toInt(), 0, 0)
            }
            val tvMotorik = TextView(this).apply {
                text = "Motorik: ${item.motorik}"
                setTextColor(getColor(R.color.on_surface))
                textSize = 14f
                setLineSpacing(4f * density, 1f)
                setPadding(0, (4 * density).toInt(), 0, 0)
            }

            card.addView(tvLabel)
            card.addView(tvSpeech)
            card.addView(tvMotorik)
            sheetBinding.layoutKiaAllMilestones.addView(card)
        }

        sheetBinding.tvKiaRedFlagsSpeech.text = MilestoneData.RED_FLAGS_SPEECH.joinToString("\n") { "• $it" }
        sheetBinding.tvKiaRedFlagsMotorik.text = MilestoneData.RED_FLAGS_MOTORIK.joinToString("\n") { "• $it" }
        sheetBinding.btnTutupPanduanKia.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showUpdatePerkembanganDialog() {
        val child = anak ?: return
        val scrollContainer = android.widget.ScrollView(this)
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        scrollContainer.addView(layout)

        val topHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        val tvDialogAgeHint = TextView(this).apply {
            text = "Usia Balita: ${hitungUsiaBulan(child.tanggalLahir)} bln"
            setTextColor(getColor(R.color.on_surface_variant))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnDialogPanduanKia = MaterialButton(this).apply {
            text = "Buku Panduan KIA"
            textSize = 12f
            minHeight = (48 * density).toInt()
            setIconResource(R.drawable.ic_info_outline)
            iconSize = (16 * density).toInt()
            iconTint = android.content.res.ColorStateList.valueOf(getColor(R.color.spruce))
            setTextColor(getColor(R.color.spruce))
            setBackgroundColor(getColor(R.color.white))
            strokeColor = android.content.res.ColorStateList.valueOf(getColor(R.color.card_border))
            strokeWidth = (1 * density).toInt()
            cornerRadius = (6 * density).toInt()
            setOnClickListener { showBukuKiaBottomSheet() }
        }
        topHeaderRow.addView(tvDialogAgeHint)
        topHeaderRow.addView(btnDialogPanduanKia)
        layout.addView(topHeaderRow)

        val etTanggalEvaluasi = EditText(this).apply {
            hint = "Tanggal Evaluasi (YYYY-MM-DD)"
            setText(LocalDate.now().toString())
        }

        val speechOptions = arrayOf("Aktif / Advanced", "Sesuai Usia", "Perlu Stimulasi", "Terlambat / Suspek Speech Delay")
        val spinnerSpeech = Spinner(this).apply {
            adapter = ArrayAdapter(this@DetailRekamJejakBalitaActivity, android.R.layout.simple_spinner_dropdown_item, speechOptions)
            val idx = speechOptions.indexOfFirst { it.equals(child.statusSpeech, ignoreCase = true) }
            setSelection(if (idx >= 0) idx else speechOptions.indexOf("Sesuai Usia"))
        }

        val etCatatanSpeech = EditText(this).apply {
            hint = "Catatan Speech (misal: 3-5 kata bermakna)"
            setText(child.catatanSpeech ?: "")
        }

        val motorikOptions = arrayOf("Normal / Aktif", "Sesuai Usia", "Perlu Stimulasi", "Gangguan Motorik")
        val spinnerMotorik = Spinner(this).apply {
            adapter = ArrayAdapter(this@DetailRekamJejakBalitaActivity, android.R.layout.simple_spinner_dropdown_item, motorikOptions)
            val idx = motorikOptions.indexOfFirst { it.equals(child.statusMotorik, ignoreCase = true) }
            setSelection(if (idx >= 0) idx else 0)
        }

        val etCatatanMotorik = EditText(this).apply {
            hint = "Catatan Motorik (misal: berjalan mandiri, balok)"
            setText(child.catatanMotorik ?: "")
        }

        val etMenuSpesifik = EditText(this).apply {
            hint = "Rekomendasi Menu MPASI Spesifik Bayi"
            setText(child.rekomendasiMenuSpesifik ?: binding.tvMenuSpesifik.text.toString())
        }

        layout.addView(TextView(this).apply { text = "Tanggal Evaluasi (YYYY-MM-DD):"; setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(etTanggalEvaluasi)
        layout.addView(TextView(this).apply { text = "\nStatus Perkembangan Speech:"; setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(spinnerSpeech)
        layout.addView(etCatatanSpeech)
        layout.addView(TextView(this).apply { text = "\nStatus Perkembangan Motorik:"; setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(spinnerMotorik)
        layout.addView(etCatatanMotorik)
        layout.addView(TextView(this).apply { text = "\nPreskripsi Menu MPASI Spesifik:"; setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(etMenuSpesifik)

        MaterialAlertDialogBuilder(this)
            .setTitle("Evaluasi Speech, Motorik & Menu")
            .setView(scrollContainer)
            .setPositiveButton("Simpan") { _, _ ->
                val tglEvaluasi = etTanggalEvaluasi.text.toString().trim().ifEmpty { LocalDate.now().toString() }
                val newSpeech = spinnerSpeech.selectedItem.toString()
                val newCatSpeech = etCatatanSpeech.text.toString().trim()
                val newMotorik = spinnerMotorik.selectedItem.toString()
                val newCatMotorik = etCatatanMotorik.text.toString().trim()
                val newMenuSpesifik = etMenuSpesifik.text.toString().trim().ifEmpty { child.rekomendasiMenuSpesifik }
                val posyanduId = sessionManager.posyanduId.coerceAtLeast(1)
                val skorSpeech = DevelopmentalScoreMapper.statusToScore(newSpeech)
                val skorMotorik = DevelopmentalScoreMapper.statusToScore(newMotorik)

                lifecycleScope.launch(Dispatchers.IO) {
                    database.anakDao().updatePerkembangan(
                        child.id,
                        posyanduId,
                        newSpeech,
                        newCatSpeech,
                        newMotorik,
                        newCatMotorik,
                        newMenuSpesifik
                    )

                    val existingEval = database.evaluasiKlinisDao().getByBalitaAndTanggal(child.id, tglEvaluasi)
                    val evalLocalId = database.evaluasiKlinisDao().insert(
                        EvaluasiKlinisEntity(
                            id = existingEval?.id ?: 0,
                            balitaId = child.id,
                            tanggal = tglEvaluasi,
                            statusSpeech = newSpeech,
                            skorSpeech = skorSpeech,
                            catatanSpeech = newCatSpeech,
                            statusMotorik = newMotorik,
                            skorMotorik = skorMotorik,
                            catatanMotorik = newCatMotorik,
                            petugasPelaksana = sessionManager.kaderNama,
                            isSynced = false,
                            serverId = existingEval?.serverId
                        )
                    ).toInt()
                    val resolvedEvalId = existingEval?.id ?: evalLocalId

                    val nowIso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                    val syncAnakJson = JSONObject().apply {
                        put("anak_id", child.id)
                        if (child.serverId != null) put("server_id", child.serverId)
                        put("status_speech", newSpeech)
                        put("catatan_speech", newCatSpeech)
                        put("status_motorik", newMotorik)
                        put("catatan_motorik", newCatMotorik)
                        put("rekomendasi_menu_spesifik", newMenuSpesifik ?: "")
                    }.toString()
                    database.antreanSyncDao().insert(
                        AntreanSyncEntity(
                            namaTabel = "anak",
                            idReferensi = child.id,
                            aksi = "UPDATE",
                            dataJson = syncAnakJson,
                            statusSync = "Pending",
                            createdAt = nowIso
                        )
                    )

                    val syncEvalJson = JSONObject().apply {
                        put("balita_id", child.serverId ?: child.id)
                        put("anak_id", child.serverId ?: child.id)
                        put("tanggal_evaluasi", tglEvaluasi)
                        put("status_speech", newSpeech)
                        put("skor_speech", skorSpeech)
                        put("catatan_speech", newCatSpeech)
                        put("status_motorik", newMotorik)
                        put("skor_motorik", skorMotorik)
                        put("catatan_motorik", newCatMotorik)
                        put("petugas_pelaksana", sessionManager.kaderNama)
                    }.toString()
                    database.antreanSyncDao().insert(
                        AntreanSyncEntity(
                            namaTabel = "evaluasi_klinis",
                            idReferensi = resolvedEvalId,
                            aksi = "INSERT",
                            dataJson = syncEvalJson,
                            statusSync = "Pending",
                            createdAt = nowIso
                        )
                    )

                    val updatedLocal = database.evaluasiKlinisDao().getHistoryByBalitaSync(child.id)
                    withContext(Dispatchers.Main) {
                        renderSpeechMotorikChart(updatedLocal)
                    }

                    try {
                        val apiRes = RetrofitClient.apiService.updatePerkembanganBalita(
                            token = sessionManager.bearerToken,
                            id = child.serverId ?: child.id,
                            body = mapOf(
                                "status_speech" to newSpeech,
                                "catatan_speech" to newCatSpeech,
                                "status_motorik" to newMotorik,
                                "catatan_motorik" to newCatMotorik,
                                "rekomendasi_menu_spesifik" to newMenuSpesifik,
                                "tanggal_evaluasi" to tglEvaluasi
                            )
                        )
                        if (apiRes.isSuccessful) {
                            val dataMap = apiRes.body()?.get("data") as? Map<*, *>
                            val remoteId = (dataMap?.get("id") as? Number)?.toInt()
                            if (remoteId != null) {
                                database.evaluasiKlinisDao().markAsSynced(resolvedEvalId, remoteId)
                            }
                        }
                    } catch (_: Exception) {
                        try {
                            SyncWorker.enqueueOneTimeSync(this@DetailRekamJejakBalitaActivity)
                        } catch (_: Exception) {}
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@DetailRekamJejakBalitaActivity, "Perkembangan & grafik berhasil diperbarui", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showCatatTindakanDialog() {
        val child = anak ?: return
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val tindakanOptions = arrayOf(
            "Pemberian PMT Pemulihan",
            "Vitamin A (Kapsul Biru/Merah)",
            "Obat Cacing",
            "Imunisasi Dasar",
            "Konseling ASI/MPASI",
            "Rujukan Poli Gizi/Anak Puskesmas"
        )
        val spinnerTindakan = Spinner(this).apply {
            adapter = ArrayAdapter(this@DetailRekamJejakBalitaActivity, android.R.layout.simple_spinner_dropdown_item, tindakanOptions)
        }

        val etTanggal = EditText(this).apply {
            hint = "Tanggal Tindakan (YYYY-MM-DD)"
            setText(LocalDate.now().toString())
        }

        val etPetugas = EditText(this).apply {
            hint = "Petugas / Kader Pelaksana"
            setText(sessionManager.kaderNama)
        }

        val etCatatan = EditText(this).apply {
            hint = "Catatan Tindak Lanjut"
        }

        layout.addView(TextView(this).apply { text = "Jenis Tindakan:"; setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(spinnerTindakan)
        layout.addView(etTanggal)
        layout.addView(etPetugas)
        layout.addView(etCatatan)

        MaterialAlertDialogBuilder(this)
            .setTitle("+ Catat Tindakan Balita")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val jenis = spinnerTindakan.selectedItem.toString()
                val tgl = etTanggal.text.toString().trim()
                val petugas = etPetugas.text.toString().trim()
                val catatan = etCatatan.text.toString().trim()

                lifecycleScope.launch(Dispatchers.IO) {
                    val localId = database.tindakanBayiDao().insert(
                        TindakanBayiEntity(
                            id = 0,
                            anakId = child.id,
                            jenisTindakan = jenis,
                            tanggalTindakan = tgl,
                            petugasPelaksana = petugas,
                            catatanTindakLanjut = catatan,
                            isSynced = false
                        )
                    ).toInt()

                    val syncJson = JSONObject().apply {
                        put("anak_id", child.id)
                        put("jenis_tindakan", jenis)
                        put("tanggal_tindakan", tgl)
                        put("petugas_pelaksana", petugas)
                        put("catatan_tindak_lanjut", catatan)
                    }.toString()

                    val nowIso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                    database.antreanSyncDao().insert(
                        AntreanSyncEntity(
                            namaTabel = "rekam_tindakan_bayi",
                            idReferensi = localId,
                            aksi = "INSERT",
                            dataJson = syncJson,
                            statusSync = "Pending",
                            createdAt = nowIso
                        )
                    )

                    try {
                        RetrofitClient.apiService.tambahTindakanBalita(
                            token = sessionManager.bearerToken,
                            id = child.serverId ?: child.id,
                            body = mapOf(
                                "jenis_tindakan" to jenis,
                                "tanggal_tindakan" to tgl,
                                "petugas_pelaksana" to petugas,
                                "catatan_tindak_lanjut" to catatan
                            )
                        )
                    } catch (_: Exception) {
                        try {
                            SyncWorker.enqueueOneTimeSync(this@DetailRekamJejakBalitaActivity)
                        } catch (_: Exception) {}
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@DetailRekamJejakBalitaActivity, "Tindakan klinis berhasil dicatat", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun runAiConsultation() {
        val child = anak ?: return
        binding.progressAi.visibility = View.VISIBLE
        binding.layoutAiResult.visibility = View.GONE
        binding.btnAnalisisAi.isEnabled = false

        lifecycleScope.launch(Dispatchers.IO) {
            val measurements = database.pengukuranDao().getPengukuranAscByAnakId(child.id)
            val latest = measurements.lastOrNull()
            val usia = hitungUsiaBulan(child.tanggalLahir)
            val tindakanList = database.tindakanBayiDao().getTindakanByAnakSync(child.id)
            val tindakanSummary = tindakanList.joinToString(", ") { "${it.tanggalTindakan}: ${it.jenisTindakan}" }

            val payload = mapOf(
                "nama_anak" to child.namaLengkap,
                "usia_bulan" to usia,
                "jenis_kelamin" to child.jenisKelamin,
                "berat_badan" to (latest?.beratBadan ?: 0f),
                "tinggi_badan" to (latest?.tinggiBadan ?: 0f),
                "zscore_bbu" to (latestHasil?.zscoreBbu ?: 0f),
                "zscore_tbu" to (latestHasil?.zscoreTbu ?: 0f),
                "zscore_bbtb" to (latestHasil?.zscoreBbtb ?: 0f),
                "status_stunting" to (latestHasil?.statusStunting ?: "Normal"),
                "indikasi_faltering" to if (latestHasil?.indikasiFaltering == true) 1 else 0,
                "status_speech" to (child.statusSpeech ?: "Sesuai Usia"),
                "catatan_speech" to (child.catatanSpeech ?: "Responsif"),
                "status_motorik" to (child.statusMotorik ?: "Normal / Aktif"),
                "catatan_motorik" to (child.catatanMotorik ?: "Aktif"),
                "riwayat_tindakan" to tindakanSummary
            )

            try {
                val response = RetrofitClient.apiService.konsultasiStuntingAI(
                    token = sessionManager.bearerToken ?: "",
                    body = payload
                )

                withContext(Dispatchers.Main) {
                    binding.progressAi.visibility = View.GONE
                    binding.btnAnalisisAi.isEnabled = true

                    if (response.isSuccessful && response.body() != null) {
                        val body = response.body()!!
                        val dataMap = body["data"] as? Map<*, *>
                        if (dataMap != null) {
                            val gizi = (dataMap["evaluasi_pertumbuhan"] as? String)
                                ?: (dataMap["ringkasan_klinis"] as? String) ?: "-"
                            val speech = (dataMap["evaluasi_speech_motorik"] as? String) ?: "-"
                            val dokter = (dataMap["rekomendasi_tindakan_dokter"] as? String) ?: "-"
                            val menu = (dataMap["resep_takaran_menu"] as? String) ?: "-"

                            binding.tvAiGizi.text = gizi
                            binding.tvAiSpeechMotorik.text = speech
                            binding.tvAiRekomendasiDokter.text = dokter
                            binding.tvAiResepMenu.text = menu
                            binding.layoutAiResult.visibility = View.VISIBLE
                        } else {
                            Toast.makeText(this@DetailRekamJejakBalitaActivity, "Respon AI kosong", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(this@DetailRekamJejakBalitaActivity, "Gagal terhubung ke AI service", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressAi.visibility = View.GONE
                    binding.btnAnalisisAi.isEnabled = true
                    Toast.makeText(this@DetailRekamJejakBalitaActivity, "Gagal koneksi AI: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun generatePersonalizedMenu(usia: Int, statusStunting: String?, zscoreBbtb: Float?, isFaltering: Boolean): String {
        return when {
            usia in 6..8 -> {
                if (statusStunting in listOf("Stunted", "Severely Stunted") || isFaltering) {
                    "Puree Hati Ayam & Telur Puyuh Gurih - 2-3x sehari (2-3 sdm) + ASI ad libitum. Tekstur kental halus berlemak santan."
                } else {
                    "Bubur Saring Beras Merah & Ikan Teri Nasi - 2x sehari (2 sdm) + ASI. Kaya zat besi & kalsium lokal."
                }
            }
            usia in 9..11 -> {
                if (statusStunting in listOf("Stunted", "Severely Stunted") || isFaltering) {
                    "Bubur Kasar Ikan Kembung Daun Kelor & Minyak Kelapa - 3x sehari (1/2 mangkuk) + 1x selingan puding telur santan."
                } else {
                    "Bubur Lembut Ayam Kampung Wortel Tempe - 3x sehari (1/2 mangkuk) + ASI. Gizi seimbang lokal."
                }
            }
            else -> {
                if (statusStunting in listOf("Stunted", "Severely Stunted") || (zscoreBbtb != null && zscoreBbtb < -2) || isFaltering) {
                    "Nasi Tim Ikan Kembung & Hati Ayam Daun Kelor - 3x sehari (3/4 mangkuk) + 2x selingan padat energi (kudapan pisang kukus telur)."
                } else {
                    "Menu Makanan Keluarga Bergizi Seimbang: Nasi, Telur Dadar Daun Bawang, Sayur Bening Bayam Jagung, Tahu Goreng - 3x sehari."
                }
            }
        }
    }

    private fun hitungUsiaBulan(tglLahirStr: String, tglUkurStr: String? = null): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val birthDate = sdf.parse(tglLahirStr) ?: return 0
            val birthCal = Calendar.getInstance().apply { time = birthDate }

            val refCal = Calendar.getInstance()
            if (!tglUkurStr.isNullOrEmpty()) {
                val measureDate = sdf.parse(tglUkurStr)
                if (measureDate != null) refCal.time = measureDate
            }

            val years = refCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
            val months = refCal.get(Calendar.MONTH) - birthCal.get(Calendar.MONTH)
            (years * 12 + months).coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }
}
