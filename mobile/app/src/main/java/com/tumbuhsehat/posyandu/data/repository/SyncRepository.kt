package com.tumbuhsehat.posyandu.data.repository

import com.tumbuhsehat.posyandu.TumbuhSehatApp
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.EvaluasiKlinisEntity
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity
import com.tumbuhsehat.posyandu.data.local.entity.TindakanBayiEntity
import com.tumbuhsehat.posyandu.data.remote.ApiService
import com.tumbuhsehat.posyandu.data.remote.RetrofitClient
import com.tumbuhsehat.posyandu.domain.DevelopmentalScoreMapper
import com.tumbuhsehat.posyandu.domain.LocalWhoCalculator
import com.tumbuhsehat.posyandu.util.AesCryptoUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant

class SyncRepository(
    private val database: AppDatabase = TumbuhSehatApp.instance.database,
    private val apiService: ApiService = RetrofitClient.apiService
) {

    private val anakDao = database.anakDao()
    private val pengukuranDao = database.pengukuranDao()
    private val antreanSyncDao = database.antreanSyncDao()
    private val hasilAnalisisDao = database.hasilAnalisisDao()
    private val tindakanBayiDao = database.tindakanBayiDao()
    private val evaluasiKlinisDao = database.evaluasiKlinisDao()
    private val rekomendasiDao = database.rekomendasiDiberikanDao()
    private val whoCalculator = LocalWhoCalculator(database.standarWhoDao(), pengukuranDao)

    companion object {
        const val KODE_PERANGKAT_DEFAULT = "KDR-SITI-001"
    }

    suspend fun performTwoWaySync(
        kodePerangkat: String = KODE_PERANGKAT_DEFAULT,
        authToken: String? = null
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        try {
            val sessionManager = SessionManager(TumbuhSehatApp.instance)
            val resolvedToken = authToken ?: sessionManager.token

            val pushResult = pushPendingData(kodePerangkat, resolvedToken)
            val pushedCount = pushResult.getOrDefault(0)

            val pullResult = pullMasterData(resolvedToken)
            val pulledCount = pullResult.getOrDefault(0)

            val summary = SyncSummary(
                pushedCount = pushedCount,
                pulledCount = pulledCount,
                timestamp = Instant.now().toString(),
                message = "Sinkronisasi berhasil: $pushedCount diunggah, $pulledCount ditarik dari server."
            )
            Result.success(summary)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushPendingData(
        kodePerangkat: String = KODE_PERANGKAT_DEFAULT,
        authToken: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            antreanSyncDao.resetFailedItems()
            val pendingItems = antreanSyncDao.getPendingItems()
            if (pendingItems.isEmpty()) {
                return@withContext Result.success(0)
            }

            val batchPayload = pendingItems.map { item ->
                val processedData = if (item.namaTabel == "anak" || item.namaTabel == "keluarga") {
                    try {
                        val json = JSONObject(item.dataJson)
                        if (json.has("nik")) {
                            val rawNik = json.optString("nik")
                            if (rawNik.isNotEmpty()) {
                                json.put("nik", AesCryptoUtil.encrypt(rawNik))
                            }
                        }
                        if (json.has("no_kk")) {
                            val rawNoKk = json.optString("no_kk")
                            if (rawNoKk.isNotEmpty()) {
                                json.put("no_kk", AesCryptoUtil.encrypt(rawNoKk))
                            }
                        }
                        json.toString()
                    } catch (_: Exception) {
                        item.dataJson
                    }
                } else {
                    item.dataJson
                }

                mapOf(
                    "local_id" to item.idReferensi,
                    "id_referensi" to item.idReferensi,
                    "nama_tabel" to item.namaTabel,
                    "aksi" to item.aksi,
                    "data" to processedData
                )
            }

            val requestBody = mapOf(
                "kode_perangkat" to kodePerangkat,
                "timestamp" to Instant.now().toString(),
                "items" to batchPayload,
                "batch" to batchPayload
            )

            val response = apiService.pushSync(
                token = if (!authToken.isNullOrEmpty()) "Bearer $authToken" else null,
                body = requestBody
            )

            if (!response.isSuccessful || response.body() == null) {
                val errorBody = response.errorBody()?.string() ?: "Server menolak batch sinkronisasi"
                for (item in pendingItems) {
                    antreanSyncDao.markAsFailed(item.id, errorBody)
                }
                return@withContext Result.failure(Exception("Server menolak batch: $errorBody"))
            }

            val respBody = response.body()!!
            val rawMapping = respBody["mapping"] as? Map<*, *>
            val serverHasilList = ((respBody["data"] as? Map<*, *>)?.get("hasil") as? List<*>)
                ?.mapNotNull { it as? Map<*, *> } ?: emptyList()

            val anakMapping = (rawMapping?.get("anak") as? Map<*, *>) ?: emptyMap<Any, Any>()
            val pengukuranMapping = (rawMapping?.get("pengukuran") as? Map<*, *>) ?: emptyMap<Any, Any>()
            val tindakanMapping = (rawMapping?.get("tindakan") as? Map<*, *>) ?: emptyMap<Any, Any>()

            for (item in pendingItems) {
                antreanSyncDao.markAsSuccess(item.id)

                when (item.namaTabel) {
                    "anak" -> {
                        val serverId = (anakMapping[item.idReferensi.toString()]
                            ?: anakMapping[item.idReferensi]) as? Number
                        if (serverId != null) {
                            anakDao.markAsSynced(item.idReferensi, serverId.toInt())
                        }
                    }
                    "pengukuran_antropometri" -> {
                        val serverId = (pengukuranMapping[item.idReferensi.toString()]
                            ?: pengukuranMapping[item.idReferensi]) as? Number
                        if (serverId != null) {
                            pengukuranDao.markAsSynced(item.idReferensi, serverId.toInt())
                        }
                    }
                    "rekam_tindakan_bayi" -> {
                        val serverId = (tindakanMapping[item.idReferensi.toString()]
                            ?: tindakanMapping[item.idReferensi]) as? Number
                        if (serverId != null) {
                            tindakanBayiDao.markAsSynced(item.idReferensi, serverId.toInt())
                        }
                    }
                    "rekomendasi_diberikan" -> {
                        rekomendasiDao.markAsSynced(item.idReferensi)
                    }
                    "evaluasi_klinis" -> {
                        val matched = serverHasilList.firstOrNull { row ->
                            row["nama_tabel"] == "evaluasi_klinis" &&
                                (row["local_id"] as? Number)?.toInt() == item.idReferensi
                        }
                        val serverId = (matched?.get("server_id") as? Number)
                            ?: ((rawMapping?.get("evaluasi_klinis") as? Map<*, *>)?.get(item.idReferensi.toString()) as? Number)
                        if (serverId != null) {
                            evaluasiKlinisDao.markAsSynced(item.idReferensi, serverId.toInt())
                        }
                    }
                }
            }

            val processed = (respBody["total_diproses"] as? Number)?.toInt() ?: pendingItems.size
            Result.success(processed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullMasterData(
        authToken: String? = null,
        since: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val sessionManager = SessionManager(TumbuhSehatApp.instance)
            val posyanduId = sessionManager.posyanduId
            val effectivePosId = if (posyanduId > 0) posyanduId else 1

            val response = apiService.pullSync(
                token = if (!authToken.isNullOrEmpty()) "Bearer $authToken" else null,
                since = since,
                posyanduId = effectivePosId
            )

            if (!response.isSuccessful || response.body() == null) {
                val errorBody = response.errorBody()?.string() ?: "Gagal pull data dari server"
                return@withContext Result.failure(Exception(errorBody))
            }

            val respBody = response.body()!!
            val dataMap = respBody["data"] as? Map<*, *> ?: return@withContext Result.success(0)

            var pulledTotal = 0

            val anakListRaw = dataMap["anak"] as? List<*> ?: emptyList<Any>()
            for (item in anakListRaw) {
                val map = item as? Map<*, *> ?: continue
                val serverId = (map["id"] as? Number)?.toInt() ?: continue
                val namaLengkap = map["nama_lengkap"] as? String ?: continue
                val jenisKelamin = map["jenis_kelamin"] as? String ?: "L"
                val tanggalLahir = map["tanggal_lahir"] as? String ?: "2025-01-01"
                val rawNik = map["nik"] as? String
                val nik = if (!rawNik.isNullOrEmpty()) AesCryptoUtil.decrypt(rawNik) else null
                val rawNoKk = map["no_kk"] as? String
                val noKk = if (!rawNoKk.isNullOrEmpty()) AesCryptoUtil.decrypt(rawNoKk) else null
                val posId = (map["posyandu_id"] as? Number)?.toInt() ?: effectivePosId

                if (posId != effectivePosId) continue

                val existingByServer = anakDao.getAnakByServerId(serverId)
                val existingByNik = if (!nik.isNullOrEmpty()) anakDao.getAnakByNik(nik) else null
                val targetLocalId = existingByServer?.id ?: existingByNik?.id ?: 0

                val entity = AnakEntity(
                    id = targetLocalId,
                    nik = nik,
                    namaLengkap = namaLengkap,
                    jenisKelamin = jenisKelamin,
                    tanggalLahir = tanggalLahir,
                    beratLahir = (map["berat_lahir"] as? Number)?.toFloat(),
                    panjangLahir = (map["panjang_lahir"] as? Number)?.toFloat(),
                    namaIbu = map["nama_ibu"] as? String,
                    namaAyah = map["nama_ayah"] as? String,
                    alamatDomisili = map["alamat_domisili"] as? String,
                    noTelepon = map["no_telepon"] as? String,
                    noKk = noKk,
                    posyanduId = posId,
                    statusSpeech = (map["status_speech"] as? String) ?: "Sesuai Usia",
                    catatanSpeech = map["catatan_speech"] as? String,
                    statusMotorik = (map["status_motorik"] as? String) ?: "Normal / Aktif",
                    catatanMotorik = map["catatan_motorik"] as? String,
                    rekomendasiMenuSpesifik = map["rekomendasi_menu_spesifik"] as? String,
                    isSynced = true,
                    serverId = serverId
                )
                anakDao.insert(entity)
                pulledTotal++
            }

            val pengukuranListRaw = dataMap["pengukuran"] as? List<*> ?: emptyList<Any>()
            for (item in pengukuranListRaw) {
                val map = item as? Map<*, *> ?: continue
                val serverId = (map["id"] as? Number)?.toInt() ?: continue
                val serverAnakId = (map["anak_id"] as? Number)?.toInt() ?: continue
                val tanggalUkur = map["tanggal_ukur"] as? String ?: continue
                val beratBadan = (map["berat_badan"] as? Number)?.toFloat() ?: 0f
                val tinggiBadan = (map["tinggi_badan"] as? Number)?.toFloat() ?: 0f
                val lingkarKepala = (map["lingkar_kepala"] as? Number)?.toFloat()

                val localAnak = anakDao.getAnakByServerId(serverAnakId) ?: continue
                if (localAnak.posyanduId != effectivePosId) continue
                val localAnakId = localAnak.id

                val existing = pengukuranDao.getPengukuranByServerId(serverId)
                    ?: pengukuranDao.getPengukuranByAnakAndTanggal(localAnakId, tanggalUkur)
                val targetLocalPengukuranId = existing?.id ?: 0

                val pengukuranEntity = PengukuranEntity(
                    id = targetLocalPengukuranId,
                    anakId = localAnakId,
                    tanggalUkur = tanggalUkur,
                    beratBadan = beratBadan,
                    tinggiBadan = tinggiBadan,
                    lingkarKepala = lingkarKepala,
                    isSynced = true,
                    serverId = serverId
                )
                val savedId = pengukuranDao.insert(pengukuranEntity).toInt()
                val effectivePengukuranId = if (targetLocalPengukuranId > 0) targetLocalPengukuranId else savedId

                val zscoreBbu = (map["zscore_bbu"] as? Number)?.toFloat()
                val zscoreTbu = (map["zscore_tbu"] as? Number)?.toFloat()
                val zscoreBbtb = (map["zscore_bbtb"] as? Number)?.toFloat()
                val statusStunting = (map["status_stunting"] as? String)
                    ?: whoCalculator.klasifikasiStunting(zscoreTbu)
                val statusGizi = (map["status_gizi"] as? String)
                    ?: whoCalculator.klasifikasiGizi(zscoreBbu)
                val indikasiFaltering = when (val rawFalt = map["indikasi_faltering"]) {
                    is Boolean -> rawFalt
                    is Number -> rawFalt.toInt() == 1
                    else -> false
                }

                val existingHasil = hasilAnalisisDao.getByPengukuranId(effectivePengukuranId)
                val hasilEntity = HasilAnalisisEntity(
                    id = existingHasil?.id ?: 0,
                    pengukuranId = effectivePengukuranId,
                    zscoreBbu = zscoreBbu,
                    zscoreTbu = zscoreTbu,
                    zscoreBbtb = zscoreBbtb,
                    statusStunting = statusStunting,
                    statusGizi = statusGizi,
                    indikasiFaltering = indikasiFaltering
                )
                hasilAnalisisDao.insert(hasilEntity)
                pulledTotal++
            }

            val tindakanListRaw = dataMap["tindakan"] as? List<*> ?: emptyList<Any>()
            for (item in tindakanListRaw) {
                val map = item as? Map<*, *> ?: continue
                val serverId = (map["id"] as? Number)?.toInt() ?: continue
                val serverAnakId = (map["anak_id"] as? Number)?.toInt() ?: continue
                val jenisTindakan = map["jenis_tindakan"] as? String ?: continue
                val tanggalTindakan = map["tanggal_tindakan"] as? String ?: continue
                val petugas = map["petugas_pelaksana"] as? String
                val catatan = map["catatan_tindak_lanjut"] as? String

                val localAnak = anakDao.getAnakByServerId(serverAnakId) ?: continue
                if (localAnak.posyanduId != effectivePosId) continue
                val localAnakId = localAnak.id

                val existingTindakan = tindakanBayiDao.getTindakanByServerId(serverId)
                val entity = TindakanBayiEntity(
                    id = existingTindakan?.id ?: 0,
                    anakId = localAnakId,
                    jenisTindakan = jenisTindakan,
                    tanggalTindakan = tanggalTindakan,
                    petugasPelaksana = petugas,
                    catatanTindakLanjut = catatan,
                    isSynced = true,
                    serverId = serverId
                )
                tindakanBayiDao.insert(entity)
                pulledTotal++
            }

            val evaluasiListRaw = dataMap["evaluasi_klinis"] as? List<*> ?: emptyList<Any>()
            for (item in evaluasiListRaw) {
                val map = item as? Map<*, *> ?: continue
                val serverId = (map["id"] as? Number)?.toInt() ?: continue
                val serverAnakId = (map["anak_id"] as? Number)?.toInt() ?: continue
                val tanggalEvaluasi = map["tanggal_evaluasi"] as? String ?: continue
                val statusSpeech = map["status_speech"] as? String ?: "Sesuai Usia"
                val skorSpeech = (map["skor_speech"] as? Number)?.toInt()
                    ?: DevelopmentalScoreMapper.statusToScore(statusSpeech)
                val catatanSpeech = map["catatan_speech"] as? String
                val statusMotorik = map["status_motorik"] as? String ?: "Normal / Aktif"
                val skorMotorik = (map["skor_motorik"] as? Number)?.toInt()
                    ?: DevelopmentalScoreMapper.statusToScore(statusMotorik)
                val catatanMotorik = map["catatan_motorik"] as? String
                val petugas = map["petugas_pelaksana"] as? String

                val localAnak = anakDao.getAnakByServerId(serverAnakId) ?: continue
                if (localAnak.posyanduId != effectivePosId) continue
                val localAnakId = localAnak.id

                val existingEval = evaluasiKlinisDao.getByServerId(serverId)
                    ?: evaluasiKlinisDao.getByBalitaAndTanggal(localAnakId, tanggalEvaluasi)
                if (existingEval == null || existingEval.isSynced) {
                    val evalEntity = EvaluasiKlinisEntity(
                        id = existingEval?.id ?: 0,
                        balitaId = localAnakId,
                        tanggal = tanggalEvaluasi,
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
                    evaluasiKlinisDao.insert(evalEntity)
                    pulledTotal++
                }
            }

            Result.success(pulledTotal)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

data class SyncSummary(
    val pushedCount: Int,
    val pulledCount: Int,
    val timestamp: String,
    val message: String
)
