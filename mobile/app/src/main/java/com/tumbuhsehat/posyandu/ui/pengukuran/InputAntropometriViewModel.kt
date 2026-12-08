package com.tumbuhsehat.posyandu.ui.pengukuran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tumbuhsehat.posyandu.TumbuhSehatApp
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import com.tumbuhsehat.posyandu.domain.LocalWhoCalculator
import com.tumbuhsehat.posyandu.worker.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class InputAntropometriViewModel(application: Application) : AndroidViewModel(application) {

    private val db = (application as TumbuhSehatApp).database
    private val anakDao = db.anakDao()
    private val pengukuranDao = db.pengukuranDao()
    private val standarWhoDao = db.standarWhoDao()
    private val hasilAnalisisDao = db.hasilAnalisisDao()
    private val antreanSyncDao = db.antreanSyncDao()
    private val calculator = LocalWhoCalculator(standarWhoDao, pengukuranDao)
    private val sessionManager = com.tumbuhsehat.posyandu.data.local.SessionManager(application)

    private val posyanduId: Int
        get() = sessionManager.posyanduId.coerceAtLeast(1)

    val childrenList: LiveData<List<AnakEntity>> = anakDao.getAllAnakSorted(posyanduId)

    private val _selectedChild = MutableLiveData<AnakEntity?>()
    val selectedChild: LiveData<AnakEntity?> = _selectedChild

    private val _analysisResult = MutableLiveData<LocalWhoCalculator.HasilAnalisis?>()
    val analysisResult: LiveData<LocalWhoCalculator.HasilAnalisis?> = _analysisResult

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _saveSuccess = MutableLiveData<Boolean>()
    val saveSuccess: LiveData<Boolean> = _saveSuccess

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    private var instantCalcJob: Job? = null

    fun selectChild(anak: AnakEntity) {
        _selectedChild.value = anak
    }

    fun selectChildById(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val anak = anakDao.getAnakByIdAndPosyandu(id, posyanduId)
            _selectedChild.postValue(anak)
        }
    }

    fun hitungInstan(
        tanggalUkur: String,
        beratBadan: Float,
        tinggiBadan: Float
    ) {
        val anak = _selectedChild.value ?: return
        if (beratBadan <= 0f || tinggiBadan <= 0f) return

        instantCalcJob?.cancel()
        instantCalcJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val hasil = calculator.prosesAnalisis(
                    anakId = anak.id,
                    tanggalLahir = anak.tanggalLahir,
                    jenisKelamin = anak.jenisKelamin,
                    tanggalUkur = tanggalUkur,
                    beratBadan = beratBadan,
                    tinggiBadan = tinggiBadan
                )
                withContext(Dispatchers.Main) {
                    _analysisResult.value = hasil
                }
            } catch (_: Exception) {
            }
        }
    }

    fun hitungDanSimpan(
        tanggalUkur: String,
        beratBadan: Float,
        tinggiBadan: Float,
        lingkarKepala: Float?
    ) {
        val anak = _selectedChild.value
        if (anak == null) {
            _errorMessage.value = "Silakan pilih data balita terlebih dahulu."
            return
        }

        if (beratBadan <= 0f || tinggiBadan <= 0f) {
            _errorMessage.value = "Berat dan tinggi badan harus lebih dari 0."
            return
        }

        _isLoading.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val hasil = calculator.prosesAnalisis(
                    anakId = anak.id,
                    tanggalLahir = anak.tanggalLahir,
                    jenisKelamin = anak.jenisKelamin,
                    tanggalUkur = tanggalUkur,
                    beratBadan = beratBadan,
                    tinggiBadan = tinggiBadan
                )

                val pengukuran = PengukuranEntity(
                    anakId = anak.id,
                    tanggalUkur = tanggalUkur,
                    beratBadan = beratBadan,
                    tinggiBadan = tinggiBadan,
                    lingkarKepala = lingkarKepala,
                    isSynced = false
                )
                val pengukuranId = pengukuranDao.insert(pengukuran).toInt()

                val hasilAnalisis = HasilAnalisisEntity(
                    pengukuranId = pengukuranId,
                    zscoreBbu = hasil.zscoreBbu,
                    zscoreTbu = hasil.zscoreTbu,
                    zscoreBbtb = hasil.zscoreBbtb,
                    statusStunting = hasil.statusStunting,
                    statusGizi = hasil.statusGizi,
                    indikasiFaltering = hasil.indikasiFaltering
                )
                hasilAnalisisDao.insert(hasilAnalisis)

                val jsonPayload = JSONObject().apply {
                    put("anak_id", anak.id)
                    put("tanggal_ukur", tanggalUkur)
                    put("berat_badan", beratBadan)
                    put("tinggi_badan", tinggiBadan)
                    put("lingkar_kepala", lingkarKepala)
                    put("zscore_bbu", hasil.zscoreBbu)
                    put("zscore_tbu", hasil.zscoreTbu)
                    put("zscore_bbtb", hasil.zscoreBbtb)
                    put("status_stunting", hasil.statusStunting)
                    put("status_gizi", hasil.statusGizi)
                    put("indikasi_faltering", hasil.indikasiFaltering)
                }.toString()

                val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                val antrean = AntreanSyncEntity(
                    namaTabel = "pengukuran_antropometri",
                    idReferensi = pengukuranId,
                    aksi = "INSERT",
                    dataJson = jsonPayload,
                    statusSync = "Pending",
                    createdAt = nowIso
                )
                antreanSyncDao.insert(antrean)

                try {
                    SyncWorker.enqueueOneTimeSync(getApplication())
                } catch (_: Exception) {}

                withContext(Dispatchers.Main) {
                    _analysisResult.value = hasil
                    _saveSuccess.value = true
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Gagal memproses perhitungan: ${e.localizedMessage}"
                    _isLoading.value = false
                }
            }
        }
    }
}
