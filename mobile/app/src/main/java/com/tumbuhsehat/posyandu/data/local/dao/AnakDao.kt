package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity

@Dao
interface AnakDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(anak: AnakEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(anakList: List<AnakEntity>)

    @Update
    suspend fun update(anak: AnakEntity)

    @Delete
    suspend fun delete(anak: AnakEntity)

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId ORDER BY id DESC")
    fun getAllAnak(posyanduId: Int): LiveData<List<AnakEntity>>

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId ORDER BY nama_lengkap ASC")
    fun getAllAnakSorted(posyanduId: Int): LiveData<List<AnakEntity>>

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId ORDER BY nama_lengkap ASC")
    fun getAnakByPosyandu(posyanduId: Int): LiveData<List<AnakEntity>>

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId ORDER BY nama_lengkap ASC")
    suspend fun getAnakByPosyanduSync(posyanduId: Int): List<AnakEntity>

    @Query("SELECT * FROM anak WHERE id = :id LIMIT 1")
    suspend fun getAnakById(id: Int): AnakEntity?

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId ORDER BY id ASC LIMIT 1")
    suspend fun getFirstAnak(posyanduId: Int): AnakEntity?

    @Query("SELECT * FROM anak WHERE id = :id AND posyandu_id = :posyanduId LIMIT 1")
    suspend fun getAnakByIdAndPosyandu(id: Int, posyanduId: Int): AnakEntity?

    @Query("SELECT * FROM anak WHERE server_id = :serverId LIMIT 1")
    suspend fun getAnakByServerId(serverId: Int): AnakEntity?

    @Query("SELECT * FROM anak WHERE nik = :nik LIMIT 1")
    suspend fun getAnakByNik(nik: String): AnakEntity?

    @Query("SELECT * FROM anak WHERE id = :id AND posyandu_id = :posyanduId LIMIT 1")
    fun getAnakByIdLive(id: Int, posyanduId: Int): LiveData<AnakEntity?>

    @Query("SELECT * FROM anak WHERE posyandu_id = :posyanduId AND (nama_lengkap LIKE '%' || :query || '%' OR nik LIKE '%' || :query || '%' OR nama_ibu LIKE '%' || :query || '%')")
    fun searchAnak(query: String, posyanduId: Int): LiveData<List<AnakEntity>>

    @Query("SELECT COUNT(*) FROM anak WHERE posyandu_id = :posyanduId")
    fun getTotalAnak(posyanduId: Int): LiveData<Int>

    @Query("SELECT COUNT(*) FROM anak WHERE posyandu_id = :posyanduId")
    suspend fun getTotalAnakSync(posyanduId: Int): Int

    @Query("SELECT * FROM anak WHERE is_synced = 0")
    suspend fun getUnsyncedAnak(): List<AnakEntity>

    @Query("UPDATE anak SET is_synced = 1, server_id = :serverId WHERE id = :localId")
    suspend fun markAsSynced(localId: Int, serverId: Int)

    @Query("UPDATE anak SET status_speech = :statusSpeech, catatan_speech = :catatanSpeech, status_motorik = :statusMotorik, catatan_motorik = :catatanMotorik, rekomendasi_menu_spesifik = :rekomendasiMenu, is_synced = 0 WHERE id = :id AND posyandu_id = :posyanduId")
    suspend fun updatePerkembangan(
        id: Int,
        posyanduId: Int,
        statusSpeech: String?,
        catatanSpeech: String?,
        statusMotorik: String?,
        catatanMotorik: String?,
        rekomendasiMenu: String?
    )

    @Query("SELECT COUNT(*) FROM anak WHERE is_synced = 0 AND posyandu_id = :posyanduId")
    fun getUnsyncedCount(posyanduId: Int): LiveData<Int>
}
