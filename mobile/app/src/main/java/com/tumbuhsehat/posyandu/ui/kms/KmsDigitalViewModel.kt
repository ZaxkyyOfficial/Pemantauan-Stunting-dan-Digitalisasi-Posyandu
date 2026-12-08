package com.tumbuhsehat.posyandu.ui.kms

import android.app.Application
import android.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ResepMpasi(
    val id: Int,
    val nama: String,
    val rentangUsia: String,
    val deskripsi: String,
    val kalori: Int,
    val protein: Float,
    val zatBesi: Float,
    val estimasiBiaya: String,
    val bahanUtama: String,
    val caraOlah: String,
    val seng: Float = 1.2f
) : java.io.Serializable

class KmsDigitalViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val anakDao = db.anakDao()
    private val pengukuranDao = db.pengukuranDao()
    private val hasilAnalisisDao = db.hasilAnalisisDao()
    private val standarWhoDao = db.standarWhoDao()
    private val sessionManager = SessionManager(application)

    private val _anak = MutableLiveData<AnakEntity?>()
    val anak: LiveData<AnakEntity?> = _anak

    private val _usiaBulan = MutableLiveData<Int>()
    val usiaBulan: LiveData<Int> = _usiaBulan

    private val _lineDataBbu = MutableLiveData<LineData>()
    val lineDataBbu: LiveData<LineData> = _lineDataBbu

    private val _lineDataTbu = MutableLiveData<LineData>()
    val lineDataTbu: LiveData<LineData> = _lineDataTbu

    private val _latestMeasurement = MutableLiveData<PengukuranEntity?>()
    val latestMeasurement: LiveData<PengukuranEntity?> = _latestMeasurement

    private val _latestStatus = MutableLiveData<String>()
    val latestStatus: LiveData<String> = _latestStatus

    private val _resepList = MutableLiveData<List<ResepMpasi>>()
    val resepList: LiveData<List<ResepMpasi>> = _resepList

    private var activePengukuranSource: LiveData<List<PengukuranEntity>>? = null
    val measurementsMediator = MediatorLiveData<List<PengukuranEntity>>()
    val measurements: LiveData<List<PengukuranEntity>> = measurementsMediator

    init {
        loadResepPanganLokal()
    }

    fun loadData(anakId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val posyanduId = sessionManager.posyanduId.coerceAtLeast(1)
            val child = (if (anakId > 0) anakDao.getAnakByIdAndPosyandu(anakId, posyanduId) else null)
                ?: anakDao.getFirstAnak(posyanduId)
            _anak.postValue(child)

            if (child != null) {
                val ageMonths = hitungUsiaBulan(child.tanggalLahir)
                _usiaBulan.postValue(ageMonths)

                val initialMeasurements = pengukuranDao.getPengukuranAscByAnakId(child.id)
                val latest = initialMeasurements.lastOrNull()
                _latestMeasurement.postValue(latest)
                val hasil = latest?.let { hasilAnalisisDao.getByPengukuranId(it.id) } ?: hasilAnalisisDao.getLatestByAnakId(child.id)
                _latestStatus.postValue(
                    when {
                        hasil == null && latest == null -> "Belum Ada Ukur"
                        hasil?.statusStunting in listOf("Stunted", "Severely Stunted") -> hasil?.statusStunting ?: "Stunted"
                        hasil?.indikasiFaltering == true -> "Faltering Alert"
                        !hasil?.statusGizi.isNullOrBlank() -> hasil?.statusGizi ?: "Gizi Baik"
                        else -> "Normal (Terdata)"
                    }
                )
                buildChartBbu(initialMeasurements, child.jenisKelamin, child.tanggalLahir)
                buildChartTbu(initialMeasurements, child.jenisKelamin, child.tanggalLahir)

                viewModelScope.launch(Dispatchers.Main) {
                    activePengukuranSource?.let { measurementsMediator.removeSource(it) }
                    val liveSource = pengukuranDao.getPengukuranAscByAnakIdLive(child.id)
                    activePengukuranSource = liveSource
                    measurementsMediator.addSource(liveSource) { measurements ->
                        val last = measurements.lastOrNull()
                        _latestMeasurement.postValue(last)
                        viewModelScope.launch(Dispatchers.IO) {
                            val h = last?.let { hasilAnalisisDao.getByPengukuranId(it.id) } ?: hasilAnalisisDao.getLatestByAnakId(child.id)
                            _latestStatus.postValue(
                                when {
                                    h == null && last == null -> "Belum Ada Ukur"
                                    h?.statusStunting in listOf("Stunted", "Severely Stunted") -> h?.statusStunting ?: "Stunted"
                                    h?.indikasiFaltering == true -> "Faltering Alert"
                                    !h?.statusGizi.isNullOrBlank() -> h?.statusGizi ?: "Gizi Baik"
                                    else -> "Normal (Terdata)"
                                }
                            )
                            buildChartBbu(measurements, child.jenisKelamin, child.tanggalLahir)
                            buildChartTbu(measurements, child.jenisKelamin, child.tanggalLahir)
                        }
                    }
                }
            } else {
                _latestStatus.postValue("Belum Ada Ukur")
                buildChartBbu(emptyList(), "L", "2024-01-01")
                buildChartTbu(emptyList(), "L", "2024-01-01")
            }
        }
    }

    private fun hitungUsiaBulan(tanggalLahirStr: String): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val birthDate = sdf.parse(tanggalLahirStr) ?: return 0
            val birthCal = Calendar.getInstance().apply { time = birthDate }
            val nowCal = Calendar.getInstance()
            val years = nowCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
            val months = nowCal.get(Calendar.MONTH) - birthCal.get(Calendar.MONTH)
            (years * 12 + months).coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }

    private suspend fun buildChartBbu(measurements: List<PengukuranEntity>, gender: String, tglLahir: String) {
        val curves = try {
            standarWhoDao.getCurves("BBU", gender)
        } catch (_: Exception) {
            emptyList()
        }

        val medianEntries = ArrayList<Entry>()
        val minus2Entries = ArrayList<Entry>()
        val minus3Entries = ArrayList<Entry>()
        val plus2Entries = ArrayList<Entry>()

        if (curves.isNotEmpty()) {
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
                    (mVal * Math.pow(1.0 + 2.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }
                val m2 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-2.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 - 2.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }
                val m3 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-3.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 - 3.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }

                medianEntries.add(Entry(m, med))
                plus2Entries.add(Entry(m, p2))
                minus2Entries.add(Entry(m, m2.coerceAtLeast(1.5f)))
                minus3Entries.add(Entry(m, m3.coerceAtLeast(1.0f)))
            }
        } else {
            val months = 0..24
            val isMale = gender.equals("L", ignoreCase = true)
            for (m in months) {
                val mVal = if (isMale) {
                    3.3f + (m * 0.48f) - (m * m * 0.005f)
                } else {
                    3.2f + (m * 0.44f) - (m * m * 0.0048f)
                }
                val sVal = mVal * 0.12f
                medianEntries.add(Entry(m.toFloat(), mVal))
                plus2Entries.add(Entry(m.toFloat(), mVal + 2 * sVal))
                minus2Entries.add(Entry(m.toFloat(), (mVal - 2 * sVal).coerceAtLeast(1.5f)))
                minus3Entries.add(Entry(m.toFloat(), (mVal - 3 * sVal).coerceAtLeast(1.0f)))
            }
        }

        val childEntries = ArrayList<Entry>()
        measurements.forEach { p ->
            val ageAtMeasure = hitungSelisihBulan(tglLahir, p.tanggalUkur)
            if (ageAtMeasure in 0..24) {
                childEntries.add(Entry(ageAtMeasure.toFloat(), p.beratBadan))
            }
        }

        val dataSets = ArrayList<ILineDataSet>()

        val dsPlus2 = LineDataSet(plus2Entries, "+2 SD").apply {
            color = Color.parseColor("#94A3B8")
            lineWidth = 1.0f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
            enableDashedLine(6f, 4f, 0f)
        }
        dataSets.add(dsPlus2)

        val dsMedian = LineDataSet(medianEntries, "Median (0 SD)").apply {
            color = Color.parseColor("#4E8752")
            lineWidth = 2.0f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
        }
        dataSets.add(dsMedian)

        val dsMinus2 = LineDataSet(minus2Entries, "-2 SD").apply {
            color = Color.parseColor("#D97706")
            lineWidth = 1.4f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
            enableDashedLine(8f, 4f, 0f)
        }
        dataSets.add(dsMinus2)

        val dsMinus3 = LineDataSet(minus3Entries, "-3 SD").apply {
            color = Color.parseColor("#C85A32")
            lineWidth = 1.6f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
        }
        dataSets.add(dsMinus3)

        if (childEntries.isNotEmpty()) {
            val dsChild = LineDataSet(childEntries, "Plot Riil Balita").apply {
                color = Color.parseColor("#0C2E28")
                circleColors = listOf(Color.parseColor("#0C2E28"))
                circleRadius = 5.0f
                setCircleHoleColor(Color.WHITE)
                circleHoleRadius = 2.5f
                lineWidth = 2.8f
                mode = LineDataSet.Mode.LINEAR
                setDrawValues(true)
                valueTextSize = 9.5f
                valueTextColor = Color.parseColor("#0C2E28")
                valueFormatter = object : com.github.mikephil.charting.formatter.ValueFormatter() {
                    override fun getPointLabel(entry: Entry?): String {
                        return entry?.let { String.format(Locale.US, "%.2f", it.y) } ?: ""
                    }
                }
            }
            dataSets.add(dsChild)
        }

        _lineDataBbu.postValue(LineData(dataSets))
    }

    private suspend fun buildChartTbu(measurements: List<PengukuranEntity>, gender: String, tglLahir: String) {
        val curves = try {
            standarWhoDao.getCurves("TBU", gender)
        } catch (_: Exception) {
            emptyList()
        }

        val medianEntries = ArrayList<Entry>()
        val minus2Entries = ArrayList<Entry>()
        val minus3Entries = ArrayList<Entry>()
        val plus2Entries = ArrayList<Entry>()

        if (curves.isNotEmpty()) {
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
                    (mVal * Math.pow(1.0 + 2.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }
                val m2 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-2.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 - 2.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }
                val m3 = if (kotlin.math.abs(lVal) < 1e-6) {
                    (mVal * kotlin.math.exp(-3.0 * sVal)).toFloat()
                } else {
                    (mVal * Math.pow(1.0 - 3.0 * lVal * sVal, 1.0 / lVal)).toFloat()
                }

                medianEntries.add(Entry(m, med))
                plus2Entries.add(Entry(m, p2))
                minus2Entries.add(Entry(m, m2.coerceAtLeast(35.0f)))
                minus3Entries.add(Entry(m, m3.coerceAtLeast(30.0f)))
            }
        } else {
            val months = 0..24
            val isMale = gender.equals("L", ignoreCase = true)
            for (m in months) {
                val mVal = if (isMale) {
                    49.9f + (m * 1.85f) - (m * m * 0.022f)
                } else {
                    49.1f + (m * 1.80f) - (m * m * 0.021f)
                }
                val sVal = mVal * 0.045f
                medianEntries.add(Entry(m.toFloat(), mVal))
                plus2Entries.add(Entry(m.toFloat(), mVal + 2 * sVal))
                minus2Entries.add(Entry(m.toFloat(), mVal - 2 * sVal))
                minus3Entries.add(Entry(m.toFloat(), mVal - 3 * sVal))
            }
        }

        val childEntries = ArrayList<Entry>()
        measurements.forEach { p ->
            val ageAtMeasure = hitungSelisihBulan(tglLahir, p.tanggalUkur)
            if (ageAtMeasure in 0..24) {
                childEntries.add(Entry(ageAtMeasure.toFloat(), p.tinggiBadan))
            }
        }

        val dataSets = ArrayList<ILineDataSet>()

        val dsPlus2 = LineDataSet(plus2Entries, "+2 SD").apply {
            color = Color.parseColor("#94A3B8")
            lineWidth = 1.0f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
            enableDashedLine(6f, 4f, 0f)
        }
        dataSets.add(dsPlus2)

        val dsMedian = LineDataSet(medianEntries, "Median (0 SD)").apply {
            color = Color.parseColor("#4E8752")
            lineWidth = 2.0f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
        }
        dataSets.add(dsMedian)

        val dsMinus2 = LineDataSet(minus2Entries, "-2 SD").apply {
            color = Color.parseColor("#D97706")
            lineWidth = 1.4f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
            enableDashedLine(8f, 4f, 0f)
        }
        dataSets.add(dsMinus2)

        val dsMinus3 = LineDataSet(minus3Entries, "-3 SD").apply {
            color = Color.parseColor("#C85A32")
            lineWidth = 1.6f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawCircles(false)
            setDrawValues(false)
        }
        dataSets.add(dsMinus3)

        if (childEntries.isNotEmpty()) {
            val dsChild = LineDataSet(childEntries, "Plot Riil TB Balita").apply {
                color = Color.parseColor("#0C2E28")
                circleColors = listOf(Color.parseColor("#0C2E28"))
                circleRadius = 5.0f
                setCircleHoleColor(Color.WHITE)
                circleHoleRadius = 2.5f
                lineWidth = 2.8f
                mode = LineDataSet.Mode.LINEAR
                setDrawValues(true)
                valueTextSize = 9.5f
                valueTextColor = Color.parseColor("#0C2E28")
                valueFormatter = object : com.github.mikephil.charting.formatter.ValueFormatter() {
                    override fun getPointLabel(entry: Entry?): String {
                        return entry?.let { String.format(Locale.US, "%.2f", it.y) } ?: ""
                    }
                }
            }
            dataSets.add(dsChild)
        }

        _lineDataTbu.postValue(LineData(dataSets))
    }

    private fun hitungSelisihBulan(tglLahirStr: String, tglUkurStr: String): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val dLahir = sdf.parse(tglLahirStr) ?: return 0
            val dUkur = sdf.parse(tglUkurStr) ?: return 0
            val cLahir = Calendar.getInstance().apply { time = dLahir }
            val cUkur = Calendar.getInstance().apply { time = dUkur }
            val diffYears = cUkur.get(Calendar.YEAR) - cLahir.get(Calendar.YEAR)
            val diffMonths = cUkur.get(Calendar.MONTH) - cLahir.get(Calendar.MONTH)
            (diffYears * 12 + diffMonths).coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }

    private fun loadResepPanganLokal() {
        val list = listOf(
            ResepMpasi(
                id = 1,
                nama = "Bubur Singkong Kembung Kuning",
                rentangUsia = "6-8 Bulan",
                deskripsi = "Pemberian energi karbohidrat kompleks singkong kukus berpadu dengan omega-3 dan protein hewani dari ikan kembung segar.",
                kalori = 165,
                protein = 7.80f,
                zatBesi = 1.90f,
                estimasiBiaya = "4.500",
                bahanUtama = "Singkong, Ikan Kembung, Bayam, Minyak Kelapa",
                caraOlah = "Kukus singkong dan suwir halus daging ikan kembung. Rebus bayam sebentar. Lumatkan bersama kaldu ikan hingga semi-kental."
            ),
            ResepMpasi(
                id = 2,
                nama = "Nasi Tim Hati Ayam dan Kelor",
                rentangUsia = "9-11 Bulan",
                deskripsi = "Kaya zat besi heme yang sangat mudah diserap untuk pencegahan anemia dan percepatan kenaikan berat badan balita faltering.",
                kalori = 198,
                protein = 9.20f,
                zatBesi = 3.40f,
                estimasiBiaya = "5.200",
                bahanUtama = "Beras Lokal, Hati Ayam, Daun Kelor, Tahu Sutra",
                caraOlah = "Masak beras dengan kaldu ayam. Tumis cincangan hati ayam dengan sedikit mentega dan bawang putih. Tambahkan daun kelor cincang halus."
            ),
            ResepMpasi(
                id = 3,
                nama = "Sup Jagung Manis Telur Puyuh",
                rentangUsia = "12-23 Bulan",
                deskripsi = "Variasi menu keluarga padat nutrisi yang merangsang motorik orofasial balita dengan kombinasi protein nabati dan hewani lengkap.",
                kalori = 220,
                protein = 10.50f,
                zatBesi = 2.30f,
                estimasiBiaya = "6.000",
                bahanUtama = "Jagung Pipil Manis, Telur Puyuh Rebus, Tempe Kedelai, Wortel",
                caraOlah = "Rebus kaldu ayam bersama serutan jagung dan potongan wortel dadu. Masukkan tempe kukus cincang dan telur puyuh utuh kupas."
            ),
            ResepMpasi(
                id = 4,
                nama = "Pure Pisang Ambon Kelapa Sangrai",
                rentangUsia = "Snack Sehat (6-23 Bulan)",
                deskripsi = "Kudapan padat energi tinggi kalium dan asam lemak rantai sedang untuk penambah kalori harian balita berisiko gagal tumbuh.",
                kalori = 145,
                protein = 3.20f,
                zatBesi = 1.10f,
                estimasiBiaya = "3.500",
                bahanUtama = "Pisang Ambon Matang Pohon, Santan Kelapa Murni, Sedikit Garam Beryodium",
                caraOlah = "Haluskan pisang ambon dengan garpu. Campurkan sedikit santan hangat matang, sajikan langsung saat segar."
            )
        )
        _resepList.postValue(list)
    }
}
