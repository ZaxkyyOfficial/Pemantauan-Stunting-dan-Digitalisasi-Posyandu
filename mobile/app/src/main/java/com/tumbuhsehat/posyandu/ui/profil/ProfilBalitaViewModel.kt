package com.tumbuhsehat.posyandu.ui.profil

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tumbuhsehat.posyandu.TumbuhSehatApp
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale

class ProfilBalitaViewModel(application: Application) : AndroidViewModel(application) {

    private val db = (application as TumbuhSehatApp).database
    private val anakDao = db.anakDao()
    private val pengukuranDao = db.pengukuranDao()
    private val hasilAnalisisDao = db.hasilAnalisisDao()
    private val sessionManager = SessionManager(application)

    private val _anak = MutableLiveData<AnakEntity?>()
    val anak: LiveData<AnakEntity?> = _anak

    private val _usiaBulan = MutableLiveData<Int>()
    val usiaBulan: LiveData<Int> = _usiaBulan

    private val _latestHasil = MutableLiveData<HasilAnalisisEntity?>()
    val latestHasil: LiveData<HasilAnalisisEntity?> = _latestHasil

    private val _latestPengukuran = MutableLiveData<PengukuranEntity?>()
    val latestPengukuran: LiveData<PengukuranEntity?> = _latestPengukuran

    private val _riwayatList = MutableLiveData<List<RiwayatItem>>()
    val riwayatList: LiveData<List<RiwayatItem>> = _riwayatList

    fun loadProfil(anakId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val posyanduId = sessionManager.posyanduId.coerceAtLeast(1)
            val child = anakDao.getAnakByIdAndPosyandu(anakId, posyanduId)
                ?: anakDao.getFirstAnak(posyanduId)
            _anak.postValue(child)

            if (child != null) {
                val calculatedAge = try {
                    val birthDate = LocalDate.parse(child.tanggalLahir, DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                    val now = LocalDate.now()
                    val period = Period.between(birthDate, now)
                    (period.years * 12) + period.months
                } catch (_: Exception) {
                    0
                }
                _usiaBulan.postValue(calculatedAge)
                val latest = pengukuranDao.getLatestPengukuran(child.id)
                _latestPengukuran.postValue(latest)
                if (latest != null) {
                    val hasil = hasilAnalisisDao.getByPengukuranId(latest.id) ?: hasilAnalisisDao.getLatestByAnakId(child.id)
                    _latestHasil.postValue(hasil)
                } else {
                    val hasil = hasilAnalisisDao.getLatestByAnakId(child.id)
                    _latestHasil.postValue(hasil)
                }
                loadRiwayatPengukuran(child.id)
            } else {
                _riwayatList.postValue(emptyList())
            }
        }
    }

    fun formatToIndoDate(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return "-"
        return try {
            val parts = dateStr.trim().split("-")
            if (parts.size == 3 && parts[0].length == 4) {
                "${parts[2]}-${parts[1]}-${parts[0]}"
            } else {
                dateStr
            }
        } catch (_: Exception) {
            dateStr
        }
    }

    private suspend fun loadRiwayatPengukuran(anakId: Int) {
        val list = pengukuranDao.getLast3Pengukuran(anakId)
        val items = mutableListOf<RiwayatItem>()
        val posyanduLabel = sessionManager.posyanduNama.ifBlank { "Posyandu Wilayah Binaan" }

        for (p in list) {
            val hasil = hasilAnalisisDao.getByPengukuranId(p.id)
            val statusGizi = hasil?.statusGizi ?: "Normal"
            val isDanger = hasil?.statusStunting in listOf("Stunted", "Severely Stunted") ||
                    hasil?.statusGizi in listOf("Gizi Kurang", "Gizi Buruk") ||
                    (hasil?.indikasiFaltering == true)

            items.add(
                RiwayatItem(
                    pengukuranId = p.id,
                    tanggalUkur = formatToIndoDate(p.tanggalUkur),
                    usiaUkur = posyanduLabel,
                    bbTb = String.format(Locale.US, "%.2f kg • %.2f cm", p.beratBadan, p.tinggiBadan),
                    statusGizi = statusGizi,
                    isDanger = isDanger
                )
            )
        }

        _riwayatList.postValue(items)
    }
}
