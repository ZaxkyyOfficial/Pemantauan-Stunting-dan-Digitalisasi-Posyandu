package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity

@Dao
interface PengukuranDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(pengukuran: PengukuranEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(pengukuranList: List<PengukuranEntity>)

    @Update
    suspend fun update(pengukuran: PengukuranEntity)

    @Delete
    suspend fun delete(pengukuran: PengukuranEntity)

    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId ORDER BY tanggal_ukur DESC")
    fun getPengukuranByAnakId(anakId: Int): LiveData<List<PengukuranEntity>>

    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId ORDER BY tanggal_ukur ASC")
    suspend fun getPengukuranAscByAnakId(anakId: Int): List<PengukuranEntity>

    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId ORDER BY tanggal_ukur ASC")
    fun getPengukuranAscByAnakIdLive(anakId: Int): LiveData<List<PengukuranEntity>>

    // Evaluasi 3 penimbangan terakhir untuk deteksi Growth Faltering (pola T/2T)
    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId ORDER BY tanggal_ukur DESC LIMIT 3")
    suspend fun getLast3Pengukuran(anakId: Int): List<PengukuranEntity>

    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId ORDER BY tanggal_ukur DESC LIMIT 1")
    suspend fun getLatestPengukuran(anakId: Int): PengukuranEntity?

    @Query("SELECT * FROM pengukuran_antropometri WHERE anak_id = :anakId AND tanggal_ukur = :tanggalUkur LIMIT 1")
    suspend fun getPengukuranByAnakAndTanggal(anakId: Int, tanggalUkur: String): PengukuranEntity?

    @Query("""
        SELECT p.* FROM pengukuran_antropometri p
        INNER JOIN anak a ON p.anak_id = a.id
        WHERE p.tanggal_ukur = :today AND a.posyandu_id = :posyanduId
        ORDER BY p.id DESC
    """)
    fun getPengukuranHariIni(today: String, posyanduId: Int): LiveData<List<PengukuranEntity>>

    @Query("""
        SELECT COUNT(*) FROM pengukuran_antropometri p
        INNER JOIN anak a ON p.anak_id = a.id
        WHERE p.tanggal_ukur = :today AND a.posyandu_id = :posyanduId
    """)
    fun getJumlahPengukuranHariIni(today: String, posyanduId: Int): LiveData<Int>

    @Query("""
        SELECT COUNT(DISTINCT p.anak_id) 
        FROM pengukuran_antropometri p 
        INNER JOIN anak a ON p.anak_id = a.id 
        WHERE p.tanggal_ukur LIKE :monthPrefix || '%' 
          AND a.posyandu_id = :posyanduId
    """)
    fun getCountDitimbangBulanIniByPosyandu(monthPrefix: String, posyanduId: Int): LiveData<Int>

    @Query("""
        SELECT COUNT(DISTINCT p.anak_id) 
        FROM pengukuran_antropometri p 
        INNER JOIN anak a ON p.anak_id = a.id 
        WHERE p.tanggal_ukur LIKE :monthPrefix || '%' 
          AND a.posyandu_id = :posyanduId
    """)
    suspend fun getCountDitimbangBulanIniByPosyanduSync(monthPrefix: String, posyanduId: Int): Int

    @Query("SELECT * FROM pengukuran_antropometri WHERE is_synced = 0")
    suspend fun getUnsyncedPengukuran(): List<PengukuranEntity>

    @Query("SELECT * FROM pengukuran_antropometri WHERE server_id = :serverId LIMIT 1")
    suspend fun getPengukuranByServerId(serverId: Int): PengukuranEntity?

    @Query("UPDATE pengukuran_antropometri SET is_synced = 1, server_id = :serverId WHERE id = :localId")
    suspend fun markAsSynced(localId: Int, serverId: Int)

    @Query("""
        SELECT COUNT(*) FROM pengukuran_antropometri p
        INNER JOIN anak a ON p.anak_id = a.id
        WHERE a.posyandu_id = :posyanduId
    """)
    fun getTotalPengukuran(posyanduId: Int): LiveData<Int>

    @Query("""
        SELECT p.* FROM pengukuran_antropometri p
        INNER JOIN anak a ON p.anak_id = a.id
        WHERE a.posyandu_id = :posyanduId
        ORDER BY p.tanggal_ukur DESC, p.id DESC
        LIMIT :limit
    """)
    fun getRecentPengukuran(posyanduId: Int, limit: Int = 10): LiveData<List<PengukuranEntity>>

    @Query("""
        SELECT p.* FROM pengukuran_antropometri p
        INNER JOIN anak a ON p.anak_id = a.id
        WHERE a.posyandu_id = :posyanduId
        ORDER BY p.tanggal_ukur DESC, p.id DESC
        LIMIT :limit
    """)
    suspend fun getRecentPengukuranSync(posyanduId: Int, limit: Int = 10): List<PengukuranEntity>

    @Query("SELECT * FROM pengukuran_antropometri WHERE id = :id")
    suspend fun getPengukuranById(id: Int): PengukuranEntity?
}
