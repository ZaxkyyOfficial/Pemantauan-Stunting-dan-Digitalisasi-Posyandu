package com.tumbuhsehat.posyandu.ui.penimbangan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ItemAntreanBalita(
    val nomorAntrean: Int,
    val anak: AnakEntity,
    val usiaBulan: Int,
    val sudahDitimbang: Boolean,
    val latestPengukuran: PengukuranEntity?,
    val isFaltering: Boolean
)

enum class FilterStatus {
    SEMUA,
    PERLU_DIUKUR,
    SELESAI,
    FALTERING
}

class SesiPenimbanganViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val anakDao = db.anakDao()
    private val pengukuranDao = db.pengukuranDao()
    private val hasilAnalisisDao = db.hasilAnalisisDao()
    private val sessionManager = SessionManager(application)

    private val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val today = sdfDate.format(Date())

    val currentPosyanduId: Int
        get() = sessionManager.posyanduId.coerceAtLeast(1)

    private val rawAnakList = anakDao.getAllAnakSorted(currentPosyanduId)
    private val rawPengukuranHariIni = pengukuranDao.getPengukuranHariIni(today, currentPosyanduId)
    private val rawFalteringAnakIds = hasilAnalisisDao.getFalteringAnakIds(currentPosyanduId)

    private val searchQuery = MutableLiveData<String>("")
    private val currentFilter = MutableLiveData<FilterStatus>(FilterStatus.SEMUA)

    private val _combinedAntrean = MediatorLiveData<List<ItemAntreanBalita>>()
    val antreanList: LiveData<List<ItemAntreanBalita>> = _combinedAntrean

    val totalAntrean = MediatorLiveData<Int>()
    val totalSelesai = MediatorLiveData<Int>()
    val totalMenunggu = MediatorLiveData<Int>()

    init {
        val updateLogic = {
            val children = rawAnakList.value ?: emptyList()
            val todayMeasures = rawPengukuranHariIni.value ?: emptyList()
            val falteringAnakSet = rawFalteringAnakIds.value?.toSet() ?: emptySet()
            val query = searchQuery.value?.trim()?.lowercase(Locale.ROOT) ?: ""
            val filter = currentFilter.value ?: FilterStatus.SEMUA

            val measuresMap = todayMeasures.associateBy { it.anakId }

            val list = children.mapIndexed { index, anak ->
                val age = hitungUsiaBulan(anak.tanggalLahir)
                val measure = measuresMap[anak.id]
                val hasFaltering = falteringAnakSet.contains(anak.id)

                ItemAntreanBalita(
                    nomorAntrean = index + 1,
                    anak = anak,
                    usiaBulan = age,
                    sudahDitimbang = measure != null,
                    latestPengukuran = measure,
                    isFaltering = hasFaltering
                )
            }

            totalAntrean.value = list.size
            val selesai = list.count { it.sudahDitimbang }
            totalSelesai.value = selesai
            totalMenunggu.value = list.size - selesai

            var filtered = list
            filtered = when (filter) {
                FilterStatus.SEMUA -> filtered
                FilterStatus.PERLU_DIUKUR -> filtered.filter { !it.sudahDitimbang }
                FilterStatus.SELESAI -> filtered.filter { it.sudahDitimbang }
                FilterStatus.FALTERING -> filtered.filter { it.isFaltering }
            }
            if (query.isNotEmpty()) {
                filtered = filtered.filter {
                    it.anak.namaLengkap.lowercase(Locale.ROOT).contains(query) ||
                    (it.anak.nik?.lowercase(Locale.ROOT)?.contains(query) == true) ||
                    (it.anak.namaIbu?.lowercase(Locale.ROOT)?.contains(query) == true)
                }
            }

            _combinedAntrean.value = filtered
        }

        _combinedAntrean.addSource(rawAnakList) { updateLogic() }
        _combinedAntrean.addSource(rawPengukuranHariIni) { updateLogic() }
        _combinedAntrean.addSource(rawFalteringAnakIds) { updateLogic() }
        _combinedAntrean.addSource(searchQuery) { updateLogic() }
        _combinedAntrean.addSource(currentFilter) { updateLogic() }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFilter(filter: FilterStatus) {
        currentFilter.value = filter
    }

    private fun hitungUsiaBulan(tglLahirStr: String): Int {
        return try {
            val d = sdfDate.parse(tglLahirStr) ?: return 0
            val bCal = Calendar.getInstance().apply { time = d }
            val nowCal = Calendar.getInstance()
            val y = nowCal.get(Calendar.YEAR) - bCal.get(Calendar.YEAR)
            val m = nowCal.get(Calendar.MONTH) - bCal.get(Calendar.MONTH)
            (y * 12 + m).coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }
}
