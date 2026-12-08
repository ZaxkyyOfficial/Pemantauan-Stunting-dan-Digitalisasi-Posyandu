package com.tumbuhsehat.posyandu.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tumbuhsehat.posyandu.TumbuhSehatApp
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val db = (application as TumbuhSehatApp).database
    private val anakDao = db.anakDao()
    private val pengukuranDao = db.pengukuranDao()
    private val hasilAnalisisDao = db.hasilAnalisisDao()
    private val antreanSyncDao = db.antreanSyncDao()
    private val sessionManager = SessionManager(application)

    val currentPosyanduId: Int
        get() = sessionManager.posyanduId.coerceAtLeast(1)

    val pendingSyncCount: LiveData<Int> = antreanSyncDao.getPendingCount()
    val totalAnak: LiveData<Int> = anakDao.getTotalAnak(currentPosyanduId)

    private val _falteringList = MutableLiveData<List<FalteringItem>>()
    val falteringList: LiveData<List<FalteringItem>> = _falteringList

    private val _recentMeasurements = MutableLiveData<List<PenimbanganItem>>()
    val recentMeasurements: LiveData<List<PenimbanganItem>> = _recentMeasurements

    private val _attendanceStats = MutableLiveData<Pair<Int, Int>>()
    val attendanceStats: LiveData<Pair<Int, Int>> = _attendanceStats

    private val syncRepository = com.tumbuhsehat.posyandu.data.repository.SyncRepository()

    private val _isSyncing = MutableLiveData(false)
    val isSyncing: LiveData<Boolean> = _isSyncing

    private val _syncMessage = MutableLiveData<String?>()
    val syncMessage: LiveData<String?> = _syncMessage

    private val todayStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
    private val liveTodayMeasurements = pengukuranDao.getPengukuranHariIni(todayStr, currentPosyanduId)
    private val liveRecentPengukuran = pengukuranDao.getRecentPengukuran(currentPosyanduId, 15)

    private val reactiveMediator = MediatorLiveData<Unit>()

    init {
        seedSampleDataIfEmpty()

        reactiveMediator.addSource(liveTodayMeasurements) {
            loadDashboardData()
        }
        reactiveMediator.addSource(liveRecentPengukuran) {
            loadDashboardData()
        }

        loadDashboardData()
    }

    fun syncNow() {
        if (_isSyncing.value == true) return
        _isSyncing.value = true

        com.tumbuhsehat.posyandu.worker.SyncWorker.enqueueOneTimeSync(getApplication())

        viewModelScope.launch {
            val pId = currentPosyanduId
            val deviceCode = String.format(Locale.US, "TAB-DRINGU-%02d", pId)
            val result = syncRepository.performTwoWaySync(
                kodePerangkat = deviceCode,
                authToken = sessionManager.token
            )
            if (result.isSuccess) {
                val summary = result.getOrThrow()
                _syncMessage.value = summary.message
                loadDashboardData()
            } else {
                val error = result.exceptionOrNull()?.message ?: "Gagal terhubung ke server"
                _syncMessage.value = "Gagal sinkronisasi: $error"
            }
            _isSyncing.value = false
        }
    }

    fun loadDashboardData() {
        viewModelScope.launch(Dispatchers.IO) {
            val pId = currentPosyanduId
            val todayMeasures = pengukuranDao.getRecentPengukuranSync(pId, 100)
                .filter { it.tanggalUkur == todayStr }
                .distinctBy { it.anakId }

            val todayCount = todayMeasures.size
            val totalChildren = anakDao.getTotalAnakSync(pId)

            withContext(Dispatchers.Main) {
                _attendanceStats.value = Pair(todayCount, totalChildren)
            }

            loadFalteringCardsInternal(pId)
            loadRecentPenimbanganInternal(pId)
        }
    }

    private suspend fun loadFalteringCardsInternal(posyanduId: Int) {
        val falterings = hasilAnalisisDao.getAllFalteringSync(posyanduId)
        val items = mutableListOf<FalteringItem>()
        val seenAnakIds = mutableSetOf<Int>()

        for (f in falterings) {
            val p = pengukuranDao.getPengukuranById(f.pengukuranId) ?: continue
            if (!seenAnakIds.add(p.anakId)) continue
            val anak = anakDao.getAnakByIdAndPosyandu(p.anakId, posyanduId) ?: continue
            val last3 = pengukuranDao.getLast3Pengukuran(anak.id)
            val delta = if (last3.size >= 2) last3[0].beratBadan - last3[1].beratBadan else 0f
            val deltaText = if (last3.size >= 2) {
                String.format(Locale.US, "%+.2f kg", delta)
            } else {
                String.format(Locale.US, "%.2f kg", p.beratBadan)
            }
            val badge = when {
                last3.size >= 3 && last3[0].beratBadan <= last3[1].beratBadan && last3[1].beratBadan <= last3[2].beratBadan -> "BB Turun (2T)"
                last3.size >= 2 && last3[0].beratBadan <= last3[1].beratBadan -> "BB Tidak Naik (T)"
                f.statusStunting in listOf("Stunted", "Severely Stunted") -> f.statusStunting ?: "Stunted"
                else -> "Faltering Alert"
            }
            val genderLabel = if (anak.jenisKelamin == "L") "Laki-laki" else "Perempuan"

            items.add(
                FalteringItem(
                    anakId = anak.id,
                    childName = anak.namaLengkap,
                    childSubtitle = "$genderLabel • Ibu ${anak.namaIbu ?: "-"}",
                    falteringBadge = badge,
                    deltaWeight = deltaText,
                    falteringDetail = "Indikasi growth faltering terdeteksi pada Posyandu ini. Berikan rekomendasi MPASI tinggi protein hewani."
                )
            )
        }

        _falteringList.postValue(items)
    }

    private suspend fun loadRecentPenimbanganInternal(posyanduId: Int) {
        val measurements = pengukuranDao.getRecentPengukuranSync(posyanduId, 20)
        val items = mutableListOf<PenimbanganItem>()

        for (p in measurements) {
            val anak = anakDao.getAnakByIdAndPosyandu(p.anakId, posyanduId) ?: continue
            val hasil = hasilAnalisisDao.getByPengukuranId(p.id)
            val initials = anak.namaLengkap.split(" ")
                .mapNotNull { it.firstOrNull()?.toString() }
                .take(2)
                .joinToString("")
                .uppercase()
            val status = when {
                hasil?.statusStunting in listOf("Stunted", "Severely Stunted") -> hasil?.statusStunting ?: "Stunted"
                !hasil?.statusGizi.isNullOrBlank() -> hasil?.statusGizi ?: "Normal"
                else -> "Normal"
            }
            val isDanger = hasil?.statusStunting in listOf("Stunted", "Severely Stunted") ||
                    hasil?.statusGizi in listOf("Gizi Kurang", "Gizi Buruk") ||
                    (hasil?.indikasiFaltering == true)

            items.add(
                PenimbanganItem(
                    pengukuranId = p.id,
                    anakId = anak.id,
                    childName = anak.namaLengkap,
                    initials = if (initials.isNotEmpty()) initials else "B",
                    measurementDetails = String.format(Locale.US, "%.2f kg • %.2f cm", p.beratBadan, p.tinggiBadan),
                    statusGizi = status,
                    isStuntedOrDanger = isDanger,
                    syncStatusText = if (p.isSynced) "Tersinkron" else "Tersimpan Lokal"
                )
            )
        }

        _recentMeasurements.postValue(items)
    }

    private fun seedSampleDataIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = anakDao.getAnakById(1)
            if (existing == null) {
                val sampleAnak = listOf(
                    AnakEntity(
                        id = 1,
                        nik = "3509012301220001",
                        namaLengkap = "Ahmad Fauzi",
                        jenisKelamin = "L",
                        tanggalLahir = "2025-07-15",
                        beratLahir = 3.20f,
                        panjangLahir = 49.50f,
                        namaIbu = "Siti Rahma",
                        namaAyah = "Fajar Sidik",
                        alamatDomisili = "RT 02 RW 01 Desa Sukamaju",
                        posyanduId = 1,
                        isSynced = true
                    ),
                    AnakEntity(
                        id = 2,
                        nik = "3509015507220002",
                        namaLengkap = "Siti Nurhaliza",
                        jenisKelamin = "P",
                        tanggalLahir = "2025-07-20",
                        beratLahir = 2.80f,
                        panjangLahir = 48.00f,
                        namaIbu = "Dewi Anggraeni",
                        namaAyah = "Agus Prasetyo",
                        alamatDomisili = "RT 03 RW 02 Desa Sukamaju",
                        posyanduId = 1,
                        isSynced = false
                    ),
                    AnakEntity(
                        id = 3,
                        nik = "3509011001220003",
                        namaLengkap = "Kenzo Al-Fatih",
                        jenisKelamin = "L",
                        tanggalLahir = "2025-01-10",
                        beratLahir = 3.50f,
                        panjangLahir = 50.00f,
                        namaIbu = "Indah Permata",
                        namaAyah = "Hendra Wijaya",
                        alamatDomisili = "RT 01 RW 01 Desa Kalisalam",
                        posyanduId = 2,
                        isSynced = true
                    ),
                    AnakEntity(
                        id = 4,
                        nik = "3509011803220004",
                        namaLengkap = "Bima Arya",
                        jenisKelamin = "L",
                        tanggalLahir = "2025-03-18",
                        beratLahir = 3.00f,
                        panjangLahir = 48.50f,
                        namaIbu = "Ratna Juwita",
                        namaAyah = "Budi Hartono",
                        alamatDomisili = "RT 04 RW 02 Desa Kalisalam",
                        posyanduId = 2,
                        isSynced = false
                    )
                )
                anakDao.insertAll(sampleAnak)

                val prevMonthStr = LocalDate.now().minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                val twoMonthsAgoStr = LocalDate.now().minusMonths(2).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))

                val samplePengukuran = listOf(
                    PengukuranEntity(id = 1, anakId = 1, tanggalUkur = twoMonthsAgoStr, beratBadan = 7.80f, tinggiBadan = 71.50f, isSynced = true),
                    PengukuranEntity(id = 2, anakId = 1, tanggalUkur = prevMonthStr, beratBadan = 8.20f, tinggiBadan = 73.00f, isSynced = true),
                    PengukuranEntity(id = 3, anakId = 1, tanggalUkur = todayStr, beratBadan = 8.50f, tinggiBadan = 74.20f, isSynced = true),
                    PengukuranEntity(id = 4, anakId = 2, tanggalUkur = twoMonthsAgoStr, beratBadan = 7.50f, tinggiBadan = 68.50f, isSynced = true),
                    PengukuranEntity(id = 5, anakId = 2, tanggalUkur = prevMonthStr, beratBadan = 7.30f, tinggiBadan = 69.20f, isSynced = false),
                    PengukuranEntity(id = 6, anakId = 2, tanggalUkur = todayStr, beratBadan = 7.20f, tinggiBadan = 69.80f, isSynced = false),
                    PengukuranEntity(id = 7, anakId = 3, tanggalUkur = twoMonthsAgoStr, beratBadan = 9.80f, tinggiBadan = 78.50f, isSynced = true),
                    PengukuranEntity(id = 8, anakId = 3, tanggalUkur = prevMonthStr, beratBadan = 10.10f, tinggiBadan = 79.80f, isSynced = true),
                    PengukuranEntity(id = 9, anakId = 3, tanggalUkur = todayStr, beratBadan = 10.40f, tinggiBadan = 81.00f, isSynced = true),
                    PengukuranEntity(id = 10, anakId = 4, tanggalUkur = twoMonthsAgoStr, beratBadan = 7.80f, tinggiBadan = 69.50f, isSynced = false),
                    PengukuranEntity(id = 11, anakId = 4, tanggalUkur = prevMonthStr, beratBadan = 8.00f, tinggiBadan = 70.80f, isSynced = false),
                    PengukuranEntity(id = 12, anakId = 4, tanggalUkur = todayStr, beratBadan = 8.10f, tinggiBadan = 72.00f, isSynced = false)
                )
                pengukuranDao.insertAll(samplePengukuran)

                val sampleHasil = listOf(
                    HasilAnalisisEntity(pengukuranId = 3, zscoreBbu = -0.55f, zscoreTbu = -0.80f, zscoreBbtb = -0.30f, statusStunting = "Normal", statusGizi = "Gizi Baik", indikasiFaltering = false),
                    HasilAnalisisEntity(pengukuranId = 6, zscoreBbu = -2.15f, zscoreTbu = -1.95f, zscoreBbtb = -2.05f, statusStunting = "Normal", statusGizi = "Gizi Kurang", indikasiFaltering = true),
                    HasilAnalisisEntity(pengukuranId = 9, zscoreBbu = 0.20f, zscoreTbu = 0.15f, zscoreBbtb = 0.25f, statusStunting = "Normal", statusGizi = "Gizi Baik", indikasiFaltering = false),
                    HasilAnalisisEntity(pengukuranId = 12, zscoreBbu = -1.85f, zscoreTbu = -2.45f, zscoreBbtb = -1.10f, statusStunting = "Stunted", statusGizi = "Gizi Kurang", indikasiFaltering = true)
                )
                for (h in sampleHasil) {
                    hasilAnalisisDao.insert(h)
                }

                val sampleAntrean = listOf(
                    AntreanSyncEntity(
                        namaTabel = "pengukuran_antropometri",
                        idReferensi = 6,
                        aksi = "INSERT",
                        dataJson = "{\"anak_id\":2,\"berat_badan\":7.20,\"tinggi_badan\":69.80}",
                        statusSync = "Pending",
                        createdAt = "2026-09-28T09:30:00"
                    ),
                    AntreanSyncEntity(
                        namaTabel = "pengukuran_antropometri",
                        idReferensi = 12,
                        aksi = "INSERT",
                        dataJson = "{\"anak_id\":4,\"berat_badan\":8.10,\"tinggi_badan\":72.00}",
                        statusSync = "Pending",
                        createdAt = "2026-09-28T10:15:00"
                    )
                )
                for (a in sampleAntrean) {
                    antreanSyncDao.insert(a)
                }

                loadDashboardData()
            }
        }
    }
}
