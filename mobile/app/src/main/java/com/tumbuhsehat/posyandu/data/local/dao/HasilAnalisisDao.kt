package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.HasilAnalisisEntity

@Dao
interface HasilAnalisisDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(hasil: HasilAnalisisEntity): Long

    @Update
    suspend fun update(hasil: HasilAnalisisEntity)

    @Query("SELECT * FROM hasil_analisis_gizi WHERE pengukuran_id = :pengukuranId LIMIT 1")
    suspend fun getByPengukuranId(pengukuranId: Int): HasilAnalisisEntity?

    @Query("SELECT * FROM hasil_analisis_gizi WHERE pengukuran_id = :pengukuranId LIMIT 1")
    fun getByPengukuranIdLive(pengukuranId: Int): LiveData<HasilAnalisisEntity?>

    @Query("""
        SELECT hag.* FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        INNER JOIN anak a ON pa.anak_id = a.id
        WHERE hag.indikasi_faltering = 1 AND a.posyandu_id = :posyanduId
        ORDER BY pa.tanggal_ukur DESC, pa.id DESC
    """)
    fun getAllFaltering(posyanduId: Int): LiveData<List<HasilAnalisisEntity>>

    @Query("""
        SELECT hag.* FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        INNER JOIN anak a ON pa.anak_id = a.id
        WHERE hag.indikasi_faltering = 1 AND a.posyandu_id = :posyanduId
        ORDER BY pa.tanggal_ukur DESC, pa.id DESC
    """)
    suspend fun getAllFalteringSync(posyanduId: Int): List<HasilAnalisisEntity>

    @Query("""
        SELECT hag.* FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        WHERE pa.anak_id = :anakId
        ORDER BY pa.tanggal_ukur DESC, pa.id DESC
        LIMIT 1
    """)
    suspend fun getLatestByAnakId(anakId: Int): HasilAnalisisEntity?

    @Query("""
        SELECT DISTINCT pa.anak_id FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        INNER JOIN anak a ON pa.anak_id = a.id
        WHERE hag.indikasi_faltering = 1 AND a.posyandu_id = :posyanduId
    """)
    fun getFalteringAnakIds(posyanduId: Int): LiveData<List<Int>>

    @Query("""
        SELECT COUNT(DISTINCT pa.anak_id) FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        INNER JOIN anak a ON pa.anak_id = a.id
        WHERE hag.status_stunting IN ('Stunted', 'Severely Stunted')
          AND a.posyandu_id = :posyanduId
    """)
    fun getStuntingCount(posyanduId: Int): LiveData<Int>

    @Query("""
        SELECT COUNT(DISTINCT pa.anak_id) FROM hasil_analisis_gizi hag
        INNER JOIN pengukuran_antropometri pa ON hag.pengukuran_id = pa.id
        INNER JOIN anak a ON pa.anak_id = a.id
        WHERE hag.indikasi_faltering = 1
          AND a.posyandu_id = :posyanduId
    """)
    fun getFalteringCount(posyanduId: Int): LiveData<Int>
}
